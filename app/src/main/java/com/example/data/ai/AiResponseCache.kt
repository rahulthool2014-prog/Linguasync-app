package com.example.data.ai

import android.content.Context
import android.util.LruCache
import com.example.data.model.TranslationOutput
import org.json.JSONObject

class AiResponseCache(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(
        "linguasync_ai_cache_v1",
        Context.MODE_PRIVATE
    )
    private val memoryCache = LruCache<String, String>(120)

    private fun buildKey(namespace: String, vararg parts: String): String {
        val normalized = parts.joinToString("|") { it.trim().lowercase() }
        return "${namespace}_${normalized.hashCode()}_${normalized.length}"
    }

    fun getTranslation(sourceLang: String, targetLang: String, text: String): TranslationOutput? {
        val key = buildKey("tr", sourceLang, targetLang, text)
        val raw = memoryCache.get(key) ?: prefs.getString(key, null)?.also { memoryCache.put(key, it) }
        if (raw.isNullOrBlank()) return null
        return try {
            val json = JSONObject(raw)
            TranslationOutput(
                translatedText = json.optString("translatedText"),
                pronunciation = json.optString("pronunciation"),
                detectedSource = json.optString("detectedSource", sourceLang),
                culturalNote = json.optString("culturalNote"),
                fromCache = true
            )
        } catch (_: Exception) {
            null
        }
    }

    fun putTranslation(sourceLang: String, targetLang: String, text: String, output: TranslationOutput) {
        val key = buildKey("tr", sourceLang, targetLang, text)
        val json = JSONObject().apply {
            put("translatedText", output.translatedText)
            put("pronunciation", output.pronunciation)
            put("detectedSource", output.detectedSource)
            put("culturalNote", output.culturalNote)
        }.toString()
        memoryCache.put(key, json)
        prefs.edit().putString(key, json).apply()
    }

    fun getToolResponse(toolId: String, targetLang: String, input: String, extra: String = ""): String? {
        val key = buildKey("tool", toolId, targetLang, extra, input)
        return memoryCache.get(key) ?: prefs.getString(key, null)?.also { memoryCache.put(key, it) }
    }

    fun putToolResponse(toolId: String, targetLang: String, input: String, response: String, extra: String = "") {
        val key = buildKey("tool", toolId, targetLang, extra, input)
        memoryCache.put(key, response)
        prefs.edit().putString(key, response).apply()
    }

    fun entryCount(): Int = prefs.all.size

    fun clearAll() {
        memoryCache.evictAll()
        prefs.edit().clear().apply()
    }
}
