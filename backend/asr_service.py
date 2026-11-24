"""Optional real multilingual ASR adapters for AI4Bharat IndicConformer and Bodhan AI Indic-Transcribe-Core.

Never simulates transcriptions or fabricates outputs when dependencies or HF_TOKEN are absent.
"""

from __future__ import annotations

import io
import os
import sys
import time
from dataclasses import dataclass
from typing import Any, Dict, List

from security import get_huggingface_token

SUPPORTED_ASR_MODELS: Dict[str, str] = {
    "indic_conformer_remote": "ai4bharat/indic-conformer-600m-multilingual",
    "indic_transcribe_core_remote": os.getenv(
        "INDIC_TRANSCRIBE_MODEL_REF", "spark-ux/indic-transcribe-core"
    ),
}

IN22_LANG_CODES = frozenset({
    "as", "bn", "brx", "doi", "gu", "hi", "kn", "ks", "kok", "mai", "ml",
    "mni", "mr", "ne", "or", "pa", "sa", "sat", "sd", "ta", "te", "ur",
})


class ModelUnavailableError(RuntimeError):
    """Raised when model packages, weights, or HF_TOKEN are unavailable."""


@dataclass(frozen=True)
class AsrResult:
    provider_id: str
    model_ref: str
    transcript: str
    language_code: str
    latency_ms: int


def _import_asr_runtime():
    try:
        import soundfile as sf  # type: ignore
        import torch  # type: ignore
        import torchaudio  # type: ignore
        from transformers import AutoModel, AutoProcessor, pipeline  # type: ignore
        return sf, torch, torchaudio, AutoModel, AutoProcessor, pipeline
    except ImportError as exc:
        raise ModelUnavailableError(
            "ASR runtime dependencies (torch, torchaudio, transformers, soundfile) are not installed on this host."
        ) from exc


class MultilingualAsrEngine:
    """Lazy-loading manager for genuine Hugging Face ASR inference."""

    def __init__(self) -> None:
        self._loaded_models: Dict[str, Any] = {}

    @staticmethod
    def capabilities() -> List[Dict[str, object]]:
        hf_token_present = get_huggingface_token() is not None
        deps_installed = True
        try:
            _import_asr_runtime()
        except ModelUnavailableError:
            deps_installed = False

        ready = hf_token_present and deps_installed
        reason = (
            "Ready for Hugging Face inference"
            if ready
            else "Disabled until HF_TOKEN and torch/torchaudio/transformers/soundfile are provisioned"
        )
        return [
            {
                "provider_id": provider_id,
                "model_ref": model_ref,
                "license": "MIT" if provider_id == "indic_conformer_remote" else "Bodhan AI Open Model License",
                "configured": ready,
                "status_reason": reason,
            }
            for provider_id, model_ref in SUPPORTED_ASR_MODELS.items()
        ]

    def transcribe(
        self,
        provider_id: str,
        audio_bytes: bytes,
        language_code: str,
    ) -> AsrResult:
        if provider_id not in SUPPORTED_ASR_MODELS:
            raise ValueError(f"Unsupported ASR provider_id '{provider_id}'.")

        hf_token = get_huggingface_token()
        if not hf_token:
            raise ModelUnavailableError(
                "HF_TOKEN environment variable is missing; remote ASR inference is disabled."
            )

        sf, torch, torchaudio, AutoModel, _, pipeline = _import_asr_runtime()
        model_ref = SUPPORTED_ASR_MODELS[provider_id]
        started = time.perf_counter()

        audio_np, sample_rate = sf.read(io.BytesIO(audio_bytes), dtype="float32")
        if hasattr(audio_np, "ndim") and audio_np.ndim > 1:
            audio_np = audio_np.mean(axis=1)

        if provider_id == "indic_conformer_remote":
            lang = (language_code or "hi").split("-")[0].lower()
            if lang == "en":
                raise ValueError(
                    "ai4bharat/indic-conformer-600m-multilingual covers the 22 scheduled Indian languages; "
                    "use Android SpeechRecognizer or Indic-Transcribe-Core for Indian English / code-mixed speech."
                )
            if lang not in IN22_LANG_CODES:
                raise ValueError(f"Unsupported language '{language_code}' for IndicConformer.")

            model = self._loaded_models.get(provider_id)
            if model is None:
                model = AutoModel.from_pretrained(
                    model_ref,
                    token=hf_token,
                    trust_remote_code=True,
                )
                model.eval()
                self._loaded_models[provider_id] = model
            waveform = torch.tensor(audio_np, dtype=torch.float32).unsqueeze(0)
            if sample_rate != 16000:
                waveform = torchaudio.functional.resample(waveform, orig_freq=sample_rate, new_freq=16000)
            with torch.no_grad():
                transcript = str(model(waveform, lang, "rnnt"))
        else:
            # Bodhan AI Indic-Transcribe-Core uses repository-packaged IndicTranscribe or HF pipeline fallback
            loaded = self._loaded_models.get(provider_id)
            if loaded is None:
                try:
                    from huggingface_hub import snapshot_download  # type: ignore

                    model_dir = snapshot_download(model_ref, token=hf_token)
                    if model_dir not in sys.path:
                        sys.path.insert(0, model_dir)
                    from indic_transcribe import IndicTranscribe  # type: ignore

                    loaded = ("indic_transcribe", IndicTranscribe.from_pretrained(model_dir))
                except ImportError:
                    loaded = (
                        "hf_pipeline",
                        pipeline(
                            task="automatic-speech-recognition",
                            model=model_ref,
                            token=hf_token,
                            trust_remote_code=True,
                        ),
                    )
                except Exception as exc:
                    raise ModelUnavailableError(
                        f"Unable to initialize {model_ref}: {exc}"
                    ) from exc
                self._loaded_models[provider_id] = loaded

            kind, engine = loaded
            lang = (language_code or "hi").split("-")[0].lower()
            if kind == "indic_transcribe":
                transcript = str(engine({"array": audio_np, "sampling_rate": sample_rate}, lang=lang))
            else:
                output = engine({"array": audio_np, "sampling_rate": sample_rate})
                transcript = str(output.get("text", "") if isinstance(output, dict) else output)

        elapsed_ms = int((time.perf_counter() - started) * 1000)
        return AsrResult(
            provider_id=provider_id,
            model_ref=model_ref,
            transcript=transcript.strip(),
            language_code=language_code,
            latency_ms=elapsed_ms,
        )
