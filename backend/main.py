"""VoxCare Optional Authenticated Voice Intelligence Backend (FastAPI).

Provides authenticated remote endpoints for:
- AI4Bharat IndicConformer (ai4bharat/indic-conformer-600m-multilingual)
- Bodhan AI Indic-Transcribe-Core (spark-ux/indic-transcribe-core)
- Maya 2 Native TTS (maya-research/maya2-native)
"""

from __future__ import annotations

import asyncio
import logging
import os
import time
from typing import Any, Dict, Optional

from asr_service import ModelUnavailableError, MultilingualAsrEngine
from security import (
    AuthError,
    FirebaseAppCheckVerifier,
    FirebaseTokenVerifier,
    MAX_TTS_TEXT_CHARS,
    RateLimitError,
    SlidingWindowRateLimiter,
    ValidationError,
    hash_uid_for_log,
    log_privacy_safe_event,
    validate_audio_upload,
)
from tts_service import Maya2TtsEngine, TtsUnavailableError

logger = logging.getLogger("voxcare.voice_backend")
if not logger.handlers:
    logging.basicConfig(level=logging.INFO, format="%(asctime)s %(levelname)s %(message)s")

INFERENCE_TIMEOUT_SECONDS = float(os.getenv("INFERENCE_TIMEOUT_SECONDS", "25.0"))


class HttpServiceError(Exception):
    def __init__(self, status_code: int, detail: str) -> None:
        super().__init__(detail)
        self.status_code = status_code
        self.detail = detail


