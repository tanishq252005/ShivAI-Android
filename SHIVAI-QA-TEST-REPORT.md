# ShivAi QA test report

**Branch:** `production-hardening-1.0.0` (from `release-1.0.0` `d7b79cb`)
**Date:** 3 January 2027
**Statuses:** PASS, FAIL, BLOCKED, NOT TESTED

**Verdict: not production-ready.** The Android build, emulator tests and every physical-device test are blocked in this environment, and two accuracy areas fail their targets (details below).

Results come from two sources, and each result says which:
- **[here]:** run in this session, on Linux, against the hardening branch.
- **[CI]:** the latest GitHub Actions run on `release-1.0.0` (run 52163470264, 27 Dec 2026, commit `d7b79cb`), read from its logs. It ran on an Android emulator. It does **not** include the hardening changes.

Nothing in this report is estimated. Where a number is missing, the cell says so.

## 1. Environment

| Item | Result | Status |
|---|---|---|
| Git branch | `production-hardening-1.0.0`, clean | PASS |
| Java | OpenJDK 21.0.13 (CI uses 17) | PASS |
| Gradle | 8.14.3 here; the project uses AGP 8.13.0 (CI uses Gradle 8.13) | PASS |
| Android SDK | Only `platforms/android-23` here: no build tools, no platform 36 | BLOCKED |
| Android build | `gradle :app:assembleDebug` fails: the network policy refuses `dl.google.com`, `repo.maven.apache.org` and `plugins.gradle.org`, so the Android Gradle plugin cannot be downloaded | BLOCKED |
| Emulator, ADB | Not installed, no `/dev/kvm`, SDK hosts blocked | BLOCKED |
| Physical device | None connected | BLOCKED |
| Node.js | 22.23.5; `backend` and `server/functions` dependencies installed | PASS |
| Speech models (host) | Parakeet, IndicConformer, Shruti and CAM++ present; Python sherpa-onnx 2.0.4 | PASS |
| Public real-speech clips | `tools/fetch_qa_speech.py` fails: `datasets-server.huggingface.co` is refused here. CI fetches them | BLOCKED |
| AI providers | Gemini through Firebase AI Logic (no key in the app; needs App Check). Cloud-review, Grok and Groq code is unreachable (`onlineTools=false`). No provider was called in this QA | NOT TESTED |
| Firebase | Public identifiers in `gradle.properties`; CI runs the Auth and Firestore emulators with the real rules | see section 7 |

## 2. Build

| Check | Result | Status |
|---|---|---|
| Debug APK (split ABIs) | Built in CI on `d7b79cb` | PASS [CI] |
| Instrumented test APK | Built in CI | PASS [CI] |
| Signed Play bundle | `play-release.yml` succeeded on `d7b79cb` (run 52163470257) | PASS [CI] |
| Hardening branch build | Not built anywhere yet. App sources type-check against the Android 23 API jar and the sherpa-onnx classes; the only compile errors are Firebase, Play and AndroidX symbols missing from this machine (the same list as before the changes) | BLOCKED |
| Manifest | Checked by `tools/security_scan.py` (no backup, no cleartext, only the launcher activity exported, fixed permission list) | PASS [here] |
| Install and first launch | 1.5 s cold start to the recorder on the emulator (`TotalTime: 1506`) | PASS [CI] |
| Database migration | `checkMigration` upgrades a schema-5 database and keeps the profile, transcript and memory | PASS [CI] |
| Build warnings | One unchecked-operations note in `OnlineFlow.java` (test code) | PASS [CI] |

## 3. Totals

| Suite | Run | Pass | Fail | Blocked |
|---|---|---|---|---|
| JVM unit tests (`tests/*Test.java`) [here] | 34 | 34 | 0 | 0 |
| Python tools tests and security scan [here] | 3 | 3 | 0 | 0 |
| Speaker replay reports (synthetic voices) [here] | 3 | 0 | 3 | 0 |
| `server/functions` Node tests, including Firestore rule checks [here] | 16 | 16 | 0 | 0 |
| `backend` Node tests (mock providers) [here] | 6 | 6 | 0 | 0 |
| Emulator functional smoke (`SHIVAI_FUNCTIONAL_PASS`, `BACKGROUND_RECORDING_PASS`) [CI] | 2 | 2 | 0 | 0 |
| Online flow on the emulator with Firebase emulators and the real rules [CI] | 48 checks | 48 | 0 | 0 |
| Speech accuracy gate [CI] | 1 | 0 | 1 | 0 |
| New emulator checks added on this branch (backup-wipe-restore; listing users and code files refused) | 0 | — | — | 3 (need a CI run) |
| Physical-device tests | 0 | — | — | all |

