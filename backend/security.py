"""Security, validation, Firebase ID token & App Check verification, rate limiting, and privacy-safe logging."""

from __future__ import annotations

import hashlib
import logging
import os
import struct
import time
from collections import defaultdict, deque
from dataclasses import dataclass
from typing import Callable, Deque, Dict, Optional

MAX_AUDIO_BYTES = 5 * 1024 * 1024  # 5 MB
MAX_AUDIO_DURATION_SECONDS = 180
MAX_TTS_TEXT_CHARS = 1200

ALLOWED_AUDIO_MIME_TYPES = frozenset({
    "audio/wav",
    "audio/x-wav",
    "audio/wave",
    "audio/mpeg",
    "audio/mp4",
    "audio/ogg",
    "audio/flac",
    "audio/webm",
})


class AuthError(Exception):
    """Raised when Firebase ID token or App Check verification fails."""


class ValidationError(Exception):
    """Raised when upload payload fails validation."""

    def __init__(self, message: str, status_code: int = 400) -> None:
        super().__init__(message)
        self.status_code = status_code


class RateLimitError(Exception):
    """Raised when a caller exceeds the per-UID rate limit."""


@dataclass(frozen=True)
class AuthenticatedCaller:
    uid: str
    email_verified: bool = False


def hash_uid_for_log(uid: str) -> str:
    """One-way truncated SHA-256 digest so logs never carry raw UIDs or PHI."""
    digest = hashlib.sha256(uid.encode("utf-8")).hexdigest()
    return f"u_{digest[:12]}"


def log_privacy_safe_event(
    logger: logging.Logger,
    event: str,
    uid: Optional[str] = None,
    provider_id: Optional[str] = None,
    language: Optional[str] = None,
    status_code: int = 200,
    duration_ms: int = 0,
) -> None:
    """Log operational telemetry without audio, transcripts, tokens, or PHI."""
    uid_tag = hash_uid_for_log(uid) if uid else "anonymous"
    logger.info(
        "event=%s caller=%s provider=%s lang=%s status=%d latency_ms=%d",
        event,
        uid_tag,
        provider_id or "-",
        language or "-",
        status_code,
        duration_ms,
    )


def get_huggingface_token() -> Optional[str]:
    """Read Hugging Face credentials solely from server environment."""
    token = os.getenv("HF_TOKEN", "").strip()
    return token or None


def is_app_check_required() -> bool:
    """Whether X-Firebase-AppCheck header enforcement is enabled on this server."""
    return os.getenv("REQUIRE_APP_CHECK", "false").strip().lower() in {"1", "true", "yes"}


class FirebaseTokenVerifier:
    """Verifies Firebase ID tokens via firebase-admin (fail-closed if unavailable)."""

    def __init__(
        self,
        verifier_fn: Optional[Callable[[str], Dict[str, object]]] = None,
    ) -> None:
        self._verifier_fn = verifier_fn

    def verify_bearer_header(self, authorization_header: Optional[str]) -> AuthenticatedCaller:
        if not authorization_header:
            raise AuthError("Missing Authorization header.")
        parts = authorization_header.strip().split(" ", 1)
        if len(parts) != 2 or parts[0].lower() != "bearer" or not parts[1].strip():
            raise AuthError("Invalid Bearer authorization format.")
        id_token = parts[1].strip()

        if self._verifier_fn is not None:
            claims = self._verifier_fn(id_token)
        else:
            claims = self._verify_with_firebase_admin(id_token)

        uid = str(claims.get("uid") or claims.get("sub") or "").strip()
        if not uid:
            raise AuthError("Verified Firebase token missing subject UID.")
        return AuthenticatedCaller(
            uid=uid,
            email_verified=bool(claims.get("email_verified", False)),
        )

    @staticmethod
    def _verify_with_firebase_admin(id_token: str) -> Dict[str, object]:
        try:
            import firebase_admin
            from firebase_admin import auth as firebase_auth
        except ImportError as exc:
            raise AuthError(
                "firebase-admin is not installed on this server; cannot verify Firebase ID tokens."
            ) from exc

        if not firebase_admin._apps:
            # Uses GOOGLE_APPLICATION_CREDENTIALS or ADC when running in Cloud Run / GCE.
            firebase_admin.initialize_app()

        try:
            decoded = firebase_auth.verify_id_token(id_token, check_revoked=False)
            return dict(decoded)
        except Exception as exc:
            raise AuthError("Invalid or expired Firebase ID token.") from exc


