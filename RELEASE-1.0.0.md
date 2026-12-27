# ShivAi 1.0.0: Google Play release steps

Package name: `com.shivai.memory`. Version 1.0.0 (code 32).

## 1. Create your upload key (once, on your own computer, keep it forever)
```
keytool -genkeypair -v -keystore shivai-upload.jks -alias shivai -keyalg RSA -keysize 4096 -validity 10000
```
Store the .jks file and both passwords in two safe places. Never put them in the repository or send them in chat.
With Play App Signing (the default for new apps), Google holds the final app key. If you lose this upload key, Google can reset it.

## 2. Let GitHub sign the bundle
Go to the repository, then Settings > Secrets and variables > Actions > New repository secret. Add four secrets:

| Name | Value |
|---|---|
| SHIVAI_UPLOAD_KEYSTORE_B64 | output of `base64 -w0 shivai-upload.jks` (on Mac: `base64 -i shivai-upload.jks`) |
| SHIVAI_KEYSTORE_PASSWORD | keystore password |
| SHIVAI_KEY_ALIAS | `shivai` |
| SHIVAI_KEY_PASSWORD | key password |

Then open Actions > "Play release bundle" > Run workflow on branch `release-1.0.0`. The `ShivAi-1.0.0-play-bundle` artifact holds `ShivAi-1.0.0.aab` and a size report. Its last lines must say `PLAY_BUNDLE_OK` and "Bundle signed with your upload key".

## 3. Play Console
1. Create app: name ShivAi, default language English (India), App, Free.
2. Upload the .aab first to **Internal testing**, install it from Play on two or three real phones, and record one real meeting on each. Only then promote it to Production.
3. **If your Play developer account is a personal account created after 13 Nov 2023**, Production stays locked until a closed test has had at least 12 testers opted in for 14 days in a row. In that case, "deployment tomorrow" means starting the closed test tomorrow. Organisation accounts (registered business, D-U-N-S number) do not have this rule.

## 4. Store listing (draft, edit freely)
**Short description (80 max):** Record, transcribe and remember conversations — offline, in Hindi, English and Hinglish.

**Full description:**
ShivAi turns your conversations into searchable memory, entirely on your phone.

• Private by design. Speech recognition, speaker recognition and note-making run on the device, and recordings and transcripts stay on your phone. The internet is used only for your account, events, sending a conversation by code (end-to-end encrypted) and optional role suggestions.
• Hindi, English and Hinglish. ShivAi detects the language by itself, and writes Hinglish in Roman letters.
• Events. Tables, timed shuffles and your next table, plus a list of who you met and where.
• Knows who spoke. Register the voices of people who agree to it, and ShivAi labels who said what.
• Key points. Amounts, dates, decisions and tasks are pulled out as notes you can check against the transcript.
• Search across scripts. Searching "design" also finds डिजाइन.
• Share or back up. You choose what to share, and backups are encrypted with your own password.

Always tell people before you record them and get their consent. Recording laws differ by place.

**Category:** Productivity. **Contact email:** (yours). **Privacy policy URL:** required. Publish PRIVACY.md on a public page (for example GitHub Pages or your website) after filling in its placeholders.

## Download size
From Google Play on a typical phone (arm64): about 163 MB at install (app 41 MB plus core models 122 MB: Hinglish, voices, Hindi live draft). The English accuracy pack (166 MB) and the Hindi accuracy pack (131 MB) download through Google Play only when someone first picks that language. Hindi and Hinglish work without the Hindi pack, using the Hinglish model alone, which is less accurate. English needs its pack.

## 5. App content answers
- **Data safety (without the server, i.e. the four GitHub variables not set):** "Does your app collect or share any of the required user data types?" → **No**. Everything stays on the phone.
- **Data safety (with Firebase on, as now):** Yes, the app collects data.
  - **Personal info: Name and Email address**, for account management and app functionality (events sign-in and the profile tablemates see). Collection is optional: only people who sign in.
  - **App activity: Other user-generated content** (role, organisation, about; and conversation text when someone taps Who's who). Purpose: app functionality. Sent to Google's Gemini free tier, where Google may use it to improve its products, so say "shared" with Google for that.
  - Meeting files sent by code are end-to-end encrypted, and deleted when picked up.
  - All data is encrypted in transit. Users can delete their profile and account; add an account-deletion request link (Play requires one for apps with accounts).
  - Audio and voice profiles never leave the phone.
- **Permissions:** Microphone, used for recording conversations the user starts. Foreground service types: *microphone* (ShivAi's recording; the declaration should show recording continuing, with the notification visible, after the user leaves the app) and *data sync* (added by Google's own Play Asset Delivery library, which installs the English and Hindi packs). For data sync, say it is used only by Google Play Asset Delivery to install language packs the user asked for.
- **Ads:** No. **Target audience:** 18+. **Content rating:** fill in the questionnaire (no violence, no user-to-user communication) for an Everyone/3+ type rating.
- **Government app / financial features / health:** No.

## Server
See server/SETUP.md. Without it, the app works fully offline.

## 6. What is verified, and what is not
Verified automatically on every build: unit suites, emulator install and launch through every screen, the release bundle split as Play serves it (base under 200 MB on every phone type), all models present, no network permission, 16 KB native library alignment, not debuggable.

Not yet verified: real phones (low-end 4 GB, mid-range and flagship), real meetings in ordinary rooms, and Indian voices for speaker recognition. Hinglish word accuracy on hard mixed speech is still below target (about 46–50% word errors on the test set; English 5.7% in English mode, Hindi about 11% counting the same word in either script as correct). Launch with these stated limits, or label the first release as early access.