## 4. Bugs

| ID | Bug | How found | Status |
|---|---|---|---|
| B1 | Any signed-in user could list every user profile (name, role, organisation, about) | Rules review | Fixed in code `7a5dcd5`. Static rule tests pass [here]; emulator check added, not run yet. **You must publish `server/firestore.rules` in the Firebase console** |
| B2 | "Delete all local data" left events and the people met there | Code review | Fixed `7a5dcd5`; schema-derived test PASS [here]; device check added, not run yet |
| B3 | Unclaimed Send-by-code files were never deleted; the privacy text claimed 24 hours | Code review | Partly fixed `7a5dcd5`: deleted when tried after expiry, and by the sender's phone. Needs a Firestore TTL policy for senders who never return |
| B4 | Restore could merge two different conversations with the same time and line count, losing one | Code review | Fixed `a48758f`; unit test PASS [here] |
| B5 | Android 7 to 9: a call taking the microphone recorded silence with no warning | Code review | Fixed in code `760b87f`; unit test PASS [here]; NOT TESTED on a phone |
| B6 | Who's who accepted a role when the first 40 characters of the quote appeared anywhere, even in another speaker's words | Code review | Fixed `93f98c6`; unit tests PASS [here] |
| B7 | **Automatic language sends Indian-accented English to Hindi script.** With the Hindi-English setting, English speech scored 13.4% WER against 5.7% with English chosen. Example: "So he suddenly came…" became "सो ये सिडनली के एंड…". The decision uses only the Hinglish model's share of Latin words | CI logs | **FAIL, open.** A fix needs the real clips to measure it; they are only reachable from CI |
| B8 | Names in introductions: 6/10 correct, 0 wrong names; below the target | CI gate | **FAIL, open.** The name work on this branch (`59ea5a0`) gets 9/10 with 0 wrong when an event or voice list is present (host replay); without a list it is unchanged. Not yet measured in CI |
| B9 | "Two lakh rupees" heard as "two lack of piece" (facts 17/18) | CI logs | FAIL, open |
| B10 | Hinglish word error rate is about 50% on hard mixed speech | CI logs | FAIL, open (target 5%) |

## 5. Audio accuracy (measured)

| Set | Setting | WER | Other | Source |
|---|---|---|---|---|
| 18 synthetic-voice benchmark clips (English) | English check | 4.65% | names 6/10, false names 0, facts 17/18 | [CI] emulator |
| 10 real public en-IN clips, 246 words | English | 5.7% (4.9% by sound) | 0.07× audio time, 403 MB | [CI] emulator |
| Same clips | Hindi-English (automatic) | 13.4% (9.8% by sound) | see B7 | [CI] emulator |
| 10 real public hi-IN clips, 245 words | Hindi | 19.6% (11.0% by sound) | 0.21× audio time, 466 MB | [CI] emulator |
| Same clips | Hindi-English (automatic) | 18.8% (11.0% by sound) | — | [CI] emulator |
| 10 real MUCS Hinglish clips, 119 words | Hindi-English (automatic) | 50.4% (47.1% by sound) | 0.35× audio time, 992 MB | [CI] emulator |
| Meeting of 10 passages | Live draft, then checked | draft 35.3%, checked 18.0% (10.5% by sound) | — | [CI] emulator |
| 10 introduction clips, with a 30-name event list | Parakeet + name boosting + repair | names 9/10, wrong names 0 | WER on 18 clips 4.65% vs 5.81% unboosted | [here] host, same models |

Not measured: background noise, overlapping speech, fast or very long conversations, or low-volume real speech. No labelled recordings of these exist yet.

**Summary factual consistency:** the notes are extracted sentences, not generated text. `NoteEngineTest`, `CriticalFactsTest` and `ReliabilityRegressionTest` pass, including negation and number checks [here]. Who's who only keeps roles proven by the right speaker's words (B6). No generated summary exists to score.

## 6. Speaker recognition (measured on synthetic voices only)

