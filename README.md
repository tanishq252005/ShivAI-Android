# ShivAi 0.9.17 — unreleased local validation candidate

> **Not for installation or distribution yet.** v0.9.17 is an unreleased source checkpoint.
> The existing synthetic ASR and speaker acceptance gates are still failing; do not push or build a public APK.

### Changes in 1.0.0 (first Play release)
- Smaller install from Google Play. The app and its core models (Hinglish, voices, Hindi live draft) install together. The English accuracy pack and the Hindi accuracy pack are Play asset packs that Google Play downloads the first time someone chooses that language; after that they work offline. The app itself still has no internet permission. Without the Hindi pack, Hindi and Hinglish use the Hinglish model alone (as on low-memory phones). English needs its pack. See RELEASE-1.0.0.md.
- The release build is checked automatically: base size per phone type, every model present, no network permission, 16 KB native-library alignment, not debuggable, and a first launch through every screen on an emulator.
- Network permissions are blocked in the manifest so no library can add them.

### Changes in 0.9.22
Fixes from the second session's tests of 0.9.21.
- Hindi setting uses the Hindi model alone. It was more accurate on Hindi than the combination and writes everything in Hindi script. It also loads one model instead of three. Hinglish still combines models.
- Quiet or distant speech is kept. The silence check now compares a passage with its own background noise instead of a fixed level.
- Hinglish writes common English work words one way: वेंडर, वेन्डर and vender become vendor; डिजाइन becomes design; "इन वॉयस" becomes invoice. Only listed words or words of five or more sounds change, so कल, बस, पास, मंडी and सोमवार stay as they are.
- Search finds a word in either script: "design" also finds डिजाइन. The database gains a sound column (version 9).

### Changes in 0.9.21
From running the user's five test recordings through the app's models (Hindi read speech at 8 and 16 kHz, Harvard sentences, a short film monologue):
- Silent passages are skipped. Given only silence, the models wrote words such as "hello", "जी" and "बिल्कुल".
- A short remark inside a long English stretch goes to the English model: "Goodbye, my love." instead of "गुड बाय माय लॉफ".
- Key points: "rs." inside words such as "lingers." was read as rupees; fixed. A sentence the note model picks without a clear cue must also mention a time, an amount, work, or the people present. "Not like hers" is no longer a correction. On the five recordings, 17 notes became 7.

### Changes in 0.9.20
Fixes from testing 0.9.19 in a second session.
- Notes for a 3-hour meeting took up to 17 seconds and could freeze the screen; now under 0.1 second. A different value for the same subject is flagged only within 15 minutes.
- "She told me, my name is Kritika" and "Usne bataya ki mera naam Priya hai" are no longer taken as the speaker's own name.
- Name repair now changes only vowels and never a listed name: Nehal stays Nehal. Short or unclear names are left as heard.
- Registering a voice that is already saved now warns from the same level at which the app would recognise that person (0.70, was 0.78).

### Changes in 0.9.19
Hindi, English and Hinglish all work. The checking pass is new, chosen by testing 13 offline models on the same real Indian recordings (tools/compare_models.py).
- Choose Hinglish (the default; it also handles either language alone), Hindi, or English. English is the most accurate when nobody speaks Hindi.
- English uses Parakeet TDT-CTC 110M. Hindi and Hinglish combine Shruti, which writes English words in English, with IndicConformer, which hears Hindi best (MixedText.java). An English sentence inside Hinglish goes to Parakeet.
- Passages now end in a pause, never mid-word (PauseCutter.java). This alone cut English errors from about 13% to 8%.
- Whisper is removed, with its native code and optional downloads. The arm64 APK is about 457 MB, because all models are on the phone.
- Measured on the emulator, real public recordings (strict word errors): English setting on Indian English 5.7%; Hinglish setting on Indian English 14.6% and on Hindi 18.0% (11.0% counting other correct spellings); a 50-second Hindi conversation through the full app 17.3%, against 36.8% for the live draft. Hinglish lecture clips scored 50%, partly because their reference text leaves out words that were spoken.
- Memory: 376 MB in English, 935 MB in Hinglish. Phones under about 2.6 GB use Shruti alone for Hindi and Hinglish, which is less accurate.
- Names: misheard introductions are matched with registered or common Indian names, and stay unconfirmed. Notes understand mixed sentences such as "client को invoice friday तक भेजना है".
- Not yet measured on a real phone. Overlapping speech and real Hinglish conversations still need testing.

