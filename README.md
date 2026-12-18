# ShivAi Android v0.8 — offline voice AI test

Android test build for consent-based conversation transcription, provisional speaker names and key points. Recording, speaker matching and base note extraction run locally, without API keys. Internet permission supports a separate, explicitly initiated text-only review; no automatic uploads.

## What's new in v0.8 (test build)

- Silero VAD detects speech on the phone and gates optional refinement of unrecognized audio.
- Sherpa-ONNX runs CAM++ speaker embeddings for consented voice enrollment and utterance matching. Old Vosk samples are preserved but cannot be matched with CAM++; re-register each person in People, with their consent.
- Voice matches and self-introductions are still tentative until confirmed. One Vosk utterance may contain multiple speakers; no overlapping-speaker diarization is implemented.
- Vosk still receives the full audio stream and supplies live words. Groq remains a separate opt-in speech comparison; normal conversation recordings are not uploaded. Do not infer any latency or accuracy improvement until device tests are complete.
- The private debug build fetches exact model/library bytes and validates SHA-256. The dependency files can also be installed directly into app/libs and app/src/main/assets/models before running `python3 tools/fetch_voice_models.py`. Verify model-weight redistribution rights and notices before commercial release.

### Device test checklist

1. Install as a test build. Do not uninstall an existing app with important Memories to resolve a signing mismatch without a backup.
2. Verify Record starts, live Vosk words appear, and no-speech recordings do not create notes.
3. Re-register a consenting voice in a quiet environment; test it against the same and a different consenting speaker, including Hindi and Hinglish.
4. Test a clear self-introduction and verify that its name is tentative, not silently enrolled.
5. Test two people with pauses, then overlapping utterances; manually correct uncertain labels. Measure time to first draft and stop-to-save versus 0.7.
6. Test airplane mode, older Android hardware, cancellation, and permissions. Optional local Whisper and existing Groq comparison should still work.

## What's new in v0.7
- **Settings → Test Groq Whisper** compares the same explicitly consented fictional audio with local Vosk and Groq-hosted Whisper Large V3 Turbo. Groq uses 10-second audio chunks dispatched while recording (this is not native live streaming); each test is capped at 60 seconds. A separate Grok option remains disabled by default.
- Choose automatic, English or Hindi recognition for Groq. The Vosk comparison uses the selected offline language. Compare first-text timing, chunk round-trip times and finalization; no benchmark has yet shown an improvement. Groq speech transcription does not identify people or diarize speakers.
- Groq receives only expressly permitted test audio; ordinary recordings, voices, speaker recognition and saved notes stay offline. No AI key is embedded in the APK. No test output is saved. See the setup and free-tier precautions in [backend/README.md](backend/README.md).

## Previous v0.6 functionality
- Settings → **Test Grok live** opens a separate 60-second speech test. It streams a consenting, fictional sample to Grok and runs Vosk on the same PCM to compare text, speaker separation and time-to-first-text. The transcript is temporary and never becomes a memory. The result is not biometric identification.
- Existing local recording, voice registration, name suggestions, Whisper refinement, and notes are unchanged. Grok is disabled by default; no paid billing, no automatic cloud calls. The backend now needs `cd backend && npm ci` (Node 22+).
- The test is limited to 1 session per UTC day, 3 lifetime attempts by default and 60 seconds per session. Cloud failure leaves the local test available. Obtain and verify a genuine no-charge speech grant before enabling. See [backend setup](backend/README.md).
- The test uses documented streaming speech API events, but no live credential calls or real-phone accuracy tests were performed in CI.

## Previous v0.5 functionality
- **Balanced offline (default)**: Vosk supplies a draft while recording. Live text accumulates during speech. Stopping saves the existing Vosk draft and local notes immediately, without loading Whisper. Balanced offers optional refinement of up to three priority segments, favoring self-introductions and missing text. Accurate offers optional refinement of all retained speech; Fast mode uses only Vosk. The optional pass saves a separate copy, preserves the original draft, and never makes cloud calls. Temporary audio expires after five minutes unless refinement is running, and is removed upon completion, discard, a new recording, or app close. Vosk word confidence is a heuristic, not a calibrated accuracy guarantee. A high-confidence error may be missed; benchmark on actual phones. Existing accurate-mode preference moves to Balanced unless the user explicitly chooses Accurate in v0.4.
- Optional cloud text review: **Gemini** corrects a permitted draft, **GPT** extracts explicitly stated facts/decisions/tasks, **Claude** makes summaries/action items. Each provider is selected individually. No provider is called automatically, and one review does not trigger the other providers. All three integrations are implemented with official API endpoints and tested using mock responses; live calls require a deployed HTTPS backend and eligible keys/credits.
- Settings → Configure and test cloud AI; use the synthetic test excerpt. A memory also has a separate optional AI review section. Only manually entered or reviewed non-personal, non-sensitive/non-confidential excerpts may be sent. No raw audio, voice vectors, or recorded transcript is automatically uploaded. Do not submit actual identifying or private information to free-tier services. Results remain separate from the original transcript and are saved only if requested. SQLite v4 adds the cloud_reviews table without altering existing memories/profiles.
- See [backend/README.md](backend/README.md) for configuration, cost and privacy limits. Without credentials, internet or available quota, the offline app continues functioning normally.

