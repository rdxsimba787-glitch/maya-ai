package com.mrluma.maya.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

/** Talks to Google Gemini, OpenRouter and any OpenAI-compatible endpoint. No keys are stored here. */
class AiClient {
    private val http = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS).readTimeout(120, TimeUnit.SECONDS).build()

    data class Cfg(val provider: String, val key: String, val model: String, val base: String)
    data class Turn(val role: String, val text: String) // role: "user" | "assistant"

    suspend fun chat(cfg: Cfg, system: String, turns: List<Turn>, imageB64: String? = null): Result<String> =
        withContext(Dispatchers.IO) {
            try {
                if (cfg.key.isBlank()) throw IOException("No API key for ${cfg.provider}. Add it in Settings → API Key.")
                if (cfg.model.isBlank()) throw IOException("No model selected. Choose one in Settings → AI Model.")
                Result.success(if (cfg.provider == "gemini") gemini(cfg, system, turns, imageB64) else openAiStyle(cfg, system, turns, imageB64))
            } catch (e: Exception) {
                Result.failure(IOException(e.message ?: e.javaClass.simpleName))
            }
        }

    private fun gemini(cfg: Cfg, system: String, turns: List<Turn>, img: String?): String {
        val contents = JSONArray()
        turns.forEachIndexed { i, t ->
            val parts = JSONArray().put(JSONObject().put("text", t.text))
            if (img != null && i == turns.lastIndex && t.role == "user")
                parts.put(JSONObject().put("inline_data", JSONObject().put("mime_type", "image/jpeg").put("data", img)))
            contents.put(JSONObject().put("role", if (t.role == "user") "user" else "model").put("parts", parts))
        }
        val body = JSONObject().put("contents", contents)
            .put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", system))))
        val res = post("https://generativelanguage.googleapis.com/v1beta/models/${cfg.model}:generateContent", body, mapOf("x-goog-api-key" to cfg.key))
        val parts = JSONObject(res).optJSONArray("candidates")?.optJSONObject(0)?.optJSONObject("content")?.optJSONArray("parts")
            ?: throw IOException("Empty answer (the request may have been blocked by the safety filter).")
        return buildString { for (i in 0 until parts.length()) append(parts.getJSONObject(i).optString("text")) }.trim()
    }

    private fun openAiStyle(cfg: Cfg, system: String, turns: List<Turn>, img: String?): String {
        val msgs = JSONArray().put(JSONObject().put("role", "system").put("content", system))
        turns.forEachIndexed { i, t ->
            val m = JSONObject().put("role", t.role)
            if (img != null && i == turns.lastIndex && t.role == "user") {
                m.put("content", JSONArray()
                    .put(JSONObject().put("type", "text").put("text", t.text))
                    .put(JSONObject().put("type", "image_url").put("image_url", JSONObject().put("url", "data:image/jpeg;base64,$img"))))
            } else m.put("content", t.text)
            msgs.put(m)
        }
        val base = if (cfg.provider == "openrouter") "https://openrouter.ai/api/v1" else cfg.base.trim().trimEnd('/')
        if (base.isBlank()) throw IOException("Base URL is empty. Set it in Settings → API Key.")
        val headers = mutableMapOf("Authorization" to "Bearer ${cfg.key}")
        if (cfg.provider == "openrouter") headers["X-Title"] = "MAYA AI"
        val res = post("$base/chat/completions", JSONObject().put("model", cfg.model).put("messages", msgs), headers)
        return JSONObject(res).optJSONArray("choices")?.optJSONObject(0)?.optJSONObject("message")?.optString("content")?.trim()
            ?: throw IOException("Provider returned no answer.")
    }

    /** Free OpenRouter models (price 0). Public endpoint, no key needed. */
    suspend fun freeOpenRouterModels(): Result<List<String>> = withContext(Dispatchers.IO) {
        try {
            val arr = JSONObject(get("https://openrouter.ai/api/v1/models")).getJSONArray("data")
            val out = mutableListOf<String>()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i); val p = o.optJSONObject("pricing")
                if (p != null && p.optString("prompt") == "0" && p.optString("completion") == "0") out += o.getString("id")
            }
            Result.success(out.sorted().take(80))
        } catch (e: Exception) { Result.failure(IOException(e.message ?: "failed")) }
    }

    suspend fun getText(url: String): Result<String> = withContext(Dispatchers.IO) {
        try { Result.success(get(url)) } catch (e: Exception) { Result.failure(IOException(e.message ?: "failed")) }
    }

    private fun get(url: String): String {
        http.newCall(Request.Builder().url(url).build()).execute().use { r ->
            val s = r.body?.string().orEmpty()
            if (!r.isSuccessful) throw IOException(friendly(r.code, s)); return s
        }
    }

    private fun post(url: String, body: JSONObject, headers: Map<String, String>): String {
        val rb = Request.Builder().url(url).post(body.toString().toRequestBody("application/json".toMediaType()))
        headers.forEach { (k, v) -> rb.addHeader(k, v) }
        http.newCall(rb.build()).execute().use { r ->
            val s = r.body?.string().orEmpty()
            if (!r.isSuccessful) throw IOException(friendly(r.code, s)); return s
        }
    }

    private fun friendly(code: Int, body: String): String {
        val msg = runCatching {
            val o = JSONObject(body); o.optJSONObject("error")?.optString("message") ?: o.optString("message")
        }.getOrNull().orEmpty()
        val hint = when (code) {
            400 -> "Bad request (check the model name)"
            401, 403 -> "API key rejected or not allowed"
            404 -> "Model or URL not found"
            429 -> "Rate limit or quota reached, try later"
            in 500..599 -> "Provider server problem"
            else -> ""
        }
        return "HTTP $code. $hint. ${msg.take(200)}".replace("..", ".").trim()
    }
}

data class WeatherInfo(val city: String, val tempC: Double, val text: String)

object WeatherClient {
    /** Real weather from Open-Meteo (free, no API key). */
    suspend fun fetch(ai: AiClient, city: String): Result<WeatherInfo> = try {
        val g = ai.getText("https://geocoding-api.open-meteo.com/v1/search?count=1&name=" + java.net.URLEncoder.encode(city, "UTF-8")).getOrThrow()
        val r = JSONObject(g).optJSONArray("results")?.optJSONObject(0) ?: throw IOException("City not found")
        val w = ai.getText("https://api.open-meteo.com/v1/forecast?current_weather=true&latitude=${r.getDouble("latitude")}&longitude=${r.getDouble("longitude")}").getOrThrow()
        val cw = JSONObject(w).getJSONObject("current_weather")
        Result.success(WeatherInfo(r.optString("name", city), cw.getDouble("temperature"), code(cw.getInt("weathercode"))))
    } catch (e: Exception) { Result.failure(IOException(e.message ?: "Weather unavailable")) }

    private fun code(c: Int) = when (c) {
        0 -> "Clear sky"; 1, 2 -> "Partly cloudy"; 3 -> "Cloudy"; 45, 48 -> "Fog"
        in 51..57 -> "Drizzle"; in 61..67 -> "Rain"; in 71..77 -> "Snow"; in 80..82 -> "Rain showers"
        in 95..99 -> "Thunderstorm"; else -> "—"
    }
}