### Changes in 0.9.18
Fixes from an independent QA report on 0.9.17. Its failing cases are now tests/QaReportTest.java.
- Automatic language is removed. It wrote Hindi speech as wrong words, often in Urdu script. Choose English or Hindi.
- Registering a voice that is already saved now asks first. Two copies of one person no longer cancel each other out.
- A conversation file from another phone can only suggest names. Its words are marked as not heard by this phone, it cannot speak for this phone's owner, and oversized work is stopped.
- Corrections such as "I meant Tuesday", "scratch that" and "matlab mangalvaar" flag the earlier statement, as do two different values for the same subject. Words after an introduction are no longer lost.
- Reported speech and ordinary words ("He said my name is Rahul", "main vegetarian hoon") are no longer taken as the speaker's name. Titles such as Dr. are skipped.
- Checking holds the processor awake and shows a notification, so a locked phone should not stall it. Not yet confirmed on a phone.
- If storage fills up, recording continues and saving is retried; at the end the words are kept until saved or discarded.
- Passages show "Live draft only" when no second model checked them.
- Hindi and Hinglish number words are compared; broken lakh amounts are repaired or flagged.
- A name hint that replaces another real name (Aditya, Aditi) stays uncertain.
- Deleted text is also cleared from the database log; the app lock covers open dialogs; names with Hindi joiners can be shared.
- Android 7 is now the minimum. The optional backend uses ws 8.23.4 and refuses phone numbers in Indic digits. Its checks cannot recognise a named person's private details, so never send them.
- Word error rates here ignore number style (8,000 = eight thousand) unless marked strict. On the emulator's clips 0.9.17 scored 4.07%, or 8.72% strict.
- Still open: accuracy on real Indian voices, short or distant speech, overlapping speakers, and app-level database encryption.

### Changes in 0.9.17
- A recording now ends for falling behind only after 60 seconds of unprocessed audio, instead of 4.
- Emulator checks now save, update and read a three-hour conversation.

### Changes in 0.9.16
- English checking tells Whisper the names of registered people (up to 12). On 72 synthetic clips, names exactly right rose from 37 to 63 when the speaker's name was listed and to 49 when it was not; no wrong or invented names appeared, including in 24 clips without names. Names remain unconfirmed suggestions. See tools/benchmark_name_hints.py.
- 0.9.15 was the first version since 0.9.6 to build an APK and pass the emulator's functional checks.

### Changes in 0.9.15
- Long meetings: up to three hours. Clips waiting to be checked are kept until checking finishes (ceiling: four times the recording, 10 minutes to 6 hours) instead of about 17 minutes of audio and 90-second rounds. Progress is shown and saved every 20 passages.
- Temporary audio is encrypted with a key held only in memory, so leftovers cannot be read after the app closes.
- Password-protected backup and restore. Restoring only adds what is missing.
- Optional app lock using the phone's own screen lock; hides the app in recent apps.
- English word error rate now also ignores number style ("10,000" = "ten thousand"). Both rates are printed; the 5% target uses the number-aware rate. Different values still count as errors.
- The conversation database is still protected only by Android's own storage encryption. Changing its format is deferred until a build runs on a phone, because a faulty migration could destroy recordings.
- None of this has been run on a phone.

### Changes in 0.9.14
- Several phones in one room: each phone marks its owner in People (This is me). A conversation can be sent as an encrypted file and combined on another phone. Recordings are lined up by shared words, not clocks. Words an owner spoke come from that owner's phone; two phones claiming one passage leaves it for review; originals are kept. Unrelated conversations are refused. In-room use only: no server and no Internet permission.
- One host phone can instead import everyone's encrypted voice profile and record alone.
- Added a 27-voice synthetic speaker benchmark with the real CAM++/Silero models (tools/benchmark_many_voices.py, results in validation/many-voices-0914.txt). No thresholds were changed. Synthetic speech varies less than real people, so real-voice testing is still required.
- Removed two unused native library wrappers, about 8 MB per 64-bit phone before compression.
- Combining and the owner setting have not been run on a phone.

### Changes in 0.9.13
- Long pasted text no longer freezes name checking. Added 20,000 random-passage and long-text checks.
- Corrected the message shown when another app held the microphone for the whole recording.
- Tried tolerating slightly varied sections during voice registration. Rejected: the repeat sample still failed and, with 10-second sections, 2 of 3 mixed-voice samples passed.
- With the original query set, the same registrations recognise 6/11 known voices, against 8/11 on the held-out set. Report both.

### Changes in 0.9.12
- Recording continues when the phone is locked or another app is open. A foreground service shows a notification with Stop. Voice registration still needs the app open.
- If Android refuses the service, the app keeps the screen on instead and says when leaving the app stops a recording.
- On Android 10+, the app reports when a call or another app took the microphone, instead of leaving an unexplained gap.
- A conversation can be shared as text after a warning. Unconfirmed names and disputed words stay labelled.
- Not yet built into an APK or tested on a phone.

