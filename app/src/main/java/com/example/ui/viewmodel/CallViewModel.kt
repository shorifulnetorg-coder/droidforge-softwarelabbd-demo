package com.example.ui.viewmodel

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.call.CallForegroundService
import com.example.call.LiveKitCallManager
import com.example.call.LiveKitConnectionState
import com.example.call.RemoteVideoFeed
import com.example.data.firebase.NexoraRepository
import com.example.data.model.CallQualityPreset
import com.example.data.model.CallSession
import com.example.data.model.CallStatus
import com.example.data.model.CallType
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
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class CallViewModel(
    private val repository: NexoraRepository,
    private val liveKitManager: LiveKitCallManager,
    private val callId: String,
    val currentUserId: String
) : ViewModel() {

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

    val connectionState: StateFlow<LiveKitConnectionState> = liveKitManager.connectionState
    val localVideoTrack: StateFlow<LocalVideoTrack?> = liveKitManager.localVideoTrack
    val remoteVideos: StateFlow<List<RemoteVideoFeed>> = liveKitManager.remoteVideos
    val isMicMuted: StateFlow<Boolean> = liveKitManager.isMicMuted
    val isCameraEnabled: StateFlow<Boolean> = liveKitManager.isCameraEnabled
    val isSpeakerOn: StateFlow<Boolean> = liveKitManager.isSpeakerOn
    val isFrontCamera: StateFlow<Boolean> = liveKitManager.isFrontCamera

    private val _durationSeconds = MutableStateFlow(0)
    val durationSeconds: StateFlow<Int> = _durationSeconds.asStateFlow()

    private val _sfuStatusMessage = MutableStateFlow<String?>(null)
    val sfuStatusMessage: StateFlow<String?> = _sfuStatusMessage.asStateFlow()

    private var timerJob: Job? = null
    private var hasConnectedLiveKit = false

    val globalAppSettings: StateFlow<com.example.data.model.GlobalAppSettings> =
        repository.observeGlobalAppSettings()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), com.example.data.model.GlobalAppSettings())

    fun getLiveKitRoom(): Room? = liveKitManager.getRoom()

    fun connectMediaIfReady(context: Context, session: CallSession) {
        if (hasConnectedLiveKit) return
        val status = session.resolvedStatus()
        if (status != CallStatus.ACTIVE && !(status == CallStatus.RINGING && session.callerId == currentUserId)) {
            return
        }
        hasConnectedLiveKit = true

        viewModelScope.launch {
            startCallService(context, session.callerName, session.resolvedCallType() == CallType.VIDEO)
            val tokenRes = repository.fetchLiveKitTokenAndWsUrl(session.id)
            if (tokenRes.isSuccess) {
                val info = tokenRes.getOrThrow()
                liveKitManager.connect(
                    wsUrl = info.wsUrl,
                    token = info.token,
                    enableVideo = session.resolvedCallType() == CallType.VIDEO,
                    quality = session.resolvedQuality()
                )
            } else {
                _sfuStatusMessage.value =
                    "Firestore call signaling is active, but LiveKit media transport requires deploying Cloud Functions (generateLiveKitToken) and configuring LIVEKIT_URL / LIVEKIT_API_KEY / LIVEKIT_API_SECRET."
            }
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
            connectMediaIfReady(context, session.copy(status = CallStatus.ACTIVE.name))
        }
    }

    fun rejectCall(context: Context) {
        viewModelScope.launch {
            stopCallService(context)
            liveKitManager.disconnect()
            repository.rejectOrEndCall(callId, CallStatus.REJECTED, 0)
        }
    }

    fun endCall(context: Context, session: CallSession?) {
        viewModelScope.launch {
            timerJob?.cancel()
            timerJob = null
            stopCallService(context)
            liveKitManager.disconnect()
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

    fun toggleMic() {
        viewModelScope.launch { liveKitManager.toggleMic() }
    }

    fun toggleCamera() {
        viewModelScope.launch { liveKitManager.toggleCamera() }
    }

    fun switchCamera() {
        liveKitManager.switchCamera()
    }

    fun toggleSpeaker() {
        liveKitManager.setSpeakerphone(!isSpeakerOn.value)
    }

    fun changeQuality(preset: CallQualityPreset) {
        viewModelScope.launch {
            repository.updateCallQuality(callId, preset)
            liveKitManager.applyQualityPreset(preset)
        }
    }

    fun requestRecording(session: CallSession) {
        viewModelScope.launch {
            val res = repository.requestRecordingConsent(session)
            if (res.isFailure) {
                _sfuStatusMessage.value = res.exceptionOrNull()?.localizedMessage
            }
        }
    }

    fun respondToRecording(session: CallSession, grant: Boolean) {
        viewModelScope.launch {
            val res = repository.respondToRecordingConsent(session, grant)
            if (res.isFailure) {
                _sfuStatusMessage.value =
                    "Consent saved in Firestore. Backend LiveKit Egress verification requires deployed Cloud Functions (manageCallRecording)."
            }
        }
    }

    fun withdrawRecordingConsent(session: CallSession) {
        viewModelScope.launch {
            repository.withdrawRecordingConsent(session)
        }
    }

    private fun startCallService(context: Context, title: String, isVideo: Boolean) {
        runCatching {
            val intent = Intent(context, CallForegroundService::class.java).apply {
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

    override fun onCleared() {
        super.onCleared()
        timerJob?.cancel()
        liveKitManager.disconnect()
    }
}
