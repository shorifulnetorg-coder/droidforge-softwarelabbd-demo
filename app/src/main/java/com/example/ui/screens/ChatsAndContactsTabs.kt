package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.model.AutoDeletePreset
import com.example.data.model.CallType
import com.example.data.model.ChatThread
import com.example.data.model.ChatType
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.ui.components.UserAvatar
import com.example.ui.components.formatLastSeenLabel
import com.example.ui.components.formatTimestampShort
import com.example.ui.theme.NexoraDangerRed
import com.example.ui.theme.NexoraOnlineGreen
import com.example.ui.viewmodel.MainViewModel
import kotlinx.coroutines.launch

@Composable
fun ChatsTab(
    viewModel: MainViewModel,
    onOpenChat: (String) -> Unit,
    onOpenContacts: () -> Unit,
    onOpenCreateGroup: () -> Unit
) {
    val chatsState by viewModel.chats.collectAsStateWithLifecycle()
    val contactsState by viewModel.contacts.collectAsStateWithLifecycle()
    val contactsMap = remember(contactsState) {
        (contactsState as? UiState.Success)?.data?.associateBy { it.userId }.orEmpty()
    }
    var search by remember { mutableStateOf("") }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                placeholder = { Text("Search chats...") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(28.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp)
                    .testTag("search_chats_input")
            )

            when (val state = chatsState) {
                UiState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
                is UiState.Error -> Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                    Text(state.message, color = MaterialTheme.colorScheme.error)
                }
                is UiState.Success -> {
                    val filtered = remember(state.data, search, contactsMap) {
                        if (search.isBlank()) state.data
                        else state.data.filter { chat ->
                            val title = resolveChatDisplayName(chat, viewModel.currentUserId, contactsMap)
                            title.contains(search, ignoreCase = true) ||
                                chat.lastMessageText.contains(search, ignoreCase = true)
                        }
                    }

                    if (filtered.isEmpty()) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(32.dp)
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.img_empty_chats),
                                contentDescription = "No chats yet",
                                modifier = Modifier
                                    .size(160.dp)
                                    .clip(RoundedCornerShape(24.dp))
                            )
                            Spacer(Modifier.height(16.dp))
                            Text(
                                text = if (search.isBlank()) "Start a conversation" else "No matching chats",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = "Pick a contact or create a group to send messages, media, and start HD calls.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(16.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Button(onClick = onOpenContacts) {
                                    Text("Browse Contacts")
                                }
                                Button(onClick = onOpenCreateGroup) {
                                    Text("New Group")
                                }
                            }
                        }
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(bottom = 88.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(filtered, key = { it.id }) { chat ->
                                val peer = resolvePeerProfile(chat, viewModel.currentUserId, contactsMap)
                                val displayName = resolveChatDisplayName(chat, viewModel.currentUserId, contactsMap)
                                val typingOthers = chat.typingUids.filter { it != viewModel.currentUserId }
                                val subtitle = if (typingOthers.isNotEmpty()) {
                                    "typing..."
                                } else {
                                    chat.lastMessageText.ifBlank { "Tap to send a message" }
                                }

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onOpenChat(chat.id) }
                                        .padding(horizontal = 16.dp, vertical = 12.dp)
                                        .testTag("chat_row_${chat.id}")
                                ) {
                                    UserAvatar(
                                        name = displayName,
                                        avatarUrl = if (chat.resolvedType() == ChatType.DIRECT) peer?.avatarUrl.orEmpty() else chat.avatarUrl,
                                        size = 52.dp,
                                        showOnlineBadge = chat.resolvedType() == ChatType.DIRECT && (peer?.showOnlineStatus == true),
                                        isOnline = peer?.online == true
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text(
                                                text = displayName,
                                                style = MaterialTheme.typography.titleMedium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Text(
                                                text = formatTimestampShort(chat.lastMessageAt ?: chat.updatedAt),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Spacer(Modifier.height(3.dp))
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text(
                                                text = subtitle,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = if (typingOthers.isNotEmpty()) NexoraOnlineGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                            if (chat.autoDeleteSeconds > 0) {
                                                Surface(
                                                    shape = RoundedCornerShape(8.dp),
                                                    color = MaterialTheme.colorScheme.primaryContainer
                                                ) {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                    ) {
                                                        Icon(
                                                            Icons.Filled.Timer,
                                                            contentDescription = "Auto-delete active",
                                                            tint = MaterialTheme.colorScheme.primary,
                                                            modifier = Modifier.size(12.dp)
                                                        )
                                                        Spacer(Modifier.width(2.dp))
                                                        Text(
                                                            text = AutoDeletePreset.formatSeconds(chat.autoDeleteSeconds),
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.primary
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                                HorizontalDivider(modifier = Modifier.padding(start = 80.dp))
                            }
                        }
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = onOpenContacts,
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp)
                .testTag("new_chat_fab")
        ) {
            Icon(Icons.Filled.Add, contentDescription = "Start new chat")
        }
    }
}

@Composable
fun ContactsTab(
    viewModel: MainViewModel,
    onOpenChat: (String) -> Unit,
    onOpenCall: (String) -> Unit
) {
    val contactsState by viewModel.contacts.collectAsStateWithLifecycle()
    val privateState by viewModel.privateSettings.collectAsStateWithLifecycle()
    val blockedUids = (privateState as? UiState.Success)?.data?.blockedUids.orEmpty()
    val scope = rememberCoroutineScope()
    var search by remember { mutableStateOf("") }
    var actionError by remember { mutableStateOf<String?>(null) }

    Column(modifier = Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = search,
            onValueChange = { search = it },
            placeholder = { Text("Search contacts by name or @username...") },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            singleLine = true,
            shape = RoundedCornerShape(28.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp)
                .testTag("search_contacts_input")
        )

        if (!actionError.isNullOrBlank()) {
            Text(
                text = actionError!!,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            )
        }

        when (val state = contactsState) {
            UiState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            is UiState.Error -> Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                Text(state.message, color = MaterialTheme.colorScheme.error)
            }
            is UiState.Success -> {
                val filtered = remember(state.data, search) {
                    if (search.isBlank()) state.data
                    else state.data.filter {
                        it.displayName.contains(search, ignoreCase = true) ||
                            it.username.contains(search, ignoreCase = true)
                    }
                }
                if (filtered.isEmpty()) {
                    Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                        Text(
                            text = "No other registered Nexora Connect users found yet. Sign in with a second account on another device to message & call.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    LazyColumn(modifier = Modifier.fillMaxSize()) {
                        items(filtered, key = { it.userId }) { contact ->
                            val isBlocked = contact.userId in blockedUids
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        scope.launch {
                                            val res = viewModel.openDirectChat(contact.userId)
                                            if (res.isSuccess) onOpenChat(res.getOrThrow())
                                            else actionError = res.exceptionOrNull()?.localizedMessage
                                        }
                                    }
                                    .padding(horizontal = 16.dp, vertical = 12.dp)
                                    .testTag("contact_row_${contact.userId}")
                            ) {
                                UserAvatar(
                                    name = contact.displayName,
                                    avatarUrl = contact.avatarUrl,
                                    size = 48.dp,
                                    showOnlineBadge = contact.showOnlineStatus,
                                    isOnline = contact.online
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = contact.displayName,
                                            style = MaterialTheme.typography.titleMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (isBlocked) {
                                            Spacer(Modifier.width(6.dp))
                                            Icon(
                                                Icons.Filled.Block,
                                                contentDescription = "Blocked",
                                                tint = NexoraDangerRed,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                    val statusLabel = when {
                                        contact.showOnlineStatus && contact.online -> "Online"
                                        else -> formatLastSeenLabel(contact.lastSeenAt, contact.showLastSeen)
                                    }
                                    Text(
                                        text = "@${contact.username} • $statusLabel",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (contact.showOnlineStatus && contact.online) NexoraOnlineGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        scope.launch {
                                            val res = viewModel.initiateDirectCall(contact, CallType.AUDIO)
                                            if (res.isSuccess) onOpenCall(res.getOrThrow())
                                            else actionError = res.exceptionOrNull()?.localizedMessage
                                        }
                                    }
                                ) {
                                    Icon(Icons.Filled.Call, contentDescription = "Audio call ${contact.displayName}", tint = MaterialTheme.colorScheme.primary)
                                }
                                IconButton(
                                    onClick = {
                                        scope.launch {
                                            val res = viewModel.initiateDirectCall(contact, CallType.VIDEO)
                                            if (res.isSuccess) onOpenCall(res.getOrThrow())
                                            else actionError = res.exceptionOrNull()?.localizedMessage
                                        }
                                    }
                                ) {
                                    Icon(Icons.Filled.Videocam, contentDescription = "Video call ${contact.displayName}", tint = MaterialTheme.colorScheme.primary)
                                }
                            }
                            HorizontalDivider(modifier = Modifier.padding(start = 76.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun GroupsTab(
    viewModel: MainViewModel,
    onOpenChat: (String) -> Unit,
    onOpenCreateGroup: () -> Unit
) {
    val chatsState by viewModel.chats.collectAsStateWithLifecycle()

    Box(modifier = Modifier.fillMaxSize()) {
        when (val state = chatsState) {
            UiState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            is UiState.Error -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(state.message, color = MaterialTheme.colorScheme.error)
            }
            is UiState.Success -> {
                val groups = state.data.filter { it.resolvedType() == ChatType.GROUP }
                if (groups.isEmpty()) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier.fillMaxSize().padding(32.dp)
                    ) {
                        Icon(
                            Icons.Filled.GroupAdd,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(64.dp)
                        )
                        Spacer(Modifier.height(12.dp))
                        Text("No groups yet", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "Create a group for team messaging, media sharing, and group audio/video calls.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(16.dp))
                        Button(onClick = onOpenCreateGroup) {
                            Text("Create Group")
                        }
                    }
                } else {
                    LazyColumn(contentPadding = PaddingValues(bottom = 88.dp)) {
                        items(groups, key = { it.id }) { group ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onOpenChat(group.id) }
                                    .padding(horizontal = 16.dp, vertical = 12.dp)
                            ) {
                                UserAvatar(
                                    name = group.title.ifBlank { "Group" },
                                    avatarUrl = group.avatarUrl,
                                    size = 50.dp
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = group.title.ifBlank { "Untitled Group" },
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${group.memberUids.size} members • ${group.lastMessageText.ifBlank { "No messages yet" }}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            HorizontalDivider(modifier = Modifier.padding(start = 78.dp))
                        }
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = onOpenCreateGroup,
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp)
                .testTag("create_group_fab")
        ) {
            Icon(Icons.Filled.GroupAdd, contentDescription = "Create new group")
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateGroupScreen(
    viewModel: MainViewModel,
    onBack: () -> Unit,
    onGroupCreated: (String) -> Unit
) {
    val contactsState by viewModel.contacts.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    val selectedUids = remember { mutableStateListOf<String>() }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var isSaving by remember { mutableStateOf(false) }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = { Text("New Group") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    titleContentColor = MaterialTheme.colorScheme.onPrimary,
                    navigationIconContentColor = MaterialTheme.colorScheme.onPrimary
                )
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    if (isSaving) return@FloatingActionButton
                    scope.launch {
                        isSaving = true
                        errorMsg = null
                        val res = viewModel.createGroup(title, description, selectedUids.toList())
                        isSaving = false
                        if (res.isSuccess) onGroupCreated(res.getOrThrow())
                        else errorMsg = res.exceptionOrNull()?.localizedMessage ?: "Failed to create group"
                    }
                },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("confirm_create_group_fab")
            ) {
                if (isSaving) CircularProgressIndicator(Modifier.size(22.dp), color = MaterialTheme.colorScheme.onPrimary)
                else Icon(Icons.Filled.Check, contentDescription = "Create Group")
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp)
        ) {
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("Group Name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("group_title_input")
            )
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = description,
                onValueChange = { description = it },
                label = { Text("Description (optional)") },
                maxLines = 2,
                modifier = Modifier.fillMaxWidth()
            )
            if (!errorMsg.isNullOrBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(errorMsg!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
            Spacer(Modifier.height(16.dp))
            Text(
                text = "Select Members (${selectedUids.size} selected)",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(8.dp))
            when (val state = contactsState) {
                UiState.Loading -> CircularProgressIndicator()
                is UiState.Error -> Text(state.message, color = MaterialTheme.colorScheme.error)
                is UiState.Success -> {
                    LazyColumn(modifier = Modifier.weight(1f)) {
                        items(state.data, key = { it.userId }) { contact ->
                            val checked = contact.userId in selectedUids
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        if (checked) selectedUids.remove(contact.userId)
                                        else selectedUids.add(contact.userId)
                                    }
                                    .padding(vertical = 8.dp)
                            ) {
                                Checkbox(
                                    checked = checked,
                                    onCheckedChange = {
                                        if (it) selectedUids.add(contact.userId)
                                        else selectedUids.remove(contact.userId)
                                    }
                                )
                                UserAvatar(name = contact.displayName, avatarUrl = contact.avatarUrl, size = 40.dp)
                                Spacer(Modifier.width(10.dp))
                                Column {
                                    Text(contact.displayName, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                                    Text("@${contact.username}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

fun resolvePeerProfile(
    chat: ChatThread,
    currentUserId: String,
    contactsMap: Map<String, UserProfile>
): UserProfile? {
    if (chat.resolvedType() == ChatType.GROUP) return null
    val otherUid = chat.memberUids.firstOrNull { it != currentUserId } ?: return null
    return contactsMap[otherUid]
}

fun resolveChatDisplayName(
    chat: ChatThread,
    currentUserId: String,
    contactsMap: Map<String, UserProfile>
): String {
    if (chat.resolvedType() == ChatType.GROUP) return chat.title.ifBlank { "Group Chat" }
    val peer = resolvePeerProfile(chat, currentUserId, contactsMap)
    return peer?.displayName?.ifBlank { "@${peer.username}" } ?: "Direct Chat"
}
