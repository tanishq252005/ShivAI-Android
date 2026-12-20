# ShivAi 0.9 private Android preview

This offline preview installs alongside the previous app under com.shivai.memory.preview. It has its own empty database. Enrol voice samples again under People with permission. There is no network permission. Legacy cloud experiments are hidden and the backend is unnecessary.

## Build and verify

Use the Build test APK workflow. For local builds install Java 17, Gradle 8.13, Android SDK 35, NDK 28.2.13676358 and CMake 3.22.1. From this directory run the following commands.

```sh
python3 tools/fetch_models.py
python3 tools/fetch_voice_models.py
gradle :app:assembleDebug --no-daemon
bash tools/check-preview.sh
```

The last command requires a connected test emulator. The workflow checks Java logic, mock providers, APK compilation, emulator installation, initial screen, permissions, SQLite edits and search, both Vosk model initializations, Silero and CAM++ initialization and Whisper JNI inference on silence. Check that all steps pass before relying on a build. CI debug signing may differ between builds.

## Expected behavior

Accurate mode opens the Vosk draft first and checks retained speech with Whisper on the device after Stop. The original draft remains available. A separate copy opens if refinement succeeds while viewing the draft. Balanced offers up to three clips for optional review. Fast uses live recognition alone. Matching is optional and provisional. Correct text and names in Full transcript. A group review applies only to strong matches in that conversation. Notes select excerpts and may miss details.

## Release checks still required

* Test on real low-memory and recent Android phones. Check permission denial and recovery, app interruption, silence, noisy rooms, recording duration, deletion, font scaling and rotation.
* Compare actual English, Hindi and mixed-language recordings against human transcripts. Test enrolled and unfamiliar voices separately. Record wrong assignments and unknown speakers. Evaluate corrections, batch confirmation, temporary file cleanup and a 30-minute session.
* Test a consenting two-person exchange with pauses. Say “My name is Riya. I will send the report by Friday.” Then “मेरा नाम है राहुल। मैं कल बजट भेजूंगा।” Test the languages separately first. Verify the names, tasks, timing and draft fallback. The app does not separate simultaneous speech.
* Confirm model redistribution rights, especially CAM++ weights, and third-party notices before distributing. Review privacy disclosures and sensitive local storage. Establish protected release signing, verify the current store requirements and test the release bundle before publishing. Never distribute a preview as a production update.