## Existing local features
- **Accurate offline** transcription uses the multilingual Whisper Base Q5 model via whisper.cpp. The fast Vosk option remains available for budget phones. Choose the mode and Hindi/English before recording. Accurate mode offers a separate optional refinement pass after the initial draft is saved; that pass may take time. Vosk handles the initial speech boundaries and experimental speaker features, then is released before Whisper loads. If Whisper fails, the app retains available Vosk transcription and labels the conversation Vosk or mixed, rather than pretending it used Whisper.
- When someone says "My name is Riya" or "मेरा नाम राहुल है", the app detects the explicitly stated name from recognized speech. With separate permission for acoustic matching, it can provisionally associate other speech in the same conversation with that name using session-only voice similarity. A known voice suggestion does not override a direct self-introduction. Names remain unconfirmed and editable; introductions do not automatically register permanent voice profiles. Speaker association may fail with short speech, unrecognized names, background noise or overlap.
- Key points are selected from individual recognized sentences where punctuation is available. Full recognized speech remains separately accessible. This is an extractive classifier, not a generative model; it may omit or misclassify information.
- Up to five voice samples per enrolled person. Existing SQLite v1/v2 records are migrated to v3. Memories display the actual speech engine used.

## Device testing
Target Android 6.0+ (API 23), with ARM and x86 32/64-bit native build variants. Recommend **3 GB+ RAM and 800 MB+ free storage** in accurate mode; use fast mode on weaker devices. Compatibility is not guaranteed and Whisper accuracy/performance have not been benchmarked on phones. No physical-device test yet.
1. Choose **Accurate offline — Whisper Base** and English (India) or Hindi (India).
2. In People, register consenting people's voices; optionally add another sample.
3. Record with consent for transcription and separately opt into acoustic matching. Pause for a couple of seconds between speakers.
4. Have an unregistered speaker clearly state "Hello, my name is [name]." Then speak naturally for several seconds and pause. Later have that person speak again.
5. Watch the live transcript while speaking. Stop and verify that Vosk notes appear without a Whisper wait. If desired, choose Refine transcript and check the separate Whisper or mixed copy. Review Key points and Full transcript. Confirm suggested names.
6. Test with airplane mode. Accurate mode uses app-private temporary PCM files; deletes them after processing and clears leftover sessions on app startup. Transcripts and explicitly registered voice features stay in the private SQLite database; not independently encrypted. No background microphone recording. Deletion is available in the app.

Accuracy is not guaranteed, especially for unfamiliar names, code-switching, accents and overlapping speakers. Speaker similarity thresholds are provisional, not calibrated identity probabilities. Notes are not verified facts.

## Build
Android Studio, JDK 17, SDK 35, NDK 28.2.13676358, CMake 3.22.1 and Gradle 8.13.
Run `python tools/fetch_models.py` first; it verifies Vosk model archives, Whisper Base Q5 model (~57 MiB) and whisper.cpp v1.7.6 source commit. Then run `gradle :app:assembleDebug`. CI downloads the model packs and runs Java unit tests plus mocked backend tests before building. APK is in app/build/outputs/apk/debug/app-debug.apk. Models and upstream source are omitted from Git and re-fetched at build time.
The APK contains all four downloaded recognition/speaker assets and the ~65 KB trained note classifier. A different debug-signing certificate may prevent updating over another APK. Do not uninstall before protecting important data. Commercial distribution needs a protected signing key, release policy and physical-device testing.

## AI engines
- Audio-to-text: Whisper Base multilingual 5-bit quantization (accurate mode), Vosk small Indian English and Hindi (fast/fallback).
- Voice comparison: Vosk x-vector speaker model, multi-sample cosine matching and temporary in-session aliases.
- Notes: compact local multiclass model trained on 178 authored synthetic English/Hindi/Romanized Hindi examples. It selects and cleans excerpts; no GPT/Gemini/Claude requests.

Third-party notices are in app/src/main/assets/licenses. Model and library sources: https://alphacephei.com/vosk/models , https://github.com/alphacep/vosk-api , https://github.com/ggml-org/whisper.cpp , https://huggingface.co/ggerganov/whisper.cpp and https://github.com/java-native-access/jna.
