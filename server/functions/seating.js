// Table seating for networking events: every round, seat people so that they
// meet as many new people as possible. Pure and deterministic for a given seed.
"use strict";

function rng(seed) { // mulberry32
  let a = seed >>> 0;
  return () => { a = (a + 0x6d2b79f5) >>> 0; let t = a; t = Math.imul(t ^ (t >>> 15), t | 1); t ^= t + Math.imul(t ^ (t >>> 7), t | 61); return ((t ^ (t >>> 14)) >>> 0) / 4294967296; };
}
function shuffled(list, next) { const a = list.slice(); for (let i = a.length - 1; i > 0; i--) { const j = Math.floor(next() * (i + 1)); [a[i], a[j]] = [a[j], a[i]]; } return a; }
const key = (a, b) => (a < b ? a + "|" + b : b + "|" + a);

/** Table sizes as even as possible, never above perTable. */
function sizes(people, tables, perTable) {
  if (people > tables * perTable) throw Object.assign(new Error(`${people} people but only ${tables * perTable} seats`), { status: 400 });
  const used = Math.min(tables, Math.max(1, Math.ceil(people / perTable)));
  return Array.from({ length: used }, (_, t) => Math.floor(people / used) + (t < people % used ? 1 : 0));
}

/** One round: returns {uid: tableNumber} (tables start at 1). met counts earlier meetings. */
function round(people, tables, perTable, met, previous, next, tries = 40) {
  const cap = sizes(people.length, tables, perTable);
  let best = null, bestScore = Infinity;
  for (let attempt = 0; attempt < tries; attempt++) {
    const order = shuffled(people, next), seats = cap.map(() => []), plan = {};
    let score = 0;
    for (const p of order) {
      let pick = -1, cost = Infinity;
      for (let t = 0; t < seats.length; t++) {
        if (seats[t].length >= cap[t]) continue;
        let c = 0;
        for (const q of seats[t]) c += 10 * (met.get(key(p, q)) || 0);
        if (previous && previous[p] === t + 1) c += 1; // prefer a different table each round
        c += next() * 0.01;
        if (c < cost) { cost = c; pick = t; }
      }
      seats[pick].push(p); plan[p] = pick + 1; score += cost;
    }
    if (score < bestScore) { bestScore = score; best = plan; }
    if (bestScore < 1) break;
  }
  return best;
}

/** All rounds of an event. history: earlier rounds' plans, kept as they were. */
function plan({ people, tables, perTable, rounds, seed = 1, history = [] }) {
  if (!Array.isArray(people) || people.length === 0) throw Object.assign(new Error("no participants"), { status: 400 });
  if (!(tables >= 1 && tables <= 500 && perTable >= 2 && perTable <= 50 && rounds >= 1 && rounds <= 100)) throw Object.assign(new Error("bad event settings"), { status: 400 });
  const next = rng(seed), met = new Map(), out = history.slice();
  const remember = (p) => {
    const byTable = {};
    for (const [u, t] of Object.entries(p)) (byTable[t] = byTable[t] || []).push(u);
    for (const g of Object.values(byTable)) for (let i = 0; i < g.length; i++) for (let j = i + 1; j < g.length; j++) { const k = key(g[i], g[j]); met.set(k, (met.get(k) || 0) + 1); }
  };
  history.forEach(remember);
  while (out.length < rounds) { const p = round(people, tables, perTable, met, out[out.length - 1], next); remember(p); out.push(p); }
  return out;
}

/** How many times any pair sat together more than once (0 is perfect). */
function repeats(plans) {
  const met = new Map(); let extra = 0;
  for (const p of plans) {
    const byTable = {};
    for (const [u, t] of Object.entries(p)) (byTable[t] = byTable[t] || []).push(u);
    for (const g of Object.values(byTable)) for (let i = 0; i < g.length; i++) for (let j = i + 1; j < g.length; j++) { const k = key(g[i], g[j]); const n = (met.get(k) || 0) + 1; met.set(k, n); if (n > 1) extra++; }
  }
  return extra;
}

/** Round times. Without shuffling there is one round for the whole meeting. */
function schedule({ startMs, totalMinutes, roundMinutes, shuffle }) {
  if (!(totalMinutes >= 5 && totalMinutes <= 24 * 60)) throw Object.assign(new Error("total time must be 5 minutes to 24 hours"), { status: 400 });
  const length = shuffle ? roundMinutes : totalMinutes;
  if (!(length >= 2 && length <= totalMinutes)) throw Object.assign(new Error("round time must be at least 2 minutes and within the total time"), { status: 400 });
  const n = Math.max(1, Math.floor(totalMinutes / length)), out = [];
  for (let i = 0; i < n; i++) out.push({ start: startMs + i * length * 60e3, end: startMs + (i + 1) * length * 60e3 });
  return out;
}

module.exports = { plan, round, repeats, sizes, schedule, rng };
