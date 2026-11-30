package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Forward
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.EmojiEmotions
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.call.VoiceRecorderHelper
import com.example.data.model.AutoDeletePreset
import com.example.data.model.CallType
import com.example.data.model.ChatMessage
import com.example.data.model.ChatThread
import com.example.data.model.ChatType
import com.example.data.model.MessageType
import com.example.data.model.UiState
import com.example.ui.components.DocumentAttachmentCard
import com.example.ui.components.InlineAudioPlayer
import com.example.ui.components.InlineVideoPlayer
import com.example.ui.components.MessageStatusTicks
import com.example.ui.components.UserAvatar
import com.example.ui.components.formatLastSeenLabel
import com.example.ui.components.formatTimestampShort
import com.example.ui.theme.NexoraChatWallpaperDark
import com.example.ui.theme.NexoraChatWallpaperLight
import com.example.ui.theme.NexoraDangerRed
import com.example.ui.theme.NexoraOnlineGreen
import com.example.ui.theme.NexoraReceivedBubbleDark
import com.example.ui.theme.NexoraReceivedBubbleLight
import com.example.ui.theme.NexoraSentBubbleDark
import com.example.ui.theme.NexoraSentBubbleLight
import com.example.ui.viewmodel.ChatViewModel
import com.example.ui.viewmodel.MainViewModel
import kotlinx.coroutines.launch
import java.io.File

