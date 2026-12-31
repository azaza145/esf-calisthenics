// node test.ts (22.18 or newer). A pretend Paddle and a throwaway key; nothing leaves this machine.
import assert from "node:assert/strict";
import { generateKeyPairSync, verify } from "node:crypto";
import { codeFor, sign } from "./make.ts";

const { privateKey, publicKey } = generateKeyPairSync("ec", { namedCurve: "P-256" });
const pem = privateKey.export({ type: "pkcs8", format: "pem" }) as string;
const now = Date.parse("2027-01-10T12:00:00Z"), order = "txn_01k9ppwf885xk7azx0xgnp6kp1";
const good = (code: string) => {
  const [a, b, c, s] = code.split("/");
  return verify("sha256", Buffer.from([a, b, c].join("/")), publicKey, Buffer.from(s, "base64url"));
};

function shop(paid: object = {}, plan: object = {}, status = 200) {
  const asked: string[] = [];
  const f = async (url: string | URL | Request, init?: RequestInit) => {
    asked.push(String(url));
    assert.match(new Headers(init?.headers).get("Authorization")!, /^Bearer pdl_/);
    const data = String(url).includes("/transactions/")
      ? { status: "completed", subscription_id: "sub_1", custom_data: { passport: "ESF-GFKY-BQXP" }, ...paid }
      : { status: "active", current_billing_period: { ends_at: "2027-02-10T12:00:00Z" }, custom_data: { passport: "ESF-GFKY-BQXP" }, items: [{ price: { custom_data: { esf_plan: "esf_pro" } } }], ...plan };
    return Response.json({ data }, { status });
  };
  return { asked, f: f as typeof fetch };
}
const get = (s = shop(), apiKey = "pdl_live_x", id = order) => codeFor(id, { apiKey, sellerKey: pem, fetch: s.f, now: () => now });
const no = (p: Promise<unknown>, why: RegExp, status: number) => assert.rejects(p, (e: any) => why.test(e.message) && e.status === status);

const s = shop(), made = await get(s);
assert(good(made.code));
assert(!good(made.code.replace("esf_pro", "esf_ultra")));
assert.equal(made.code.split("/")[2], `esf_pro!${Date.parse("2027-02-12T12:00:00Z") / 1000}!ESF-GFKY-BQXP!${order}!${now / 1000}`);
assert.deepEqual(s.asked, [`https://api.paddle.com/transactions/${order}`, "https://api.paddle.com/subscriptions/sub_1"]);
// Signatures of every shape: numbers with a leading zero or a high first bit.
for (let i = 0; i < 1500; i++) assert(good(await sign(pem, "esf_pro", now, "ESF-GFKY-BQXP", "TEST (" + i + ")!", now)));
assert(good(await sign(pem.replaceAll("\n", "\\n"), "esf_pro", now, "ESF-GFKY-BQXP", "x", now)), "a key pasted on one line");

const trial = await get(shop({}, { status: "trialing", current_billing_period: { ends_at: "2027-01-17T12:00:00Z" } }));
assert.equal(trial.until, "2027-01-19T12:00:00.000Z");
const test = shop(), free = await get(test, "pdl_sdbx_x");
assert.equal(free.until, "2027-01-11T12:00:00.000Z", "a test card opens one day");
assert.match(test.asked[0], /^https:\/\/sandbox-api\./);

const none = shop();
await no(get(none, "pdl_live_x", "../customers"), /not an order/, 400);
assert.equal(none.asked.length, 0);
await no(get(shop({}, {}, 404)), /no such order/, 404);
await no(get(shop({ status: "ready" })), /not finished/, 409);
await no(get(shop({ subscription_id: null })), /not finished/, 409);
await no(get(shop({ status: "canceled" })), /cancelled/, 422);
await no(get(shop({}, { status: "canceled", current_billing_period: null })), /has ended/, 422);
await no(get(shop({}, { status: "past_due" })), /did not go through/, 422);
await no(get(shop({}, { current_billing_period: { ends_at: "2027-01-01T00:00:00Z" } })), /on its way/, 409);
await no(get(shop({}, { custom_data: { passport: "me" } })), /licence number/, 422);
await assert.rejects(get(shop({}, { items: [{ price: { custom_data: null } }] })), /no esf_plan/);
await assert.rejects(get(shop({}, {}, 500)), /Paddle answered 500/);
if (process.argv[2] === "print") console.log(publicKey.export({ type: "spki", format: "der" }).toString("base64url") + "\n" + (await codeFor(order, { apiKey: "pdl_live_x", sellerKey: pem, fetch: shop({}, { current_billing_period: { ends_at: "2098-12-30T00:00:00Z" }, custom_data: { passport: "ESF-ATRS-NB7T" } }).f, now: () => 1_798_400_000_000 })).code);
else console.log("unlock codes: all good");
