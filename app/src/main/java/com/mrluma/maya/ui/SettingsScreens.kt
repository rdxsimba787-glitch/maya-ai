package com.mrluma.maya.ui

import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.mrluma.maya.data.*
import com.mrluma.maya.service.MayaNotificationListener
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun ProfileScreen(nav: NavController, vm: MayaVM) {
    val p = LocalPal.current; val ctx = LocalContext.current; val prefs by vm.prefs.collectAsState()
    var owner by remember(prefs) { mutableStateOf(prefs.g("owner", "Sohan")) }
    var ai by remember(prefs) { mutableStateOf(prefs.g("ai_name", "MAYA")) }
    var title by remember(prefs) { mutableStateOf(prefs.g("dash_title", "MAYA")) }
    val ts = prefs.g("profile_ts", "0")
    val photo = remember(ts) { File(ctx.filesDir, "profile.jpg").takeIf { it.exists() }?.let { BitmapFactory.decodeFile(it.path) }?.asImageBitmap() }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { u -> if (u != null && copyUriTo(ctx, u, "profile.jpg")) vm.set("profile_ts", System.currentTimeMillis().toString()) }
    Page(nav, "Profile", "Your name and how MAYA calls things", Icons.Filled.Person, Color(0xFF3FA9D6)) {
        MCard("Profile photo") {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.size(84.dp).clip(CircleShape).border(3.dp, p.accent, CircleShape), contentAlignment = Alignment.Center) {
                    if (photo != null) Image(photo, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) else Icon(Icons.Filled.Person, null, tint = p.sub, modifier = Modifier.size(40.dp))
                }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PBtn("Choose from gallery", { pick.launch("image/*") })
                    PBtn("Remove", { File(ctx.filesDir, "profile.jpg").delete(); vm.set("profile_ts", System.currentTimeMillis().toString()) }, color = Red)
                }
            }
            Body("Shown in the menu header. It stays on this phone only.")
        }
        MCard("Names") {
            MField(owner, { owner = it }, "Your name (owner)"); MField(ai, { ai = it }, "AI assistant name"); MField(title, { title = it }, "Dashboard title")
            PBtn("Save", { vm.set("owner", owner.trim().ifBlank { "Sohan" }); vm.set("ai_name", ai.trim().ifBlank { "MAYA" }); vm.set("dash_title", title.trim().ifBlank { "MAYA" }); toast(ctx, "Saved") }, filled = true)
        }
        MCard("Developer") {
            MField("Sohan", {}, "Developer (locked) 🔒"); MField("Mr Luma", {}, "Company (locked) 🔒")
            Body("The developer and company names are part of the app and cannot be edited.")
        }
        PBtn("Saved People →", { nav.navigate("people") })
    }
}

