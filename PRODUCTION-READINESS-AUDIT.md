# ShivAI production-readiness audit — initial repository review

**Audit target:** `core-reliability-0.9.2`  
**Audit branch:** `production-hardening-0.9.7`  
**Repository:** `tanishq252005/ShivAI-Android`  
**Scope:** Static review of repository structure and selected Android, SQLite, Node backend, configuration, and validation files. This is not a completed security audit or release approval.

## Executive assessment

The current code is an offline-first Android preview with a separate optional Node.js cloud-review/test relay. It already contains meaningful safety controls: no Internet permission in the preview manifest, explicit non-personal text confirmation for cloud review, disabled-by-default providers, bounded request sizes, fixed request timeouts, no provider-key logging in the documented workflow, conservative speaker-name suggestions, and a substantial release-validation checklist.

It is **not production-ready yet**. The repository documentation itself identifies missing physical-device validation, sensitive local database encryption, backup/restore, commercial privacy/licensing review, and production multi-user backend authentication. Do not publish the current preview as a production update.

## Architecture observed

- Android app: Java / Android Gradle Plugin, min SDK 23, target SDK 36, version 0.9.6.
- Local speech stack: Vosk, Whisper JNI, Silero VAD, CAM++ / Sherpa-ONNX and a local note engine.
- Local persistence: SQLite via `SQLiteOpenHelper`, schema version 7.
- Optional backend: Node.js 22+ HTTP server with WebSocket support.
- Optional providers: Gemini, GPT, Claude, Grok live evaluation and Groq STT; disabled by default and quota-gated.
- CI: GitHub Actions workflow for builds and test/preview validation.
- Existing tests: JVM regression tests, backend Node tests and Android instrumentation smoke test.

## Findings and required work

### P0 — release blockers

1. **Sensitive data at rest:** The app-private SQLite database is not independently encrypted. Decide and implement a threat-model-appropriate encryption approach, including migration and recovery testing. Do not silently replace the database or risk losing existing memories.
2. **Production identity and authorization:** The optional backend currently uses one shared bearer token. This is suitable only for a controlled single-owner prototype, not a commercial multi-user service. Design per-user authentication, revocation, scoped authorization, per-user quotas and abuse controls before exposing it to customers.
3. **Real-device evidence:** Synthetic audio tests do not establish real-world transcription or speaker-recognition accuracy. Run the documented consented-device evaluation and report language-specific WER, false high-confidence matches, recall, timing, thermal behavior, memory and battery.
4. **Recording lifecycle:** Validate interruption, app backgrounding, phone calls, microphone contention, permission revocation, low storage and process death on real devices. Background recording is not currently enabled; do not claim otherwise.
5. **Backup and restore:** Implement and test a user-safe backup/restore path with clear encryption, retention, export and deletion behavior. The current app disables Android automatic backup; this is not a substitute for a verified backup design.
6. **Release signing and migration:** Keep signing credentials outside source control; test upgrade and rollback/migration behavior from supported installed versions. The current preview release bundle is unsigned.
7. **Privacy and licensing:** Verify consent UX, retention/deletion behavior, model and dependency redistribution rights, provider terms and applicable privacy/store obligations before commercial distribution.

### P1 — backend hardening

8. Add explicit request-method and content-type checks to every route, including the Groq route (which currently validates method and exact content type but is reached before the main review route's shared handling).
9. Add layered rate limits suitable for the actual deployment topology. The current server has single-process concurrency gates and provider attempt quotas, but these are not a substitute for per-user/IP edge limits in a multi-instance deployment.
10. Make quota reservation safe for multiple backend instances. Current JSON-file quota state and in-process locks are single-process only.
11. Add graceful shutdown and explicit health/readiness endpoints that do not expose secrets or provider configuration.
12. Add structured operational metrics and tracing without recording transcript bodies, audio, bearer tokens or provider credentials.
13. Define reverse-proxy limits, trusted proxy behavior, TLS termination, request-size limits, WebSocket origin policy and connection lifecycle.
14. Add tests for malformed JSON, chunked oversized bodies, duplicate query parameters, invalid authorization, provider timeouts, quota-file corruption, concurrent requests, WebSocket disconnects and shutdown.
15. Add deployment-specific circuit breaking and bounded retries only where operations are safe to retry. Preserve the current no-automatic-retry behavior for sensitive audio tests unless idempotency is proven.

### P1 — Android data and reliability

16. Review SQLite foreign-key constraints and lifecycle cleanup for people, voice samples, memories, lines and cloud reviews.
17. Add explicit retention and deletion tests covering all related rows and temporary audio files.
18. Test schema migrations from every supported prior schema using copied databases and recovery backups.
19. Review local secrets/token storage and protect sensitive preferences using Android Keystore-backed encryption where appropriate.
20. Verify that temporary audio and model-processing artifacts are removed after success, failure, cancellation and process death.
21. Add crash-safe checkpoints and verify that interrupted recordings clearly show what was and was not saved.
22. Add accessibility, large-font, reduced-motion, low-RAM and battery-saver checks to the UI test matrix.

### P2 — performance and scale

23. Measure actual P50/P95 latency before introducing Redis or other infrastructure.
24. Profile SQLite query plans and add indexes only where measurements justify them.
25. Add bounded pagination to every growing history/list query and test large datasets.
26. Measure model cold-start, warm-start, inference time, memory, thermal throttling and battery consumption on target phones.
27. Verify audio chunk queues remain bounded and report overruns rather than silently dropping data.
28. Use background work only where Android lifecycle and foreground-service requirements are correctly satisfied.
29. Introduce a durable job queue only if cloud workloads require it; keep local-first recording functional without the queue.
30. Add idempotency to any future remote operation that can create duplicate records or incur provider charges.
31. Add horizontal scaling and load balancing only after quota state, authentication and job processing are moved to shared, durable infrastructure.
32. Use Brotli/Redis/circuit breakers only where the protocol, hosting environment and measured workload justify them; these are not blanket requirements for an offline Android app.

## Existing safeguards worth preserving

- Preview manifest currently has no Internet permission and disallows cleartext traffic.
- Cloud review requires explicit user confirmation that submitted text is non-personal and non-confidential.
- Cloud providers and live/audio experiments are disabled by default.
- Provider request quotas are reserved before outbound calls; failed attempts count.
- The backend caps text/body sizes and uses provider request timeouts.
- Cloud review is separate from offline memory and does not automatically upload normal recordings.
- Speaker-name suggestions remain provisional; the UI/data model distinguishes candidates from confirmed identities.
- Shared voice profiles are explicitly marked shared/unverified.
- Existing release-validation documentation correctly distinguishes synthetic tests from real-world accuracy evidence.

## Verification status

This initial review used source inspection only. No code changes to runtime behavior have been made in this audit commit. No Gradle build, Node test suite, emulator run, physical-device test, penetration test, load test or backup restoration was executed in this environment.

## Recommended implementation order

1. Freeze and preserve the current preview branch.
2. Establish reproducible baseline builds and tests locally/CI.
3. Resolve P0 privacy, storage, authentication, device-validation and release-signing blockers.
4. Harden backend multi-user security and shared-state behavior before public exposure.
5. Add measured performance improvements and scale infrastructure only when needed.
6. Run the full release acceptance matrix and publish a signed candidate only after evidence is complete.

**Release decision: NOT APPROVED for public production release.** This is a preliminary engineering assessment, not a claim that all listed risks are present or that all controls have been independently verified.
