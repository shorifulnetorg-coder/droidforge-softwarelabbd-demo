package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class ChatType { DIRECT, GROUP }

enum class MessageType {
    TEXT, EMOJI, STICKER, IMAGE, VIDEO, AUDIO, VOICE, DOCUMENT, SYSTEM
}

enum class CallType { AUDIO, VIDEO }

enum class CallStatus { RINGING, ACTIVE, ENDED, REJECTED, MISSED }

enum class CallQualityPreset(val label: String, val resolutionTag: String) {
    AUTO("Adaptive Auto", "Auto"),
    HD_720P("HD 720p", "720p"),
    FHD_1080P("Full HD 1080p", "1080p"),
    UHD_4K("Ultra HD 4K", "4K")
}

enum class RecordingStatus { NONE, PENDING_CONSENT, RECORDING, STOPPED }

enum class ConsentDecision { PENDING, GRANTED, DECLINED, WITHDRAWN }

enum class AdminRole(val label: String, val summary: String) {
    SUPER_ADMIN("Super Admin", "Full system access, role governance, settings, content & recordings"),
    ADMIN("Admin", "Operations, settings, moderation, content & recordings"),
    MODERATOR("Moderator", "User suspension, group & chat moderation (no recordings/roles)"),
    SUPPORT("Support", "Dashboard, user profiles, call history & audit logs (no private content)"),
    CONTENT_REVIEWER("Content Reviewer", "Review messages, media & call recordings (no roles/settings)");

    val canManageRoles: Boolean get() = this == SUPER_ADMIN || this == ADMIN
    val canManageSettings: Boolean get() = this == SUPER_ADMIN || this == ADMIN
    val canModerateUsers: Boolean get() = this == SUPER_ADMIN || this == ADMIN || this == MODERATOR
    val canAccessChatContent: Boolean get() = this == SUPER_ADMIN || this == ADMIN || this == MODERATOR || this == CONTENT_REVIEWER
    val canAccessRecordings: Boolean get() = this == SUPER_ADMIN || this == ADMIN || this == CONTENT_REVIEWER

    companion object {
        fun fromString(raw: String?): AdminRole? =
            enumValues<AdminRole>().firstOrNull { it.name == raw }
    }
}

enum class AutoDeletePreset(val label: String, val seconds: Int) {
    OFF("Off", 0),
    SEC_30("30 Seconds", 30),
    MIN_1("1 Minute", 60),
    MIN_5("5 Minutes", 300),
    HOUR_1("1 Hour", 3600),
    HOUR_24("24 Hours", 86400),
    DAYS_7("7 Days", 604800),
    DAYS_30("30 Days", 2592000),
    CUSTOM("Custom Timer", -1);

    companion object {
        fun formatSeconds(seconds: Int): String = when {
            seconds <= 0 -> "Off"
            seconds < 60 -> "${seconds}s"
            seconds < 3600 -> "${seconds / 60}m"
            seconds < 86400 -> "${seconds / 3600}h"
            else -> "${seconds / 86400}d"
        }
    }
}