| Report | Result | Status |
|---|---|---|
| `SpeakerEmbeddingReport`, known set | known matches 6/11, wrong names 0, strangers matched 0/5, mixed voices held back 4/4 | FAIL (recall gate) [here] |
| `SpeakerEmbeddingReport`, held-out set | known matches 7/11, wrong 0, strangers 0/5, mixed held back 4/4 | FAIL (recall gate) [here] |
| `EnrollmentReplayReport` | candidate enrolment: held-out known 8/11, wrong 0, strangers 0/5 | FAIL (quality gate) [here] |
| Safety unit tests (`ConversationIdentityTest`, `VoiceConsistencyTest`, `SpeakerReviewTest`) | ties, strangers, mixed speech and shared profiles are never confidently named | PASS [here] |

What this shows: the system does not assign a wrong identity in any test, but it misses too many real matches. The scenarios in the brief (another microphone, noise, similar voices, very short speech) need real voices. BLOCKED until consented recordings exist.

## 7. Security and privacy

| Test | Result | Status |
|---|---|---|
| Secrets in 226 tracked files | None found; the Firebase Android key is a public identifier (should be restricted to the app in Google Cloud). Only the approved test keystore is present | PASS [here] |
| SQL injection | Every statement is a literal with `?` placeholders; the two built queries join constant pieces only; LIKE wildcards are escaped. The emulator test confirms `%` and `_` searches are plain text | PASS [here], PASS [CI] |
| Sensitive data in logs | No log message contains transcript or personal text; one logs a technical speech-error message | PASS [here] |
| Network | https only in app code; cleartext off in the manifest | PASS [here] |
| Exported components, permissions | Only the launcher activity is exported; the recording service is not; the permission list is fixed | PASS [here] |
| Firestore rules | 48 online checks with the real rules passed on `d7b79cb` (editing others' profiles, extra fields, non-admin events and more are refused) | PASS [CI] |
| Profile and code-file listing refused (new rules) | Static tests pass; emulator checks added | PASS [here] / NOT TESTED [CI] |
| Local data protection | Temporary audio AES-GCM encrypted; backups AES-GCM with PBKDF2 600,000 rounds; `secure_delete` on. The database relies on Android's file encryption | PASS [here] (review) |
| Deleting recordings and memories | Delete coverage and wipe tests PASS [here]; delete-conversation check PASS [CI] | PASS |
| Authentication failures | Covered by the 48 online checks (unverified accounts, wrong users) | PASS [CI] |

## 8. Performance

| Measure | Value | Source |
|---|---|---|
| Cold start to recorder | 1,506 ms | [CI] emulator |
| Three-hour transcript: first save / update all / update ten / read | 1,792 / 2,000 / 17 / 5 ms | [CI] emulator |
| Speech check time per passage (synthetic clips) | 200–400 ms | [CI] emulator |
| Processing time vs audio length | English 0.07×, Hindi 0.21×, automatic 0.35× | [CI] emulator |
| Memory while checking | English 403 MB, Hindi 466 MB, automatic 992 MB | [CI] emulator |
| Three-hour speaker labels | 121–137 ms | [CI] and [here] JVM |
| 20,000 random passages, slowest | 41–74 ms | [CI] and [here] JVM |

Automatic mode needs about 1 GB of memory, which is a risk on 3–4 GB phones. Battery, CPU and heat on a phone: NOT TESTED.

## 9. Regression

After each fix on this branch, the full local suite was rerun: 34/34 unit tests, the Python checks, the security scan, the 16 function tests and the 6 relay tests all pass. The three speaker replay reports fail exactly as they did before any change. No test was weakened or removed. Every new test was shown to fail when its bug is put back (wipe coverage, rule checks, security scan).

## 10. Physical-device tests still required

Install and launch on a real phone (Android 8, 10, 13, 14); Google sign-in; microphone permission denial and revocation; registering a voice; recording alone, with two or three people, with noise, through Bluetooth and wired headsets; screen lock and app switching during recording; an incoming call on Android 9 and 13 (B5); low storage; killing the app during recording and during checking; backup to a file and restore on a second phone; Send by code between two phones; an hour-long recording with battery and heat readings.

## 11. Release blockers

1. Build and run the hardening branch in CI (it has not been compiled with the Android toolchain yet).
2. B7 automatic-language routing for Indian English; B8 names; B10 Hinglish.
3. Speaker recognition recall (section 6), measured on real consented voices.
4. Publish the new Firestore rules, and add a Firestore TTL policy for code files.
5. All physical-device tests in section 10.
