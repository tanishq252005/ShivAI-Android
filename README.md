# ShivAi 0.9.6 — core reliability preview

This is an experimental offline build, not a commercial release. The preview package `com.shivai.memory.preview` remains separate from production. It has no Internet permission. Never upload raw conversations or voice embeddings.

## Changes from 0.9.5
* QA evidence from 0.9.5 showed Android System UI became unresponsive over the recorder. The test now recognizes that specific OS dialog and tries Wait; it still requires the real, enabled recorder button afterward and fails on app ANRs.
* Short explicit-language Whisper clips use a reduced encoder context; automatic language detection retains the model context. One inference context at a time, bounded post-stop wait and a 90-second refinement scheduling budget protect the saved draft. Native cancellation remains cooperative; exact runtime and accuracy require measurement.
* Run a fixed reference sentence (synthetic English audio), report Vosk and Whisper word error rates, require Whisper <=35% WER and exact extracted self-introduction name, and retain the earlier speech fixture. No inference about real-world audio accuracy from this synthetic test.

## Changes from 0.9.4
* The infinity mark scatters across the full recorder window, behind the accessible controls. Low-RAM and power-saving devices minimize the animation, and system disabled-animation settings are respected.
* Debug native Whisper kernels are optimized; inference has a per-clip deadline and failure reporting. If an optional check fails, saved words remain available and the same failed clip is not automatically retried.
* Test APKs are now architecture-specific. All five offline model files remain included and undergo hash checks in each APK. The raw model files alone occupy about 172 MB, so the full offline app cannot honestly be advertised as a tiny APK. The workflow reports exact sizes and uploads ARM64 and x86_64 by default. Older ABI APKs and the unsigned AAB can be requested via workflow dispatch to limit storage and CI costs. Phone candidates still require real ARM-device checks.

## Changes from 0.9.3
* Voice enrollment no longer loads the speech-to-text model. It checks multiple 5-second sections for sufficient speech and consistent CAM++ vectors; adding to an existing profile checks agreement and confusing alternatives. These research thresholds are not yet calibrated on real speakers.
* Speaker comparisons use multiple sample evidence rather than relying exclusively on the single best score. Contradictory self-introductions and enrolled-name conflicts remain unconfirmed instead of propagating a name. Live and checkpoint attribution use the full session context.
* The initial saved conversation includes any already-completed Whisper improvements, original draft wording and flagged alternatives, instead of waiting for the whole final refinement pass. Cancellation cannot undo already-saved text. Remaining clips are still refined separately.
* Added stronger regression checks covering enrollment, conflicting names, navigation, migration, first-save original text, and synthetic model repeatability. The required physical-device evaluation and proposed acceptance thresholds are in [RELEASE-VALIDATION.md](RELEASE-VALIDATION.md).

## Changes from 0.9.2
* Keep the recording button visible sooner on compact screens and when text is enlarged. The emulator check now waits for the actual recording control and preserves screenshots, UI hierarchy and logs on failure.
* ShivAi Connect: manually share one locally enrolled voice profile using the People page. With the person's explicit consent, create an encrypted file and separately share its random transfer key with the intended recipient. On the second phone, import the file, enter the key and confirm permission. A new local profile is created, labeled shared/unverified; matching remains tentative. No recordings, transcripts or API keys are included. The file uses authenticated AES-GCM encryption; the existing app-private SQLite database is not independently encrypted. Copies cannot be remotely revoked. This is not a central database, automatic sync, proof of identity, or a network service.
* Added JVM tests for correct and incorrect keys, modified and truncated ciphertext, invalid vectors and bounded inputs. Android smoke tests also exercise encrypted import and persistence.

## Changes from 0.9.1
* Accurate mode produces a low-latency Vosk draft and runs local Whisper on completed speech segments while capture continues. A bounded queue avoids unbounded work; remaining retained clips are checked after Stop. It is not native token-streaming, and may lag behind speech on slow devices. A dedicated microphone-reader queue reports overruns instead of silently discarding incoming data. Fast uses only Vosk; Balanced offers three priority clips for optional local review.
* Experimental Auto language mode uses an English Vosk draft and Whisper automatic language detection. Accuracy on code-switched English/Hindi has not been demonstrated. Short fixed-duration segments do not perfectly resolve word boundaries or rapid speaker changes.
* Name detection now accepts more common introductions, including “Hi, I'm Rahul” and “Main Rahul hoon”; rejects tested non-introductions; and keeps names provisional. It is conservative contextual pattern recognition, not a language model. Acoustic matching can also propose temporary unknown-speaker groups. These are tentative labels, not full overlapping-speech diarization.
* People are keyed by database ID, not display name. Add samples to the selected profile; create a separate profile for a second person with the same name. Same-name samples already combined in older builds cannot be automatically separated, so review and re-enroll those profiles. Up to five embeddings per profile; no enrollment audio retained.
* Refinement preserves manual edits, original draft wording and flagged alternative text for conflicting names, numbers, dates or negation. It updates the original memory rather than creating a duplicate. Checks are heuristic, not an accuracy guarantee. Correct an ambiguous alternative in Full transcript.
* Completed transcript passages are periodically checkpointed locally, and interrupted sessions are marked on next launch. The last uncheckpointed speech can still be lost in a crash. Background recording is not enabled; leaving the foreground stops capture visibly. Low storage skips temporary refinement audio rather than discarding recognized text.
* Notes retain short dates/amounts and explicit correction evidence, flag qualified statements, and paginate instead of silently limiting notes to 24. They do not yet understand all context or automatically resolve conflicting commitments.

## Build and test
Use the Build test APK workflow on `core-reliability-0.9.2`. For local build: Java 17, Gradle 8.13, Android SDK 36, NDK 28.2.13676358 and CMake 3.22.1.

```sh
python3 tools/fetch_models.py
python3 tools/fetch_voice_models.py
gradle :app:assembleDebug --no-daemon
bash tools/check-preview.sh
```

CI verifies Java logic, mock providers, signed debug APK / unsigned release AAB compilation, exact APK installation and emulator smoke tests with a synthetic speech fixture. New regression cases cover same-name references, ambiguous match rejection, introduction patterns, critical-word disagreements, correction and short note evidence; Android tests cover duplicate-name profile IDs, preserved manual edits, interrupted-session recovery and the live Whisper worker. Synthetic tests do not measure actual conversational word error rate or real speaker accuracy.

## Required next validation
* Real Android devices and consenting speakers, including English, Hindi, Hinglish, similar voices, two same-name speakers, unrelated names, near ties, multiple microphones, noise, audio overlap, and an unfamiliar speaker introducing themselves. Compare against human transcripts.
* Benchmark the time to first draft, updated text, post-Stop completion, capture overruns, thermal/memory behavior, battery and long meetings. Calibrate speaker thresholds; evaluate actual change detection and overlap-aware diarization.
* Test DB migration from 0.9.1 on a backup, permission denial, interruption, low storage, phone calls, cancellation and recovery. The preview is not a production upgrade.
* Pending: robust background recording, enrollment quality calibration, better contextual notes, automatic consent-scoped cross-device synchronization/revocation, encryption of sensitive storage, backup/restore, commercial licensing and Play Store release. No cloud credentials or cross-device service are included.

The production bundle is unsigned; do not publish the debug preview as a production update. Confirm model redistribution rights, sensitive-data handling and applicable store policies before release.
