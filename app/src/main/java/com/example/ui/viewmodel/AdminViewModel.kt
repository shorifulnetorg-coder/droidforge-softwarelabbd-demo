package com.example.ui.viewmodel

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.firebase.NexoraRepository
import com.example.data.model.AdminRole
import com.example.data.model.AdminUser
import com.example.data.model.AuditLog
import com.example.data.model.CallRecording
import com.example.data.model.CallSession
import com.example.data.model.CallStatus
import com.example.data.model.ChatMessage
import com.example.data.model.ChatThread
import com.example.data.model.DeletionLog
import com.example.data.model.GlobalAppSettings
import com.example.data.model.LiveKitIntegrationConfig
import com.example.data.model.MediaMetadata
import com.example.data.model.MessageType
import com.example.data.model.SystemDiagnosticResult
import com.example.data.model.SystemPurgeSummary
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class AdminDateRange(val label: String, val windowMillis: Long?) {
    ALL("All Time", null),
    TODAY("24 Hours", 86_400_000L),
    LAST_7_DAYS("7 Days", 7 * 86_400_000L),
    LAST_30_DAYS("30 Days", 30 * 86_400_000L)
}

data class AdminDashboardStats(
    val totalUsers: Int = 0,
    val activeUsers: Int = 0,
    val onlineUsers: Int = 0,
    val totalChats: Int = 0,
    val totalMessages: Int = 0,
    val imagesAndVideosCount: Int = 0,
    val audioMessagesCount: Int = 0,
    val activeCalls: Int = 0,
    val completedCalls: Int = 0,
    val missedCalls: Int = 0,
    val recordedCalls: Int = 0,
    val storageUsageBytes: Long = 0L,
    val expiredMessagesCount: Int = 0,
    val contentRestrictedByRole: Boolean = false,
    val recordingsRestrictedByRole: Boolean = false
)

