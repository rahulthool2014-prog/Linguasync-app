package com.example.data.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.data.model.AiToolType
import com.example.data.model.AssistantMessage
import com.example.data.model.FlashcardItem
import com.example.data.model.QuizQuestionItem
import com.example.data.model.TranslationOutput
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "LinguaAiService"
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

class LinguaAiService(private val cache: AiResponseCache) {

    private val translationSchema = Schema.obj(
        properties = mapOf(
            "translatedText" to Schema.string(description = "Accurate, natural translation in the exact requested target language and script/dialect"),
            "pronunciation" to Schema.string(description = "Easy-to-read phonetic/romanized pronunciation guide"),
            "detectedSource" to Schema.string(description = "Detected source language name"),
            "culturalNote" to Schema.string(description = "Brief 1-sentence nuance, tone, or Pali/script note if helpful")
        )
    )

    private val flashcardsSchema = Schema.obj(
        properties = mapOf(
            "cards" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "front" to Schema.string(description = "Word or phrase in the target language"),
                        "pronunciation" to Schema.string(description = "Phonetic reading guide"),
                        "back" to Schema.string(description = "Clear meaning and translation"),
                        "example" to Schema.string(description = "Short natural example sentence")
                    )
                ),
                description = "List of 6 smart flashcards"
            )
        )
    )

    private val quizSchema = Schema.obj(
        properties = mapOf(
            "questions" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "question" to Schema.string(description = "Clear quiz question"),
                        "options" to Schema.array(
                            items = Schema.string(),
                            description = "Exactly 4 answer choices"
                        ),
                        "correctIndex" to Schema.integer(description = "0-based index of the correct option (0..3)"),
                        "explanation" to Schema.string(description = "Concise explanation of why the answer is right")
                    )
                ),
                description = "List of 5 multiple-choice language quiz questions"
            )
        )
    )

    private fun generalConfig(level: ThinkingLevel) = generationConfig {
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private fun structuredConfig(schema: Schema, level: ThinkingLevel, tokens: Int = 4096) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = schema
        maxOutputTokens = tokens
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryGeneralModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = generalConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackGeneralModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = generalConfig(ThinkingLevel.MINIMAL)
        )
    }

    private val primaryTranslationModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = structuredConfig(translationSchema, ThinkingLevel.LOW, 4096)
        )
    }

    private val fallbackTranslationModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = structuredConfig(translationSchema, ThinkingLevel.MINIMAL, 4096)
        )
    }

    private val primaryFlashcardsModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = structuredConfig(flashcardsSchema, ThinkingLevel.LOW, 6144)
        )
    }

    private val fallbackFlashcardsModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = structuredConfig(flashcardsSchema, ThinkingLevel.MINIMAL, 6144)
        )
    }

    private val primaryQuizModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = structuredConfig(quizSchema, ThinkingLevel.LOW, 6144)
        )
    }

    private val fallbackQuizModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = structuredConfig(quizSchema, ThinkingLevel.MINIMAL, 6144)
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    suspend fun translate(
        text: String,
        sourceLang: String,
        targetLang: String,
        useCache: Boolean = true
    ): TranslationOutput {
        val cleaned = text.trim()
        require(cleaned.isNotEmpty()) { "Enter or speak text to translate." }

        if (useCache) {
            cache.getTranslation(sourceLang, targetLang, cleaned)?.let { cached ->
                return cached
            }
        }

        val prompt = """
            You are LinguaSync's expert real-time interpreter fluent in all world languages, regional dialects, and classical Buddhist scripts including Pali (Devanagari, IAST Roman, Sinhala, Myanmar, and Thai scripts).
            Translate the following text accurately and naturally from $sourceLang into $targetLang.
            If target is Pali, strictly render in the exact requested script (e.g., Devanagari पालि, IAST Pāḷi, Sinhala, Myanmar, or Thai) with accurate Pali grammar and pronunciation.
            Text: "$cleaned"
        """.trimIndent()

        val jsonString = runWithFallback(primaryTranslationModel, fallbackTranslationModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }

        if (jsonString.isBlank()) {
            throw IllegalStateException("Translator returned an empty response. Please try again.")
        }

        val json = JSONObject(jsonString)
        val output = TranslationOutput(
            translatedText = json.optString("translatedText", "").ifBlank {
                throw IllegalStateException("Could not parse translated text.")
            },
            pronunciation = json.optString("pronunciation", ""),
            detectedSource = json.optString("detectedSource", sourceLang),
            culturalNote = json.optString("culturalNote", ""),
            fromCache = false
        )

        if (useCache) {
            cache.putTranslation(sourceLang, targetLang, cleaned, output)
        }
        return output
    }

    suspend fun translateImage(
        bitmap: Bitmap,
        targetLang: String
    ): TranslationOutput {
        val scaled = scaleBitmapForUpload(bitmap)
        val prompt = content {
            image(scaled)
            text(
                """
                Extract all visible text from this image accurately and translate it into $targetLang.
                Return JSON matching the schema:
                - translatedText: First show the extracted original text briefly if short, then the full natural translation in $targetLang.
                - pronunciation: Clear phonetic reading guide for the translation.
                - detectedSource: Detected language in the image.
                - culturalNote: Any sign/document context or Pali/script insight.
                """.trimIndent()
            )
        }

        val jsonString = runWithFallback(primaryTranslationModel, fallbackTranslationModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }

        if (jsonString.isBlank()) {
            throw IllegalStateException("Image translation returned an empty response.")
        }

        val json = JSONObject(jsonString)
        return TranslationOutput(
            translatedText = json.optString("translatedText", "").ifBlank {
                throw IllegalStateException("No readable text was found in this image.")
            },
            pronunciation = json.optString("pronunciation", ""),
            detectedSource = json.optString("detectedSource", "Image Text"),
            culturalNote = json.optString("culturalNote", ""),
            fromCache = false
        )
    }

    suspend fun runTextAiToolStream(
        tool: AiToolType,
        input: String,
        targetLang: String,
        extraOption: String = "Professional",
        useCache: Boolean = true,
        onChunk: (String) -> Unit
    ): Pair<String, Boolean> {
        val cleaned = input.trim()
        require(cleaned.isNotEmpty()) { "Please enter text for ${tool.title}." }

        if (useCache) {
            cache.getToolResponse(tool.id, targetLang, cleaned, extraOption)?.let { cached ->
                onChunk(cached)
                return cached to true
            }
        }

        val instruction = when (tool) {
            AiToolType.GRAMMAR_FIXER ->
                "Fix all grammar, spelling, and phrasing issues in the text below. Respond in $targetLang (or match input language if appropriate) with: 1) Corrected Version, 2) Key Corrections Explained."
            AiToolType.TEXT_SUMMARIZER ->
                "Summarize the text below in $targetLang. Provide: 1) One-line TL;DR, 2) 3–5 crisp bullet takeaways."
            AiToolType.VOCABULARY_BUILDER ->
                "Act as a Vocabulary Builder in $targetLang. Extract or generate 6 high-value words/expressions related to the input with: Word, Pronunciation, Meaning, and Example Sentence."
            AiToolType.TONE_DETECTOR ->
                "Analyze the emotional and pragmatic tone of the text below. Explain in $targetLang: Primary Tone, Secondary Nuances, Politeness Level, and Suggested Reply Approach."
            AiToolType.FORMALITY_CONVERTER ->
                "Rewrite the text below in $targetLang using a $extraOption formality register. Provide the rewritten version plus a short note on what changed."
            AiToolType.IDIOM_EXPLAINER ->
                "Explain any idioms, proverbs, figurative expressions, or classical/Pali terms in the input. Respond in $targetLang with Literal Meaning, Figurative Meaning, Cultural Origin, and Equivalent Expressions."
            AiToolType.MESSAGE_WRITER ->
                "Write a polished, natural message in $targetLang with a $extraOption tone based on the user's request below. Include a brief pronunciation guide if written in a non-Latin script."
            AiToolType.LANGUAGE_LEVEL_CHECKER ->
                "Evaluate the language proficiency of the text below on the CEFR scale (A1, A2, B1, B2, C1, or C2). Respond in $targetLang with: Estimated CEFR Level, Strengths, Areas to Improve, and an Upgraded Native-Sounding Version."
            else -> "Assist with the user's request in $targetLang."
        }

        val prompt = "$instruction\n\nUser Input:\n$cleaned"
        val fullText = runWithFallback(primaryGeneralModel, fallbackGeneralModel) { model ->
            val accumulated = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    accumulated.append(delta)
                    onChunk(accumulated.toString())
                }
            }
            accumulated.toString()
        }

        if (fullText.isBlank()) {
            throw IllegalStateException("${tool.title} returned an empty response.")
        }
        if (useCache) {
            cache.putToolResponse(tool.id, targetLang, cleaned, fullText, extraOption)
        }
        return fullText to false
    }

    suspend fun generateFlashcards(
        topic: String,
        targetLang: String,
        useCache: Boolean = true
    ): Pair<List<FlashcardItem>, Boolean> {
        val cleaned = topic.trim()
        require(cleaned.isNotEmpty()) { "Enter a topic or phrase list for Smart Flashcards." }

        val rawJson: String
        val fromCache: Boolean
        val cached = if (useCache) cache.getToolResponse(AiToolType.SMART_FLASHCARDS.id, targetLang, cleaned) else null
        if (cached != null) {
            rawJson = cached
            fromCache = true
        } else {
            val prompt = """
                Create 6 practical, memorable language study flashcards for learning $targetLang focused on: "$cleaned".
                If $targetLang is Pali, include authentic Pali terms/script and clear phonetic pronunciation.
            """.trimIndent()
            rawJson = runWithFallback(primaryFlashcardsModel, fallbackFlashcardsModel) { model ->
                val buf = StringBuilder()
                model.generateContentStream(prompt).collect { chunk ->
                    buf.append(chunk.text.orEmpty())
                }
                buf.toString()
            }
            if (rawJson.isBlank()) throw IllegalStateException("Flashcards generation returned empty.")
            if (useCache) {
                cache.putToolResponse(AiToolType.SMART_FLASHCARDS.id, targetLang, cleaned, rawJson)
            }
            fromCache = false
        }

        val json = JSONObject(rawJson)
        val arr = json.getJSONArray("cards")
        val list = (0 until arr.length()).map { i ->
            val obj = arr.getJSONObject(i)
            FlashcardItem(
                front = obj.optString("front"),
                pronunciation = obj.optString("pronunciation"),
                back = obj.optString("back"),
                example = obj.optString("example")
            )
        }
        return list to fromCache
    }

    suspend fun generateQuiz(
        topic: String,
        targetLang: String,
        useCache: Boolean = true
    ): Pair<List<QuizQuestionItem>, Boolean> {
        val cleaned = topic.trim()
        require(cleaned.isNotEmpty()) { "Enter a topic or language focus for AI Quiz Maker." }

        val rawJson: String
        val fromCache: Boolean
        val cached = if (useCache) cache.getToolResponse(AiToolType.AI_QUIZ_MAKER.id, targetLang, cleaned) else null
        if (cached != null) {
            rawJson = cached
            fromCache = true
        } else {
            val prompt = """
                Create a 5-question multiple-choice language quiz for $targetLang on the topic: "$cleaned".
                Each question must have exactly 4 distinct options and a valid correctIndex (0 to 3) with a helpful explanation.
            """.trimIndent()
            rawJson = runWithFallback(primaryQuizModel, fallbackQuizModel) { model ->
                val buf = StringBuilder()
                model.generateContentStream(prompt).collect { chunk ->
                    buf.append(chunk.text.orEmpty())
                }
                buf.toString()
            }
            if (rawJson.isBlank()) throw IllegalStateException("Quiz generation returned empty.")
            if (useCache) {
                cache.putToolResponse(AiToolType.AI_QUIZ_MAKER.id, targetLang, cleaned, rawJson)
            }
            fromCache = false
        }

        val json = JSONObject(rawJson)
        val arr = json.getJSONArray("questions")
        val list = (0 until arr.length()).map { i ->
            val obj = arr.getJSONObject(i)
            val optArr = obj.getJSONArray("options")
            val options = (0 until optArr.length()).map { j -> optArr.getString(j) }
            QuizQuestionItem(
                question = obj.optString("question"),
                options = options,
                correctIndex = obj.optInt("correctIndex", 0).coerceIn(0, (options.size - 1).coerceAtLeast(0)),
                explanation = obj.optString("explanation")
            )
        }
        return list to fromCache
    }

    suspend fun chatAssistantStream(
        history: List<AssistantMessage>,
        userQuestion: String,
        preferredExplainLang: String,
        onChunk: (String) -> Unit
    ): String {
        val cleaned = userQuestion.trim()
        require(cleaned.isNotEmpty()) { "Ask the AI Language Assistant a question." }

        val chatHistory = mutableListOf(
            content("user") {
                text(
                    "You are LinguaSync AI Tutor, an inbuilt multilingual personal assistant fluent in all world languages, dialects, and classical Buddhist Pali. " +
                        "Whenever a user doesn't understand a translation, break down word-by-word meaning, pronunciation, grammar, and cultural etiquette clearly in $preferredExplainLang."
                )
            },
            content("model") {
                text("Understood! I am ready to explain any translation, dialect, pronunciation, or Pali script clearly in $preferredExplainLang.")
            }
        )

        history.takeLast(10).forEach { msg ->
            chatHistory.add(
                content(if (msg.isUser) "user" else "model") {
                    text(msg.text)
                }
            )
        }

        val reply = runWithFallback(primaryGeneralModel, fallbackGeneralModel) { model ->
            val chat = model.startChat(history = chatHistory)
            val accumulated = StringBuilder()
            chat.sendMessageStream(cleaned).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    accumulated.append(delta)
                    onChunk(accumulated.toString())
                }
            }
            accumulated.toString()
        }

        if (reply.isBlank()) {
            throw IllegalStateException("AI Assistant returned an empty response.")
        }
        return reply
    }

    private fun scaleBitmapForUpload(bitmap: Bitmap, maxDimension: Int = 1280): Bitmap {
        val w = bitmap.width
        val h = bitmap.height
        if (w <= maxDimension && h <= maxDimension) return bitmap
        val ratio = maxDimension.toFloat() / maxOf(w, h).toFloat()
        return Bitmap.createScaledBitmap(
            bitmap,
            (w * ratio).toInt().coerceAtLeast(1),
            (h * ratio).toInt().coerceAtLeast(1),
            true
        )
    }

    fun friendlyErrorMessage(e: Exception): String {
        val msg = e.localizedMessage.orEmpty()
        return when {
            e is TimeoutCancellationException -> "AI request timed out. Please check your connection and retry."
            msg.contains("403") || msg.contains("App Check", ignoreCase = true) ->
                "AI attestation failed (403). Please relaunch the app and verify Firebase App Check."
            msg.contains("429") || e is QuotaExceededException ->
                "AI service is busy right now. Wait a few seconds and try again."
            msg.isNotBlank() -> msg
            else -> "AI request failed. Please try again."
        }
    }
}
