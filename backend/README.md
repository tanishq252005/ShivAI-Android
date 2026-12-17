# Optional ShivAi cloud review backend (development prototype)

The Android app records offline and identifies tentative names locally. This backend adds optional **one-at-a-time** text review using three official APIs. It does not transcribe audio, receive recordings/voice embeddings or automatically upload transcripts. In particular Google Gemini unpaid services prohibit submission of personal, sensitive or confidential information. Use synthetic examples or genuinely non-personal, non-confidential material only; do not rely on basic identifier checks for anonymization. Do not send other people's private conversations. Output is an unverified separate review.

| Provider | Role |
| --- | --- |
| Gemini | Correct punctuation/spelling in a permitted transcript draft |
| GPT | Extract explicitly stated decisions, facts, deadlines and tasks |
| Claude | Concise summary, action items and open questions |

## Quick interactive setup on your own laptop (Node.js 22+)
From the Git repository, run:
```powershell
cd backend
node setup.mjs
node --env-file=.env server.mjs
```
Setup prompts for each eligible model ID and masks provider key entry. It never calls an AI API and preserves existing quota counters. You can start with Gemini alone. Leave GPT and Claude disabled until you have verified no-charge API grants. If you already configured the backend, you may rerun setup to add another provider.

For a temporary Android test, install cloudflared from the official Cloudflare documentation. In another terminal, run `cloudflared tunnel --url http://127.0.0.1:8787`. Copy the temporary HTTPS origin printed by Cloudflare into ShivAi. In a third terminal within backend, run `node setup.mjs --show-app-token` and privately enter the app access token in ShivAi (not a provider key). Keep both the server and tunnel running. The endpoint is reachable from the internet, so keep the random token private, never reuse it, and stop the tunnel when finished. This temporary tunnel is not production hosting.

## Manual configuration (Node.js 22+)
1. Copy `.env.example` to `.env` inside backend. Generate a random access token with the command in the example. Do not put the token or any provider key in Git, the APK, chat messages or public configuration.
2. In the official developer consoles, check your **actual API eligibility and limits**. Gemini free-tier projects may have a no-charge quota; GPT and Claude do not have guaranteed recurring free API credits. Free chat accounts or consumer subscriptions are not API credentials. Leave unavailable providers disabled.
3. Create a provider API key only if you have a permitted, verified no-charge allowance or existing free promotional grant. Use a model ID listed in your particular account as eligible. Put it in `GEMINI_MODEL`, `GPT_MODEL` or `CLAUDE_MODEL`. Do not activate paid billing or auto-recharge for this credit-only experiment. Set that provider's ENABLE and CREDIT_ONLY_ACK to true only after confirming these safeguards. The backend does **not** verify provider balances or guarantee zero billing; the operator must enforce a provider-side spending ceiling or use an account without paid funding.
4. Set DAILY_LIMIT and TOTAL_LIMIT per provider (defaults: 3 and 10 lifetime attempts). Failed requests also count. Quotas are counted before requests in an atomically updated local state file, persist across normal restarts, and never automatically reset the lifetime count. Daily limits reset UTC, not provider-specific time zones. These are request caps, not currency caps. Keep the state directory on persistent storage; never reset it to bypass quotas. One server process only.
5. Run `node --env-file=.env server.mjs` from the backend directory. Local server binds 127.0.0.1:8787 by default. Run `node --test server.test.mjs` to test without provider calls.
6. Host behind a trusted HTTPS reverse proxy with a valid public TLS certificate, forwarding only the documented API routes. Use a persistent private state directory and prevent request body/access token logging at the proxy. The app accepts an HTTPS origin only, does not follow redirects and does not accept raw provider keys.
7. On Android, Settings → Configure and test cloud AI. Enter the HTTPS origin and the backend access token. Select a provider task and use the synthetic example; read the confirmation before sending. A conversation can save a review separately. No backend means no cloud review; the offline workflow still works.

The backend requires a bearer access token for both GET /v1/status and POST /v1/review. It declines concurrent reviews, oversized text, obvious emails/phone numbers/URLs, and requests lacking the explicit non-personal attestation. Responses never include API credentials; no transcript or provider response is persisted server-side. These checks cannot prove that text is non-personal. The backend sends only the explicitly submitted text to the selected provider. A test-mode shared token is appropriate for a controlled single-owner prototype, **not for commercial multi-user distribution**. Before release require individual authentication, revocable credentials, per-user and global quotas, provider-side billing controls, independent privacy/security review, and production hosting with persistent quota state. No live provider requests have been tested as part of this build.

Official policies and docs:
- Gemini terms and free-tier pricing: https://ai.google.dev/gemini-api/terms and https://ai.google.dev/gemini-api/docs/pricing
- OpenAI API billing: https://help.openai.com/en/articles/9039756-managing-billing-for-chatgpt-and-the-api-platform
- Claude API pricing: https://platform.claude.com/docs/en/about-claude/pricing
