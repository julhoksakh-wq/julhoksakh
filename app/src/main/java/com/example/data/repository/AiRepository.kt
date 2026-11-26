package com.example.data.repository

import android.graphics.Bitmap
import android.util.Log
import com.example.data.model.AiTone
import com.example.data.model.ChatMessage
import com.example.data.model.ImageAspectRatio
import com.example.data.model.LanguageMode
import com.example.data.model.MessageRole
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.AspectRatio
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.ImageConfig
import com.google.firebase.ai.type.ImagePart
import com.google.firebase.ai.type.ImageSize
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout

class AiRepository {

    companion object {
        private const val TAG = "AiRepository"
        const val CHAT_MODEL_NAME = "gemini-3.8-flash"
        const val IMAGE_MODEL_NAME = "gemini-nano-banana-2.1"
        private const val INFERENCE_TIMEOUT_MS = 60_000L
    }

    private val aiClient by lazy { Firebase.ai }

    private fun buildChatModel(languageMode: LanguageMode, tone: AiTone): GenerativeModel {
        val instructionText = """
            You are My AI, a helpful, modern, intelligent bilingual AI assistant supporting English and Hindi (हिंदी).
            Language directive: ${languageMode.systemDirective}
            Tone directive: ${tone.systemDirective}
            Keep formatting clean and readable on mobile screens. Avoid raw HTML. Use clear paragraphs or bullet points when helpful.
        """.trimIndent()

        return aiClient.generativeModel(
            modelName = CHAT_MODEL_NAME,
            systemInstruction = content { text(instructionText) }
        )
    }

    private fun buildImageModel(aspectRatio: ImageAspectRatio): GenerativeModel {
        val ratio = when (aspectRatio) {
            ImageAspectRatio.SQUARE_1_1 -> AspectRatio.SQUARE_1x1
            ImageAspectRatio.LANDSCAPE_16_9 -> AspectRatio.LANDSCAPE_16x9
            ImageAspectRatio.PORTRAIT_9_16 -> AspectRatio.PORTRAIT_9x16
            ImageAspectRatio.STANDARD_4_3 -> AspectRatio.LANDSCAPE_4x3
        }
        val config = generationConfig {
            responseModalities = listOf(ResponseModality.IMAGE)
            imageConfig = ImageConfig.builder()
                .setAspectRatio(ratio)
                .setImageSize(ImageSize.SIZE_1K)
                .build()
        }
        return aiClient.generativeModel(
            modelName = IMAGE_MODEL_NAME,
            generationConfig = config
        )
    }

    fun streamChatResponse(
        history: List<ChatMessage>,
        prompt: String,
        attachmentBitmap: Bitmap?,
        languageMode: LanguageMode,
        tone: AiTone
    ): Flow<String> = flow {
        val model = buildChatModel(languageMode, tone)
        val sdkHistory: List<Content> = history
            .filter { it.text.isNotBlank() }
            .takeLast(20)
            .map { msg ->
                val roleName = if (msg.roleEnum == MessageRole.USER) "user" else "model"
                content(roleName) { text(msg.text) }
            }

        val chat = model.startChat(history = sdkHistory)
        val userContent = content("user") {
            if (attachmentBitmap != null) {
                image(attachmentBitmap)
            }
            text(prompt)
        }

        val accumulated = StringBuilder()
        try {
            withTimeout(INFERENCE_TIMEOUT_MS) {
                chat.sendMessageStream(userContent).collect { chunk ->
                    val piece = chunk.text.orEmpty()
                    if (piece.isNotEmpty()) {
                        accumulated.append(piece)
                        emit(accumulated.toString())
                    }
                }
            }
            if (accumulated.isBlank()) {
                throw IllegalStateException("The AI model returned an empty response. Please try again.")
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Chat streaming timed out", e)
            throw IllegalStateException("Response timed out after 60 seconds. Please check your connection and retry.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Chat streaming failed", e)
            throw e
        }
    }

    suspend fun generateImage(prompt: String, aspectRatio: ImageAspectRatio): Bitmap {
        val model = buildImageModel(aspectRatio)
        return try {
            withTimeout(INFERENCE_TIMEOUT_MS) {
                val response = model.generateContent(prompt)
                val imagePart = response.candidates.firstOrNull()
                    ?.content?.parts?.filterIsInstance<ImagePart>()
                    ?.firstOrNull()
                imagePart?.image
                    ?: throw IllegalStateException("No image was returned by the model.")
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Image generation timed out", e)
            throw IllegalStateException("Image generation timed out after 60 seconds. Please try again.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Image generation failed", e)
            throw e
        }
    }
}
