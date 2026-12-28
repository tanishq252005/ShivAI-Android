> 0.9.15 note: the 18 `speech-benchmark` and `speech-held-out` clips in this repository were generated again with flite 2.2 (voices awb, slt, rms) because the original audio was not available. Emulator scores from 0.9.15 on are not directly comparable with the saved 0.9.10 results.

# ShivAi 0.9.10 — local source checkpoint, NOT RELEASE READY

**Date:** 21 December 2026. **Status: WITHHELD.** No APK build, GitHub push, provider calls, paid API use, or physical-device tests in this checkpoint.

## Fresh independent speech evaluation
Two fixed consecutive test batches (rows 0–9 and 10–19 per language) of the public VoiceArena MonsoonASR Open-ASR-leaderboard en-IN and hi-IN datasets (CC BY 4.0, conversational/spontaneous speech). 40 clips total, 353 English reference words and 363 Hindi reference words. Downloaded privately to temporary host storage; only speech and reference text were used, not demographic attributes or identity. No recordings or raw human transcripts retained in the checkpoint. Hindi lattice scoring used the first acceptable variant of each token, hence this strict WER is not the official lattice score. These are small exploratory batches, not a representative or speaker-disjoint device benchmark.

| Metric | Vosk draft | Whisper Base | Hindi IndicConformer candidate |
|---|---:|---:|---:|
| English first batch (10 clips) | 32.39% | 11.74% | N/A |
| English second batch (10 clips) | 20.71% | 9.29% | N/A |
| Hindi first batch (10 clips) | 34.25% | 111.60% | 27.62% |
| Hindi second batch (10 clips) | 35.16% | 104.95% | 24.18% |

Aggregate Hindi draft 126/363 errors = 34.71%; IndicConformer 94/363 = 25.90% (25.4% fewer errors). WER can exceed 100% because of insertion errors. The app's Base arbitration replay was 78.45% and 35.16% in the two Hindi batches. Optional IndicConformer arbitration matched its raw WER while retaining the alternate draft for every differing text. Reject invalid UTF-8 replacement characters. Real Hindi output remains far above the target; the pack is explicitly experimental.

Host Hindi CTC inference real-time factor (duration normalized) 0.102 and 0.100, versus Vosk 0.309 and 0.299. The first batch's Vosk and Indic timings were separate runs with different concurrent workload; these are approximate host-only measurements, not claims of mobile latency or streaming capability. CTC runs on completed segments while Vosk supplies interim text. The optional CTC JNI API does not offer a hard abort; worker uses bounded input and queue, elapsed deadline check after return, and safe draft fallback. Physical testing is required before recommending it.

Source models:
- Base and Vosk: existing pinned hashes and revisions in tools/fetch_models.py.
- IndicConformer community ONNX conversion: https://huggingface.co/daxpatel235/sherpa-onnx-indicconformer-hi-ctc-int8/tree/a8ffc1367991f55519533c4f83f5bc383a7a35a4 (MIT, underlying AI4Bharat fine-tune). Verified model SHA-256 00da0b531b40ca5e85047d228be4737d3d2b2a7c3b02cb47b43c74a512a7db3e and tokenizer SHA-256 152e58dc9469feb8f74fb006245616ad7cd91b3f7a5ace72ec53f970db10c981. Source conversion was described by the publisher, not independently rebuilt; licensing and mobile runtime need further release review.
- Dataset cards: https://huggingface.co/datasets/VoiceArena/MonsoonASR-Open-ASR-leaderboard-en-IN and https://huggingface.co/datasets/VoiceArena/MonsoonASR-Open-ASR-leaderboard-hi-IN.

A separate NVIDIA Nemotron 3.5 0.6B streaming multilingual model (official sherpa-onnx 2.0.4 archive, 651 MiB extracted, local archive SHA-256 c6bf5e0df765f9d5b43bc9e0536d4b4b3e7d40bdf5ecf13e45f134c51c05ae3a, not independently publisher-verified) scored 11.05% WER and 3/10 exact synthetic names, 14/18 facts, 13/18 claim facts. Real first-batch WER 13.15% English and 22.65% Hindi; no supported name score is available from the tested API. It is not bundled or integrated. An additional Hindi-specific IIT Madras fine-tuned Whisper Small community GGML conversion (pinned ukta-app/indic-whisper-ggml revision a3d637b81797a1d680e6933b71058ac9e00681fd, verified SHA-256 6813fed7ffa6c3fa14490c1f1788d2d8b6e3b7badf59a2f75fb4c5c21cf00f3f) scored 35.36% and 47.80% Hindi WER; host RTF 0.886 and 0.913, significantly weaker than IndicConformer, not integrated. Whisper Base beam search scored the same 8.72% WER and 5/10 names as the earlier greedy candidate: no evidence to replace greedy.

