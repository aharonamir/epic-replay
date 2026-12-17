# Implementation Plan: Epic Replay on Android

**Spec**: `specs/004-android-app/spec.md` (revision 4) · **After**: specs 002 and 003 are merged (they are) · **Estimate**: about 149 hours (section 6); the two spikes decide how much of it is real

## 1. Approach

1. **Answer the two unknowns first, on a device** (T401, T402): can the engine look at an image on a phone, and can Media3 do the video the PC does. Nothing that depends on the answers starts before them. Both need the owner's phone.
2. **Change the shared contracts and the PC before any Android code** (T403, T404): the `network` location, the `on_device` kind, the consent wording in `shared/`. Each lands with tests on the PC side, with no change to anything the PC sends or says.
3. **Build the model choice end to end** (M2), since it is what the owner asked this spec to start with: settings and keys, the cloud client, the engine, the downloads, consent. This is a usable, testable app without a pipeline: pick where the models run, download, ask one question of each model.
4. **Port the plain-code stages against the conformance cases** (M3), adding the missing conformance areas from the Python code first, one area at a time.
5. **Build the media pipeline on what the spikes found** (M4), then the screens (M5), then measure on the phone and review.

Each milestone ends in something the owner can run on a phone. Every task follows the working rules of the repository: one commit per task, no guessed library behaviour (rule 2), no paid call without the owner's yes and the expected cost (rule 3), only frames to the chosen vision profile (rule 4).

## 2. The folders

```
android/
  README.md
  settings.gradle.kts  build.gradle.kts  gradle/  gradlew       the Gradle build (T405)
  app/                  Jetpack Compose UI, navigation, settings, results      (M2, M5)
  core/                 pure Kotlin, no Android classes: the stage ports, guards, the
                        model contract and its cloud client, the Kotlin loop of the Commentator,
                        the conformance runner; unit-tested on the JVM            (M2, M3)
  engine/               the JNI bridge and the llama.cpp build (CMake), the on-device
                        backend, the downloads                                    (M2)
  media/                Media3 Transformer pipeline: visuals, mix, compose, export (M4)
  native/               CMakeLists.txt, the patch if any, build notes for libllama and libmtmd
shared/                 read by the build as source sets / assets, never copied
  models/               + the on_device profiles                                  (T403, T410)
  copy/consent.json     the consent wording and its versions                      (T404)
  conformance/          + the areas added in M3
  assets/brand/         the four icon SVGs, the single source of the app icon (revision 4, T424b)
```

**The app icon (revision 4, spec 5.4).** The Android resources are derived from `shared/assets/brand/*.svg`, never drawn again (FR-ICON-4): the adaptive launcher icon (C, with the monochrome layer under `res/mipmap-anydpi` (minSdk 28; the monochrome layer is ignored below API 33); `minSdk` is 28, so there are no legacy bitmaps), the splash screen through `androidx.core:core-splashscreen` with a splash theme (A), A's mark in the top bar, and the 512 px store PNG. T424b chooses between a build step and committed drawables with a test against the SVGs; it is placed before T425 because the top bar belongs to the screens. `shared/` packaging (`PrepareSharedAssets`) copies only sounds and fonts today, so the icon step reads `shared/assets/brand/` on its own. The task checks, and stops to tell the owner, if the splash theme or the vector converter cannot reproduce the SVGs' path data.

`core/` has no Android dependency so the conformance cases run in milliseconds on the JVM, on CI and on the owner's machine, with no emulator. Only `app/`, `engine/` and `media/` need a device or an emulator for their tests.

## 3. Shared changes (done on the PC first)

| Change | Where | Task |
|---|---|---|
| `kind: on_device` and `location: device` and `location: network` | `shared/contracts/model_profile.schema.json` | T403 |
| The PC loader leaves out a kind it cannot run, with a log line | `pc/src/epic_replay/providers/models.py` | T403 |
| The consent record's `vision_location` takes `network` and `device` | `guards/consent.py`, `model-backend.md` | T403, T404 |
| Consent for both roles: `vision_location` and `text_location` in the record, a text line per location | `shared/copy/consent.json`, `guards/consent.py` | T404b |
| Consent wording per location, with its version, as data | `shared/copy/consent.json`; `guards/consent.py` reads it, same words for cloud | T404 |
| A profile of `location: network` says the frames go to another computer of yours; the PC's `local` keeps meaning this computer | wording in the shared file; `provider_line` | T403, T404 |
| Conformance areas: signals (with a tolerance), voice placement, the mix plan, the visuals plan, the budget, the recording key | `shared/conformance/`, generated by `pc/tools/make_conformance.py` from the Python code | T413, T416, T417 |
| The recording key algorithm written down | `shared/contracts/model-backend.md` | T408 |

