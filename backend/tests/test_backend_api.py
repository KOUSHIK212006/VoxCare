"""Unit tests for VoxCare FastAPI voice backend security, App Check, validation, timeouts, and fail-closed behavior."""

from __future__ import annotations

import asyncio
import importlib.util
import io
import logging
import os
import struct
import sys
import time
import unittest

sys.path.insert(0, os.path.abspath(os.path.join(os.path.dirname(__file__), "..")))

from main import HttpServiceError, VoiceBackendController, create_app
from security import (
    FirebaseAppCheckVerifier,
    FirebaseTokenVerifier,
    MAX_AUDIO_BYTES,
    SlidingWindowRateLimiter,
    log_privacy_safe_event,
)
from asr_service import MultilingualAsrEngine
from tts_service import Maya2TtsEngine


def build_valid_wav(duration_seconds: float = 1.0, sample_rate: int = 16000) -> bytes:
    num_samples = int(duration_seconds * sample_rate)
    data_size = num_samples * 2  # 16-bit mono
    byte_rate = sample_rate * 2
    buf = io.BytesIO()
    buf.write(b"RIFF")
    buf.write(struct.pack("<I", 36 + data_size))
    buf.write(b"WAVE")
    buf.write(b"fmt ")
    buf.write(struct.pack("<IHHIIHH", 16, 1, 1, sample_rate, byte_rate, 2, 16))
    buf.write(b"data")
    buf.write(struct.pack("<I", data_size))
    buf.write(b"\x00" * data_size)
    return buf.getvalue()


class _ListLogHandler(logging.Handler):
    def __init__(self) -> None:
        super().__init__()
        self.messages = []

    def emit(self, record: logging.LogRecord) -> None:
        self.messages.append(self.format(record))


class _SlowAsrEngine(MultilingualAsrEngine):
    def transcribe(self, provider_id: str, audio_bytes: bytes, language_code: str):
        time.sleep(0.25)
        return super().transcribe(provider_id, audio_bytes, language_code)


class _FakeReadyAsrEngine(MultilingualAsrEngine):
    @staticmethod
    def capabilities():
        return [
            {
                "provider_id": "indic_conformer_remote",
                "model_ref": "ai4bharat/indic-conformer-600m-multilingual",
                "license": "MIT",
                "configured": True,
                "status_reason": "Mocked test engine ready",
            }
        ]

    def transcribe(self, provider_id: str, audio_bytes: bytes, language_code: str):
        from asr_service import AsrResult

        return AsrResult(
            provider_id=provider_id,
            model_ref="ai4bharat/indic-conformer-600m-multilingual",
            transcript="ನಮಸ್ಕಾರ",
            language_code=language_code,
            latency_ms=12,
        )


class _FakeReadyTtsEngine(Maya2TtsEngine):
    @staticmethod
    def capability():
        return {
            "provider_id": "maya2_remote_tts",
            "model_ref": "maya-research/maya2-native",
            "license": "Apache-2.0",
            "supported_languages": ["en", "hi", "kn"],
            "configured": True,
            "status_reason": "Mocked test engine ready",
        }

    def synthesize(self, text: str, language_code: str, speed: float = 0.9):
        from tts_service import TtsResult

        return TtsResult(
            provider_id="maya2_remote_tts",
            model_ref="maya-research/maya2-native",
            wav_bytes=build_valid_wav(0.25, 24000),
            sample_rate=24000,
            latency_ms=15,
        )


class _SlowTtsEngine(Maya2TtsEngine):
    def synthesize(self, text: str, language_code: str, speed: float = 0.9):
        time.sleep(0.25)
        return super().synthesize(text, language_code, speed)


