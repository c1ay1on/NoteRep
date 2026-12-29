package com.NoteRep.speech

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.Locale

/** Thin wrapper round Android TextToSpeech that reports which characters are being spoken. */
class Speaker(context: Context) {
    private val _spoken = MutableStateFlow<IntRange?>(null)

    /** Character range of the word being read by [readAlong], or null. */
    val spoken: StateFlow<IntRange?> = _spoken

    private var ready = false
    private var pending: Pair<String, String>? = null
    private lateinit var tts: TextToSpeech

    init {
        tts = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                ready = true
                tts.language = Locale.US
                tts.setSpeechRate(0.85f)
                pending?.let { (text, id) -> speak(text, id) }
                pending = null
            }
        }
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) = Unit

            override fun onRangeStart(utteranceId: String?, start: Int, end: Int, frame: Int) {
                if (utteranceId == READ_ALONG) _spoken.value = start until end
            }

            override fun onDone(utteranceId: String?) {
                if (utteranceId == READ_ALONG) _spoken.value = null
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                _spoken.value = null
            }

            override fun onStop(utteranceId: String?, interrupted: Boolean) {
                if (utteranceId == READ_ALONG) _spoken.value = null
            }
        })
    }

    fun say(text: String) = speak(text, "say")

    fun readAlong(text: String) = speak(text, READ_ALONG)

    fun stop() {
        pending = null
        if (ready) tts.stop()
        _spoken.value = null
    }

    private fun speak(text: String, id: String) {
        if (!ready) {
            pending = text to id
            return
        }
        _spoken.value = null
        tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, id)
    }

    private companion object {
        const val READ_ALONG = "read-along"
    }
}
