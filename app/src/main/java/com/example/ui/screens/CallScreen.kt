package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.RadioButtonChecked
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.call.LiveKitConnectionState
import com.example.data.model.CallQualityPreset
import com.example.data.model.CallStatus
import com.example.data.model.CallType
import com.example.data.model.ConsentDecision
import com.example.data.model.RecordingStatus
import com.example.data.model.UiState
import com.example.ui.components.UserAvatar
import com.example.ui.components.formatDurationSeconds
import com.example.ui.theme.NexoraDangerRed
import com.example.ui.theme.NexoraOnlineGreen
import com.example.ui.theme.NexoraWarningAmber
import com.example.ui.viewmodel.CallViewModel
import io.livekit.android.renderer.SurfaceViewRenderer
import io.livekit.android.room.track.VideoTrack

@Composable
fun CallScreen(
    viewModel: CallViewModel,
    onCallClosed: () -> Unit
) {
    val context = LocalContext.current
    val callState by viewModel.callSession.collectAsStateWithLifecycle()
    val connectionState by viewModel.connectionState.collectAsStateWithLifecycle()
    val localVideo by viewModel.localVideoTrack.collectAsStateWithLifecycle()
    val remoteVideos by viewModel.remoteVideos.collectAsStateWithLifecycle()
    val isMicMuted by viewModel.isMicMuted.collectAsStateWithLifecycle()
    val isCameraEnabled by viewModel.isCameraEnabled.collectAsStateWithLifecycle()
    val isSpeakerOn by viewModel.isSpeakerOn.collectAsStateWithLifecycle()
    val durationSeconds by viewModel.durationSeconds.collectAsStateWithLifecycle()
    val sfuStatusMessage by viewModel.sfuStatusMessage.collectAsStateWithLifecycle()
    val globalSettings by viewModel.globalAppSettings.collectAsStateWithLifecycle()

    var showQualityMenu by remember { mutableStateOf(false) }
    var permissionsGranted by remember { mutableStateOf(false) }

    val call = (callState as? UiState.Success)?.data
    val needsVideo = call?.resolvedCallType() == CallType.VIDEO

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        val micOk = result[Manifest.permission.RECORD_AUDIO] == true
        val camOk = !needsVideo || result[Manifest.permission.CAMERA] == true
        permissionsGranted = micOk && camOk
    }

    LaunchedEffect(call?.id, call?.callType) {
        if (call != null) {
            val req = mutableListOf(Manifest.permission.RECORD_AUDIO)
            if (call.resolvedCallType() == CallType.VIDEO) req.add(Manifest.permission.CAMERA)
            val allOk = req.all {
                ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
            }
            if (allOk) {
                permissionsGranted = true
            } else {
                permLauncher.launch(req.toTypedArray())
            }
        }
    }

    LaunchedEffect(call?.status, permissionsGranted) {
        if (call != null && permissionsGranted) {
            viewModel.connectMediaIfReady(context, call)
            viewModel.startDurationTickerIfActive(call)
        }
        val st = call?.resolvedStatus()
        if (st == CallStatus.ENDED || st == CallStatus.REJECTED || st == CallStatus.MISSED) {
            onCallClosed()
        }
    }

    val pulseTransition = rememberInfiniteTransition(label = "rec_pulse")
    val recAlpha by pulseTransition.animateFloat(
        initialValue = 1f,
        targetValue = 0.25f,
        animationSpec = infiniteRepeatable(tween(700), RepeatMode.Reverse),
        label = "rec_alpha"
    )

    Scaffold(
        containerColor = Color(0xFF0A1419),
        contentWindowInsets = WindowInsets.safeDrawing
    ) { padding ->
        if (callState is UiState.Loading) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = NexoraOnlineGreen)
            }
            return@Scaffold
        }

        if (call == null) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Call session unavailable", color = Color.White)
                    Spacer(Modifier.height(12.dp))
                    Button(onClick = onCallClosed) { Text("Return") }
                }
            }
            return@Scaffold
        }

        val status = call.resolvedStatus()
        val isIncomingRinging = status == CallStatus.RINGING && call.callerId != viewModel.currentUserId
        val recStatus = call.resolvedRecordingStatus()
        val myConsent = call.recordingConsent[viewModel.currentUserId]

        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            // Remote video grid (1:1 or Group)
            if (remoteVideos.isNotEmpty()) {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(if (remoteVideos.size <= 1) 1 else 2),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(remoteVideos, key = { it.participantIdentity }) { feed ->
                        Box(modifier = Modifier.fillMaxWidth().height(if (remoteVideos.size <= 1) 560.dp else 280.dp)) {
                            LiveKitVideoView(
                                track = feed.videoTrack,
                                room = viewModel.getLiveKitRoom(),
                                modifier = Modifier.fillMaxSize()
                            )
                            Surface(
                                color = Color.Black.copy(alpha = 0.55f),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.align(Alignment.BottomStart).padding(10.dp)
                            ) {
                                Text(
                                    feed.participantName,
                                    color = Color.White,
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
            } else {
                // Audio call / waiting screen
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier.fillMaxSize().padding(24.dp)
                ) {
                    UserAvatar(name = call.callerName, avatarUrl = call.callerAvatar, size = 104.dp)
                    Spacer(Modifier.height(18.dp))
                    Text(
                        text = if (call.groupCall) "Group ${call.resolvedCallType().name.lowercase()} call" else call.callerName,
                        style = MaterialTheme.typography.headlineMedium,
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(6.dp))
                    val statusText = when {
                        isIncomingRinging -> "Incoming call..."
                        connectionState is LiveKitConnectionState.Reconnecting -> "Reconnecting..."
                        status == CallStatus.RINGING -> "Ringing..."
                        status == CallStatus.ACTIVE -> formatDurationSeconds(durationSeconds)
                        else -> status.name
                    }
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.titleMedium,
                        color = Color(0xFFA7F3D0)
                    )
                }
            }

            // Local Video Preview PiP
            if (localVideo != null && isCameraEnabled) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    shadowElevation = 8.dp,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 64.dp, end = 16.dp)
                        .size(width = 110.dp, height = 156.dp)
                ) {
                    LiveKitVideoView(
                        track = localVideo!!,
                        room = viewModel.getLiveKitRoom(),
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }

            // Top Call Status & Recording Indicator Bar
            Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .padding(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Surface(
                        color = Color.Black.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(20.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = when (connectionState) {
                                    is LiveKitConnectionState.Connected -> "SFU Connected • ${call.resolvedQuality().resolutionTag}"
                                    is LiveKitConnectionState.Reconnecting -> "Reconnecting..."
                                    is LiveKitConnectionState.Connecting -> "Connecting SFU..."
                                    is LiveKitConnectionState.Failed -> "Signaling Only"
                                    LiveKitConnectionState.Disconnected -> "Signaling Active"
                                },
                                color = Color.White,
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }

                    if (recStatus == RecordingStatus.RECORDING) {
                        Surface(
                            color = NexoraDangerRed,
                            shape = RoundedCornerShape(20.dp),
                            modifier = Modifier.testTag("recording_active_badge")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Icon(
                                    Icons.Filled.FiberManualRecord,
                                    contentDescription = "Recording active",
                                    tint = Color.White,
                                    modifier = Modifier.size(12.dp).alpha(recAlpha)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text("REC (Consented)", color = Color.White, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                            }
                        }
                    } else if (recStatus == RecordingStatus.PENDING_CONSENT) {
                        Surface(
                            color = NexoraWarningAmber,
                            shape = RoundedCornerShape(20.dp)
                        ) {
                            Text(
                                text = "Waiting for Recording Consent",
                                color = Color.Black,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }

                if (!sfuStatusMessage.isNullOrBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Surface(
                        color = Color(0xFF1E293B).copy(alpha = 0.92f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(
                            text = sfuStatusMessage!!,
                            color = Color(0xFFBAE6FD),
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                // Recording Notice & Withdraw Consent Bar when recording is active
                if (recStatus == RecordingStatus.RECORDING) {
                    Spacer(Modifier.height(8.dp))
                    Surface(
                        color = NexoraDangerRed.copy(alpha = 0.22f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = "This call is being recorded with all participants' consent.",
                                color = Color.White,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = { viewModel.withdrawRecordingConsent(call) }) {
                                Text("Stop & Withdraw", color = Color(0xFFFCA5A5), fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            // Bottom Call Controls
            Surface(
                color = Color(0xFF101D24).copy(alpha = 0.95f),
                shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
            ) {
                if (isIncomingRinging) {
                    Row(
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(24.dp)
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            IconButton(
                                onClick = {
                                    viewModel.rejectCall(context)
                                    onCallClosed()
                                },
                                modifier = Modifier
                                    .size(64.dp)
                                    .background(NexoraDangerRed, CircleShape)
                                    .testTag("reject_call_button")
                            ) {
                                Icon(Icons.Filled.CallEnd, contentDescription = "Reject call", tint = Color.White)
                            }
                            Spacer(Modifier.height(6.dp))
                            Text("Decline", color = Color.White)
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            IconButton(
                                onClick = { viewModel.acceptCall(context, call) },
                                modifier = Modifier
                                    .size(64.dp)
                                    .background(NexoraOnlineGreen, CircleShape)
                                    .testTag("accept_call_button")
                            ) {
                                Icon(Icons.Filled.Call, contentDescription = "Accept call", tint = Color(0xFF04261E))
                            }
                            Spacer(Modifier.height(6.dp))
                            Text("Accept", color = Color.White)
                        }
                    }
                } else {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(vertical = 16.dp, horizontal = 12.dp)
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            CallControlButton(
                                icon = if (isMicMuted) Icons.Filled.MicOff else Icons.Filled.Mic,
                                label = if (isMicMuted) "Unmute" else "Mute",
                                active = isMicMuted,
                                onClick = viewModel::toggleMic
                            )
                            CallControlButton(
                                icon = if (isSpeakerOn) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                                label = "Speaker",
                                active = isSpeakerOn,
                                onClick = viewModel::toggleSpeaker
                            )
                            CallControlButton(
                                icon = if (isCameraEnabled) Icons.Filled.Videocam else Icons.Filled.VideocamOff,
                                label = "Camera",
                                active = !isCameraEnabled,
                                onClick = viewModel::toggleCamera
                            )
                            CallControlButton(
                                icon = Icons.Filled.Cameraswitch,
                                label = "Flip",
                                active = false,
                                onClick = viewModel::switchCamera
                            )
                            Box {
                                CallControlButton(
                                    icon = Icons.Filled.HighQuality,
                                    label = call.resolvedQuality().resolutionTag,
                                    active = false,
                                    onClick = { showQualityMenu = true }
                                )
                                DropdownMenu(
                                    expanded = showQualityMenu,
                                    onDismissRequest = { showQualityMenu = false }
                                ) {
                                    CallQualityPreset.entries.forEach { preset ->
                                        DropdownMenuItem(
                                            text = { Text(preset.label) },
                                            onClick = {
                                                viewModel.changeQuality(preset)
                                                showQualityMenu = false
                                            }
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(Modifier.height(14.dp))

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (recStatus == RecordingStatus.RECORDING) {
                                OutlinedButton(
                                    onClick = { viewModel.withdrawRecordingConsent(call) },
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFFCA5A5))
                                ) {
                                    Icon(Icons.Filled.Stop, contentDescription = null)
                                    Spacer(Modifier.width(6.dp))
                                    Text("Stop Recording")
                                }
                            } else if (globalSettings.recordingEnabled) {
                                OutlinedButton(
                                    onClick = { viewModel.requestRecording(call) },
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                                    modifier = Modifier.testTag("request_recording_button")
                                ) {
                                    Icon(Icons.Filled.RadioButtonChecked, contentDescription = null, tint = NexoraDangerRed)
                                    Spacer(Modifier.width(6.dp))
                                    Text("Record (Consent)")
                                }
                            } else {
                                Text(
                                    text = "Recording disabled by Admin",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFF94A3B8)
                                )
                            }

                            Button(
                                onClick = {
                                    viewModel.endCall(context, call)
                                    onCallClosed()
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = NexoraDangerRed),
                                shape = CircleShape,
                                modifier = Modifier
                                    .height(52.dp)
                                    .testTag("end_call_button")
                            ) {
                                Icon(Icons.Filled.CallEnd, contentDescription = "End call", tint = Color.White)
                                Spacer(Modifier.width(6.dp))
                                Text("End", color = Color.White, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }

        // Explicit Recording Consent Prompt for every participant
        if (recStatus == RecordingStatus.PENDING_CONSENT &&
            (myConsent == null || myConsent == ConsentDecision.PENDING.name)
        ) {
            AlertDialog(
                onDismissRequest = {},
                title = { Text("Call Recording Consent Required") },
                text = {
                    Text("A participant has requested to record this call. Recording will ONLY begin if every participant explicitly consents, and you can withdraw consent at any time to stop recording immediately.")
                },
                confirmButton = {
                    Button(onClick = { viewModel.respondToRecording(call, grant = true) }) {
                        Text("I Consent")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { viewModel.respondToRecording(call, grant = false) }) {
                        Text("Decline", color = NexoraDangerRed)
                    }
                }
            )
        }
    }
}

@Composable
private fun CallControlButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        IconButton(
            onClick = onClick,
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(if (active) Color.White else Color(0xFF23323B))
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (active) Color.Black else Color.White
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(label, color = Color(0xFFCBD5E1), style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun LiveKitVideoView(
    track: VideoTrack,
    room: io.livekit.android.room.Room?,
    modifier: Modifier = Modifier
) {
    var rendererRef by remember { mutableStateOf<SurfaceViewRenderer?>(null) }

    DisposableEffect(track, rendererRef) {
        val view = rendererRef
        if (view != null) {
            runCatching { track.addRenderer(view) }
        }
        onDispose {
            if (view != null) {
                runCatching { track.removeRenderer(view) }
                runCatching { view.release() }
            }
        }
    }

    AndroidView(
        factory = { ctx ->
            SurfaceViewRenderer(ctx).apply {
                runCatching { room?.initVideoRenderer(this) }
                rendererRef = this
            }
        },
        modifier = modifier
    )
}
