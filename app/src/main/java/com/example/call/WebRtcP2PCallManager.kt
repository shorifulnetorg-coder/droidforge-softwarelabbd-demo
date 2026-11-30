package com.example.call

import android.content.Context
import android.media.AudioAttributes
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.util.Log
import com.example.data.model.CallQualityPreset
import com.example.data.model.CallSignal
import com.example.data.model.GlobalAppSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import livekit.org.webrtc.AudioSource
import livekit.org.webrtc.AudioTrack
import livekit.org.webrtc.BuiltinAudioDecoderFactoryFactory
import livekit.org.webrtc.BuiltinAudioEncoderFactoryFactory
import livekit.org.webrtc.Camera1Enumerator
import livekit.org.webrtc.Camera2Enumerator
import livekit.org.webrtc.CameraVideoCapturer
import livekit.org.webrtc.DataChannel
import livekit.org.webrtc.DefaultVideoDecoderFactory
import livekit.org.webrtc.DefaultVideoEncoderFactory
import livekit.org.webrtc.EglBase
import livekit.org.webrtc.IceCandidate
import livekit.org.webrtc.MediaConstraints
import livekit.org.webrtc.MediaStream
import livekit.org.webrtc.PeerConnection
import livekit.org.webrtc.PeerConnectionFactory
import livekit.org.webrtc.RtpParameters
import livekit.org.webrtc.RtpReceiver
import livekit.org.webrtc.RtpTransceiver
import livekit.org.webrtc.SdpObserver
import livekit.org.webrtc.SessionDescription
import livekit.org.webrtc.SurfaceTextureHelper
import livekit.org.webrtc.VideoSource
import livekit.org.webrtc.VideoTrack
import livekit.org.webrtc.audio.JavaAudioDeviceModule
import java.util.concurrent.Executors

data class P2PRemoteVideoFeed(
    val participantUid: String,
    val videoTrack: VideoTrack
)

/**
 * Automatic Zero-Setup Direct WebRTC HD engine using bundled livekit.org.webrtc.*
 * Provides two-way real-time voice & video over Firestore signaling (/calls/{id}/signals),
 * Opus FEC + DTX packet-loss recovery, hardware AEC/NS, adaptive video bitrate,
 * and automatic ICE restart on Wi-Fi / 4G network switches.
 */
