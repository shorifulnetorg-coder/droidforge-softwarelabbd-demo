package com.example.call

import android.content.Context
import android.util.Log
import com.example.data.model.CallQualityPreset
import io.livekit.android.AudioOptions
import io.livekit.android.AudioType
import io.livekit.android.ConnectOptions
import io.livekit.android.LiveKit
import io.livekit.android.LiveKitOverrides
import io.livekit.android.RoomOptions
import io.livekit.android.events.RoomEvent
import io.livekit.android.events.collect
import io.livekit.android.room.Room
import io.livekit.android.room.participant.AudioTrackPublishDefaults
import io.livekit.android.room.participant.RemoteParticipant
import io.livekit.android.room.participant.VideoTrackPublishDefaults
import io.livekit.android.room.track.CameraPosition
import io.livekit.android.room.track.LocalAudioTrackOptions
import io.livekit.android.room.track.LocalVideoTrack
import io.livekit.android.room.track.LocalVideoTrackOptions
import io.livekit.android.room.track.RemoteAudioTrack
import io.livekit.android.room.track.RemoteVideoTrack
import io.livekit.android.room.track.Track
import io.livekit.android.room.track.VideoCaptureParameter
import io.livekit.android.room.track.VideoPreset169
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import livekit.org.webrtc.RtpParameters
import livekit.org.webrtc.audio.JavaAudioDeviceModule

data class RemoteVideoFeed(
    val participantIdentity: String,
    val participantName: String,
    val videoTrack: RemoteVideoTrack
)

sealed interface LiveKitConnectionState {
    data object Disconnected : LiveKitConnectionState
    data object Connecting : LiveKitConnectionState
    data object Connected : LiveKitConnectionState
    data object Reconnecting : LiveKitConnectionState
    data class Failed(val reason: String) : LiveKitConnectionState
}

