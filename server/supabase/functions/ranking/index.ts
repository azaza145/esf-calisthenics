// The only door to the ranking: checks the signatures, then writes. Body: {"link": code} or {"result": code}.
import { withSupabase } from "npm:@supabase/server@1";
import { readLink, readResult, Refused } from "./seals.ts";

const say = (status: number, body: unknown) => Response.json(body, { status });

export default {
  fetch: withSupabase({ auth: "user" }, async (request, ctx) => {
    const me = ctx.userClaims!.id;
    const db = ctx.supabaseAdmin;
    try {
      const body = await request.json().catch(() => ({}));
      if (typeof body.link === "string") {
        const phone = await readLink(body.link, me, new Date());
        const { data: old } = await db.from("phones").select("key").eq("owner", me).maybeSingle();
        // Another phone starts its 7 days as a judge again.
        if (old?.key !== phone.key) {
          const { error } = await db.from("phones").upsert({ owner: me, ...phone, since: new Date().toISOString() }, { onConflict: "owner" });
          if (error?.code === "23505") return say(409, { why: "This phone or passport belongs to another account." });
          if (error?.code === "23503") return say(409, { why: "Make your profile first." });
          if (error) throw error;
        }
        return say(200, { state: "LINKED" });
      }
      if (typeof body.result === "string") {
        const r = await readResult(body.result);
        const { data: phone } = await db.from("phones").select("passport").eq("owner", me).maybeSingle();
        if (phone?.passport !== r.passport) throw new Refused("This result belongs to another passport.");
        const { data, error } = await db.rpc("add_result", { athlete_passport: r.passport, judge_key: r.judgeKey, match: r.match, judged: r.judged.toISOString(), sets: r.sets });
        if (error) throw error;
        return say(200, { state: data });
      }
      return say(400, { why: "Nothing to do." });
    } catch (e) {
      if (e instanceof Refused) return say(422, { why: e.message });
      console.error(e);
      return say(500, { why: "Try again later." });
    }
  }),
};
