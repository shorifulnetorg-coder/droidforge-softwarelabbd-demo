package com.example.ui.screens

import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CallMade
import androidx.compose.material.icons.automirrored.filled.CallMissed
import androidx.compose.material.icons.automirrored.filled.CallReceived
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.CallStatus
import com.example.data.model.CallType
import com.example.data.model.RecordingStatus
import com.example.data.model.UiState
import com.example.ui.components.UserAvatar
import com.example.ui.components.formatDurationSeconds
import com.example.ui.components.formatTimestampShort
import com.example.ui.theme.NexoraDangerRed
import com.example.ui.theme.NexoraOnlineGreen
import com.example.ui.viewmodel.MainViewModel
import kotlinx.coroutines.launch

@Composable
fun CallsTab(
    viewModel: MainViewModel,
    onOpenCall: (String) -> Unit
) {
    val callsState by viewModel.calls.collectAsStateWithLifecycle()
    val contactsState by viewModel.contacts.collectAsStateWithLifecycle()
    val chatsState by viewModel.chats.collectAsStateWithLifecycle()
    val contactsMap = remember(contactsState) {
        (contactsState as? UiState.Success)?.data?.associateBy { it.userId }.orEmpty()
    }
    val chatsMap = remember(chatsState) {
        (chatsState as? UiState.Success)?.data?.associateBy { it.id }.orEmpty()
    }
    val scope = rememberCoroutineScope()

    when (val state = callsState) {
        UiState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        is UiState.Error -> Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Text(state.message, color = MaterialTheme.colorScheme.error)
        }
        is UiState.Success -> {
            if (state.data.isEmpty()) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier.fillMaxSize().padding(32.dp)
                ) {
                    Icon(
                        Icons.Filled.Call,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(56.dp)
                    )
                    Spacer(Modifier.height(12.dp))
                    Text("No call history yet", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Start a 1-to-1 or group audio/video call from any chat or contact.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    items(state.data, key = { it.id }) { call ->
                        val isOutgoing = call.callerId == viewModel.currentUserId
                        val peerUid = call.participantUids.firstOrNull { it != viewModel.currentUserId }
                        val peer = peerUid?.let { contactsMap[it] }
                        val chat = chatsMap[call.chatId]
                        val displayTitle = when {
                            call.groupCall -> chat?.title?.ifBlank { "Group Call" } ?: "Group Call (${call.participantUids.size})"
                            !isOutgoing -> call.callerName
                            else -> peer?.displayName ?: "Direct Call"
                        }
                        val status = call.resolvedStatus()
                        val directionIcon = when {
                            status == CallStatus.MISSED || status == CallStatus.REJECTED -> Icons.AutoMirrored.Filled.CallMissed
                            isOutgoing -> Icons.AutoMirrored.Filled.CallMade
                            else -> Icons.AutoMirrored.Filled.CallReceived
                        }
                        val directionTint = if (status == CallStatus.MISSED || status == CallStatus.REJECTED) {
                            NexoraDangerRed
                        } else {
                            NexoraOnlineGreen
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (status == CallStatus.RINGING || status == CallStatus.ACTIVE) {
                                        onOpenCall(call.id)
                                    } else if (chat != null) {
                                        scope.launch {
                                            val res = viewModel.initiateCall(chat, call.resolvedCallType())
                                            if (res.isSuccess) onOpenCall(res.getOrThrow())
                                        }
                                    }
                                }
                                .padding(horizontal = 16.dp, vertical = 12.dp)
                        ) {
                            UserAvatar(
                                name = displayTitle,
                                avatarUrl = if (call.groupCall) chat?.avatarUrl.orEmpty() else peer?.avatarUrl ?: call.callerAvatar,
                                size = 48.dp
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = displayTitle,
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = directionIcon,
                                        contentDescription = status.name,
                                        tint = directionTint,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    val durationLabel = if (call.durationSeconds > 0) {
                                        "• ${formatDurationSeconds(call.durationSeconds)}"
                                    } else {
                                        "• ${status.name.lowercase().replaceFirstChar { it.uppercase() }}"
                                    }
                                    Text(
                                        text = "${formatTimestampShort(call.createdAt)} $durationLabel",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant
                                    ) {
                                        Text(
                                            text = call.resolvedQuality().resolutionTag,
                                            style = MaterialTheme.typography.labelSmall,
                                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                        )
                                    }
                                    if (call.resolvedRecordingStatus() == RecordingStatus.RECORDING ||
                                        call.resolvedRecordingStatus() == RecordingStatus.STOPPED
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.FiberManualRecord,
                                            contentDescription = "Recorded with consent",
                                            tint = NexoraDangerRed,
                                            modifier = Modifier.size(10.dp)
                                        )
                                    }
                                }
                            }
                            IconButton(
                                onClick = {
                                    if (status == CallStatus.RINGING || status == CallStatus.ACTIVE) {
                                        onOpenCall(call.id)
                                    } else if (chat != null) {
                                        scope.launch {
                                            val res = viewModel.initiateCall(chat, call.resolvedCallType())
                                            if (res.isSuccess) onOpenCall(res.getOrThrow())
                                        }
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = if (call.resolvedCallType() == CallType.VIDEO) Icons.Filled.Videocam else Icons.Filled.Call,
                                    contentDescription = "Redial",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        HorizontalDivider(modifier = Modifier.padding(start = 76.dp))
                    }
                }
            }
        }
    }
}