## Enrollment and speaker recognition
Actual hash-verified CAM++ and Silero outputs generated from three flite voices, two distinct same-voice scripted sessions, gap cases and deliberate within-window voice switches. Both policies were applied to identical synthetic audio; the earlier policy uses four 5-second windows and may silently skip mixed windows, new production EnrollmentQuality uses 8-second windows and a cap of 40 seconds. Similarity thresholds were not lowered. Raw embeddings in validation/host-enrollment-0910.tsv are synthetic only.

| Result | Previous 5 seconds | Candidate 8 seconds | Ruled-out 10 seconds |
|---|---:|---:|---:|
| Clean plus repeat registrations | 4/6 | 5/6 | 6/6 |
| Registrations with speech gaps | 0/3 | 2/3 | 2/3 |
| Unsafe mixed samples accepted | 2/3 | 0/3 | 1/3 |
| Recognized held-out known-voice queries | 4/11 | 8/11 | 8/11 |
| Incorrect known-voice suggestions | 0 | 0 | 0 |
| False suggestions for unknown voices | 0/5 | 0/5 | 0/5 |
| Mixed queries abstained | 4/4 | 4/4 | 4/4 |

This is a replay of the actual model outputs and production policy, not a phone or real-biometric benchmark. Earlier baseline repeat enrollments use the earlier per-session acceptance without imposing cross-profile checks (a permissive baseline); candidate samples are also checked against existing/competing profiles. Candidate doesn't reach the unchanged 80% known-speaker recall requirement, one clean repeat fails, and similar real voices still require calibration. Retained 8s instead of 10s due to mixed acceptance safety. Spelling follow-up policy passes synthetic transcript and acoustic-vector unit tests. A separate fresh audio probe of four names and their explicit spellings scored 0/4 correct names and 0/4 correct spellings; Vosk alphabet grammar also scored 0/4, not deployed. The actual audio-to-name gate remains failed; follow-up is a tentative correction only.

## Build and regression status
- Java sources type-checked using JDK 21, Java 8 source/target, Android 15 Robolectric API JAR and actual pinned sherpa-onnx 2.0.4 / Vosk Android 0.3.75 / declared Kotlin, OkHttp, Okio and JNA dependencies. Resource IDs were generated as compile-only stubs. This is stronger than syntax parsing but **not** Android Gradle compilation, resource linking, JNI ABI validation or emulator installation.
- 15 pure JVM regression suites, 3 UI-gate tests, 6 package-gate tests, 6 mock backend tests pass. Existing and new measured quality gates intentionally exit nonzero. See validation/local-regressions-0910.txt and backend-regressions-0910.txt.
- APK size not measured: optional Hindi adds no bundled model weights, only 2.7 KB token table and small source/license overhead. Model requires optional 137.5 MB storage. No current APK produced.
- Real-person speaker testing, Hindi/Hinglish live transcription, physical-device timing, release security and signing remain blockers.

---

# ShivAi 0.9.9 — local source checkpoint, NOT RELEASE READY

Date: 21 December 2026 (India). Source follows the private, unreleased 0.9.8 checkpoint based on branch core-reliability-0.9.2 at 3a0c1fa52186bef29e276b18548e21df8871fa66. No GitHub push, CI dispatch, Android APK build, or live cloud requests performed. No user recordings, voice samples, or API keys are included.

## Measured transcription

All complete model runs use the same 18 scripted English synthetic clips and silence. Native host Whisper was freshly compiled from the official pinned a8d002cfd879315632a579e73f0148d06959de36 source. Base, Small, Turbo, Vosk English, Zipformer model files and Silero/CAM++ were verified against pinned published hashes (Zipformer token file also verified by the publisher Git blob hash). Moonshine archive was obtained from the official sherpa-onnx release; recorded archive SHA-256 is a provenance digest, not independent publisher validation.

| Engine | Strict aggregate WER | Exact names | Tracked numeric/time/negation facts | Claim-type checks | Mean host decode |
|---|---:|---:|---:|---:|---:|
| Whisper Base Q5 (fresh) | 8.72% | 5/10 | 16/18 | 15/18 | 2,817 ms |
| Whisper Small Q5 | 11.05% | 5/10 | 15/18 | 15/18 | 8,727 ms |
| Whisper Large V3 Turbo Q5 | 9.30% | 5/10 | 17/18 | 15/18 | 45,891 ms |
| Sherpa streaming Zipformer English 20M INT8 | 55.23% | 0/10 | 8/18 | 5/18 | 270 ms |
| Sherpa Moonshine Base English INT8 | 13.37% | 5/10 | 15/18 | 12/18 | 233 ms |

