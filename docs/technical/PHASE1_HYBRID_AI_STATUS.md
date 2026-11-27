# Phase 1 Hybrid AI Status

## Implemented boundary

- `VoxAiProvider` accepts a complete request containing the already-built prompt and the exact eligible clinical evidence used by the deterministic validator.
- `GeminiProvider` adapts the existing Firebase AI Logic stream, buffers it to completion, and returns no partial output.
- `VoxAiProviderManager` keeps Gemini primary and attempts local only when Gemini reports a typed network, timeout, or quota failure. Cancellation and all other errors propagate without local retry.
- `LocalLlmProvider` currently reports model unavailable. It does not fabricate output. Q&A output from either provider still passes `ClinicalResponseValidator`; an invalid Gemini response becomes the existing safe fallback and is never sent to local inference.
- Structured voice-note generation remains on its separate Gemini JSON-schema/offline deterministic path.

## LiteRT-LM and model investigation (2026-11-26)

The official LiteRT-LM Android guide documents the Kotlin API and the Maven coordinate `com.google.ai.edge.litertlm:litertlm-android`. It also requires background engine initialization, explicit engine/conversation closing, and GPU native-library declarations. The guide recommends using a `.litertlm` bundle from device storage. It does not provide a stable, exact Android Maven version in the dependency example (`latest.release`); this project must not use that dynamic selector.

The published `litert-community/Qwen3.5-0.8B` repository contains the text artifact `Qwen3.5-0.8B_int8.litertlm` (about 965 MB), documented for CPU on LiteRT-LM 0.19.x. Its tokenizer was replaced with the upstream Qwen tokenizer; the bundle uses a simplified ChatML template. The repository identifies Apache-2.0 licensing inherited from the upstream model. The smaller 2026-11-05 GPU artifact is about 888 MB and is documented for LiteRT-LM 0.19.x. Newer 487 MB and 791 MB artifacts require LiteRT-LM 0.20.0 or newer; the model card specifically says 0.19.2 rejects them.

The comparison `litert-community/Qwen3-0.6B` has a 328 MiB dynamic INT4 artifact with 4,096-token context, documented for CPU on LiteRT-LM 0.18.0+ and GPU on 0.19.0+. It carries Qwen3's tokenizer and chat template, and the repository identifies Apache-2.0 licensing.

The official Android Maven coordinate is verified, but the exact Android AAR release available to and compatible with this project's repositories/toolchain was not verified during this pass. No dependency, model weights, lifecycle code, downloader, or runtime manifest change was added. Neither model has been loaded or used for inference in VoxCare. Before enabling the local provider, resolve and pin a specific Android AAR version, verify the selected artifact against it, then test load/inference/resource cleanup on supported target devices. Model file checksum and exact immutable repository revision must also be recorded before distribution.

## Firebase coordination

The Phase 1 code does not edit `VoxRepository`, Firestore models/rules, auth, Firebase configuration, or the voice-note workflow. The only existing shared AI file touched is `VoxAiRepository.kt`: the current retrieval, approved-plan eligibility, prompt construction, and response validation remain its responsibility. Coordinate that small provider-manager call-site hunk with the Firebase teammate when merging; preserve the adapter seam and keep care-plan retrieval single-sourced.
