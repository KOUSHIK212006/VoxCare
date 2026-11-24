# VoxCare — Testing & Performance Report

## 1. Automated Verification Summary

All tests listed below were executed after the final Phase 13 optimizations and fixes.

### 1.1 Android Local JVM & Robolectric Suite (`gradle :app:testDebugUnitTest --rerun-tasks`)
- **Result**: **81 / 81 passed** (0 failures, 0 errors, 0 skipped) — `BUILD SUCCESSFUL`
- **`compile_applet`**: **PASSED** (`Build succeeded - the applet is compiled`)

| Test Suite | Tests | Passed | Scope Covered |
|---|---:|---:|---|
| `ExampleRobolectricTest` | 4 | 4 | 4-step onboarding, multilingual red flags, config IDs, home dashboard hierarchy |
| `ExampleUnitTest` | 1 | 1 | Baseline JVM sanity check |
| `MultilingualVoiceEvaluationTest` | 30 | 30 | Kannada/Hindi/English/Tamil/Kanglish/Hinglish Q&A, offline cache, caregiver sharing, clinician portal, medication gate, 23 languages, UI Compose Robolectric tests |
| `NearbyCareRedirectionTest` | 6 | 6 | Maps intent URLs, permission denial fallback, missing browser/Maps resilience |
| `Phase8ValidationRegressionTest` | 4 | 4 | Revoked TTS safety gate, least-privilege manifest + HTTPS backend check, deterministic retry queue, hackathon demo seed |
| `Phase9ReleaseReadinessTest` | 6 | 6 | `VoxConfigValidator` (fixture + unconfigured checks), Auth screen, Integration Status screen (dark/high-contrast Kannada), voice manager error mapping, URL validator |
| `Phase10IntegrationValidationTest` | 3 | 3 | Verified package (`com.aistudio.applet.akqjns`), named DB, App Check, fresh-clone fixture + strict missing-Firebase checks, revoked plan & red-flag guardrails |
| `Phase13OptimizationTest` | 7 | 7 | Antibiotic repair, conflicting n-best flag without overwrite, 2-char code-mix & Marathi LID, low-confidence ambiguity, TTS preparation & chunking, clause-level negation filter, cross-lingual retrieval with `\p{M}` Indic tokenization, dosage hallucination guard |
| `SpeechAccuracyEvaluationTest` | 7 | 7 | 8-case offline benchmark, 12-case extended multilingual benchmark, 12-case Phase 13 stress benchmark, homophone guards, unprovisioned remote ASR skip verification |
| `VoxCareEndToEndFlowsTest` | 13 | 13 | Post-processing, timeline, verified Rx reminder gating, consent team invites/revocation, TTS readiness, consented audio cleanup, backup rules |
| **Total** | **81** | **81** | **100% Pass Rate** |

### 1.2 Python Optional Backend Suite (`./backend/setup_test_env.sh` -> `backend/.venv/bin/python -m unittest discover -s backend/tests -v`)
- **Result**: **9 tests executed — 9 passed, 0 skipped** (`OK` in `1.020s`).
- **Passed (9)**: `FastAPI TestClient` full route coverage (`/health`, `/voice/health`, `/health/ready`, `/v1/capabilities`, `/v1/asr/transcribe`, `/voice/transcribe`, `/v1/tts/synthesize`, `/voice/speak`), Firebase Bearer token rejection (`401`), App Check enforcement (`401`), audio MIME/size/WAV-duration rejection (`400`/`413`), per-UID rate limit (`429`), fail-closed `503` when `HF_TOKEN`/ML weights absent, invalid provider / empty TTS (`400`) & async timeout (`504`), readiness status, privacy-safe SHA-256 UID logging.

### 1.3 Firestore Rules Emulator Suite (`firestore.test.js`)
- **Status**: **NOT EXECUTED IN THIS CONTAINER** (requires Firebase Firestore Emulator + Node `@firebase/rules-unit-testing` runtime). Rules (`firestore.rules`, 970 lines) were deployed via Firebase setup tooling.

---

## 2. Local Speech & NLP Optimization Benchmarks (Baseline vs. Optimized)

> **Important Scope Note**: `VoxSpeechAccuracyEvaluator` evaluates deterministic text post-processing, unit normalization, and language identification on scripted noisy ASR fixture strings (`BenchmarkExecutionMode.SIMULATED_TEXT_POSTPROCESS`), **not** live acoustic audio from a physical microphone. Live device ASR WER, GPU inference latency, and model RAM footprints are **`NOT MEASURED`** in this headless container.