@Composable
fun AiModelScreen(nav: NavController, vm: MayaVM) {
    val p = LocalPal.current; val scope = rememberCoroutineScope(); val prefs by vm.prefs.collectAsState()
    val provider = prefs.g("provider", "gemini")
    var free by remember { mutableStateOf<List<String>>(emptyList()) }; var info by remember { mutableStateOf("") }; var busy by remember { mutableStateOf(false) }
    val defModel = when (provider) { "gemini" -> "gemini-2.0-flash"; "openrouter" -> "meta-llama/llama-3.3-70b-instruct:free"; else -> "" }
    var model by remember(provider, prefs) { mutableStateOf(prefs.g("model_$provider", defModel)) }
    val hasKey = vm.a.secure.get(provider).isNotEmpty()
    Page(nav, "AI Model", "Choose which AI answers", Icons.Filled.AutoAwesome, Color(0xFF9B6BFF)) {
        MCard("Provider") {
            listOf("gemini" to "Google Gemini", "openrouter" to "OpenRouter", "custom" to "Custom (OpenAI-compatible)").forEach { (k, n) ->
                ChoiceRow(n, if (vm.a.secure.get(k).isEmpty()) "No key yet" else "Key saved", provider == k) { vm.set("provider", k) }
            }
            if (!hasKey) { Text("⚠ No API key for this provider.", color = Gold); PBtn("Add API key", { nav.navigate("apikey") }) }
        }
        MCard("Model") {
            MField(model, { model = it }, "Model name")
            if (provider == "gemini") Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { listOf("gemini-2.0-flash", "gemini-2.5-flash", "gemini-1.5-flash").forEach { PBtn(it.removePrefix("gemini-"), { model = it }) } }
            if (provider == "openrouter") {
                PBtn("Load free models", { busy = true; scope.launch { vm.a.ai.freeOpenRouterModels().onSuccess { free = it; info = "${it.size} free models loaded" }.onFailure { info = "⚠ ${it.message}" }; busy = false } }, enabled = !busy)
                free.take(30).forEach { id -> ChoiceRow(id, selected = model == id) { model = id } }
            }
            PBtn("Save model", { vm.set("model_$provider", model.trim()); info = "Saved" }, filled = true)
            Body("Camera Vision and Screen Scan need a vision-capable model (Gemini flash models are).")
        }
        MCard("Connection test") {
            PBtn(if (busy) "Testing…" else "Test connection", {
                busy = true; info = ""
                scope.launch { vm.set("model_$provider", model.trim()); kotlinx.coroutines.delay(300)
                    vm.a.assistant.oneShot("Reply with the single word OK.", "ping").onSuccess { info = "✅ Connected. Model replied: ${it.take(40)}" }.onFailure { info = "❌ ${it.message}" }; busy = false }
            }, enabled = !busy && hasKey, filled = true)
            if (info.isNotBlank()) Text(info, color = if (info.startsWith("✅") || info.startsWith("Saved") || info.contains("loaded")) Green else Gold, fontSize = 14.sp)
        }
        MCard("Usage on this phone") {
            Body("Requests: ${prefs.gi("usage_requests", 0)}   ·   Characters sent+received: ${prefs.gi("usage_chars", 0)}")
            Body("This is a local counter. Your real quota is shown in your provider's dashboard.")
            PBtn("Reset counter", { vm.set("usage_requests", "0"); vm.set("usage_chars", "0") })
        }
    }
}

@Composable
fun ApiKeyScreen(nav: NavController, vm: MayaVM) {
    val ctx = LocalContext.current; val prefs by vm.prefs.collectAsState()
    var tick by remember { mutableIntStateOf(0) }
    Page(nav, "API Key", "Your keys, stored encrypted on this phone", Icons.Filled.VpnKey, Color(0xFFC98A4B)) {
        key(tick) {
            KeyCard(vm, "gemini", "Gemini API key", "https://aistudio.google.com/apikey") { tick++ }
            KeyCard(vm, "openrouter", "OpenRouter API key", "https://openrouter.ai/keys") { tick++ }
            KeyCard(vm, "custom", "Custom provider key", null, base = true) { tick++ }
        }
        Body("Keys are never part of the APK. They are saved with AES-256 encryption (Android Keystore) and are sent only to the provider you choose. For a public product, put keys on your own server instead.")
    }
}

@Composable
private fun KeyCard(vm: MayaVM, name: String, label: String, url: String?, base: Boolean = false, changed: () -> Unit) {
    val ctx = LocalContext.current; val prefs by vm.prefs.collectAsState()
    var v by remember { mutableStateOf("") }; var show by remember { mutableStateOf(false) }; var b by remember { mutableStateOf(prefs.g("base_custom", "")) }
    MCard(label) {
        val saved = vm.a.secure.mask(name)
        Body(if (saved.isEmpty()) "No key saved" else "Saved: $saved")
        MField(v, { v = it }, "Paste new key", password = !show)
        if (base) MField(b, { b = it }, "Base URL, e.g. https://api.groq.com/openai/v1")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PBtn(if (show) "Hide" else "Show", { show = !show })
            PBtn("Save", { if (v.isNotBlank()) vm.a.secure.put(name, v); if (base) vm.set("base_custom", b.trim()); v = ""; toast(ctx, "Saved"); changed() }, filled = true)
            if (saved.isNotEmpty()) PBtn("Clear", { vm.a.secure.clear(name); changed() }, color = Red)
        }
        if (url != null) PBtn("Get free key", { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) })
    }
}

