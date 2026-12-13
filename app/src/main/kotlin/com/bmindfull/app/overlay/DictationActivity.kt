package com.bmindfull.app.overlay

import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch

/**
 * Invisible activity that listens through the system speech recognizer. The microphone may only
 * be used while an activity is visible, which the overlay (a service window) is not.
 */
class DictationActivity : ComponentActivity() {
    private var recognizer: SpeechRecognizer? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            DictationBus.events.tryEmit(DictationBus.Event.Failed("Speech recognition is not available on this phone."))
            finish()
            return
        }
        recognizer = SpeechRecognizer.createSpeechRecognizer(this).apply {
            setRecognitionListener(listener)
            startListening(
                Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                    .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true),
            )
        }
        lifecycleScope.launch { DictationBus.stopRequests.collect { recognizer?.stopListening() } }
    }

    override fun onStop() {
        super.onStop()
        if (!isFinishing) finish() // Never keep listening in the background.
    }

    override fun onDestroy() {
        recognizer?.destroy()
        recognizer = null
        super.onDestroy()
    }

    private val listener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) { DictationBus.events.tryEmit(DictationBus.Event.Listening) }

        override fun onPartialResults(partialResults: Bundle?) {
            best(partialResults)?.let { DictationBus.events.tryEmit(DictationBus.Event.Partial(it)) }
        }

        override fun onResults(results: Bundle?) {
            DictationBus.events.tryEmit(DictationBus.Event.Final(best(results).orEmpty()))
            finish()
        }

        override fun onError(error: Int) {
            val message = when (error) {
                SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Did not catch that. Try again."
                SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Speech recognition needs a connection right now."
                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission is missing."
                else -> "Speech recognition failed (code $error)."
            }
            DictationBus.events.tryEmit(DictationBus.Event.Failed(message))
            finish()
        }

        override fun onBeginningOfSpeech() {}
        override fun onRmsChanged(rmsdB: Float) {}
        override fun onBufferReceived(buffer: ByteArray?) {}
        override fun onEndOfSpeech() {}
        override fun onEvent(eventType: Int, params: Bundle?) {}
    }

    private fun best(bundle: Bundle?): String? =
        bundle?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
}
