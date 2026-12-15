package com.mrluma.maya.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.navigation.NavController
import com.mrluma.maya.data.*
import com.mrluma.maya.service.*
import com.mrluma.maya.tools.runOcr
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
private fun rememberResumeTick(): Int {
    var tick by remember { mutableIntStateOf(0) }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val o = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) tick++ }
        owner.lifecycle.addObserver(o); onDispose { owner.lifecycle.removeObserver(o) }
    }
    return tick
}

fun notifAccessOn(ctx: Context) = NotificationManagerCompat.getEnabledListenerPackages(ctx).contains(ctx.packageName)
fun accessibilityOn(ctx: Context): Boolean = (Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: "").contains(ctx.packageName + "/")
fun startAssistant(ctx: Context): String? {
    if (!Settings.canDrawOverlays(ctx)) return "Allow \"Display over other apps\" first (Permissions page)."
    if (!hasPerm(ctx, Manifest.permission.RECORD_AUDIO)) return "Allow the microphone first (Permissions page)."
    ContextCompat.startForegroundService(ctx, Intent(ctx, FloatingService::class.java)); return null
}
fun stopAssistant(ctx: Context) { ctx.startService(Intent(ctx, FloatingService::class.java).setAction("STOP")) }

// ======================= PERMISSIONS =======================
private data class Perm(val name: String, val why: String, val granted: Boolean?, val note: String? = null, val enable: (() -> Unit)? = null)

