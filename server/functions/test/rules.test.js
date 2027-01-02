// Static checks of server/firestore.rules: listing people's data must stay impossible.
// (The Firestore emulator is not available in every environment; these checks always run.)
const test = require("node:test");
const assert = require("node:assert");
const fs = require("node:fs");
const path = require("node:path");

const rules = fs.readFileSync(path.join(__dirname, "..", "..", "firestore.rules"), "utf8");

function block(name) {
  const start = rules.indexOf("match /" + name + "/");
  assert.ok(start >= 0, "rules have a block for " + name);
  let depth = 0, i = rules.indexOf("{", rules.indexOf("}", start) + 1);
  for (let j = i; j < rules.length; j++) {
    if (rules[j] === "{") depth++;
    if (rules[j] === "}" && --depth === 0) return rules.slice(start, j + 1);
  }
  throw new Error("unclosed block " + name);
}
function own(b) { // the block's own lines, without nested match blocks
  let out = "", depth = 0;
  for (const line of b.split("\n").slice(1)) {
    if (/^\s*match /.test(line)) depth++;
    if (depth === 0) out += line + "\n";
    if (depth > 0 && /^\s*}\s*$/.test(line)) depth--;
  }
  return out;
}

test("user profiles can be read one at a time but never listed", () => {
  const u = own(block("users"));
  assert.match(u, /allow get: if signedIn\(\);/);
  assert.match(u, /allow list: if false;/);
  assert.doesNotMatch(u, /allow read/);
});

test("code drops and their parts can never be listed or updated", () => {
  const d = block("drops");
  assert.equal((d.match(/allow list, update: if false;/g) || []).length, 2);
  assert.doesNotMatch(d, /allow read/);
});

test("admins cannot be written from the app and everything else is denied", () => {
  assert.match(block("admins"), /allow write: if false;/);
  assert.match(rules, /match \/\{document=\*\*\} \{ allow read, write: if false; \}/);
});

test("code files must expire within 48 hours and carry only known fields", () => {
  const d = block("drops");
  assert.equal((d.match(/expireAt <= request\.time \+ duration\.value\(48, 'h'\)/g) || []).length, 2);
  assert.match(d, /hasOnly\(\['owner', 'created', 'parts', 'expireAt'\]\)/);
  assert.match(d, /hasOnly\(\['data', 'expireAt'\]\)/);
});
