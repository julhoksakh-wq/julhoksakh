package com.example.data.model

import android.graphics.Bitmap
import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class PlanTier(val displayName: String, val dailyMessageLimit: Int, val dailyImageLimit: Int) {
    FREE("Free", 25, 3),
    PREMIUM("My AI Pro", 1000, 50);

    companion object {
        fun fromRaw(raw: String?): PlanTier =
            entries.firstOrNull { it.name == raw } ?: FREE
    }
}

enum class LanguageMode(
    val shortLabel: String,
    val displayLabel: String,
    val systemDirective: String
) {
    AUTO(
        shortLabel = "Auto",
        displayLabel = "Auto (English + हिंदी)",
        systemDirective = "Detect the user's language automatically. If they write in Hindi (Devanagari) or Hinglish, reply naturally in clear, helpful Hindi (or match Hinglish if preferred). If they write in English, reply in English."
    ),
    ENGLISH(
        shortLabel = "EN",
        displayLabel = "English",
        systemDirective = "Always respond in clear, fluent English regardless of prompt language unless explicitly asked to translate."
    ),
    HINDI(
        shortLabel = "हिंदी",
        displayLabel = "हिंदी (Hindi)",
        systemDirective = "Always respond in natural, well-structured Hindi using Devanagari script (हिंदी), keeping technical terms clear and easy to understand."
    );

    companion object {
        fun fromRaw(raw: String?): LanguageMode =
            entries.firstOrNull { it.name == raw } ?: AUTO
    }
}

enum class AiTone(val displayLabel: String, val systemDirective: String) {
    BALANCED("Balanced", "Be warm, accurate, structured, and easy to read."),
    CONCISE("Concise", "Keep answers crisp, direct, and bulleted when helpful."),
    CREATIVE("Creative", "Be expressive, vivid, and imaginative while staying accurate.");

    companion object {
        fun fromRaw(raw: String?): AiTone =
            entries.firstOrNull { it.name == raw } ?: BALANCED
    }
}

enum class ThemeMode(val displayLabel: String) {
    NEBULA_DARK("Nebula Dark"),
    MIDNIGHT_BLUE("Midnight Blue"),
    LIGHT("Daylight Clean");

    companion object {
        fun fromRaw(raw: String?): ThemeMode =
            entries.firstOrNull { it.name == raw } ?: NEBULA_DARK
    }
}

enum class MessageRole {
    USER,
    MODEL;

    companion object {
        fun fromRaw(raw: String?): MessageRole =
            entries.firstOrNull { it.name == raw } ?: USER
    }
}

enum class ImageAspectRatio(val label: String) {
    SQUARE_1_1("1:1"),
    LANDSCAPE_16_9("16:9"),
    PORTRAIT_9_16("9:16"),
    STANDARD_4_3("4:3");

    companion object {
        fun fromRaw(raw: String?): ImageAspectRatio =
            entries.firstOrNull { it.name == raw } ?: SQUARE_1_1
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "My AI User",
    val email: String = "",
    val photoUrl: String? = null,
    val planTier: String = PlanTier.FREE.name,
    val preferredLanguage: String = LanguageMode.AUTO.name,
    val preferredTone: String = AiTone.BALANCED.name,
    val themeMode: String = ThemeMode.NEBULA_DARK.name,
    val dailyMessagesUsed: Long = 0L,
    val dailyImagesUsed: Long = 0L,
    val usageDateKey: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val tierEnum: PlanTier get() = PlanTier.fromRaw(planTier)
    val languageEnum: LanguageMode get() = LanguageMode.fromRaw(preferredLanguage)
    val toneEnum: AiTone get() = AiTone.fromRaw(preferredTone)
    val themeEnum: ThemeMode get() = ThemeMode.fromRaw(themeMode)
}

@Keep
@IgnoreExtraProperties
data class Conversation(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "New Chat",
    val lastMessagePreview: String = "",
    val languageMode: String = LanguageMode.AUTO.name,
    val messageCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ChatMessage(
    @DocumentId val id: String = "",
    val userId: String = "",
    val conversationId: String = "",
    val role: String = MessageRole.USER.name,
    val text: String = "",
    val languageTag: String = LanguageMode.AUTO.name,
    val hasAttachment: Boolean = false,
    val modelName: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    val roleEnum: MessageRole get() = MessageRole.fromRaw(role)
}

@Keep
@IgnoreExtraProperties
data class GeneratedImageRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val prompt: String = "",
    val aspectRatio: String = ImageAspectRatio.SQUARE_1_1.name,
    val modelName: String = "",
    val localFileName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    val aspectEnum: ImageAspectRatio get() = ImageAspectRatio.fromRaw(aspectRatio)
}

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

sealed interface ImageGenUiState {
    data object Idle : ImageGenUiState
    data object Loading : ImageGenUiState
    data class Success(val bitmap: Bitmap, val prompt: String, val aspectRatio: ImageAspectRatio) : ImageGenUiState
    data class Error(val message: String) : ImageGenUiState
}

enum class MainDestination(val label: String) {
    CHAT("Chat"),
    IMAGINE("Imagine"),
    PLANS("Plans"),
    SETTINGS("Profile")
}