class VoiceBackendController:
    """Framework-agnostic request handler wired to FastAPI below and directly testable with unittest."""

    def __init__(
        self,
        token_verifier: Optional[FirebaseTokenVerifier] = None,
        app_check_verifier: Optional[FirebaseAppCheckVerifier] = None,
        rate_limiter: Optional[SlidingWindowRateLimiter] = None,
        asr_engine: Optional[MultilingualAsrEngine] = None,
        tts_engine: Optional[Maya2TtsEngine] = None,
        timeout_seconds: float = INFERENCE_TIMEOUT_SECONDS,
    ) -> None:
        self.token_verifier = token_verifier or FirebaseTokenVerifier()
        self.app_check_verifier = app_check_verifier or FirebaseAppCheckVerifier()
        self.rate_limiter = rate_limiter or SlidingWindowRateLimiter()
        self.asr_engine = asr_engine or MultilingualAsrEngine()
        self.tts_engine = tts_engine or Maya2TtsEngine()
        self.timeout_seconds = timeout_seconds

    def health(self) -> Dict[str, object]:
        return {
            "status": "ok",
            "service": "voxcare-voice-backend",
            "app_check_required": self.app_check_verifier.required,
            "asr_capabilities": self.asr_engine.capabilities(),
            "tts_capability": self.tts_engine.capability(),
            "wispr_flow_note": "Partner-gated API (platform.wisprflow.ai) is NOT hosted on this backend.",
        }

    def readiness(self) -> Dict[str, object]:
        asr_ready = any(bool(item.get("configured")) for item in self.asr_engine.capabilities())
        tts_ready = bool(self.tts_engine.capability().get("configured"))
        return {
            "status": "ready" if (asr_ready or tts_ready) else "degraded_unconfigured",
            "asr_ready": asr_ready,
            "tts_ready": tts_ready,
        }

    def capabilities(
        self,
        authorization: Optional[str],
        app_check_token: Optional[str] = None,
    ) -> Dict[str, object]:
        caller = self._authenticate_and_rate_limit(
            authorization,
            app_check_token=app_check_token,
            event="capabilities",
        )
        return {
            "authenticated_uid_hash": hash_uid_for_log(caller.uid),
            "app_check_required": self.app_check_verifier.required,
            "asr": self.asr_engine.capabilities(),
            "tts": self.tts_engine.capability(),
        }

    async def handle_asr_transcribe(
        self,
        authorization: Optional[str],
        provider_id: str,
        language_code: str,
        audio_bytes: bytes,
        content_type: Optional[str],
        duration_seconds: Optional[int] = None,
        app_check_token: Optional[str] = None,
    ) -> Dict[str, object]:
        started = time.perf_counter()
        caller = self._authenticate_and_rate_limit(
            authorization,
            app_check_token=app_check_token,
            event="asr_transcribe",
        )

        try:
            validate_audio_upload(
                audio_bytes=audio_bytes,
                content_type=content_type,
                declared_duration_seconds=duration_seconds,
            )
            result = await asyncio.wait_for(
                asyncio.to_thread(
                    self.asr_engine.transcribe,
                    provider_id,
                    audio_bytes,
                    language_code,
                ),
                timeout=self.timeout_seconds,
            )
        except ValidationError as exc:
            log_privacy_safe_event(
                logger, "asr_validation_failed", caller.uid, provider_id, language_code, exc.status_code
            )
            raise HttpServiceError(exc.status_code, str(exc)) from exc
        except ValueError as exc:
            log_privacy_safe_event(
                logger, "asr_bad_provider", caller.uid, provider_id, language_code, 400
            )
            raise HttpServiceError(400, str(exc)) from exc
        except ModelUnavailableError as exc:
            log_privacy_safe_event(
                logger, "asr_unconfigured", caller.uid, provider_id, language_code, 503
            )
            raise HttpServiceError(503, str(exc)) from exc
        except asyncio.TimeoutError as exc:
            log_privacy_safe_event(
                logger, "asr_timeout", caller.uid, provider_id, language_code, 504
            )
            raise HttpServiceError(504, "ASR model inference timed out.") from exc

        total_ms = int((time.perf_counter() - started) * 1000)
        log_privacy_safe_event(
            logger, "asr_success", caller.uid, result.provider_id, result.language_code, 200, total_ms
        )
        return {
            "provider_id": result.provider_id,
            "model_ref": result.model_ref,
            "transcript": result.transcript,
            "language_code": result.language_code,
            "latency_ms": result.latency_ms,
        }

    async def handle_tts_synthesize(
        self,
        authorization: Optional[str],
        text: str,
        language_code: str,
        speed: float = 0.9,
        app_check_token: Optional[str] = None,
    ) -> bytes:
        started = time.perf_counter()
        caller = self._authenticate_and_rate_limit(
            authorization,
            app_check_token=app_check_token,
            event="tts_synthesize",
        )
        clean_text = (text or "").strip()
        if not clean_text or len(clean_text) > MAX_TTS_TEXT_CHARS:
            raise HttpServiceError(400, f"Text must be 1..{MAX_TTS_TEXT_CHARS} characters.")

        try:
            result = await asyncio.wait_for(
                asyncio.to_thread(
                    self.tts_engine.synthesize,
                    clean_text,
                    language_code,
                    max(0.75, min(1.25, float(speed))),
                ),
                timeout=self.timeout_seconds,
            )
        except ValueError as exc:
            log_privacy_safe_event(
                logger, "tts_unsupported_lang", caller.uid, "maya2_remote_tts", language_code, 400
            )
            raise HttpServiceError(400, str(exc)) from exc
        except TtsUnavailableError as exc:
            log_privacy_safe_event(
                logger, "tts_unconfigured", caller.uid, "maya2_remote_tts", language_code, 503
            )
            raise HttpServiceError(503, str(exc)) from exc
        except asyncio.TimeoutError as exc:
            log_privacy_safe_event(
                logger, "tts_timeout", caller.uid, "maya2_remote_tts", language_code, 504
            )
            raise HttpServiceError(504, "TTS synthesis timed out.") from exc

        total_ms = int((time.perf_counter() - started) * 1000)
        log_privacy_safe_event(
            logger, "tts_success", caller.uid, result.provider_id, language_code, 200, total_ms
        )
        return result.wav_bytes

    def _authenticate_and_rate_limit(
        self,
        authorization: Optional[str],
        app_check_token: Optional[str],
        event: str,
    ):
        try:
            self.app_check_verifier.verify_app_check_header(app_check_token)
            caller = self.token_verifier.verify_bearer_header(authorization)
        except AuthError as exc:
            log_privacy_safe_event(logger, f"{event}_unauthorized", None, None, None, 401)
            raise HttpServiceError(401, str(exc)) from exc

        try:
            self.rate_limiter.check_and_consume(caller.uid)
        except RateLimitError as exc:
            log_privacy_safe_event(logger, f"{event}_rate_limited", caller.uid, None, None, 429)
            raise HttpServiceError(429, str(exc)) from exc

        return caller