@Suppress("OPT_IN_USAGE")
class AdminViewModel(
    private val repository: NexoraRepository,
    val currentUserId: String
) : ViewModel() {

    private val _currentAdminRole = MutableStateFlow<AdminRole?>(null)
    val currentAdminRole: StateFlow<AdminRole?> = _currentAdminRole.asStateFlow()

    private val _selectedChatId = MutableStateFlow<String?>(null)
    val selectedChatId: StateFlow<String?> = _selectedChatId.asStateFlow()

    private val _adminBanner = MutableStateFlow<String?>(null)
    val adminBanner: StateFlow<String?> = _adminBanner.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _dateRange = MutableStateFlow(AdminDateRange.ALL)
    val dateRange: StateFlow<AdminDateRange> = _dateRange.asStateFlow()

    private val _activePlaybackUrl = MutableStateFlow<String?>(null)
    val activePlaybackUrl: StateFlow<String?> = _activePlaybackUrl.asStateFlow()

    private val _activePlaybackTitle = MutableStateFlow<String?>(null)
    val activePlaybackTitle: StateFlow<String?> = _activePlaybackTitle.asStateFlow()

    private val tickerFlow = flow {
        while (true) {
            emit(System.currentTimeMillis())
            delay(1000L)
        }
    }

    private val _systemDiagnostics = MutableStateFlow<SystemDiagnosticResult?>(null)
    val systemDiagnostics: StateFlow<SystemDiagnosticResult?> = _systemDiagnostics.asStateFlow()

    private val _setupOperationInProgress = MutableStateFlow(false)
    val setupOperationInProgress: StateFlow<Boolean> = _setupOperationInProgress.asStateFlow()

    private val _lastPurgeSummary = MutableStateFlow<SystemPurgeSummary?>(null)
    val lastPurgeSummary: StateFlow<SystemPurgeSummary?> = _lastPurgeSummary.asStateFlow()

    init {
        viewModelScope.launch {
            _currentAdminRole.value = repository.resolveMyAdminRole()
        }
    }

    val globalAppSettings: StateFlow<GlobalAppSettings> =
        repository.observeGlobalAppSettings()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), GlobalAppSettings())

    val liveKitConfig: StateFlow<LiveKitIntegrationConfig> =
        _currentAdminRole.flatMapLatest { role ->
            if (role?.canManageSettings == true) {
                repository.observeLiveKitConfigAdmin(currentUserId)
            } else {
                flowOf(LiveKitIntegrationConfig())
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), LiveKitIntegrationConfig())

    val allUsers: StateFlow<UiState<List<UserProfile>>> =
        _currentAdminRole.flatMapLatest { role ->
            if (role == null) flowOf(UiState.Loading)
            else repository.observeAllUsersAdmin(currentUserId).toUiState("Failed to load users")
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val allChats: StateFlow<UiState<List<ChatThread>>> =
        _currentAdminRole.flatMapLatest { role ->
            if (role == null) flowOf(UiState.Loading)
            else repository.observeAllChatsAdmin(currentUserId).toUiState("Failed to load chats")
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val allCalls: StateFlow<UiState<List<CallSession>>> =
        _currentAdminRole.flatMapLatest { role ->
            if (role == null) flowOf(UiState.Loading)
            else repository.observeAllCallsAdmin(currentUserId).toUiState("Failed to load calls")
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val adminsList: StateFlow<UiState<List<AdminUser>>> =
        _currentAdminRole.flatMapLatest { role ->
            if (role == null) flowOf(UiState.Loading)
            else repository.observeAdminsList(currentUserId).toUiState("Failed to load admin roles")
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val auditLogs: StateFlow<UiState<List<AuditLog>>> =
        _currentAdminRole.flatMapLatest { role ->
            if (role == null) flowOf(UiState.Loading)
            else repository.observeAuditLogsAdmin(currentUserId).toUiState("Failed to load audit logs")
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val deletionLogs: StateFlow<UiState<List<DeletionLog>>> =
        _currentAdminRole.flatMapLatest { role ->
            if (role == null) flowOf(UiState.Loading)
            else repository.observeDeletionLogsAdmin(currentUserId).toUiState("Failed to load deletion logs")
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    // Content streams strictly gated on role.canAccessChatContent so SUPPORT never gets PERMISSION_DENIED
    private val rawAllMessages: Flow<List<ChatMessage>> =
        _currentAdminRole.flatMapLatest { role ->
            if (role?.canAccessChatContent == true) {
                repository.observeAllMessagesAdmin(currentUserId).catch { emit(emptyList()) }
            } else {
                flowOf(emptyList())
            }
        }

    val allMessages: StateFlow<UiState<List<ChatMessage>>> =
        _currentAdminRole.flatMapLatest { role ->
            if (role == null) flowOf(UiState.Loading)
            else if (!role.canAccessChatContent) flowOf(UiState.Success(emptyList()))
            else combine(rawAllMessages, tickerFlow) { msgs, nowMillis ->
                msgs.filter { !it.isExpiredAt(nowMillis) }
            }.toUiState("Failed to load messages")
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    private val rawAllMedia: Flow<List<MediaMetadata>> =
        _currentAdminRole.flatMapLatest { role ->
            if (role?.canAccessChatContent == true) {
                repository.observeAllMediaAdmin(currentUserId).catch { emit(emptyList()) }
            } else {
                flowOf(emptyList())
            }
        }

    val allMedia: StateFlow<UiState<List<MediaMetadata>>> =
        _currentAdminRole.flatMapLatest { role ->
            if (role == null) flowOf(UiState.Loading)
            else if (!role.canAccessChatContent) flowOf(UiState.Success(emptyList()))
            else combine(rawAllMedia, tickerFlow) { items, nowMillis ->
                items.filter { !it.isExpiredAt(nowMillis) }
            }.toUiState("Failed to load media metadata")
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    // Recordings stream strictly gated on role.canAccessRecordings (MODERATOR & SUPPORT do not query it)
    val callRecordings: StateFlow<UiState<List<CallRecording>>> =
        _currentAdminRole.flatMapLatest { role ->
            if (role == null) flowOf(UiState.Loading)
            else if (!role.canAccessRecordings) flowOf(UiState.Success(emptyList()))
            else repository.observeCallRecordingsAdmin(currentUserId).toUiState("Failed to load recordings")
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val selectedChatMessages: StateFlow<UiState<List<ChatMessage>>> =
        combine(_selectedChatId, _currentAdminRole) { cid, role -> cid to role }
            .flatMapLatest { (chatId, role) ->
                if (chatId.isNullOrBlank() || role?.canAccessChatContent != true) {
                    flowOf(UiState.Success(emptyList()))
                } else {
                    combine(
                        repository.observeMessagesForChatAdmin(chatId, currentUserId),
                        tickerFlow
                    ) { msgs, nowMillis ->
                        msgs.filter { !it.isExpiredAt(nowMillis) }
                    }.toUiState("Failed to load chat messages")
                }
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val dashboardStats: StateFlow<AdminDashboardStats> = combine(
        _currentAdminRole,
        allUsers,
        allChats,
        rawAllMessages,
        rawAllMedia,
        allCalls,
        callRecordings,
        deletionLogs,
        _searchQuery,
        _dateRange
    ) { values ->
        val role = values[0] as AdminRole?
        val users = (values[1] as? UiState.Success<List<UserProfile>>)?.data.orEmpty()
        val chats = (values[2] as? UiState.Success<List<ChatThread>>)?.data.orEmpty()
        val rawMsgs = values[3] as List<ChatMessage>
        val rawMedia = values[4] as List<MediaMetadata>
        val calls = (values[5] as? UiState.Success<List<CallSession>>)?.data.orEmpty()
        val recordings = (values[6] as? UiState.Success<List<CallRecording>>)?.data.orEmpty()
        val delLogs = (values[7] as? UiState.Success<List<DeletionLog>>)?.data.orEmpty()
        val query = (values[8] as String).trim()
        val range = values[9] as AdminDateRange

        val now = System.currentTimeMillis()
        fun inRange(ts: Timestamp?): Boolean {
            val win = range.windowMillis ?: return true
            val t = ts?.toDate()?.time ?: return false
            return (now - t) <= win
        }

        val filteredUsers = users.filter {
            (query.isBlank() || it.displayName.contains(query, true) || it.username.contains(query, true))
        }
        val filteredChats = chats.filter {
            inRange(it.lastMessageAt ?: it.createdAt) &&
                (query.isBlank() || it.title.contains(query, true) || it.lastMessageText.contains(query, true))
        }
        val activeMsgs = rawMsgs.filter {
            !it.isExpiredAt(now) && inRange(it.createdAt) &&
                (query.isBlank() || it.text.contains(query, true) || it.senderName.contains(query, true) || it.mediaName.contains(query, true))
        }
        val expiredInFlight = rawMsgs.count { it.isExpiredAt(now) }
        val activeMedia = rawMedia.filter {
            !it.isExpiredAt(now) && inRange(it.createdAt) &&
                (query.isBlank() || it.fileName.contains(query, true) || it.senderName.contains(query, true))
        }
        val filteredCalls = calls.filter {
            inRange(it.createdAt) &&
                (query.isBlank() || it.callerName.contains(query, true) || it.roomName.contains(query, true))
        }
        val activeRecs = recordings.filter {
            it.status == "ACTIVE" && inRange(it.createdAt) &&
                (query.isBlank() || it.callId.contains(query, true) || it.roomName.contains(query, true))
        }
        val filteredDelLogs = delLogs.filter { inRange(it.deletedAt) }

        val imgVidCount = activeMsgs.count {
            it.resolvedType() == MessageType.IMAGE || it.resolvedType() == MessageType.VIDEO
        }.coerceAtLeast(
            activeMedia.count {
                it.resolvedMediaType() == MessageType.IMAGE || it.resolvedMediaType() == MessageType.VIDEO
            }
        )
        val audioCount = activeMsgs.count {
            it.resolvedType() == MessageType.AUDIO || it.resolvedType() == MessageType.VOICE
        }.coerceAtLeast(
            activeMedia.count {
                it.resolvedMediaType() == MessageType.AUDIO || it.resolvedMediaType() == MessageType.VOICE
            }
        )

        AdminDashboardStats(
            totalUsers = filteredUsers.size,
            activeUsers = filteredUsers.count { !it.suspended },
            onlineUsers = filteredUsers.count { it.online && !it.suspended },
            totalChats = filteredChats.size,
            totalMessages = activeMsgs.size,
            imagesAndVideosCount = imgVidCount,
            audioMessagesCount = audioCount,
            activeCalls = filteredCalls.count {
                it.resolvedStatus() == CallStatus.ACTIVE || it.resolvedStatus() == CallStatus.RINGING
            },
            completedCalls = filteredCalls.count { it.resolvedStatus() == CallStatus.ENDED },
            missedCalls = filteredCalls.count {
                it.resolvedStatus() == CallStatus.MISSED || it.resolvedStatus() == CallStatus.REJECTED
            },
            recordedCalls = activeRecs.size,
            storageUsageBytes = activeMedia.sumOf { it.sizeBytes.toLong().coerceAtLeast(0L) },
            expiredMessagesCount = filteredDelLogs.size + expiredInFlight,
            contentRestrictedByRole = role?.canAccessChatContent != true,
            recordingsRestrictedByRole = role?.canAccessRecordings != true
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), AdminDashboardStats())

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun setDateRange(range: AdminDateRange) {
        _dateRange.value = range
    }

    fun clearBanner() {
        _adminBanner.value = null
    }

    fun closePlayback() {
        _activePlaybackUrl.value = null
        _activePlaybackTitle.value = null
    }

    fun selectChat(chatId: String) {
        _selectedChatId.value = chatId
        val role = _currentAdminRole.value ?: return
        viewModelScope.launch {
            val res = repository.verifyChatAccessViaBackend(chatId, role)
            if (res.isFailure) {
                _adminBanner.value = res.exceptionOrNull()?.localizedMessage ?: "Unauthorized chat content access"
            }
        }
    }

    fun moderateUser(user: UserProfile, suspend: Boolean, reason: String) {
        val role = _currentAdminRole.value ?: return
        viewModelScope.launch {
            val res = repository.adminModerateUser(user.userId, suspend, reason, role)
            _adminBanner.value = if (res.isSuccess) {
                if (suspend) "Suspended ${user.displayName}" else "Activated ${user.displayName}"
            } else {
                res.exceptionOrNull()?.localizedMessage ?: "Moderation failed"
            }
        }
    }

    fun setChatAutoDeleteTimer(chatId: String, seconds: Int) {
        val role = _currentAdminRole.value ?: return
        viewModelScope.launch {
            val res = repository.setChatAutoDeleteTimer(chatId, seconds)
            if (res.isSuccess) {
                repository.recordAuditLog(role, "SET_CHAT_AUTO_DELETE", "CHAT", chatId, "Set timer to ${seconds}s")
            }
            _adminBanner.value = if (res.isSuccess) "Auto-delete timer updated" else res.exceptionOrNull()?.localizedMessage
        }
    }

    fun deleteMessage(chatId: String, message: ChatMessage) {
        val role = _currentAdminRole.value ?: return
        viewModelScope.launch {
            val res = repository.deleteMessageForEveryone(chatId, message.id, message.storagePath.takeIf { it.isNotBlank() })
            if (res.isSuccess) {
                repository.recordAuditLog(role, "DELETE_MESSAGE", "MESSAGE", message.id, "Admin removed message from $chatId")
            }
            _adminBanner.value = if (res.isSuccess) "Message removed from user & admin views" else res.exceptionOrNull()?.localizedMessage
        }
    }

    fun deleteMedia(media: MediaMetadata) {
        val role = _currentAdminRole.value ?: return
        viewModelScope.launch {
            val res = repository.adminDeleteMedia(media, role)
            _adminBanner.value = if (res.isSuccess) "Media removed from Firestore & Storage" else res.exceptionOrNull()?.localizedMessage
        }
    }

    fun playRecording(recording: CallRecording) {
        val role = _currentAdminRole.value ?: return
        viewModelScope.launch {
            val res = repository.getRecordingAuthorizedAccessUrl(recording, "PLAYBACK", role)
            if (res.isSuccess) {
                _activePlaybackUrl.value = res.getOrThrow()
                _activePlaybackTitle.value = "${recording.callType} Call • ${recording.callId.take(10)}"
            } else {
                _adminBanner.value = res.exceptionOrNull()?.localizedMessage ?: "Recording playback unavailable"
            }
        }
    }

    fun requestRecordingDownload(recording: CallRecording, onAuthorizedUrl: (String, CallRecording) -> Unit) {
        val role = _currentAdminRole.value ?: return
        viewModelScope.launch {
            val res = repository.getRecordingAuthorizedAccessUrl(recording, "DOWNLOAD", role)
            if (res.isSuccess) {
                onAuthorizedUrl(res.getOrThrow(), recording)
                _adminBanner.value = "Authorized download started and logged in audit trail"
            } else {
                _adminBanner.value = res.exceptionOrNull()?.localizedMessage ?: "Recording download denied"
            }
        }
    }

    fun updateRetentionDays(recordingId: String, days: Int) {
        val role = _currentAdminRole.value ?: return
        viewModelScope.launch {
            val res = repository.updateRecordingRetentionAdmin(recordingId, days, role)
            _adminBanner.value = if (res.isSuccess) "Recording retention set to $days days" else res.exceptionOrNull()?.localizedMessage
        }
    }

    fun deleteRecording(recording: CallRecording) {
        val role = _currentAdminRole.value ?: return
        viewModelScope.launch {
            val res = repository.deleteRecordingAdmin(recording, role)
            _adminBanner.value = if (res.isSuccess) "Recording deleted per retention policy" else res.exceptionOrNull()?.localizedMessage
        }
    }

    fun saveGlobalSettings(settings: GlobalAppSettings, reason: String = "Updated global policy") {
        val role = _currentAdminRole.value ?: return
        viewModelScope.launch {
            val res = repository.adminUpdateGlobalSettings(settings, role, reason)
            _adminBanner.value = if (res.isSuccess) "Global settings saved & synced" else res.exceptionOrNull()?.localizedMessage
        }
    }

    fun assignAdminRole(
        targetUid: String,
        targetEmail: String,
        targetDisplayName: String,
        role: AdminRole,
        active: Boolean,
        reason: String
    ) {
        val callerRole = _currentAdminRole.value ?: return
        viewModelScope.launch {
            val res = repository.adminAssignRole(targetUid, targetEmail, targetDisplayName, role, active, callerRole, reason)
            _adminBanner.value = if (res.isSuccess) "Updated role ${role.label} for $targetDisplayName" else res.exceptionOrNull()?.localizedMessage
        }
    }

    fun saveLiveKitConfig(config: LiveKitIntegrationConfig) {
        val role = _currentAdminRole.value ?: return
        viewModelScope.launch {
            _setupOperationInProgress.value = true
            val res = repository.saveLiveKitConfigAdmin(config, role)
            _setupOperationInProgress.value = false
            if (res.isSuccess) {
                val complete = res.getOrDefault(false)
                _adminBanner.value = if (complete) {
                    "LiveKit settings saved & synced to Firebase Admin Integrations."
                } else {
                    "LiveKit draft updated (fill URL, API Key & API Secret to enable calling transport)."
                }
                testLiveKitSetup(silentBanner = true)
            } else {
                _adminBanner.value = res.exceptionOrNull()?.localizedMessage ?: "Failed to save LiveKit configuration"
            }
        }
    }

    fun testLiveKitSetup(silentBanner: Boolean = false) {
        val role = _currentAdminRole.value ?: return
        viewModelScope.launch {
            _setupOperationInProgress.value = true
            val res = repository.testLiveKitSystemDiagnostics(role)
            _setupOperationInProgress.value = false
            if (res.isSuccess) {
                val diag = res.getOrThrow()
                _systemDiagnostics.value = diag
                if (!silentBanner) {
                    _adminBanner.value = diag.statusSummary
                }
            } else if (!silentBanner) {
                _adminBanner.value = res.exceptionOrNull()?.localizedMessage ?: "Diagnostics failed"
            }
        }
    }

    fun purgeSystemCacheAndHistory(
        context: Context,
        purgeMessages: Boolean = true,
        purgeChats: Boolean = true,
        purgeCalls: Boolean = true,
        purgeMedia: Boolean = true,
        purgeRecordings: Boolean = true,
        clearLocalCache: Boolean = true
    ) {
        val role = _currentAdminRole.value ?: return
        viewModelScope.launch {
            _setupOperationInProgress.value = true
            val res = repository.purgeSystemCacheAndHistoryAdmin(
                context = context.applicationContext,
                adminRole = role,
                purgeMessages = purgeMessages,
                purgeChats = purgeChats,
                purgeCalls = purgeCalls,
                purgeMedia = purgeMedia,
                purgeRecordings = purgeRecordings,
                clearLocalCache = clearLocalCache
            )
            _setupOperationInProgress.value = false
            if (res.isSuccess) {
                val summary = res.getOrThrow()
                _lastPurgeSummary.value = summary
                _adminBanner.value = "Purged ${summary.deletedMessages} msgs, ${summary.deletedChats} chats, ${summary.deletedCalls} calls, ${summary.deletedMedia} media & cache."
            } else {
                _adminBanner.value = res.exceptionOrNull()?.localizedMessage ?: "Cache & data purge failed"
            }
        }
    }

    private fun <T> Flow<T>.toUiState(fallbackError: String): Flow<UiState<T>> {
        return map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w("AdminVM", fallbackError, rootError)
                emit(UiState.Error(rootError.localizedMessage ?: fallbackError))
            }
    }
}