class VoiceBackendTests(unittest.TestCase):
    def _verified_controller(
        self,
        max_requests: int = 20,
        timeout_seconds: float = 2.0,
        require_app_check: bool = False,
        asr_engine: MultilingualAsrEngine | None = None,
        tts_engine: Maya2TtsEngine | None = None,
    ) -> VoiceBackendController:
        verifier = FirebaseTokenVerifier(
            verifier_fn=lambda tok: {"uid": f"patient_{tok}", "email_verified": True}
            if tok != "bad"
            else (_ for _ in ()).throw(ValueError("bad"))
        )
        app_check = FirebaseAppCheckVerifier(
            required=require_app_check,
            verifier_fn=lambda tok: {"app_id": "1:123:android:abc"} if tok == "valid_app_check" else {},
        )
        return VoiceBackendController(
            token_verifier=verifier,
            app_check_verifier=app_check,
            rate_limiter=SlidingWindowRateLimiter(max_requests=max_requests, window_seconds=60),
            asr_engine=asr_engine or MultilingualAsrEngine(),
            tts_engine=tts_engine or Maya2TtsEngine(),
            timeout_seconds=timeout_seconds,
        )

    def test_requires_valid_firebase_bearer_token(self) -> None:
        ctrl = self._verified_controller()
        with self.assertRaises(HttpServiceError) as ctx:
            asyncio.run(
                ctrl.handle_asr_transcribe(
                    authorization=None,
                    provider_id="indic_conformer_remote",
                    language_code="kn",
                    audio_bytes=build_valid_wav(1.0),
                    content_type="audio/wav",
                )
            )
        self.assertEqual(ctx.exception.status_code, 401)

    def test_app_check_required_rejects_missing_or_invalid_header(self) -> None:
        ctrl = self._verified_controller(require_app_check=True)
        with self.assertRaises(HttpServiceError) as missing:
            ctrl.capabilities("Bearer valid_tok", app_check_token=None)
        self.assertEqual(missing.exception.status_code, 401)

        with self.assertRaises(HttpServiceError) as bad:
            ctrl.capabilities("Bearer valid_tok", app_check_token="spoofed")
        self.assertEqual(bad.exception.status_code, 401)

        caps = ctrl.capabilities("Bearer valid_tok", app_check_token="valid_app_check")
        self.assertTrue(caps["app_check_required"])
        self.assertTrue(str(caps["authenticated_uid_hash"]).startswith("u_"))

    def test_rejects_oversized_audio_bad_mime_and_overlong_wav(self) -> None:
        ctrl = self._verified_controller()
        with self.assertRaises(HttpServiceError) as bad_mime:
            asyncio.run(
                ctrl.handle_asr_transcribe(
                    authorization="Bearer valid_tok",
                    provider_id="indic_conformer_remote",
                    language_code="hi",
                    audio_bytes=build_valid_wav(1.0),
                    content_type="text/plain",
                )
            )
        self.assertEqual(bad_mime.exception.status_code, 400)

        with self.assertRaises(HttpServiceError) as too_big:
            asyncio.run(
                ctrl.handle_asr_transcribe(
                    authorization="Bearer valid_tok",
                    provider_id="indic_conformer_remote",
                    language_code="hi",
                    audio_bytes=b"\x00" * (MAX_AUDIO_BYTES + 1),
                    content_type="audio/mp4",
                )
            )
        self.assertEqual(too_big.exception.status_code, 413)

        overlong_wav = build_valid_wav(duration_seconds=200.0, sample_rate=100)
        with self.assertRaises(HttpServiceError) as too_long:
            asyncio.run(
                ctrl.handle_asr_transcribe(
                    authorization="Bearer valid_tok",
                    provider_id="indic_conformer_remote",
                    language_code="hi",
                    audio_bytes=overlong_wav,
                    content_type="audio/wav",
                )
            )
        self.assertEqual(too_long.exception.status_code, 400)

    def test_enforces_per_uid_rate_limit(self) -> None:
        ctrl = self._verified_controller(max_requests=2)
        ctrl.capabilities("Bearer u1")
        ctrl.capabilities("Bearer u1")
        with self.assertRaises(HttpServiceError) as limited:
            ctrl.capabilities("Bearer u1")
        self.assertEqual(limited.exception.status_code, 429)

    def test_returns_503_when_hf_credentials_or_models_absent(self) -> None:
        old_token = os.environ.pop("HF_TOKEN", None)
        try:
            ctrl = self._verified_controller()
            with self.assertRaises(HttpServiceError) as asr_err:
                asyncio.run(
                    ctrl.handle_asr_transcribe(
                        authorization="Bearer valid_tok",
                        provider_id="indic_conformer_remote",
                        language_code="kn",
                        audio_bytes=build_valid_wav(1.0),
                        content_type="audio/wav",
                    )
                )
            self.assertEqual(asr_err.exception.status_code, 503)

            with self.assertRaises(HttpServiceError) as tts_err:
                asyncio.run(
                    ctrl.handle_tts_synthesize(
                        authorization="Bearer valid_tok",
                        text="Check dressing carefully",
                        language_code="en",
                    )
                )
            self.assertEqual(tts_err.exception.status_code, 503)
        finally:
            if old_token is not None:
                os.environ["HF_TOKEN"] = old_token

    def test_rejects_bad_provider_empty_tts_and_enforces_timeout(self) -> None:
        ctrl = self._verified_controller()
        with self.assertRaises(HttpServiceError) as bad_provider:
            asyncio.run(
                ctrl.handle_asr_transcribe(
                    authorization="Bearer valid_tok",
                    provider_id="nonexistent_provider",
                    language_code="hi",
                    audio_bytes=build_valid_wav(1.0),
                    content_type="audio/wav",
                )
            )
        self.assertEqual(bad_provider.exception.status_code, 400)

        with self.assertRaises(HttpServiceError) as empty_tts:
            asyncio.run(
                ctrl.handle_tts_synthesize(
                    authorization="Bearer valid_tok",
                    text="   ",
                    language_code="en",
                )
            )
        self.assertEqual(empty_tts.exception.status_code, 400)

        slow_ctrl = self._verified_controller(timeout_seconds=0.05, asr_engine=_SlowAsrEngine())
        with self.assertRaises(HttpServiceError) as timeout_err:
            asyncio.run(
                slow_ctrl.handle_asr_transcribe(
                    authorization="Bearer valid_tok",
                    provider_id="indic_conformer_remote",
                    language_code="kn",
                    audio_bytes=build_valid_wav(1.0),
                    content_type="audio/wav",
                )
            )
        self.assertEqual(timeout_err.exception.status_code, 504)

    def test_health_and_readiness_status_when_unconfigured(self) -> None:
        old_token = os.environ.pop("HF_TOKEN", None)
        try:
            ctrl = self._verified_controller()
            health = ctrl.health()
            readiness = ctrl.readiness()
            self.assertEqual(health["status"], "ok")
            self.assertEqual(readiness["status"], "degraded_unconfigured")
            self.assertFalse(readiness["asr_ready"])
            self.assertFalse(readiness["tts_ready"])
        finally:
            if old_token is not None:
                os.environ["HF_TOKEN"] = old_token

    def test_privacy_safe_logging_never_emits_uid_or_transcript_phi(self) -> None:
        handler = _ListLogHandler()
        test_logger = logging.getLogger("voxcare.test_privacy")
        test_logger.handlers = [handler]
        test_logger.setLevel(logging.INFO)
        log_privacy_safe_event(
            test_logger,
            event="asr_success",
            uid="raw_patient_uid_12345",
            provider_id="indic_conformer_remote",
            language="kn",
            status_code=200,
            duration_ms=42,
        )
        self.assertEqual(len(handler.messages), 1)
        self.assertNotIn("raw_patient_uid_12345", handler.messages[0])
        self.assertIn("caller=u_", handler.messages[0])

    @unittest.skipUnless(
        importlib.util.find_spec("fastapi") is not None and importlib.util.find_spec("httpx") is not None,
        "fastapi/httpx not installed in active python",
    )
    def test_fastapi_routes_health_readiness_auth_appcheck_503_timeout_and_ratelimit(self) -> None:
        from fastapi.testclient import TestClient

        old_token = os.environ.pop("HF_TOKEN", None)
        try:
            # 1. Unconfigured providers + App Check required
            client = TestClient(create_app(self._verified_controller(require_app_check=True, max_requests=3)))
            resp_v1 = client.get("/health")
            resp_voice = client.get("/voice/health")
            self.assertEqual(resp_v1.status_code, 200)
            self.assertEqual(resp_voice.status_code, 200)
            self.assertEqual(resp_voice.json()["service"], "voxcare-voice-backend")

            ready_resp = client.get("/health/ready")
            self.assertEqual(ready_resp.status_code, 200)
            self.assertEqual(ready_resp.json()["status"], "degraded_unconfigured")
            self.assertFalse(ready_resp.json()["asr_ready"])
            self.assertFalse(ready_resp.json()["tts_ready"])

            # 401 when missing bearer or missing App Check
            self.assertEqual(client.get("/v1/capabilities").status_code, 401)
            self.assertEqual(
                client.get("/v1/capabilities", headers={"Authorization": "Bearer ok_tok"}).status_code,
                401,
            )

            valid_headers = {
                "Authorization": "Bearer ok_tok",
                "X-Firebase-AppCheck": "valid_app_check",
            }
            caps_resp = client.get("/v1/capabilities", headers=valid_headers)
            self.assertEqual(caps_resp.status_code, 200)
            self.assertTrue(caps_resp.json()["app_check_required"])

            # 503 on unconfigured ASR and TTS routes (including /voice/* aliases)
            wav_bytes = build_valid_wav(0.5)
            asr_503 = client.post(
                "/voice/transcribe",
                headers=valid_headers,
                data={"provider_id": "indic_conformer_remote", "language_code": "kn"},
                files={"audio": ("sample.wav", wav_bytes, "audio/wav")},
            )
            self.assertEqual(asr_503.status_code, 503)

            tts_503 = client.post(
                "/voice/speak",
                headers=valid_headers,
                json={"text": "Wash hands before dressing change.", "language_code": "en", "speed": 0.9},
            )
            self.assertEqual(tts_503.status_code, 503)

            # 429 rate limit triggered on 4th request for same UID
            limited_resp = client.get("/v1/capabilities", headers=valid_headers)
            self.assertEqual(limited_resp.status_code, 429)

            # 2. Timeout (504) verification on FastAPI routes
            timeout_client = TestClient(
                create_app(
                    self._verified_controller(
                        timeout_seconds=0.05,
                        asr_engine=_SlowAsrEngine(),
                        tts_engine=_SlowTtsEngine(),
                    )
                )
            )
            asr_504 = timeout_client.post(
                "/v1/asr/transcribe",
                headers={"Authorization": "Bearer ok_tok"},
                data={"provider_id": "indic_conformer_remote", "language_code": "kn"},
                files={"audio": ("sample.wav", wav_bytes, "audio/wav")},
            )
            self.assertEqual(asr_504.status_code, 504)
            tts_504 = timeout_client.post(
                "/v1/tts/synthesize",
                headers={"Authorization": "Bearer ok_tok"},
                json={"text": "Wash hands before dressing.", "language_code": "en", "speed": 0.9},
            )
            self.assertEqual(tts_504.status_code, 504)

            # 3. Ready /health/ready + 200 ASR/TTS FastAPI routes with injected ready engines
            ready_client = TestClient(
                create_app(
                    self._verified_controller(
                        asr_engine=_FakeReadyAsrEngine(),
                        tts_engine=_FakeReadyTtsEngine(),
                    )
                )
            )
            ready_ok = ready_client.get("/health/ready")
            self.assertEqual(ready_ok.status_code, 200)
            self.assertEqual(ready_ok.json()["status"], "ready")
            self.assertTrue(ready_ok.json()["asr_ready"])
            self.assertTrue(ready_ok.json()["tts_ready"])

            asr_ok = ready_client.post(
                "/v1/asr/transcribe",
                headers={"Authorization": "Bearer ok_tok"},
                data={"provider_id": "indic_conformer_remote", "language_code": "kn"},
                files={"audio": ("sample.wav", wav_bytes, "audio/wav")},
            )
            self.assertEqual(asr_ok.status_code, 200)
            self.assertEqual(asr_ok.json()["transcript"], "ನಮಸ್ಕಾರ")

            tts_ok = ready_client.post(
                "/v1/tts/synthesize",
                headers={"Authorization": "Bearer ok_tok"},
                json={"text": "Keep gauze dry.", "language_code": "en", "speed": 0.9},
            )
            self.assertEqual(tts_ok.status_code, 200)
            self.assertEqual(tts_ok.headers["content-type"], "audio/wav")
            self.assertTrue(tts_ok.content.startswith(b"RIFF"))
        finally:
            if old_token is not None:
                os.environ["HF_TOKEN"] = old_token


if __name__ == "__main__":
    unittest.main()

