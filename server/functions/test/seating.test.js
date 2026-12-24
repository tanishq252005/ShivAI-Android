"use strict";
const test = require("node:test");
const assert = require("node:assert");
const s = require("../seating");
const people = (n) => Array.from({ length: n }, (_, i) => "u" + i);

test("table sizes are even and never above the limit", () => {
  assert.deepStrictEqual(s.sizes(10, 3, 4), [4, 3, 3]);
  assert.deepStrictEqual(s.sizes(8, 5, 4), [4, 4]);
  assert.throws(() => s.sizes(13, 3, 4), /only 12 seats/);
});

test("everyone has exactly one seat each round and tables are within limits", () => {
  const plans = s.plan({ people: people(30), tables: 6, perTable: 5, rounds: 4, seed: 7 });
  assert.strictEqual(plans.length, 4);
  for (const p of plans) {
    assert.strictEqual(Object.keys(p).length, 30);
    const count = {};
    for (const t of Object.values(p)) count[t] = (count[t] || 0) + 1;
    for (const n of Object.values(count)) assert.ok(n <= 5);
  }
});

test("people meet new people: few or no repeats", () => {
  const plans = s.plan({ people: people(36), tables: 6, perTable: 6, rounds: 3, seed: 3 });
  assert.ok(s.repeats(plans) <= 6, "repeats " + s.repeats(plans));
  const naive = Array.from({ length: 3 }, () => Object.fromEntries(people(36).map((u, i) => [u, (i % 6) + 1])));
  assert.ok(s.repeats(plans) < s.repeats(naive));
});

test("a reshuffle keeps earlier rounds and seats newcomers", () => {
  const first = s.plan({ people: people(12), tables: 3, perTable: 5, rounds: 3, seed: 1 });
  const again = s.plan({ people: people(14), tables: 3, perTable: 5, rounds: 3, seed: 2, history: first.slice(0, 1) });
  assert.deepStrictEqual(again[0], first[0]);
  assert.strictEqual(Object.keys(again[2]).length, 14);
});

test("schedule: rounds from total and round time; one round without shuffle", () => {
  assert.strictEqual(s.schedule({ startMs: 0, totalMinutes: 60, roundMinutes: 15, shuffle: true }).length, 4);
  const one = s.schedule({ startMs: 0, totalMinutes: 60, roundMinutes: 15, shuffle: false });
  assert.strictEqual(one.length, 1); assert.strictEqual(one[0].end, 60 * 60e3);
  assert.throws(() => s.schedule({ startMs: 0, totalMinutes: 60, roundMinutes: 90, shuffle: true }));
});
