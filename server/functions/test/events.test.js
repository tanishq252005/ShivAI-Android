"use strict";
const test = require("node:test");
const assert = require("node:assert");
const events = require("../events");
test("admin form is checked", () => {
  const s = events.settings({ title: " Startup Mixer ", tables: 10, perTable: 6, totalMinutes: 90, roundMinutes: 15, shuffle: true });
  assert.strictEqual(s.title, "Startup Mixer"); assert.strictEqual(s.roundMinutes, 15);
  assert.strictEqual(events.settings({ title: "A", tables: 2, perTable: 4, totalMinutes: 60, roundMinutes: 10 }).roundMinutes, 60);
  for (const bad of [{ title: "", tables: 2, perTable: 4, totalMinutes: 60 }, { title: "A", tables: 0, perTable: 4, totalMinutes: 60 }, { title: "A", tables: 2, perTable: 1, totalMinutes: 60 }, { title: "A", tables: 2, perTable: 4, totalMinutes: 60, roundMinutes: 1, shuffle: true }])
    assert.throws(() => events.settings(bad));
});
test("event codes are 8 easy-to-type characters", () => {
  for (let i = 0; i < 50; i++) assert.match(events.code(), /^[A-HJ-NP-Z2-9]{8}$/);
});
