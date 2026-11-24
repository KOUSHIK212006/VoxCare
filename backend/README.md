# VoxCare Optional Multilingual Voice Backend (FastAPI)

This backend provides authenticated remote endpoints for VoxCare's optional enhanced speech models when deployed on a GPU host with Hugging Face credentials:

- **Health & Readiness:**
  - `GET /health` & `GET /voice/health`
  - `GET /health/ready`
  - `GET /v1/capabilities`
- **ASR (`POST /v1/asr/transcribe` & alias `POST /voice/transcribe`):**
  - `indic_conformer_remote` -> `ai4bharat/indic-conformer-600m-multilingual` (MIT, 22 scheduled Indian languages)
  - `indic_transcribe_core_remote` -> `spark-ux/indic-transcribe-core` (~1B Canary-style FastConformer+Transformer, Bodhan AI Open Model License)
- **TTS (`POST /v1/tts/synthesize` & alias `POST /voice/speak`):**
  - `maya2_remote_tts` -> `maya-research/maya2-native` (Apache-2.0, English + 11 Indian languages, 24 kHz mono)

By default in the Android app, remote ASR and TTS are **disabled** (`remoteVoiceBackendUrl == ""`) so all speech recognition uses Android `SpeechRecognizer` + `VoxSpeechPostProcessor` and all speech synthesis uses Android `TextToSpeech` with zero unprovisioned network calls.

## Security & Privacy Controls
- **HTTPS Only:** Android enforces `https://` URLs (`VoxPreferencesStore.isValidRemoteBackendUrl`) and Cloud Run/GCE terminates TLS before forwarding to port 8080.
- **Firebase ID Token Authentication:** Every `/v1/*` and `/voice/transcribe` + `/voice/speak` request requires `Authorization: Bearer <firebase-id-token>` verified server-side via `firebase-admin`.
- **Firebase App Check Verification:** Set `REQUIRE_APP_CHECK=true` in production to enforce `X-Firebase-AppCheck` header verification via `firebase_admin.app_check.verify_token`.
- **Server-Side Hugging Face Credentials:** `HF_TOKEN` is read solely from server environment / Secret Manager (`os.getenv("HF_TOKEN")`) and is never bundled in Android APKs.
- **Validated Uploads:** Audio MIME allowlist (`audio/wav`, `audio/mp4`, `audio/mpeg`, `audio/ogg`, `audio/flac`, `audio/webm`), max upload `5 MB`, WAV RIFF/WAVE header parsing enforcing `<= 180s` duration.
- **Abuse & Resource Protection:** Per-UID sliding-window rate limiting (`20 req / 60s`) and `25s` async inference timeouts (`HTTP 504`).
- **Privacy-Safe Logging:** Logs record only truncated SHA-256 UID hashes, provider ID, language code, HTTP status, and latency. Transcripts, audio payloads, tokens, and PHI are never logged.
- **Honest Unconfigured Behavior:** Returns `HTTP 503` if `HF_TOKEN` or ML packages (`torch`, `torchaudio`, `transformers`, `soundfile`) are unavailable; never fabricates transcriptions or audio.

## Wispr Flow Official Integration Status
Wispr Flow's Android consumer app operates as an OS overlay (**Flow Bubble**) rather than an embeddable 3P library. Programmatic access requires an official **Wispr Flow Partner / Enterprise Voice Interface API** agreement (`platform.wisprflow.ai`, WebSocket `/ws` or REST `/api` accepting 16 kHz base64 WAV). VoxCare keeps `WisprFlowPartnerAsrProvider` disabled (`configured = false`) until official partner credentials are provisioned and never calls undocumented endpoints.

## GPU Hosting Evaluation
| Option | Hardware | Cold Start | Cost Profile | Recommendation |
|---|---|---|---|---|
| **Cloud Run with GPU** (`--gpu=1 --gpu-type=nvidia-l4`) | NVIDIA L4 (24 GB VRAM), 4–8 vCPU, 16–32 GiB RAM | ~15–35s without min-instances; `<2s` with `min-instances=1` | Scale-to-zero idle possible (pay-per-second when active) | **Recommended** for VoxCare production + hackathon burst traffic (`us-central1` / `asia-south1` where L4 quota is enabled). |
| **GCE VM** (`g2-standard-4` L4 or `n1-standard-4 + T4 16 GB`) | Dedicated GPU VM behind HTTPS Load Balancer / Cloud Armor | Warm daemon (`<500ms`) | Fixed 24/7 hourly compute + static IP/LB cost | Good for sustained clinic deployments needing pinned model weights in VRAM. |
| **CPU-Only Cloud Run** (no GPU) | 4 vCPU, 8 GiB RAM | ~5–10s | Low | Only suitable for lightweight `IndicConformer` testing on short clips; unsuitable for ~1B `Indic-Transcribe-Core` or low-latency `maya2-native`. Keep remote ASR/TTS disabled unless GPU is provisioned. |

## Build, Deploy & Verify (Requires Active GCP Project + GPU Quota)

```bash
# 1. Local development / FastAPI route tests (reproducible isolated venv)
chmod +x backend/setup_test_env.sh
./backend/setup_test_env.sh
# Or run directly once created:
backend/.venv/bin/python -m unittest discover -s backend/tests -v

# Standard dependency-free unit tests without venv:
cd backend
python3 -m unittest discover -s tests -v

# 2. Build and push container image
export PROJECT_ID="<your-gcp-project-id>"
export REGION="asia-south1"
docker build -t "${REGION}-docker.pkg.dev/${PROJECT_ID}/voxcare/voice-backend:v1" ./backend
docker push "${REGION}-docker.pkg.dev/${PROJECT_ID}/voxcare/voice-backend:v1"

# 3. Store HF_TOKEN in Secret Manager (never pass raw secrets in git)
printf '%s' "$HF_TOKEN" | gcloud secrets create voxcare-hf-token --data-file=-

# 4. Deploy to Cloud Run (L4 GPU, private secrets, unauthenticated=false or App Check + ID token)
gcloud run deploy voxcare-voice-backend \
  --image "${REGION}-docker.pkg.dev/${PROJECT_ID}/voxcare/voice-backend:v1" \
  --region "${REGION}" \
  --cpu 4 --memory 16Gi \
  --gpu 1 --gpu-type nvidia-l4 \
  --set-env-vars "REQUIRE_APP_CHECK=true,INFERENCE_TIMEOUT_SECONDS=25.0" \
  --set-secrets "HF_TOKEN=voxcare-hf-token:latest" \
  --concurrency 4 --timeout 60

# 5. Verify health endpoint (expects status=ok)
curl -fsS https://<deployed-service-url>/voice/health | jq .
```

## Rollback Plan
```bash
# List recent Cloud Run revisions
gcloud run revisions list --service voxcare-voice-backend --region "${REGION}"

# Roll back 100% of traffic to previous known-good revision
gcloud run services update-traffic voxcare-voice-backend \
  --region "${REGION}" \
  --to-revisions "<previous-revision>=100"
```
In the Android app, clearing `Remote Voice Backend URL` in Settings immediately switches all users back to `AndroidSpeechRecognizerAsrProvider` + on-device `TextToSpeech` with zero backend dependency.