class LiveKitCallManager(private val appContext: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val audioRouter = CallAudioRouter(appContext)
    private var room: Room? = null
    private var eventsJob: Job? = null

    private val _connectionState = MutableStateFlow<LiveKitConnectionState>(LiveKitConnectionState.Disconnected)
    val connectionState: StateFlow<LiveKitConnectionState> = _connectionState.asStateFlow()

    private val _localVideoTrack = MutableStateFlow<LocalVideoTrack?>(null)
    val localVideoTrack: StateFlow<LocalVideoTrack?> = _localVideoTrack.asStateFlow()

    private val _remoteVideos = MutableStateFlow<List<RemoteVideoFeed>>(emptyList())
    val remoteVideos: StateFlow<List<RemoteVideoFeed>> = _remoteVideos.asStateFlow()

    private val _isMicMuted = MutableStateFlow(false)
    val isMicMuted: StateFlow<Boolean> = _isMicMuted.asStateFlow()

    private val _isCameraEnabled = MutableStateFlow(false)
    val isCameraEnabled: StateFlow<Boolean> = _isCameraEnabled.asStateFlow()

    private val _isSpeakerOn = MutableStateFlow(false)
    val isSpeakerOn: StateFlow<Boolean> = _isSpeakerOn.asStateFlow()

    private val _isFrontCamera = MutableStateFlow(true)
    val isFrontCamera: StateFlow<Boolean> = _isFrontCamera.asStateFlow()

    fun getRoom(): Room? = room

    suspend fun connect(
        wsUrl: String,
        token: String,
        enableVideo: Boolean,
        quality: CallQualityPreset
    ): Boolean {
        disconnect()
        _connectionState.value = LiveKitConnectionState.Connecting
        audioRouter.acquire(preferSpeaker = enableVideo)
        _isSpeakerOn.value = enableVideo

        return try {
            val captureParams = qualityToCaptureParams(quality)
            val newRoom = LiveKit.create(
                appContext = appContext,
                options = RoomOptions(
                    adaptiveStream = true,
                    dynacast = true,
                    audioTrackCaptureDefaults = LocalAudioTrackOptions(
                        noiseSuppression = true,
                        echoCancellation = true,
                        autoGainControl = true,
                        highPassFilter = true,
                        typingNoiseDetection = true
                    ),
                    audioTrackPublishDefaults = AudioTrackPublishDefaults(
                        audioBitrate = 32_000,
                        dtx = true,
                        red = true, // Redundant Audio Data recovers dropped packets on weak networks
                        preconnect = true
                    ),
                    videoTrackCaptureDefaults = LocalVideoTrackOptions(
                        position = CameraPosition.FRONT,
                        captureParams = captureParams
                    ),
                    videoTrackPublishDefaults = VideoTrackPublishDefaults(
                        simulcast = true,
                        degradationPreference = RtpParameters.DegradationPreference.MAINTAIN_FRAMERATE
                    )
                ),
                overrides = LiveKitOverrides(
                    audioOptions = AudioOptions(
                        audioOutputType = AudioType.CallAudioType(),
                        javaAudioDeviceModuleCustomizer = { builder ->
                            runCatching {
                                builder.setUseHardwareAcousticEchoCanceler(
                                    JavaAudioDeviceModule.isBuiltInAcousticEchoCancelerSupported()
                                )
                                builder.setUseHardwareNoiseSuppressor(
                                    JavaAudioDeviceModule.isBuiltInNoiseSuppressorSupported()
                                )
                            }
                        }
                    )
                )
            )
            room = newRoom

            eventsJob = scope.launch {
                newRoom.events.collect { event ->
                    when (event) {
                        is RoomEvent.Connected -> {
                            _connectionState.value = LiveKitConnectionState.Connected
                            refreshTracks(newRoom)
                        }
                        is RoomEvent.Reconnecting -> {
                            _connectionState.value = LiveKitConnectionState.Reconnecting
                        }
                        is RoomEvent.Reconnected -> {
                            _connectionState.value = LiveKitConnectionState.Connected
                            audioRouter.setSpeakerphone(_isSpeakerOn.value)
                            refreshTracks(newRoom)
                        }
                        is RoomEvent.FailedToConnect -> {
                            _connectionState.value = LiveKitConnectionState.Failed(
                                event.error.localizedMessage ?: "Failed to connect to LiveKit SFU"
                            )
                        }
                        is RoomEvent.Disconnected -> {
                            _connectionState.value = LiveKitConnectionState.Disconnected
                            _localVideoTrack.value = null
                            _remoteVideos.value = emptyList()
                        }
                        is RoomEvent.TrackSubscribed -> {
                            (event.track as? RemoteAudioTrack)?.setVolume(1.0)
                            refreshTracks(newRoom)
                        }
                        is RoomEvent.TrackUnsubscribed,
                        is RoomEvent.TrackPublished,
                        is RoomEvent.TrackUnpublished,
                        is RoomEvent.ParticipantConnected,
                        is RoomEvent.ParticipantDisconnected -> {
                            refreshTracks(newRoom)
                        }
                        else -> Unit
                    }
                }
            }

            newRoom.connect(
                url = wsUrl,
                token = token,
                options = ConnectOptions(
                    audio = true,
                    video = enableVideo
                )
            )

            newRoom.localParticipant.setMicrophoneEnabled(true)
            _isMicMuted.value = false
            newRoom.localParticipant.setCameraEnabled(enableVideo)
            _isCameraEnabled.value = enableVideo
            setSpeakerphone(enableVideo)
            refreshTracks(newRoom)
            _connectionState.value = LiveKitConnectionState.Connected
            true
        } catch (e: Exception) {
            Log.e("LiveKitCallManager", "LiveKit connection failed: ${e.message}", e)
            disconnect()
            _connectionState.value = LiveKitConnectionState.Failed(
                e.localizedMessage ?: "Failed to connect to LiveKit SFU"
            )
            false
        }
    }

    private fun refreshTracks(activeRoom: Room) {
        val localPub = activeRoom.localParticipant.getTrackPublication(Track.Source.CAMERA)
        _localVideoTrack.value = localPub?.track as? LocalVideoTrack

        val feeds = mutableListOf<RemoteVideoFeed>()
        for (remote: RemoteParticipant in activeRoom.remoteParticipants.values) {
            val audioPub = remote.getTrackPublication(Track.Source.MICROPHONE)
            (audioPub?.track as? RemoteAudioTrack)?.setVolume(1.0)

            val camPub = remote.getTrackPublication(Track.Source.CAMERA)
            val remoteTrack = camPub?.track as? RemoteVideoTrack
            if (remoteTrack != null) {
                feeds.add(
                    RemoteVideoFeed(
                        participantIdentity = remote.identity?.value ?: remote.sid.value,
                        participantName = remote.name ?: remote.identity?.value ?: "Participant",
                        videoTrack = remoteTrack
                    )
                )
            }
        }
        _remoteVideos.value = feeds
    }

    suspend fun toggleMic(): Boolean {
        val nextMuted = !_isMicMuted.value
        _isMicMuted.value = nextMuted
        runCatching { room?.localParticipant?.setMicrophoneEnabled(!nextMuted) }
        return nextMuted
    }

    suspend fun toggleCamera(): Boolean {
        val nextEnabled = !_isCameraEnabled.value
        _isCameraEnabled.value = nextEnabled
        runCatching {
            room?.localParticipant?.setCameraEnabled(nextEnabled)
            room?.let { refreshTracks(it) }
        }
        return nextEnabled
    }

    fun switchCamera() {
        val nextFront = !_isFrontCamera.value
        _isFrontCamera.value = nextFront
        runCatching {
            val track = _localVideoTrack.value ?: return
            track.switchCamera(position = if (nextFront) CameraPosition.FRONT else CameraPosition.BACK)
        }
    }

    fun setSpeakerphone(enabled: Boolean) {
        _isSpeakerOn.value = enabled
        audioRouter.setSpeakerphone(enabled)
    }

    suspend fun applyQualityPreset(quality: CallQualityPreset) {
        val activeRoom = room ?: return
        val wasCameraEnabled = _isCameraEnabled.value
        activeRoom.localParticipant.videoTrackCaptureDefaults = LocalVideoTrackOptions(
            position = if (_isFrontCamera.value) CameraPosition.FRONT else CameraPosition.BACK,
            captureParams = qualityToCaptureParams(quality)
        )
        if (!wasCameraEnabled) return
        runCatching {
            activeRoom.localParticipant.setCameraEnabled(false)
            activeRoom.localParticipant.setCameraEnabled(true)
            refreshTracks(activeRoom)
        }
    }

    private fun qualityToCaptureParams(quality: CallQualityPreset): VideoCaptureParameter {
        return when (quality) {
            CallQualityPreset.AUTO -> VideoPreset169.H540.capture
            CallQualityPreset.HD_720P -> VideoPreset169.H720.capture
            CallQualityPreset.FHD_1080P -> VideoPreset169.H1080.capture
            CallQualityPreset.UHD_4K -> VideoCaptureParameter(width = 3840, height = 2160, maxFps = 30)
        }
    }

    fun disconnect() {
        eventsJob?.cancel()
        eventsJob = null
        runCatching { room?.disconnect() }
        runCatching { room?.release() }
        room = null
        _localVideoTrack.value = null
        _remoteVideos.value = emptyList()
        _isMicMuted.value = false
        _isCameraEnabled.value = false
        _isSpeakerOn.value = false
        _connectionState.value = LiveKitConnectionState.Disconnected
        audioRouter.release()
    }
}
