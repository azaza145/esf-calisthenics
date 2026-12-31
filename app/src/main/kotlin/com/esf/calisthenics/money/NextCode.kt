package com.esf.calisthenics.money

import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** Asks our server (server/supabase/functions/code) for the code of an order. Only the order number is sent. Null without internet, or when the plan has ended. */
class NextCode(private val address: String) {
    suspend operator fun invoke(order: String): String? = if (address.isEmpty()) null else withContext(Dispatchers.IO) {
        runCatching {
            val c = URL("$address?order=$order").openConnection() as HttpURLConnection
            try {
                c.connectTimeout = 8_000; c.readTimeout = 12_000
                if (c.responseCode != 200) null
                else Json.parseToJsonElement(c.inputStream.bufferedReader().readText()).jsonObject["code"]?.jsonPrimitive?.contentOrNull
            } finally { c.disconnect() }
        }.getOrNull()
    }
}
