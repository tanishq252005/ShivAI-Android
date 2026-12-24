# ShivAi server: setup (about 30 minutes, once)

The server does three things:
- **Events:** accounts, events with tables, timed table shuffles and each person's next table.
- **Who's who:** finds people's roles, such as founder or investor, through Gemini. The Gemini key lives only here, never in the app.
- **Send by code:** passes a meeting from one phone to another. The meeting is locked on the phone first, and the key is part of the code the people share, so the server cannot read it. Files are deleted after 24 hours.

Firebase App Check makes sure only the real ShivAi app can call it. Until the four GitHub variables in step 6 are set, the app hides these features and stays fully offline.

## 1. Firebase project
1. Go to https://console.firebase.google.com and click Add project. Name it, for example, `shivai`.
2. Upgrade to the **Blaze** (pay as you go) plan, which Cloud Functions require. Set a **budget alert** (Google Cloud console > Billing > Budgets) at, say, ₹1,000 a month.
3. Build > **Storage** > Get started. Pick a location in India, `asia-south1` (Mumbai).
4. Build > **Firestore Database** > Create database, also in `asia-south1`. It only keeps the daily call counter.

## 2. Register the Android app
Project settings > General > Add app > Android, with package name `com.shivai.memory`.
Then note three values from the app's settings card: **App ID** (`1:…:android:…`), **Web API key** and **Project ID**. They are identifiers, not secrets.

## 3. App Check
1. Build > App Check > Apps > ShivAi Android > **Play Integrity**: register it.
   It needs the **SHA-256 certificate fingerprint** from Play Console > your app > Test and release > App integrity > App signing key certificate. Add the upload key certificate too.
2. To test with the GitHub test APK: open it once, look in Logcat for `DebugAppCheckProvider` and its debug token, then add that token under App Check > Apps > ⋮ > Manage debug tokens. Remove it later.
3. Once the app works: App Check > APIs > Cloud Storage and Firestore > **Enforce**. The functions check App Check themselves.

## 3b. Sign-in and admins (for events)
1. Build > **Authentication** > Get started > Sign-in method > **Email/Password** > Enable.
2. Make yourself (and any other organisers) an **admin**:
   - Sign up in the app first (Events tab > Create account).
   - In Authentication > Users, copy your **User UID**.
   - In Firestore > Start collection, name it `admins`. Use your UID as the document ID, and add one field `role` = `admin`.
   Only admins see "Create an event" and the host controls. Remove the document to remove admin rights.

## 4. Deploy (on your computer)
```
npm install -g firebase-tools
firebase login
cd server
cp .firebaserc.example .firebaserc        # then put your Project ID in it
firebase functions:secrets:set GEMINI_API_KEY   # paste the key when asked; it is never shown again
cd functions && npm ci && cd ..
firebase deploy --only functions,storage,firestore:rules
```
When asked for `GEMINI_MODEL`, press Enter to accept `gemini-3.5-flash-lite`, or type another model name from https://ai.google.dev/gemini-api/docs/models. When asked for `DAILY_ROLE_CALLS`, accept 2000 or choose your own cap.

The deploy prints the function addresses, for example `https://asia-south1-shivai-12345.cloudfunctions.net/roles`. The **server address** is everything before `/roles`: `https://asia-south1-shivai-12345.cloudfunctions.net`.

## 5. Make the Gemini key safe
- It is stored only in Google Secret Manager by the command above. Never paste it into app code, a commit or a chat.
- In Google AI Studio or Cloud console > Credentials, restrict the key to the **Generative Language API**.
- If the key ever appeared anywhere else, delete it and create a new one.

## 6. Connect the app (GitHub)
Repository > Settings > Secrets and variables > Actions > **Variables** tab > New repository variable. Add four:

| Name | Value |
|---|---|
| SHIVAI_SERVER | the server address from step 4 |
| FIREBASE_APP_ID | App ID from step 2 |
| FIREBASE_API_KEY | Web API key from step 2 |
| FIREBASE_PROJECT_ID | Project ID |

Run "Play release bundle" again. The new bundle shows **Who's who** in each conversation and **Send by code** / **Combine using a code** under "Recorded on several phones?".

## Costs
Cloud Functions, Storage and Firestore stay within the free monthly allowance at small scale. Gemini Flash-Lite is billed per word sent. A one-hour meeting is roughly 10,000 words, which costs a fraction of a rupee per Who's who request at current prices; check https://ai.google.dev/pricing. The daily cap stops runaway costs.
