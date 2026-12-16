# ShivAi Android v0.3 — offline conversation memory

Android test build for consent-based conversation transcription, provisional speaker names and key points. No internet permission, accounts or paid AI API calls.

## What's new
- **Accurate offline** transcription uses the multilingual Whisper Base Q5 model via whisper.cpp. The fast Vosk option remains available for budget phones. Choose the mode and Hindi/English before recording. Accurate mode refines speech **after you stop recording**; processing may take time. Vosk handles the initial speech boundaries and experimental speaker features, then is released before Whisper loads. If Whisper fails, the app retains available Vosk transcription and labels the conversation Vosk or mixed, rather than pretending it used Whisper.
- When someone says "My name is Riya" or "मेरा नाम राहुल है", the app detects the explicitly stated name from recognized speech. With separate permission for acoustic matching, it can provisionally associate other speech in the same conversation with that name using session-only voice similarity. A known voice suggestion does not override a direct self-introduction. Names remain unconfirmed and editable; introductions do not automatically register permanent voice profiles. Speaker association may fail with short speech, unrecognized names, background noise or overlap.
- Key points are selected from individual recognized sentences where punctuation is available. Full recognized speech remains separately accessible. This is an extractive classifier, not a generative model; it may omit or misclassify information.
- Up to five voice samples per enrolled person. Existing SQLite v1/v2 records are migrated to v3. Memories display the actual speech engine used.

## Device testing
Target Android 6.0+ (API 23), with ARM and x86 32/64-bit native build variants. Recommend **3 GB+ RAM and 800 MB+ free storage** in accurate mode; use fast mode on weaker devices. Compatibility is not guaranteed and Whisper accuracy/performance have not been benchmarked on phones. No physical-device test yet.
1. Choose **Accurate offline — Whisper Base** and English (India) or Hindi (India).
2. In People, register consenting people's voices; optionally add another sample.
3. Record with consent for transcription and separately opt into acoustic matching. Pause for a couple of seconds between speakers.
4. Have an unregistered speaker clearly state "Hello, my name is [name]." Then speak naturally for several seconds and pause. Later have that person speak again.
5. Stop and wait until refinement completes. Check that the memory displays Whisper (or Vosk/mixed if fallback occurred). Review Key points and Full transcript. Confirm suggested names.
6. Test with airplane mode. Accurate mode uses app-private temporary PCM files; deletes them after processing and clears leftover sessions on app startup. Transcripts and explicitly registered voice features stay in the private SQLite database; not independently encrypted. No background microphone recording. Deletion is available in the app.

Accuracy is not guaranteed, especially for unfamiliar names, code-switching, accents and overlapping speakers. Speaker similarity thresholds are provisional, not calibrated identity probabilities. Notes are not verified facts.

## Build
Android Studio, JDK 17, SDK 35, NDK 28.2.13676358, CMake 3.22.1 and Gradle 8.13.
Run `python tools/fetch_models.py` first; it verifies Vosk model archives, Whisper Base Q5 model (~57 MiB) and whisper.cpp v1.7.6 source commit. Then run `gradle :app:assembleDebug`. CI downloads the model packs and runs Java unit tests before building. APK is in app/build/outputs/apk/debug/app-debug.apk. Models and upstream source are omitted from Git and re-fetched at build time.
The APK contains all four downloaded recognition/speaker assets and the ~65 KB trained note classifier. A different debug-signing certificate may prevent updating over another APK. Do not uninstall before protecting important data. Commercial distribution needs a protected signing key, release policy and physical-device testing.

## AI engines
- Audio-to-text: Whisper Base multilingual 5-bit quantization (accurate mode), Vosk small Indian English and Hindi (fast/fallback).
- Voice comparison: Vosk x-vector speaker model, multi-sample cosine matching and temporary in-session aliases.
- Notes: compact local multiclass model trained on 178 authored synthetic English/Hindi/Romanized Hindi examples. It selects and cleans excerpts; no GPT/Gemini/Claude requests.

Third-party notices are in app/src/main/assets/licenses. Model and library sources: https://alphacephei.com/vosk/models , https://github.com/alphacep/vosk-api , https://github.com/ggml-org/whisper.cpp , https://huggingface.co/ggerganov/whisper.cpp and https://github.com/java-native-access/jna.