@Composable
fun VoiceEngineScreen(nav: NavController, vm: MayaVM) {
    val prefs by vm.prefs.collectAsState()
    Page(nav, "Voice Engine", "How MAYA speaks", Icons.Filled.RecordVoiceOver, Color(0xFF3D8BFF)) {
        MCard("Engine") {
            ChoiceRow("Android Text-to-Speech", "Works on every phone. Uses the voices installed on it.", true) {}
            ChoiceRow("Gemini Live (real-time voice)", "Not implemented in this version. It needs a streaming WebSocket integration.", false, enabled = false) {}
            ChoiceRow("Other voice providers", "Not implemented in this version.", false, enabled = false) {}
        }
        MCard("Speed and pitch") {
            MSlider(prefs.gf("speed", 1f), { vm.set("speed", it.toString()) }, 0.5f..2f) { "Speaking speed: ${"%.2f".format(it)}x" }
            MSlider(prefs.gf("pitch", 1.1f), { vm.set("pitch", it.toString()) }, 0.5f..2f) { "Pitch: ${"%.2f".format(it)}" }
            PBtn("Preview", { vm.speak(when (prefs.g("lang", "bn")) { "bn" -> "হ্যালো, আমি মায়া। আমি আপনাকে সাহায্য করতে প্রস্তুত।"; "hi" -> "नमस्ते, मैं माया हूँ।"; else -> "Hello, I am Maya. How can I help you?" }) }, filled = true)
            Body("A slightly higher pitch gives a softer, more feminine tone on most voices.")
        }
    }
}

@Composable
fun VoicePackScreen(nav: NavController, vm: MayaVM) {
    val prefs by vm.prefs.collectAsState(); val lang = prefs.g("lang", "bn"); val cur = prefs.g("voice_name", "")
    val voices = remember(lang) { vm.voice.voices(lang) }
    Page(nav, "Voice Pack", "Pick a voice for the selected language", Icons.Filled.GraphicEq, Color(0xFF8B5CF6)) {
        MCard("Voices (${lang.uppercase()})") {
            ChoiceRow("Automatic (system default)", null, cur.isEmpty()) { vm.set("voice_name", "") }
            if (voices.isEmpty()) Body("No voices found for this language. Install voice data in Android Settings → System → Languages → Text-to-speech output.")
            voices.forEach { v ->
                ChoiceRow(v.name, (if (com.mrluma.maya.voice.VoiceManager.looksFemale(v.name)) "Looks female · " else "") + (if (v.isNetworkConnectionRequired) "needs internet" else "offline"), cur == v.name) {
                    vm.set("voice_name", v.name); vm.voice.speak("Hello, this is how I sound.", lang, prefs.gf("speed", 1f), prefs.gf("pitch", 1.1f), v.name)
                }
            }
            Body("Android does not report voice gender reliably. \"Looks female\" is a guess from the voice name. Tap a voice to hear it.")
        }
    }
}

@Composable
fun LanguageScreen(nav: NavController, vm: MayaVM) {
    val prefs by vm.prefs.collectAsState(); val lang = prefs.g("lang", "bn")
    Page(nav, "Language", "Speech recognition and voice language", Icons.Filled.Language, Color(0xFF5A6CF0)) {
        MCard("Language") {
            listOf("bn" to "বাংলা (Bengali)", "en" to "English", "hi" to "हिन्दी (Hindi)").forEach { (k, n) -> ChoiceRow(n, selected = lang == k) { vm.set("lang", k); vm.set("voice_name", "") } }
            PBtn("Hear a sample", { vm.speak(when (lang) { "bn" -> "আমি বাংলায় কথা বলছি।"; "hi" -> "मैं हिंदी में बोल रही हूँ।"; else -> "I am speaking English." }) })
            Body("This language is used for listening and speaking. You can still type in any language in Chat.")
        }
    }
}

