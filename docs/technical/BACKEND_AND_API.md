# VoxCare — Backend & API Documentation

## 1. Deployment Status (Important)

The Python FastAPI voice microservice located in `/backend` is **IMPLEMENTED AND UNIT-TESTED IN CODE, BUT NOT DEPLOYED**.

- In the Android client, `VoxPreferencesStore.DEFAULT_REMOTE_VOICE_URL` is `""` (empty string).
- Unless a user/administrator deploys `/backend` to an HTTPS GPU host (such as Cloud Run with NVIDIA L4 or a GCE GPU VM) and configures its HTTPS URL in Settings, the Android app never calls `/v1/*` or `/voice/*` and operates strictly with Android `SpeechRecognizer`, Android `TextToSpeech`, and Firebase (Auth, Firestore, App Check, Firebase AI Logic).
- If the backend container starts without `HF_TOKEN` or without ML libraries (`torch`, `torchaudio`, `transformers`, `soundfile`), inference endpoints fail closed with **`HTTP 503`** rather than returning synthetic transcripts or audio.

---

## 2. Backend File Architecture (`/backend`)

| File | Responsibility |
|---|---|
| `main.py` | `VoiceBackendController` + `create_app()` FastAPI app, multipart/JSON request parsing, async 25s timeout handling, `HTTP 400/401/413/429/503/504` error mapping |
| `security.py` | Firebase ID token verification (`FirebaseTokenVerifier`), Firebase App Check verification (`FirebaseAppCheckVerifier`), `SlidingWindowRateLimiter` (20 req / 60s per UID), audio MIME/size/WAV-duration validation, truncated SHA-256 UID log hashing |
| `asr_service.py` | Lazy Hugging Face model loader (`MultilingualAsrEngine`) for `ai4bharat/indic-conformer-600m-multilingual` (CTC/RNNT, 16 kHz resample) and `spark-ux/indic-transcribe-core` (`AutoModelForSpeechSeq2Seq`) |
| `tts_service.py` | Lazy Hugging Face loader (`Maya2TtsEngine`) for `maya-research/maya2-native` (24 kHz mono PCM WAV) |
| `Dockerfile` | `python:3.11-slim` + `libsndfile1` + `ffmpeg` + `curl`, non-root user `voxcare`, port `8080`, `/health` Docker healthcheck |
| `requirements.txt` / `requirements-test.txt` | Runtime pins (`fastapi`, `uvicorn`, `firebase-admin`, `torch`, `torchaudio`, `transformers`, `huggingface_hub`, `soundfile`, etc.) and lightweight test runner pins |

---

## 3. HTTP API Reference

### 3.1 `GET /health` & `GET /voice/health`
- **Auth**: Public liveness probe.
- **Response (`200 OK`)**:
```json
{
  "status": "ok",
  "service": "voxcare-voice-backend",
  "asr_providers": ["indic_conformer_remote", "indic_transcribe_core_remote"],
  "tts_provider": "maya2_remote_tts",
  "app_check_required": true
}
```

### 3.2 `GET /health/ready`
- **Auth**: Public readiness probe (also probed from Android `IntegrationStatusScreen` via `VoxVoiceManager.probeRemoteVoiceHealth()`).
- **Behavior**: Checks `HF_TOKEN` presence and whether `torch`, `torchaudio`, `transformers`, and `soundfile` are importable.
- **Response (`200 OK`)**:
  - `status`: `"ready"` or `"degraded_unconfigured"`
  - `asr_ready`: `boolean`
  - `tts_ready`: `boolean`
  - `hf_token_configured`: `boolean`
  - `detail`: Human-readable availability explanation

### 3.3 `GET /v1/capabilities`
- **Headers**:
  - `Authorization: Bearer <firebase-id-token>` (required)
  - `X-Firebase-AppCheck: <app-check-token>` (required when `REQUIRE_APP_CHECK=true`, default `true`)
- **Response (`200 OK`)**: Lists `authenticated_uid_hash` (`u_<12-char SHA256>`), `app_check_required`, `max_audio_bytes` (`5242880`), `max_audio_seconds` (`180`), `asr_providers`, `tts_provider`.

### 3.4 `POST /v1/asr/transcribe` (alias: `POST /voice/transcribe`)
- **Headers**: `Authorization: Bearer <token>`, optional/required `X-Firebase-AppCheck: <token>`.
- **Content-Type**: `multipart/form-data`
  - `provider_id`: `"indic_conformer_remote"` or `"indic_transcribe_core_remote"`
  - `language_code`: 2–3 char VoxCare code (e.g., `"kn"`, `"hi"`, `"en"`, `"mr"`)
  - `audio`: File (`<= 5 MB`; allowed MIME types: `audio/wav`, `audio/x-wav`, `audio/wave`, `audio/pcm`, `audio/mp4`, `audio/m4a`, `audio/mpeg`, `audio/ogg`, `audio/flac`, `audio/webm`; WAV RIFF duration validated `<= 180s`)
  - `model_id` (optional form field)
- **Response (`200 OK`)**:
```json
{
  "provider_id": "indic_conformer_remote",
  "model_id": "ai4bharat/indic-conformer-600m-multilingual",
  "transcript": "...",
  "language_code": "kn",
  "latency_ms": 420
}
```
- **Error Codes**: `400` (bad MIME / invalid WAV / unsupported provider), `401` (invalid token/App Check), `413` (`> 5 MB`), `429` (rate limit `> 20 req / 60s` per UID), `503` (missing `HF_TOKEN` or ML deps), `504` (`> 25s` inference timeout).

### 3.5 `POST /v1/tts/synthesize` (alias: `POST /voice/speak`)
- **Headers**: `Authorization: Bearer <token>`, optional/required `X-Firebase-AppCheck: <token>`.
- **Content-Type**: `application/json`
```json
{
  "text": "Wash your hands before changing the sterile gauze.",
  "language_code": "en",
  "speed": 0.9
}
```
  - `text`: non-empty, `<= 1200` characters (`MAX_TTS_CHARS`)
  - `language_code`: must be in `{"en", "hi", "kn", "ta", "te", "ml", "mr", "gu", "bn", "pa", "or", "as"}`
  - `speed`: clamped to `0.75..1.25`
- **Response (`200 OK`)**: Binary `audio/wav` (`24 kHz`, 16-bit mono PCM) with header `X-Model-Ref: maya-research/maya2-native` and `X-Latency-Ms`.
- **Known Limitation in `backend/tts_service.py`**: Although `main.py` clamps `speed` to `[0.75, 1.25]` and passes it to `Maya2TtsEngine.synthesize(text, language_code, speed)`, `Maya2TtsEngine.synthesize()` currently calls `self._loaded(text)` without passing `speed` or applying waveform time-stretching. Therefore, playback speed adjustment is currently functional only on Android's local `TextToSpeech` engine, not inside Maya 2 remote synthesis.

---

## 4. Client-Side Remote Integration Details
- **Android Clients**: `RemoteFastApiAsrProvider` (`VoxAsrProviders.kt`) and `Maya2RemoteTtsProvider` (`VoxTtsProviders.kt`) enforce `VoxPreferencesStore.isValidRemoteBackendUrl(url)` requiring strict `https://` URLs with no blank/query/fragment/userinfo bypasses.
- **Wispr Flow**: `WisprFlowPartnerAsrProvider` intentionally rejects calls with `UnsupportedOperationException` because Wispr Flow's Voice Interface API requires enterprise partner provisioning at `platform.wisprflow.ai`.
