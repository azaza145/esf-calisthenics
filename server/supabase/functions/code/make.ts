// Turns a paid order of Paddle into an unlock code. The code is the one tools/unlock/unlock.py makes: UnlockCode.kt reads both.
export class Refused extends Error {
  status: number;
  constructor(message: string, status = 422) { super(message); this.status = status; }
}
export type Settings = { apiKey: string; sellerKey: string; fetch?: typeof fetch; now?: () => number };
export type Made = { code: string; product: string; until: string; passport: string };

const PRODUCTS = ["esf_pro", "esf_ultra", "esf_organizer_pass"];
const PASSPORT = /^ESF-[2-9A-HJ-NP-Z]{4}-[2-9A-HJ-NP-Z]{4}$/;
export const ORDER = /^txn_[a-z0-9]{26}$/;
const DAY = 86_400_000;

const b64 = (data: Uint8Array) => btoa(String.fromCharCode(...data)).replaceAll("+", "-").replaceAll("/", "_").replaceAll("=", "");
// The same letters stay as they are as in Python's quote(safe="").
const field = (v: string | number) => encodeURIComponent(v).replace(/[!'()*]/g, (c) => "%" + c.charCodeAt(0).toString(16).toUpperCase());

/** The app wants a signature as DER, this side makes two numbers of 32 bytes. */
function der(raw: Uint8Array): Uint8Array {
  const number = (n: Uint8Array) => {
    let i = 0;
    while (i < n.length - 1 && n[i] === 0) i++;
    const short = [...n.subarray(i)];
    if (short[0] & 0x80) short.unshift(0);
    return [2, short.length, ...short];
  };
  const body = [...number(raw.subarray(0, 32)), ...number(raw.subarray(32))];
  return new Uint8Array([0x30, body.length, ...body]);
}

export async function sign(pem: string, product: string, untilMs: number, passport: string, order: string, nowMs: number): Promise<string> {
  const bare = pem.replace(/-----[^-]+-----/g, "").replace(/\\n|\s/g, "");
  const key = await crypto.subtle.importKey("pkcs8", Uint8Array.from(atob(bare), (c) => c.charCodeAt(0)), { name: "ECDSA", namedCurve: "P-256" }, false, ["sign"]);
  const text = "ESF1/U/" + [product, Math.floor(untilMs / 1000), passport, order, Math.floor(nowMs / 1000)].map(field).join("!");
  const raw = await crypto.subtle.sign({ name: "ECDSA", hash: "SHA-256" }, key, new TextEncoder().encode(text));
  return `${text}/${b64(der(new Uint8Array(raw)))}`;
}

/** Asks Paddle about the order every time, so nothing about a buyer is stored here and the answer is always today's. */
export async function codeFor(order: string, s: Settings): Promise<Made> {
  if (!ORDER.test(order)) throw new Refused("This is not an order number.", 400);
  const sandbox = s.apiKey.startsWith("pdl_sdbx_");
  const now = (s.now ?? Date.now)();
  const ask = async (path: string) => {
    const r = await (s.fetch ?? fetch)(`https://${sandbox ? "sandbox-api" : "api"}.paddle.com/${path}`, { headers: { Authorization: `Bearer ${s.apiKey}` } });
    if (r.status === 404) throw new Refused("There is no such order.", 404);
    if (!r.ok) throw new Error(`Paddle answered ${r.status} for ${path.split("/")[0]}`);
    return (await r.json()).data;
  };
  const paid = await ask(`transactions/${order}`);
  if (paid.status === "canceled") throw new Refused("This order was cancelled.");
  // Paddle needs some seconds between the payment and the subscription.
  if (!["paid", "completed"].includes(paid.status) || !paid.subscription_id) throw new Refused("The payment is not finished yet.", 409);
  const plan = await ask(`subscriptions/${paid.subscription_id}`);
  if (plan.status === "past_due") throw new Refused("The last payment did not go through. Pay it with the link in Paddle's e-mail, then come back.");
  if (!["active", "trialing"].includes(plan.status) || !plan.current_billing_period) throw new Refused("This plan has ended.");
  // Written on the price by the seller (tools/unlock/paddle_plans.py), never by the buyer.
  const product = plan.items?.[0]?.price?.custom_data?.esf_plan;
  if (!PRODUCTS.includes(product)) throw new Error("The price of this order has no esf_plan");
  const passport = String(plan.custom_data?.passport ?? paid.custom_data?.passport ?? "").toUpperCase();
  if (!PASSPORT.test(passport)) throw new Refused("The licence number of this order is wrong. Write to us with your order number.");
  // Two days more than paid, so that nobody loses access while a renewal is on its way.
  let until = Date.parse(plan.current_billing_period.ends_at) + 2 * DAY;
  if (!(until > now)) throw new Refused("The renewal is on its way. Try again in an hour.", 409);
  // Test cards cost nothing: a code from the sandbox must not be worth anything either.
  if (sandbox) until = Math.min(until, now + DAY);
  return { code: await sign(s.sellerKey, product, until, passport, order, now), product, until: new Date(until).toISOString(), passport };
}
