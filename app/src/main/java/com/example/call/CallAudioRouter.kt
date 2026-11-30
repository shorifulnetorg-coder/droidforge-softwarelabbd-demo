package com.example.call

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.util.Log

/**
 * Manages Android voice-communication audio focus, MODE_IN_COMMUNICATION,
 * microphone unmuting, and API 31+ setCommunicationDevice routing for both
 * LiveKit SFU and Direct WebRTC P2P engines.
 */
class CallAudioRouter(context: Context) {
    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

    private var acquired = false
    private var previousMode = AudioManager.MODE_NORMAL
    private var previousSpeakerOn = false
    private var previousMicMute = false
    private var focusRequest: AudioFocusRequest? = null

    fun acquire(preferSpeaker: Boolean) {
        val am = audioManager ?: return
        if (!acquired) {
            previousMode = runCatching { am.mode }.getOrDefault(AudioManager.MODE_NORMAL)
            @Suppress("DEPRECATION")
            previousSpeakerOn = runCatching { am.isSpeakerphoneOn }.getOrDefault(false)
            previousMicMute = runCatching { am.isMicrophoneMute }.getOrDefault(false)
            acquired = true
        }

        requestVoiceFocus(am)
        runCatching {
            am.mode = AudioManager.MODE_IN_COMMUNICATION
            am.isMicrophoneMute = false
        }.onFailure {
            Log.w("CallAudioRouter", "Failed setting communication mode: ${it.message}")
        }
        setSpeakerphone(preferSpeaker)
    }

    fun setSpeakerphone(enabled: Boolean) {
        val am = audioManager ?: return
        runCatching {
            am.mode = AudioManager.MODE_IN_COMMUNICATION
            am.isMicrophoneMute = false
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching {
                val devices = am.availableCommunicationDevices
                val target = if (enabled) {
                    devices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
                } else {
                    devices.firstOrNull {
                        it.type == AudioDeviceInfo.TYPE_BLE_HEADSET ||
                            it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                            it.type == AudioDeviceInfo.TYPE_USB_HEADSET ||
                            it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                            it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                            it.type == AudioDeviceInfo.TYPE_HEARING_AID
                    } ?: devices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_EARPIECE }
                }
                if (target != null) {
                    val ok = am.setCommunicationDevice(target)
                    if (!ok) {
                        @Suppress("DEPRECATION")
                        am.isSpeakerphoneOn = enabled
                    }
                } else {
                    am.clearCommunicationDevice()
                    @Suppress("DEPRECATION")
                    am.isSpeakerphoneOn = enabled
                }
            }.onFailure {
                @Suppress("DEPRECATION")
                runCatching { am.isSpeakerphoneOn = enabled }
            }
        } else {
            @Suppress("DEPRECATION")
            runCatching { am.isSpeakerphoneOn = enabled }
        }
    }

    fun release() {
        val am = audioManager ?: return
        if (!acquired) return
        acquired = false

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching { am.clearCommunicationDevice() }
        }
        runCatching {
            @Suppress("DEPRECATION")
            am.isSpeakerphoneOn = previousSpeakerOn
            am.isMicrophoneMute = previousMicMute
            am.mode = if (previousMode == AudioManager.MODE_IN_COMMUNICATION) AudioManager.MODE_NORMAL else previousMode
        }
        abandonVoiceFocus(am)
    }

    private fun requestVoiceFocus(am: AudioManager) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()
            val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                .setAudioAttributes(attrs)
                .setAcceptsDelayedFocusGain(true)
                .setOnAudioFocusChangeListener { }
                .build()
            focusRequest = req
            runCatching { am.requestAudioFocus(req) }
        } else {
            @Suppress("DEPRECATION")
            runCatching {
                am.requestAudioFocus(
                    null,
                    AudioManager.STREAM_VOICE_CALL,
                    AudioManager.AUDIOFOCUS_GAIN_TRANSIENT
                )
            }
        }
    }

    private fun abandonVoiceFocus(am: AudioManager) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            focusRequest?.let { req ->
                runCatching { am.abandonAudioFocusRequest(req) }
            }
            focusRequest = null
        } else {
            @Suppress("DEPRECATION")
            runCatching { am.abandonAudioFocus(null) }
        }
    }
}