### 2.1 Original 8-Case Offline Speech Benchmark (`defaultBenchmarkCases`)
| Metric | Pre-Optimization Baseline | Post-Optimization | Delta |
|---|---:|---:|---|
| **Raw WER** | `0.343` | `0.343` | Unchanged (input fixture) |
| **Cleaned WER** | `0.035` | `0.035` | Maintained (`-89.8%` vs raw) |
| **Raw CER** | `0.112` | `0.112` | Unchanged |
| **Cleaned CER** | `0.030` | `0.030` | Maintained (`-73.2%` vs raw) |
| **Medical Term Accuracy** | `100.0%` | `100.0%` | Maintained |
| **Language ID Accuracy** | `100.0%` (8/8) | `100.0%` (8/8) | Maintained |
| **Avg Post-Process Latency** | `8.38 ms` (JVM cold) | `0.00–8.25 ms` (warm/cold) | Sub-10 ms |

### 2.2 Phase 13 Stress Benchmark (`phase13StressBenchmarkCases` — 12 Harder Clinical/Code-Mix Cases)
| Metric | Pre-Optimization Baseline | Post-Optimization | Delta |
|---|---:|---:|---|
| **Raw WER** | `0.275` | `0.275` | Unchanged (input fixture) |
| **Cleaned WER** | `0.162` | `0.000` | **`-0.162` (`-100%` relative reduction)** |
| **Raw CER** | `0.072` | `0.072` | Unchanged |
| **Cleaned CER** | `0.023` | `0.000` | **`-0.023` (`-100%` relative reduction)** |
| **Medical Term Accuracy** | `100.0%` | `100.0%` | Maintained |
| **Language ID Accuracy** | `91.7%` (11/12; Marathi misclassified as Hindi) | **`100.0%` (12/12)** | **`+8.3%`** |
| **Avg Post-Process Latency** | `0.92 ms` | `0.00–3.50 ms` | Sub-5 ms |

#### Per-Case Stress Benchmark Improvements
- `p13_en_cefu_dosage_1`: `cefu roxime 500mg` → `Cefuroxime 500 mg.` (**WER `0.500 -> 0.000`**; Baseline was `0.375`)
- `p13_en_peroxide_gauze_2`: `hydro gen peroxide ... cell line ... steril goze` → `Do not use hydrogen peroxide, just use normal saline and sterile gauze.` (**WER `0.583 -> 0.000`**; Baseline was `0.250`)
- `p13_en_negation_temp_3`: `98.6f ... sweling ... stiches` → `98.6 °F ... swelling ... stitches.` (**WER `0.308 -> 0.000`**; Baseline was `0.154`)
- `p13_kanglish_med_5`: `maatre 500mg togo` → `... maatre 500 mg togo?` (**WER `0.222 -> 0.000`**; Baseline was `0.222`)
- `p13_hinglish_med_6`: `diclo fenac 50mg` → `... diclofenac 50 mg?` (**WER `0.333 -> 0.000`**; Baseline was `0.250`)
- `p13_hinglish_temp_7`: `99.1f` → `99.1 °F` (**WER `0.143 -> 0.000`**; Baseline was `0.143`)
- `p13_kn_mixed_short_8`: `ನನ್ನ BP ಇದೆಯಾ` → detected `Kanglish (kn + en)` with `isCodeMixed = true` (previously missed 2-char `BP` Latin token)
- `p13_mr_native_10`: `जखमेवर पट्टी रोज बदलावी का आणि डॉक्टरांना कधी भेटावे` → fixed `hi -> mr` misclassification (**`mr -> mr` `ok=true`**)
- `p13_en_aug_azith_11`: `ogmentin 625mg ... azythromycin ... infecshun` → `Take augmentin 625 mg and azithromycin around wound infection.` (**WER `0.667 -> 0.000`**; Baseline was `0.444`)
- `p13_en_negation_saline_12`: `cell line ... steril dresing` → `... saline rinse and sterile dressing.` (**WER `0.400 -> 0.000`**; Baseline was `0.100`)

---

## 3. Unmeasured / Hardware-Dependent Metrics (`NOT MEASURED`)
- Real-world acoustic WER on live noisy clinic/home microphone recordings (Android `SpeechRecognizer` depends on device OEM & installed offline/cloud speech packs).
- Live Gemini (`gemini-3.8-flash`) round-trip streaming latency, token throughput, and App Check token exchange latency.
- Optional FastAPI GPU inference latency, cold-start duration, and VRAM usage for `ai4bharat/indic-conformer-600m-multilingual`, `spark-ux/indic-transcribe-core`, and `maya-research/maya2-native` (**NOT DEPLOYED**).
- Android APK peak RAM / battery consumption under sustained physical recording sessions.
