// Meeting file relay rules. The files are already encrypted on the phone.
"use strict";
const HOURS = 24, MAX_BYTES = 4 * 1024 * 1024 + 64;
const MAGIC = Buffer.from("SHIVAIM\u0001", "latin1");
const ALPHABET = "abcdefghijkmnpqrstuvwxyz23456789"; // no 0/o/1/l to avoid typing mistakes
function bad(m, status = 400) { return Object.assign(new Error(m), { status }); }
/** Only ShivAi's own encrypted meeting files, within the app's size limit. */
function check(body) {
  if (!Buffer.isBuffer(body) || body.length < MAGIC.length + 12 + 16) throw bad("not a meeting file");
  if (body.length > MAX_BYTES) throw bad("file too large", 413);
  if (!body.subarray(0, MAGIC.length).equals(MAGIC)) throw bad("not a meeting file");
  return body;
}
/** 16 random characters (80 bits): unguessable, short enough to type. */
function newId(random) { let s = ""; for (let i = 0; i < 16; i++) s += ALPHABET[random[i] % 32]; return s; }
function validId(id) { if (!/^[a-km-np-z2-9]{16}$/.test(id)) throw bad("bad id"); return id; }
module.exports = { check, newId, validId, HOURS, MAX_BYTES, MAGIC };