@Composable
fun PermissionsScreen(nav: NavController, vm: MayaVM) {
    val p = LocalPal.current; val ctx = LocalContext.current; val tick = rememberResumeTick()
    var pending by remember { mutableStateOf<() -> Unit>({}) }
    val req = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { tickBump(ctx) }
    fun open(a: String, uri: String? = null) = ctx.startActivity(Intent(a).apply { if (uri != null) data = Uri.parse(uri) }.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    val pm = ctx.getSystemService(Context.POWER_SERVICE) as PowerManager
    val perms = listOf(
        Perm("Microphone", "Listen to your voice when you tap the mic.", hasPerm(ctx, Manifest.permission.RECORD_AUDIO)) { req.launch(Manifest.permission.RECORD_AUDIO) },
        Perm("Camera", "Camera Vision takes a photo only when you tap Capture.", hasPerm(ctx, Manifest.permission.CAMERA)) { req.launch(Manifest.permission.CAMERA) },
        Perm("Notifications", "Show reminders and the background assistant status.", Build.VERSION.SDK_INT < 33 || hasPerm(ctx, Manifest.permission.POST_NOTIFICATIONS)) { req.launch(Manifest.permission.POST_NOTIFICATIONS) },
        Perm("Notification access", "Read WhatsApp, Messenger and Telegram notification text to suggest replies.", notifAccessOn(ctx)) { open("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS") },
        Perm("Accessibility (phone control)", "Read visible button labels, scroll, go Home/Back. Never reads password fields.", accessibilityOn(ctx)) { open(Settings.ACTION_ACCESSIBILITY_SETTINGS) },
        Perm("Display over other apps", "Floating MAYA bubble and Edge Glow.", Settings.canDrawOverlays(ctx)) { open(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, "package:${ctx.packageName}") },
        Perm("Screen capture", "Asked by Android every single time you start a Screen Scan. Cannot be pre-granted.", null, "Per use"),
        Perm("Contacts", "Not needed. Saved People uses Android's contact picker.", null, "Not required"),
        Perm("Run commands in Termux", "Lets MAYA ask Termux to run a command, only after you approve it.", hasPerm(ctx, "com.termux.permission.RUN_COMMAND")) { req.launch("com.termux.permission.RUN_COMMAND") },
        Perm("Run in background (no battery limit)", "Optional: keeps the assistant alive longer.", pm.isIgnoringBatteryOptimizations(ctx.packageName)) { open(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS) }
    )
    Page(nav, "Permissions", "What MAYA is allowed to use", Icons.Filled.VerifiedUser, Color(0xFF2FA88A)) {
        key(tick) {
            perms.forEach { pr ->
                Column(Modifier.fillMaxWidth().glass(22.dp).padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(pr.name, color = p.text, fontSize = 16.sp, modifier = Modifier.weight(1f))
                        Text(when (pr.granted) { true -> "ALLOWED"; false -> "NEEDS ACCESS"; null -> pr.note ?: "" }, color = when (pr.granted) { true -> Green; false -> Gold; null -> p.sub }, fontSize = 12.sp, letterSpacing = 1.sp)
                    }
                    Body(pr.why)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (pr.granted == false && pr.enable != null) PBtn("Enable", { pr.enable.invoke() }, filled = true)
                        if (pr.granted != null) PBtn("Open Android Settings", { open(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:${ctx.packageName}") })
                    }
                }
            }
        }
        Body("MAYA asks for each permission only when you press Enable. It never records, captures the screen or sends messages silently.")
    }
}
private fun tickBump(ctx: Context) {}

// ======================= AUTOMATION =======================
@Composable
fun AutomationScreen(nav: NavController, vm: MayaVM) {
    val p = LocalPal.current; val ctx = LocalContext.current; val tick = rememberResumeTick()
    val prefs by vm.prefs.collectAsState(); val inc by vm.incoming.collectAsState()
    val master = prefs.gb("msg_master", true); val paused = prefs.g("msg_paused", "0") == "1"
    val nOn = notifAccessOn(ctx); val aOn = accessibilityOn(ctx); val sOn = FloatingService.running
    val ready = master && !paused && nOn
    fun row(l: String, v: String, ok: Boolean) = @Composable { Row(Modifier.fillMaxWidth()) { Text(l, color = p.sub, modifier = Modifier.weight(1f)); Text(v, color = if (ok) Green else Gold) } }
    Page(nav, "Automation", "Message capture and background status", Icons.Filled.Bolt, Color(0xFF3D7BFF)) {
        key(tick) {
            MCard {
                Text(if (ready) "● Message capture is ON" else if (paused) "● Paused" else "● Not ready", color = if (ready) Green else Gold, fontSize = 20.sp)
                row("Background assistant", if (sOn) "Running" else "Stopped", sOn)()
                row("Notification access", if (nOn) "Connected" else "Not allowed", nOn)()
                row("Accessibility", if (aOn) "Enabled" else "Off", aOn)()
                row("WhatsApp capture", if (prefs.gb("cap_com.whatsapp", true)) "On" else "Off", prefs.gb("cap_com.whatsapp", true))()
                row("Messenger capture", if (prefs.gb("cap_com.facebook.orca", true)) "On" else "Off", prefs.gb("cap_com.facebook.orca", true))()
                row("Captured messages waiting", inc.size.toString(), true)()
                Body("MAYA only captures notifications and prepares drafts. It never answers on its own: you review and press Send.")
            }
        }
        MCard("Master switch") {
            SwitchRow("Message capture (WhatsApp, WhatsApp Business, Messenger, Telegram)", master, { vm.setB("msg_master", it) }, "Off = MAYA stores nothing from notifications.")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PBtn("Pause", { vm.set("msg_paused", "1") }, color = Gold, enabled = !paused)
                PBtn("Resume", { vm.set("msg_paused", "0") }, color = Green, enabled = paused)
                PBtn("Stop all", { vm.setB("msg_master", false); vm.set("msg_paused", "0"); stopAssistant(ctx) }, color = Red)
            }
            Body("Stop all turns capture off and stops the background assistant.")
        }
        MCard("Phone control") {
            if (!aOn) PBtn("Enable Accessibility service", { ctx.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }, filled = true)
            else Body("Voice commands that work now: \"open <app>\", \"go home\", \"go back\", \"scroll down/up\", \"what buttons are on screen\".")
        }
        PBtn("Messages & drafts →", { nav.navigate("messages") })
    }
}

// ======================= SCREEN SCAN =======================
@Composable
fun ScanScreen(nav: NavController, vm: MayaVM) {
    val p = LocalPal.current; val ctx = LocalContext.current; val scope = rememberCoroutineScope()
    val bmp by vm.a.scanBitmap.collectAsState(); val busy by vm.a.scanBusy.collectAsState()
    var out by remember { mutableStateOf("") }; var work by remember { mutableStateOf(false) }
    var delaySec by remember { mutableIntStateOf(6) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        if (r.resultCode == Activity.RESULT_OK && r.data != null) {
            ContextCompat.startForegroundService(ctx, Intent(ctx, ScreenCaptureService::class.java).putExtra("code", r.resultCode).putExtra("data", r.data).putExtra("delay", delaySec * 1000L))
            (ctx as? Activity)?.moveTaskToBack(true)
        } else toast(ctx, "Screen capture was not allowed.")
    }
    DisposableEffect(Unit) { onDispose { vm.a.scanBitmap.value = null } }
    fun ai(q: String) {
        val b = bmp ?: return; work = true; out = ""
        scope.launch {
            val extra = MayaAccessibilityService.instance?.visibleButtons()?.takeIf { it.isNotEmpty() }?.joinToString(", ")?.let { "\nVisible clickable labels from Accessibility: $it" } ?: ""
            out = vm.a.assistant.oneShot("You are MAYA, explaining a phone screenshot. Answer in the user's language. Do not repeat passwords, OTPs, PINs or card numbers; if you see any, warn the user.", q + extra, b.toJpegB64()).getOrElse { "⚠ ${it.message}" }; work = false
        }
    }
    Page(nav, "Screen Scan", "Understand what is on your screen", Icons.Filled.Fullscreen, Color(0xFF2BA7A0)) {
        MCard("Scan") {
            Body("Android will ask your permission. After you allow, MAYA goes to the background, waits, takes ONE screenshot and stops. A notification and toast show while it runs.")
            MSlider(delaySec.toFloat(), { delaySec = it.toInt() }, 2f..15f) { "Wait $delaySec seconds so you can open the screen to scan" }
            PBtn(if (busy) "Scanning…" else "Start scan", { launcher.launch((ctx.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager).createScreenCaptureIntent()) }, filled = true, enabled = !busy)
            Text("⚠ Do not scan screens that show passwords, OTPs, PINs or bank details. Many banking apps block capture anyway.", color = Gold, fontSize = 13.sp)
        }
        bmp?.let { b ->
            Image(b.asImageBitmap(), null, Modifier.fillMaxWidth().heightIn(max = 420.dp).clip(RoundedCornerShape(18.dp)))
            MCard("Analyze") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { PBtn("Explain", { ai("Explain what this screen is and what it is for.") }, enabled = !work); PBtn("Find errors", { ai("Is there an error, warning or problem on this screen? Explain and how to fix it.") }, enabled = !work) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { PBtn("Next actions", { ai("List the buttons you can see and suggest the most useful next actions.") }, enabled = !work); PBtn("OCR text", { work = true; scope.launch { out = runOcr(b).ifBlank { "No Latin text found. Use Explain for Bengali/Hindi text." }; work = false } }, enabled = !work) }
                PBtn("Visible buttons (Accessibility)", { out = MayaAccessibilityService.instance?.visibleButtons()?.joinToString("\n• ", "• ") ?: "Enable the Accessibility service first." })
            }
        }
        if (work) LinearProgressIndicator(Modifier.fillMaxWidth(), color = p.accent)
        if (out.isNotBlank()) MCard("Result") { MarkdownText(out, p.text); Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { PBtn("Copy", { copyText(ctx, out) }); PBtn("Read aloud", { vm.speak(out) }) } }
        if (bmp != null) PBtn("Delete screenshot", { vm.a.scanBitmap.value = null; out = "" }, color = Red)
    }
}

// ======================= EDGE GLOW =======================
@Composable
fun GlowScreen(nav: NavController, vm: MayaVM) {
    val p = LocalPal.current; val ctx = LocalContext.current; val prefs by vm.prefs.collectAsState(); val tick = rememberResumeTick()
    val cols = listOf(Color.Transparent, Color(0xFF00E5FF), Color(0xFF3D6BFF), Color(0xFFB04CFF), Color(0xFFFF4FA3), Color(0xFFFF3030), Color(0xFFFF9500), Color(0xFF22FF6A), Color.White)
    val sel = prefs.gi("glow_color", 0)
    Page(nav, "Edge Glow", "Screen-edge light while MAYA listens", Icons.Filled.Star, Color(0xFFC9A04B)) {
        MCard {
            SwitchRow("Edge Glow: a light around the screen edge while MAYA's background assistant runs", prefs.gb("glow_on", false), {
                vm.setB("glow_on", it); if (it) startAssistant(ctx)?.let { m -> toast(ctx, m); vm.setB("glow_on", false) }
            })
            Text("The glow shows only while the background assistant is running. Switch it off here and it disappears at once.", color = Gold, fontSize = 13.sp)
            key(tick) { if (!Settings.canDrawOverlays(ctx)) PBtn("Allow display over other apps", { ctx.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${ctx.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }, filled = true) }
        }
        MCard("When should it glow?") {
            ChoiceRow("Always on", "Glows all the time while MAYA is on.", prefs.g("glow_mode", "always") == "always") { vm.set("glow_mode", "always") }
            ChoiceRow("Only while she speaks", "Fades in with her voice and fades away when she stops.", prefs.g("glow_mode", "always") == "speak") { vm.set("glow_mode", "speak") }
        }
        MCard("Colour") {
            cols.chunked(5).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { c -> val i = cols.indexOf(c)
                        Box(Modifier.size(52.dp).clip(CircleShape).background(if (i == 0) Brush.sweepGradient(listOf(Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red)) else Brush.linearGradient(listOf(c, c)))
                            .border(if (sel == i) 3.dp else 1.dp, if (sel == i) Color.White else p.border, CircleShape).clickable { vm.set("glow_color", i.toString()) })
                    }
                }
            }
            Body(if (sel == 0) "Rainbow (moves around the screen)" else "Solid colour")
        }
        MCard { MSlider(prefs.gf("glow_light", 0.8f), { vm.set("glow_light", it.toString()) }, 0.2f..1f) { "Light: ${(it * 100).toInt()}%" } }
    }
}

