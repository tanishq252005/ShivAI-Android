# ShivAi Android v0.2 — offline test build

Native Android prototype for consent-based conversation transcription and selected key points. Uses the same package ID and test signing key as the original ChatGPT-created v0.1 APK, so installing over that build should retain names and conversations. Different signing keys are incompatible; don't uninstall a build containing important data without first preserving it.

## What's new
- High-similarity voice matches now display the possible name directly beside the words and notes, clearly marked **unconfirmed**. Medium-confidence matches are shown as suggestions. The user can confirm or correct each speaker. Older saved suggestions are also displayed as tentative names.
- Register up to five samples per person (one initial sample plus the four latest additional samples). Similarity matching checks the saved samples for each distinct person. Existing profiles are retained by the SQLite migration.
- **Key points** is the default memory view. **Full transcript** preserves all recognized words for review.
- A separate local machine-learning note classifier (multiclass logistic regression using word and pair-of-words features) selects relevant utterances and labels possible tasks, decisions or key points. It also detects timing mentions and removes selected verbal fillers without rewriting facts. It is trained on 178 authored synthetic English, Hindi and Romanized Hindi examples. The classifier weighs about 65 KB, is shipped in the APK and requires no AI API. This is a limited **extractive** note model, not a generative LLM; it may omit important items or misclassify statements. It does not fix recognition errors or translate between languages.
- Search includes tentative names as well as confirmed speakers and recognized text.

## Install and test
Android 6.0 (API 23)+; ARM32/ARM64 and x86/x86-64 included. Recommend at least 2 GB RAM and 500 MB free storage. Device compatibility/accuracy not guaranteed; no physical-device performance or microphone tests have been run. The APK is a privately signed testing build, not a Play Store release.
1. Install the APK over the original v0.1 if it was signed by the same certificate. If Android reports a conflicting signature, do not uninstall the old app unless important conversation data has been preserved.
2. Open People, register a consenting person's voice, and optionally add another natural 22-second sample in a different quiet setting. If the app cannot obtain enough frames, retry.
3. Choose the conversation's language in Record. Consent to transcription and separately to experimental acoustic matching. Speak one at a time; pause between turns.
4. Watch live selected notes. Stop; memory opens in the Key points tab. Tap Full transcript to inspect everything. Review/confirm the name by tapping the speaker review button.
5. Test in airplane mode. Raw audio is not retained. No background recording. No internet permission.

## Architecture
- Speech recognition: Vosk Android 0.3.75, small Indian English 0.4 (36 MB) and Hindi 0.22 (42 MB).
- Speaker matching: Vosk x-vector speaker 0.4 (13 MB), cosine similarity and conservative provisional thresholds. Not calibrated identity confidence; names are not treated as verified until manually confirmed.
- Note model: local supervised classifier, Java inference, extractive selection. Train/export with `python tools/train_notes.py` (requires scikit-learn); the exported weights are already included.
- Storage: SQLite v2 retains v1 data; app-private storage, not independently encrypted. Profiles and memories can be deleted.
- All three original speech/speaker model archives are embedded. Only the selected language is loaded; the note model is small enough to use alongside speech recognition. No extra paid AI calls.

## Build
Install Android Studio, SDK 35 and JDK 17. Open this project folder. Run `python tools/fetch_models.py` (Windows: `py tools/fetch_models.py`) once to place and verify all three original model archives. Use Android Studio's Build APK(s) or Gradle 8.13:
```
gradle :app:assembleDebug
```
A CI workflow is included. The delivered APK was built with AAPT2, D8, Eclipse compiler, the API 35 platform stub jar and Vosk/JNA AARs, then signed with the same testing certificate used for the earlier delivered v0.1. The private key is not included in source. Establish a protected release keystore before commercial distribution.
Tests in tests/ exercise synthetic note, negation and speaker similarity examples; they do not demonstrate real-world accuracy or device compatibility.

## Third-party
Original models: https://alphacephei.com/vosk/models
Vosk Android: https://github.com/alphacep/vosk-api
JNA: https://github.com/java-native-access/jna
See app/src/main/assets/licenses. Original speech model binaries are omitted from source ZIP to keep it small, but bundled in the APK.
