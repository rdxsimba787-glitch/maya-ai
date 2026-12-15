package com.mrluma.maya.voice

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import kotlinx.coroutines.flow.MutableStateFlow
import java.util.Locale

/** Real Android SpeechRecognizer (STT) + Android TextToSpeech (TTS). Must be used on the main thread. */
class VoiceManager(private val ctx: Context) : TextToSpeech.OnInitListener {
    enum class St { IDLE, LISTENING, THINKING, SPEAKING }

    val state = MutableStateFlow(St.IDLE)
    val partial = MutableStateFlow("")
    val level = MutableStateFlow(0f)
    val error = MutableStateFlow<String?>(null)

    private val main = Handler(Looper.getMainLooper())
    private var tts: TextToSpeech? = TextToSpeech(ctx, this)
    private var ttsReady = false
    private var recognizer: SpeechRecognizer? = null
    private val am = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private var focus: AudioFocusRequest? = null
    private var retries = 0
    private var cb: ((String) -> Unit)? = null
    private var lang = "en"
    private var doneCb: (() -> Unit)? = null

    companion object {
        fun locale(l: String) = when (l) { "bn" -> Locale("bn", "BD"); "hi" -> Locale("hi", "IN"); else -> Locale.US }
        fun sttTag(l: String) = when (l) { "bn" -> "bn-BD"; "hi" -> "hi-IN"; else -> "en-US" }
        fun looksFemale(name: String) = name.contains("female", true) || Regex("(-|#)(f|female)(\\b|-|_|\\d)", RegexOption.IGNORE_CASE).containsMatchIn(name)
        fun cleanForSpeech(s: String) = s.replace(Regex("```[\\s\\S]*?```"), " code omitted ").replace(Regex("[*#`_>]"), "").replace(Regex("\\s+"), " ").trim()
    }

    override fun onInit(status: Int) {
        ttsReady = status == TextToSpeech.SUCCESS
        if (!ttsReady) { error.value = "Text-to-speech engine failed to start"; return }
        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String?) {}
            override fun onDone(id: String?) { main.post { finishSpeak() } }
            @Deprecated("Deprecated in Java") override fun onError(id: String?) { main.post { finishSpeak() } }
        })
    }

    private fun requestFocus() {
        val r = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANT).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
            .setOnAudioFocusChangeListener { c -> if (c == AudioManager.AUDIOFOCUS_LOSS) main.post { stopSpeaking() } }.build()
        focus = r; am.requestAudioFocus(r)
    }
    private fun abandonFocus() { focus?.let { am.abandonAudioFocusRequest(it) }; focus = null }

    // ---------- TTS ----------
    fun speak(text: String, lang: String, rate: Float, pitch: Float, voiceName: String?, onDone: (() -> Unit)? = null) {
        val t = tts
        if (t == null || !ttsReady) { error.value = "Text-to-speech is not ready yet"; onDone?.invoke(); return }
        val clean = cleanForSpeech(text).take(minOf(3900, TextToSpeech.getMaxSpeechInputLength() - 1))
        if (clean.isBlank()) { onDone?.invoke(); return }
        val loc = locale(lang)
        val r = t.setLanguage(loc)
        if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED)
            error.value = "Voice data for ${loc.displayLanguage} is not installed. Android Settings → Text-to-speech → install voice data."
        if (!voiceName.isNullOrBlank()) t.voices?.firstOrNull { it.name == voiceName }?.let { t.voice = it }
        t.setSpeechRate(rate); t.setPitch(pitch)
        requestFocus(); doneCb = onDone; state.value = St.SPEAKING
        t.speak(clean, TextToSpeech.QUEUE_FLUSH, Bundle(), "maya_${System.nanoTime()}")
    }
    private fun finishSpeak() {
        if (state.value == St.SPEAKING) state.value = St.IDLE
        abandonFocus(); val d = doneCb; doneCb = null; d?.invoke()
    }
    /** Voice interruption: stops speech immediately and does NOT continue the conversation loop. */
    fun stopSpeaking() { tts?.stop(); doneCb = null; if (state.value == St.SPEAKING) state.value = St.IDLE; abandonFocus() }
    fun voices(l: String): List<Voice> = tts?.voices?.filter { it.locale.language == locale(l).language }?.sortedBy { it.name } ?: emptyList()

    // ---------- STT ----------
    fun listen(l: String, onFinal: (String) -> Unit) {
        if (!SpeechRecognizer.isRecognitionAvailable(ctx)) { error.value = "No speech recognition service on this phone (install/enable Google app)."; return }
        stopSpeaking(); cb = onFinal; lang = l; retries = 0; error.value = null; startRec()
    }
    private fun startRec() {
        recognizer?.destroy()
        val r = SpeechRecognizer.createSpeechRecognizer(ctx); recognizer = r
        r.setRecognitionListener(listener)
        val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, sttTag(lang))
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }
        requestFocus(); partial.value = ""; state.value = St.LISTENING; r.startListening(i)
    }
    fun cancelListening() { recognizer?.cancel(); cb = null; abandonFocus(); if (state.value == St.LISTENING) state.value = St.IDLE; level.value = 0f }

    private val listener = object : RecognitionListener {
        override fun onReadyForSpeech(p: Bundle?) {}
        override fun onBeginningOfSpeech() {}
        override fun onRmsChanged(rms: Float) { level.value = ((rms + 2f) / 12f).coerceIn(0f, 1f) }
        override fun onBufferReceived(b: ByteArray?) {}
        override fun onEndOfSpeech() { level.value = 0f }
        override fun onPartialResults(b: Bundle?) { partial.value = b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty() }
        override fun onEvent(t: Int, b: Bundle?) {}
        override fun onResults(b: Bundle?) {
            abandonFocus(); level.value = 0f
            val text = b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
            val c = cb; cb = null
            if (text.isBlank() || c == null) { state.value = St.IDLE; return }
            state.value = St.THINKING; c(text)
        }
        override fun onError(code: Int) {
            level.value = 0f
            when (code) {
                SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT, SpeechRecognizer.ERROR_SERVER -> {
                    if (retries < 3) { retries++; error.value = "Network problem, retrying ($retries/3)…"; main.postDelayed({ if (cb != null) startRec() }, 1500) }
                    else fail("Speech recognition needs internet. Check your connection and tap the mic again.")
                }
                SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> fail("I didn't hear anything. Tap the mic and speak.")
                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> fail("Microphone permission is needed.")
                SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> fail("Speech service is busy, try again.")
                else -> fail("Speech recognition error ($code).")
            }
        }
    }
    private fun fail(m: String) { error.value = m; cb = null; abandonFocus(); state.value = St.IDLE }

    fun shutdown() { recognizer?.destroy(); tts?.shutdown() }
}