The three existing local profiles (`gemma-4-e2b-local`, `qwen3-vl-2b-local`, `qwen3-5-4b-local`) stay `local`: they point at the PC's own Ollama.

## 4. The model choice (spec FR-001 to FR-018)

- **Profiles.** Two `on_device` files: `gemma-4-e2b-device` and `qwen3-5-4b-device`, with `files` (name, url, sha256, bytes, role), the context size and the memory and storage floors measured in T401. The URLs and checksums come from downloading the files (T410) and are cross-checked against the publisher's own listing, not taken from a model card or from the download alone; downloads are HTTPS from an allowlist of hosts.
- **Storage of the choice.** One small file in private storage: for each role the chosen profile id. The keys are separate: a Keystore AES key wraps them, only ciphertext on disk, `allowBackup` off (FR-008).
- **The backends behind one interface**: `ModelBackend { look(...); chat(...) }` in `core/`; `CloudBackend` (HTTPS, from the profile, with the caps and the recorder) and `OnDeviceBackend` (in `engine/`, serialised, with a memory check). The Kotlin tests use `FakeBackend` and recordings.
- **Engine.** llama.cpp and `libmtmd` cross-compiled as one static library as voice-reps does (flags in FR-012), with a JNI bridge written for `look()` and `chat()`. `examples/llama.android` in the llama.cpp repository is the reference for the text path; the image path is what T401 tries. If it fails the on-device choice is text-only and the plan says so before M2 is built.
- **Downloads.** `HttpURLConnection` or OkHttp with `Range` resume, a `.part` file, a SHA-256 check, a storage check, and a Wi-Fi hint; from voice-reps only the first-launch gate and the crash log are reused.
- **Consent.** The consent screen reads `shared/copy/consent.json`; the record names the location; a run whose consent was for `device` or `local` is stopped before a cloud call (as `consent.require` does on the PC).

## 5. Verification

| What | How |
|---|---|
| The PC is unchanged by T403 and T404 | The suite, the English golden, `test_backend_golden`, the replay outputs and `spotter_check --count` (54 calls, 5 new), as after every task of spec 003 |
| Each port | The conformance cases of its area, run by a Kotlin runner over the same files; a deliberately broken expected file fails it (by hand, once) |
| The engine and the downloads | Instrumented tests on a device; the numbers (latency, memory, schema fit against the labels) in `docs/provider-notes.md`, from the ported instruments (FR-027) |
| SC-1 (no request leaves the phone) | A connection log on the device for one run on the on-device profiles |
| No key anywhere | `grep` on the repository and on a build with logging on; a manual check of a backup |

## 6. Estimate

| Milestone | Tasks | Hours |
|---|---|---|
| Spikes (needs the owner's phone) | T401, T402 | 8 |
| M1 Shared prep on the PC | T403, T404, T404b | 6 |
| M2 The model choice | T405 to T411 | 32 |
| M3 Ports against conformance | T412 to T419 | 43 |
| M4 Media pipeline | T420 to T424 | 33 |
| M5 Screens, the app icon, the phone's numbers, review | T424b, T425 to T429 | 26.5 |
| **Total** | | **about 149** |

If a task runs half again over its hours, stop and tell the owner (rule 11 of the PC's CLAUDE.md, kept). T401 showed images run on the phone, so M2 keeps its vision path; T402 found one missing piece of Media3 (smooth slow motion), which is in M4 (T421, +5 h). The remaining unknowns are the app's memory limit, model quality on real clips, zoom and the encoder failure.

## 7. Risks

| Risk | Sign | Response |
|---|---|---|
| The app process gets less memory than the native test did (peak 5 GB for Gemma, 6 GB for Qwen3.5 on an 11.5 GB phone) | T409 on the phone | `min_free_ram_mb` from the app's own measurement, refused before loading; Qwen3.5 may need to be dropped on smaller phones |
| On-device answers are poor on real clips (S1 used one synthetic sheet) | T427 | The play card and the fallback carry the run; FR-018 says so |
| Memory: the phone kills the app while the model is loaded | T401, T409 | `min_free_ram_mb` from measurement, refused before loading, never a crash |
| The hardware encoder refuses its own output (S2: five early failures, then 8 of 8 passes, cause unknown) | T423 | One retry, then the software encoder; the failure path is tested (T423) |
| The blending effect is slower or heavier than the export times of S2 suggest | T421 | Measured on the phone; the 7.5 fps picture is the fallback the owner declined |
| The Kotlin Commentator loop is worse than agent-core's | T419 on the cloud profile | Keep the PC's structured draft path as the Android default and the loop only if it measures better |
| A shared change breaks the PC | T403, T404 | The PC's full checks after each; no word of the cloud consent changes |
| The signal scan differs between OpenCV builds | T413 | The tolerance written in the case; the scan is advice to the Spotter, not a fact |