@Keep
@IgnoreExtraProperties
data class AdminUser(
    @DocumentId val id: String = "",
    val uid: String = "",
    val email: String = "",
    val displayName: String = "",
    val role: String = AdminRole.SUPPORT.name,
    val active: Boolean = true,
    val assignedBy: String = "",
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
) {
    fun resolvedRole(): AdminRole = AdminRole.fromString(role) ?: AdminRole.SUPPORT
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val username: String = "",
    val bio: String = "",
    val avatarUrl: String = "",
    val online: Boolean = false,
    val discoverable: Boolean = true,
    val showOnlineStatus: Boolean = true,
    val showLastSeen: Boolean = true,
    val readReceiptsEnabled: Boolean = true,
    val suspended: Boolean = false,
    val suspendedReason: String = "",
    val lastSeenAt: Timestamp? = null,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class UserPrivateSettings(
    @DocumentId val id: String = "",
    val userId: String = "",
    val email: String = "",
    val fcmToken: String = "",
    val blockedUids: List<String> = emptyList(),
    val defaultAutoDeleteSeconds: Int = 0,
    val preferredCallQuality: String = CallQualityPreset.AUTO.name,
    val notificationsEnabled: Boolean = true,
    val autoDownloadMedia: Boolean = true,
    val darkMode: Boolean = false,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ChatThread(
    @DocumentId val id: String = "",
    val chatType: String = ChatType.DIRECT.name,
    val title: String = "",
    val description: String = "",
    val avatarUrl: String = "",
    val createdBy: String = "",
    val memberUids: List<String> = emptyList(),
    val adminUids: List<String> = emptyList(),
    val typingUids: List<String> = emptyList(),
    val autoDeleteSeconds: Int = 0,
    val lastMessageText: String = "",
    val lastMessageType: String = "",
    val lastMessageSenderId: String = "",
    val lastMessageAt: Timestamp? = null,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
) {
    fun resolvedType(): ChatType =
        if (chatType == ChatType.GROUP.name) ChatType.GROUP else ChatType.DIRECT
}

@Keep
@IgnoreExtraProperties
data class ChatMessage(
    @DocumentId val id: String = "",
    val chatId: String = "",
    val senderId: String = "",
    val senderName: String = "",
    val senderAvatar: String = "",
    val memberUids: List<String> = emptyList(),
    val messageType: String = MessageType.TEXT.name,
    val text: String = "",
    val mediaUrl: String = "",
    val mediaName: String = "",
    val mediaMimeType: String = "",
    val mediaSizeBytes: Int = 0,
    val mediaDurationMs: Int = 0,
    val storagePath: String = "",
    val replyToMessageId: String = "",
    val replyToPreview: String = "",
    val replyToSenderName: String = "",
    val forwardedFrom: String = "",
    val reactions: Map<String, String> = emptyMap(),
    val deliveredTo: List<String> = emptyList(),
    val readBy: List<String> = emptyList(),
    val deletedForEveryone: Boolean = false,
    val autoDeleteSeconds: Int = 0,
    val expiresAt: Timestamp? = null,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
) {
    fun resolvedType(): MessageType =
        enumValues<MessageType>().firstOrNull { it.name == messageType } ?: MessageType.TEXT

    fun isExpiredAt(nowMillis: Long): Boolean {
        val exp = expiresAt ?: return false
        return exp.toDate().time <= nowMillis
    }
}

@Keep
@IgnoreExtraProperties
data class MediaMetadata(
    @DocumentId val id: String = "",
    val chatId: String = "",
    val messageId: String = "",
    val senderId: String = "",
    val senderName: String = "",
    val memberUids: List<String> = emptyList(),
    val mediaType: String = MessageType.IMAGE.name,
    val fileName: String = "",
    val mimeType: String = "",
    val sizeBytes: Int = 0,
    val durationMs: Int = 0,
    val storagePath: String = "",
    val downloadUrl: String = "",
    val expiresAt: Timestamp? = null,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
) {
    fun resolvedMediaType(): MessageType =
        enumValues<MessageType>().firstOrNull { it.name == mediaType } ?: MessageType.DOCUMENT

    fun isExpiredAt(nowMillis: Long): Boolean {
        val exp = expiresAt ?: return false
        return exp.toDate().time <= nowMillis
    }
}

@Keep
@IgnoreExtraProperties
data class CallSession(
    @DocumentId val id: String = "",
    val chatId: String = "",
    val callType: String = CallType.AUDIO.name,
    val groupCall: Boolean = false,
    val roomName: String = "",
    val callerId: String = "",
    val callerName: String = "",
    val callerAvatar: String = "",
    val participantUids: List<String> = emptyList(),
    val joinedUids: List<String> = emptyList(),
    val status: String = CallStatus.RINGING.name,
    val qualityPreset: String = CallQualityPreset.AUTO.name,
    val recordingRequestedBy: String = "",
    val recordingConsent: Map<String, String> = emptyMap(),
    val recordingStatus: String = RecordingStatus.NONE.name,
    val egressId: String = "",
    val durationSeconds: Int = 0,
    val startedAt: Timestamp? = null,
    val endedAt: Timestamp? = null,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
) {
    fun resolvedCallType(): CallType =
        enumValues<CallType>().firstOrNull { it.name == callType } ?: CallType.AUDIO

    fun resolvedStatus(): CallStatus =
        enumValues<CallStatus>().firstOrNull { it.name == status } ?: CallStatus.RINGING

    fun resolvedQuality(): CallQualityPreset =
        enumValues<CallQualityPreset>().firstOrNull { it.name == qualityPreset } ?: CallQualityPreset.AUTO

    fun resolvedRecordingStatus(): RecordingStatus =
        enumValues<RecordingStatus>().firstOrNull { it.name == recordingStatus } ?: RecordingStatus.NONE
}

enum class MediaEngineType { NONE, LIVEKIT_SFU, DIRECT_WEBRTC }

@Keep
@IgnoreExtraProperties
data class CallSignal(
    @DocumentId val id: String = "",
    val callId: String = "",
    val senderId: String = "",
    val targetId: String = "",
    val participantUids: List<String> = emptyList(),
    val signalType: String = "ICE",
    val sdp: String = "",
    val candidate: String = "",
    val sdpMid: String = "",
    val sdpMLineIndex: Int = 0,
    val epoch: Int = 0,
    val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CallRecording(
    @DocumentId val id: String = "",
    val callId: String = "",
    val callType: String = CallType.AUDIO.name,
    val roomName: String = "",
    val participantUids: List<String> = emptyList(),
    val consentedUids: List<String> = emptyList(),
    val storagePath: String = "",
    val playbackUrl: String = "",
    val durationSeconds: Int = 0,
    val retentionDays: Int = 30,
    val expiresAt: Timestamp? = null,
    val status: String = "ACTIVE",
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
) {
    fun resolvedCallType(): CallType =
        enumValues<CallType>().firstOrNull { it.name == callType } ?: CallType.AUDIO
}

@Keep
@IgnoreExtraProperties
data class GlobalAppSettings(
    @DocumentId val id: String = "global",
    val registrationEnabled: Boolean = true,
    val messagingEnabled: Boolean = true,
    val audioCallingEnabled: Boolean = true,
    val videoCallingEnabled: Boolean = true,
    val groupCallingEnabled: Boolean = true,
    val maxUploadSizeMb: Int = 50,
    val allowedFileTypes: List<String> = listOf("image", "video", "audio", "pdf", "document"),
    val defaultAutoDeleteSeconds: Int = 0,
    val recordingEnabled: Boolean = true,
    val recordingRetentionDays: Int = 30,
    val storageLimitGb: Int = 50,
    val unlimitedStorage: Boolean = true,
    val livekitConfigured: Boolean = false,
    val livekitPublicWsUrl: String = "",
    val turnServerUrl: String = "",
    val turnUsername: String = "",
    val turnCredential: String = "",
    val maintenanceMode: Boolean = false,
    val updatedBy: String = "",
    val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class LiveKitIntegrationConfig(
    @DocumentId val id: String = "livekit",
    val integrationType: String = "LIVEKIT",
    val livekitUrl: String = "",
    val livekitApiKey: String = "",
    val livekitApiSecret: String = "",
    val livekitEnabled: Boolean = true,
    val functionsRegion: String = "us-central1",
    val updatedBy: String = "",
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
) {
    val isComplete: Boolean
        get() = livekitEnabled && livekitUrl.isNotBlank() && livekitApiKey.isNotBlank() && livekitApiSecret.isNotBlank()
}

data class SystemPurgeSummary(
    val deletedMessages: Int = 0,
    val deletedChats: Int = 0,
    val deletedCalls: Int = 0,
    val deletedMedia: Int = 0,
    val deletedRecordings: Int = 0,
    val clearedCacheBytes: Long = 0L,
    val viaBackendFunction: Boolean = false
)

data class SystemDiagnosticResult(
    val functionsDeployed: Boolean = false,
    val livekitConfiguredInAdmin: Boolean = false,
    val tokenTestPassed: Boolean = false,
    val resolvedWsUrl: String = "",
    val statusSummary: String = ""
)

@Keep
@IgnoreExtraProperties
data class AuditLog(
    @DocumentId val id: String = "",
    val adminUid: String = "",
    val adminEmail: String = "",
    val adminRole: String = "",
    val action: String = "",
    val targetType: String = "",
    val targetId: String = "",
    val reason: String = "",
    val result: String = "SUCCESS",
    val details: String = "",
    val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class DeletionLog(
    @DocumentId val id: String = "",
    val itemType: String = "MESSAGE",
    val itemId: String = "",
    val chatId: String = "",
    val hadStorageObject: Boolean = false,
    val expiredAt: Timestamp? = null,
    val deletedAt: Timestamp? = null
)