### Changes in 0.9.11
- The screen stays on while recording, registering a voice or refining. Previously the display timeout paused the app and ended the recording.
- Everyday phrases such as "call me again", "main theek hoon" and "मैं घर पर हूँ" are far less likely to be treated as names, learned as voice aliases or removed from notes. "Call me ..." is now only a weak suggestion.
- Dark mode, font size, display size, language and foldable changes no longer interrupt a recording.
- Words spoken after the last checkpoint are saved if the window is destroyed during recording.
- Deleted database content is overwritten; search treats % and _ as plain text; expired audio is removed when the app is reopened after deep sleep.
- QA reports working functions separately from speech accuracy. Accuracy targets are unchanged. Packaging now checks 16 KB page support.
- Release signing reads SHIVAI_KEYSTORE, SHIVAI_KEYSTORE_PASSWORD, SHIVAI_KEY_ALIAS and SHIVAI_KEY_PASSWORD from the environment.
- This version has not been built into an APK or tested on a phone.

### Changes in 0.9.10
- Voice enrollment now uses eight-second acoustic windows. Three consistent windows and at least twelve seconds of detected speech are required. A sample can extend up to forty seconds if speech is insufficient. A mixed or provisional window rejects the sample rather than being silently ignored.
- Explicit Hindi no longer uses Whisper Base for refinement: the public Hindi benchmark exposed severe error rates. Hindi Vosk remains the no-extra-model fallback.
- On supported 64-bit phones (at least 5 GiB RAM), an **optional experimental** Hindi-specific IndicConformer ONNX model can be imported and explicitly enabled from Settings. The pinned 137,507,239-byte model is verified by SHA-256; the APK includes only its 2,700-byte tokenizer and license, no extra model weights. It runs locally through the existing sherpa-onnx AAR. The Hindi model supplies no calibrated token confidence, so name suggestions require confirmation and all different readings are retained for review. This path has been host-compiled against real Android and library API classes but not run on a phone.
- For an unknown voice, an immediately adjacent explicitly spelled name from strongly matching clean speech can be offered as a tentative correction. No voice alias is learned from this evidence; names are never automatically enrolled.
- See LOCAL-VALIDATION.md and validation/public-asr-0910.txt for the measured results, and tools/benchmark_public_asr.py for opt-in reproduction. Human benchmark audio/transcriptions are not in the repository.

This is an experimental offline build, not a commercial release. The preview package `com.shivai.memory.preview` remains separate from production. It has no Internet permission. Never upload raw conversations or voice embeddings.

## Local candidate: changes from 0.9.8
* Actual paired Vosk/Whisper host output showed that Vosk's high-confidence but inaccurate draft was frequently overriding a substantially better Whisper pass. Prefer adequately supported Whisper wording, preserve disputed alternatives, and prioritize names, amounts and commitments even if the Vosk draft appears confident.
* Protect the type of a claim as well as its numbers. Conflicting currencies go to Needs review even if no second recognizer is available. An explicitly spelled name following an introduction can be offered as a provisional correction; do not create a voice alias from that weaker evidence.
* Add a third acoustic view when halves disagree; only suggest a known profile when multiple enrolled clips and a larger separation support it. Do not use provisional features for enrollment, session alias learning or unknown cluster creation.
* Compared five local speech-recognition candidates (Whisper Base, Small, Turbo, streaming Zipformer and Moonshine Base) plus Vosk draft results. Base remains default; Small is an experimental optional pack, not the recommended upgrade. The other alternatives are not integrated or bundled.
* Actual Silero/CAM++ synthetic audio tests now supplement synthetic-vector tests. They still reveal enrollment and recall failures. No thresholds were lowered to make a release gate pass.
* Stricter release gates: <=5% synthetic WER, every expected spoken name exact, zero false introductions / wrong supported names, >=80% supported-correct names, every tracked fact and claim cue retained. The gates remain failing. A complete synthetic run is not proof of physical phone performance or real-world accuracy.
* Optional tools/benchmark_groq.mjs verifies the fixed synthetic fixtures by default without sending anything. Use the owner's existing localhost synthetic-only relay to compare against the cloud model only after checking free-tier limits and explicit consent. It is not a production recording endpoint.

