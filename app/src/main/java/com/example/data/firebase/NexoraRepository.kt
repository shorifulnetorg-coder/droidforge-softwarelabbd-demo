package com.example.data.firebase

import android.content.Context
import android.net.Uri
import android.util.Log
import com.example.BuildConfig
import com.example.R
import com.example.data.model.AdminRole
import com.example.data.model.AdminUser
import com.example.data.model.AuditLog
import com.example.data.model.CallQualityPreset
import com.example.data.model.CallRecording
import com.example.data.model.CallSession
import com.example.data.model.CallSignal
import com.example.data.model.CallStatus
import com.example.data.model.CallType
import com.example.data.model.ChatMessage
import com.example.data.model.ChatThread
import com.example.data.model.ChatType
import com.example.data.model.ConsentDecision
import com.example.data.model.DeletionLog
import com.example.data.model.GlobalAppSettings
import com.example.data.model.LiveKitIntegrationConfig
import com.example.data.model.MediaMetadata
import com.example.data.model.MessageType
import com.example.data.model.RecordingStatus
import com.example.data.model.SystemDiagnosticResult
import com.example.data.model.SystemPurgeSummary
import com.example.data.model.UserPrivateSettings
import com.example.data.model.UserProfile
import coil.Coil
import coil.annotation.ExperimentalCoilApi
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import com.google.firebase.functions.FirebaseFunctions
import com.google.firebase.functions.FirebaseFunctionsException
import com.google.firebase.storage.FirebaseStorage
import com.google.firebase.storage.storageMetadata
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.io.File
import java.util.Date
import java.util.UUID

data class LiveKitTokenResult(
    val token: String,
    val wsUrl: String,
    val roomName: String
)

class NexoraRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
    private val storage: FirebaseStorage = FirebaseStorage.getInstance(),
    private val functions: FirebaseFunctions = FirebaseFunctions.getInstance(BuildConfig.FUNCTIONS_REGION),
    private val rtdb: FirebaseDatabase? = runCatching { FirebaseDatabase.getInstance() }.getOrNull()
) {
    constructor(context: Context) : this(
        db = FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Nexora Connect.")
    }

    private fun isFunctionNotDeployed(error: Throwable): Boolean {
        val fnErr = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFunctionsException>()
            .firstOrNull() ?: return false
        return fnErr.code == FirebaseFunctionsException.Code.NOT_FOUND ||
            fnErr.code == FirebaseFunctionsException.Code.UNAVAILABLE ||
            fnErr.code == FirebaseFunctionsException.Code.UNIMPLEMENTED
    }

    // --- GLOBAL APP SETTINGS ---

    fun observeGlobalAppSettings(): Flow<GlobalAppSettings> = flow {
        emitAll(
            db.collection("app_settings").document("global")
                .snapshots()
                .map { snap ->
                    snap.toObject(GlobalAppSettings::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        ?: GlobalAppSettings()
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    Log.w("NexoraRepo", "Using default app settings: ${error.message}")
                    emit(GlobalAppSettings())
                }
        )
    }

    suspend fun fetchGlobalAppSettingsOnce(): GlobalAppSettings {
        return try {
            db.collection("app_settings").document("global").get().await()
                .toObject(GlobalAppSettings::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: GlobalAppSettings()
        } catch (_: Exception) {
            GlobalAppSettings()
        }
    }

    // --- USER PROFILE & PRIVATE SETTINGS ---

    suspend fun ensureUserBootstrapped(): Result<Unit> {
        val user = auth.currentUser ?: return Result.failure(IllegalStateException("Not authenticated"))
        val uid = user.uid
        return try {
            val userRef = db.collection("users").document(uid)
            val snap = userRef.get().await()
            val displayName = (user.displayName?.ifBlank { null }
                ?: user.email?.substringBefore("@")?.ifBlank { null }
                ?: "Nexora User").take(60)
            val rawUsername = (user.email?.substringBefore("@") ?: "user_${uid.take(6)}")
                .lowercase()
                .replace(Regex("[^a-z0-9_\\-]"), "_")
                .take(36)
                .ifBlank { "user_${uid.take(6)}" }
            val photo = user.photoUrl?.toString()?.take(1000)

            if (!snap.exists()) {
                val settings = fetchGlobalAppSettingsOnce()
                if (!settings.registrationEnabled && !(user.isEmailVerified && user.email == "shoriful.k.c@gmail.com")) {
                    return Result.failure(IllegalStateException("New user registration is currently disabled by Administrator."))
                }
                val payload = mapOf(
                    "userId" to uid,
                    "displayName" to displayName,
                    "username" to rawUsername,
                    "bio" to "Hey there! I am using Nexora Connect.",
                    "avatarUrl" to photo,
                    "online" to true,
                    "discoverable" to true,
                    "showOnlineStatus" to true,
                    "showLastSeen" to true,
                    "readReceiptsEnabled" to true,
                    "suspended" to false,
                    "lastSeenAt" to FieldValue.serverTimestamp(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                userRef.set(payload).await()
            } else {
                userRef.update(
                    mapOf(
                        "online" to true,
                        "lastSeenAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            val privateRef = userRef.collection("private").document("config")
            val privateSnap = privateRef.get().await()
            if (!privateSnap.exists()) {
                val settings = fetchGlobalAppSettingsOnce()
                val privatePayload = mapOf(
                    "userId" to uid,
                    "email" to user.email?.take(200),
                    "blockedUids" to emptyList<String>(),
                    "defaultAutoDeleteSeconds" to settings.defaultAutoDeleteSeconds.coerceIn(0, 31536000),
                    "preferredCallQuality" to CallQualityPreset.AUTO.name,
                    "notificationsEnabled" to true,
                    "autoDownloadMedia" to true,
                    "darkMode" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                privateRef.set(privatePayload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "users/$uid")
            Result.failure(e)
        }
    }

    fun observeCurrentUserProfile(uid: String): Flow<UserProfile?> = flow {
        val path = "users/$uid"
        emitAll(
            db.collection("users").document(uid)
                .snapshots()
                .map { it.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    handleFlowError(error, OperationType.GET, path, uid)
                    throw error
                }
        )
    }

    fun observePrivateSettings(uid: String): Flow<UserPrivateSettings?> = flow {
        val path = "users/$uid/private/config"
        emitAll(
            db.collection("users").document(uid).collection("private").document("config")
                .snapshots()
                .map { it.toObject(UserPrivateSettings::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    handleFlowError(error, OperationType.GET, path, uid)
                    throw error
                }
        )
    }

    fun observeDiscoverableUsers(uid: String): Flow<List<UserProfile>> = flow {
        val path = "users"
        emitAll(
            db.collection("users")
                .whereEqualTo("discoverable", true)
                .snapshots()
                .map { snap ->
                    snap.toObjects(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .filter { !it.suspended }
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    suspend fun updateProfile(displayName: String, username: String, bio: String, avatarUrl: String? = null): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not authenticated"))
        return try {
            require(displayName.trim().length in 1..60) { "Display name must be 1 to 60 characters" }
            require(username.trim().length in 2..40) { "Username must be 2 to 40 characters" }
            require(bio.trim().length <= 200) { "Bio must be under 200 characters" }
            val updates = mutableMapOf<String, Any>(
                "displayName" to displayName.trim(),
                "username" to username.trim().lowercase().replace(" ", "_"),
                "bio" to bio.trim(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (avatarUrl != null) {
                updates["avatarUrl"] = avatarUrl.take(1000)
            }
            db.collection("users").document(uid).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/$uid")
            Result.failure(e)
        }
    }

    suspend fun uploadAvatar(uri: Uri): Result<String> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not authenticated"))
        return try {
            val fileName = "avatar_${System.currentTimeMillis()}.jpg"
            val ref = storage.reference.child("avatars/$uid/$fileName")
            val metadata = storageMetadata {
                contentType = "image/jpeg"
            }
            ref.putFile(uri, metadata).await()
            val url = ref.downloadUrl.await().toString()
            db.collection("users").document(uid).update(
                mapOf("avatarUrl" to url.take(1000), "updatedAt" to FieldValue.serverTimestamp())
            ).await()
            Result.success(url)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("NexoraStorage", "Avatar upload failed: ${e.message}", e)
            Result.failure(e)
        }
    }

    suspend fun updatePrivacySettings(
        showOnlineStatus: Boolean,
        showLastSeen: Boolean,
        readReceiptsEnabled: Boolean,
        discoverable: Boolean
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not authenticated"))
        return try {
            db.collection("users").document(uid).update(
                mapOf(
                    "showOnlineStatus" to showOnlineStatus,
                    "showLastSeen" to showLastSeen,
                    "readReceiptsEnabled" to readReceiptsEnabled,
                    "discoverable" to discoverable,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/$uid")
            Result.failure(e)
        }
    }

    suspend fun updateAppSettings(
        notificationsEnabled: Boolean,
        autoDownloadMedia: Boolean,
        darkMode: Boolean,
        defaultAutoDeleteSeconds: Int,
        preferredCallQuality: CallQualityPreset
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not authenticated"))
        return try {
            db.collection("users").document(uid).collection("private").document("config").update(
                mapOf(
                    "notificationsEnabled" to notificationsEnabled,
                    "autoDownloadMedia" to autoDownloadMedia,
                    "darkMode" to darkMode,
                    "defaultAutoDeleteSeconds" to defaultAutoDeleteSeconds.coerceIn(0, 31536000),
                    "preferredCallQuality" to preferredCallQuality.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/$uid/private/config")
            Result.failure(e)
        }
    }

    suspend fun toggleBlockUser(targetUid: String, block: Boolean): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not authenticated"))
        return try {
            val op = if (block) FieldValue.arrayUnion(targetUid) else FieldValue.arrayRemove(targetUid)
            db.collection("users").document(uid).collection("private").document("config").update(
                mapOf("blockedUids" to op, "updatedAt" to FieldValue.serverTimestamp())
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/$uid/private/config")
            Result.failure(e)
        }
    }

    suspend fun updatePresence(online: Boolean) {
        val uid = auth.currentUser?.uid ?: return
        try {
            val userRef = db.collection("users").document(uid)
            val snap = userRef.get().await()
            if (snap.exists()) {
                userRef.update(
                    mapOf(
                        "online" to online,
                        "lastSeenAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            rtdb?.getReference("presence/$uid")?.setValue(
                mapOf("online" to online, "lastSeen" to System.currentTimeMillis())
            )
        } catch (_: Exception) {
        }
    }

    suspend fun saveFcmToken(token: String) {
        val uid = auth.currentUser?.uid ?: return
        try {
            db.collection("users").document(uid).collection("private").document("config").update(
                mapOf("fcmToken" to token.take(512), "updatedAt" to FieldValue.serverTimestamp())
            ).await()
        } catch (_: Exception) {
        }
    }

    // --- CHATS & GROUPS ---

    fun observeUserChats(uid: String): Flow<List<ChatThread>> = flow {
        val path = "chats"
        emitAll(
            db.collection("chats")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(ChatThread::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.lastMessageAt ?: it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    fun observeChat(chatId: String): Flow<ChatThread?> = flow {
        val uid = requireUserId()
        val path = "chats/$chatId"
        emitAll(
            db.collection("chats").document(chatId)
                .snapshots()
                .map { it.toObject(ChatThread::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    handleFlowError(error, OperationType.GET, path, uid)
                    throw error
                }
        )
    }

    suspend fun createOrGetDirectChat(otherUserId: String, defaultAutoDeleteSeconds: Int = 0): Result<String> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not authenticated"))
        return try {
            require(otherUserId.isNotBlank() && otherUserId != uid) { "Invalid contact selected" }
            val sortedIds = listOf(uid, otherUserId).sorted()
            val deterministicId = "dm_${sortedIds[0]}_${sortedIds[1]}".take(120)
            val docRef = db.collection("chats").document(deterministicId)
            val existing = docRef.get().await()
            if (!existing.exists()) {
                val globalSettings = fetchGlobalAppSettingsOnce()
                val effectiveTimer = if (defaultAutoDeleteSeconds > 0) defaultAutoDeleteSeconds else globalSettings.defaultAutoDeleteSeconds
                val payload = mapOf(
                    "chatType" to ChatType.DIRECT.name,
                    "title" to "",
                    "createdBy" to uid,
                    "memberUids" to sortedIds,
                    "adminUids" to sortedIds,
                    "typingUids" to emptyList<String>(),
                    "autoDeleteSeconds" to effectiveTimer.coerceIn(0, 31536000),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            }
            Result.success(deterministicId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "chats")
            Result.failure(e)
        }
    }

    suspend fun createGroupChat(
        title: String,
        description: String,
        memberUids: List<String>,
        autoDeleteSeconds: Int = 0
    ): Result<String> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not authenticated"))
        return try {
            require(title.trim().length in 1..100) { "Group name must be 1 to 100 characters" }
            val allMembers = (memberUids + uid).distinct().take(50)
            require(allMembers.size >= 2) { "Select at least 1 other member for a group" }
            val globalSettings = fetchGlobalAppSettingsOnce()
            val effectiveTimer = if (autoDeleteSeconds > 0) autoDeleteSeconds else globalSettings.defaultAutoDeleteSeconds
            val docRef = db.collection("chats").document()
            val payload = mapOf(
                "chatType" to ChatType.GROUP.name,
                "title" to title.trim(),
                "description" to description.trim().take(300),
                "createdBy" to uid,
                "memberUids" to allMembers,
                "adminUids" to listOf(uid),
                "typingUids" to emptyList<String>(),
                "autoDeleteSeconds" to effectiveTimer.coerceIn(0, 31536000),
                "lastMessageText" to "Group created",
                "lastMessageType" to MessageType.SYSTEM.name,
                "lastMessageSenderId" to uid,
                "lastMessageAt" to FieldValue.serverTimestamp(),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "chats")
            Result.failure(e)
        }
    }

    suspend fun setChatAutoDeleteTimer(chatId: String, seconds: Int): Result<Unit> {
        return try {
            requireUserId()
            db.collection("chats").document(chatId).update(
                mapOf(
                    "autoDeleteSeconds" to seconds.coerceIn(0, 31536000),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "chats/$chatId")
            Result.failure(e)
        }
    }

    suspend fun updateGroupDetails(chatId: String, title: String, description: String, memberUids: List<String>? = null): Result<Unit> {
        return try {
            requireUserId()
            val updates = mutableMapOf<String, Any>(
                "title" to title.trim().take(100),
                "description" to description.trim().take(300),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (memberUids != null) {
                updates["memberUids"] = memberUids.distinct().take(50)
            }
            db.collection("chats").document(chatId).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "chats/$chatId")
            Result.failure(e)
        }
    }

    suspend fun setTypingStatus(chatId: String, isTyping: Boolean) {
        val uid = auth.currentUser?.uid ?: return
        try {
            val op = if (isTyping) FieldValue.arrayUnion(uid) else FieldValue.arrayRemove(uid)
            db.collection("chats").document(chatId).update(
                mapOf("typingUids" to op, "updatedAt" to FieldValue.serverTimestamp())
            ).await()
            rtdb?.getReference("typing/$chatId/$uid")?.setValue(isTyping)
        } catch (_: Exception) {
        }
    }

    // --- MESSAGES & MEDIA METADATA ---

    fun observeMessages(chatId: String, uid: String): Flow<List<ChatMessage>> = flow {
        val path = "chats/$chatId/messages"
        emitAll(
            db.collection("chats").document(chatId).collection("messages")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(ChatMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    suspend fun sendMessage(
        chat: ChatThread,
        senderProfile: UserProfile?,
        messageType: MessageType,
        text: String,
        mediaUrl: String? = null,
        mediaName: String? = null,
        mediaMimeType: String? = null,
        mediaSizeBytes: Int? = null,
        mediaDurationMs: Int? = null,
        storagePath: String? = null,
        replyTo: ChatMessage? = null,
        forwardedFrom: String? = null,
        explicitMessageId: String? = null
    ): Result<String> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not authenticated"))
        return try {
            val settings = fetchGlobalAppSettingsOnce()
            if (!settings.messagingEnabled) {
                return Result.failure(IllegalStateException("Messaging is currently disabled by Administrator."))
            }
            if (settings.maintenanceMode) {
                return Result.failure(IllegalStateException("Nexora Connect is currently in maintenance mode."))
            }

            val msgRef = if (!explicitMessageId.isNullOrBlank()) {
                db.collection("chats").document(chat.id).collection("messages").document(explicitMessageId)
            } else {
                db.collection("chats").document(chat.id).collection("messages").document()
            }
            val senderName = (senderProfile?.displayName?.ifBlank { null }
                ?: auth.currentUser?.displayName?.ifBlank { null }
                ?: "Nexora User").take(80)
            val autoSec = chat.autoDeleteSeconds.coerceAtLeast(0)
            val expiresAt = if (autoSec > 0) Timestamp(Date(System.currentTimeMillis() + autoSec * 1000L)) else null

            val payload = mapOf(
                "chatId" to chat.id,
                "senderId" to uid,
                "senderName" to senderName,
                "senderAvatar" to senderProfile?.avatarUrl?.takeIf { it.isNotBlank() },
                "memberUids" to chat.memberUids.take(50),
                "messageType" to messageType.name,
                "text" to text.take(4000),
                "mediaUrl" to mediaUrl?.take(2000),
                "mediaName" to mediaName?.take(255),
                "mediaMimeType" to mediaMimeType?.take(120),
                "mediaSizeBytes" to mediaSizeBytes,
                "mediaDurationMs" to mediaDurationMs,
                "storagePath" to storagePath?.take(500),
                "replyToMessageId" to replyTo?.id?.takeIf { it.isNotBlank() },
                "replyToPreview" to replyTo?.let {
                    (it.text.ifBlank { it.mediaName.ifBlank { it.messageType } }).take(300)
                },
                "replyToSenderName" to replyTo?.senderName?.take(80),
                "forwardedFrom" to forwardedFrom?.take(80),
                "reactions" to emptyMap<String, String>(),
                "deliveredTo" to listOf(uid),
                "readBy" to listOf(uid),
                "deletedForEveryone" to false,
                "autoDeleteSeconds" to autoSec,
                "expiresAt" to expiresAt,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }

            msgRef.set(payload).await()

            val preview = when (messageType) {
                MessageType.TEXT, MessageType.EMOJI -> text.take(120)
                MessageType.STICKER -> "Sticker"
                MessageType.IMAGE -> "Photo"
                MessageType.VIDEO -> "Video"
                MessageType.AUDIO -> "Audio"
                MessageType.VOICE -> "Voice message"
                MessageType.DOCUMENT -> mediaName ?: "Document"
                MessageType.SYSTEM -> text.take(120)
            }
            db.collection("chats").document(chat.id).update(
                mapOf(
                    "typingUids" to FieldValue.arrayRemove(uid),
                    "lastMessageText" to preview.take(500),
                    "lastMessageType" to messageType.name,
                    "lastMessageSenderId" to uid,
                    "lastMessageAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(msgRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "chats/${chat.id}/messages")
            Result.failure(e)
        }
    }

    suspend fun uploadMediaAndSend(
        context: Context,
        chat: ChatThread,
        senderProfile: UserProfile?,
        uri: Uri,
        messageType: MessageType,
        caption: String = "",
        fileName: String? = null,
        mimeType: String? = null,
        durationMs: Int = 0
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not authenticated"))
        return try {
            val settings = fetchGlobalAppSettingsOnce()
            if (!settings.messagingEnabled) {
                return Result.failure(IllegalStateException("Media sharing is disabled by Administrator."))
            }
            val typeKey = when (messageType) {
                MessageType.IMAGE -> "image"
                MessageType.VIDEO -> "video"
                MessageType.AUDIO, MessageType.VOICE -> "audio"
                MessageType.DOCUMENT -> if ((mimeType ?: "").contains("pdf")) "pdf" else "document"
                else -> "document"
            }
            if (settings.allowedFileTypes.isNotEmpty() &&
                typeKey !in settings.allowedFileTypes &&
                !(typeKey == "pdf" && "document" in settings.allowedFileTypes)
            ) {
                return Result.failure(IllegalStateException("${messageType.name} uploads are currently blocked by Administrator policy."))
            }

            val fileSize = runCatching {
                context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length } ?: 0L
            }.getOrDefault(0L)
            val maxBytes = settings.maxUploadSizeMb.toLong().coerceIn(1L, 500L) * 1024L * 1024L
            if (fileSize > maxBytes) {
                return Result.failure(IllegalStateException("File exceeds maximum upload limit of ${settings.maxUploadSizeMb} MB."))
            }

            val resolvedMime = mimeType ?: context.contentResolver.getType(uri) ?: when (messageType) {
                MessageType.IMAGE -> "image/jpeg"
                MessageType.VIDEO -> "video/mp4"
                MessageType.AUDIO, MessageType.VOICE -> "audio/mp4"
                else -> "application/octet-stream"
            }
            val ext = when {
                resolvedMime.contains("pdf") -> "pdf"
                resolvedMime.contains("png") -> "png"
                resolvedMime.contains("mp4") -> "mp4"
                resolvedMime.contains("m4a") || resolvedMime.contains("aac") -> "m4a"
                resolvedMime.contains("mp3") || resolvedMime.contains("mpeg") -> "mp3"
                resolvedMime.contains("image") -> "jpg"
                else -> "bin"
            }
            val safeName = (fileName ?: "${messageType.name.lowercase()}_${UUID.randomUUID().toString().take(8)}.$ext")
                .replace(Regex("[^a-zA-Z0-9._\\-]"), "_")
                .take(120)
            val storagePath = "chat_media/${chat.id}/$uid/${System.currentTimeMillis()}_$safeName"
            val ref = storage.reference.child(storagePath)

            // Attach memberUids & senderId customMetadata so storage.rules restricts downloads strictly to participants + Admins
            val metadata = storageMetadata {
                contentType = resolvedMime
                setCustomMetadata("chatId", chat.id)
                setCustomMetadata("senderId", uid)
                setCustomMetadata("memberUids", chat.memberUids.take(50).joinToString(","))
            }
            val uploadTask = ref.putFile(uri, metadata).await()
            val downloadUrl = ref.downloadUrl.await().toString()
            val sizeBytes = uploadTask.metadata?.sizeBytes?.toInt()?.coerceAtLeast(0)
                ?: fileSize.toInt().coerceAtLeast(0)

            val msgRef = db.collection("chats").document(chat.id).collection("messages").document()
            val sendRes = sendMessage(
                chat = chat,
                senderProfile = senderProfile,
                messageType = messageType,
                text = caption,
                mediaUrl = downloadUrl,
                mediaName = safeName,
                mediaMimeType = resolvedMime,
                mediaSizeBytes = sizeBytes,
                mediaDurationMs = durationMs,
                storagePath = storagePath,
                explicitMessageId = msgRef.id
            )
            if (sendRes.isFailure) return Result.failure(sendRes.exceptionOrNull() ?: Exception("Message write failed"))

            // Record indexed media metadata for Admin Media Storage & Type Management
            val senderName = (senderProfile?.displayName?.ifBlank { null }
                ?: auth.currentUser?.displayName?.ifBlank { null }
                ?: "Nexora User").take(80)
            val autoSec = chat.autoDeleteSeconds.coerceAtLeast(0)
            val expiresAt = if (autoSec > 0) Timestamp(Date(System.currentTimeMillis() + autoSec * 1000L)) else null
            val mediaPayload = mapOf(
                "chatId" to chat.id,
                "messageId" to msgRef.id,
                "senderId" to uid,
                "senderName" to senderName,
                "memberUids" to chat.memberUids.take(50),
                "mediaType" to messageType.name,
                "fileName" to safeName,
                "mimeType" to resolvedMime.take(120),
                "sizeBytes" to sizeBytes,
                "durationMs" to durationMs,
                "storagePath" to storagePath.take(500),
                "downloadUrl" to downloadUrl.take(2000),
                "expiresAt" to expiresAt,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            runCatching {
                db.collection("media_metadata").document(msgRef.id).set(mediaPayload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("NexoraStorage", "Media upload failed: ${e.message}", e)
            Result.failure(e)
        }
    }

    suspend fun markMessagesDeliveredAndRead(chatId: String, messages: List<ChatMessage>, readReceiptsEnabled: Boolean) {
        val uid = auth.currentUser?.uid ?: return
        for (msg in messages) {
            if (msg.senderId == uid) continue
            val needsDelivered = uid !in msg.deliveredTo
            val needsRead = readReceiptsEnabled && uid !in msg.readBy
            if (!needsDelivered && !needsRead) continue
            try {
                val updates = mutableMapOf<String, Any>("updatedAt" to FieldValue.serverTimestamp())
                if (needsDelivered) updates["deliveredTo"] = FieldValue.arrayUnion(uid)
                if (needsRead) updates["readBy"] = FieldValue.arrayUnion(uid)
                db.collection("chats").document(chatId).collection("messages").document(msg.id)
                    .update(updates)
                    .await()
            } catch (_: Exception) {
            }
        }
    }

    suspend fun toggleReaction(chatId: String, message: ChatMessage, emoji: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not authenticated"))
        return try {
            val updated = message.reactions.toMutableMap()
            if (updated[uid] == emoji) {
                updated.remove(uid)
            } else {
                updated[uid] = emoji
            }
            db.collection("chats").document(chatId).collection("messages").document(message.id)
                .update(mapOf("reactions" to updated, "updatedAt" to FieldValue.serverTimestamp()))
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "chats/$chatId/messages/${message.id}")
            Result.failure(e)
        }
    }

    suspend fun deleteMessageForEveryone(chatId: String, messageId: String, storagePath: String?): Result<Unit> {
        return try {
            requireUserId()
            if (!storagePath.isNullOrBlank()) {
                runCatching { storage.reference.child(storagePath).delete().await() }
            }
            runCatching { db.collection("media_metadata").document(messageId).delete().await() }
            db.collection("chats").document(chatId).collection("messages").document(messageId)
                .update(
                    mapOf(
                        "text" to "This message was deleted",
                        "deletedForEveryone" to true,
                        "mediaUrl" to "",
                        "storagePath" to "",
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "chats/$chatId/messages/$messageId")
            Result.failure(e)
        }
    }

    // --- CALLS & CONSENT RECORDING ---

    fun observeUserCalls(uid: String): Flow<List<CallSession>> = flow {
        val path = "calls"
        emitAll(
            db.collection("calls")
                .whereArrayContains("participantUids", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(CallSession::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    fun observeCallSession(callId: String): Flow<CallSession?> = flow {
        val uid = requireUserId()
        val path = "calls/$callId"
        emitAll(
            db.collection("calls").document(callId)
                .snapshots()
                .map { it.toObject(CallSession::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    handleFlowError(error, OperationType.GET, path, uid)
                    throw error
                }
        )
    }

    fun observeCallSignals(callId: String, uid: String): Flow<List<CallSignal>> = flow {
        val path = "calls/$callId/signals"
        emitAll(
            db.collection("calls").document(callId).collection("signals")
                .whereArrayContains("participantUids", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(CallSignal::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    suspend fun sendCallSignal(
        callId: String,
        targetId: String,
        participantUids: List<String>,
        signalType: String,
        sdp: String? = null,
        candidate: String? = null,
        sdpMid: String? = null,
        sdpMLineIndex: Int? = null,
        epoch: Int = 0
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not authenticated"))
        return try {
            val payload = mutableMapOf<String, Any?>(
                "callId" to callId.take(128),
                "senderId" to uid,
                "targetId" to targetId.take(128),
                "participantUids" to (participantUids + uid).distinct().take(20),
                "signalType" to signalType,
                "sdp" to sdp?.take(32000),
                "candidate" to candidate?.take(2000),
                "sdpMid" to sdpMid?.take(128),
                "sdpMLineIndex" to sdpMLineIndex?.coerceIn(0, 100),
                "epoch" to epoch.coerceIn(0, 1000),
                "createdAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            db.collection("calls").document(callId).collection("signals")
                .document()
                .set(payload)
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "calls/$callId/signals")
            Result.failure(e)
        }
    }

    suspend fun startCall(
        chatId: String,
        participantUids: List<String>,
        callType: CallType,
        groupCall: Boolean,
        callerProfile: UserProfile?,
        qualityPreset: CallQualityPreset
    ): Result<String> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not authenticated"))
        return try {
            val settings = fetchGlobalAppSettingsOnce()
            if (settings.maintenanceMode) {
                return Result.failure(IllegalStateException("Calling is paused during system maintenance."))
            }
            if (callType == CallType.AUDIO && !settings.audioCallingEnabled) {
                return Result.failure(IllegalStateException("Audio calling is disabled by Administrator."))
            }
            if (callType == CallType.VIDEO && !settings.videoCallingEnabled) {
                return Result.failure(IllegalStateException("Video calling is disabled by Administrator."))
            }
            if (groupCall && !settings.groupCallingEnabled) {
                return Result.failure(IllegalStateException("Group calling is disabled by Administrator."))
            }

            val docRef = db.collection("calls").document()
            val roomName = "nexora_${docRef.id}"
            val allParticipants = (participantUids + uid).distinct().take(20)
            val payload = mapOf(
                "chatId" to chatId,
                "callType" to callType.name,
                "groupCall" to groupCall,
                "roomName" to roomName,
                "callerId" to uid,
                "callerName" to (callerProfile?.displayName?.ifBlank { null }
                    ?: auth.currentUser?.displayName?.ifBlank { null }
                    ?: "Nexora User").take(80),
                "callerAvatar" to callerProfile?.avatarUrl?.takeIf { it.isNotBlank() },
                "participantUids" to allParticipants,
                "joinedUids" to listOf(uid),
                "status" to CallStatus.RINGING.name,
                "qualityPreset" to qualityPreset.name,
                "recordingConsent" to emptyMap<String, String>(),
                "recordingStatus" to RecordingStatus.NONE.name,
                "durationSeconds" to 0,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            docRef.set(payload).await()

            // Mirror signaling & participant state to Realtime Database when available
            rtdb?.let { dbRt ->
                runCatching {
                    val participantMap = allParticipants.associateWith { true }
                    dbRt.getReference("call_signaling/${docRef.id}").setValue(
                        mapOf(
                            "callId" to docRef.id,
                            "callerId" to uid,
                            "status" to CallStatus.RINGING.name,
                            "participants" to participantMap
                        )
                    )
                    dbRt.getReference("call_participants/${docRef.id}/$uid").setValue(
                        mapOf("joined" to true, "updatedAt" to System.currentTimeMillis())
                    )
                }
            }
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "calls")
            Result.failure(e)
        }
    }

    suspend fun acceptCall(callId: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not authenticated"))
        return try {
            db.collection("calls").document(callId).update(
                mapOf(
                    "status" to CallStatus.ACTIVE.name,
                    "joinedUids" to FieldValue.arrayUnion(uid),
                    "startedAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            rtdb?.let { dbRt ->
                runCatching {
                    dbRt.getReference("call_signaling/$callId/status").setValue(CallStatus.ACTIVE.name)
                    dbRt.getReference("call_participants/$callId/$uid").setValue(
                        mapOf("joined" to true, "updatedAt" to System.currentTimeMillis())
                    )
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "calls/$callId")
            Result.failure(e)
        }
    }

    suspend fun rejectOrEndCall(callId: String, status: CallStatus, durationSeconds: Int = 0): Result<Unit> {
        return try {
            val uid = requireUserId()
            val ref = db.collection("calls").document(callId)
            val snap = ref.get().await()
            val currentStatus = snap.getString("status")
            if (currentStatus == CallStatus.ENDED.name || currentStatus == CallStatus.REJECTED.name || currentStatus == CallStatus.MISSED.name) {
                return Result.success(Unit)
            }
            ref.update(
                mapOf(
                    "status" to status.name,
                    "durationSeconds" to durationSeconds.coerceIn(0, 86400),
                    "endedAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            rtdb?.let { dbRt ->
                runCatching {
                    dbRt.getReference("call_signaling/$callId/status").setValue(status.name)
                    dbRt.getReference("call_participants/$callId/$uid").setValue(
                        mapOf("joined" to false, "updatedAt" to System.currentTimeMillis())
                    )
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "calls/$callId")
            Result.failure(e)
        }
    }

    suspend fun updateCallQuality(callId: String, quality: CallQualityPreset): Result<Unit> {
        return try {
            requireUserId()
            db.collection("calls").document(callId).update(
                mapOf("qualityPreset" to quality.name, "updatedAt" to FieldValue.serverTimestamp())
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "calls/$callId")
            Result.failure(e)
        }
    }

    suspend fun requestRecordingConsent(call: CallSession): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not authenticated"))
        return try {
            val settings = fetchGlobalAppSettingsOnce()
            if (!settings.recordingEnabled) {
                return Result.failure(IllegalStateException("Call recording is disabled by Administrator."))
            }
            val consentMap = call.participantUids.associateWith { participantUid ->
                if (participantUid == uid) ConsentDecision.GRANTED.name else ConsentDecision.PENDING.name
            }
            db.collection("calls").document(call.id).update(
                mapOf(
                    "recordingRequestedBy" to uid,
                    "recordingConsent" to consentMap,
                    "recordingStatus" to RecordingStatus.PENDING_CONSENT.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "calls/${call.id}")
            Result.failure(e)
        }
    }

    suspend fun respondToRecordingConsent(call: CallSession, granted: Boolean): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not authenticated"))
        return try {
            val updatedMap = call.recordingConsent.toMutableMap()
            updatedMap[uid] = if (granted) ConsentDecision.GRANTED.name else ConsentDecision.DECLINED.name
            val nextStatus = if (!granted) RecordingStatus.STOPPED.name else RecordingStatus.PENDING_CONSENT.name
            db.collection("calls").document(call.id).update(
                mapOf(
                    "recordingConsent" to updatedMap,
                    "recordingStatus" to nextStatus,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            val allJoinedGranted = call.joinedUids.isNotEmpty() &&
                call.joinedUids.all { updatedMap[it] == ConsentDecision.GRANTED.name }
            if (granted && allJoinedGranted) {
                invokeManageRecording(call.id, "START")
            } else {
                Result.success(Unit)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "calls/${call.id}")
            Result.failure(e)
        }
    }

    suspend fun withdrawRecordingConsent(call: CallSession): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not authenticated"))
        return try {
            val updatedMap = call.recordingConsent.toMutableMap()
            updatedMap[uid] = ConsentDecision.WITHDRAWN.name
            db.collection("calls").document(call.id).update(
                mapOf(
                    "recordingConsent" to updatedMap,
                    "recordingStatus" to RecordingStatus.STOPPED.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            runCatching { invokeManageRecording(call.id, "STOP") }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "calls/${call.id}")
            Result.failure(e)
        }
    }

    suspend fun fetchLiveKitTokenAndWsUrl(callId: String): Result<LiveKitTokenResult> {
        return try {
            val result = functions
                .getHttpsCallable("generateLiveKitToken")
                .call(mapOf("callId" to callId))
                .await()
            val data = result.getData() as? Map<*, *>
                ?: return Result.failure(IllegalStateException("Empty response from generateLiveKitToken"))
            val token = data["token"] as? String ?: ""
            val wsUrl = (data["wsUrl"] as? String)?.ifBlank { BuildConfig.LIVEKIT_WS_URL } ?: BuildConfig.LIVEKIT_WS_URL
            val roomName = data["roomName"] as? String ?: ""
            if (token.isBlank() || wsUrl.isBlank()) {
                return Result.failure(IllegalStateException("LiveKit server credentials or token endpoint are not configured."))
            }
            Result.success(LiveKitTokenResult(token = token, wsUrl = wsUrl, roomName = roomName))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun invokeManageRecording(callId: String, action: String): Result<Unit> {
        return try {
            functions
                .getHttpsCallable("manageCallRecording")
                .call(mapOf("callId" to callId, "action" to action))
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // --- ADMIN PANEL RBAC, STREAMS & TRUSTED ENDPOINTS ---

    suspend fun resolveMyAdminRole(): AdminRole? {
        val user = auth.currentUser ?: return null
        // Sync Custom Claims server-side when Cloud Functions are deployed
        runCatching {
            val res = functions.getHttpsCallable("syncMyAdminClaims").call().await()
            val map = res.getData() as? Map<*, *>
            val roleStr = map?.get("adminRole") as? String
            if (map?.get("isAdmin") == true && roleStr != null) {
                runCatching { user.getIdToken(true).await() }
                AdminRole.fromString(roleStr)?.let { return it }
            }
        }
        if (user.isEmailVerified && user.email == "shoriful.k.c@gmail.com") {
            return AdminRole.SUPER_ADMIN
        }
        return try {
            val snap = db.collection("admins").document(user.uid).get().await()
            val adminUser = snap.toObject(AdminUser::class.java)
            if (adminUser != null && adminUser.active) adminUser.resolvedRole() else null
        } catch (_: Exception) {
            null
        }
    }

    suspend fun checkIsAdmin(): Boolean = resolveMyAdminRole() != null

    fun observeAllUsersAdmin(uid: String): Flow<List<UserProfile>> = flow {
        emitAll(
            db.collection("users")
                .snapshots()
                .map { it.toObjects(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, "users", uid)
                    throw error
                }
        )
    }

    fun observeAllChatsAdmin(uid: String): Flow<List<ChatThread>> = flow {
        emitAll(
            db.collection("chats")
                .snapshots()
                .map { snap ->
                    snap.toObjects(ChatThread::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.lastMessageAt ?: it.updatedAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, "chats", uid)
                    throw error
                }
        )
    }

    fun observeMessagesForChatAdmin(chatId: String, uid: String): Flow<List<ChatMessage>> = flow {
        emitAll(
            db.collection("chats").document(chatId).collection("messages")
                .snapshots()
                .map { snap ->
                    snap.toObjects(ChatMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, "chats/$chatId/messages", uid)
                    throw error
                }
        )
    }

    fun observeAllMessagesAdmin(uid: String): Flow<List<ChatMessage>> = flow {
        emitAll(
            db.collectionGroup("messages")
                .snapshots()
                .map { snap ->
                    snap.toObjects(ChatMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, "collectionGroup/messages", uid)
                    throw error
                }
        )
    }

    fun observeAllMediaAdmin(uid: String): Flow<List<MediaMetadata>> = flow {
        emitAll(
            db.collection("media_metadata")
                .snapshots()
                .map { snap ->
                    snap.toObjects(MediaMetadata::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, "media_metadata", uid)
                    throw error
                }
        )
    }

    fun observeAllCallsAdmin(uid: String): Flow<List<CallSession>> = flow {
        emitAll(
            db.collection("calls")
                .snapshots()
                .map { snap ->
                    snap.toObjects(CallSession::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, "calls", uid)
                    throw error
                }
        )
    }

    fun observeCallRecordingsAdmin(uid: String): Flow<List<CallRecording>> = flow {
        emitAll(
            db.collection("call_recordings")
                .snapshots()
                .map { snap ->
                    snap.toObjects(CallRecording::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, "call_recordings", uid)
                    throw error
                }
        )
    }

    fun observeAdminsList(uid: String): Flow<List<AdminUser>> = flow {
        emitAll(
            db.collection("admins")
                .snapshots()
                .map { snap ->
                    snap.toObjects(AdminUser::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, "admins", uid)
                    throw error
                }
        )
    }

    fun observeAuditLogsAdmin(uid: String): Flow<List<AuditLog>> = flow {
        emitAll(
            db.collection("audit_logs")
                .snapshots()
                .map { snap ->
                    snap.toObjects(AuditLog::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, "audit_logs", uid)
                    throw error
                }
        )
    }

    fun observeDeletionLogsAdmin(uid: String): Flow<List<DeletionLog>> = flow {
        emitAll(
            db.collection("deletion_logs")
                .snapshots()
                .map { snap ->
                    snap.toObjects(DeletionLog::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.deletedAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, "deletion_logs", uid)
                    throw error
                }
        )
    }

    suspend fun recordAuditLog(
        adminRole: AdminRole,
        action: String,
        targetType: String,
        targetId: String,
        reason: String,
        result: String = "SUCCESS",
        details: String = ""
    ) {
        val user = auth.currentUser ?: return
        runCatching {
            db.collection("audit_logs").add(
                mapOf(
                    "adminUid" to user.uid,
                    "adminEmail" to (user.email ?: "").take(200),
                    "adminRole" to adminRole.name,
                    "action" to action.take(80),
                    "targetType" to targetType.take(80),
                    "targetId" to targetId.take(256),
                    "reason" to reason.take(500),
                    "result" to result,
                    "details" to details.take(1000),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
    }

    suspend fun verifyChatAccessViaBackend(chatId: String, adminRole: AdminRole, reason: String = "Admin content inspection"): Result<Unit> {
        return try {
            functions.getHttpsCallable("adminGetChatContent")
                .call(mapOf("chatId" to chatId, "reason" to reason))
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (isFunctionNotDeployed(e) && adminRole.canAccessChatContent) {
                recordAuditLog(adminRole, "VIEW_CHAT_CONTENT", "CHAT", chatId, reason, "SUCCESS")
                Result.success(Unit)
            } else {
                recordAuditLog(adminRole, "VIEW_CHAT_CONTENT", "CHAT", chatId, e.localizedMessage ?: "Denied", "DENIED")
                Result.failure(e)
            }
        }
    }

    suspend fun getRecordingAuthorizedAccessUrl(
        recording: CallRecording,
        mode: String,
        adminRole: AdminRole
    ): Result<String> {
        return try {
            val res = functions.getHttpsCallable("adminGetRecordingAccess")
                .call(mapOf("recordingId" to recording.id, "mode" to mode))
                .await()
            val map = res.getData() as? Map<*, *>
            val url = (map?.get("accessUrl") as? String)?.ifBlank { recording.playbackUrl } ?: recording.playbackUrl
            if (url.isBlank()) {
                Result.failure(IllegalStateException("Recording file URL is not yet available from LiveKit Egress."))
            } else {
                Result.success(url)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (isFunctionNotDeployed(e) && adminRole.canAccessRecordings) {
                val url = if (recording.playbackUrl.isNotBlank()) {
                    recording.playbackUrl
                } else if (recording.storagePath.isNotBlank()) {
                    runCatching { storage.reference.child(recording.storagePath).downloadUrl.await().toString() }.getOrDefault("")
                } else ""
                if (url.isNotBlank()) {
                    recordAuditLog(
                        adminRole,
                        if (mode == "DOWNLOAD") "DOWNLOAD_RECORDING" else "PLAYBACK_RECORDING",
                        "CALL_RECORDING",
                        recording.id,
                        "Firestore-authorized admin access",
                        "SUCCESS"
                    )
                    Result.success(url)
                } else {
                    Result.failure(IllegalStateException("Recording media is unavailable until LiveKit Egress writes to Storage."))
                }
            } else {
                recordAuditLog(
                    adminRole,
                    if (mode == "DOWNLOAD") "DOWNLOAD_RECORDING" else "PLAYBACK_RECORDING",
                    "CALL_RECORDING",
                    recording.id,
                    e.localizedMessage ?: "Denied",
                    "DENIED"
                )
                Result.failure(e)
            }
        }
    }

    suspend fun adminModerateUser(
        targetUid: String,
        suspended: Boolean,
        reason: String,
        adminRole: AdminRole
    ): Result<Unit> {
        return try {
            functions.getHttpsCallable("adminModerateUser")
                .call(mapOf("targetUid" to targetUid, "suspended" to suspended, "reason" to reason))
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (isFunctionNotDeployed(e) && adminRole.canModerateUsers) {
                return try {
                    db.collection("users").document(targetUid).update(
                        mapOf(
                            "suspended" to suspended,
                            "suspendedReason" to if (suspended) reason.take(300) else "",
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                    recordAuditLog(
                        adminRole,
                        if (suspended) "SUSPEND_USER" else "ACTIVATE_USER",
                        "USER",
                        targetUid,
                        reason,
                        "SUCCESS"
                    )
                    Result.success(Unit)
                } catch (fsErr: Exception) {
                    handleFirestoreError(fsErr, OperationType.UPDATE, "users/$targetUid")
                    Result.failure(fsErr)
                }
            }
            Result.failure(e)
        }
    }

    suspend fun adminUpdateGlobalSettings(
        settings: GlobalAppSettings,
        adminRole: AdminRole,
        reason: String = "Updated global configuration"
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not authenticated"))
        val data = mapOf(
            "registrationEnabled" to settings.registrationEnabled,
            "messagingEnabled" to settings.messagingEnabled,
            "audioCallingEnabled" to settings.audioCallingEnabled,
            "videoCallingEnabled" to settings.videoCallingEnabled,
            "groupCallingEnabled" to settings.groupCallingEnabled,
            "maxUploadSizeMb" to settings.maxUploadSizeMb.coerceIn(1, 500),
            "allowedFileTypes" to settings.allowedFileTypes.take(20),
            "defaultAutoDeleteSeconds" to settings.defaultAutoDeleteSeconds.coerceIn(0, 31536000),
            "recordingEnabled" to settings.recordingEnabled,
            "recordingRetentionDays" to settings.recordingRetentionDays.coerceIn(1, 365),
            "storageLimitGb" to settings.storageLimitGb.coerceIn(1, 100000),
            "unlimitedStorage" to settings.unlimitedStorage,
            "livekitConfigured" to settings.livekitConfigured,
            "livekitPublicWsUrl" to settings.livekitPublicWsUrl.take(300),
            "turnServerUrl" to settings.turnServerUrl.trim().take(300),
            "turnUsername" to settings.turnUsername.trim().take(128),
            "turnCredential" to settings.turnCredential.trim().take(256),
            "maintenanceMode" to settings.maintenanceMode,
            "reason" to reason
        )
        return try {
            functions.getHttpsCallable("adminUpdateAppSettings").call(data).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (isFunctionNotDeployed(e) && adminRole.canManageSettings) {
                return try {
                    val fsPayload = data.toMutableMap().apply {
                        remove("reason")
                        put("updatedBy", uid)
                        put("updatedAt", FieldValue.serverTimestamp())
                    }
                    db.collection("app_settings").document("global").set(fsPayload).await()
                    recordAuditLog(adminRole, "UPDATE_APP_SETTINGS", "APP_SETTINGS", "global", reason, "SUCCESS")
                    Result.success(Unit)
                } catch (fsErr: Exception) {
                    handleFirestoreError(fsErr, OperationType.WRITE, "app_settings/global")
                    Result.failure(fsErr)
                }
            }
            Result.failure(e)
        }
    }

    fun observeLiveKitConfigAdmin(uid: String): Flow<LiveKitIntegrationConfig> = flow {
        emitAll(
            db.collection("admin_integrations").document("livekit")
                .snapshots()
                .map { snap ->
                    snap.toObject(LiveKitIntegrationConfig::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        ?: LiveKitIntegrationConfig()
                }
                .catch { error ->
                    handleFlowError(error, OperationType.GET, "admin_integrations/livekit", uid)
                    emit(LiveKitIntegrationConfig())
                }
        )
    }

    suspend fun saveLiveKitConfigAdmin(
        config: LiveKitIntegrationConfig,
        adminRole: AdminRole
    ): Result<Boolean> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not authenticated"))
        if (!adminRole.canManageSettings) {
            return Result.failure(IllegalStateException("Super Admin or Admin permission required."))
        }
        val cleanUrl = config.livekitUrl.trim().take(300)
        val cleanKey = config.livekitApiKey.trim().take(128)
        val cleanSecret = config.livekitApiSecret.trim().take(256)
        val cleanRegion = config.functionsRegion.trim().ifBlank { BuildConfig.FUNCTIONS_REGION }.take(64)
        val isComplete = config.livekitEnabled && cleanUrl.isNotBlank() && cleanKey.isNotBlank() && cleanSecret.isNotBlank()

        return try {
            val res = functions.getHttpsCallable("adminSaveLiveKitConfig").call(
                mapOf(
                    "livekitUrl" to cleanUrl,
                    "livekitApiKey" to cleanKey,
                    "livekitApiSecret" to cleanSecret,
                    "livekitEnabled" to config.livekitEnabled,
                    "functionsRegion" to cleanRegion
                )
            ).await()
            val map = res.getData() as? Map<*, *>
            Result.success((map?.get("configured") as? Boolean) ?: isComplete)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (isFunctionNotDeployed(e)) {
                return try {
                    val docRef = db.collection("admin_integrations").document("livekit")
                    val existingSnap = docRef.get().await()
                    if (existingSnap.exists()) {
                        docRef.update(
                            mapOf(
                                "integrationType" to "LIVEKIT",
                                "livekitUrl" to cleanUrl,
                                "livekitApiKey" to cleanKey,
                                "livekitApiSecret" to cleanSecret,
                                "livekitEnabled" to config.livekitEnabled,
                                "functionsRegion" to cleanRegion,
                                "updatedBy" to uid,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                    } else {
                        docRef.set(
                            mapOf(
                                "integrationType" to "LIVEKIT",
                                "livekitUrl" to cleanUrl,
                                "livekitApiKey" to cleanKey,
                                "livekitApiSecret" to cleanSecret,
                                "livekitEnabled" to config.livekitEnabled,
                                "functionsRegion" to cleanRegion,
                                "updatedBy" to uid,
                                "createdAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                    }

                    val currentGlobal = fetchGlobalAppSettingsOnce()
                    val globalRef = db.collection("app_settings").document("global")
                    val globalSnap = globalRef.get().await()
                    if (globalSnap.exists()) {
                        globalRef.update(
                            mapOf(
                                "livekitConfigured" to isComplete,
                                "livekitPublicWsUrl" to cleanUrl,
                                "updatedBy" to uid,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                    } else {
                        globalRef.set(
                            mapOf(
                                "registrationEnabled" to currentGlobal.registrationEnabled,
                                "messagingEnabled" to currentGlobal.messagingEnabled,
                                "audioCallingEnabled" to currentGlobal.audioCallingEnabled,
                                "videoCallingEnabled" to currentGlobal.videoCallingEnabled,
                                "groupCallingEnabled" to currentGlobal.groupCallingEnabled,
                                "maxUploadSizeMb" to currentGlobal.maxUploadSizeMb,
                                "allowedFileTypes" to currentGlobal.allowedFileTypes,
                                "defaultAutoDeleteSeconds" to currentGlobal.defaultAutoDeleteSeconds,
                                "recordingEnabled" to currentGlobal.recordingEnabled,
                                "recordingRetentionDays" to currentGlobal.recordingRetentionDays,
                                "storageLimitGb" to currentGlobal.storageLimitGb,
                                "unlimitedStorage" to currentGlobal.unlimitedStorage,
                                "livekitConfigured" to isComplete,
                                "livekitPublicWsUrl" to cleanUrl,
                                "turnServerUrl" to currentGlobal.turnServerUrl,
                                "turnUsername" to currentGlobal.turnUsername,
                                "turnCredential" to currentGlobal.turnCredential,
                                "maintenanceMode" to currentGlobal.maintenanceMode,
                                "updatedBy" to uid,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                    }

                    recordAuditLog(
                        adminRole,
                        "SAVE_LIVEKIT_CONFIG",
                        "ADMIN_INTEGRATION",
                        "livekit",
                        if (isComplete) "Saved LiveKit config in Admin Panel" else "Updated LiveKit config",
                        "SUCCESS"
                    )
                    Result.success(isComplete)
                } catch (fsErr: Exception) {
                    handleFirestoreError(fsErr, OperationType.WRITE, "admin_integrations/livekit")
                    Result.failure(fsErr)
                }
            } else {
                Result.failure(e)
            }
        }
    }

    suspend fun testLiveKitSystemDiagnostics(adminRole: AdminRole): Result<SystemDiagnosticResult> {
        if (!adminRole.canManageSettings) {
            return Result.failure(IllegalStateException("Admin permission required."))
        }
        val storedConfig = runCatching {
            db.collection("admin_integrations").document("livekit").get().await()
                .toObject(LiveKitIntegrationConfig::class.java)
        }.getOrNull() ?: LiveKitIntegrationConfig()

        return try {
            val res = functions.getHttpsCallable("adminTestLiveKitSetup").call().await()
            val map = res.getData() as? Map<*, *>
            val ok = map?.get("ok") as? Boolean ?: false
            val wsUrl = (map?.get("wsUrl") as? String).orEmpty().ifBlank { storedConfig.livekitUrl }
            val source = (map?.get("source") as? String).orEmpty()
            Result.success(
                SystemDiagnosticResult(
                    functionsDeployed = true,
                    livekitConfiguredInAdmin = storedConfig.isComplete || ok,
                    tokenTestPassed = ok,
                    resolvedWsUrl = wsUrl,
                    statusSummary = "Cloud Functions online & LiveKit JWT token verified ($source)."
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val notDeployed = isFunctionNotDeployed(e)
            val summary = if (notDeployed) {
                if (storedConfig.isComplete) {
                    "LiveKit credentials are saved in Firestore, but Cloud Functions (generateLiveKitToken) are not deployed yet on Firebase."
                } else {
                    "Both Cloud Functions deployment and LiveKit URL/Key/Secret setup are pending."
                }
            } else {
                e.localizedMessage ?: "LiveKit token verification failed. Check URL, API Key & API Secret."
            }
            Result.success(
                SystemDiagnosticResult(
                    functionsDeployed = !notDeployed,
                    livekitConfiguredInAdmin = storedConfig.isComplete,
                    tokenTestPassed = false,
                    resolvedWsUrl = storedConfig.livekitUrl,
                    statusSummary = summary
                )
            )
        }
    }

    @OptIn(ExperimentalCoilApi::class)
    suspend fun purgeSystemCacheAndHistoryAdmin(
        context: Context,
        adminRole: AdminRole,
        purgeMessages: Boolean = true,
        purgeChats: Boolean = true,
        purgeCalls: Boolean = true,
        purgeMedia: Boolean = true,
        purgeRecordings: Boolean = true,
        clearLocalCache: Boolean = true,
        reason: String = "Admin panel system cache & user history purge"
    ): Result<SystemPurgeSummary> {
        if (!adminRole.canManageSettings) {
            return Result.failure(IllegalStateException("Super Admin or Admin permission required."))
        }

        var clearedBytes = 0L
        if (clearLocalCache) {
            clearedBytes += clearDirQuietly(context.cacheDir)
            clearedBytes += clearDirQuietly(context.externalCacheDir)
            runCatching {
                val loader = Coil.imageLoader(context)
                loader.memoryCache?.clear()
                loader.diskCache?.clear()
            }
        }

        return try {
            val res = functions.getHttpsCallable("adminPurgeCacheAndHistory").call(
                mapOf(
                    "purgeMessages" to purgeMessages,
                    "purgeChats" to purgeChats,
                    "purgeCalls" to purgeCalls,
                    "purgeMedia" to purgeMedia,
                    "purgeRecordings" to purgeRecordings,
                    "reason" to reason
                )
            ).await()
            val map = res.getData() as? Map<*, *>
            if (purgeCalls) {
                rtdb?.let { dbRt ->
                    runCatching {
                        dbRt.getReference("call_signaling").removeValue()
                        dbRt.getReference("call_participants").removeValue()
                    }
                }
            }
            Result.success(
                SystemPurgeSummary(
                    deletedMessages = (map?.get("deletedMessages") as? Number)?.toInt() ?: 0,
                    deletedChats = (map?.get("deletedChats") as? Number)?.toInt() ?: 0,
                    deletedCalls = (map?.get("deletedCalls") as? Number)?.toInt() ?: 0,
                    deletedMedia = (map?.get("deletedMedia") as? Number)?.toInt() ?: 0,
                    deletedRecordings = (map?.get("deletedRecordings") as? Number)?.toInt() ?: 0,
                    clearedCacheBytes = clearedBytes,
                    viaBackendFunction = true
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isFunctionNotDeployed(e)) {
                return Result.failure(e)
            }
            try {
                var delMsgs = 0
                var delChats = 0
                var delCalls = 0
                var delMedia = 0
                var delRecs = 0

                if (purgeMessages || purgeChats) {
                    val chatsSnap = db.collection("chats").get().await()
                    for (chatDoc in chatsSnap.documents) {
                        if (purgeMessages) {
                            while (true) {
                                val msgsSnap = chatDoc.reference.collection("messages").limit(300).get().await()
                                if (msgsSnap.isEmpty()) break
                                val batch = db.batch()
                                for (mDoc in msgsSnap.documents) {
                                    val sp = mDoc.getString("storagePath")
                                    if (!sp.isNullOrBlank()) {
                                        runCatching { storage.reference.child(sp).delete().await() }
                                    }
                                    batch.delete(mDoc.reference)
                                    delMsgs += 1
                                }
                                batch.commit().await()
                            }
                        }
                        if (purgeChats) {
                            chatDoc.reference.delete().await()
                            delChats += 1
                        } else {
                            chatDoc.reference.update(
                                mapOf(
                                    "lastMessageText" to "",
                                    "lastMessageType" to "",
                                    "lastMessageSenderId" to "",
                                    "typingUids" to emptyList<String>(),
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            ).await()
                        }
                    }
                }

                if (purgeCalls) {
                    while (true) {
                        val callsSnap = db.collection("calls").limit(200).get().await()
                        if (callsSnap.isEmpty()) break
                        val batch = db.batch()
                        for (cDoc in callsSnap.documents) {
                            while (true) {
                                val sigSnap = cDoc.reference.collection("signals").limit(200).get().await()
                                if (sigSnap.isEmpty()) break
                                val sigBatch = db.batch()
                                for (sDoc in sigSnap.documents) {
                                    sigBatch.delete(sDoc.reference)
                                }
                                sigBatch.commit().await()
                            }
                            batch.delete(cDoc.reference)
                            delCalls += 1
                        }
                        batch.commit().await()
                    }
                    rtdb?.let { dbRt ->
                        runCatching {
                            dbRt.getReference("call_signaling").removeValue()
                            dbRt.getReference("call_participants").removeValue()
                        }
                    }
                }

                if (purgeMedia) {
                    while (true) {
                        val mediaSnap = db.collection("media_metadata").limit(300).get().await()
                        if (mediaSnap.isEmpty()) break
                        val batch = db.batch()
                        for (mDoc in mediaSnap.documents) {
                            val sp = mDoc.getString("storagePath")
                            if (!sp.isNullOrBlank()) {
                                runCatching { storage.reference.child(sp).delete().await() }
                            }
                            batch.delete(mDoc.reference)
                            delMedia += 1
                        }
                        batch.commit().await()
                    }
                }

                if (purgeRecordings) {
                    while (true) {
                        val recSnap = db.collection("call_recordings").limit(300).get().await()
                        if (recSnap.isEmpty()) break
                        val batch = db.batch()
                        for (rDoc in recSnap.documents) {
                            val sp = rDoc.getString("storagePath")
                            if (!sp.isNullOrBlank()) {
                                runCatching { storage.reference.child(sp).delete().await() }
                            }
                            batch.delete(rDoc.reference)
                            delRecs += 1
                        }
                        batch.commit().await()
                    }
                }

                recordAuditLog(
                    adminRole = adminRole,
                    action = "PURGE_SYSTEM_CACHE_AND_HISTORY",
                    targetType = "SYSTEM",
                    targetId = "all_user_history",
                    reason = reason,
                    result = "SUCCESS",
                    details = "msgs=$delMsgs, chats=$delChats, calls=$delCalls, media=$delMedia, recordings=$delRecs, cacheBytes=$clearedBytes"
                )

                Result.success(
                    SystemPurgeSummary(
                        deletedMessages = delMsgs,
                        deletedChats = delChats,
                        deletedCalls = delCalls,
                        deletedMedia = delMedia,
                        deletedRecordings = delRecs,
                        clearedCacheBytes = clearedBytes,
                        viaBackendFunction = false
                    )
                )
            } catch (fsErr: Exception) {
                handleFirestoreError(fsErr, OperationType.DELETE, "system/purge")
                Result.failure(fsErr)
            }
        }
    }

    private fun clearDirQuietly(dir: File?): Long {
        if (dir == null || !dir.exists()) return 0L
        var freed = 0L
        val children = dir.listFiles() ?: return 0L
        for (child in children) {
            freed += if (child.isDirectory) {
                val sub = clearDirQuietly(child)
                runCatching { child.delete() }
                sub
            } else {
                val len = child.length().coerceAtLeast(0L)
                if (runCatching { child.delete() }.getOrDefault(false)) len else 0L
            }
        }
        return freed
    }

    suspend fun adminAssignRole(
        targetUid: String,
        targetEmail: String,
        targetDisplayName: String,
        role: AdminRole,
        active: Boolean,
        callerRole: AdminRole,
        reason: String
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not authenticated"))
        return try {
            functions.getHttpsCallable("adminAssignRole").call(
                mapOf(
                    "targetUid" to targetUid,
                    "targetEmail" to targetEmail,
                    "targetDisplayName" to targetDisplayName,
                    "role" to role.name,
                    "active" to active,
                    "reason" to reason
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (isFunctionNotDeployed(e) && callerRole.canManageRoles) {
                return try {
                    db.collection("admins").document(targetUid).set(
                        mapOf(
                            "uid" to targetUid.trim(),
                            "email" to targetEmail.ifBlank { "${targetUid.take(12)}@nexora.local" }.take(200),
                            "displayName" to targetDisplayName.ifBlank { "Admin User" }.take(80),
                            "role" to role.name,
                            "active" to active,
                            "assignedBy" to uid,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                    recordAuditLog(callerRole, "ASSIGN_ADMIN_ROLE", "ADMIN", targetUid, "${role.name} (active=$active): $reason", "SUCCESS")
                    Result.success(Unit)
                } catch (fsErr: Exception) {
                    handleFirestoreError(fsErr, OperationType.WRITE, "admins/$targetUid")
                    Result.failure(fsErr)
                }
            }
            Result.failure(e)
        }
    }

    suspend fun adminDeleteMedia(media: MediaMetadata, adminRole: AdminRole): Result<Unit> {
        return try {
            functions.getHttpsCallable("adminDeleteContent").call(
                mapOf(
                    "targetType" to "MEDIA",
                    "chatId" to media.chatId,
                    "targetId" to media.id,
                    "storagePath" to media.storagePath,
                    "reason" to "Admin media moderation"
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (isFunctionNotDeployed(e) && adminRole.canAccessChatContent) {
                return try {
                    if (media.storagePath.isNotBlank()) {
                        runCatching { storage.reference.child(media.storagePath).delete().await() }
                    }
                    db.collection("media_metadata").document(media.id).delete().await()
                    if (media.chatId.isNotBlank() && media.messageId.isNotBlank()) {
                        runCatching {
                            db.collection("chats").document(media.chatId)
                                .collection("messages").document(media.messageId)
                                .update(
                                    mapOf(
                                        "text" to "Media removed by administrator",
                                        "deletedForEveryone" to true,
                                        "mediaUrl" to "",
                                        "storagePath" to "",
                                        "updatedAt" to FieldValue.serverTimestamp()
                                    )
                                ).await()
                        }
                    }
                    recordAuditLog(adminRole, "DELETE_MEDIA", "MEDIA", media.id, "Removed ${media.fileName}", "SUCCESS")
                    Result.success(Unit)
                } catch (fsErr: Exception) {
                    handleFirestoreError(fsErr, OperationType.DELETE, "media_metadata/${media.id}")
                    Result.failure(fsErr)
                }
            }
            Result.failure(e)
        }
    }

    suspend fun updateRecordingRetentionAdmin(recordingId: String, retentionDays: Int, adminRole: AdminRole): Result<Unit> {
        return try {
            requireUserId()
            val clamped = retentionDays.coerceIn(1, 365)
            val expiresAt = Timestamp(Date(System.currentTimeMillis() + clamped * 86400L * 1000L))
            db.collection("call_recordings").document(recordingId).update(
                mapOf(
                    "retentionDays" to clamped,
                    "expiresAt" to expiresAt,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            recordAuditLog(adminRole, "UPDATE_RECORDING_RETENTION", "CALL_RECORDING", recordingId, "Set to $clamped days", "SUCCESS")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "call_recordings/$recordingId")
            Result.failure(e)
        }
    }

    suspend fun deleteRecordingAdmin(recording: CallRecording, adminRole: AdminRole): Result<Unit> {
        return try {
            functions.getHttpsCallable("adminDeleteContent").call(
                mapOf(
                    "targetType" to "CALL_RECORDING",
                    "targetId" to recording.id,
                    "storagePath" to recording.storagePath,
                    "reason" to "Recording retention deletion"
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (isFunctionNotDeployed(e) && adminRole.canAccessRecordings) {
                return try {
                    if (recording.storagePath.isNotBlank()) {
                        runCatching { storage.reference.child(recording.storagePath).delete().await() }
                    }
                    db.collection("call_recordings").document(recording.id).update(
                        mapOf(
                            "status" to "DELETED",
                            "playbackUrl" to "",
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                    recordAuditLog(adminRole, "DELETE_CALL_RECORDING", "CALL_RECORDING", recording.id, "Admin deleted recording", "SUCCESS")
                    Result.success(Unit)
                } catch (fsErr: Exception) {
                    handleFirestoreError(fsErr, OperationType.UPDATE, "call_recordings/${recording.id}")
                    Result.failure(fsErr)
                }
            }
            Result.failure(e)
        }
    }

    private fun handleFlowError(error: Throwable, op: OperationType, path: String, expectedUid: String) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == expectedUid) {
            handleFirestoreError(exceptionToLog, op, path)
        }
    }
}