Host durations are not handset or live capture latency. Runs used two inference threads under different host loads. Streaming Zipformer and Moonshine do not provide name confidence spans in these test outputs; they are not eligible for the trusted-name gate. No additional large model is bundled. Small and Turbo each had one wrong supported name. Base had one correct supported name and no wrong supported names. The original corpus is small, and synthetic pronunciation of unfamiliar names can itself be ambiguous. Do not alter the reference, hard-code expected names, or treat abstention as correct recognition. Public FLEURS dataset sample retrieval was attempted but the data endpoint returned HTTP 404; no human-speech benchmark completed.

The new gate requires <=5% aggregate strict WER, all expected names, zero false introductions and wrong supported names, >=80% supported-correct names, all numeric/time/negation facts and claim cues, and empty silence output. **All tested candidates FAIL.** The old tracked-fact metric is retained separately for comparability; the claim checks are deliberately stricter (e.g., budget vs picture with the same number). These are still lexical checks, not semantic truth verification.

## Paired actual-engine arbitration replay

Vosk Python 0.3.45 used the identical pinned English Vosk model (Android runtime differs) to decode the same audio, storing synthetic output and word confidences. The original Java decision logic from 0.9.8 was replayed against those Vosk outputs and the archived Base outputs; current decision logic was replayed using the same outputs, then the fresh Base outputs.

| Primary wording replay | WER | Names | Tracked facts |
|---|---:|---:|---:|
| 0.9.8 arbitration | 38.37% | 2/10 | 9/18 |
| 0.9.9 arbitration (same inputs) | 8.72% | 5/10 | 16/18 |
| 0.9.9 arbitration (fresh Base) | 8.72% | 5/10 | 16/18 |

In the fresh replay, 16/18 passages preserved competing review wording; all six passages with a wrong name or tracked fact were flagged for review. These are offline decision replays, not a measurement of a real Android live recording. The quality gain is due to selection of an existing stronger output; this does not repair underlying model transcription.

## Actual synthetic speaker model inference

Used sherpa-onnx Python 2.0.4 with the same pinned Silero and CAM++ models as Android and generated five Flite voice variants, distinct utterances, varying speech speeds, and four concatenated mixed-voice examples. Kal16 is treated as a synthetic variant of Kal, not another person. Replay uses deployed Java cosine/profile and two-half consistency logic. Enrollment clips are approximations rather than full 20-second enrollment sessions.

* Original synthetic set: 6/11 correct known-speaker suggestions, 0 wrong known, 0/5 unfamiliar voices incorrectly matched, 4/4 mixed examples abstained. Final conservative candidate has the same counts because Kal has only one strict usable enrollment clip. A less constrained exploratory three-view variant produced 8/11 but was rejected as it allowed weaker-sample evidence.
* New held-out phrases and speaking speeds: 7/11 known suggestions, 0 wrong known, 0/5 unfamiliar false matches, 4/4 mixed examples abstained.
* Both sets miss the 80% known-match synthetic gate. Small sample counts cannot prove a <1% false-match rate. No real speakers, overlap diarization evaluation, or device calibration completed.

A new three-view path suggests a known profile only if the voice is provisionally consistent, has adequate duration, has at least two known samples and a large margin. This cannot enroll, teach a name or cluster unknown speakers. Real-world threshold validation remains mandatory.

## Other checks

15 JVM suites, 3 Python UI checks and 6 synthetic package checks passed. All 6 backend mock tests passed. Java sources parsed without syntax errors (29 files); no complete Android compilation. Compact package payload reduction from the prior checkpoint is still 44,458,845 bytes uncompressed; no new actual APK size measurement, physical phone tests or device latency results.

No API key was requested, read, used or uploaded. The optional synthetic Groq driver dry-run verified all 18 fixed audio hashes and made no network call. For a permitted live comparison, run the existing configured backend locally, verify the provider's no-charge limits, and then use:
```sh
node --env-file=backend/.env tools/benchmark_groq.mjs --confirm-synthetic-free-tier
```
It uses only fixed synthetic audio with explicit attestation, at most six requests per invocation, no automatic retry, and resumes missing clips within the local relay's quotas. Actual free availability depends on the owner's account. Results are private local files, not committed.