try:
    from fastapi import FastAPI, File, Form, Header, HTTPException, Response, UploadFile
    from fastapi.responses import HTMLResponse
    from fastapi.staticfiles import StaticFiles
    from pydantic import BaseModel, Field
except ImportError:  # pragma: no cover - optional ASGI test/serving dependency
    FastAPI = None  # type: ignore[assignment]
    File = None  # type: ignore[assignment]
    Form = None  # type: ignore[assignment]
    Header = None  # type: ignore[assignment]
    HTTPException = None  # type: ignore[assignment]
    Response = None  # type: ignore[assignment]
    UploadFile = Any  # type: ignore[assignment]
    BaseModel = object  # type: ignore[assignment]
    Field = None  # type: ignore[assignment]


class TtsRequestBody(BaseModel):
    text: str = Field(..., min_length=1, max_length=MAX_TTS_TEXT_CHARS) if Field else ""
    language_code: str = Field(default="en", min_length=2, max_length=16) if Field else "en"
    speed: float = Field(default=0.9, ge=0.75, le=1.25) if Field else 0.9


def create_app(controller: Optional[VoiceBackendController] = None) -> Any:
    """Create the FastAPI ASGI application when fastapi is installed."""
    if FastAPI is None:
        raise ImportError("fastapi is required to create the ASGI application")

    svc = controller or VoiceBackendController()
    app = FastAPI(title="VoxCare Multilingual Voice Backend", version="1.0.0")

    frontend_dir = os.path.join(os.path.dirname(__file__), "frontend")
    if os.path.isdir(frontend_dir):
        app.mount("/static", StaticFiles(directory=frontend_dir), name="voxcare-static")

        @app.get("/", response_class=HTMLResponse)
        async def browser_app() -> HTMLResponse:
            index_path = os.path.join(frontend_dir, "index.html")
            with open(index_path, "r", encoding="utf-8") as index_file:
                return HTMLResponse(content=index_file.read())

    @app.get("/health")
    @app.get("/voice/health")
    async def health() -> Dict[str, object]:
        return svc.health()

    @app.get("/health/ready")
    async def readiness() -> Dict[str, object]:
        return svc.readiness()

    @app.get("/v1/capabilities")
    async def capabilities(
        authorization: Optional[str] = Header(default=None),
        x_firebase_appcheck: Optional[str] = Header(default=None),
    ) -> Dict[str, object]:
        try:
            return svc.capabilities(authorization, app_check_token=x_firebase_appcheck)
        except HttpServiceError as exc:
            raise HTTPException(status_code=exc.status_code, detail=exc.detail) from exc

    @app.post("/v1/asr/transcribe")
    @app.post("/voice/transcribe")
    async def transcribe(
        audio: UploadFile = File(...),
        provider_id: str = Form(default="indic_conformer_remote"),
        language_code: str = Form(default="hi"),
        duration_seconds: Optional[int] = Form(default=None),
        authorization: Optional[str] = Header(default=None),
        x_firebase_appcheck: Optional[str] = Header(default=None),
    ) -> Dict[str, object]:
        audio_bytes = await audio.read(6 * 1024 * 1024)
        try:
            return await svc.handle_asr_transcribe(
                authorization=authorization,
                provider_id=provider_id,
                language_code=language_code,
                audio_bytes=audio_bytes,
                content_type=audio.content_type,
                duration_seconds=duration_seconds,
                app_check_token=x_firebase_appcheck,
            )
        except HttpServiceError as exc:
            raise HTTPException(status_code=exc.status_code, detail=exc.detail) from exc

    @app.post("/v1/tts/synthesize")
    @app.post("/voice/speak")
    async def synthesize(
        body: TtsRequestBody,
        authorization: Optional[str] = Header(default=None),
        x_firebase_appcheck: Optional[str] = Header(default=None),
    ) -> Response:
        try:
            wav_bytes = await svc.handle_tts_synthesize(
                authorization=authorization,
                text=body.text,
                language_code=body.language_code,
                speed=body.speed,
                app_check_token=x_firebase_appcheck,
            )
            return Response(content=wav_bytes, media_type="audio/wav")
        except HttpServiceError as exc:
            raise HTTPException(status_code=exc.status_code, detail=exc.detail) from exc

    return app


try:
    import fastapi as _fastapi  # type: ignore # noqa: F401
    app = create_app()
except ImportError:
    app = None
