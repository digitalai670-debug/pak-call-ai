package com.pakcall.ai.ai

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

data class AiCallSummary(
    val summary: String,
    val riskLevel: String,
    val suggestedAction: String
)

object GeminiCallAssistant {

    private const val MODEL = "gemini-3.5-flash-lite"
    private const val BASE_URL = "https://generativelanguage.googleapis.com/v1beta/models/$MODEL:generateContent"

    val supportedLanguages = listOf("Roman Urdu", "Urdu", "English")

    suspend fun summarizeCall(
        apiKey: String,
        language: String,
        callerName: String,
        phoneNumber: String,
        callContext: String
    ): Result<AiCallSummary> = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("Gemini API key is missing."))
        }

        val prompt = buildString {
            appendLine("You are PakCall AI, a helpful Pakistani phone call screening assistant.")
            appendLine("Analyze this phone call and reply ONLY in valid JSON with keys: summary, risk_level, suggested_action.")
            appendLine("Language for summary and suggested_action: $language.")
            appendLine("risk_level must be one of: LOW, MEDIUM, HIGH.")
            appendLine("Caller name: $callerName")
            appendLine("Phone number: $phoneNumber")
            appendLine("Call transcript or note: $callContext")
            appendLine("Keep summary concise (1-2 short sentences) and suggested_action short (1 sentence).")
        }

        try {
            val rawText = callGemini(cleanKey, prompt)
            val parsed = parseSummaryJson(rawText)
            Result.success(parsed)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun callGemini(apiKey: String, prompt: String): String {
        val url = URL("$BASE_URL?key=$apiKey")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 15_000
            readTimeout = 20_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
        }

        val requestBody = JSONObject().apply {
            put(
                "contents",
                JSONArray().put(
                    JSONObject().put(
                        "parts",
                        JSONArray().put(JSONObject().put("text", prompt))
                    )
                )
            )
            put(
                "generationConfig",
                JSONObject().apply {
                    put("temperature", 0.3)
                    put("responseMimeType", "application/json")
                }
            )
        }

        try {
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
                writer.write(requestBody.toString())
            }

            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val responseText = stream?.use { input ->
                BufferedReader(InputStreamReader(input, Charsets.UTF_8)).readText()
            }.orEmpty()

            if (code !in 200..299) {
                throw IllegalStateException("Gemini API error ($code): ${extractErrorMessage(responseText)}")
            }

            val json = JSONObject(responseText)
            val candidates = json.optJSONArray("candidates")
                ?: throw IllegalStateException("No response candidates from Gemini.")
            val first = candidates.optJSONObject(0)
                ?: throw IllegalStateException("Empty Gemini candidate.")
            val content = first.optJSONObject("content")
                ?: throw IllegalStateException("Missing content in Gemini response.")
            val parts = content.optJSONArray("parts")
                ?: throw IllegalStateException("Missing parts in Gemini response.")
            return parts.optJSONObject(0)?.optString("text").orEmpty().ifBlank {
                throw IllegalStateException("Empty text returned by Gemini.")
            }
        } finally {
            conn.disconnect()
        }
    }

    private fun parseSummaryJson(rawText: String): AiCallSummary {
        val cleaned = rawText
            .trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()

        return try {
            val obj = JSONObject(cleaned)
            AiCallSummary(
                summary = obj.optString("summary").ifBlank { cleaned },
                riskLevel = obj.optString("risk_level", "LOW").uppercase(),
                suggestedAction = obj.optString("suggested_action").ifBlank { "No action needed." }
            )
        } catch (_: Exception) {
            AiCallSummary(
                summary = cleaned,
                riskLevel = "LOW",
                suggestedAction = "Review the call note manually."
            )
        }
    }

    private fun extractErrorMessage(body: String): String {
        return try {
            JSONObject(body).optJSONObject("error")?.optString("message").orEmpty().ifBlank {
                body.take(180)
            }
        } catch (_: Exception) {
            body.take(180)
        }
    }
}