// ======================= FLOATING AVATAR =======================
@Composable
fun FloatingScreen(nav: NavController, vm: MayaVM) {
    val p = LocalPal.current; val ctx = LocalContext.current; val scope = rememberCoroutineScope(); val prefs by vm.prefs.collectAsState(); val tick = rememberResumeTick()
    val micReq = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    Page(nav, "Floating Avatar", "MAYA bubble over other apps", Icons.Filled.Layers, Color(0xFF7A6CF0)) {
        key(tick) {
            MCard("Background assistant") {
                val on = FloatingService.running
                Text(if (on) "● Running (see the notification)" else "● Stopped", color = if (on) Green else Gold)
                Body("Android needs a visible notification while MAYA runs in the background. Tap Stop in that notification, or the button below, to turn it off any time.")
                if (!Settings.canDrawOverlays(ctx)) PBtn("Allow display over other apps", { ctx.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${ctx.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }, filled = true)
                if (!hasPerm(ctx, Manifest.permission.RECORD_AUDIO)) PBtn("Allow microphone", { micReq.launch(Manifest.permission.RECORD_AUDIO) }, filled = true)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PBtn("Start", { startAssistant(ctx)?.let { toast(ctx, it) } }, filled = true, enabled = !on); PBtn("Stop assistant", { stopAssistant(ctx) }, color = Red, enabled = on)
                }
                Body("Listening starts only when you tap Speak in the mini panel. MAYA never listens in the background by itself.")
            }
        }
        MCard("Floating bubble") {
            SwitchRow("Show a small MAYA bubble over other apps", prefs.gb("float_on", false), { vm.setB("float_on", it); if (it) startAssistant(ctx)?.let { m -> toast(ctx, m); vm.setB("float_on", false) } })
            Body("Drag to move. Tap to open the mini assistant (Speak, Stop, Open app, Hide, Quit).")
            MSlider(prefs.gf("float_size", 1f), { vm.set("float_size", it.toString()) }, 0.6f..1.8f) { "Size: ${(it * 100).toInt()}%" }
            MSlider(prefs.gf("float_x", 0.92f), { vm.set("float_x", it.toString()) }, 0f..1f) { "Left / right: ${(it * 100).toInt()}%" }
            MSlider(prefs.gf("float_y", 0.3f), { vm.set("float_y", it.toString()) }, 0f..1f) { "Up / down: ${(it * 100).toInt()}% from the top" }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PBtn("Reset position", { vm.set("float_size", "1"); vm.set("float_x", "0.92"); vm.set("float_y", "0.3") })
                PBtn("Test (6 s)", { startAssistant(ctx)?.let { toast(ctx, it) } ?: scope.launch { val was = prefs.gb("float_on", false); vm.setB("float_on", true); delay(6000); vm.setB("float_on", was) } })
            }
        }
    }
}