@Composable
fun ThemesScreen(nav: NavController, vm: MayaVM) {
    val p = LocalPal.current; val prefs by vm.prefs.collectAsState(); val cur = prefs.g("theme", Pals[0].name)
    Page(nav, "Themes", "Pick the colours of the app", Icons.Filled.Palette, Color(0xFFD35FA8)) {
        Pals.forEach { t ->
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(t.bg).border(if (cur == t.name) 3.dp else 1.dp, if (cur == t.name) t.accent else t.border, RoundedCornerShape(26.dp)).clickable { vm.set("theme", t.name) }.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.size(70.dp).clip(RoundedCornerShape(16.dp)).background(t.card2).padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Box(Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(50)).background(Brush.horizontalGradient(listOf(t.accent, t.accent2))))
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) { listOf(t.accent, t.accent2, t.accent3).forEach { Box(Modifier.size(14.dp).clip(CircleShape).background(it)) } }
                }
                Spacer(Modifier.width(16.dp))
                Column { Text(t.name, color = Color.White, fontSize = 20.sp); Text(t.desc, color = t.sub, fontSize = 13.sp); Text(if (cur == t.name) "✓ In use" else "Tap to use", color = t.accent, fontSize = 13.sp) }
            }
        }
    }
}

@Composable
fun PrefsScreen(nav: NavController, vm: MayaVM) {
    val prefs by vm.prefs.collectAsState()
    Page(nav, "Preferences", "Behaviour of the assistant", Icons.Filled.Tune, Color(0xFF5B7BD8)) {
        MCard {
            SwitchRow("Speak answers aloud", prefs.gb("auto_speak", true), { vm.setB("auto_speak", it) })
            SwitchRow("Continuous conversation", prefs.gb("continuous", false), { vm.setB("continuous", it) }, "Listen again after every answer")
            SwitchRow("Use saved memory", prefs.gb("memory_on", true), { vm.setB("memory_on", it) })
        }
        PBtn("Manage memory →", { nav.navigate("memory") })
    }
}

@Composable
fun SmartScreen(nav: NavController, vm: MayaVM) {
    val prefs by vm.prefs.collectAsState()
    Page(nav, "Smart Features", "Message announcements", Icons.Filled.AutoAwesome, Color(0xFF8E5CE0)) {
        MCard("💬 WhatsApp, Telegram, Messenger") {
            Body("When a new message arrives MAYA can say who sent it. Needs Notification Access (Permissions page). Nothing is ever sent by MAYA.")
            SwitchRow("Announce new messages", prefs.gb("announce", false), { vm.setB("announce", it) })
            SwitchRow("Also read the message text aloud", prefs.gb("announce_text", false), { vm.setB("announce_text", it) }, "Others nearby may hear it")
            MayaNotificationListener.WATCHED.forEach { (pkg, n) -> SwitchRow("Capture $n", prefs.gb("cap_$pkg", true), { vm.setB("cap_$pkg", it) }) }
        }
        Body("Announcements are spoken by Android TTS while MAYA's process is alive (start the background assistant on the Floating Avatar page to keep it running).")
    }
}

@Composable
fun AboutScreen(nav: NavController, vm: MayaVM) {
    Page(nav, "About MAYA AI", "Version 1.0.0", Icons.Filled.Info, Color(0xFF6C86C8)) {
        MCard("MAYA AI") { Body("App: MAYA AI\nAssistant: MAYA\nOwner: Sohan\nDeveloper: Sohan\nCompany: Mr Luma\nPackage: com.mrluma.maya\nVersion: 1.0.0 (1)") }
        MCard("Honest status") {
            Body("This source was written without access to the Android SDK, so it has NOT been compiled or run by its author. Every feature is marked untested until you build it and try it on your phone. See docs/TROUBLESHOOTING.md.")
            Body("Not implemented: Gemini Live streaming voice, on-device Bengali/Hindi OCR (use the AI vision action instead), automatic replies.")
        }
        PBtn("Project history →", { nav.navigate("history") })
    }
}
