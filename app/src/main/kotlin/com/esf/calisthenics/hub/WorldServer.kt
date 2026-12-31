package com.esf.calisthenics.hub

import com.esf.calisthenics.core.domain.arena.Seals
import com.esf.calisthenics.core.model.MatchResult
import com.esf.calisthenics.core.model.Tier
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

/** What went wrong, in words for the athlete. */
class WorldProblem(message: String, val code: Int = 0) : Exception(message)

data class WorldLine(val rank: Int, val id: String, val name: String, val tier: Tier?, val score: Int, val results: Int, val me: Boolean)

/** One own result on the server. [state]: COUNTED, HELD or REFUSED. */
data class WorldSent(val match: String, val state: String, val why: String?)

/**
 * The worldwide board (server/supabase). Nothing is sent before the athlete joins, except the question for the board itself. An
 * account has no e-mail and no password: [file] is the only way into it, stays on this phone and is in no backup.
 */
class WorldServer(private val base: String, private val key: String, private val file: File, private val seals: Seals, private val now: () -> Long) {
    val on: Boolean get() = base.isNotEmpty()
    private val lock = Mutex()

    private data class Pass(val account: String, val access: String, val refresh: String, val until: Long, val linked: Boolean)

    fun joined(): Boolean = pass()?.linked == true
    /** Something of the athlete is on the server, even when joining stopped halfway. */
    fun hasAccount(): Boolean = pass() != null

    /** The best of this month (UTC). [tier] null: everybody. */
    suspend fun board(tier: Tier?): List<WorldLine> = calm {
        val month = LocalDate.ofEpochDay(now() / 86_400_000L).withDayOfMonth(1).toString()
        val body = buildJsonObject { put("month", month); if (tier != null) put("level", tier.name) }
        call("POST", "/rest/v1/rpc/board", body, fresh()?.access).jsonArray.map { it.jsonObject }.map { o ->
            WorldLine(o.int("rank"), o.text("athlete"), o.text("name"), Tier.entries.firstOrNull { it.name == o.text("tier") }, o.int("score"), o.int("results"), o["me"]?.jsonPrimitive?.booleanOrNull == true)
        }
    }

    /** Makes the account at the first call. Again later: the new name and level. */
    suspend fun join(name: String, tier: Tier, passport: String): Unit = calm {
        val p = fresh() ?: keep(call("POST", "/auth/v1/signup", buildJsonObject {}, null).jsonObject)
        val body = buildJsonObject { put("name", name.trim().take(24)); put("tier", tier.name) }
        val known = call("GET", "/rest/v1/profiles?select=id&id=eq.${p.account}", null, p.access).jsonArray.isNotEmpty()
        if (known) call("PATCH", "/rest/v1/profiles?id=eq.${p.account}", body, p.access)
        else call("POST", "/rest/v1/profiles", JsonObject(body + ("id" to JsonPrimitive(p.account))), p.access)
        call("POST", FUNCTION, buildJsonObject { put("link", seals.account(p.account, passport, now())) }, p.access)
        save(p.copy(linked = true))
    }

    /** Sends the judged results that aren't there yet, or were held. Returns what the server says about all of them. */
    suspend fun send(results: List<MatchResult>): List<WorldSent> = calm {
        val p = fresh() ?: throw WorldProblem("Join the board first.")
        val before = sent(p).associateBy { it.match }
        results.filter { it.proves && it.token.isNotEmpty() && now() - it.atMillis < FRESH_MS && before[it.matchId].let { b -> b == null || b.state == "HELD" } }.take(20).forEach {
            // One bad result must not stop the others.
            runCatching { call("POST", FUNCTION, buildJsonObject { put("result", it.token) }, p.access) }.onFailure { e -> if (e !is WorldProblem) throw e }
        }
        sent(p)
    }

    private fun sent(p: Pass) = call("GET", "/rest/v1/results?select=match_id,state,why&order=judged_at.desc&limit=100", null, p.access).jsonArray.map { it.jsonObject }
        .map { WorldSent(it.text("match_id"), it.text("state"), it["why"]?.jsonPrimitive?.contentOrNull) }

    suspend fun report(athlete: String, reason: String): Unit = calm {
        val p = fresh() ?: throw WorldProblem("Join the board first.")
        call("POST", "/rest/v1/reports", buildJsonObject { put("athlete", athlete); put("reason", reason.trim().take(300)) }, p.access)
    }

