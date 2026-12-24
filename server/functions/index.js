// ShivAi server on Firebase (Cloud Functions, Cloud Storage, Firestore).
// - roles: who's who in a conversation, through Gemini. The Gemini key lives only here.
// - meetings: passes an end-to-end encrypted meeting file from one phone to another.
//   The key never reaches the server, so it cannot read meetings. Files expire after 24 hours.
// Every call must carry a valid Firebase App Check token (the real app from Google Play).
"use strict";

const { onRequest, onCall } = require("firebase-functions/v2/https");
const { onSchedule } = require("firebase-functions/v2/scheduler");
const { defineSecret, defineString } = require("firebase-functions/params");
const { initializeApp } = require("firebase-admin/app");
const { getStorage } = require("firebase-admin/storage");
const { getAppCheck } = require("firebase-admin/app-check");
const { getFirestore, FieldValue } = require("firebase-admin/firestore");
const crypto = require("crypto");
const roles = require("./roles");
const meetings = require("./meetings");
const events = require("./events");

initializeApp();
const GEMINI_API_KEY = defineSecret("GEMINI_API_KEY");
const GEMINI_MODEL = defineString("GEMINI_MODEL", { default: "gemini-3.5-flash-lite" });
const DAILY_ROLE_CALLS = defineString("DAILY_ROLE_CALLS", { default: "2000" });
const OPTS = { region: "asia-south1", cors: false, maxInstances: 10, memory: "256MiB", timeoutSeconds: 60 };

async function appCheck(req) {
  const token = req.header("X-Firebase-AppCheck");
  if (!token) throw Object.assign(new Error("App Check token missing"), { status: 401 });
  try { await getAppCheck().verifyToken(token); } catch { throw Object.assign(new Error("App Check failed"), { status: 401 }); }
}
/** A cap on Gemini calls per day, so a bug or abuse cannot run up the bill. */
async function withinDailyLimit() {
  const day = new Date().toISOString().slice(0, 10);
  const ref = getFirestore().doc(`usage/roles-${day}`);
  const n = await getFirestore().runTransaction(async (t) => {
    const s = await t.get(ref);
    const count = (s.exists ? s.data().count : 0) + 1;
    t.set(ref, { count, at: FieldValue.serverTimestamp() }, { merge: true });
    return count;
  });
  return n <= Number(DAILY_ROLE_CALLS.value());
}
function fail(res, e) {
  const status = e.status || 500;
  res.status(status).json({ error: status === 500 ? "server error" : e.message });
  if (status === 500) console.error(e);
}

exports.roles = onRequest({ ...OPTS, secrets: [GEMINI_API_KEY] }, async (req, res) => {
  try {
    if (req.method !== "POST") return res.status(405).end();
    await appCheck(req);
    const lines = roles.clean(req.body);
    if (!(await withinDailyLimit())) return res.status(429).json({ error: "daily limit reached" });
    // Nothing from the conversation is logged or stored.
    const people = await roles.ask(lines, { apiKey: GEMINI_API_KEY.value(), model: GEMINI_MODEL.value() });
    res.json({ people });
  } catch (e) { fail(res, e); }
});

exports.meetings = onRequest({ ...OPTS, memory: "512MiB" }, async (req, res) => {
  try {
    await appCheck(req);
    const bucket = getStorage().bucket();
    if (req.method === "POST") {
      const body = meetings.check(req.rawBody);
      const id = meetings.newId(crypto.randomBytes(16));
      await bucket.file(`meetings/${id}`).save(body, { contentType: "application/octet-stream", resumable: false });
      return res.json({ id, expiresInHours: meetings.HOURS });
    }
    if (req.method === "GET") {
      const id = meetings.validId(String(req.query.id || ""));
      const f = bucket.file(`meetings/${id}`);
      const [exists] = await f.exists();
      if (!exists) return res.status(404).json({ error: "not found or expired" });
      const [meta] = await f.getMetadata();
      if (Date.now() - new Date(meta.timeCreated).getTime() > meetings.HOURS * 3600e3) {
        await f.delete({ ignoreNotFound: true });
        return res.status(404).json({ error: "not found or expired" });
      }
      const [data] = await f.download();
      return res.set("content-type", "application/octet-stream").send(data);
    }
    res.status(405).end();
  } catch (e) { fail(res, e); }
});

exports.cleanup = onSchedule({ region: "asia-south1", schedule: "every 60 minutes" }, async () => {
  const [files] = await getStorage().bucket().getFiles({ prefix: "meetings/" });
  const cutoff = Date.now() - meetings.HOURS * 3600e3;
  await Promise.all(files.filter((f) => new Date(f.metadata.timeCreated).getTime() < cutoff).map((f) => f.delete({ ignoreNotFound: true })));
});

// Events (signed-in users; only admins may create and seat).
const CALL = { region: "asia-south1", enforceAppCheck: true, maxInstances: 10 };
exports.createEvent = onCall(CALL, (req) => events.create(req));
exports.startEvent = onCall(CALL, (req) => events.seat(req.data && req.data.eventId, req.auth, { restart: true }));
exports.reshuffleEvent = onCall(CALL, (req) => events.seat(req.data && req.data.eventId, req.auth, { restart: false }));
exports.endEvent = onCall(CALL, (req) => events.end(req.data && req.data.eventId, req.auth));