## Replay commands

```sh
mkdir -p build/quality-tests
javac -encoding UTF-8 -d build/quality-tests app/src/main/java/com/shivai/memory/{SpeakerMath,NoteEngine,NameDetector,ConversationIdentity,TranscriptPolicy,LiveDraft,ProfileTransfer,EnrollmentQuality,SpeechAccuracy,CriticalFacts,LiveWorkQueue,VoiceConsistency,VerifiedModelPack,NameEvidence,SpeakerReview}.java tests/*.java
java -cp build/quality-tests com.shivai.memory.WhisperQualityReport validation/reference-combined.tsv validation/host-base-099.tsv
java -cp build/quality-tests com.shivai.memory.PolicyReplayReport validation/reference-combined.tsv validation/host-vosk-099.tsv validation/host-base-099.tsv
java -cp build/quality-tests com.shivai.memory.SpeakerEmbeddingReport validation/host-speakers-099-held-out.tsv
```

Model binaries and third-party native source are not included. Use the existing fetch scripts and CMake wrapper in tools/host-benchmark for fresh Base inference. Actual Android build and local install follow README. No Git push until stringent gates and consented real-device testing pass.

## Long real speech, 0.9.18 (host computer, not a phone)
tools/voice_samples.py joins public MonsoonASR recordings into meetings and cuts them the way the app does. Strict WER of the checked text: English 18.1-18.5% and 20.4-20.8%; Hindi (optional IndicConformer) 28.0% and 43.2-46.5%.
Whisper sometimes skips the first words of a passage. Tried and rejected because no gain held on both halves: silence around each passage, waiting for a pause before cutting, timestamp decoding, and restoring opening words from the draft. The live draft stays visible under changed passages.

## Three languages, 0.9.19 (GitHub runners and emulator)
compare_models.py ran 13 offline models on 120 clips each of Monsoon en-IN, Monsoon hi-IN (spelling variants accepted) and MUCS 2021 Hindi-English. collect_outputs.py joined clips into conversations, cut them several ways and saved every model's text; rules were chosen on even conversations and checked on odd ones. Whisper Base: Hindi 162%, Hinglish 177-188%. Parakeet 110M English 7-8% on whole clips. With pause cutting at 3-15 s the Java code scored: English setting 9.1-9.2%; Hinglish setting English 11.9-15.1%, Hindi 18.0-20.2%.

## User's test recordings, 0.9.21 (this workspace, sherpa-onnx 2.0.4 on CPU)
Five public recordings sent for testing, kept out of the repository. Hindi read sentences (three speakers, two at 8 kHz) came out nearly word for word, with occasional errors such as खरगोश written as खरकोंश. Harvard and film English was exact apart from one word. Four words invented from silence and two English remarks routed to Hindi were fixed. Key points: 17 notes on content with nothing to note, now 7.

## Names from known people (Dec 2026)

The app now passes "likely names" to the speech pass: registered voices, then people met at events in the last 30 days (most recent first, at most 60). The English model (Parakeet 110M) listens for them with gentle hotword boosting (modified beam search, score 1.0), and `NameMatch` repairs a misheard introduction to a listed name only when exactly one listed name clearly sounds like it and the heard word is not itself a real name. Ties (Rahul/Rahil) and real names that are not listed are left as heard; a repaired name stays unconfirmed.

Host replay on the ten introduction clips (s1-s4, s7, s8, h1-h4), shipped Parakeet 110M int8, real decodes (`tests/NameMatchTest.java` pins the greedy outputs):

| Setting | Names right | Wrong listed name |
|---|---|---|
| No list (before) | 5/10 | 0 |
| Ordinary event list of 30 names, greedy + repair | 9/10 | 0 |
| Ordinary event list, boosted + repair | 9/10 | 0 |
| Event list with near-twins (Rahil, Samar, Nehal, Aditya…), boosted + repair | 8/10 | 0 |
| Boost score 2.0-3.0 (rejected) | 6-7/10 | 1-2 (Rahul→Rahil, Sameer→Samar) |

Word error rate on all 18 clips with an attendee list: 4.65% boosted vs 5.81% greedy; beam search without names is unchanged (5.81%) and about 1.8x slower on the host. Sameer ("Samuel") is not repaired: two listed names fit. Outsider check: none of 446 common names absent from the list, and none of 19 modern names tested, are renamed to a listed person. 95 popular recent names were added to `KnownNames` for this. Limits: synthetic voices only, one speaker style, small set; real Indian voices are still needed, and names introduced in Hindi script are not boosted (Parakeet is English-only).
