# ShivAi production-readiness audit — release-1.0.0 codebase

**Source of truth:** `release-1.0.0` (commit `d7b79cb`)
**Working branch:** `production-hardening-1.0.0`
**Earlier audit:** `production-hardening-0.9.7` reviewed `core-reliability-0.9.2` (app 0.9.6). That code is 64 commits older. This file replaces that review and was written after re-reading the current code, not by editing the old findings.

Statuses: **Completed**, **Partially completed**, **Failed**, **Not tested**, **Requires approval**.

## What this review covered (and what it did not)

- Read: the Android app (`app/src/main`), the SQLite store and migrations, encryption code, recording, speech and speaker pipelines, the Firebase rules and optional Cloud Functions (`server/`), the legacy Node relay (`backend/`), GitHub Actions workflows, and every test in `tests/`, `backend/` and `server/functions/test`.
- Ran in this environment (Linux, no Android SDK build tools, no emulator, no network access to Google's Maven or SDK hosts):
  - `tools/run_local_checks.sh` (JVM tests): all unit tests pass; two synthetic speaker reports fail their gates (below).
  - `backend` Node tests: 6/6 pass.
  - `server/functions` Node tests: 13/13 pass.
- Not run here: a Gradle/Android build, an emulator, a physical phone, the Firestore rules emulator, a penetration test or a load test. The Android build and emulator smoke test run only in GitHub Actions.

## Architecture as it is today

- **App:** Java, Android Gradle Plugin, minSdk 24, targetSdk/compileSdk 36, version 1.0.0 (code 32). One activity (`MainActivity`, about 1,600 lines, all views built in code) plus a microphone foreground service (`RecordingService`).
- **Speech, fully on the phone:** sherpa-onnx 2.0.4 with Parakeet TDT 110M (English), IndicConformer (Hindi), Shruti (Hinglish); Vosk for the quick live draft; `MixedText` picks between transcripts; automatic language detection. English and Hindi accuracy packs arrive through Play Asset Delivery.
- **Speakers:** CAM++ voice vectors, consent-based registration, tiered matching with abstention (`ConversationIdentity`, `SpeakerMath`, `VoiceConsistency`), self-introduction detection (`NameDetector`, `NameEvidence`, `NameMatch`). Suggested names stay unconfirmed until the person confirms them.
- **Notes:** a local extractive note engine (`NoteEngine`, `notes-model.tsv`). It selects sentences that were actually said; it does not generate text.
- **Storage:** SQLite (`Store`, schema version 11) in app-private storage, `secure_delete=ON`. Temporary audio is AES-GCM encrypted with a per-process key (`AudioVault`). Backups are AES-GCM with PBKDF2 (600,000 rounds, 10-character minimum password). Android auto-backup is off.
- **Online features (optional, Firebase Spark plan, no card):** Google and email sign-in, events with seating (Firestore), Send by code (end-to-end encrypted meeting files in Firestore), Who's who (Gemini through Firebase AI Logic, no key in the app), App Check with Play Integrity.
- **Dormant code:** `CloudReview`, `GrokLiveTest`, `GroqChunkTest` and the `backend/` Node relay. `onlineTools` is hard-wired to `false`, so none of this is reachable in the app. `server/functions` is a Cloud Functions variant that needs the paid Blaze plan and is not deployed.
- **CI:** `build-apk.yml` (debug/test APK, JVM tests, Node tests, emulator smoke test, accuracy gate), `play-release.yml` (signed bundle), plus model-comparison workflows. Neither build workflow runs on `production-hardening-1.0.0`, so pushing this branch does not build an APK.

## Findings

### P0: fix before a public release

| # | Finding | Evidence | Status |
|---|---|---|---|
| 1 | **Any signed-in user can list every user profile.** `/users/{uid}` has `allow read` (get *and* list), so a verified account can download every name, role, organisation and "about" in the project. The app only ever reads one profile by id. | `server/firestore.rules` | Completed in code (`7a5dcd5`); static rule tests pass. Not tested on the Firestore emulator; the owner must publish the rules in the Firebase console |
| 2 | **"Delete all local data" leaves event history behind.** It deletes conversations and voices, but not the `events` and `encounters` tables (names, roles, organisations of people met) or the live-session cache. The button promises a full wipe. | `MainActivity.settingsPage`, `Store` | Completed (`7a5dcd5`): `Store.wipeAll` empties every table and vacuums; a test fails if a table is left out. Device check added to the smoke test; not yet run |
| 3 | **Expired Send-by-code files are never deleted.** Downloads refuse files older than 24 hours, but nothing deletes them: a file that is never picked up stays in Firestore indefinitely (encrypted). The privacy text says they are "deleted once picked up or after 24 hours". | `Server.download`, privacy text in `settingsPage` | Partially completed (`7a5dcd5`): expired files are deleted when tried, the sender deletes its own after 24 hours when next online, files carry `expireAt` for an optional TTL policy, privacy text corrected. A file whose sender never comes back online stays until a TTL policy is set. Not tested against Firebase |
| 4 | **Recording could fail silently on Android 7 to 9 when a call or another app takes the microphone.** Correction to the first draft of this audit: Android 10+ was already covered by `MicMonitor`. | `MicPump`, `MicMonitor` | Completed in code (`760b87f`): `DeadAir` flags 3 s of exact digital zeros on every version, live on screen and in the saved note. Unit-tested; not tested on a phone |
| 5 | **Real-voice accuracy is unmeasured.** All speech and speaker numbers come from synthetic or public test clips. The CI accuracy gate currently fails (names 6/10, facts 17/18 on `release-1.0.0`). | CI run 52163470264, `LOCAL-VALIDATION.md` | Requires real recordings from the owner |
| 6 | **Speaker gates fail on synthetic voices.** `SpeakerEmbeddingReport` (7/11 known matches, 0 wrong) and `EnrollmentReplayReport` fail their own thresholds. They fail safe (no wrong names), but recall is too low to call speaker recognition finished. | `tools/run_local_checks.sh` | Failed (pre-existing) |
| 7 | **No physical-device evidence** for long recordings, calls, Bluetooth and wired headsets, low storage, process death, battery and heat. | — | Not tested |

### P1: security and privacy hardening

| # | Finding | Status |
|---|---|---|
| 8 | The local database is not encrypted beyond Android's own file-based encryption. Adding SQLCipher means a migration with a verified recovery path; decide after the threat model (phone unlocked + rooted/ADB access). | Requires decision |
| 9 | The Firebase Android API key is in `gradle.properties`. Firebase keys are public identifiers, but the key should be restricted in Google Cloud to the Android app and its signing certificates. | Requires owner action in Google Cloud |
| 10 | App Check is enforced for Gemini only after the owner turns it on; Firestore App Check enforcement is not documented. | Requires owner action |
| 11 | Send-by-code drops may be fetched and deleted by any signed-in user who knows the 16-character code (about 80 bits). Acceptable for the design; document it. | Document |
| 12 | Backup restore skips conversations by `date|language|line count`, which can treat two different conversations as duplicates. | Completed (`a48758f`): compares time, language and exact words. Unit test; device backup-wipe-restore test added to the smoke test, not yet run |
| 13 | Dormant cloud-review, Grok and Groq code (and `backend/`) ships in the APK but is unreachable. Remove it or keep it behind a build flag, so no one re-enables it by accident. | Not started |

### P1: data and reliability

| # | Finding | Status |
|---|---|---|
| 14 | No foreign keys; deletes are done by hand in transactions (correct today, but easy to break). Add tests that check every related row is removed. | Completed (`a48758f`): schema-derived test |
| 15 | Migrations from every earlier schema (1 to 10) have no automated test. | Not started (needs an Android test or Robolectric; both need CI) |
| 16 | Interrupted recordings are checkpointed and marked "interrupted" on restart (good). Temporary audio cannot be recovered after process death, by design: its key lives only in memory. Show that clearly. | Partially completed |
| 17 | New name-repair and several newer test classes (`NameMatchTest`, `HinglishTest`, etc.) are not all run in CI. | Completed (`7a5dcd5`): CI compiles and runs every `tests/*Test.java`; new no-APK `checks.yml` for this branch |

#### Added during hardening

| # | Finding | Status |
|---|---|---|
| 22 | Who's who kept a Gemini role when the first 40 characters of its quote appeared anywhere, even in another person's words, and without checking that the words showed the role. | Completed (`93f98c6`): whole quote, right speaker, role shown by the words. Unit-tested |

### P2: user experience, performance, engineering

| # | Finding | Status |
|---|---|---|
| 18 | `MainActivity` is about 1,600 lines; screens should move into their own classes over time. No behaviour change needed for release. | Deferred |
| 19 | Memory and people lists are unbounded. Fine for hundreds of items, not yet measured for thousands. | Not tested |
| 20 | Accessibility: content descriptions exist on key controls; large text, TalkBack and contrast have not been checked on a device. | Not tested |
| 21 | Performance (startup, time per minute of audio, memory, battery) is not measured on a phone. | Not tested |

## Safeguards already present (keep them)

- Names are only suggestions; near-ties and strangers are left unnamed; imported and shared profiles are marked unverified.
- Notes are extracted sentences with a link to their source line, not generated summaries.
- Cloud use is opt-in per action; recordings and voice profiles never leave the phone; Gemini gets only the text the person chooses to send.
- Temporary audio is encrypted, time-limited and wiped; `secure_delete` is on; backup files are encrypted with a strong key-derivation setting.
- Release signing keys come only from CI secrets; only the approved test keystore is in the repository.
- Firestore rules validate field names, sizes and ranges, restrict event changes to the host, and deny everything else by default.

## Plan (phase by phase, on `production-hardening-1.0.0`)

1. **Architecture review:** this document. Completed.
2. **Security and privacy:** fix #1 (rules), #2 (full wipe), #3 (expire and delete code drops, accurate privacy text), #13 (dormant cloud code).
3. **Database integrity:** #12 (restore duplicate key), #14 (deletion tests), backup/restore round-trip test.
4. **Recording reliability:** #4 (calls, audio focus, silenced microphone, clear states).
5. **Transcription and speakers:** measure on real clips when available; keep the accuracy gate honest.
6. **Memory quality:** check that every note points to a line that was said; mark uncertain items.
7. **Provider routing and cost:** the app already routes to local models first and uses one free cloud feature; document usage and limits.
8. **UI and accessibility:** continue the screen polish; check text scaling and touch targets.
9. **Performance:** add measurements that can run in CI.
10. **Backend:** rules tests and Spark-plan limits.
11. **Tests:** add all test classes to CI; new tests for each fix.
12. **Release verification:** only after 2 to 11. No APK or release build before then.

**Release decision: not approved for public production release** until P0 items 1 to 4 are fixed and tested, and items 5 to 7 have real-device evidence.

## Progress log (production-hardening-1.0.0)

| Commit | Phase | What |
|---|---|---|
| `59ea5a0` | 5 | Names: likely names from registered voices and recent events; gentle hotword boosting; safe repair (host replay 5/10 → 9/10, 0 wrong) |
| `32edd01` | 8 | Calmer People, Memories and conversation screens |
| `64ca169` | 1 | This audit |
| `7a5dcd5` | 2, 11 | No profile listing; full local wipe; code files expire; every test in CI |
| `a48758f` | 3 | Restore keeps different conversations; delete coverage test; device backup-wipe-restore test |
| `760b87f` | 4 | Dead-microphone detection on every Android version |
| `93f98c6` | 6 | Who's who grounding |

**Test results in this environment (no Android build):** `tools/run_local_checks.sh`: every unit test passes; `SpeakerEmbeddingReport` (2 runs) and `EnrollmentReplayReport` fail their synthetic-voice gates, as before this work. `server/functions`: 16/16 pass. `backend`: 6/6 pass. App sources type-checked against the Android 23 API jar and the sherpa-onnx library; Firebase and other Google libraries were not available here, so code using them is checked only in CI.

**Stopping point and next steps:**
1. Push `production-hardening-1.0.0` so `checks.yml` runs (it builds no APK), then run `build-apk.yml` manually on the branch once phases 2 to 11 are done, to compile and run the emulator smoke test (including the new backup-wipe-restore check).
2. Phase 2 remainder: remove or build-flag the dormant cloud-review, Grok and Groq code (#13); needs a compiling build to do safely.
3. Phase 5: real consented voice clips from the owner for WER and speaker measurements.
4. Phases 9 and 12 need a physical phone.