class WebRtcP2PCallManager(
    private val appContext: Context,
    private val localUid: String,
    private val sendSignal: suspend (
        targetId: String,
        signalType: String,
        sdp: String?,
        candidate: String?,
        sdpMid: String?,
        sdpMLineIndex: Int?,
        epoch: Int
    ) -> Unit
) {
    private val webrtcExecutor = Executors.newSingleThreadExecutor()
    private val webrtcDispatcher = webrtcExecutor.asCoroutineDispatcher()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val audioRouter = CallAudioRouter(appContext)

    private var eglBase: EglBase? = null
    private var audioDeviceModule: JavaAudioDeviceModule? = null
    private var factory: PeerConnectionFactory? = null

    private var localAudioSource: AudioSource? = null
    private var localAudioTrack: AudioTrack? = null
    private var localVideoSource: VideoSource? = null
    private var localWebRtcVideoTrack: VideoTrack? = null
    private var videoCapturer: CameraVideoCapturer? = null
    private var surfaceTextureHelper: SurfaceTextureHelper? = null

    private val peers = mutableMapOf<String, PeerConnection>()
    private val pendingIce = mutableMapOf<String, MutableList<IceCandidate>>()
    private val peerEpoch = mutableMapOf<String, Int>()
    private val processedSignalIds = mutableSetOf<String>()

    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    private var initialized = false
    private var activeIceServers: List<PeerConnection.IceServer> = defaultIceServers(null)
    private var currentQuality: CallQualityPreset = CallQualityPreset.AUTO

    private val _connectionState = MutableStateFlow<LiveKitConnectionState>(LiveKitConnectionState.Disconnected)
    val connectionState: StateFlow<LiveKitConnectionState> = _connectionState.asStateFlow()

    private val _localVideoTrack = MutableStateFlow<VideoTrack?>(null)
    val localVideoTrack: StateFlow<VideoTrack?> = _localVideoTrack.asStateFlow()

    private val _remoteVideos = MutableStateFlow<List<P2PRemoteVideoFeed>>(emptyList())
    val remoteVideos: StateFlow<List<P2PRemoteVideoFeed>> = _remoteVideos.asStateFlow()

    private val _isMicMuted = MutableStateFlow(false)
    val isMicMuted: StateFlow<Boolean> = _isMicMuted.asStateFlow()

    private val _isCameraEnabled = MutableStateFlow(false)
    val isCameraEnabled: StateFlow<Boolean> = _isCameraEnabled.asStateFlow()

    private val _isSpeakerOn = MutableStateFlow(false)
    val isSpeakerOn: StateFlow<Boolean> = _isSpeakerOn.asStateFlow()

    private val _isFrontCamera = MutableStateFlow(true)
    val isFrontCamera: StateFlow<Boolean> = _isFrontCamera.asStateFlow()

    fun getEglContext(): EglBase.Context? = eglBase?.eglBaseContext

    suspend fun start(
        enableVideo: Boolean,
        quality: CallQualityPreset,
        globalSettings: GlobalAppSettings?
    ) {
        withContext(webrtcDispatcher) {
            if (initialized) return@withContext
            initialized = true
            currentQuality = quality
            activeIceServers = defaultIceServers(globalSettings)
            _connectionState.value = LiveKitConnectionState.Connecting

            audioRouter.acquire(preferSpeaker = enableVideo)
            _isSpeakerOn.value = enableVideo

            ensureWebRtcInitialized()
            val egl = EglBase.create()
            eglBase = egl

            val adm = JavaAudioDeviceModule.builder(appContext)
                .setUseHardwareAcousticEchoCanceler(
                    JavaAudioDeviceModule.isBuiltInAcousticEchoCancelerSupported()
                )
                .setUseHardwareNoiseSuppressor(
                    JavaAudioDeviceModule.isBuiltInNoiseSuppressorSupported()
                )
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .createAudioDeviceModule()
            audioDeviceModule = adm

            val pcFactory = PeerConnectionFactory.builder()
                .setAudioDeviceModule(adm)
                .setAudioEncoderFactoryFactory(BuiltinAudioEncoderFactoryFactory())
                .setAudioDecoderFactoryFactory(BuiltinAudioDecoderFactoryFactory())
                .setVideoEncoderFactory(DefaultVideoEncoderFactory(egl.eglBaseContext, true, true))
                .setVideoDecoderFactory(DefaultVideoDecoderFactory(egl.eglBaseContext))
                .createPeerConnectionFactory()
            factory = pcFactory

            val audioConstraints = MediaConstraints().apply {
                mandatory.add(MediaConstraints.KeyValuePair("googEchoCancellation", "true"))
                mandatory.add(MediaConstraints.KeyValuePair("googAutoGainControl", "true"))
                mandatory.add(MediaConstraints.KeyValuePair("googNoiseSuppression", "true"))
                mandatory.add(MediaConstraints.KeyValuePair("googHighpassFilter", "true"))
                mandatory.add(MediaConstraints.KeyValuePair("googTypingNoiseDetection", "true"))
            }
            val aSource = pcFactory.createAudioSource(audioConstraints)
            localAudioSource = aSource
            val aTrack = pcFactory.createAudioTrack("nexora_audio_$localUid", aSource).apply {
                setEnabled(true)
                setVolume(1.0)
            }
            localAudioTrack = aTrack
            _isMicMuted.value = false

            if (enableVideo) {
                initVideoTrackLocked(quality, front = true)
            } else {
                _isCameraEnabled.value = false
            }

            registerNetworkCallbackLocked()
        }
    }

    suspend fun syncPeers(remoteUids: List<String>, shouldNegotiate: Boolean) {
        withContext(webrtcDispatcher) {
            if (!initialized || !shouldNegotiate) return@withContext
            for (remoteUid in remoteUids.distinct()) {
                if (remoteUid == localUid || remoteUid.isBlank()) continue
                if (!peers.containsKey(remoteUid)) {
                    val pc = createPeerConnectionLocked(remoteUid)
                    if (pc != null && isOffererFor(remoteUid)) {
                        createAndSendOfferLocked(remoteUid, pc, iceRestart = false)
                    }
                }
            }
        }
    }

    suspend fun handleSignals(signals: List<CallSignal>) {
        withContext(webrtcDispatcher) {
            if (!initialized) return@withContext
            val relevant = signals
                .filter { it.targetId == localUid && it.senderId != localUid && it.id !in processedSignalIds }
                .sortedBy { it.createdAt?.toDate()?.time ?: Long.MAX_VALUE }

            for (signal in relevant) {
                processedSignalIds.add(signal.id)
                val remoteUid = signal.senderId
                val pc = peers[remoteUid] ?: createPeerConnectionLocked(remoteUid) ?: continue

                when (signal.signalType) {
                    "OFFER", "RENEGOTIATE" -> {
                        val sdpText = signal.sdp
                        if (sdpText.isNotBlank()) {
                            peerEpoch[remoteUid] = maxOf(peerEpoch[remoteUid] ?: 0, signal.epoch)
                            val desc = SessionDescription(SessionDescription.Type.OFFER, tuneOpusSdp(sdpText))
                            pc.setRemoteDescription(object : SimpleSdpObserver("setRemoteOffer") {
                                override fun onSetSuccess() {
                                    scope.launch(webrtcDispatcher) {
                                        flushPendingIceLocked(remoteUid, pc)
                                        createAndSendAnswerLocked(remoteUid, pc, signal.epoch)
                                    }
                                }
                            }, desc)
                        }
                    }
                    "ANSWER" -> {
                        val sdpText = signal.sdp
                        if (sdpText.isNotBlank()) {
                            val desc = SessionDescription(SessionDescription.Type.ANSWER, tuneOpusSdp(sdpText))
                            pc.setRemoteDescription(object : SimpleSdpObserver("setRemoteAnswer") {
                                override fun onSetSuccess() {
                                    scope.launch(webrtcDispatcher) {
                                        flushPendingIceLocked(remoteUid, pc)
                                    }
                                }
                            }, desc)
                        }
                    }
                    "ICE" -> {
                        if (signal.candidate.isNotBlank()) {
                            val cand = IceCandidate(signal.sdpMid, signal.sdpMLineIndex, signal.candidate)
                            if (pc.remoteDescription != null) {
                                runCatching { pc.addIceCandidate(cand) }
                            } else {
                                pendingIce.getOrPut(remoteUid) { mutableListOf() }.add(cand)
                            }
                        }
                    }
                }
            }
        }
    }

    fun toggleMic(): Boolean {
        val nextMuted = !_isMicMuted.value
        _isMicMuted.value = nextMuted
        scope.launch(webrtcDispatcher) {
            runCatching { localAudioTrack?.setEnabled(!nextMuted) }
        }
        return nextMuted
    }

    fun toggleCamera() {
        val nextEnabled = !_isCameraEnabled.value
        scope.launch(webrtcDispatcher) {
            if (!initialized) return@launch
            if (nextEnabled) {
                if (localWebRtcVideoTrack == null) {
                    initVideoTrackLocked(currentQuality, _isFrontCamera.value)
                    localWebRtcVideoTrack?.let { vt ->
                        peers.forEach { (remoteUid, pc) ->
                            runCatching { pc.addTrack(vt, listOf("nexora_stream")) }
                            applyVideoSenderLimitsLocked(pc, currentQuality)
                            if (isOffererFor(remoteUid)) {
                                createAndSendOfferLocked(remoteUid, pc, iceRestart = false)
                            }
                        }
                    }
                } else {
                    localWebRtcVideoTrack?.setEnabled(true)
                    val (w, h, fps) = qualityCaptureSize(currentQuality)
                    runCatching { videoCapturer?.startCapture(w, h, fps) }
                    _isCameraEnabled.value = true
                }
            } else {
                localWebRtcVideoTrack?.setEnabled(false)
                runCatching { videoCapturer?.stopCapture() }
                _isCameraEnabled.value = false
            }
        }
    }

    fun switchCamera() {
        val nextFront = !_isFrontCamera.value
        _isFrontCamera.value = nextFront
        scope.launch(webrtcDispatcher) {
            runCatching {
                videoCapturer?.switchCamera(null)
            }
        }
    }

    fun setSpeakerphone(enabled: Boolean) {
        _isSpeakerOn.value = enabled
        audioRouter.setSpeakerphone(enabled)
    }

    fun applyQualityPreset(quality: CallQualityPreset) {
        currentQuality = quality
        scope.launch(webrtcDispatcher) {
            val (w, h, fps) = qualityCaptureSize(quality)
            runCatching { videoCapturer?.changeCaptureFormat(w, h, fps) }
            peers.values.forEach { applyVideoSenderLimitsLocked(it, quality) }
        }
    }

    fun triggerIceRestart() {
        scope.launch(webrtcDispatcher) {
            if (!initialized) return@launch
            _connectionState.value = LiveKitConnectionState.Reconnecting
            peers.forEach { (remoteUid, pc) ->
                if (isOffererFor(remoteUid)) {
                    createAndSendOfferLocked(remoteUid, pc, iceRestart = true)
                } else {
                    runCatching { pc.restartIce() }
                }
            }
        }
    }

    private fun initVideoTrackLocked(quality: CallQualityPreset, front: Boolean) {
        val pcFactory = factory ?: return
        val egl = eglBase ?: return
        val capturer = createCameraCapturer(front) ?: return
        val sth = SurfaceTextureHelper.create("NexoraCaptureThread", egl.eglBaseContext)
        val vSource = pcFactory.createVideoSource(capturer.isScreencast)
        capturer.initialize(sth, appContext, vSource.capturerObserver)
        val (w, h, fps) = qualityCaptureSize(quality)
        runCatching { capturer.startCapture(w, h, fps) }

        val vTrack = pcFactory.createVideoTrack("nexora_video_$localUid", vSource).apply {
            setEnabled(true)
        }
        videoCapturer = capturer
        surfaceTextureHelper = sth
        localVideoSource = vSource
        localWebRtcVideoTrack = vTrack
        _localVideoTrack.value = vTrack
        _isCameraEnabled.value = true
    }

    private fun createPeerConnectionLocked(remoteUid: String): PeerConnection? {
        val pcFactory = factory ?: return null
        val rtcConfig = PeerConnection.RTCConfiguration(activeIceServers).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
            continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
            bundlePolicy = PeerConnection.BundlePolicy.MAXBUNDLE
            rtcpMuxPolicy = PeerConnection.RtcpMuxPolicy.REQUIRE
            audioJitterBufferMaxPackets = 120
            audioJitterBufferFastAccelerate = true
            iceCandidatePoolSize = 4
            enableCpuOveruseDetection = true
        }

        val pc = pcFactory.createPeerConnection(rtcConfig, object : PeerConnection.Observer {
            override fun onSignalingChange(state: PeerConnection.SignalingState?) {}
            override fun onIceConnectionChange(state: PeerConnection.IceConnectionState?) {
                when (state) {
                    PeerConnection.IceConnectionState.CONNECTED,
                    PeerConnection.IceConnectionState.COMPLETED -> {
                        _connectionState.value = LiveKitConnectionState.Connected
                        audioRouter.setSpeakerphone(_isSpeakerOn.value)
                    }
                    PeerConnection.IceConnectionState.DISCONNECTED -> {
                        _connectionState.value = LiveKitConnectionState.Reconnecting
                    }
                    PeerConnection.IceConnectionState.FAILED -> {
                        _connectionState.value = LiveKitConnectionState.Reconnecting
                        scope.launch(webrtcDispatcher) {
                            val activePc = peers[remoteUid] ?: return@launch
                            if (isOffererFor(remoteUid)) {
                                createAndSendOfferLocked(remoteUid, activePc, iceRestart = true)
                            }
                        }
                    }
                    else -> Unit
                }
            }

            override fun onConnectionChange(newState: PeerConnection.PeerConnectionState?) {
                when (newState) {
                    PeerConnection.PeerConnectionState.CONNECTED -> {
                        _connectionState.value = LiveKitConnectionState.Connected
                    }
                    PeerConnection.PeerConnectionState.CONNECTING -> {
                        if (_connectionState.value !is LiveKitConnectionState.Connected) {
                            _connectionState.value = LiveKitConnectionState.Connecting
                        }
                    }
                    PeerConnection.PeerConnectionState.DISCONNECTED,
                    PeerConnection.PeerConnectionState.FAILED -> {
                        _connectionState.value = LiveKitConnectionState.Reconnecting
                    }
                    else -> Unit
                }
            }

            override fun onIceConnectionReceivingChange(receiving: Boolean) {}
            override fun onIceGatheringChange(state: PeerConnection.IceGatheringState?) {}
            override fun onIceCandidate(candidate: IceCandidate?) {
                val cand = candidate ?: return
                val epoch = peerEpoch[remoteUid] ?: 0
                scope.launch {
                    runCatching {
                        sendSignal(
                            remoteUid,
                            "ICE",
                            null,
                            cand.sdp,
                            cand.sdpMid ?: "0",
                            cand.sdpMLineIndex,
                            epoch
                        )
                    }
                }
            }

            override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>?) {}
            override fun onAddStream(stream: MediaStream?) {
                stream?.audioTracks?.forEach {
                    it.setEnabled(true)
                    it.setVolume(1.0)
                }
                val vTrack = stream?.videoTracks?.firstOrNull()
                if (vTrack != null) {
                    vTrack.setEnabled(true)
                    updateRemoteVideoFeed(remoteUid, vTrack)
                }
            }

            override fun onRemoveStream(stream: MediaStream?) {
                removeRemoteVideoFeed(remoteUid)
            }

            override fun onDataChannel(dc: DataChannel?) {}
            override fun onRenegotiationNeeded() {}
            override fun onAddTrack(receiver: RtpReceiver?, mediaStreams: Array<out MediaStream>?) {
                val track = receiver?.track()
                if (track is AudioTrack) {
                    track.setEnabled(true)
                    track.setVolume(1.0)
                } else if (track is VideoTrack) {
                    track.setEnabled(true)
                    updateRemoteVideoFeed(remoteUid, track)
                }
            }

            override fun onTrack(transceiver: RtpTransceiver?) {
                val track = transceiver?.receiver?.track()
                if (track is AudioTrack) {
                    track.setEnabled(true)
                    track.setVolume(1.0)
                } else if (track is VideoTrack) {
                    track.setEnabled(true)
                    updateRemoteVideoFeed(remoteUid, track)
                }
            }
        }) ?: return null

        localAudioTrack?.let { pc.addTrack(it, listOf("nexora_stream")) }
        localWebRtcVideoTrack?.let {
            pc.addTrack(it, listOf("nexora_stream"))
            applyVideoSenderLimitsLocked(pc, currentQuality)
        }
        peers[remoteUid] = pc
        return pc
    }

    private fun createAndSendOfferLocked(remoteUid: String, pc: PeerConnection, iceRestart: Boolean) {
        val nextEpoch = if (iceRestart) (peerEpoch[remoteUid] ?: 0) + 1 else (peerEpoch[remoteUid] ?: 0)
        peerEpoch[remoteUid] = nextEpoch
        val constraints = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", "true"))
            if (iceRestart) {
                mandatory.add(MediaConstraints.KeyValuePair("IceRestart", "true"))
            }
        }
        pc.createOffer(object : SimpleSdpObserver("createOffer") {
            override fun onCreateSuccess(desc: SessionDescription?) {
                val offer = desc ?: return
                val tuned = SessionDescription(offer.type, tuneOpusSdp(offer.description))
                pc.setLocalDescription(object : SimpleSdpObserver("setLocalOffer") {
                    override fun onSetSuccess() {
                        scope.launch {
                            runCatching {
                                sendSignal(
                                    remoteUid,
                                    if (iceRestart) "RENEGOTIATE" else "OFFER",
                                    tuned.description,
                                    null,
                                    null,
                                    null,
                                    nextEpoch
                                )
                            }
                        }
                    }
                }, tuned)
            }
        }, constraints)
    }

    private fun createAndSendAnswerLocked(remoteUid: String, pc: PeerConnection, epoch: Int) {
        val constraints = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", "true"))
        }
        pc.createAnswer(object : SimpleSdpObserver("createAnswer") {
            override fun onCreateSuccess(desc: SessionDescription?) {
                val answer = desc ?: return
                val tuned = SessionDescription(answer.type, tuneOpusSdp(answer.description))
                pc.setLocalDescription(object : SimpleSdpObserver("setLocalAnswer") {
                    override fun onSetSuccess() {
                        scope.launch {
                            runCatching {
                                sendSignal(
                                    remoteUid,
                                    "ANSWER",
                                    tuned.description,
                                    null,
                                    null,
                                    null,
                                    epoch
                                )
                            }
                        }
                    }
                }, tuned)
            }
        }, constraints)
    }

    private fun flushPendingIceLocked(remoteUid: String, pc: PeerConnection) {
        val list = pendingIce.remove(remoteUid) ?: return
        for (cand in list) {
            runCatching { pc.addIceCandidate(cand) }
        }
    }

    private fun applyVideoSenderLimitsLocked(pc: PeerConnection, quality: CallQualityPreset) {
        val maxBps = when (quality) {
            CallQualityPreset.AUTO -> 900_000
            CallQualityPreset.HD_720P -> 1_500_000
            CallQualityPreset.FHD_1080P -> 2_500_000
            CallQualityPreset.UHD_4K -> 4_500_000
        }
        for (sender in pc.senders) {
            if (sender.track()?.kind() == "video") {
                val params = sender.parameters
                params.degradationPreference = RtpParameters.DegradationPreference.MAINTAIN_FRAMERATE
                params.encodings.forEach { enc ->
                    enc.maxBitrateBps = maxBps
                    enc.minBitrateBps = 120_000
                }
                runCatching { sender.parameters = params }
            }
        }
    }

    private fun updateRemoteVideoFeed(remoteUid: String, track: VideoTrack) {
        val current = _remoteVideos.value.filterNot { it.participantUid == remoteUid }
        _remoteVideos.value = current + P2PRemoteVideoFeed(remoteUid, track)
    }

    private fun removeRemoteVideoFeed(remoteUid: String) {
        _remoteVideos.value = _remoteVideos.value.filterNot { it.participantUid == remoteUid }
    }

    private fun createCameraCapturer(front: Boolean): CameraVideoCapturer? {
        val enumerator = if (Camera2Enumerator.isSupported(appContext)) {
            Camera2Enumerator(appContext)
        } else {
            Camera1Enumerator(true)
        }
        val names = enumerator.deviceNames
        val preferred = names.firstOrNull {
            if (front) enumerator.isFrontFacing(it) else enumerator.isBackFacing(it)
        } ?: names.firstOrNull() ?: return null
        return enumerator.createCapturer(preferred, null)
    }

    private fun registerNetworkCallbackLocked() {
        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                if (peers.isNotEmpty()) {
                    scope.launch(webrtcDispatcher) {
                        peers.forEach { (remoteUid, pc) ->
                            val state = pc.iceConnectionState()
                            if (state == PeerConnection.IceConnectionState.DISCONNECTED ||
                                state == PeerConnection.IceConnectionState.FAILED
                            ) {
                                if (isOffererFor(remoteUid)) {
                                    createAndSendOfferLocked(remoteUid, pc, iceRestart = true)
                                } else {
                                    runCatching { pc.restartIce() }
                                }
                            }
                        }
                    }
                }
            }
        }
        networkCallback = cb
        val req = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()
        runCatching { cm.registerNetworkCallback(req, cb) }
    }

    private fun isOffererFor(remoteUid: String): Boolean = localUid < remoteUid

    private fun qualityCaptureSize(quality: CallQualityPreset): Triple<Int, Int, Int> = when (quality) {
        CallQualityPreset.AUTO -> Triple(640, 480, 24)
        CallQualityPreset.HD_720P -> Triple(1280, 720, 30)
        CallQualityPreset.FHD_1080P -> Triple(1920, 1080, 30)
        CallQualityPreset.UHD_4K -> Triple(3840, 2160, 30)
    }

    fun disconnect() {
        scope.launch(webrtcDispatcher) {
            if (!initialized) return@launch
            initialized = false

            networkCallback?.let { cb ->
                val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                runCatching { cm?.unregisterNetworkCallback(cb) }
            }
            networkCallback = null

            peers.values.forEach { pc ->
                runCatching { pc.close() }
                runCatching { pc.dispose() }
            }
            peers.clear()
            pendingIce.clear()
            peerEpoch.clear()
            processedSignalIds.clear()

            runCatching { videoCapturer?.stopCapture() }
            runCatching { videoCapturer?.dispose() }
            videoCapturer = null
            runCatching { surfaceTextureHelper?.dispose() }
            surfaceTextureHelper = null

            runCatching { localWebRtcVideoTrack?.dispose() }
            localWebRtcVideoTrack = null
            runCatching { localVideoSource?.dispose() }
            localVideoSource = null

            runCatching { localAudioTrack?.dispose() }
            localAudioTrack = null
            runCatching { localAudioSource?.dispose() }
            localAudioSource = null

            runCatching { audioDeviceModule?.release() }
            audioDeviceModule = null
            runCatching { factory?.dispose() }
            factory = null
            runCatching { eglBase?.release() }
            eglBase = null

            _localVideoTrack.value = null
            _remoteVideos.value = emptyList()
            _isMicMuted.value = false
            _isCameraEnabled.value = false
            _isSpeakerOn.value = false
            _connectionState.value = LiveKitConnectionState.Disconnected
            audioRouter.release()
        }
    }

    private open class SimpleSdpObserver(private val tag: String) : SdpObserver {
        override fun onCreateSuccess(desc: SessionDescription?) {}
        override fun onSetSuccess() {}
        override fun onCreateFailure(error: String?) {
            Log.w("WebRtcP2P", "$tag createFailure: $error")
        }
        override fun onSetFailure(error: String?) {
            Log.w("WebRtcP2P", "$tag setFailure: $error")
        }
    }

    companion object {
        @Volatile
        private var peerConnectionFactoryInitialized = false

        fun defaultIceServers(settings: GlobalAppSettings?): List<PeerConnection.IceServer> {
            val list = mutableListOf(
                PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer(),
                PeerConnection.IceServer.builder("stun:stun1.l.google.com:19302").createIceServer(),
                PeerConnection.IceServer.builder("stun:stun2.l.google.com:19302").createIceServer(),
                PeerConnection.IceServer.builder("stun:stun.cloudflare.com:3478").createIceServer()
            )
            val turnUrl = settings?.turnServerUrl?.trim().orEmpty()
            if (turnUrl.isNotBlank()) {
                val builder = PeerConnection.IceServer.builder(turnUrl)
                if (!settings?.turnUsername.isNullOrBlank()) {
                    builder.setUsername(settings?.turnUsername)
                }
                if (!settings?.turnCredential.isNullOrBlank()) {
                    builder.setPassword(settings?.turnCredential)
                }
                list.add(builder.createIceServer())
            }
            return list
        }

        /**
         * Optimizes SDP for real-time speech clarity & weak-network packet loss resilience:
         * enables Opus In-Band FEC (useinbandfec=1) and DTX (usedtx=1).
         */
        fun tuneOpusSdp(sdp: String): String {
            val lines = sdp.split("\r\n").toMutableList()
            val opusPayload = lines.firstOrNull { it.startsWith("a=rtpmap:") && it.contains("opus/48000", ignoreCase = true) }
                ?.substringAfter("a=rtpmap:")
                ?.substringBefore(" ")
                ?: return sdp

            val fmtpPrefix = "a=fmtp:$opusPayload "
            val fmtpIndex = lines.indexOfFirst { it.startsWith(fmtpPrefix) }
            if (fmtpIndex >= 0) {
                var line = lines[fmtpIndex]
                if (!line.contains("useinbandfec=")) line += ";useinbandfec=1"
                if (!line.contains("usedtx=")) line += ";usedtx=1"
                if (!line.contains("maxaveragebitrate=")) line += ";maxaveragebitrate=32000"
                lines[fmtpIndex] = line
            } else {
                val rtpmapIdx = lines.indexOfFirst { it.startsWith("a=rtpmap:$opusPayload ") }
                if (rtpmapIdx >= 0) {
                    lines.add(rtpmapIdx + 1, "${fmtpPrefix}minptime=10;useinbandfec=1;usedtx=1;maxaveragebitrate=32000")
                }
            }
            return lines.joinToString("\r\n")
        }
    }

    private fun ensureWebRtcInitialized() {
        if (!peerConnectionFactoryInitialized) {
            synchronized(Companion::class.java) {
                if (!peerConnectionFactoryInitialized) {
                    PeerConnectionFactory.initialize(
                        PeerConnectionFactory.InitializationOptions.builder(appContext)
                            .setEnableInternalTracer(false)
                            .createInitializationOptions()
                    )
                    peerConnectionFactoryInitialized = true
                }
            }
        }
    }
}
