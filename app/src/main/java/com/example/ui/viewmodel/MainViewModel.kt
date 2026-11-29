package com.example.ui.viewmodel

import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.firebase.NexoraRepository
import com.example.data.model.AdminRole
import com.example.data.model.CallQualityPreset
import com.example.data.model.CallSession
import com.example.data.model.CallStatus
import com.example.data.model.CallType
import com.example.data.model.ChatThread
import com.example.data.model.GlobalAppSettings
import com.example.data.model.UiState
import com.example.data.model.UserPrivateSettings
import com.example.data.model.UserProfile
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

class MainViewModel(
    private val repository: NexoraRepository,
    val currentUserId: String
) : ViewModel() {

    private val _adminRole = MutableStateFlow<AdminRole?>(null)
    val adminRole: StateFlow<AdminRole?> = _adminRole.asStateFlow()

    val isAdmin: StateFlow<Boolean> = _adminRole
        .map { it != null }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    private val _actionMessage = MutableStateFlow<String?>(null)
    val actionMessage: StateFlow<String?> = _actionMessage.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    val nowTicker: StateFlow<Long> = flow {
        while (true) {
            emit(System.currentTimeMillis())
            delay(1000L)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), System.currentTimeMillis())

    val globalAppSettings: StateFlow<GlobalAppSettings> =
        repository.observeGlobalAppSettings()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), GlobalAppSettings())

    val currentUserProfile: StateFlow<UiState<UserProfile?>> =
        repository.observeCurrentUserProfile(currentUserId)
            .toUiState("Failed to load profile")

    val privateSettings: StateFlow<UiState<UserPrivateSettings?>> =
        repository.observePrivateSettings(currentUserId)
            .toUiState("Failed to load settings")

    val contacts: StateFlow<UiState<List<UserProfile>>> =
        repository.observeDiscoverableUsers(currentUserId)
            .map { list -> list.filter { it.userId != currentUserId } }
            .toUiState("Failed to load contacts")

    val chats: StateFlow<UiState<List<ChatThread>>> =
        repository.observeUserChats(currentUserId)
            .toUiState("Failed to load chats")

    val calls: StateFlow<UiState<List<CallSession>>> =
        repository.observeUserCalls(currentUserId)
            .toUiState("Failed to load call history")

    init {
        viewModelScope.launch {
            val bootRes = repository.ensureUserBootstrapped()
            if (bootRes.isFailure) {
                _actionMessage.value = bootRes.exceptionOrNull()?.localizedMessage
            } else {
                repository.updatePresence(true)
            }
            _adminRole.value = repository.resolveMyAdminRole()
            runCatching {
                val token = FirebaseMessaging.getInstance().token.await()
                if (token.isNotBlank()) repository.saveFcmToken(token)
            }
        }
    }

    fun clearMessage() {
        _actionMessage.value = null
    }

    fun setOnline(online: Boolean) {
        viewModelScope.launch { repository.updatePresence(online) }
    }

    suspend fun openDirectChat(otherUserId: String): Result<String> {
        val defaultTimer = (privateSettings.value as? UiState.Success)?.data?.defaultAutoDeleteSeconds
            ?: globalAppSettings.value.defaultAutoDeleteSeconds
        return repository.createOrGetDirectChat(otherUserId, defaultTimer)
    }

    suspend fun createGroup(title: String, description: String, memberUids: List<String>): Result<String> {
        val defaultTimer = (privateSettings.value as? UiState.Success)?.data?.defaultAutoDeleteSeconds
            ?: globalAppSettings.value.defaultAutoDeleteSeconds
        return repository.createGroupChat(title, description, memberUids, defaultTimer)
    }

    suspend fun initiateCall(chat: ChatThread, callType: CallType): Result<String> {
        val profile = (currentUserProfile.value as? UiState.Success)?.data
        val qualityName = (privateSettings.value as? UiState.Success)?.data?.preferredCallQuality
            ?: CallQualityPreset.AUTO.name
        val quality = enumValues<CallQualityPreset>().firstOrNull { it.name == qualityName } ?: CallQualityPreset.AUTO
        val res = repository.startCall(
            chatId = chat.id,
            participantUids = chat.memberUids,
            callType = callType,
            groupCall = chat.memberUids.size > 2 || chat.chatType == "GROUP",
            callerProfile = profile,
            qualityPreset = quality
        )
        if (res.isFailure) {
            _actionMessage.value = res.exceptionOrNull()?.localizedMessage ?: "Unable to start call"
        }
        return res
    }

    suspend fun initiateDirectCall(contact: UserProfile, callType: CallType): Result<String> {
        val chatResult = openDirectChat(contact.userId)
        if (chatResult.isFailure) {
            _actionMessage.value = chatResult.exceptionOrNull()?.localizedMessage
            return Result.failure(chatResult.exceptionOrNull() ?: Exception("Chat error"))
        }
        val chatId = chatResult.getOrThrow()
        val profile = (currentUserProfile.value as? UiState.Success)?.data
        val qualityName = (privateSettings.value as? UiState.Success)?.data?.preferredCallQuality
            ?: CallQualityPreset.AUTO.name
        val quality = enumValues<CallQualityPreset>().firstOrNull { it.name == qualityName } ?: CallQualityPreset.AUTO
        val res = repository.startCall(
            chatId = chatId,
            participantUids = listOf(currentUserId, contact.userId),
            callType = callType,
            groupCall = false,
            callerProfile = profile,
            qualityPreset = quality
        )
        if (res.isFailure) {
            _actionMessage.value = res.exceptionOrNull()?.localizedMessage ?: "Unable to start call"
        }
        return res
    }

    fun rejectIncomingCall(callId: String) {
        viewModelScope.launch {
            repository.rejectOrEndCall(callId, CallStatus.REJECTED, 0)
        }
    }

    fun updateProfile(displayName: String, username: String, bio: String) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.updateProfile(displayName, username, bio)
            _isBusy.value = false
            _actionMessage.value = if (res.isSuccess) "Profile updated" else res.exceptionOrNull()?.localizedMessage ?: "Failed to update profile"
        }
    }

    fun uploadAvatar(uri: Uri) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.uploadAvatar(uri)
            _isBusy.value = false
            _actionMessage.value = if (res.isSuccess) {
                "Profile photo updated"
            } else {
                "Upload failed (verify Firebase Storage is enabled in Firebase Console): ${res.exceptionOrNull()?.localizedMessage ?: ""}"
            }
        }
    }

    fun updatePrivacy(
        showOnlineStatus: Boolean,
        showLastSeen: Boolean,
        readReceiptsEnabled: Boolean,
        discoverable: Boolean
    ) {
        viewModelScope.launch {
            val res = repository.updatePrivacySettings(showOnlineStatus, showLastSeen, readReceiptsEnabled, discoverable)
            _actionMessage.value = if (res.isSuccess) "Privacy settings saved" else res.exceptionOrNull()?.localizedMessage
        }
    }

    fun updateAppSettings(
        notificationsEnabled: Boolean,
        autoDownloadMedia: Boolean,
        darkMode: Boolean,
        defaultAutoDeleteSeconds: Int,
        preferredCallQuality: CallQualityPreset
    ) {
        viewModelScope.launch {
            val res = repository.updateAppSettings(
                notificationsEnabled, autoDownloadMedia, darkMode, defaultAutoDeleteSeconds, preferredCallQuality
            )
            _actionMessage.value = if (res.isSuccess) "App settings saved" else res.exceptionOrNull()?.localizedMessage
        }
    }

    fun toggleBlockUser(targetUid: String, block: Boolean) {
        viewModelScope.launch {
            val res = repository.toggleBlockUser(targetUid, block)
            _actionMessage.value = if (res.isSuccess) {
                if (block) "User blocked" else "User unblocked"
            } else {
                res.exceptionOrNull()?.localizedMessage
            }
        }
    }

    private fun <T> Flow<T>.toUiState(fallbackError: String): StateFlow<UiState<T>> {
        return map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w("MainVM", fallbackError, rootError)
                emit(UiState.Error(rootError.localizedMessage ?: fallbackError))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = UiState.Loading
            )
    }
}
