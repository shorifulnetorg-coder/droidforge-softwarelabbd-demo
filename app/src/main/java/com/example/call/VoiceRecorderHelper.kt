package com.example.call

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import java.io.File

class VoiceRecorderHelper(private val context: Context) {
    private var recorder: MediaRecorder? = null
    private var outputFile: File? = null
    private var startTimeMs: Long = 0L

    fun startRecording(): File {
        stopRecording()
        val file = File(context.cacheDir, "voice_${System.currentTimeMillis()}.m4a")
        val mediaRecorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(context)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }
        mediaRecorder.apply {
            setAudioSource(MediaRecorder.AudioSource.MIC)
            setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            setAudioEncodingBitRate(96000)
            setAudioSamplingRate(44100)
            setOutputFile(file.absolutePath)
            prepare()
            start()
        }
        recorder = mediaRecorder
        outputFile = file
        startTimeMs = System.currentTimeMillis()
        return file
    }

    fun stopRecording(): Pair<File?, Int> {
        val durationMs = (System.currentTimeMillis() - startTimeMs).toInt().coerceAtLeast(0)
        val file = outputFile
        try {
            recorder?.apply {
                stop()
                release()
            }
        } catch (_: Exception) {
            runCatching { recorder?.release() }
        } finally {
            recorder = null
            outputFile = null
        }
        return Pair(file, durationMs)
    }

    fun cancelRecording() {
        val (file, _) = stopRecording()
        runCatching { file?.delete() }
    }
}
