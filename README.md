# ShivAi — Android test build v0.1

Native Android prototype for consent-based offline conversation transcription. Android 6.0 (API 23) or newer is targeted; ARM32/ARM64 and x86/x86-64 included. No phone can be guaranteed compatible without testing; recommend at least 2 GB RAM and 500 MB free storage, with more RAM for smoother recording. First language use extracts its model into private files. Only one language model is loaded at a time.

## Install & test
Use the signed APK delivered separately. Android may ask you to allow your chosen file manager to install from unknown apps. Review that prompt; turn the permission off again when done. This is a privately signed test APK, not a Play Store release.

1. Open ShivAi, select English (India) or Hindi, allow mic permission.
2. Register a voice via People → Register a voice. Consent separately and speak alone for 22 seconds. If the sample cannot produce enough speaker frames, retry.
3. Record → Start recording; consent to transcript and, optionally, acoustic speaker matching. Speak slowly, with pauses between speakers. Stop to save.
4. Review suggested names in Memories. Names are never automatically asserted as identity, and unknown self-introduction detection is a heuristic.
5. Airplane-mode test: record after extraction to confirm no cloud dependency.

Uses Model / SpeakerModel from Vosk 0.3.75 with small Indian English 0.4 (36 MB), Hindi 0.22 (42 MB) and x-vector speaker 0.4 (13 MB). There is no INTERNET permission. Model archives stay in the APK. Only text and explicitly enrolled voice embeddings are kept in SQLite; raw recordings, background recording, and LLM-generated summaries are not implemented. Voice similarity is low-confidence research functionality; thresholds are provisional, not calibrated. Separate language modes, not robust code-switching. Overlap and short speeches can be inaccurate. No performance benchmarks or physical-device test yet. App-private storage is not independently encrypted. Delete people or all records from settings.

## Build using Android Studio / Gradle
Install Android Studio, SDK 35 and JDK 17. Open this project folder. Run `python tools/fetch_models.py` (Windows: `py tools/fetch_models.py`) once to place and verify the three original Apache-2.0 model archives. Use Android Studio's Build APK(s) or Gradle 8.13:
```
gradle :app:assembleDebug
```
APK: app/build/outputs/apk/debug/app-debug.apk. CI workflow available for a private GitHub repo, no additional AI credits required. Use the workflow artifact or Android Studio's debug signing to install. The delivered APK was compiled with AAPT2 8.13, D8 8.13, Eclipse compiler, the API 35 platform stub jar, and official Vosk/JNA AAR dependencies; signature and package metadata verified. The signing certificate is temporary and not included in the source. A build signed with a different key requires uninstalling the old one (export or save any important data first). For distribution establish a protected release keystore and conduct privacy, performance, accessibility, Play policy and physical-device QA.

## Third-party
Original model downloads: https://alphacephei.com/vosk/models
Vosk Android: https://github.com/alphacep/vosk-api
JNA: https://github.com/java-native-access/jna
See app/src/main/assets/licenses. Model binaries omitted from this source ZIP to keep the project small; the APK contains all three.
