package com.pakcall.ai.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private val Context.pakCallDataStore: DataStore<Preferences> by preferencesDataStore(name = "pakcall_prefs")

data class ScreenedCall(
    val number: String,
    val displayName: String,
    val timestampMillis: Long,
    val action: String,
    val note: String = ""
)

object CallLogStore {
    private val KEY_BLOCKED = stringSetPreferencesKey("blocked_numbers")
    private val KEY_CALLS = stringPreferencesKey("recent_calls")
    private val KEY_GEMINI_API_KEY = stringPreferencesKey("gemini_api_key")
    private val KEY_AI_LANGUAGE = stringPreferencesKey("ai_language")

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var appContext: Context? = null
    private var initialized = false

    private val _recentCalls = MutableStateFlow<List<ScreenedCall>>(emptyList())
    val recentCalls: StateFlow<List<ScreenedCall>> = _recentCalls.asStateFlow()

    private val _blockedNumbers = MutableStateFlow<Set<String>>(emptySet())
    val blockedNumbers: StateFlow<Set<String>> = _blockedNumbers.asStateFlow()

    private val _geminiApiKey = MutableStateFlow("")
    val geminiApiKey: StateFlow<String> = _geminiApiKey.asStateFlow()

    private val _aiLanguage = MutableStateFlow("Roman Urdu")
    val aiLanguage: StateFlow<String> = _aiLanguage.asStateFlow()

    fun init(context: Context) {
        if (initialized) return
        initialized = true
        appContext = context.applicationContext

        scope.launch {
            val prefs = appContext?.pakCallDataStore?.data?.first() ?: return@launch
            _blockedNumbers.value = prefs[KEY_BLOCKED] ?: emptySet()
            _recentCalls.value = decodeCalls(prefs[KEY_CALLS].orEmpty())
            _geminiApiKey.value = prefs[KEY_GEMINI_API_KEY].orEmpty()
            _aiLanguage.value = prefs[KEY_AI_LANGUAGE] ?: "Roman Urdu"
        }
    }

    fun record(call: ScreenedCall) {
        val updated = (listOf(call) + _recentCalls.value).take(50)
        _recentCalls.value = updated
        persistCalls(updated)
    }

    fun updateCallNote(timestampMillis: Long, note: String) {
        val updated = _recentCalls.value.map { call ->
            if (call.timestampMillis == timestampMillis) call.copy(note = note) else call
        }
        _recentCalls.value = updated
        persistCalls(updated)
    }

    fun saveGeminiApiKey(key: String) {
        val cleaned = key.trim()
        _geminiApiKey.value = cleaned
        val ctx = appContext ?: return
        scope.launch {
            ctx.pakCallDataStore.edit { prefs ->
                prefs[KEY_GEMINI_API_KEY] = cleaned
            }
        }
    }

    fun saveAiLanguage(language: String) {
        _aiLanguage.value = language
        val ctx = appContext ?: return
        scope.launch {
            ctx.pakCallDataStore.edit { prefs ->
                prefs[KEY_AI_LANGUAGE] = language
            }
        }
    }

    fun toggleBlock(number: String) {
        val cleaned = number.trim()
        if (cleaned.isEmpty()) return
        val current = _blockedNumbers.value
        val updated = if (current.contains(cleaned)) current - cleaned else current + cleaned
        _blockedNumbers.value = updated
        persistBlocked(updated)
    }

    fun isBlocked(number: String): Boolean {
        val normalized = normalize(number)
        if (normalized.isEmpty()) return false
        return _blockedNumbers.value.any { blocked ->
            val b = normalize(blocked)
            b.isNotEmpty() && (normalized == b || normalized.endsWith(b) || b.endsWith(normalized))
        }
    }

    private fun normalize(value: String): String = value.replace(Regex("[^0-9+]"), "")

    private fun persistBlocked(set: Set<String>) {
        val ctx = appContext ?: return
        scope.launch {
            ctx.pakCallDataStore.edit { prefs ->
                prefs[KEY_BLOCKED] = set
            }
        }
    }

    private fun persistCalls(list: List<ScreenedCall>) {
        val ctx = appContext ?: return
        scope.launch {
            ctx.pakCallDataStore.edit { prefs ->
                prefs[KEY_CALLS] = encodeCalls(list)
            }
        }
    }

    private fun encodeCalls(list: List<ScreenedCall>): String {
        return list.joinToString("\n") { call ->
            listOf(
                sanitize(call.number),
                sanitize(call.displayName),
                call.timestampMillis.toString(),
                sanitize(call.action),
                sanitize(call.note)
            ).joinToString("|")
        }
    }

    private fun decodeCalls(raw: String): List<ScreenedCall> {
        if (raw.isBlank()) return emptyList()
        return raw.lines().mapNotNull { line ->
            val parts = line.split("|")
            if (parts.size < 4) return@mapNotNull null
            ScreenedCall(
                number = parts[0],
                displayName = parts[1],
                timestampMillis = parts[2].toLongOrNull() ?: 0L,
                action = parts[3],
                note = parts.getOrNull(4).orEmpty()
            )
        }
    }

    private fun sanitize(value: String): String = value.replace("|", " ").replace("\n", " ")
}
