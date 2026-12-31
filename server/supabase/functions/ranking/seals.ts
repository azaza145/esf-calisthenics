// Reads the signed codes of the app (core/domain/arena/Seals.kt). Both must stay the same: test.ts reads codes made by the app's own code.
export type Judged = { passport: string; judgeKey: string; match: string; judged: Date; sets: { exercise: string; amount: number; points: number }[] };
export class Refused extends Error {}

const PASSPORT = /^ESF-[2-9A-HJ-NP-Z]{4}-[2-9A-HJ-NP-Z]{4}$/;

function bytes(text: string): Uint8Array<ArrayBuffer> {
  const raw = atob(text.replaceAll("-", "+").replaceAll("_", "/"));
  return Uint8Array.from(raw, (c) => c.charCodeAt(0));
}

/** Phones write a signature as DER, this side wants two numbers of 32 bytes. */
function plain(der: Uint8Array): Uint8Array<ArrayBuffer> {
  if (der[0] !== 0x30 || der[1] !== der.length - 2) throw new Refused("signature");
  const out = new Uint8Array(64);
  let at = 2;
  for (const end of [32, 64]) {
    if (der[at] !== 2) throw new Refused("signature");
    let number = der.subarray(at + 2, at + 2 + der[at + 1]);
    at += 2 + der[at + 1];
    while (number.length > 32 && number[0] === 0) number = number.subarray(1);
    if (number.length > 32) throw new Refused("signature");
    out.set(number, end - number.length);
  }
  if (at !== der.length) throw new Refused("signature");
  return out;
}

async function open(code: string): Promise<{ kind: string; fields: string[]; by: string }> {
  const parts = code.split("/");
  if (code.length > 20000 || parts.length !== 5 || parts[0] !== "ESF1") throw new Refused("This is not a code from the ESF app.");
  let good = false;
  try {
    const key = await crypto.subtle.importKey("spki", bytes(parts[3]), { name: "ECDSA", namedCurve: "P-256" }, false, ["verify"]);
    good = await crypto.subtle.verify({ name: "ECDSA", hash: "SHA-256" }, key, plain(bytes(parts[4])), new TextEncoder().encode(parts.slice(0, 4).join("/")));
  } catch { /* damaged */ }
  if (!good) throw new Refused("This code was changed or is damaged.");
  return { kind: parts[1], fields: parts[2].split("!").map(decodeURIComponent), by: parts[3] };
}

const time = (s: string) => new Date(parseInt(s, 36) * 1000);
function whole(s: string, least: number, most: number): number {
  const n = Number(s);
  if (!/^\d+$/.test(s) || n < least || n > most) throw new Refused("This code is damaged.");
  return n;
}

/** A judged result. The judge is the organizer, or holds a key from the organizer for this match. */
export async function readResult(code: string): Promise<Judged> {
  const o = await open(code);
  const f = o.fields;
  if (o.kind !== "R" || f.length < 13 || !PASSPORT.test(f[0])) throw new Refused("This is not the result of a match.");
  if (f[11] === "") {
    if (f[12] !== o.by) throw new Refused("The judge had no key for the match.");
  } else {
    const a = await open(f[11]);
    if (a.kind !== "J" || a.by !== f[12] || a.fields[0] !== f[2] || a.fields[7] !== o.by) throw new Refused("The judge had no key for the match.");
  }
  if (whole(f[6], 0, 1000) < 2) throw new Refused("A match needs at least two athletes.");
  const sets = f[10].split(";").filter((s) => s).slice(0, 10).map((s) => {
    const [exercise, amount, points] = s.split(":");
    if (!/^[a-z0-9_]{2,40}$/.test(exercise)) throw new Refused("This code is damaged.");
    return { exercise, amount: whole(amount, 0, 10000), points: whole(points, 0, 100000) };
  }).filter((s) => s.amount > 0);
  if (sets.length === 0) throw new Refused("No set was approved.");
  return { passport: f[0], judgeKey: o.by, match: f[2], judged: time(f[8]), sets };
}

/**
 * "This phone belongs to this account": signed by the phone for one account, a few minutes ago. A passport code is not enough,
 * because everybody it was shown to has a copy.
 */
export async function readLink(code: string, account: string, now: Date): Promise<{ passport: string; key: string }> {
  const o = await open(code);
  if (o.kind !== "A" || o.fields[0] !== account || !PASSPORT.test(o.fields[1] ?? "")) throw new Refused("This phone did not sign for this account.");
  if (!(Math.abs(now.getTime() - time(o.fields[2]).getTime()) < 15 * 60_000)) throw new Refused("Check the clock of the phone and try again.");
  return { passport: o.fields[1], key: o.by };
}
