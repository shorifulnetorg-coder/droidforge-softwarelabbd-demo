package com.example.ui.screens

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Environment
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.model.AdminRole
import com.example.data.model.AdminUser
import com.example.data.model.AuditLog
import com.example.data.model.AutoDeletePreset
import com.example.data.model.CallRecording
import com.example.data.model.CallSession
import com.example.data.model.CallStatus
import com.example.data.model.CallType
import com.example.data.model.ChatMessage
import com.example.data.model.ChatThread
import com.example.data.model.ChatType
import com.example.data.model.DeletionLog
import com.example.data.model.GlobalAppSettings
import com.example.data.model.MediaMetadata
import com.example.data.model.MessageType
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.ui.components.DocumentAttachmentCard
import com.example.ui.components.InlineAudioPlayer
import com.example.ui.components.InlineVideoPlayer
import com.example.ui.components.formatDurationSeconds
import com.example.ui.components.formatTimestampShort
import com.example.ui.theme.AdminBlueSecondary
import com.example.ui.theme.AdminCyanAccent
import com.example.ui.theme.AdminNavyCard
import com.example.ui.theme.AdminNavySurface
import com.example.ui.theme.AdminPurplePrimary
import com.example.ui.theme.AdminTextMuted
import com.example.ui.theme.AdminTextPrimary
import com.example.ui.theme.NexoraDangerRed
import com.example.ui.theme.NexoraOnlineGreen
import com.example.ui.theme.NexoraWarningAmber
import com.example.ui.viewmodel.AdminDateRange
import com.example.ui.viewmodel.AdminViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun AdminUsersModuleTab(
    users: List<UserProfile>,
    searchQuery: String,
    adminRole: AdminRole,
    viewModel: AdminViewModel
) {
    var statusFilter by remember { mutableStateOf("ALL") }
    var targetUser by remember { mutableStateOf<UserProfile?>(null) }
    var reasonInput by remember { mutableStateOf("") }

    val filtered = remember(users, searchQuery, statusFilter) {
        users.filter { u ->
            val matchQuery = searchQuery.isBlank() ||
                u.displayName.contains(searchQuery, true) ||
                u.username.contains(searchQuery, true) ||
                u.userId.contains(searchQuery, true)
            val matchStatus = when (statusFilter) {
                "ONLINE" -> u.online && !u.suspended
                "SUSPENDED" -> u.suspended
                "ACTIVE" -> !u.suspended
                else -> true
            }
            matchQuery && matchStatus
        }
    }

    Column(modifier = Modifier.fillMaxSize().padding(12.dp)) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.horizontalScroll(rememberScrollState())
        ) {
            listOf("ALL" to "All (${users.size})", "ACTIVE" to "Active", "ONLINE" to "Online", "SUSPENDED" to "Suspended").forEach { (key, label) ->
                AdminFilterChip(selected = statusFilter == key, label = label) { statusFilter = key }
            }
        }
        Spacer(Modifier.height(8.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(filtered, key = { it.userId }) { user ->
                Card(colors = CardDefaults.cardColors(containerColor = AdminNavyCard)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().padding(12.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(user.displayName, color = AdminTextPrimary, fontWeight = FontWeight.SemiBold)
                                if (user.suspended) {
                                    Text("SUSPENDED", color = NexoraDangerRed, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                } else if (user.online) {
                                    Text("ONLINE", color = NexoraOnlineGreen, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                }
                            }
                            Text("@${user.username} • ${user.userId.take(10)}", color = AdminTextMuted, style = MaterialTheme.typography.bodySmall)
                            if (user.suspended && user.suspendedReason.isNotBlank()) {
                                Text("Reason: ${user.suspendedReason}", color = NexoraWarningAmber, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                        if (adminRole.canModerateUsers) {
                            OutlinedButton(
                                onClick = {
                                    targetUser = user
                                    reasonInput = if (user.suspended) "Policy review cleared" else "Terms violation"
                                }
                            ) {
                                Icon(
                                    imageVector = if (user.suspended) Icons.Filled.CheckCircle else Icons.Filled.Block,
                                    contentDescription = null,
                                    tint = if (user.suspended) NexoraOnlineGreen else NexoraDangerRed,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(if (user.suspended) "Activate" else "Suspend", color = if (user.suspended) NexoraOnlineGreen else NexoraDangerRed)
                            }
                        }
                    }
                }
            }
        }
    }

    targetUser?.let { u ->
        AlertDialog(
            onDismissRequest = { targetUser = null },
            title = { Text(if (u.suspended) "Reactivate ${u.displayName}?" else "Suspend ${u.displayName}?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(if (u.suspended) "Restore messaging and calling access." else "Suspended users cannot send messages or initiate calls.")
                    OutlinedTextField(
                        value = reasonInput,
                        onValueChange = { reasonInput = it },
                        label = { Text("Audit Reason") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.moderateUser(u, !u.suspended, reasonInput.ifBlank { "Admin action" })
                        targetUser = null
                    }
                ) { Text("Confirm") }
            },
            dismissButton = {
                TextButton(onClick = { targetUser = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
fun AdminChatsAndMessagesModuleTab(
    chats: List<ChatThread>,
    allMessagesState: UiState<List<ChatMessage>>,
    selectedChatId: String?,
    selectedChatMessagesState: UiState<List<ChatMessage>>,
    usersByUid: Map<String, UserProfile>,
    searchQuery: String,
    dateRange: AdminDateRange,
    adminRole: AdminRole,
    viewModel: AdminViewModel
) {
    if (!adminRole.canAccessChatContent) {
        RestrictedRolePlaceholder("Chat & Message content inspection is restricted for ${adminRole.label}.")
        return
    }

    var viewMode by remember { mutableStateOf("BY_CHAT") } // BY_CHAT vs ALL_MESSAGES
    var chatFilter by remember { mutableStateOf("ALL") } // ALL, DIRECT, GROUP
    var typeFilter by remember { mutableStateOf("ALL") } // ALL, TEXT, IMAGE, VIDEO, AUDIO, VOICE, DOCUMENT

    val filteredChats = remember(chats, searchQuery, chatFilter) {
        chats.filter { c ->
            val typeOk = when (chatFilter) {
                "DIRECT" -> c.resolvedType() == ChatType.DIRECT
                "GROUP" -> c.resolvedType() == ChatType.GROUP
                else -> true
            }
            val memberNames = c.memberUids.mapNotNull { usersByUid[it]?.displayName }.joinToString(" ")
            val queryOk = searchQuery.isBlank() ||
                c.title.contains(searchQuery, true) ||
                c.lastMessageText.contains(searchQuery, true) ||
                memberNames.contains(searchQuery, true) ||
                c.id.contains(searchQuery, true)
            typeOk && queryOk
        }
    }

    Column(modifier = Modifier.fillMaxSize().padding(12.dp)) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.horizontalScroll(rememberScrollState())
        ) {
            AdminFilterChip(viewMode == "BY_CHAT", "Chats (${filteredChats.size})") { viewMode = "BY_CHAT" }
            AdminFilterChip(viewMode == "ALL_MESSAGES", "All Messages") { viewMode = "ALL_MESSAGES" }
            AdminFilterChip(chatFilter == "DIRECT", "1:1 Chats") {
                chatFilter = if (chatFilter == "DIRECT") "ALL" else "DIRECT"
            }
            AdminFilterChip(chatFilter == "GROUP", "Groups") {
                chatFilter = if (chatFilter == "GROUP") "ALL" else "GROUP"
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.horizontalScroll(rememberScrollState())
        ) {
            listOf("ALL", "TEXT", "IMAGE", "VIDEO", "AUDIO", "VOICE", "DOCUMENT").forEach { t ->
                AdminFilterChip(typeFilter == t, t) { typeFilter = t }
            }
        }
        Spacer(Modifier.height(8.dp))

        if (viewMode == "BY_CHAT") {
            LazyColumn(modifier = Modifier.weight(0.38f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(filteredChats, key = { it.id }) { chat ->
                    val selected = chat.id == selectedChatId
                    val memberSummary = chat.memberUids.take(3).joinToString(", ") {
                        usersByUid[it]?.displayName ?: it.take(6)
                    }
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = if (selected) AdminPurplePrimary.copy(alpha = 0.32f) else AdminNavyCard
                        ),
                        modifier = Modifier.fillMaxWidth().clickable { viewModel.selectChat(chat.id) }
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.padding(10.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = chat.title.ifBlank { "DM: $memberSummary" },
                                    color = AdminTextPrimary,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${chat.chatType} • $memberSummary",
                                    color = AdminCyanAccent,
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1
                                )
                                Text(
                                    text = chat.lastMessageText.ifBlank { "No recent message" },
                                    color = AdminTextMuted,
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (chat.autoDeleteSeconds > 0) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Filled.Timer, contentDescription = null, tint = AdminPurplePrimary, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(3.dp))
                                    Text(AutoDeletePreset.formatSeconds(chat.autoDeleteSeconds), color = AdminPurplePrimary, style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = if (selectedChatId == null) "Select a chat to inspect messages (audit-logged)" else "Non-Expired Messages",
                color = AdminTextMuted,
                style = MaterialTheme.typography.labelLarge
            )
            Spacer(Modifier.height(6.dp))
            AdminMessageListPane(
                state = selectedChatMessagesState,
                usersByUid = usersByUid,
                searchQuery = searchQuery,
                dateRange = dateRange,
                typeFilter = typeFilter,
                onDelete = { msg -> viewModel.deleteMessage(msg.chatId, msg) },
                modifier = Modifier.weight(0.62f)
            )
        } else {
            AdminMessageListPane(
                state = allMessagesState,
                usersByUid = usersByUid,
                searchQuery = searchQuery,
                dateRange = dateRange,
                typeFilter = typeFilter,
                onDelete = { msg -> viewModel.deleteMessage(msg.chatId, msg) },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun AdminMessageListPane(
    state: UiState<List<ChatMessage>>,
    usersByUid: Map<String, UserProfile>,
    searchQuery: String,
    dateRange: AdminDateRange,
    typeFilter: String,
    onDelete: (ChatMessage) -> Unit,
    modifier: Modifier = Modifier
) {
    val now = System.currentTimeMillis()
    when (state) {
        UiState.Loading -> Box(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        is UiState.Error -> Text(state.message, color = NexoraDangerRed, modifier = modifier)
        is UiState.Success -> {
            val filtered = state.data.filter { msg ->
                val typeOk = typeFilter == "ALL" || msg.messageType == typeFilter ||
                    (typeFilter == "TEXT" && (msg.messageType == "TEXT" || msg.messageType == "EMOJI" || msg.messageType == "STICKER"))
                val win = dateRange.windowMillis
                val rangeOk = win == null || ((now - (msg.createdAt?.toDate()?.time ?: 0L)) <= win)
                val qOk = searchQuery.isBlank() ||
                    msg.text.contains(searchQuery, true) ||
                    msg.senderName.contains(searchQuery, true) ||
                    msg.mediaName.contains(searchQuery, true)
                typeOk && rangeOk && qOk
            }
            if (filtered.isEmpty()) {
                Box(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Text("No active messages match this filter.", color = AdminTextMuted)
                }
            } else {
                LazyColumn(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(filtered, key = { "${it.chatId}_${it.id}" }) { msg ->
                        val receivers = msg.memberUids.filter { it != msg.senderId }
                            .joinToString(", ") { usersByUid[it]?.displayName ?: it.take(6) }
                            .ifBlank { "Chat members" }
                        Card(colors = CardDefaults.cardColors(containerColor = AdminNavyCard)) {
                            Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "From: ${msg.senderName} → To: $receivers",
                                            color = AdminCyanAccent,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = "${msg.messageType} • ${formatDateTime(msg.createdAt)} • ${
                                                if (msg.expiresAt != null) "Expires ${formatDateTime(msg.expiresAt)}" else "Permanent"
                                            }",
                                            color = AdminTextMuted,
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    }
                                    IconButton(onClick = { onDelete(msg) }) {
                                        Icon(Icons.Filled.Delete, contentDescription = "Delete message", tint = NexoraDangerRed)
                                    }
                                }
                                if (msg.deletedForEveryone) {
                                    Text("Deleted", color = AdminTextMuted, style = MaterialTheme.typography.bodySmall)
                                } else {
                                    when (msg.resolvedType()) {
                                        MessageType.IMAGE -> {
                                            if (msg.mediaUrl.isNotBlank()) {
                                                AsyncImage(
                                                    model = msg.mediaUrl,
                                                    contentDescription = msg.mediaName,
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.fillMaxWidth().height(160.dp).clip(RoundedCornerShape(10.dp))
                                                )
                                            }
                                            if (msg.text.isNotBlank()) Text(msg.text, color = AdminTextPrimary)
                                        }
                                        MessageType.VIDEO -> {
                                            if (msg.mediaUrl.isNotBlank()) InlineVideoPlayer(mediaUrl = msg.mediaUrl)
                                            if (msg.text.isNotBlank()) Text(msg.text, color = AdminTextPrimary)
                                        }
                                        MessageType.AUDIO, MessageType.VOICE -> {
                                            if (msg.mediaUrl.isNotBlank()) {
                                                InlineAudioPlayer(
                                                    mediaUrl = msg.mediaUrl,
                                                    label = msg.mediaName.ifBlank { msg.messageType },
                                                    durationMs = msg.mediaDurationMs
                                                )
                                            }
                                        }
                                        MessageType.DOCUMENT -> {
                                            DocumentAttachmentCard(
                                                fileName = msg.mediaName,
                                                sizeBytes = msg.mediaSizeBytes,
                                                mediaUrl = msg.mediaUrl,
                                                mimeType = msg.mediaMimeType
                                            )
                                        }
                                        else -> Text(msg.text.ifBlank { "(empty)" }, color = AdminTextPrimary)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AdminMediaStorageModuleTab(
    mediaState: UiState<List<MediaMetadata>>,
    storageLimitGb: Int,
    unlimitedStorage: Boolean,
    searchQuery: String,
    dateRange: AdminDateRange,
    adminRole: AdminRole,
    viewModel: AdminViewModel,
    onOpenSetupAndCache: () -> Unit
) {
    if (!adminRole.canAccessChatContent) {
        RestrictedRolePlaceholder("Media Storage management is restricted for ${adminRole.label}.")
        return
    }

    var typeFilter by remember { mutableStateOf("ALL") }
    val items = (mediaState as? UiState.Success)?.data.orEmpty()
    val now = System.currentTimeMillis()
    val totalBytes = remember(items) { items.sumOf { it.sizeBytes.toLong().coerceAtLeast(0L) } }
    val limitBytes = storageLimitGb.toLong().coerceAtLeast(1L) * 1024L * 1024L * 1024L
    val fraction = if (unlimitedStorage) 1f else (totalBytes.toFloat() / limitBytes.toFloat()).coerceIn(0f, 1f)

    val filtered = remember(items, typeFilter, searchQuery, dateRange) {
        items.filter { m ->
            val typeOk = typeFilter == "ALL" || m.mediaType == typeFilter
            val win = dateRange.windowMillis
            val rangeOk = win == null || ((now - (m.createdAt?.toDate()?.time ?: 0L)) <= win)
            val qOk = searchQuery.isBlank() ||
                m.fileName.contains(searchQuery, true) ||
                m.senderName.contains(searchQuery, true) ||
                m.mimeType.contains(searchQuery, true)
            typeOk && rangeOk && qOk
        }
    }

    Column(modifier = Modifier.fillMaxSize().padding(12.dp)) {
        Card(colors = CardDefaults.cardColors(containerColor = AdminNavyCard), modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = if (unlimitedStorage) "Media Storage: ${formatBytes(totalBytes)} / Unlimited" else "Media Storage: ${formatBytes(totalBytes)} / $storageLimitGb GB",
                        color = AdminTextPrimary,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f)
                    )
                    if (adminRole.canManageSettings) {
                        OutlinedButton(onClick = onOpenSetupAndCache) {
                            Text("Cache & Quota", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
                LinearProgressIndicator(
                    progress = { fraction },
                    color = if (unlimitedStorage) NexoraOnlineGreen else AdminPurplePrimary,
                    modifier = Modifier.fillMaxWidth().height(8.dp)
                )
                Text(
                    text = "${items.size} indexed files across Images, Videos, Audio, Voice & Documents" + if (unlimitedStorage) " • Unlimited mode active" else "",
                    color = AdminTextMuted,
                    style = MaterialTheme.typography.labelSmall
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.horizontalScroll(rememberScrollState())
        ) {
            listOf("ALL" to "All", "IMAGE" to "Images", "VIDEO" to "Videos", "AUDIO" to "Audio", "VOICE" to "Voice Notes", "DOCUMENT" to "Docs").forEach { (k, lbl) ->
                AdminFilterChip(typeFilter == k, lbl) { typeFilter = k }
            }
        }
        Spacer(Modifier.height(8.dp))
        if (mediaState is UiState.Loading) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        } else if (filtered.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("No active media files found.", color = AdminTextMuted)
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(filtered, key = { it.id }) { m ->
                    Card(colors = CardDefaults.cardColors(containerColor = AdminNavyCard)) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("${m.mediaType} • ${m.fileName}", color = AdminTextPrimary, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("By ${m.senderName} • ${formatBytes(m.sizeBytes.toLong())} • ${formatDateTime(m.createdAt)}", color = AdminTextMuted, style = MaterialTheme.typography.labelSmall)
                                }
                                IconButton(onClick = { viewModel.deleteMedia(m) }) {
                                    Icon(Icons.Filled.Delete, contentDescription = "Delete media", tint = NexoraDangerRed)
                                }
                            }
                            when (m.resolvedMediaType()) {
                                MessageType.IMAGE -> if (m.downloadUrl.isNotBlank()) {
                                    AsyncImage(
                                        model = m.downloadUrl,
                                        contentDescription = m.fileName,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxWidth().height(150.dp).clip(RoundedCornerShape(10.dp))
                                    )
                                }
                                MessageType.VIDEO -> if (m.downloadUrl.isNotBlank()) InlineVideoPlayer(mediaUrl = m.downloadUrl)
                                MessageType.AUDIO, MessageType.VOICE -> if (m.downloadUrl.isNotBlank()) {
                                    InlineAudioPlayer(mediaUrl = m.downloadUrl, label = m.fileName, durationMs = m.durationMs)
                                }
                                else -> DocumentAttachmentCard(m.fileName, m.sizeBytes, m.downloadUrl, m.mimeType)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AdminGroupsModuleTab(
    chats: List<ChatThread>,
    searchQuery: String,
    adminRole: AdminRole,
    viewModel: AdminViewModel,
    onInspectGroup: (String) -> Unit
) {
    val groups = remember(chats, searchQuery) {
        chats.filter {
            it.resolvedType() == ChatType.GROUP &&
                (searchQuery.isBlank() || it.title.contains(searchQuery, true) || it.description.contains(searchQuery, true))
        }
    }
    var timerTargetChat by remember { mutableStateOf<ChatThread?>(null) }

    LazyColumn(modifier = Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (groups.isEmpty()) {
            item { Text("No groups created yet.", color = AdminTextMuted, modifier = Modifier.padding(16.dp)) }
        } else {
            items(groups, key = { it.id }) { group ->
                Card(colors = CardDefaults.cardColors(containerColor = AdminNavyCard)) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(group.title.ifBlank { "Untitled Group" }, color = AdminTextPrimary, fontWeight = FontWeight.Bold)
                        Text("${group.memberUids.size} members • ${group.adminUids.size} group admins • Auto-delete: ${AutoDeletePreset.formatSeconds(group.autoDeleteSeconds)}", color = AdminTextMuted, style = MaterialTheme.typography.bodySmall)
                        if (group.description.isNotBlank()) {
                            Text(group.description, color = AdminCyanAccent, style = MaterialTheme.typography.labelSmall)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (adminRole.canAccessChatContent) {
                                OutlinedButton(onClick = { onInspectGroup(group.id) }) {
                                    Text("Inspect Chat")
                                }
                                OutlinedButton(onClick = { timerTargetChat = group }) {
                                    Icon(Icons.Filled.Timer, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Auto-Delete")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    timerTargetChat?.let { g ->
        AutoDeleteTimerDialog(
            currentSeconds = g.autoDeleteSeconds,
            onDismiss = { timerTargetChat = null },
            onSelectSeconds = { sec ->
                viewModel.setChatAutoDeleteTimer(g.id, sec)
                timerTargetChat = null
            }
        )
    }
}

@Composable
fun AdminCallsModuleTab(
    calls: List<CallSession>,
    searchQuery: String,
    dateRange: AdminDateRange
) {
    var typeFilter by remember { mutableStateOf("ALL") } // ALL, AUDIO, VIDEO
    var statusFilter by remember { mutableStateOf("ALL") } // ALL, ACTIVE, ENDED, MISSED
    val now = System.currentTimeMillis()

    val filtered = remember(calls, typeFilter, statusFilter, searchQuery, dateRange) {
        calls.filter { c ->
            val tOk = typeFilter == "ALL" || c.callType == typeFilter
            val st = c.resolvedStatus()
            val sOk = when (statusFilter) {
                "ACTIVE" -> st == CallStatus.ACTIVE || st == CallStatus.RINGING
                "ENDED" -> st == CallStatus.ENDED
                "MISSED" -> st == CallStatus.MISSED || st == CallStatus.REJECTED
                else -> true
            }
            val win = dateRange.windowMillis
            val rOk = win == null || ((now - (c.createdAt?.toDate()?.time ?: 0L)) <= win)
            val qOk = searchQuery.isBlank() || c.callerName.contains(searchQuery, true) || c.roomName.contains(searchQuery, true) || c.id.contains(searchQuery, true)
            tOk && sOk && rOk && qOk
        }
    }

    Column(modifier = Modifier.fillMaxSize().padding(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
            AdminFilterChip(typeFilter == "ALL", "All Calls") { typeFilter = "ALL" }
            AdminFilterChip(typeFilter == "AUDIO", "Audio Calls") { typeFilter = "AUDIO" }
            AdminFilterChip(typeFilter == "VIDEO", "Video Calls") { typeFilter = "VIDEO" }
            AdminFilterChip(statusFilter == "ACTIVE", "Active") { statusFilter = if (statusFilter == "ACTIVE") "ALL" else "ACTIVE" }
            AdminFilterChip(statusFilter == "ENDED", "Completed") { statusFilter = if (statusFilter == "ENDED") "ALL" else "ENDED" }
            AdminFilterChip(statusFilter == "MISSED", "Missed") { statusFilter = if (statusFilter == "MISSED") "ALL" else "MISSED" }
        }
        Spacer(Modifier.height(8.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(filtered, key = { it.id }) { call ->
                Card(colors = CardDefaults.cardColors(containerColor = AdminNavyCard)) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            Text("${call.callType} • ${call.callerName} (${if (call.groupCall) "Group" else "1:1"})", color = AdminTextPrimary, fontWeight = FontWeight.SemiBold)
                            Text(call.status, color = if (call.resolvedStatus() == CallStatus.ACTIVE) NexoraOnlineGreen else AdminCyanAccent, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                        }
                        Text("Call ID: ${call.id.take(12)} • Duration: ${formatDurationSeconds(call.durationSeconds)} • Quality: ${call.qualityPreset}", color = AdminTextMuted, style = MaterialTheme.typography.bodySmall)
                        Text("Participants: ${call.participantUids.size} • Recording: ${call.recordingStatus} • ${formatDateTime(call.createdAt)}", color = AdminTextMuted, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }
}

@Composable
fun AdminRecordingsModuleTab(
    recordings: List<CallRecording>,
    searchQuery: String,
    adminRole: AdminRole,
    activePlaybackUrl: String?,
    activePlaybackTitle: String?,
    viewModel: AdminViewModel
) {
    if (!adminRole.canAccessRecordings) {
        RestrictedRolePlaceholder("Call Recording playback & management requires Super Admin, Admin, or Content Reviewer role.")
        return
    }

    val context = LocalContext.current
    var typeFilter by remember { mutableStateOf("ALL") } // ALL, AUDIO, VIDEO
    val filtered = remember(recordings, typeFilter, searchQuery) {
        recordings.filter { r ->
            val tOk = typeFilter == "ALL" || r.callType == typeFilter
            val qOk = searchQuery.isBlank() || r.callId.contains(searchQuery, true) || r.roomName.contains(searchQuery, true)
            tOk && qOk
        }
    }

    Column(modifier = Modifier.fillMaxSize().padding(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AdminFilterChip(typeFilter == "ALL", "All (${recordings.size})") { typeFilter = "ALL" }
            AdminFilterChip(typeFilter == "AUDIO", "Audio Recordings") { typeFilter = "AUDIO" }
            AdminFilterChip(typeFilter == "VIDEO", "Video Recordings") { typeFilter = "VIDEO" }
        }
        Spacer(Modifier.height(8.dp))

        if (!activePlaybackUrl.isNullOrBlank()) {
            Text(activePlaybackTitle ?: "Secure Playback", color = AdminCyanAccent, style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.height(4.dp))
            InlineVideoPlayer(mediaUrl = activePlaybackUrl)
            Spacer(Modifier.height(6.dp))
            OutlinedButton(onClick = viewModel::closePlayback) { Text("Close Secure Player") }
            Spacer(Modifier.height(8.dp))
        }

        if (filtered.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("No consent-verified call recordings match this filter.", color = AdminTextMuted)
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(filtered, key = { it.id }) { rec ->
                    Card(colors = CardDefaults.cardColors(containerColor = AdminNavyCard)) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("${rec.callType} Call • ID: ${rec.callId}", color = AdminTextPrimary, fontWeight = FontWeight.Bold)
                            Text("Room: ${rec.roomName} • Status: ${rec.status} • Duration: ${formatDurationSeconds(rec.durationSeconds)}", color = AdminTextMuted, style = MaterialTheme.typography.bodySmall)
                            Text("Recorded: ${formatDateTime(rec.createdAt)} • Retention: ${rec.retentionDays}d • Expires: ${formatDateTime(rec.expiresAt)}", color = AdminTextMuted, style = MaterialTheme.typography.labelSmall)
                            Text("Consent Verified (${rec.consentedUids.size}/${rec.participantUids.size}): ${rec.consentedUids.joinToString()}", color = AdminCyanAccent, style = MaterialTheme.typography.labelSmall)
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.horizontalScroll(rememberScrollState())
                            ) {
                                if (rec.status == "ACTIVE") {
                                    Button(
                                        onClick = { viewModel.playRecording(rec) },
                                        colors = ButtonDefaults.buttonColors(containerColor = AdminBlueSecondary)
                                    ) {
                                        Icon(Icons.Filled.PlayCircle, contentDescription = null)
                                        Spacer(Modifier.width(4.dp))
                                        Text("Play")
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            viewModel.requestRecordingDownload(rec) { url, target ->
                                                enqueueAuthorizedDownload(context, url, "nexora_${target.callId}.mp4")
                                            }
                                        }
                                    ) {
                                        Icon(Icons.Filled.Download, contentDescription = null)
                                        Spacer(Modifier.width(4.dp))
                                        Text("Download")
                                    }
                                    OutlinedButton(onClick = { viewModel.updateRetentionDays(rec.id, 7) }) { Text("7d") }
                                    OutlinedButton(onClick = { viewModel.updateRetentionDays(rec.id, 30) }) { Text("30d") }
                                    OutlinedButton(onClick = { viewModel.updateRetentionDays(rec.id, 90) }) { Text("90d") }
                                }
                                OutlinedButton(onClick = { viewModel.deleteRecording(rec) }) {
                                    Icon(Icons.Filled.Delete, contentDescription = null, tint = NexoraDangerRed)
                                    Spacer(Modifier.width(4.dp))
                                    Text("Delete", color = NexoraDangerRed)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AdminGlobalSettingsModuleTab(
    currentSettings: GlobalAppSettings,
    adminRole: AdminRole,
    viewModel: AdminViewModel
) {
    var registrationEnabled by remember(currentSettings) { mutableStateOf(currentSettings.registrationEnabled) }
    var messagingEnabled by remember(currentSettings) { mutableStateOf(currentSettings.messagingEnabled) }
    var audioCallingEnabled by remember(currentSettings) { mutableStateOf(currentSettings.audioCallingEnabled) }
    var videoCallingEnabled by remember(currentSettings) { mutableStateOf(currentSettings.videoCallingEnabled) }
    var groupCallingEnabled by remember(currentSettings) { mutableStateOf(currentSettings.groupCallingEnabled) }
    var recordingEnabled by remember(currentSettings) { mutableStateOf(currentSettings.recordingEnabled) }
    var maintenanceMode by remember(currentSettings) { mutableStateOf(currentSettings.maintenanceMode) }
    var maxUploadMb by remember(currentSettings) { mutableStateOf(currentSettings.maxUploadSizeMb.toString()) }
    var allowedTypesText by remember(currentSettings) { mutableStateOf(currentSettings.allowedFileTypes.joinToString(",")) }
    var defaultAutoDeleteSec by remember(currentSettings) { mutableIntStateOf(currentSettings.defaultAutoDeleteSeconds) }
    var customAutoDeleteInput by remember(currentSettings) { mutableStateOf("") }
    var retentionDays by remember(currentSettings) { mutableStateOf(currentSettings.recordingRetentionDays.toString()) }
    var storageLimitGb by remember(currentSettings) { mutableStateOf(currentSettings.storageLimitGb.toString()) }
    var unlimitedStorage by remember(currentSettings) { mutableStateOf(currentSettings.unlimitedStorage) }

    LaunchedEffect(currentSettings) {
        registrationEnabled = currentSettings.registrationEnabled
        messagingEnabled = currentSettings.messagingEnabled
        audioCallingEnabled = currentSettings.audioCallingEnabled
        videoCallingEnabled = currentSettings.videoCallingEnabled
        groupCallingEnabled = currentSettings.groupCallingEnabled
        recordingEnabled = currentSettings.recordingEnabled
        maintenanceMode = currentSettings.maintenanceMode
        maxUploadMb = currentSettings.maxUploadSizeMb.toString()
        allowedTypesText = currentSettings.allowedFileTypes.joinToString(",")
        defaultAutoDeleteSec = currentSettings.defaultAutoDeleteSeconds
        retentionDays = currentSettings.recordingRetentionDays.toString()
        storageLimitGb = currentSettings.storageLimitGb.toString()
        unlimitedStorage = currentSettings.unlimitedStorage
    }

    val editable = adminRole.canManageSettings
    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(14.dp)
    ) {
        if (!editable) {
            Text("Read-only view (Super Admin or Admin required to modify global settings)", color = NexoraWarningAmber, style = MaterialTheme.typography.bodySmall)
        }
        AdminSwitchCard("User Registration Enabled", "Allow new Google accounts to register", registrationEnabled, editable) { registrationEnabled = it }
        AdminSwitchCard("Messaging Enabled", "Global real-time chat & media toggle", messagingEnabled, editable) { messagingEnabled = it }
        AdminSwitchCard("Audio Calling Enabled", "Enable 1:1 & group audio calling", audioCallingEnabled, editable) { audioCallingEnabled = it }
        AdminSwitchCard("Video Calling Enabled", "Enable HD / 4K video calling", videoCallingEnabled, editable) { videoCallingEnabled = it }
        AdminSwitchCard("Group Calling Enabled", "Enable multi-participant SFU rooms", groupCallingEnabled, editable) { groupCallingEnabled = it }
        AdminSwitchCard("Consent Call Recording Enabled", "Allow participants to request LiveKit Egress recording", recordingEnabled, editable) { recordingEnabled = it }
        AdminSwitchCard("Maintenance Mode", "Pause regular user app access while Admins stay active", maintenanceMode, editable) { maintenanceMode = it }

        HorizontalDivider(color = AdminNavySurface)
        Text("Auto-Delete & Privacy Policy", color = AdminCyanAccent, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        Text("Default Auto-Delete Presets (User & Admin Views)", color = AdminTextMuted, style = MaterialTheme.typography.labelSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
            AutoDeletePreset.entries.filter { it != AutoDeletePreset.CUSTOM }.forEach { preset ->
                AdminFilterChip(defaultAutoDeleteSec == preset.seconds, preset.label) {
                    if (editable) defaultAutoDeleteSec = preset.seconds
                }
            }
        }
        OutlinedTextField(
            value = customAutoDeleteInput,
            onValueChange = { customAutoDeleteInput = it.filter { ch -> ch.isDigit() } },
            enabled = editable,
            label = { Text("Custom Default Auto-Delete (seconds, optional)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = retentionDays,
            onValueChange = { retentionDays = it.filter { ch -> ch.isDigit() } },
            enabled = editable,
            label = { Text("Call Recording Retention (days, 1-365)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = maxUploadMb,
            onValueChange = { maxUploadMb = it.filter { ch -> ch.isDigit() } },
            enabled = editable,
            label = { Text("Max File Upload Size (MB, 1-500)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = allowedTypesText,
            onValueChange = { allowedTypesText = it },
            enabled = editable,
            label = { Text("Allowed File Types (comma separated)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        AdminSwitchCard(
            title = "Unlimited Storage Quota",
            subtitle = "Use Unlimited storage instead of 50 GB limit",
            checked = unlimitedStorage,
            enabled = editable
        ) { unlimitedStorage = it }
        if (!unlimitedStorage) {
            OutlinedTextField(
                value = storageLimitGb,
                onValueChange = { storageLimitGb = it.filter { ch -> ch.isDigit() } },
                enabled = editable,
                label = { Text("Storage Quota Limit (GB)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }

        if (editable) {
            Button(
                onClick = {
                    val customSec = customAutoDeleteInput.toIntOrNull()
                    val finalAutoSec = if (customSec != null && customSec >= 10) customSec else defaultAutoDeleteSec
                    val updated = currentSettings.copy(
                        registrationEnabled = registrationEnabled,
                        messagingEnabled = messagingEnabled,
                        audioCallingEnabled = audioCallingEnabled,
                        videoCallingEnabled = videoCallingEnabled,
                        groupCallingEnabled = groupCallingEnabled,
                        recordingEnabled = recordingEnabled,
                        maintenanceMode = maintenanceMode,
                        maxUploadSizeMb = (maxUploadMb.toIntOrNull() ?: 50).coerceIn(1, 500),
                        allowedFileTypes = allowedTypesText.split(",").map { it.trim().lowercase() }.filter { it.isNotBlank() },
                        defaultAutoDeleteSeconds = finalAutoSec.coerceIn(0, 31536000),
                        recordingRetentionDays = (retentionDays.toIntOrNull() ?: 30).coerceIn(1, 365),
                        storageLimitGb = (storageLimitGb.toIntOrNull() ?: 50).coerceIn(1, 100000),
                        unlimitedStorage = unlimitedStorage
                    )
                    viewModel.saveGlobalSettings(updated)
                },
                colors = ButtonDefaults.buttonColors(containerColor = AdminPurplePrimary),
                modifier = Modifier.fillMaxWidth().height(50.dp).testTag("save_global_settings_button")
            ) {
                Icon(Icons.Filled.Save, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Save & Enforce Global Settings", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
fun AdminRolesModuleTab(
    admins: List<AdminUser>,
    users: List<UserProfile>,
    callerRole: AdminRole,
    viewModel: AdminViewModel
) {
    if (!callerRole.canManageRoles) {
        RestrictedRolePlaceholder("Admin Role Management requires Super Admin or Admin privileges.")
        return
    }

    var showAssignDialog by remember { mutableStateOf(false) }
    var targetUid by remember { mutableStateOf("") }
    var targetEmail by remember { mutableStateOf("") }
    var targetName by remember { mutableStateOf("") }
    var selectedRole by remember { mutableStateOf(AdminRole.MODERATOR) }
    var reasonInput by remember { mutableStateOf("Authorized staff assignment") }

    Column(modifier = Modifier.fillMaxSize().padding(12.dp)) {
        Button(
            onClick = { showAssignDialog = true },
            colors = ButtonDefaults.buttonColors(containerColor = AdminPurplePrimary),
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Filled.PersonAdd, contentDescription = null)
            Spacer(Modifier.width(6.dp))
            Text("Assign Admin Role")
        }
        Spacer(Modifier.height(10.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(admins, key = { it.uid.ifBlank { it.id } }) { admin ->
                val roleEnum = admin.resolvedRole()
                Card(colors = CardDefaults.cardColors(containerColor = AdminNavyCard)) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(12.dp)) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${admin.displayName.ifBlank { admin.email }} (${roleEnum.label})", color = AdminTextPrimary, fontWeight = FontWeight.Bold)
                            Text("${admin.email} • UID: ${admin.uid.take(10)}", color = AdminTextMuted, style = MaterialTheme.typography.bodySmall)
                            Text(roleEnum.summary, color = AdminCyanAccent, style = MaterialTheme.typography.labelSmall)
                        }
                        if (roleEnum != AdminRole.SUPER_ADMIN || callerRole == AdminRole.SUPER_ADMIN) {
                            OutlinedButton(
                                onClick = {
                                    viewModel.assignAdminRole(
                                        targetUid = admin.uid.ifBlank { admin.id },
                                        targetEmail = admin.email,
                                        targetDisplayName = admin.displayName,
                                        role = roleEnum,
                                        active = !admin.active,
                                        reason = if (admin.active) "Deactivated admin" else "Reactivated admin"
                                    )
                                }
                            ) {
                                Text(if (admin.active) "Disable" else "Enable", color = if (admin.active) NexoraDangerRed else NexoraOnlineGreen)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAssignDialog) {
        AlertDialog(
            onDismissRequest = { showAssignDialog = false },
            title = { Text("Assign Admin Role") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
                    if (users.isNotEmpty()) {
                        Text("Quick Select User:", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                            users.take(10).forEach { u ->
                                FilterChip(
                                    selected = targetUid == u.userId,
                                    onClick = {
                                        targetUid = u.userId
                                        targetName = u.displayName
                                        if (targetEmail.isBlank()) targetEmail = "${u.username}@nexora.local"
                                    },
                                    label = { Text(u.displayName) }
                                )
                            }
                        }
                    }
                    OutlinedTextField(value = targetUid, onValueChange = { targetUid = it }, label = { Text("Firebase User UID") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = targetEmail, onValueChange = { targetEmail = it }, label = { Text("Email") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = targetName, onValueChange = { targetName = it }, label = { Text("Display Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Text("Role:", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                    AdminRole.entries.filter { callerRole == AdminRole.SUPER_ADMIN || it != AdminRole.SUPER_ADMIN }.forEach { r ->
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable { selectedRole = r }) {
                            RadioButton(selected = selectedRole == r, onClick = { selectedRole = r })
                            Column {
                                Text(r.label, fontWeight = FontWeight.SemiBold)
                                Text(r.summary, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    OutlinedTextField(value = reasonInput, onValueChange = { reasonInput = it }, label = { Text("Reason") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(
                    enabled = targetUid.isNotBlank(),
                    onClick = {
                        viewModel.assignAdminRole(targetUid.trim(), targetEmail.trim(), targetName.trim(), selectedRole, true, reasonInput)
                        showAssignDialog = false
                    }
                ) { Text("Assign") }
            },
            dismissButton = {
                TextButton(onClick = { showAssignDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
fun AdminAuditLogsModuleTab(
    auditLogs: List<AuditLog>,
    deletionLogs: List<DeletionLog>,
    searchQuery: String
) {
    var mode by remember { mutableStateOf("AUDIT") } // AUDIT vs DELETIONS
    var resultFilter by remember { mutableStateOf("ALL") }

    Column(modifier = Modifier.fillMaxSize().padding(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
            AdminFilterChip(mode == "AUDIT", "Audit Trail (${auditLogs.size})") { mode = "AUDIT" }
            AdminFilterChip(mode == "DELETIONS", "Auto-Delete Logs (${deletionLogs.size})") { mode = "DELETIONS" }
            if (mode == "AUDIT") {
                AdminFilterChip(resultFilter == "SUCCESS", "Success") { resultFilter = if (resultFilter == "SUCCESS") "ALL" else "SUCCESS" }
                AdminFilterChip(resultFilter == "DENIED", "Denied") { resultFilter = if (resultFilter == "DENIED") "ALL" else "DENIED" }
            }
        }
        Spacer(Modifier.height(8.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (mode == "AUDIT") {
                val filtered = auditLogs.filter { l ->
                    (resultFilter == "ALL" || l.result == resultFilter) &&
                        (searchQuery.isBlank() || l.action.contains(searchQuery, true) || l.adminEmail.contains(searchQuery, true) || l.targetId.contains(searchQuery, true))
                }
                items(filtered, key = { it.id }) { log ->
                    Card(colors = CardDefaults.cardColors(containerColor = AdminNavyCard)) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                Text(log.action, color = AdminTextPrimary, fontWeight = FontWeight.Bold)
                                Text(log.result, color = if (log.result == "SUCCESS") NexoraOnlineGreen else NexoraDangerRed, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                            }
                            Text("${log.adminEmail.ifBlank { log.adminUid.take(10) }} (${log.adminRole}) → ${log.targetType}:${log.targetId.take(14)}", color = AdminCyanAccent, style = MaterialTheme.typography.labelSmall)
                            if (log.reason.isNotBlank()) Text(log.reason, color = AdminTextMuted, style = MaterialTheme.typography.bodySmall)
                            Text(formatDateTime(log.createdAt), color = AdminTextMuted, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            } else {
                val filteredDel = deletionLogs.filter { d ->
                    searchQuery.isBlank() || d.itemType.contains(searchQuery, true) || d.itemId.contains(searchQuery, true)
                }
                items(filteredDel, key = { it.id }) { d ->
                    Card(colors = CardDefaults.cardColors(containerColor = AdminNavyCard)) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Purged ${d.itemType} • ID: ${d.itemId.take(12)}", color = AdminTextPrimary, fontWeight = FontWeight.SemiBold)
                            Text("Storage Object Purged: ${if (d.hadStorageObject) "Yes" else "No"} • Expired: ${formatDateTime(d.expiredAt)}", color = AdminTextMuted, style = MaterialTheme.typography.bodySmall)
                            Text("Deleted At: ${formatDateTime(d.deletedAt)} (No content retained)", color = AdminCyanAccent, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AdminFilterChip(selected: Boolean, label: String, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label, maxLines = 1) },
        colors = FilterChipDefaults.filterChipColors(
            containerColor = AdminNavySurface,
            labelColor = AdminTextMuted,
            selectedContainerColor = AdminPurplePrimary,
            selectedLabelColor = Color.White
        )
    )
}

@Composable
private fun AdminSwitchCard(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Card(colors = CardDefaults.cardColors(containerColor = AdminNavyCard)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(12.dp)) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, color = AdminTextPrimary, fontWeight = FontWeight.SemiBold)
                Text(subtitle, color = AdminTextMuted, style = MaterialTheme.typography.bodySmall)
            }
            Switch(checked = checked, enabled = enabled, onCheckedChange = onCheckedChange)
        }
    }
}

@Composable
fun RestrictedRolePlaceholder(message: String) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier.fillMaxSize().padding(28.dp)
    ) {
        Icon(Icons.Filled.Lock, contentDescription = "Restricted", tint = NexoraWarningAmber, modifier = Modifier.size(48.dp))
        Spacer(Modifier.height(12.dp))
        Text("Restricted by Role Policy", color = AdminTextPrimary, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        Text(message, color = AdminTextMuted, style = MaterialTheme.typography.bodySmall)
    }
}

private fun enqueueAuthorizedDownload(context: Context, url: String, fileName: String) {
    runCatching {
        val req = DownloadManager.Request(Uri.parse(url))
            .setTitle(fileName)
            .setDescription("Authorized Nexora Admin Recording Download")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName)
        val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        dm.enqueue(req)
    }
}

fun formatBytes(bytes: Long): String {
    if (bytes < 1024) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024) return String.format(Locale.US, "%.1f KB", kb)
    val mb = kb / 1024.0
    if (mb < 1024) return String.format(Locale.US, "%.1f MB", mb)
    return String.format(Locale.US, "%.2f GB", mb / 1024.0)
}

fun formatDateTime(ts: com.google.firebase.Timestamp?): String {
    if (ts == null) return "N/A"
    return SimpleDateFormat("MMM d, h:mm a", Locale.getDefault()).format(ts.toDate())
}
