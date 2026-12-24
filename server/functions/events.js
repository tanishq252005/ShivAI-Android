// Events: admins create them; people join with the event code; the server seats
// everyone for every round. Phones read their table and the round times.
"use strict";
const { HttpsError } = require("firebase-functions/v2/https");
const { getFirestore, FieldValue } = require("firebase-admin/firestore");
const seating = require("./seating");
const crypto = require("crypto");

const ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
const code = () => Array.from(crypto.randomBytes(8), (b) => ALPHABET[b % 32]).join("");
const text = (v, max) => String(v == null ? "" : v).trim().slice(0, max);

async function requireAdmin(auth) {
  if (!auth) throw new HttpsError("unauthenticated", "Sign in first.");
  const a = await getFirestore().doc(`admins/${auth.uid}`).get();
  if (!a.exists) throw new HttpsError("permission-denied", "Only admins can manage events.");
}
/** Checks the admin's form. Exported for tests. */
function settings(d) {
  const s = {
    title: text(d.title, 80), venue: text(d.venue, 120),
    tables: Math.floor(Number(d.tables)), perTable: Math.floor(Number(d.perTable)),
    totalMinutes: Math.floor(Number(d.totalMinutes)), roundMinutes: Math.floor(Number(d.roundMinutes)),
    shuffle: d.shuffle === true
  };
  if (!s.title) throw new HttpsError("invalid-argument", "Give the event a name.");
  if (!(s.tables >= 1 && s.tables <= 500)) throw new HttpsError("invalid-argument", "Tables: 1 to 500.");
  if (!(s.perTable >= 2 && s.perTable <= 50)) throw new HttpsError("invalid-argument", "People per table: 2 to 50.");
  if (!s.shuffle) s.roundMinutes = s.totalMinutes;
  try { seating.schedule({ startMs: 0, ...s }); } catch (e) { throw new HttpsError("invalid-argument", e.message); }
  return s;
}

async function create(req) {
  await requireAdmin(req.auth);
  const s = settings(req.data || {});
  const db = getFirestore();
  for (let i = 0; i < 5; i++) {
    const id = code(), ref = db.doc(`events/${id}`);
    try {
      await ref.create({ ...s, status: "draft", createdBy: req.auth.uid, createdAt: FieldValue.serverTimestamp() });
      return { id };
    } catch (e) { if (e.code !== 6) throw e; } // 6: already exists, try another code
  }
  throw new HttpsError("internal", "Could not create the event.");
}

async function seat(eventId, auth, { restart }) {
  await requireAdmin(auth);
  const db = getFirestore(), ref = db.doc(`events/${text(eventId, 20)}`);
  const ev = await ref.get();
  if (!ev.exists) throw new HttpsError("not-found", "No such event.");
  const e = ev.data();
  if (e.createdBy !== auth.uid) throw new HttpsError("permission-denied", "Only the event's admin can do this.");
  const people = (await ref.collection("participants").get()).docs.map((d) => d.id).sort();
  if (people.length < 2) throw new HttpsError("failed-precondition", "At least two people must join first.");
  const now = Date.now();
  let times, history = [];
  const old = (await ref.collection("rounds").orderBy("n").get()).docs.map((d) => d.data());
  if (restart || e.status !== "live" || old.length === 0) {
    times = seating.schedule({ startMs: now + 60e3, ...e }); // first round starts in one minute
  } else {
    // Reshuffle: finished and current rounds stay; later rounds are seated again with everyone who has joined.
    const keep = old.filter((r) => r.start <= now);
    history = keep.map((r) => r.seats);
    times = old.map((r) => ({ start: r.start, end: r.end }));
  }
  let plans;
  try {
    // Only people already seated in kept rounds count in their history; newcomers start fresh.
    plans = seating.plan({ people, tables: e.tables, perTable: e.perTable, rounds: times.length, seed: now & 0x7fffffff, history });
  } catch (err) { throw new HttpsError("invalid-argument", err.message); }
  const batch = db.batch();
  old.forEach((r) => { if (r.n >= history.length) batch.delete(ref.collection("rounds").doc(String(r.n))); });
  plans.forEach((p, n) => { if (n >= history.length) batch.set(ref.collection("rounds").doc(String(n)), { n, start: times[n].start, end: times[n].end, seats: p }); });
  batch.update(ref, { status: "live", startsAt: times[0].start, endsAt: times[times.length - 1].end, rounds: times.length, seated: people.length });
  await batch.commit();
  return { rounds: times.length, people: people.length, repeats: seating.repeats(plans) };
}

async function end(eventId, auth) {
  await requireAdmin(auth);
  const ref = getFirestore().doc(`events/${text(eventId, 20)}`);
  const ev = await ref.get();
  if (!ev.exists || ev.data().createdBy !== auth.uid) throw new HttpsError("permission-denied", "Only the event's admin can do this.");
  await ref.update({ status: "ended", endedAt: Date.now() });
  return { ok: true };
}

module.exports = { create, seat, end, settings, code };