    /** Deletes the account and everything about it on the server, then the way into it. */
    suspend fun leave(): Unit = calm {
        fresh()?.let { call("POST", "/rest/v1/rpc/delete_my_account", buildJsonObject {}, it.access) }
        file.delete()
    }

    // --- the account ------------------------------------------------------------------------------

    private fun pass(): Pass? = runCatching {
        val o = Json.parseToJsonElement(file.readText()).jsonObject
        Pass(o.text("account"), o.text("access"), o.text("refresh"), o["until"]!!.jsonPrimitive.longOrNull!!, o["linked"]?.jsonPrimitive?.booleanOrNull == true)
    }.getOrNull()

    private fun keep(o: JsonObject): Pass {
        val p = Pass(o["user"]!!.jsonObject.text("id"), o.text("access_token"), o.text("refresh_token"), now() + (o.int("expires_in") - 120) * 1000L, pass()?.linked == true)
        save(p)
        return p
    }

    private fun save(p: Pass) {
        file.parentFile?.mkdirs()
        // A new file first: half a file would lose the account.
        val next = File(file.path + ".new")
        next.writeText(buildJsonObject { put("account", p.account); put("access", p.access); put("refresh", p.refresh); put("until", p.until); put("linked", p.linked) }.toString())
        if (!next.renameTo(file)) { file.delete(); next.renameTo(file) }
    }

    private fun fresh(): Pass? {
        val p = pass() ?: return null
        if (now() < p.until) return p
        return try {
            keep(call("POST", "/auth/v1/token?grant_type=refresh_token", buildJsonObject { put("refresh_token", p.refresh) }, null).jsonObject)
        } catch (e: WorldProblem) {
            // The server no longer knows this account: joining again is the only way.
            if (e.code == 400 || e.code == 401 || e.code == 403) { file.delete(); null } else throw e
        }
    }

    // --- the wire ---------------------------------------------------------------------------------

    /** One at a time: a refresh token works once. Everything unexpected becomes a sentence. */
    private suspend fun <T> calm(work: () -> T): T = withContext(Dispatchers.IO) {
        lock.withLock {
            try { work() } catch (e: WorldProblem) { throw e } catch (e: java.io.IOException) { throw WorldProblem("No connection to the board. Try again later.") } catch (e: RuntimeException) { throw WorldProblem("The board gave a strange answer. Try again later.") }
        }
    }

    private fun call(method: String, path: String, body: JsonElement?, access: String?): JsonElement {
        val c = URL(base + path).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 10_000
            c.readTimeout = 15_000
            // Android knows PATCH. Plain Java, where this is tested, does not.
            runCatching { c.requestMethod = method }.onFailure { c.requestMethod = "POST"; c.setRequestProperty("X-HTTP-Method-Override", method) }
            c.setRequestProperty("apikey", key)
            if (access != null) c.setRequestProperty("Authorization", "Bearer $access")
            c.setRequestProperty("Accept", "application/json")
            if (body != null) {
                c.doOutput = true
                c.setRequestProperty("Content-Type", "application/json")
                c.outputStream.use { it.write(body.toString().toByteArray()) }
            }
            val code = c.responseCode
            val text = (if (code < 400) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code < 400) return if (text.isBlank()) JsonNull else Json.parseToJsonElement(text)
            val o = runCatching { Json.parseToJsonElement(text).jsonObject }.getOrNull()
            throw WorldProblem(
                o?.get("why")?.jsonPrimitive?.contentOrNull ?: when {
                    code == 409 -> "You already did that."
                    code == 429 -> "Too many tries. Wait a few minutes."
                    code == 401 || code == 403 -> "The board didn't accept this phone. Try again later."
                    else -> "The board can't answer now ($code). Try again later."
                },
                code,
            )
        } finally { c.disconnect() }
    }

    private fun JsonObject.text(k: String) = this[k]!!.jsonPrimitive.content
    private fun JsonObject.int(k: String) = this[k]!!.jsonPrimitive.intOrNull!!

    private companion object {
        const val FUNCTION = "/functions/v1/quick-endpoint" // the function "ranking": Supabase chose this address and a new name does not change it
        /** The server takes results for 14 days. */
        const val FRESH_MS = 14 * 86_400_000L
    }
}
