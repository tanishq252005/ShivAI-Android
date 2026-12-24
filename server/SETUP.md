# ShivAi on Firebase: free plan (Spark)

Everything runs on Firebase's no-cost Spark plan: no card, no Blaze.

| Feature | Free Firebase service | Free limit (roughly) |
|---|---|---|
| Login, profiles | Authentication + Firestore | 50,000 reads / 20,000 writes a day |
| Events, tables, seating | Firestore (the host's phone works out the seating) | same |
| Send by code | Firestore (encrypted on the phone; deleted when picked up) | 1 MB per part, up to 8 parts |
| Who's who | Gemini through Firebase AI Logic (no key in the app) | Gemini free daily quota |
| Protection | App Check with Play Integrity | 10,000 checks a day |

When a limit is reached, that feature pauses until the next day. Nothing is charged.

Project: **ShivAi** (`shivai-5a2d9`). Its public identifiers are in `gradle.properties`.

## Done
- Project created, with Analytics off
- Android app `com.shivai.memory` registered
- Email/Password sign-in on
- Firestore database in Mumbai (`asia-south1`), production mode

## Still to do
1. **Security rules:** Firestore > Rules: paste `server/firestore.rules` and click Publish.
2. **Gemini (AI Logic):** Firebase console > AI Logic > Gemini Developer API > Enable API. This accepts the Gemini API terms and switches on App Check enforcement for Gemini.
3. **App Check:** App Check > Apps > ShivAi Android > Play Integrity. It needs the SHA-256 fingerprint from Play Console (App integrity > App signing key certificate).
   For test APKs from GitHub, add the debug token shown in Logcat (`DebugAppCheckProvider`) under Manage debug tokens.
4. **Admins:** sign up in the app (Events tab). In Authentication > Users, copy your UID. Then in Firestore, create collection `admins`, document ID = your UID, field `role` = `admin`.

## Optional, needs Blaze
`server/functions` holds a Cloud Functions version of these features (server-side Gemini key, Storage relay). It is not used on the free plan.
