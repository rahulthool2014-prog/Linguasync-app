package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val email: String = "",
    val displayName: String = "",
    val planTier: String = "FREE",
    val creditsRemaining: Int = 25,
    val dailyCreditLimit: Int = 25,
    val lastCreditResetDate: String = "",
    val preferredSourceLang: String = "English (US)",
    val preferredTargetLang: String = "Hindi (Standard)",
    val autoStopSeconds: Int = 5,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class TranslationRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val sourceText: String = "",
    val translatedText: String = "",
    val sourceLang: String = "",
    val targetLang: String = "",
    val pronunciation: String? = null,
    val speakerLabel: String = "Speaker 1",
    val mode: String = "LIVE_2P",
    val fromCache: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class DailyUserStats(
    @DocumentId val id: String = "",
    val userId: String = "",
    val dateKey: String = "",
    val appName: String = "LinguaSync",
    val viewsCount: Int = 0,
    val translationsCount: Int = 0,
    val aiToolsCount: Int = 0,
    val cacheHitsCount: Int = 0,
    val creditsUsed: Int = 0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class TranslationRoom(
    @DocumentId val id: String = "",
    val roomCode: String = "",
    val hostUid: String = "",
    val hostName: String = "",
    val guestUid: String = "",
    val guestName: String = "",
    val memberUids: List<String> = emptyList(),
    val hostSourceLang: String = "English (US)",
    val hostTargetLang: String = "Hindi (Standard)",
    val autoMirrorEnabled: Boolean = true,
    val status: String = "OPEN",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class RoomMessage(
    @DocumentId val id: String = "",
    val roomCode: String = "",
    val senderUid: String = "",
    val senderName: String = "",
    val originalText: String = "",
    val translatedText: String = "",
    val sourceLang: String = "",
    val targetLang: String = "",
    val pronunciation: String? = null,
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AppConfig(
    @DocumentId val id: String = "",
    val freeDailyCredits: Int = 25,
    val liveTranslationEnabled: Boolean = true,
    val multiDeviceRoomsEnabled: Boolean = true,
    val bluetoothAudioEnabled: Boolean = true,
    val cameraScannerEnabled: Boolean = true,
    val aiAssistantEnabled: Boolean = true,
    val responseCachingEnabled: Boolean = true,
    val autoStopDefaultSeconds: Int = 5,
    val enabledAiTools: List<String> = AiToolType.entries.map { it.id },
    val customLanguages: List<String> = emptyList(),
    val customUpdateFlags: List<String> = listOf(
        "pali_script_pack|Pali Buddhist Script Pack|true",
        "auto_mirror_rooms|Auto-Mirror Room Sync|true",
        "auto_stop_5s|5-Second Auto-Stop Mic|true",
        "response_cache_v2|Smart AI Response Cache|true",
        "ten_ai_tools|Next-Gen 10 AI Tools Suite|true"
    ),
    val announcementBanner: String = "",
    val updatedByEmail: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class DailyTrafficReport(
    @DocumentId val id: String = "",
    val appName: String = "LinguaSync",
    val dateKey: String = "",
    val dailyViews: Int = 0,
    val previousDayViews: Int = -1,
    val viewsUnavailable: Boolean = false,
    val activeSessions: Int = 0,
    val translationsCount: Int = 0,
    val aiRequestsCount: Int = 0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class CustomUpdateFlag(
    val key: String,
    val label: String,
    val enabled: Boolean
) {
    fun encode(): String = "$key|$label|$enabled"

    companion object {
        fun decode(raw: String): CustomUpdateFlag? {
            val parts = raw.split("|")
            if (parts.size < 3) return null
            return CustomUpdateFlag(
                key = parts[0].trim(),
                label = parts[1].trim(),
                enabled = parts[2].trim().equals("true", ignoreCase = true)
            )
        }
    }
}

data class LanguageOption(
    val id: String,
    val name: String,
    val subtype: String,
    val nativeScript: String,
    val bcp47: String,
    val region: String,
    val isAncientOrSpecial: Boolean = false,
    val isCustom: Boolean = false
) {
    val displayName: String
        get() = if (subtype.isBlank()) name else "$name ($subtype)"
}

enum class AiToolType(
    val id: String,
    val title: String,
    val subtitle: String,
    val placeholder: String,
    val creditCost: Int
) {
    GRAMMAR_FIXER(
        id = "grammar_fixer",
        title = "Grammar Fixer",
        subtitle = "Fix errors, polish syntax & explain every correction",
        placeholder = "Paste any sentence or paragraph to fix grammar...",
        creditCost = 2
    ),
    TEXT_SUMMARIZER(
        id = "text_summarizer",
        title = "Text Summarizer",
        subtitle = "Instant concise summary & key bullet takeaways",
        placeholder = "Paste long text, article, or notes to summarize...",
        creditCost = 2
    ),
    VOCABULARY_BUILDER(
        id = "vocabulary_builder",
        title = "Vocabulary Builder",
        subtitle = "Extract high-value words, phonetics & usage examples",
        placeholder = "Enter a topic, text, or language theme...",
        creditCost = 2
    ),
    TONE_DETECTOR(
        id = "tone_detector",
        title = "Tone Detector",
        subtitle = "Analyze emotion, intent, politeness & hidden nuance",
        placeholder = "Paste a message to detect its emotional tone...",
        creditCost = 1
    ),
    FORMALITY_CONVERTER(
        id = "formality_converter",
        title = "Formality Converter",
        subtitle = "Rewrite in Casual, Professional, Academic or Diplomatic tone",
        placeholder = "Enter text to convert formality register...",
        creditCost = 2
    ),
    IDIOM_EXPLAINER(
        id = "idiom_explainer",
        title = "Idiom Explainer",
        subtitle = "Decode idioms, proverbs & find cultural equivalents",
        placeholder = "Enter an idiom, proverb, or Pali/cultural expression...",
        creditCost = 1
    ),
    MESSAGE_WRITER(
        id = "message_writer",
        title = "Message Writer",
        subtitle = "Draft replies, emails & messages in any world language",
        placeholder = "Describe the message you want written...",
        creditCost = 2
    ),
    SMART_FLASHCARDS(
        id = "smart_flashcards",
        title = "Smart Flashcards",
        subtitle = "Generate interactive study flip-cards with pronunciation",
        placeholder = "Enter topic (e.g., Travel phrases, Pali Dhammapada terms)...",
        creditCost = 2
    ),
    AI_QUIZ_MAKER(
        id = "ai_quiz_maker",
        title = "AI Quiz Maker",
        subtitle = "Interactive multiple-choice quiz with instant scoring",
        placeholder = "Enter topic or vocabulary to quiz yourself on...",
        creditCost = 2
    ),
    LANGUAGE_LEVEL_CHECKER(
        id = "language_level_checker",
        title = "Language Level Checker",
        subtitle = "CEFR A1–C2 fluency evaluation & personal study roadmap",
        placeholder = "Write 2–4 sentences in your target language to test level...",
        creditCost = 2
    )
}

data class TranslationOutput(
    val translatedText: String,
    val pronunciation: String,
    val detectedSource: String,
    val culturalNote: String,
    val fromCache: Boolean = false
)

data class FlashcardItem(
    val front: String,
    val pronunciation: String,
    val back: String,
    val example: String
)

data class QuizQuestionItem(
    val question: String,
    val options: List<String>,
    val correctIndex: Int,
    val explanation: String
)

data class AssistantMessage(
    val id: String,
    val isUser: Boolean,
    val text: String,
    val timestampLabel: String
)

data class AudioDeviceOption(
    val id: Int,
    val name: String,
    val typeLabel: String,
    val isBluetooth: Boolean,
    val isActive: Boolean
)

data class TrafficReportRow(
    val appName: String,
    val dateKey: String,
    val dailyViews: Int?,
    val previousDayViews: Int?,
    val percentChangeDisplay: String,
    val translationsCount: Int,
    val aiRequestsCount: Int
)

sealed interface UiState<out T> {
    data object Idle : UiState<Nothing>
    data object Loading : UiState<Nothing>
    data class Streaming(val partial: String) : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}
