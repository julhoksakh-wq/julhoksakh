package com.example.ui.viewmodel

import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.model.AiTone
import com.example.data.model.ChatMessage
import com.example.data.model.Conversation
import com.example.data.model.GeneratedImageRecord
import com.example.data.model.ImageAspectRatio
import com.example.data.model.ImageGenUiState
import com.example.data.model.LanguageMode
import com.example.data.model.MainDestination
import com.example.data.model.MessageRole
import com.example.data.model.PlanTier
import com.example.data.model.ThemeMode
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.data.repository.AiRepository
import com.example.data.repository.FirestoreRepository
import com.example.data.repository.LocalImageStore
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModel(
    private val firestoreRepository: FirestoreRepository,
    private val aiRepository: AiRepository,
    private val localImageStore: LocalImageStore,
    private val currentUserId: String
) : ViewModel() {

    companion object {
        private const val TAG = "MainViewModel"
        private const val STOP_TIMEOUT_MILLIS = 5000L

        fun provideFactory(
            firestoreRepository: FirestoreRepository,
            aiRepository: AiRepository,
            localImageStore: LocalImageStore,
            currentUserId: String
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                MainViewModel(
                    firestoreRepository = firestoreRepository,
                    aiRepository = aiRepository,
                    localImageStore = localImageStore,
                    currentUserId = currentUserId
                )
            }
        }
    }

    val userProfileState: StateFlow<UiState<UserProfile?>> =
        firestoreRepository.observeUserProfile(currentUserId)
            .map<UserProfile?, UiState<UserProfile?>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing user profile", rootError)
                emit(UiState.Error(rootError.message ?: "Failed to load user profile"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    val conversationsState: StateFlow<UiState<List<Conversation>>> =
        firestoreRepository.observeConversations(currentUserId)
            .map<List<Conversation>, UiState<List<Conversation>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing conversations", rootError)
                emit(UiState.Error(rootError.message ?: "Failed to load chat history"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    private val _activeConversationId = MutableStateFlow<String?>(null)
    val activeConversationId: StateFlow<String?> = _activeConversationId.asStateFlow()

    val messagesState: StateFlow<UiState<List<ChatMessage>>> =
        _activeConversationId
            .flatMapLatest { convId ->
                if (convId.isNullOrBlank()) {
                    flowOf<UiState<List<ChatMessage>>>(UiState.Success(emptyList()))
                } else {
                    firestoreRepository.observeMessages(currentUserId, convId)
                        .map<List<ChatMessage>, UiState<List<ChatMessage>>> { UiState.Success(it) }
                        .catch { error ->
                            val firestoreError = generateSequence(error) { it.cause }
                                .filterIsInstance<FirebaseFirestoreException>()
                                .firstOrNull()
                            if (firestoreError == null && error is CancellationException) throw error
                            val rootError = firestoreError ?: error
                            Log.w(TAG, "Error observing messages", rootError)
                            emit(UiState.Error(rootError.message ?: "Failed to load messages"))
                        }
                }
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Success(emptyList())
            )

    val generatedImagesState: StateFlow<UiState<List<GeneratedImageRecord>>> =
        firestoreRepository.observeGeneratedImages(currentUserId)
            .map<List<GeneratedImageRecord>, UiState<List<GeneratedImageRecord>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing generated images", rootError)
                emit(UiState.Error(rootError.message ?: "Failed to load generated images"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    private val _selectedDestination = MutableStateFlow(MainDestination.CHAT)
    val selectedDestination: StateFlow<MainDestination> = _selectedDestination.asStateFlow()

    private val _streamingResponse = MutableStateFlow<String?>(null)
    val streamingResponse: StateFlow<String?> = _streamingResponse.asStateFlow()

    private val _isSendingMessage = MutableStateFlow(false)
    val isSendingMessage: StateFlow<Boolean> = _isSendingMessage.asStateFlow()

    private val _chatError = MutableStateFlow<String?>(null)
    val chatError: StateFlow<String?> = _chatError.asStateFlow()

    private val _sessionLanguageOverride = MutableStateFlow<LanguageMode?>(null)
    val sessionLanguageOverride: StateFlow<LanguageMode?> = _sessionLanguageOverride.asStateFlow()

    private val _attachedBitmap = MutableStateFlow<Bitmap?>(null)
    val attachedBitmap: StateFlow<Bitmap?> = _attachedBitmap.asStateFlow()

    private val _imageGenState = MutableStateFlow<ImageGenUiState>(ImageGenUiState.Idle)
    val imageGenState: StateFlow<ImageGenUiState> = _imageGenState.asStateFlow()

    private val _cachedImageBitmaps = MutableStateFlow<Map<String, Bitmap>>(emptyMap())
    val cachedImageBitmaps: StateFlow<Map<String, Bitmap>> = _cachedImageBitmaps.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private var activeStreamJob: Job? = null

    fun ensureUserProfile(user: FirebaseUser) {
        viewModelScope.launch {
            firestoreRepository.ensureUserProfile(user).onFailure { err ->
                _statusBanner.value = err.localizedMessage ?: "Could not sync profile."
            }
        }
    }

    fun navigateTo(destination: MainDestination) {
        _selectedDestination.value = destination
    }

    fun startNewChat() {
        activeStreamJob?.cancel()
        _isSendingMessage.value = false
        _streamingResponse.value = null
        _chatError.value = null
        _attachedBitmap.value = null
        _activeConversationId.value = null
        _selectedDestination.value = MainDestination.CHAT
    }

    fun selectConversation(conversationId: String) {
        activeStreamJob?.cancel()
        _isSendingMessage.value = false
        _streamingResponse.value = null
        _chatError.value = null
        _activeConversationId.value = conversationId
        _selectedDestination.value = MainDestination.CHAT
    }

    fun setSessionLanguage(mode: LanguageMode) {
        _sessionLanguageOverride.value = mode
        viewModelScope.launch {
            firestoreRepository.updatePreferences(currentUserId, languageMode = mode)
        }
    }

    fun attachImageUri(uri: Uri) {
        viewModelScope.launch {
            val bmp = localImageStore.loadScaledBitmapFromUri(uri)
            if (bmp != null) {
                _attachedBitmap.value = bmp
            } else {
                _statusBanner.value = "Could not load selected image."
            }
        }
    }

    fun clearAttachment() {
        _attachedBitmap.value = null
    }

    fun clearChatError() {
        _chatError.value = null
    }

    fun clearStatusBanner() {
        _statusBanner.value = null
    }

    fun sendChatMessage(rawPrompt: String) {
        val prompt = rawPrompt.trim()
        if (prompt.isEmpty() || _isSendingMessage.value) return

        val profile = (userProfileState.value as? UiState.Success)?.data
        val tier = profile?.tierEnum ?: PlanTier.FREE
        val usedToday = profile?.dailyMessagesUsed ?: 0L
        if (tier == PlanTier.FREE && usedToday >= tier.dailyMessageLimit) {
            _chatError.value = "Daily Free plan limit (${tier.dailyMessageLimit} messages) reached. Upgrade to My AI Pro for unlimited chats."
            return
        }

        val languageMode = _sessionLanguageOverride.value ?: profile?.languageEnum ?: LanguageMode.AUTO
        val tone = profile?.toneEnum ?: AiTone.BALANCED
        val attachment = _attachedBitmap.value
        val existingHistory = (messagesState.value as? UiState.Success)?.data.orEmpty()

        _chatError.value = null
        _isSendingMessage.value = true
        _streamingResponse.value = ""
        _attachedBitmap.value = null

        activeStreamJob?.cancel()
        activeStreamJob = viewModelScope.launch {
            try {
                var convId = _activeConversationId.value
                if (convId.isNullOrBlank()) {
                    val title = prompt.replace('\n', ' ').take(48)
                    val createResult = firestoreRepository.createConversationWithUserMessage(
                        userId = currentUserId,
                        title = title,
                        userText = prompt,
                        languageMode = languageMode,
                        hasAttachment = attachment != null
                    )
                    convId = createResult.getOrElse { err ->
                        _chatError.value = err.localizedMessage ?: "Failed to create conversation."
                        _isSendingMessage.value = false
                        _streamingResponse.value = null
                        return@launch
                    }
                    _activeConversationId.value = convId
                } else {
                    val appendResult = firestoreRepository.appendMessage(
                        userId = currentUserId,
                        conversationId = convId,
                        role = MessageRole.USER,
                        text = prompt,
                        languageMode = languageMode,
                        hasAttachment = attachment != null
                    )
                    appendResult.onFailure { err ->
                        _chatError.value = err.localizedMessage ?: "Failed to save message."
                        _isSendingMessage.value = false
                        _streamingResponse.value = null
                        return@launch
                    }
                }

                var finalReply = ""
                aiRepository.streamChatResponse(
                    history = existingHistory,
                    prompt = prompt,
                    attachmentBitmap = attachment,
                    languageMode = languageMode,
                    tone = tone
                ).collect { accumulated ->
                    finalReply = accumulated
                    _streamingResponse.value = accumulated
                }

                if (finalReply.isNotBlank()) {
                    firestoreRepository.appendMessage(
                        userId = currentUserId,
                        conversationId = convId,
                        role = MessageRole.MODEL,
                        text = finalReply,
                        languageMode = languageMode,
                        hasAttachment = false,
                        modelName = AiRepository.CHAT_MODEL_NAME
                    )
                    firestoreRepository.incrementUsage(currentUserId, messagesDelta = 1L)
                }
                _streamingResponse.value = null
                _isSendingMessage.value = false
            } catch (e: CancellationException) {
                _streamingResponse.value = null
                _isSendingMessage.value = false
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Chat turn failed", e)
                _streamingResponse.value = null
                _isSendingMessage.value = false
                _chatError.value = e.localizedMessage ?: "Failed to get AI response. Please try again."
            }
        }
    }

    fun stopGeneration() {
        activeStreamJob?.cancel()
        _isSendingMessage.value = false
        _streamingResponse.value = null
    }

    fun renameConversation(conversationId: String, newTitle: String) {
        viewModelScope.launch {
            firestoreRepository.renameConversation(currentUserId, conversationId, newTitle)
                .onFailure { _statusBanner.value = it.localizedMessage ?: "Rename failed." }
        }
    }

    fun deleteConversation(conversationId: String) {
        viewModelScope.launch {
            firestoreRepository.deleteConversation(currentUserId, conversationId)
                .onSuccess {
                    if (_activeConversationId.value == conversationId) {
                        _activeConversationId.value = null
                    }
                }
                .onFailure { _statusBanner.value = it.localizedMessage ?: "Delete failed." }
        }
    }

    fun clearAllHistory() {
        viewModelScope.launch {
            firestoreRepository.clearAllConversations(currentUserId)
                .onSuccess {
                    _activeConversationId.value = null
                    _statusBanner.value = "Chat history cleared."
                }
                .onFailure { _statusBanner.value = it.localizedMessage ?: "Failed to clear history." }
        }
    }

    fun generateImage(rawPrompt: String, aspectRatio: ImageAspectRatio) {
        val prompt = rawPrompt.trim()
        if (prompt.isEmpty() || _imageGenState.value is ImageGenUiState.Loading) return

        val profile = (userProfileState.value as? UiState.Success)?.data
        val tier = profile?.tierEnum ?: PlanTier.FREE
        val imagesUsed = profile?.dailyImagesUsed ?: 0L
        if (tier == PlanTier.FREE && imagesUsed >= tier.dailyImageLimit) {
            _imageGenState.value = ImageGenUiState.Error(
                "Daily Free image limit (${tier.dailyImageLimit} images) reached. Upgrade to My AI Pro for 50 daily creations."
            )
            return
        }

        viewModelScope.launch {
            _imageGenState.value = ImageGenUiState.Loading
            try {
                val bitmap = aiRepository.generateImage(prompt, aspectRatio)
                val fileName = localImageStore.saveBitmap(bitmap)
                _cachedImageBitmaps.value = _cachedImageBitmaps.value + (fileName to bitmap)
                _imageGenState.value = ImageGenUiState.Success(bitmap, prompt, aspectRatio)

                firestoreRepository.saveGeneratedImageRecord(
                    userId = currentUserId,
                    prompt = prompt,
                    aspectRatio = aspectRatio,
                    modelName = AiRepository.IMAGE_MODEL_NAME,
                    localFileName = fileName
                )
                firestoreRepository.incrementUsage(currentUserId, imagesDelta = 1L)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Image generation error", e)
                _imageGenState.value = ImageGenUiState.Error(
                    e.localizedMessage ?: "Image generation failed. Please try again."
                )
            }
        }
    }

    fun loadImageBitmapIfNeeded(fileName: String) {
        if (fileName.isBlank() || _cachedImageBitmaps.value.containsKey(fileName)) return
        viewModelScope.launch {
            val bmp = localImageStore.loadBitmap(fileName)
            if (bmp != null) {
                _cachedImageBitmaps.value = _cachedImageBitmaps.value + (fileName to bmp)
            }
        }
    }

    fun saveImageToGallery(bitmap: Bitmap, prompt: String) {
        viewModelScope.launch {
            localImageStore.saveToGallery(bitmap, prompt)
                .onSuccess { _statusBanner.value = "Saved to Photos (Pictures/MyAI)." }
                .onFailure { _statusBanner.value = it.localizedMessage ?: "Failed to save image." }
        }
    }

    fun deleteGeneratedImage(record: GeneratedImageRecord) {
        viewModelScope.launch {
            firestoreRepository.deleteGeneratedImageRecord(currentUserId, record.id)
                .onSuccess {
                    localImageStore.deleteBitmap(record.localFileName)
                    _cachedImageBitmaps.value = _cachedImageBitmaps.value - record.localFileName
                }
                .onFailure { _statusBanner.value = it.localizedMessage ?: "Failed to delete image." }
        }
    }

    fun updatePlanTier(tier: PlanTier) {
        viewModelScope.launch {
            firestoreRepository.updatePlanTier(currentUserId, tier)
                .onSuccess {
                    _statusBanner.value = if (tier == PlanTier.PREMIUM) {
                        "My AI Pro activated!"
                    } else {
                        "Switched to Free plan."
                    }
                }
                .onFailure { _statusBanner.value = it.localizedMessage ?: "Could not update plan." }
        }
    }

    fun updateSettings(languageMode: LanguageMode? = null, tone: AiTone? = null, themeMode: ThemeMode? = null) {
        if (languageMode != null) {
            _sessionLanguageOverride.value = languageMode
        }
        viewModelScope.launch {
            firestoreRepository.updatePreferences(
                userId = currentUserId,
                languageMode = languageMode,
                tone = tone,
                themeMode = themeMode
            ).onFailure {
                _statusBanner.value = it.localizedMessage ?: "Failed to save preferences."
            }
        }
    }
}
