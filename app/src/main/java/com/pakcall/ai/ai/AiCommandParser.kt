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

data class AiCommandResult(
    val action: String,
    val contactQuery: String,
    val messageText: String,
    val replyText: String
)

object AiCommandParser {

    private const val MODEL = "gemini-3.5-flash-lite"
    private const val BASE_URL = "https://generativelanguage.googleapis.com/v1beta/models/$MODEL:generateContent"

    suspend fun parseCommand(
        apiKey: String,
        language: String,
        userCommand: String
    ): AiCommandResult = withContext(Dispatchers.IO) {
        val cleanCmd = userCommand.trim()
        if (cleanCmd.isEmpty()) {
            return@withContext AiCommandResult("UNKNOWN", "", "", "Koi command likho ya bolo.")
        }

        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty()) {
            return@withContext fallbackParse(cleanCmd)
        }

        val prompt = buildString {
            appendLine("You are PakCall AI, a Pakistani voice/call assistant.")
            appendLine("Parse the user's command and return ONLY valid JSON with keys: action, contact_query, message_text, reply_text.")
            appendLine("action must be one of: CALL, WHATSAPP, SMS, UNKNOWN.")
            appendLine("If the user says 'call mama and tell her ...', set action to CALL, contact_query to 'mama', and message_text to the polite message in $language.")
            appendLine("reply_text should be a short 1-sentence confirmation in $language.")
            appendLine("User command: $cleanCmd")
        }

        try {
            val raw = callGemini(cleanKey, prompt)
            val cleaned = raw.trim().removePrefix("```json").removePrefix("```").removeSuffix("```").trim()
            val obj = JSONObject(cleaned)
            AiCommandResult(
                action = obj.optString("action", "UNKNOWN").uppercase(),
                contactQuery = obj.optString("contact_query").trim(),
                messageText = obj.optString("message_text").trim(),
                replyText = obj.optString("reply_text").trim().ifBlank { "Command ready hai." }
            )
        } catch (_: Exception) {
            fallbackParse(cleanCmd)
        }
    }

    private fun fallbackParse(command: String): AiCommandResult {
        val lower = command.lowercase()
        val action = when {
            lower.contains("whatsapp") -> "WHATSAPP"
            lower.contains("sms") || lower.contains("message") || lower.contains("msg") -> "SMS"
            lower.contains("call") || lower.contains("phone") -> "CALL"
            else -> "UNKNOWN"
        }

        val contactQuery = Regex("^([a-zA-Z0-9 ]+?)\\s+(?:ko|to)\\b", RegexOption.IGNORE_CASE)
            .find(command)
            ?.groupValues
            ?.getOrNull(1)
            ?.replace(Regex("^(call|whatsapp|sms|message)\\s+", RegexOption.IGNORE_CASE), "")
            ?.trim()
            .orEmpty()

        val messagePart = Regex("(?:bolo|batao|likho|say|that|ke)\\s+(.+)$", RegexOption.IGNORE_CASE)
            .find(command)
            ?.groupValues
            ?.getOrNull(1)
            ?.trim()
            .orEmpty()

        return AiCommandResult(
            action = action,
            contactQuery = contactQuery,
            messageText = messagePart.ifBlank { command },
            replyText = if (contactQuery.isNotBlank()) {
                "$contactQuery ke liye $action ready hai."
            } else {
                "Contact naam aur message ready karein."
            }
        )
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
                    put("temperature", 0.2)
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
            val text = stream?.use { BufferedReader(InputStreamReader(it, Charsets.UTF_8)).readText() }.orEmpty()
            if (code !in 200..299) throw IllegalStateException("HTTP $code")
            return JSONObject(text)
                .getJSONArray("candidates")
                .getJSONObject(0)
                .getJSONObject("content")
                .getJSONArray("parts")
                .getJSONObject(0)
                .getString("text")
        } finally {
            conn.disconnect()
        }
    }
}
