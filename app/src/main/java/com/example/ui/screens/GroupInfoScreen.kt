package com.example.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.AutoDeletePreset
import com.example.data.model.CallType
import com.example.data.model.UiState
import com.example.ui.components.UserAvatar
import com.example.ui.viewmodel.ChatViewModel
import com.example.ui.viewmodel.MainViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GroupInfoScreen(
    chatViewModel: ChatViewModel,
    mainViewModel: MainViewModel,
    onBack: () -> Unit,
    onOpenCall: (String) -> Unit
) {
    val chatState by chatViewModel.chatThread.collectAsStateWithLifecycle()
    val contactsState by mainViewModel.contacts.collectAsStateWithLifecycle()
    val banner by chatViewModel.statusBanner.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    val chat = (chatState as? UiState.Success)?.data
    val allContacts = (contactsState as? UiState.Success)?.data.orEmpty()
    val isGroupAdmin = chat != null && mainViewModel.currentUserId in chat.adminUids

    var title by remember(chat?.id) { mutableStateOf(chat?.title.orEmpty()) }
    var description by remember(chat?.id) { mutableStateOf(chat?.description.orEmpty()) }
    val members = remember(chat?.id) { mutableStateListOf<String>() }
    var showTimerDialog by remember { mutableStateOf(false) }

    LaunchedEffect(chat?.memberUids, chat?.title, chat?.description) {
        if (chat != null) {
            title = chat.title
            description = chat.description
            members.clear()
            members.addAll(chat.memberUids)
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = { Text("Group Info") },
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
        }
    ) { padding ->
        if (chat == null) return@Scaffold
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                UserAvatar(name = chat.title.ifBlank { "Group" }, avatarUrl = chat.avatarUrl, size = 60.dp)
                Column(modifier = Modifier.weight(1f)) {
                    Text(chat.title.ifBlank { "Group Chat" }, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text("${chat.memberUids.size} participants", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = {
                        scope.launch {
                            val res = mainViewModel.initiateCall(chat, CallType.AUDIO)
                            if (res.isSuccess) onOpenCall(res.getOrThrow())
                        }
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Filled.Call, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Group Audio")
                }
                OutlinedButton(
                    onClick = {
                        scope.launch {
                            val res = mainViewModel.initiateCall(chat, CallType.VIDEO)
                            if (res.isSuccess) onOpenCall(res.getOrThrow())
                        }
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Filled.Videocam, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Group Video")
                }
            }

            Spacer(Modifier.height(14.dp))
            OutlinedButton(
                onClick = { showTimerDialog = true },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Filled.Timer, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Disappearing Messages: ${AutoDeletePreset.formatSeconds(chat.autoDeleteSeconds)}")
            }

            if (!banner.isNullOrBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(banner!!, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall)
            }

            if (isGroupAdmin) {
                Spacer(Modifier.height(14.dp))
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Group Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Description") },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = { chatViewModel.updateGroup(title, description, members.toList()) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Filled.Save, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Save Group Changes")
                }
            }

            Spacer(Modifier.height(16.dp))
            Text("Participants", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            LazyColumn(modifier = Modifier.weight(1f)) {
                items(allContacts, key = { it.userId }) { contact ->
                    val inGroup = contact.userId in members
                    if (isGroupAdmin || inGroup) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = isGroupAdmin) {
                                    if (inGroup) members.remove(contact.userId)
                                    else members.add(contact.userId)
                                }
                                .padding(vertical = 8.dp)
                        ) {
                            if (isGroupAdmin) {
                                Checkbox(
                                    checked = inGroup,
                                    onCheckedChange = {
                                        if (it) members.add(contact.userId)
                                        else members.remove(contact.userId)
                                    }
                                )
                            }
                            UserAvatar(name = contact.displayName, avatarUrl = contact.avatarUrl, size = 40.dp)
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(contact.displayName, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                                Text("@${contact.username}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        HorizontalDivider()
                    }
                }
            }
        }
    }

    if (showTimerDialog) {
        AutoDeleteTimerDialog(
            currentSeconds = chat?.autoDeleteSeconds ?: 0,
            onDismiss = { showTimerDialog = false },
            onSelectSeconds = { sec ->
                chatViewModel.setAutoDeleteTimer(sec)
                showTimerDialog = false
            }
        )
    }
}