## Changes from 0.9.7 (historical)
* Accurate and Balanced modes schedule local Whisper review during capture, prioritizing low-confidence text and introductions. Immediate Vosk draft text is still shown first; this is not native streaming Whisper. Review work is bounded, and unfinished retained audio may be reviewed explicitly rather than blocking Stop.
* Check disjoint portions of sufficiently long speech for a consistent voice before matching a registered profile. Close matches or inconsistent voices remain unresolved. Review a proposed speaker's passages as a batch before assigning them; a stale or manually edited passage prevents the batch update.
* Use token-level evidence for an introduced name; uncertain names or contradictory introductions remain provisional. No automatic enrollment, even when a name is heard.
* Group local evidence-linked notes into Action items, Decisions, Key facts and Needs review. Conditional statements, negation and nearby corrections are marked for review without inventing a replacement task or fact.
* Optional compact build omits the 44,458,845-byte bundled Hindi Vosk ZIP; Hindi can be restored from its exact checked model file using Settings. Other local speech and voice models are unchanged. Actual APK size requires an Android build.
* The optional multilingual Whisper Small Q5 model is a separately imported, hash-verified file for eligible higher-memory 64-bit phones. It is not included in the APK; this option failed the expanded host benchmark and has not undergone device testing. The base model remains default.
* The expanded 18-clip synthetic host corpus still fails exact names and critical facts. Do not release or push this checkpoint. See [LOCAL-VALIDATION.md](LOCAL-VALIDATION.md).

## Changes from 0.9.6 (historical)
* Corrects the too-short Whisper encoder context for explicit English/Hindi clips: 1024 minimum rather than 512. No additional model binary is bundled.
* Rejects essentially silent PCM and exceptionally weak Whisper output. Low-confidence or disputed self-introduction names remain suggestions and cannot create a session voice alias.
* Compares canonical digit and English number phrases (including Indian grouping), timing and negation; preserves alternative wording for flagged conflicts and allows user corrections. Contextual interpretation is still limited.
* Saves an available draft promptly, avoids automatically re-running attempted live clips, and allows unattempted clips to be refined explicitly within the original short audio expiry. Native inference remains cooperative, so actual latency needs device tests.
* Expands synthetic speech acceptance to ten clips with strict word error, exact names, no false introductions, tracked critical facts and silence. The local corpus currently FAILS on one name. This is an unreleased checkpoint, not an installable or validated APK. See [LOCAL-VALIDATION.md](LOCAL-VALIDATION.md).
 
## Changes from 0.9.5 (historical)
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
The candidate is deliberately not pushed. Use local validation first; do not dispatch or publish this candidate before the quality gates are met. For local build: Java 17, Gradle 8.13, Android SDK 36, NDK 28.2.13676358 and CMake 3.22.1.

```sh
python3 tools/fetch_models.py
python3 tools/fetch_voice_models.py
gradle :app:assembleDebug :app:assembleDebugAndroidTest --no-daemon
bash tools/check-preview.sh

# Alternative architecture-specific compact candidate:
gradle -PshivaiSplitApks=true -PshivaiCompact=true :app:assembleDebug :app:assembleDebugAndroidTest --no-daemon
python3 tools/check_apk_packages.py --compact
# Offline logic checks; archived speech gate intentionally still fails:
bash tools/run_local_checks.sh
```

CI verifies Java logic, mock providers, signed debug APK / unsigned release AAB compilation, exact APK installation and emulator smoke tests with a synthetic speech fixture. New regression cases cover same-name references, ambiguous match rejection, introduction patterns, critical-word disagreements, correction and short note evidence; Android tests cover duplicate-name profile IDs, preserved manual edits, interrupted-session recovery and the live Whisper worker. Synthetic tests do not measure actual conversational word error rate or real speaker accuracy.

## Required next validation
* Real Android devices and consenting speakers, including English, Hindi, Hinglish, similar voices, two same-name speakers, unrelated names, near ties, multiple microphones, noise, audio overlap, and an unfamiliar speaker introducing themselves. Compare against human transcripts.
* Benchmark the time to first draft, updated text, post-Stop completion, capture overruns, thermal/memory behavior, battery and long meetings. Calibrate speaker thresholds; evaluate actual change detection and overlap-aware diarization.
* Test DB migration from 0.9.1 on a backup, permission denial, interruption, low storage, phone calls, cancellation and recovery. The preview is not a production upgrade.
* Pending: robust background recording, enrollment quality calibration, better contextual notes, automatic consent-scoped cross-device synchronization/revocation, encryption of sensitive storage, backup/restore, commercial licensing and Play Store release. No cloud credentials or cross-device service are included.

The production bundle is unsigned; do not publish the debug preview as a production update. Confirm model redistribution rights, sensitive-data handling and applicable store policies before release.
