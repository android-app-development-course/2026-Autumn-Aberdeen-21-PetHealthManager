package com.example.pethealthmanager.data

import com.example.pethealthmanager.i18n.AppLocale
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

enum class AiProvider(val labelKey: String, val defaultModel: String) {
    LOCAL("Offline knowledge base", ""),
    DEEPSEEK("DeepSeek", "deepseek-chat"),
    GEMINI("Google Gemini", "gemini-2.5-flash"),
    CUSTOM("Custom (OpenAI-compatible)", "");

    val label: String get() = AppLocale.l(labelKey)
    val isOnline: Boolean get() = this != LOCAL

    companion object {
        fun fromName(name: String?): AiProvider = entries.firstOrNull { it.name == name } ?: LOCAL
    }
}

/**
 * Minimal HTTPS client for the optional online AI providers.
 * Uses HttpURLConnection and org.json only, so no extra dependency is needed.
 */
class AiClient {

    suspend fun ask(
        provider: AiProvider,
        apiKey: String,
        model: String,
        baseUrl: String,
        systemPrompt: String,
        userPrompt: String
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val text = when (provider) {
                AiProvider.DEEPSEEK -> askOpenAiCompatible(
                    endpoint = "https://api.deepseek.com/chat/completions",
                    apiKey = apiKey,
                    model = model.ifBlank { provider.defaultModel },
                    systemPrompt = systemPrompt,
                    userPrompt = userPrompt
                )
                AiProvider.CUSTOM -> {
                    val base = baseUrl.trim().trimEnd('/').ifBlank { "https://api.openai.com/v1" }
                    val endpoint = if (base.endsWith("/chat/completions")) base else "$base/chat/completions"
                    askOpenAiCompatible(
                        endpoint = endpoint,
                        apiKey = apiKey,
                        model = model.ifBlank { "gpt-4o-mini" },
                        systemPrompt = systemPrompt,
                        userPrompt = userPrompt
                    )
                }
                AiProvider.GEMINI -> askGemini(
                    apiKey = apiKey,
                    model = model.ifBlank { provider.defaultModel },
                    systemPrompt = systemPrompt,
                    userPrompt = userPrompt
                )
                AiProvider.LOCAL -> throw IllegalStateException("Offline provider")
            }
            if (text.isBlank()) {
                Result.failure(IllegalStateException("Empty response"))
            } else {
                Result.success(text)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun askOpenAiCompatible(
        endpoint: String,
        apiKey: String,
        model: String,
        systemPrompt: String,
        userPrompt: String
    ): String {
        val body = JSONObject().apply {
            put("model", model)
            put("temperature", 0.4)
            put("max_tokens", 900)
            put("messages", JSONArray().apply {
                put(JSONObject().put("role", "system").put("content", systemPrompt))
                put(JSONObject().put("role", "user").put("content", userPrompt))
            })
        }
        val headers = if (apiKey.isNotBlank()) mapOf("Authorization" to "Bearer $apiKey") else emptyMap()
        val raw = postJson(endpoint, headers, body)
        val json = JSONObject(raw)
        val message = json.optJSONArray("choices")?.optJSONObject(0)?.optJSONObject("message")
        val content = message?.optString("content").orEmpty()
        return content.ifBlank { message?.optString("reasoning_content").orEmpty() }
    }

    private fun askGemini(apiKey: String, model: String, systemPrompt: String, userPrompt: String): String {
        val key = URLEncoder.encode(apiKey, "UTF-8")
        val endpoint = "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent?key=$key"
        val body = JSONObject().apply {
            put(
                "system_instruction",
                JSONObject().put("parts", JSONArray().put(JSONObject().put("text", systemPrompt)))
            )
            put(
                "contents",
                JSONArray().put(
                    JSONObject().apply {
                        put("role", "user")
                        put("parts", JSONArray().put(JSONObject().put("text", userPrompt)))
                    }
                )
            )
            put("generationConfig", JSONObject().put("temperature", 0.4).put("maxOutputTokens", 900))
        }
        val raw = postJson(endpoint, emptyMap(), body)
        val json = JSONObject(raw)
        val parts = json.optJSONArray("candidates")
            ?.optJSONObject(0)
            ?.optJSONObject("content")
            ?.optJSONArray("parts")
        val text = buildString {
            if (parts != null) {
                for (i in 0 until parts.length()) {
                    append(parts.optJSONObject(i)?.optString("text").orEmpty())
                }
            }
        }
        return text.trim()
    }

    private fun postJson(url: String, headers: Map<String, String>, body: JSONObject): String {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 15_000
            readTimeout = 60_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
            setRequestProperty("Accept", "application/json")
            headers.forEach { (key, value) -> setRequestProperty(key, value) }
        }
        try {
            connection.outputStream.use { output ->
                output.write(body.toString().toByteArray(Charsets.UTF_8))
            }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (code !in 200..299) {
                throw IllegalStateException(parseError(text) ?: "HTTP $code")
            }
            return text
        } finally {
            connection.disconnect()
        }
    }

    private fun parseError(text: String): String? {
        if (text.isBlank()) return null
        return try {
            val json = JSONObject(text)
            val error = json.optJSONObject("error")
            error?.optString("message")?.takeIf { it.isNotBlank() }
                ?: json.optString("message").takeIf { it.isNotBlank() }
        } catch (_: Exception) {
            text.take(120)
        }
    }
}
