"""Optional remote TTS adapter for maya-research/maya2-native.

Returns TtsUnavailableError (503) whenever dependencies or HF_TOKEN are absent.
Never fabricates audio bytes.
"""

from __future__ import annotations

import io
import os
import time
from dataclasses import dataclass
from typing import Dict

from security import get_huggingface_token

MAYA2_MODEL_REF = os.getenv("MAYA2_MODEL_REF", "maya-research/maya2-native")

# Documented languages on maya-research/maya2-native (English + 11 Indian languages, Apache-2.0)
MAYA2_SUPPORTED_LANGUAGES = frozenset({
    "en", "as", "bn", "gu", "hi", "kn", "ml", "mr", "or", "pa", "ta", "te",
})


class TtsUnavailableError(RuntimeError):
    """Raised when Maya 2 TTS model dependencies or HF_TOKEN are missing."""


@dataclass(frozen=True)
class TtsResult:
    provider_id: str
    model_ref: str
    wav_bytes: bytes
    sample_rate: int
    latency_ms: int


def _import_tts_runtime():
    try:
        import soundfile as sf  # type: ignore
        import torch  # type: ignore
        from transformers import AutoModelForCausalLM, AutoTokenizer  # type: ignore
        return sf, torch, AutoModelForCausalLM, AutoTokenizer
    except ImportError as exc:
        raise TtsUnavailableError(
            "Maya 2 TTS runtime dependencies (torch, transformers, soundfile) are not installed."
        ) from exc


class Maya2TtsEngine:
    """Lazy-loading manager for optional maya2-native TTS synthesis."""

    def __init__(self) -> None:
        self._loaded = None

    @staticmethod
    def capability() -> Dict[str, object]:
        hf_token_present = get_huggingface_token() is not None
        deps_installed = True
        try:
            _import_tts_runtime()
        except TtsUnavailableError:
            deps_installed = False

        ready = hf_token_present and deps_installed
        return {
            "provider_id": "maya2_remote_tts",
            "model_ref": MAYA2_MODEL_REF,
            "license": "Apache-2.0",
            "supported_languages": sorted(MAYA2_SUPPORTED_LANGUAGES),
            "configured": ready,
            "status_reason": (
                "Ready for Hugging Face TTS synthesis"
                if ready
                else "Disabled until HF_TOKEN, torch/transformers/soundfile, and GPU runtime are provisioned"
            ),
        }

    def synthesize(self, text: str, language_code: str, speed: float = 0.9) -> TtsResult:
        base_lang = (language_code or "en").split("-")[0].lower()
        if base_lang not in MAYA2_SUPPORTED_LANGUAGES:
            raise ValueError(
                f"maya-research/maya2-native supports English and 11 Indian languages ({', '.join(sorted(MAYA2_SUPPORTED_LANGUAGES))}); "
                f"'{language_code}' is unsupported."
            )

        hf_token = get_huggingface_token()
        if not hf_token:
            raise TtsUnavailableError(
                "HF_TOKEN environment variable is missing; Maya 2 TTS is disabled."
            )
        sf, _, _, _ = _import_tts_runtime()
        started = time.perf_counter()

        try:
            from transformers import pipeline  # type: ignore
        except ImportError as exc:
            raise TtsUnavailableError("transformers pipeline unavailable.") from exc

        if self._loaded is None:
            try:
                self._loaded = pipeline(
                    task="text-to-speech",
                    model=MAYA2_MODEL_REF,
                    token=hf_token,
                    trust_remote_code=True,
                )
            except Exception as exc:
                raise TtsUnavailableError(
                    f"Unable to load {MAYA2_MODEL_REF}; verify maya3 runtime & GPU VRAM allocation ({exc})."
                ) from exc

        out = self._loaded(text)
        audio = out["audio"]
        sample_rate = int(out.get("sampling_rate", 24000))
        if hasattr(audio, "detach"):
            audio = audio.detach().cpu().numpy()

        buf = io.BytesIO()
        sf.write(buf, audio, sample_rate, format="WAV")
        elapsed_ms = int((time.perf_counter() - started) * 1000)
        return TtsResult(
            provider_id="maya2_remote_tts",
            model_ref=MAYA2_MODEL_REF,
            wav_bytes=buf.getvalue(),
            sample_rate=sample_rate,
            latency_ms=elapsed_ms,
        )