class FirebaseAppCheckVerifier:
    """Verifies X-Firebase-AppCheck tokens when REQUIRE_APP_CHECK is enabled."""

    def __init__(
        self,
        required: Optional[bool] = None,
        verifier_fn: Optional[Callable[[str], Dict[str, object]]] = None,
    ) -> None:
        self._required = required
        self._verifier_fn = verifier_fn

    @property
    def required(self) -> bool:
        return is_app_check_required() if self._required is None else self._required

    def verify_app_check_header(self, app_check_token: Optional[str]) -> None:
        if not self.required:
            return
        clean = (app_check_token or "").strip()
        if not clean:
            raise AuthError("Missing X-Firebase-AppCheck header.")
        if self._verifier_fn is not None:
            claims = self._verifier_fn(clean)
            if not claims or not claims.get("app_id"):
                raise AuthError("Invalid Firebase App Check claims.")
            return
        self._verify_with_firebase_admin(clean)

    @staticmethod
    def _verify_with_firebase_admin(app_check_token: str) -> Dict[str, object]:
        try:
            import firebase_admin
            from firebase_admin import app_check as firebase_app_check
        except ImportError as exc:
            raise AuthError(
                "firebase-admin app_check module unavailable; cannot verify App Check token."
            ) from exc

        if not firebase_admin._apps:
            firebase_admin.initialize_app()

        try:
            decoded = firebase_app_check.verify_token(app_check_token)
            return dict(decoded)
        except Exception as exc:
            raise AuthError("Invalid or expired Firebase App Check token.") from exc


class SlidingWindowRateLimiter:
    """Per-UID sliding window rate limiter."""

    def __init__(
        self,
        max_requests: int = 20,
        window_seconds: int = 60,
        clock: Optional[Callable[[], float]] = None,
    ) -> None:
        self.max_requests = max_requests
        self.window_seconds = window_seconds
        self._clock = clock or time.monotonic
        self._buckets: Dict[str, Deque[float]] = defaultdict(deque)

    def check_and_consume(self, uid: str) -> None:
        now = self._clock()
        cutoff = now - self.window_seconds
        bucket = self._buckets[uid]
        while bucket and bucket[0] <= cutoff:
            bucket.popleft()
        if len(bucket) >= self.max_requests:
            raise RateLimitError(
                f"Rate limit exceeded: max {self.max_requests} requests per {self.window_seconds}s."
            )
        bucket.append(now)


def parse_wav_duration_seconds(audio_bytes: bytes) -> Optional[float]:
    """Parse canonical RIFF/WAVE header duration without decoding audio samples."""
    if len(audio_bytes) < 44:
        raise ValidationError("Corrupt WAV header: fewer than 44 bytes.", status_code=400)
    if audio_bytes[:4] != b"RIFF" or audio_bytes[8:12] != b"WAVE":
        raise ValidationError("Invalid RIFF/WAVE header.", status_code=400)

    offset = 12
    byte_rate: Optional[int] = None
    data_size: Optional[int] = None

    while offset + 8 <= len(audio_bytes):
        chunk_id = audio_bytes[offset:offset + 4]
        chunk_size = struct.unpack_from("<I", audio_bytes, offset + 4)[0]
        chunk_start = offset + 8
        if chunk_id == b"fmt " and chunk_size >= 16 and chunk_start + 16 <= len(audio_bytes):
            byte_rate = struct.unpack_from("<I", audio_bytes, chunk_start + 8)[0]
        elif chunk_id == b"data":
            data_size = chunk_size
            break
        padded = chunk_size + (chunk_size % 2)
        offset = chunk_start + padded

    if not byte_rate or byte_rate <= 0 or data_size is None:
        raise ValidationError("Malformed WAV fmt/data chunks.", status_code=400)
    return float(data_size) / float(byte_rate)


def validate_audio_upload(
    audio_bytes: bytes,
    content_type: Optional[str],
    declared_duration_seconds: Optional[int] = None,
) -> float:
    """Validate audio MIME type, byte size (<= 5MB), and duration (<= 180s)."""
    normalized_mime = (content_type or "").split(";", 1)[0].strip().lower()
    if normalized_mime not in ALLOWED_AUDIO_MIME_TYPES:
        raise ValidationError(
            f"Unsupported audio MIME type '{normalized_mime or 'unknown'}'.",
            status_code=400,
        )

    if not audio_bytes:
        raise ValidationError("Empty audio upload.", status_code=400)

    if len(audio_bytes) > MAX_AUDIO_BYTES:
        raise ValidationError(
            f"Audio exceeds {MAX_AUDIO_BYTES // (1024 * 1024)} MB upload limit.",
            status_code=413,
        )

    if declared_duration_seconds is not None:
        if declared_duration_seconds < 0:
            raise ValidationError("Duration cannot be negative.", status_code=400)
        if declared_duration_seconds > MAX_AUDIO_DURATION_SECONDS:
            raise ValidationError(
                f"Audio duration exceeds {MAX_AUDIO_DURATION_SECONDS} seconds.",
                status_code=400,
            )

    if normalized_mime in {"audio/wav", "audio/x-wav", "audio/wave"}:
        duration_sec = parse_wav_duration_seconds(audio_bytes) or 0.0
        if duration_sec > MAX_AUDIO_DURATION_SECONDS:
            raise ValidationError(
                f"WAV audio duration ({duration_sec:.1f}s) exceeds {MAX_AUDIO_DURATION_SECONDS}s limit.",
                status_code=400,
            )
        return duration_sec

    return float(declared_duration_seconds or 0)