private val QUICK_EMOJIS = listOf("😀", "😂", "❤️", "👍", "🔥", "🎉", "🙏", "😎", "😍", "😮", "😢", "👏")
private val STICKER_ITEMS = listOf(
    "🚀" to "Launch",
    "🎉" to "Celebrate",
    "💜" to "Nexora Love",
    "⚡" to "Instant",
    "🤝" to "Deal",
    "🌟" to "Star",
    "🎧" to "Vibes",
    "🛡️" to "Verified"
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ChatDetailScreen(
    chatViewModel: ChatViewModel,
    mainViewModel: MainViewModel,
    onBack: () -> Unit,
    onOpenGroupInfo: (String) -> Unit,
    onOpenCall: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val chatState by chatViewModel.chatThread.collectAsStateWithLifecycle()
    val messagesState by chatViewModel.messages.collectAsStateWithLifecycle()
    val replyingTo by chatViewModel.replyingTo.collectAsStateWithLifecycle()
    val searchQuery by chatViewModel.searchQuery.collectAsStateWithLifecycle()
    val statusBanner by chatViewModel.statusBanner.collectAsStateWithLifecycle()
    val isUploading by chatViewModel.isUploading.collectAsStateWithLifecycle()

    val currentUserProfileState by mainViewModel.currentUserProfile.collectAsStateWithLifecycle()
    val contactsState by mainViewModel.contacts.collectAsStateWithLifecycle()
    val allChatsState by mainViewModel.chats.collectAsStateWithLifecycle()
    val globalSettings by mainViewModel.globalAppSettings.collectAsStateWithLifecycle()
    val mainActionMsg by mainViewModel.actionMessage.collectAsStateWithLifecycle()

    val currentUserProfile = (currentUserProfileState as? UiState.Success)?.data
    val messagingBlockedReason = when {
        currentUserProfile?.suspended == true -> "Your account is suspended: messaging is disabled."
        globalSettings.maintenanceMode -> "Nexora Connect is in maintenance mode."
        !globalSettings.messagingEnabled -> "Messaging is currently disabled by Administrator."
        else -> null
    }
    val contactsMap = remember(contactsState) {
        (contactsState as? UiState.Success)?.data?.associateBy { it.userId }.orEmpty()
    }
    val allChats = (allChatsState as? UiState.Success)?.data.orEmpty()
    val chat = (chatState as? UiState.Success)?.data

    var draftText by remember { mutableStateOf("") }
    var showSearch by remember { mutableStateOf(false) }
    var showEmojiStickerTray by remember { mutableStateOf(false) }
    var showAttachMenu by remember { mutableStateOf(false) }
    var showTimerDialog by remember { mutableStateOf(false) }
    var selectedMessageForAction by remember { mutableStateOf<ChatMessage?>(null) }
    var messageToForward by remember { mutableStateOf<ChatMessage?>(null) }

    val voiceRecorder = remember { VoiceRecorderHelper(context) }
    var isRecordingVoice by remember { mutableStateOf(false) }
    var cameraUri by remember { mutableStateOf<Uri?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            if (isRecordingVoice) voiceRecorder.cancelRecording()
        }
    }

    // Photo Picker (Zero-Permission per Play Policy)
    val photoPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            val mime = context.contentResolver.getType(uri).orEmpty()
            val msgType = if (mime.startsWith("video/")) MessageType.VIDEO else MessageType.IMAGE
            chatViewModel.uploadAndSendMedia(
                context = context,
                uri = uri,
                messageType = msgType,
                senderProfile = currentUserProfile,
                mimeType = mime
            )
        }
    }

    // SAF Document & Audio Picker (Zero-Permission)
    val docPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val mime = context.contentResolver.getType(uri).orEmpty()
            val name = queryFileName(context, uri)
            val msgType = if (mime.startsWith("audio/")) MessageType.AUDIO else MessageType.DOCUMENT
            chatViewModel.uploadAndSendMedia(
                context = context,
                uri = uri,
                messageType = msgType,
                senderProfile = currentUserProfile,
                fileName = name,
                mimeType = mime
            )
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicture()
    ) { success ->
        val uri = cameraUri
        if (success && uri != null) {
            chatViewModel.uploadAndSendMedia(
                context = context,
                uri = uri,
                messageType = MessageType.IMAGE,
                senderProfile = currentUserProfile,
                mimeType = "image/jpeg"
            )
        }
    }

    val cameraPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            val file = File(context.cacheDir, "cam_${System.currentTimeMillis()}.jpg")
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            cameraUri = uri
            cameraLauncher.launch(uri)
        }
    }

    val micPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            runCatching {
                voiceRecorder.startRecording()
                isRecordingVoice = true
            }
        }
    }

    val listState = rememberLazyListState()
    val visibleMessages = (messagesState as? UiState.Success)?.data.orEmpty()
    LaunchedEffect(visibleMessages.size) {
        if (visibleMessages.isNotEmpty()) {
            listState.animateScrollToItem(visibleMessages.lastIndex)
            chatViewModel.markVisibleMessagesRead(
                msgs = visibleMessages,
                readReceiptsEnabled = currentUserProfile?.readReceiptsEnabled ?: true
            )
        }
    }

    val isDark = isSystemInDarkTheme()
    val wallpaper = if (isDark) NexoraChatWallpaperDark else NexoraChatWallpaperLight
    val peer = chat?.let { resolvePeerProfile(it, mainViewModel.currentUserId, contactsMap) }
    val chatTitle = chat?.let { resolveChatDisplayName(it, mainViewModel.currentUserId, contactsMap) } ?: "Chat"
    val typingOthers = chat?.typingUids?.filter { it != mainViewModel.currentUserId }.orEmpty()
    val subtitle = when {
        typingOthers.isNotEmpty() -> "typing..."
        chat?.resolvedType() == ChatType.GROUP -> "${chat.memberUids.size} members"
        peer?.showOnlineStatus == true && peer.online -> "Online"
        peer != null -> formatLastSeenLabel(peer.lastSeenAt, peer.showLastSeen)
        else -> ""
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.clickable(enabled = chat?.resolvedType() == ChatType.GROUP) {
                            if (chat != null) onOpenGroupInfo(chat.id)
                        }
                    ) {
                        UserAvatar(
                            name = chatTitle,
                            avatarUrl = if (chat?.resolvedType() == ChatType.DIRECT) peer?.avatarUrl.orEmpty() else chat?.avatarUrl.orEmpty(),
                            size = 38.dp
                        )
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(chatTitle, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (subtitle.isNotBlank()) {
                                Text(
                                    text = subtitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (typingOthers.isNotEmpty()) Color(0xFFA7F3D0) else MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f)
                                )
                            }
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    titleContentColor = MaterialTheme.colorScheme.onPrimary,
                    navigationIconContentColor = MaterialTheme.colorScheme.onPrimary,
                    actionIconContentColor = MaterialTheme.colorScheme.onPrimary
                ),
                actions = {
                    if (chat != null) {
                        IconButton(onClick = {
                            scope.launch {
                                val res = mainViewModel.initiateCall(chat, CallType.AUDIO)
                                if (res.isSuccess) onOpenCall(res.getOrThrow())
                            }
                        }) {
                            Icon(Icons.Filled.Call, contentDescription = "Audio call")
                        }
                        IconButton(onClick = {
                            scope.launch {
                                val res = mainViewModel.initiateCall(chat, CallType.VIDEO)
                                if (res.isSuccess) onOpenCall(res.getOrThrow())
                            }
                        }) {
                            Icon(Icons.Filled.Videocam, contentDescription = "Video call")
                        }
                        IconButton(onClick = { showTimerDialog = true }) {
                            Icon(Icons.Filled.Timer, contentDescription = "Disappearing messages timer")
                        }
                        IconButton(onClick = { showSearch = !showSearch }) {
                            Icon(Icons.Filled.Search, contentDescription = "Search messages")
                        }
                        if (chat.resolvedType() == ChatType.GROUP) {
                            IconButton(onClick = { onOpenGroupInfo(chat.id) }) {
                                Icon(Icons.Filled.Info, contentDescription = "Group info")
                            }
                        }
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(wallpaper)
        ) {
            AnimatedVisibility(visible = showSearch) {
                Surface(color = MaterialTheme.colorScheme.surface) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = chatViewModel::setSearchQuery,
                        placeholder = { Text("Search in chat...") },
                        singleLine = true,
                        trailingIcon = {
                            IconButton(onClick = {
                                chatViewModel.setSearchQuery("")
                                showSearch = false
                            }) {
                                Icon(Icons.Filled.Close, contentDescription = "Close search")
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }

            if (chat != null && chat.autoDeleteSeconds > 0) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.9f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier.padding(vertical = 4.dp, horizontal = 12.dp)
                    ) {
                        Icon(Icons.Filled.Timer, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Disappearing messages ON (${AutoDeletePreset.formatSeconds(chat.autoDeleteSeconds)}) — backend enforced",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }

            val activeBanner = statusBanner ?: mainActionMsg
            if (!activeBanner.isNullOrBlank()) {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(activeBanner, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                        IconButton(onClick = {
                            chatViewModel.clearBanner()
                            mainViewModel.clearMessage()
                        }, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Filled.Close, contentDescription = "Dismiss", modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }

            if (isUploading) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            when (val state = messagesState) {
                UiState.Loading -> Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
                is UiState.Error -> Box(Modifier.weight(1f).fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                    Text(state.message, color = MaterialTheme.colorScheme.error)
                }
                is UiState.Success -> {
                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f).fillMaxWidth()
                    ) {
                        items(state.data, key = { it.id }) { msg ->
                            val isMine = msg.senderId == mainViewModel.currentUserId
                            MessageBubbleItem(
                                message = msg,
                                isMine = isMine,
                                isGroup = chat?.resolvedType() == ChatType.GROUP,
                                isDark = isDark,
                                onClickBubble = { selectedMessageForAction = msg }
                            )
                        }
                    }
                }
            }

            // Reply preview bar
            if (replyingTo != null) {
                Surface(color = MaterialTheme.colorScheme.surface) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Replying to ${replyingTo!!.senderName}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = replyingTo!!.text.ifBlank { replyingTo!!.mediaName.ifBlank { replyingTo!!.messageType } },
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(onClick = { chatViewModel.setReplyTarget(null) }) {
                            Icon(Icons.Filled.Close, contentDescription = "Cancel reply")
                        }
                    }
                }
            }

            // Emoji & Sticker Drawer
            AnimatedVisibility(visible = showEmojiStickerTray) {
                Surface(color = MaterialTheme.colorScheme.surface) {
                    Column(modifier = Modifier.fillMaxWidth().padding(10.dp)) {
                        Text("Quick Emojis", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            QUICK_EMOJIS.forEach { emoji ->
                                Text(
                                    text = emoji,
                                    fontSize = 24.sp,
                                    modifier = Modifier
                                        .clickable {
                                            draftText += emoji
                                            chatViewModel.onDraftChanged(draftText)
                                        }
                                        .padding(6.dp)
                                )
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Text("Nexora Stickers", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            STICKER_ITEMS.forEach { (icon, label) ->
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    modifier = Modifier.clickable {
                                        chatViewModel.sendSticker("$icon $label", currentUserProfile)
                                        showEmojiStickerTray = false
                                    }
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    ) {
                                        Text(icon, fontSize = 22.sp)
                                        Spacer(Modifier.width(4.dp))
                                        Text(label, style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Attachment Drawer
            AnimatedVisibility(visible = showAttachMenu) {
                Surface(color = MaterialTheme.colorScheme.surface) {
                    Row(
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        modifier = Modifier.fillMaxWidth().padding(12.dp)
                    ) {
                        AttachOption(Icons.Filled.PhotoLibrary, "Gallery") {
                            showAttachMenu = false
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                            )
                        }
                        AttachOption(Icons.Filled.CameraAlt, "Camera") {
                            showAttachMenu = false
                            val granted = ContextCompat.checkSelfPermission(
                                context, Manifest.permission.CAMERA
                            ) == PackageManager.PERMISSION_GRANTED
                            if (granted) {
                                val file = File(context.cacheDir, "cam_${System.currentTimeMillis()}.jpg")
                                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                                cameraUri = uri
                                cameraLauncher.launch(uri)
                            } else {
                                cameraPermLauncher.launch(Manifest.permission.CAMERA)
                            }
                        }
                        AttachOption(Icons.Outlined.Description, "PDF / Doc") {
                            showAttachMenu = false
                            docPickerLauncher.launch(arrayOf("application/pdf", "application/*", "text/*"))
                        }
                        AttachOption(Icons.Outlined.AudioFile, "Audio") {
                            showAttachMenu = false
                            docPickerLauncher.launch(arrayOf("audio/*"))
                        }
                    }
                }
            }

            // Composer Bar (enforces globalAppSettings.messagingEnabled & suspension)
            if (messagingBlockedReason != null) {
                Surface(
                    color = NexoraDangerRed.copy(alpha = 0.14f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = messagingBlockedReason,
                        color = NexoraDangerRed,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                    )
                }
            } else {
                Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 3.dp) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                    ) {
                        IconButton(onClick = {
                            showEmojiStickerTray = !showEmojiStickerTray
                            showAttachMenu = false
                        }) {
                            Icon(Icons.Filled.EmojiEmotions, contentDescription = "Emoji and stickers")
                        }
                        OutlinedTextField(
                            value = draftText,
                            onValueChange = {
                                draftText = it
                                chatViewModel.onDraftChanged(it)
                            },
                            placeholder = { Text(if (isRecordingVoice) "Recording voice note..." else "Message") },
                            enabled = !isRecordingVoice,
                            maxLines = 4,
                            shape = RoundedCornerShape(24.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("message_input")
                        )
                        IconButton(onClick = {
                            showAttachMenu = !showAttachMenu
                            showEmojiStickerTray = false
                        }) {
                            Icon(Icons.Filled.AttachFile, contentDescription = "Attach media or document")
                        }
                        if (draftText.isNotBlank()) {
                            IconButton(
                                onClick = {
                                    val content = draftText
                                    draftText = ""
                                    chatViewModel.onDraftChanged("")
                                    chatViewModel.sendTextOrEmoji(content, currentUserProfile)
                                },
                                modifier = Modifier
                                    .size(44.dp)
                                    .background(MaterialTheme.colorScheme.primary, CircleShape)
                                    .testTag("send_message_button")
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Filled.Send,
                                    contentDescription = "Send message",
                                    tint = MaterialTheme.colorScheme.onPrimary
                                )
                            }
                        } else {
                            IconButton(
                                onClick = {
                                    if (isRecordingVoice) {
                                        isRecordingVoice = false
                                        val (file, durationMs) = voiceRecorder.stopRecording()
                                        if (file != null && file.exists()) {
                                            chatViewModel.uploadAndSendMedia(
                                                context = context,
                                                uri = Uri.fromFile(file),
                                                messageType = MessageType.VOICE,
                                                senderProfile = currentUserProfile,
                                                fileName = file.name,
                                                mimeType = "audio/mp4",
                                                durationMs = durationMs
                                            )
                                        }
                                    } else {
                                        val granted = ContextCompat.checkSelfPermission(
                                            context, Manifest.permission.RECORD_AUDIO
                                        ) == PackageManager.PERMISSION_GRANTED
                                        if (granted) {
                                            runCatching {
                                                voiceRecorder.startRecording()
                                                isRecordingVoice = true
                                            }
                                        } else {
                                            micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                        }
                                    }
                                },
                                modifier = Modifier
                                    .size(44.dp)
                                    .background(
                                        if (isRecordingVoice) NexoraDangerRed else MaterialTheme.colorScheme.primary,
                                        CircleShape
                                    )
                                    .testTag("voice_record_button")
                            ) {
                                Icon(
                                    imageVector = if (isRecordingVoice) Icons.Filled.Stop else Icons.Filled.Mic,
                                    contentDescription = if (isRecordingVoice) "Stop and send voice note" else "Record voice note",
                                    tint = Color.White
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Message Action Dialog (Reply, Forward, React, Delete)
    selectedMessageForAction?.let { msg ->
        AlertDialog(
            onDismissRequest = { selectedMessageForAction = null },
            title = { Text("Message Options") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        listOf("❤️", "👍", "😂", "😮", "😢", "🙏").forEach { emoji ->
                            Text(
                                text = emoji,
                                fontSize = 24.sp,
                                modifier = Modifier
                                    .clickable {
                                        chatViewModel.toggleReaction(msg, emoji)
                                        selectedMessageForAction = null
                                    }
                                    .padding(4.dp)
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            chatViewModel.setReplyTarget(msg)
                            selectedMessageForAction = null
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Reply, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Reply")
                    }
                    OutlinedButton(
                        onClick = {
                            messageToForward = msg
                            selectedMessageForAction = null
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Forward, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Forward")
                    }
                    if (msg.senderId == mainViewModel.currentUserId && !msg.deletedForEveryone) {
                        OutlinedButton(
                            onClick = {
                                chatViewModel.deleteMessage(msg)
                                selectedMessageForAction = null
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Filled.Delete, contentDescription = null, tint = NexoraDangerRed)
                            Spacer(Modifier.width(8.dp))
                            Text("Delete for Everyone", color = NexoraDangerRed)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { selectedMessageForAction = null }) { Text("Close") }
            }
        )
    }

    // Forward Message Dialog
    messageToForward?.let { msg ->
        AlertDialog(
            onDismissRequest = { messageToForward = null },
            title = { Text("Forward Message To") },
            text = {
                LazyColumn(modifier = Modifier.height(260.dp)) {
                    items(allChats, key = { it.id }) { target ->
                        val title = resolveChatDisplayName(target, mainViewModel.currentUserId, contactsMap)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    chatViewModel.forwardMessageToChat(target, msg, currentUserProfile)
                                    messageToForward = null
                                }
                                .padding(vertical = 10.dp)
                        ) {
                            UserAvatar(name = title, avatarUrl = target.avatarUrl, size = 36.dp)
                            Spacer(Modifier.width(10.dp))
                            Text(title, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { messageToForward = null }) { Text("Cancel") }
            }
        )
    }

    if (showTimerDialog && chat != null) {
        AutoDeleteTimerDialog(
            currentSeconds = chat.autoDeleteSeconds,
            onDismiss = { showTimerDialog = false },
            onSelectSeconds = { sec ->
                chatViewModel.setAutoDeleteTimer(sec)
                showTimerDialog = false
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MessageBubbleItem(
    message: ChatMessage,
    isMine: Boolean,
    isGroup: Boolean,
    isDark: Boolean,
    onClickBubble: () -> Unit
) {
    val bubbleColor = when {
        message.resolvedType() == MessageType.STICKER && !message.deletedForEveryone -> Color.Transparent
        isMine -> if (isDark) NexoraSentBubbleDark else NexoraSentBubbleLight
        else -> if (isDark) NexoraReceivedBubbleDark else NexoraReceivedBubbleLight
    }

    Column(
        horizontalAlignment = if (isMine) Alignment.End else Alignment.Start,
        modifier = Modifier.fillMaxWidth()
    ) {
        Surface(
            color = bubbleColor,
            shape = RoundedCornerShape(
                topStart = 16.dp,
                topEnd = 16.dp,
                bottomStart = if (isMine) 16.dp else 4.dp,
                bottomEnd = if (isMine) 4.dp else 16.dp
            ),
            tonalElevation = if (bubbleColor == Color.Transparent) 0.dp else 1.dp,
            modifier = Modifier
                .widthIn(max = 310.dp)
                .clickable(onClick = onClickBubble)
        ) {
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                if (isGroup && !isMine) {
                    Text(
                        text = message.senderName,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                }
                if (message.forwardedFrom.isNotBlank()) {
                    Text(
                        text = "Forwarded from ${message.forwardedFrom}",
                        style = MaterialTheme.typography.labelSmall,
                        fontStyle = FontStyle.Italic,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (message.replyToPreview.isNotBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                    ) {
                        Column(modifier = Modifier.padding(6.dp)) {
                            Text(
                                text = message.replyToSenderName.ifBlank { "Reply" },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = message.replyToPreview,
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                if (message.deletedForEveryone) {
                    Text(
                        text = "This message was deleted",
                        style = MaterialTheme.typography.bodyMedium,
                        fontStyle = FontStyle.Italic,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    when (message.resolvedType()) {
                        MessageType.STICKER -> {
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f),
                                shape = RoundedCornerShape(18.dp)
                            ) {
                                Text(
                                    text = message.text,
                                    style = MaterialTheme.typography.headlineSmall,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                                )
                            }
                        }
                        MessageType.IMAGE -> {
                            if (message.mediaUrl.isNotBlank()) {
                                AsyncImage(
                                    model = message.mediaUrl,
                                    contentDescription = message.mediaName.ifBlank { "Image attachment" },
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(210.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                )
                            }
                            if (message.text.isNotBlank()) {
                                Spacer(Modifier.height(6.dp))
                                Text(message.text, style = MaterialTheme.typography.bodyLarge)
                            }
                        }
                        MessageType.VIDEO -> {
                            if (message.mediaUrl.isNotBlank()) {
                                InlineVideoPlayer(mediaUrl = message.mediaUrl)
                            }
                            if (message.text.isNotBlank()) {
                                Spacer(Modifier.height(6.dp))
                                Text(message.text, style = MaterialTheme.typography.bodyLarge)
                            }
                        }
                        MessageType.AUDIO, MessageType.VOICE -> {
                            if (message.mediaUrl.isNotBlank()) {
                                InlineAudioPlayer(
                                    mediaUrl = message.mediaUrl,
                                    label = if (message.resolvedType() == MessageType.VOICE) "Voice message" else message.mediaName.ifBlank { "Audio" },
                                    durationMs = message.mediaDurationMs
                                )
                            }
                        }
                        MessageType.DOCUMENT -> {
                            DocumentAttachmentCard(
                                fileName = message.mediaName,
                                sizeBytes = message.mediaSizeBytes,
                                mediaUrl = message.mediaUrl,
                                mimeType = message.mediaMimeType
                            )
                        }
                        else -> {
                            Text(message.text, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }

                Spacer(Modifier.height(4.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.End,
                    modifier = Modifier.align(Alignment.End)
                ) {
                    if (message.autoDeleteSeconds > 0) {
                        Icon(
                            Icons.Filled.Timer,
                            contentDescription = "Auto-delete timer",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(11.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                    }
                    Text(
                        text = formatTimestampShort(message.createdAt),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (isMine) {
                        Spacer(Modifier.width(4.dp))
                        val delivered = message.deliveredTo.size > 1
                        val seen = message.readBy.size > 1
                        MessageStatusTicks(delivered = delivered, seen = seen)
                    }
                }
            }
        }

        if (message.reactions.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.padding(top = 2.dp, start = 6.dp, end = 6.dp)
            ) {
                message.reactions.values.groupingBy { it }.eachCount().forEach { (emoji, count) ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surface,
                        tonalElevation = 2.dp
                    ) {
                        Text(
                            text = if (count > 1) "$emoji $count" else emoji,
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AttachOption(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(8.dp)
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer,
            modifier = Modifier.size(46.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = label, tint = MaterialTheme.colorScheme.primary)
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(label, style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
fun AutoDeleteTimerDialog(
    currentSeconds: Int,
    onDismiss: () -> Unit,
    onSelectSeconds: (Int) -> Unit
) {
    val presets = AutoDeletePreset.entries.filter { it != AutoDeletePreset.CUSTOM }
    var customInput by remember { mutableStateOf("") }
    var selectedPreset by remember {
        mutableStateOf(presets.firstOrNull { it.seconds == currentSeconds } ?: AutoDeletePreset.CUSTOM)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Disappearing Messages") },
        text = {
            LazyColumn(modifier = Modifier.height(340.dp)) {
                items(presets) { preset ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                selectedPreset = preset
                                onSelectSeconds(preset.seconds)
                            }
                            .padding(vertical = 4.dp)
                    ) {
                        RadioButton(
                            selected = selectedPreset == preset,
                            onClick = {
                                selectedPreset = preset
                                onSelectSeconds(preset.seconds)
                            }
                        )
                        Text(preset.label, style = MaterialTheme.typography.bodyLarge)
                    }
                }
                item {
                    Spacer(Modifier.height(8.dp))
                    Text("Custom Timer (seconds, min 10s)", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(4.dp))
                    OutlinedTextField(
                        value = customInput,
                        onValueChange = { customInput = it.filter { ch -> ch.isDigit() } },
                        placeholder = { Text("e.g. 90 for 90 seconds") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val sec = customInput.toIntOrNull()
                    if (sec != null && sec >= 10) {
                        onSelectSeconds(sec)
                    } else {
                        onDismiss()
                    }
                }
            ) {
                Text(if (customInput.isNotBlank()) "Apply Custom" else "Done")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

private fun queryFileName(context: android.content.Context, uri: Uri): String? {
    return runCatching {
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0 && cursor.moveToFirst()) cursor.getString(idx) else null
        }
    }.getOrNull()
}
