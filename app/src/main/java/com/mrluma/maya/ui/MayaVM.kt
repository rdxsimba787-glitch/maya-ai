package com.mrluma.maya.ui

import android.app.Application
import androidx.datastore.preferences.core.emptyPreferences
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.mrluma.maya.MayaApp
import com.mrluma.maya.data.*
import com.mrluma.maya.tools.Reminders
import com.mrluma.maya.voice.VoiceManager
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class MayaVM(application: Application) : AndroidViewModel(application) {
    val a = application as MayaApp
    val dao = a.db.dao()
    val voice = a.voice
    val prefs = a.settings.flow.stateIn(viewModelScope, SharingStarted.Eagerly, emptyPreferences())

    private fun <T> Flow<List<T>>.st() = stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val chats = dao.chats().st()
    val memories = dao.memories().st()
    val people = dao.people().st()
    val reminders = dao.reminders().st()
    val expenses = dao.expenses().st()
    val incoming = dao.incoming().st()
    val projects = dao.projects().st()
    val voiceMsgs = flow { emit(a.assistant.voiceChatId()) }.flatMapLatest { dao.msgs(it) }.st()

    val weather = MutableStateFlow<WeatherInfo?>(null)
    val weatherErr = MutableStateFlow<String?>(null)
    val lastReply = MutableStateFlow("")
    val toast = MutableStateFlow<String?>(null)

    fun set(k: String, v: String) { viewModelScope.launch { a.settings.put(k, v) } }
    fun setB(k: String, v: Boolean) = set(k, if (v) "1" else "0")

    // ----- weather -----
    fun refreshWeather() {
        val city = prefs.value.g("city", "")
        if (city.isBlank()) return
        viewModelScope.launch {
            WeatherClient.fetch(a.ai, city).onSuccess { weather.value = it; weatherErr.value = null }.onFailure { weatherErr.value = it.message }
        }
    }

    // ----- voice loop (listen → AI → speak → optionally listen again) -----
    fun toggleMic() {
        when (voice.state.value) {
            VoiceManager.St.SPEAKING -> voice.stopSpeaking()          // voice interruption
            VoiceManager.St.LISTENING -> voice.cancelListening()
            VoiceManager.St.THINKING -> {}
            else -> startVoiceTurn()
        }
    }
    fun startVoiceTurn() {
        val lang = prefs.value.g("lang", "bn")
        voice.listen(lang) { text ->
            viewModelScope.launch {
                val reply = a.assistant.respond(a.assistant.voiceChatId(), text, voice = true)
                lastReply.value = reply
                if (reply.startsWith("⚠")) { voice.state.value = VoiceManager.St.IDLE; voice.error.value = reply; return@launch }
                speak(reply) { if (prefs.value.gb("continuous", false)) startVoiceTurn() }
            }
        }
    }
    fun speak(text: String, done: (() -> Unit)? = null) {
        val p = prefs.value
        voice.speak(text, p.g("lang", "bn"), p.gf("speed", 1f), p.gf("pitch", 1.1f), p.g("voice_name", ""), done)
    }

    // ----- chat -----
    suspend fun newChat(): Long = dao.insertChat(Chat(title = "New chat"))
    fun send(chatId: Long, text: String, image: String? = null, onDone: (String) -> Unit = {}) {
        viewModelScope.launch { val r = a.assistant.respond(chatId, text, imageB64 = image); onDone(r) }
    }

    // ----- reminders -----
    fun addReminder(r: Reminder) { viewModelScope.launch { val id = dao.addReminder(r); Reminders.schedule(a, r.copy(id = id)) } }
    fun saveReminder(r: Reminder) { viewModelScope.launch { dao.updateReminder(r); if (r.enabled) Reminders.schedule(a, r) else Reminders.cancel(a, r.id) } }
    fun deleteReminder(r: Reminder) { viewModelScope.launch { Reminders.cancel(a, r.id); dao.deleteReminder(r) } }

    override fun onCleared() { super.onCleared() }
}
