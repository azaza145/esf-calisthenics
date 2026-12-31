// GET ?order=txn_...  ->  the unlock code of a paid order. "Verify JWT" must be off: a buyer has no account here.
import { codeFor, Refused } from "./make.ts";

declare const Deno: { env: { get(name: string): string | undefined }; serve(f: (r: Request) => Promise<Response>): void };
const HEADERS = { "Access-Control-Allow-Origin": "https://azaza145.github.io", "Cache-Control": "no-store", Vary: "Origin" };

Deno.serve(async (request) => {
  const say = (status: number, body: unknown) => Response.json(body, { status, headers: HEADERS });
  if (request.method !== "GET") return say(405, { why: "Only GET." });
  const apiKey = Deno.env.get("PADDLE_API_KEY"), sellerKey = Deno.env.get("ESF_SELLER_KEY");
  if (!apiKey || !sellerKey) return say(503, { why: "Sales are not open yet." });
  try {
    return say(200, await codeFor(new URL(request.url).searchParams.get("order") ?? "", { apiKey, sellerKey }));
  } catch (e) {
    if (e instanceof Refused) return say(e.status, { why: e.message });
    console.error(e instanceof Error ? e.message : e);
    return say(500, { why: "Something went wrong here. Try again in some minutes." });
  }
});
