package com.bmindfull.app.overlay

import android.Manifest
import android.content.pm.PackageManager
import android.media.MediaRecorder
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import java.io.File

/**
 * Invisible activity that records the user's spoken reflection. The microphone may only be used
 * while an activity is visible, which the overlay (a service window) is not. Recording stops when
 * asked to, when the time limit is hit, or as soon as the activity stops being visible.
 */
class RecordingActivity : ComponentActivity() {
    private var recorder: MediaRecorder? = null
    private var file: File? = null
    private var startedAt = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            fail("Microphone permission is missing.")
            return
        }
        val target = File(File(filesDir, "reflections").apply { mkdirs() }, "reflection-${System.currentTimeMillis()}.aac")
        try {
            @Suppress("DEPRECATION")
            val media = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(this) else MediaRecorder()
            media.apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.AAC_ADTS)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioChannels(1)
                setAudioSamplingRate(16_000)
                setAudioEncodingBitRate(48_000)
                setMaxDuration(MAX_DURATION_MS)
                setOutputFile(target.absolutePath)
                setOnInfoListener { _, what, _ ->
                    if (what == MediaRecorder.MEDIA_RECORDER_INFO_MAX_DURATION_REACHED) finishRecording()
                }
                prepare()
                start()
            }
            recorder = media
            file = target
            startedAt = System.currentTimeMillis()
            RecordingBus.events.tryEmit(RecordingBus.Event.Started(startedAt))
        } catch (e: Exception) {
            target.delete()
            fail("Could not start recording.")
            return
        }
        lifecycleScope.launch { RecordingBus.stopRequests.collect { finishRecording() } }
    }

    override fun onStop() {
        super.onStop()
        finishRecording() // Never keep the microphone open in the background.
    }

    override fun onDestroy() {
        recorder?.release()
        recorder = null
        super.onDestroy()
    }

    private fun finishRecording() {
        val media = recorder ?: return
        recorder = null
        val target = file
        val duration = System.currentTimeMillis() - startedAt
        try {
            media.stop()
            media.release()
            if (target != null && duration >= MIN_DURATION_MS) {
                RecordingBus.events.tryEmit(RecordingBus.Event.Finished(target.absolutePath, duration))
            } else {
                target?.delete()
                RecordingBus.events.tryEmit(RecordingBus.Event.Failed("That was too short. Try again."))
            }
        } catch (e: RuntimeException) {
            media.release()
            target?.delete()
            RecordingBus.events.tryEmit(RecordingBus.Event.Failed("Nothing was recorded. Try again."))
        }
        if (!isFinishing) finish()
    }

    private fun fail(message: String) {
        RecordingBus.events.tryEmit(RecordingBus.Event.Failed(message))
        finish()
    }

    private companion object {
        const val MAX_DURATION_MS = 5 * 60 * 1000
        const val MIN_DURATION_MS = 1_000L
    }
}
