package com.example.ui.viewmodel

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.call.CallForegroundService
import com.example.call.LiveKitCallManager
import com.example.call.LiveKitConnectionState
import com.example.call.P2PRemoteVideoFeed
import com.example.call.RemoteVideoFeed
import com.example.call.WebRtcP2PCallManager
import com.example.data.firebase.NexoraRepository
import com.example.data.model.CallQualityPreset
import com.example.data.model.CallSession
import com.example.data.model.CallStatus
import com.example.data.model.CallType
import com.example.data.model.GlobalAppSettings
import com.example.data.model.MediaEngineType
import com.example.data.model.UiState
import com.google.firebase.firestore.FirebaseFirestoreException
import io.livekit.android.room.Room
import io.livekit.android.room.track.LocalVideoTrack
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import livekit.org.webrtc.EglBase
import livekit.org.webrtc.VideoTrack as WebRtcVideoTrack

class CallViewModel(
    private val repository: NexoraRepository,
    appContext: Context,
    private val callId: String,
    val currentUserId: String
) : ViewModel() {

    private val liveKitManager = LiveKitCallManager(appContext)
    private var latestSession: CallSession? = null

    private val p2pManager = WebRtcP2PCallManager(
        appContext = appContext,
        localUid = currentUserId,
        sendSignal = { targetId, signalType, sdp, candidate, sdpMid, sdpMLineIndex, epoch ->
            val participants = latestSession?.participantUids ?: listOf(currentUserId, targetId)
            repository.sendCallSignal(
                callId = callId,
                targetId = targetId,
                participantUids = participants,
                signalType = signalType,
                sdp = sdp,
                candidate = candidate,
                sdpMid = sdpMid,
                sdpMLineIndex = sdpMLineIndex,
                epoch = epoch
            )
        }
    )

    val callSession: StateFlow<UiState<CallSession?>> =
        repository.observeCallSession(callId)
            .map<CallSession?, UiState<CallSession?>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                emit(UiState.Error(firestoreError?.localizedMessage ?: error.localizedMessage ?: "Call session error"))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val globalAppSettings: StateFlow<GlobalAppSettings> =
        repository.observeGlobalAppSettings()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), GlobalAppSettings())

    private val _activeEngine = MutableStateFlow(MediaEngineType.NONE)
    val activeEngine: StateFlow<MediaEngineType> = _activeEngine.asStateFlow()

    val connectionState: StateFlow<LiveKitConnectionState> = combine(
        _activeEngine,
        liveKitManager.connectionState,
        p2pManager.connectionState
    ) { engine, lk, p2p ->
        when (engine) {
            MediaEngineType.LIVEKIT_SFU -> lk
            MediaEngineType.DIRECT_WEBRTC -> p2p
            MediaEngineType.NONE -> LiveKitConnectionState.Disconnected
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, LiveKitConnectionState.Disconnected)

    val localLiveKitVideo: StateFlow<LocalVideoTrack?> = liveKitManager.localVideoTrack
    val remoteLiveKitVideos: StateFlow<List<RemoteVideoFeed>> = liveKitManager.remoteVideos
    val localP2PVideo: StateFlow<WebRtcVideoTrack?> = p2pManager.localVideoTrack
    val remoteP2PVideos: StateFlow<List<P2PRemoteVideoFeed>> = p2pManager.remoteVideos

    val isMicMuted: StateFlow<Boolean> = combine(
        _activeEngine,
        liveKitManager.isMicMuted,
        p2pManager.isMicMuted
    ) { engine, lk, p2p ->
        if (engine == MediaEngineType.DIRECT_WEBRTC) p2p else lk
    }.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    val isCameraEnabled: StateFlow<Boolean> = combine(
        _activeEngine,
        liveKitManager.isCameraEnabled,
        p2pManager.isCameraEnabled
    ) { engine, lk, p2p ->
        if (engine == MediaEngineType.DIRECT_WEBRTC) p2p else lk
    }.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    val isSpeakerOn: StateFlow<Boolean> = combine(
        _activeEngine,
        liveKitManager.isSpeakerOn,
        p2pManager.isSpeakerOn
    ) { engine, lk, p2p ->
        if (engine == MediaEngineType.DIRECT_WEBRTC) p2p else lk
    }.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    private val _durationSeconds = MutableStateFlow(0)
    val durationSeconds: StateFlow<Int> = _durationSeconds.asStateFlow()

    private val _statusNotice = MutableStateFlow<String?>(null)
    val statusNotice: StateFlow<String?> = _statusNotice.asStateFlow()

    private var timerJob: Job? = null
    private var signalsJob: Job? = null
    private var mediaConnectJob: Job? = null
    private var connectionAttemptStarted = false

    fun getLiveKitRoom(): Room? = liveKitManager.getRoom()
    fun getP2PEglContext(): EglBase.Context? = p2pManager.getEglContext()

    fun onSessionUpdated(context: Context, session: CallSession, permissionsGranted: Boolean) {
        latestSession = session
        if (!permissionsGranted) return
        connectMediaIfReady(context, session)
        startDurationTickerIfActive(session)
        syncP2PPeersIfActive(session)
    }

    private fun connectMediaIfReady(context: Context, session: CallSession) {
        val status = session.resolvedStatus()
        if (status != CallStatus.ACTIVE && !(status == CallStatus.RINGING && session.callerId == currentUserId)) {
            return
        }
        if (connectionAttemptStarted) return
        connectionAttemptStarted = true

        mediaConnectJob?.cancel()
        mediaConnectJob = viewModelScope.launch {
            startCallService(context, session.id, session.callerName, session.resolvedCallType() == CallType.VIDEO)
            val isVideo = session.resolvedCallType() == CallType.VIDEO
            val quality = session.resolvedQuality()

            // Try LiveKit SFU first when Cloud Functions + LiveKit keys are available
            val tokenRes = repository.fetchLiveKitTokenAndWsUrl(session.id)
            if (tokenRes.isSuccess) {
                val info = tokenRes.getOrThrow()
                _activeEngine.value = MediaEngineType.LIVEKIT_SFU
                val lkConnected = liveKitManager.connect(
                    wsUrl = info.wsUrl,
                    token = info.token,
                    enableVideo = isVideo,
                    quality = quality
                )
                if (lkConnected) {
                    _statusNotice.value = null
                    return@launch
                }
                liveKitManager.disconnect()
            }

            // Automatic Real-Time Fallback: Direct WebRTC HD (zero Cloud Functions setup needed)
            startDirectWebRtcFallback(session)
        }
    }

    private suspend fun startDirectWebRtcFallback(session: CallSession) {
        _activeEngine.value = MediaEngineType.DIRECT_WEBRTC
        _statusNotice.value = null
        p2pManager.start(
            enableVideo = session.resolvedCallType() == CallType.VIDEO,
            quality = session.resolvedQuality(),
            globalSettings = globalAppSettings.value
        )

        signalsJob?.cancel()
        signalsJob = viewModelScope.launch {
            repository.observeCallSignals(callId, currentUserId).collect { signals ->
                p2pManager.handleSignals(signals)
            }
        }
        syncP2PPeersIfActive(latestSession ?: session)
    }

    private fun syncP2PPeersIfActive(session: CallSession) {
        if (_activeEngine.value != MediaEngineType.DIRECT_WEBRTC) return
        if (session.resolvedStatus() != CallStatus.ACTIVE) return
        val targets = if (session.groupCall) {
            session.joinedUids.filter { it != currentUserId }
        } else {
            (session.joinedUids + session.participantUids).distinct().filter { it != currentUserId }
        }
        viewModelScope.launch {
            p2pManager.syncPeers(targets, shouldNegotiate = true)
        }
    }

    fun startDurationTickerIfActive(session: CallSession) {
        if (session.resolvedStatus() == CallStatus.ACTIVE && timerJob == null) {
            timerJob = viewModelScope.launch {
                while (true) {
                    delay(1000L)
                    _durationSeconds.value += 1
                }
            }
        }
    }

    fun acceptCall(context: Context, session: CallSession) {
        viewModelScope.launch {
            repository.acceptCall(session.id)
            val activeSession = session.copy(
                status = CallStatus.ACTIVE.name,
                joinedUids = (session.joinedUids + currentUserId).distinct()
            )
            latestSession = activeSession
            connectMediaIfReady(context, activeSession)
            syncP2PPeersIfActive(activeSession)
        }
    }

    fun rejectCall(context: Context) {
        viewModelScope.launch {
            disconnectAllMedia(context)
            repository.rejectOrEndCall(callId, CallStatus.REJECTED, 0)
        }
    }

    fun endCall(context: Context, session: CallSession?) {
        viewModelScope.launch {
            timerJob?.cancel()
            timerJob = null
            disconnectAllMedia(context)
            val existingStatus = session?.resolvedStatus()
            if (existingStatus == CallStatus.ENDED || existingStatus == CallStatus.REJECTED || existingStatus == CallStatus.MISSED) {
                return@launch
            }
            val finalStatus = if (existingStatus == CallStatus.RINGING && session.callerId == currentUserId) {
                CallStatus.MISSED
            } else {
                CallStatus.ENDED
            }
            repository.rejectOrEndCall(callId, finalStatus, _durationSeconds.value)
        }
    }

    fun retryConnection(context: Context) {
        val session = latestSession ?: return
        if (_activeEngine.value == MediaEngineType.DIRECT_WEBRTC) {
            p2pManager.triggerIceRestart()
        } else {
            connectionAttemptStarted = false
            liveKitManager.disconnect()
            p2pManager.disconnect()
            connectMediaIfReady(context, session)
        }
    }

    fun toggleMic() {
        viewModelScope.launch {
            if (_activeEngine.value == MediaEngineType.DIRECT_WEBRTC) {
                p2pManager.toggleMic()
            } else {
                liveKitManager.toggleMic()
            }
        }
    }

    fun toggleCamera() {
        viewModelScope.launch {
            if (_activeEngine.value == MediaEngineType.DIRECT_WEBRTC) {
                p2pManager.toggleCamera()
            } else {
                liveKitManager.toggleCamera()
            }
        }
    }

    fun switchCamera() {
        if (_activeEngine.value == MediaEngineType.DIRECT_WEBRTC) {
            p2pManager.switchCamera()
        } else {
            liveKitManager.switchCamera()
        }
    }

    fun toggleSpeaker() {
        val next = !isSpeakerOn.value
        if (_activeEngine.value == MediaEngineType.DIRECT_WEBRTC) {
            p2pManager.setSpeakerphone(next)
        } else {
            liveKitManager.setSpeakerphone(next)
        }
    }

    fun changeQuality(preset: CallQualityPreset) {
        viewModelScope.launch {
            repository.updateCallQuality(callId, preset)
            if (_activeEngine.value == MediaEngineType.DIRECT_WEBRTC) {
                p2pManager.applyQualityPreset(preset)
            } else {
                liveKitManager.applyQualityPreset(preset)
            }
        }
    }

    fun requestRecording(session: CallSession) {
        viewModelScope.launch {
            val res = repository.requestRecordingConsent(session)
            if (res.isFailure) {
                _statusNotice.value = res.exceptionOrNull()?.localizedMessage
            }
        }
    }

    fun respondToRecording(session: CallSession, grant: Boolean) {
        viewModelScope.launch {
            val res = repository.respondToRecordingConsent(session, grant)
            if (res.isFailure) {
                _statusNotice.value =
                    "Consent saved in Firestore. Backend LiveKit Egress verification requires deployed Cloud Functions (manageCallRecording)."
            }
        }
    }

    fun withdrawRecordingConsent(session: CallSession) {
        viewModelScope.launch {
            repository.withdrawRecordingConsent(session)
        }
    }

    private fun startCallService(context: Context, callId: String, title: String, isVideo: Boolean) {
        runCatching {
            val intent = Intent(context, CallForegroundService::class.java).apply {
                putExtra(CallForegroundService.EXTRA_CALL_ID, callId)
                putExtra(CallForegroundService.EXTRA_TITLE, title)
                putExtra(CallForegroundService.EXTRA_IS_VIDEO, isVideo)
            }
            ContextCompat.startForegroundService(context, intent)
        }
    }

    private fun stopCallService(context: Context) {
        runCatching {
            context.stopService(Intent(context, CallForegroundService::class.java))
        }
    }

    private fun disconnectAllMedia(context: Context? = null) {
        mediaConnectJob?.cancel()
        mediaConnectJob = null
        signalsJob?.cancel()
        signalsJob = null
        liveKitManager.disconnect()
        p2pManager.disconnect()
        context?.let { stopCallService(it) }
    }

    override fun onCleared() {
        super.onCleared()
        timerJob?.cancel()
        disconnectAllMedia(null)
    }
}
