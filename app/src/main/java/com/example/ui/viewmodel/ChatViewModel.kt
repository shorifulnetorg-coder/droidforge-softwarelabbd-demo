package com.example.ui.viewmodel

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.firebase.NexoraRepository
import com.example.data.model.ChatMessage
import com.example.data.model.ChatThread
import com.example.data.model.MessageType
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class ChatViewModel(
    private val repository: NexoraRepository,
    private val chatId: String,
    val currentUserId: String
) : ViewModel() {

    private val _replyingTo = MutableStateFlow<ChatMessage?>(null)
    val replyingTo: StateFlow<ChatMessage?> = _replyingTo.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _isUploading = MutableStateFlow(false)
    val isUploading: StateFlow<Boolean> = _isUploading.asStateFlow()

    private var typingDebounceJob: Job? = null

    private val tickerFlow = flow {
        while (true) {
            emit(System.currentTimeMillis())
            delay(1000L)
        }
    }

    val chatThread: StateFlow<UiState<ChatThread?>> =
        repository.observeChat(chatId)
            .map<ChatThread?, UiState<ChatThread?>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                emit(UiState.Error(firestoreError?.localizedMessage ?: error.localizedMessage ?: "Failed to load chat"))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    // Backend-enforced expiresAt filtering synchronized to the exact second via tickerFlow
    val messages: StateFlow<UiState<List<ChatMessage>>> =
        combine(
            repository.observeMessages(chatId, currentUserId),
            tickerFlow,
            _searchQuery
        ) { rawMessages, nowMillis, query ->
            val nonExpired = rawMessages.filter { !it.isExpiredAt(nowMillis) }
            if (query.isBlank()) nonExpired
            else nonExpired.filter {
                it.text.contains(query, ignoreCase = true) ||
                    it.mediaName.contains(query, ignoreCase = true) ||
                    it.senderName.contains(query, ignoreCase = true)
            }
        }
            .map<List<ChatMessage>, UiState<List<ChatMessage>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                Log.w("ChatVM", "Error observing messages", firestoreError ?: error)
                emit(UiState.Error(firestoreError?.localizedMessage ?: error.localizedMessage ?: "Failed to load messages"))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    fun clearBanner() {
        _statusBanner.value = null
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun setReplyTarget(message: ChatMessage?) {
        _replyingTo.value = message
    }

    fun onDraftChanged(draft: String) {
        typingDebounceJob?.cancel()
        if (draft.isBlank()) {
            viewModelScope.launch { repository.setTypingStatus(chatId, false) }
            return
        }
        typingDebounceJob = viewModelScope.launch {
            repository.setTypingStatus(chatId, true)
            delay(3000L)
            repository.setTypingStatus(chatId, false)
        }
    }

    fun markVisibleMessagesRead(msgs: List<ChatMessage>, readReceiptsEnabled: Boolean) {
        if (msgs.isEmpty()) return
        viewModelScope.launch {
            repository.markMessagesDeliveredAndRead(chatId, msgs, readReceiptsEnabled)
        }
    }

    fun sendTextOrEmoji(text: String, senderProfile: UserProfile?, type: MessageType = MessageType.TEXT) {
        val chat = (chatThread.value as? UiState.Success)?.data ?: return
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return
        val reply = _replyingTo.value
        _replyingTo.value = null
        viewModelScope.launch {
            val res = repository.sendMessage(
                chat = chat,
                senderProfile = senderProfile,
                messageType = type,
                text = trimmed,
                replyTo = reply
            )
            if (res.isFailure) {
                _statusBanner.value = res.exceptionOrNull()?.localizedMessage ?: "Message failed to send"
            }
        }
    }

    fun sendSticker(stickerTag: String, senderProfile: UserProfile?) {
        val chat = (chatThread.value as? UiState.Success)?.data ?: return
        val reply = _replyingTo.value
        _replyingTo.value = null
        viewModelScope.launch {
            val res = repository.sendMessage(
                chat = chat,
                senderProfile = senderProfile,
                messageType = MessageType.STICKER,
                text = stickerTag,
                replyTo = reply
            )
            if (res.isFailure) {
                _statusBanner.value = res.exceptionOrNull()?.localizedMessage ?: "Sticker failed"
            }
        }
    }

    fun uploadAndSendMedia(
        context: Context,
        uri: Uri,
        messageType: MessageType,
        senderProfile: UserProfile?,
        caption: String = "",
        fileName: String? = null,
        mimeType: String? = null,
        durationMs: Int = 0
    ) {
        val chat = (chatThread.value as? UiState.Success)?.data ?: return
        viewModelScope.launch {
            _isUploading.value = true
            val res = repository.uploadMediaAndSend(
                context = context,
                chat = chat,
                senderProfile = senderProfile,
                uri = uri,
                messageType = messageType,
                caption = caption,
                fileName = fileName,
                mimeType = mimeType,
                durationMs = durationMs
            )
            _isUploading.value = false
            if (res.isFailure) {
                _statusBanner.value = "Media upload failed (verify Firebase Storage is configured): ${res.exceptionOrNull()?.localizedMessage ?: ""}"
            }
        }
    }

    fun toggleReaction(message: ChatMessage, emoji: String) {
        viewModelScope.launch {
            val res = repository.toggleReaction(chatId, message, emoji)
            if (res.isFailure) {
                _statusBanner.value = res.exceptionOrNull()?.localizedMessage
            }
        }
    }

    fun forwardMessageToChat(targetChat: ChatThread, message: ChatMessage, senderProfile: UserProfile?) {
        viewModelScope.launch {
            val res = repository.sendMessage(
                chat = targetChat,
                senderProfile = senderProfile,
                messageType = message.resolvedType(),
                text = message.text,
                mediaUrl = message.mediaUrl.takeIf { it.isNotBlank() },
                mediaName = message.mediaName.takeIf { it.isNotBlank() },
                mediaMimeType = message.mediaMimeType.takeIf { it.isNotBlank() },
                mediaSizeBytes = message.mediaSizeBytes.takeIf { it > 0 },
                mediaDurationMs = message.mediaDurationMs.takeIf { it > 0 },
                forwardedFrom = message.senderName
            )
            _statusBanner.value = if (res.isSuccess) {
                "Forwarded to ${targetChat.title.ifBlank { "chat" }}"
            } else {
                res.exceptionOrNull()?.localizedMessage ?: "Forward failed"
            }
        }
    }

    fun deleteMessage(message: ChatMessage) {
        viewModelScope.launch {
            val res = repository.deleteMessageForEveryone(chatId, message.id, message.storagePath.takeIf { it.isNotBlank() })
            if (res.isFailure) {
                _statusBanner.value = res.exceptionOrNull()?.localizedMessage ?: "Delete failed"
            }
        }
    }

    fun setAutoDeleteTimer(seconds: Int) {
        viewModelScope.launch {
            val res = repository.setChatAutoDeleteTimer(chatId, seconds)
            _statusBanner.value = if (res.isSuccess) {
                if (seconds == 0) "Disappearing messages turned off" else "Auto-delete set to ${com.example.data.model.AutoDeletePreset.formatSeconds(seconds)}"
            } else {
                res.exceptionOrNull()?.localizedMessage
            }
        }
    }

    fun updateGroup(title: String, description: String, memberUids: List<String>? = null) {
        viewModelScope.launch {
            val res = repository.updateGroupDetails(chatId, title, description, memberUids)
            _statusBanner.value = if (res.isSuccess) "Group updated" else res.exceptionOrNull()?.localizedMessage
        }
    }

    override fun onCleared() {
        super.onCleared()
        typingDebounceJob?.cancel()
    }
}
