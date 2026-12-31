// node test.ts (22.18 or newer). fixture.json was written by the app's own Seals, with throwaway keys.
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import { readLink, readResult } from "./seals.ts";

const f = JSON.parse(readFileSync(new URL("fixture.json", import.meta.url), "utf8"));
const at = new Date(1_798_000_000_000);
const no = (p: Promise<unknown>, why: RegExp) => assert.rejects(p, why);

for (const [code, judge] of [[f.byOrganizer, f.organizer], [f.byJudge, f.judge]]) {
  const r = await readResult(code);
  assert.equal(r.passport, f.passport);
  assert.equal(r.judgeKey, judge);
  assert.deepEqual(r.sets.map((s) => [s.exercise, s.amount]), [["pullup", 10], ["bar_dip", 12]]);
  assert.equal(r.judged.getTime(), at.getTime() + 1_000_000);
}
await no(readResult(f.withoutKey), /no key/);
await no(readResult(f.byOrganizer.replace("pullup%3A10", "pullup%3A99")), /changed/);
await no(readResult(f.byOrganizer.slice(0, -4)), /changed/);
await no(readResult(f.alone), /two athletes/);
await no(readResult(f.link), /not the result/);
await no(readResult("hello"), /not a code/);
assert.deepEqual(await readLink(f.link, "user-1", at), { passport: f.passport, key: f.phone });
await no(readLink(f.link, "user-2", at), /did not sign/);
await no(readLink(f.link, "user-1", new Date(at.getTime() + 3_600_000)), /clock/);
await no(readLink(f.byOrganizer, "user-1", at), /did not sign/);
console.log("signatures: all good");
