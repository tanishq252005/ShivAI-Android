# ShivAi release acceptance gates

The app is an offline-first memory assistant for consenting conversations. A green build is necessary, not proof of production quality. Do not label an APK "production-ready" until every applicable gate below has documented evidence.

## Automated checks (each candidate)
- Compile and install the exact emulator APK; verify every architecture-specific APK contains the required models and only its own native libraries. Measure byte sizes. Compile the unsigned release AAB on release-validation runs. Keep production signing keys outside source control.
- Check the initial recorder control, navigation to People, Memories and Settings, database migration and storage operations.
- Check known and unknown speakers with synthetic vectors, near-ties, duplicate display names, contradictory self-introductions and user-confirmed edits.
- Check consent-isolated profile export/import, wrong keys, changed ciphertext, truncated and oversized files. No raw audio included.
- Check English/Hindi Vosk initialization, English synthetic speech (reference WER <=35% and correct self-introduction name in Whisper, report Vosk draft WER separately), silence/speech detection and repeatable CAM++ vectors, and local Whisper decoding on the emulator.
- Record load/decode duration, emulator logs and screenshot. Never infer physical-device accuracy from synthetic tests.

## Consented external device testing (not completed)
Use at least a low-resource ARM Android device (4 GB RAM), a midrange device (6–8 GB) and a recent flagship, across the supported Android versions; confirm the claimed minimum OS in an actual test. Run in airplane mode for the core workflow.

| Area | Test scenarios | Proposed acceptance gate |
|---|---|---|
| Transcription | 20+ consented examples each of Indian English, Hindi and mixed Hinglish, quiet and ordinary room noise, different Indian accents | Word error rate against human reference: target <=20% quiet and <=30% ordinary noise; separately report each language and test condition; no invented claims |
| Names | Explicit unknown speaker names in English, Hindi and Hinglish; incomplete, misspoken, contradictory and third-party names | At least 90% precision and 80% recall on unambiguous self-introductions; show uncertain names as suggestions |
| Speaker recognition | At least 10 consenting speakers, 2–5 samples on different days/microphones, similar voices, unknown speakers, same names, rapid changes and overlapping speech | False high-confidence match rate target <=2%, report correct-match recall and unknown rejection separately; no automatic enrollment or claimed certainty |
| Enrollment | Silence, short speech, mixed speakers, added sample from wrong speaker, background noise, repeated enrollment | Reject spare/ambiguous evidence; demonstrate acceptance on legitimate single speakers and no writes after cancellation |
| Timing | 30-second, 5-minute, 30-minute conversations and 60-minute cap; cold and warm starts | Target first draft within 2 s of speech after ready on the midrange device; draft saved within 3 s of Stop, report refinement time separately; no undisclosed dropped audio or blocking UI |
| Recording | Permission denial/revocation, mic busy, phone call, rotation, lock, leaving app, low disk, forced close and restart | Preserve available draft and visibly report interruption; no recording without consent |
| Memory | Budget/dates/negation, changed decisions, irrelevant conversation, manual speaker/text corrections, search and deletion | No silent overwrite of important conflicts or manual edits; useful notes traceable to transcript |
| Cross-device | Transfer with consent, two phones, same-name profiles, wrong keys, corrupted file, delete a profile | No central voice store; no automatic sync; shared profiles remain unverified; recipient deletes independently |
| Privacy | Offline manifest, temporary audio lifecycle, no secrets in APK, model licensing, app-private storage, consent text | No raw conversation upload in offline build; verify actual retention/deletion and licensing; resolve at-rest database encryption and applicable privacy requirements before commercial release |

Record device model, Android version, app commit/version, chosen engine, speech sample language, expected and actual result, elapsed times, and failures. Only use recordings obtained with explicit permission, never commit them to the repository. Benchmark in a private evaluation workspace.

## Release decision

- If any automated job fails, inspect the QA evidence and fix the cause; never waive a meaningful failing assertion to make CI green.
- If device accuracy or performance misses a target, identify the failing language/condition and improve the model, thresholds or UI; document remaining limitations.
- Vosk live drafts, optional Whisper refinement, Silero VAD, CAM++ matching and the local note classifier are distinct tasks. Whisper does not provide verified identity; a name in speech remains provisional. Cloud review is not enabled in the offline APK.
- Validate app-signing/release distribution and migration from installed versions before shipping. Debug builds are for private testing only.
