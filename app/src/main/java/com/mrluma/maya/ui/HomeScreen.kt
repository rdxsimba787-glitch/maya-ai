package com.mrluma.maya.ui

import android.Manifest
import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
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
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.navigation.NavController
import com.mrluma.maya.data.g
import com.mrluma.maya.voice.VoiceManager
import kotlinx.coroutines.delay
import java.io.File
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/** Original MAYA avatar scene (drawn in code, no third-party art). style 0/1/2 = colour worlds. */
@Composable
fun AvatarScene(style: Int, speaking: Boolean, level: Float, modifier: Modifier) {
    val t = rememberInfiniteTransition(label = "av")
    val ph by t.animateFloat(0f, 1f, infiniteRepeatable(tween(8000, easing = LinearEasing)), label = "ph")
    val bob by t.animateFloat(0f, 1f, infiniteRepeatable(tween(3200, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "bob")
    val sky = when (style) {
        1 -> listOf(Color(0xFF020B2E), Color(0xFF0A3CC0), Color(0xFF14C8FF))
        2 -> listOf(Color(0xFF3A1A6E), Color(0xFFB06CF0), Color(0xFFFFB3E6))
        else -> listOf(Color(0xFF1A0B4D), Color(0xFF4B2BC4), Color(0xFF9A6BFF))
    }
    val dress = when (style) { 1 -> Color(0xFF1E5BFF); 2 -> Color(0xFFFF7CC8); else -> Color(0xFF7B3FF2) }
    Canvas(modifier) {
        val w = size.width; val h = size.height
        drawRect(Brush.verticalGradient(sky))
        drawCircle(Color.White.copy(0.14f), w * 0.17f, Offset(w * 0.8f, h * 0.15f))
        drawCircle(Color.White.copy(0.92f), w * 0.09f, Offset(w * 0.8f, h * 0.15f))
        for (i in 0 until 44) {
            val x = ((i * 97) % 100) / 100f * w; val y = ((i * 53) % 62) / 100f * h
            drawCircle(Color.White.copy(0.25f + 0.6f * abs(sin(ph * 2 * PI.toFloat() * 2 + i))), 1.5f + (i % 3), Offset(x, y))
        }
        drawOval(sky[2].copy(0.45f), Offset(w * 0.05f, h * 0.8f), Size(w * 0.9f, h * 0.1f))
        for (i in 0 until 18) {
            val x = ((i * 61) % 100) / 100f * w; val y = h * (1f - ((ph + i / 18f) % 1f))
            drawCircle(Color.White.copy(0.45f), 3f + (i % 4), Offset(x, y))
        }
        val s = minOf(w, h * 0.74f / 1.62f); val cx = w / 2; val top = h * 0.12f + bob * 8f
        drawCircle(Brush.radialGradient(listOf(sky[2].copy(0.45f), Color.Transparent), Offset(cx, top + 0.6f * s), 0.8f * s), 0.8f * s, Offset(cx, top + 0.6f * s))
        drawAvatar(cx, top, s, speaking, level, ph, dress, sky[2])
    }
}

private fun DrawScope.drawAvatar(cx: Float, top: Float, s: Float, speaking: Boolean, level: Float, ph: Float, dress: Color, accent: Color) {
    val hair = Color(0xFF2A1238); val skin = Color(0xFFFFE0D2)
    // long hair behind
    drawOval(hair, Offset(cx - 0.19f * s, top + 0.08f * s), Size(0.38f * s, 0.5f * s))
    drawRoundRect(hair, Offset(cx - 0.21f * s, top + 0.3f * s), Size(0.11f * s, 0.55f * s), CornerRadius(0.05f * s))
    drawRoundRect(hair, Offset(cx + 0.10f * s, top + 0.3f * s), Size(0.11f * s, 0.55f * s), CornerRadius(0.05f * s))
    // neck + dress + arms
    drawRect(skin, Offset(cx - 0.03f * s, top + 0.40f * s), Size(0.06f * s, 0.1f * s))
    val body = Path().apply {
        moveTo(cx - 0.15f * s, top + 0.48f * s); lineTo(cx + 0.15f * s, top + 0.48f * s); lineTo(cx + 0.1f * s, top + 0.78f * s)
        quadraticBezierTo(cx + 0.32f * s, top + 1.1f * s, cx + 0.3f * s, top + 1.5f * s); lineTo(cx - 0.3f * s, top + 1.5f * s)
        quadraticBezierTo(cx - 0.32f * s, top + 1.1f * s, cx - 0.1f * s, top + 0.78f * s); close()
    }
    drawPath(body, Brush.verticalGradient(listOf(dress, dress.copy(0.55f)), top + 0.48f * s, top + 1.5f * s))
    drawPath(body, accent, style = Stroke(3f))
    drawRoundRect(dress, Offset(cx - 0.21f * s, top + 0.48f * s), Size(0.065f * s, 0.34f * s), CornerRadius(0.03f * s))
    drawRoundRect(dress, Offset(cx + 0.145f * s, top + 0.48f * s), Size(0.065f * s, 0.34f * s), CornerRadius(0.03f * s))
    drawCircle(skin, 0.032f * s, Offset(cx - 0.18f * s, top + 0.85f * s)); drawCircle(skin, 0.032f * s, Offset(cx + 0.18f * s, top + 0.85f * s))
    drawRect(skin, Offset(cx - 0.09f * s, top + 1.5f * s), Size(0.035f * s, 0.08f * s)); drawRect(skin, Offset(cx + 0.055f * s, top + 1.5f * s), Size(0.035f * s, 0.08f * s))
    drawOval(Color.White, Offset(cx - 0.13f * s, top + 1.57f * s), Size(0.1f * s, 0.04f * s)); drawOval(Color.White, Offset(cx + 0.03f * s, top + 1.57f * s), Size(0.1f * s, 0.04f * s))
    // head
    drawOval(skin, Offset(cx - 0.12f * s, top + 0.14f * s), Size(0.24f * s, 0.3f * s))
    val fringe = Path().apply {
        moveTo(cx - 0.135f * s, top + 0.3f * s); cubicTo(cx - 0.14f * s, top + 0.06f * s, cx + 0.14f * s, top + 0.06f * s, cx + 0.135f * s, top + 0.3f * s)
        quadraticBezierTo(cx + 0.08f * s, top + 0.2f * s, cx + 0.02f * s, top + 0.25f * s); quadraticBezierTo(cx - 0.05f * s, top + 0.17f * s, cx - 0.135f * s, top + 0.3f * s); close()
    }
    drawPath(fringe, hair)
    // butterfly clip
    drawOval(accent, Offset(cx + 0.07f * s, top + 0.09f * s), Size(0.05f * s, 0.035f * s)); drawOval(accent.copy(0.8f), Offset(cx + 0.105f * s, top + 0.075f * s), Size(0.05f * s, 0.035f * s))
    // eyes (blink every few seconds)
    val blink = if ((ph * 5f) % 1f > 0.93f) 0.12f else 1f
    for (dx in listOf(-0.055f, 0.055f)) {
        val eh = 0.032f * s * blink; val ex = cx + dx * s; val ey = top + 0.315f * s
        drawOval(Color.White, Offset(ex - 0.026f * s, ey - eh), Size(0.052f * s, 2 * eh))
        drawOval(Color(0xFF6A3BD0), Offset(ex - 0.018f * s, ey - eh * 0.9f), Size(0.036f * s, 1.8f * eh))
        if (blink > 0.5f) drawCircle(Color.White, 0.006f * s, Offset(ex - 0.006f * s, ey - eh * 0.4f))
    }
    drawCircle(Color(0xFFFF8FB0).copy(0.35f), 0.022f * s, Offset(cx - 0.08f * s, top + 0.37f * s)); drawCircle(Color(0xFFFF8FB0).copy(0.35f), 0.022f * s, Offset(cx + 0.08f * s, top + 0.37f * s))
    // mouth moves when speaking
    if (speaking) {
        val open = 0.006f * s + (0.012f * s + level * 0.03f * s) * abs(sin(ph * 90f))
        drawOval(Color(0xFFB03060), Offset(cx - 0.022f * s, top + 0.385f * s), Size(0.044f * s, open * 2))
    } else drawArc(Color(0xFFD05070), 20f, 140f, false, Offset(cx - 0.027f * s, top + 0.37f * s), Size(0.054f * s, 0.03f * s), style = Stroke(3f))
}

@Composable
fun Waveform(level: Float, active: Boolean, color: Color, modifier: Modifier = Modifier, bars: Int = 28) {
    val t = rememberInfiniteTransition(label = "w")
    val ph by t.animateFloat(0f, 12.566f, infiniteRepeatable(tween(1800, easing = LinearEasing)), label = "p")
    Canvas(modifier) {
        val bw = size.width / (bars * 1.6f); val gap = bw * 0.6f
        for (i in 0 until bars) {
            val env = sin(PI * i / (bars - 1)).toFloat()
            val amp = if (active) (0.25f + 0.75f * level) * abs(sin(ph + i * 0.5f)) else 0.08f + 0.05f * abs(sin(ph + i * 0.3f))
            val hh = size.height * (0.12f + 0.88f * amp * env).coerceAtMost(1f)
            drawRoundRect(color, Offset(i * (bw + gap), (size.height - hh) / 2), Size(bw, hh), CornerRadius(bw / 2))
        }
    }
}

@Composable
fun MayaLogo(small: Boolean = false) {
    val p = LocalPal.current
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Canvas(Modifier.size(if (small) 28.dp else 44.dp, if (small) 36.dp else 56.dp)) {
                val hs = listOf(0.35f, 0.65f, 1f, 0.65f, 0.35f); val bw = size.width / 8f
                hs.forEachIndexed { i, f -> drawRoundRect(Brush.verticalGradient(listOf(p.accent, p.accent2)), Offset(i * bw * 1.6f, size.height * (1 - f) / 2), Size(bw, size.height * f), CornerRadius(bw / 2)) }
            }
            Spacer(Modifier.width(10.dp))
            Text("MAYA", color = Color.White, fontSize = if (small) 26.sp else 44.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
        }
        Text("Your Voice, My World", color = Color.White.copy(0.75f), fontSize = if (small) 13.sp else 20.sp, fontStyle = FontStyle.Italic, fontFamily = FontFamily.Cursive)
    }
}

@Composable
fun HomeScreen(nav: NavController, vm: MayaVM) {
    val p = LocalPal.current; val ctx = LocalContext.current
    val prefs by vm.prefs.collectAsState()
    val st by vm.voice.state.collectAsState(); val level by vm.voice.level.collectAsState()
    val partial by vm.voice.partial.collectAsState(); val err by vm.voice.error.collectAsState()
    val reply by vm.lastReply.collectAsState(); val weather by vm.weather.collectAsState(); val wErr by vm.weatherErr.collectAsState()
    var chooser by remember { mutableStateOf(false) }; var cityDialog by remember { mutableStateOf(false) }

    val style = prefs.g("avatar_style", "0"); val ts = prefs.g("avatar_ts", "0")
    val custom = remember(ts, style) { if (style == "custom") File(ctx.filesDir, "avatar.jpg").takeIf { it.exists() }?.let { BitmapFactory.decodeFile(it.path) }?.asImageBitmap() else null }
    val speaking = st == VoiceManager.St.SPEAKING
    val micLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> if (ok) vm.startVoiceTurn() else toast(ctx, "Microphone permission is needed to talk to MAYA.") }
    val onMic = { if (st == VoiceManager.St.IDLE && !hasPerm(ctx, Manifest.permission.RECORD_AUDIO)) micLauncher.launch(Manifest.permission.RECORD_AUDIO) else vm.toggleMic() }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri -> if (uri != null && copyUriTo(ctx, uri, "avatar.jpg")) { vm.set("avatar_style", "custom"); vm.set("avatar_ts", System.currentTimeMillis().toString()); chooser = false } }

    LaunchedEffect(prefs.g("city", "")) { vm.refreshWeather() }
    LaunchedEffect(err) { if (err != null) { delay(6000); vm.voice.error.value = null } }
    val now by produceState(Date()) { while (true) { value = Date(); delay(15_000) } }

    Box(Modifier.fillMaxSize().background(p.bg)) {
        if (custom != null) Image(custom, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else AvatarScene(style.toIntOrNull() ?: 0, speaking, level, Modifier.fillMaxSize())
        Box(Modifier.fillMaxWidth().height(200.dp).background(Brush.verticalGradient(listOf(Color(0xCC050818), Color.Transparent))))
        Box(Modifier.fillMaxWidth().height(330.dp).align(Alignment.BottomCenter).background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xEE050818)))))

        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                IconBtn(Icons.Filled.Menu, { nav.navigate("menu") }, 52.dp, round = true)
                MayaLogo()
                IconBtn(Icons.Filled.SwapHoriz, { chooser = true }, 52.dp, round = true)
            }
            Spacer(Modifier.weight(1f))
            if (reply.isNotBlank() && st != VoiceManager.St.LISTENING)
                Text(reply, color = Color.White, fontSize = 15.sp, maxLines = 4, overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color(0x99140A33)).border(1.dp, p.border, RoundedCornerShape(20.dp)).padding(12.dp))
            if (err != null) Text(err!!, color = Gold, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(30.dp)).background(Color(0x99231A66)).border(1.dp, p.accent.copy(0.5f), RoundedCornerShape(30.dp)).clickable { cityDialog = true }.padding(horizontal = 22.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Weather", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                    Text(weather?.let { "${it.city}: ${"%.0f".format(it.tempC)}°C, ${it.text}" } ?: wErr ?: "Tap to choose a city", color = Color.White.copy(0.75f), fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(SimpleDateFormat("HH:mm", Locale.getDefault()).format(now), color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.SemiBold)
                    Text(SimpleDateFormat("EEE, MMM d", Locale.getDefault()).format(now), color = Color.White.copy(0.75f), fontSize = 14.sp)
                }
            }
            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceEvenly) {
                IconBtn(Icons.Filled.CameraAlt, { nav.navigate("camera") }, 62.dp, round = true)
                Box(contentAlignment = Alignment.Center) {
                    val pulse = rememberInfiniteTransition(label = "pulse").animateFloat(1f, 1.18f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "pl").value
                    val ring = if (st == VoiceManager.St.LISTENING) pulse + level * 0.2f else 1f
                    Box(Modifier.size(112.dp).scale(ring).clip(CircleShape).background(Brush.radialGradient(listOf(p.accent.copy(0.35f), Color.Transparent))))
                    Box(Modifier.size(104.dp).clip(CircleShape).background(Brush.verticalGradient(listOf(p.card, p.card2))).border(3.dp, if (st == VoiceManager.St.IDLE) p.accent2 else p.accent, CircleShape).clickable { onMic() }, contentAlignment = Alignment.Center) {
                        when (st) {
                            VoiceManager.St.THINKING -> CircularProgressIndicator(color = p.accent, modifier = Modifier.size(38.dp))
                            VoiceManager.St.SPEAKING -> Icon(Icons.Filled.Stop, "Stop", tint = Color.White, modifier = Modifier.size(46.dp))
                            else -> Icon(Icons.Filled.Mic, "Speak", tint = Color.White, modifier = Modifier.size(46.dp))
                        }
                    }
                }
                IconBtn(Icons.Filled.ChatBubbleOutline, { nav.navigate("chats") }, 62.dp, round = true)
            }
            Waveform(level, st == VoiceManager.St.LISTENING || speaking, p.accent, Modifier.fillMaxWidth().height(34.dp).padding(top = 6.dp))
            Text(when (st) { VoiceManager.St.IDLE -> "Tap to speak"; VoiceManager.St.LISTENING -> partial.ifBlank { "Listening…" }; VoiceManager.St.THINKING -> "Thinking…"; VoiceManager.St.SPEAKING -> "Speaking… tap to interrupt" },
                color = Color.White.copy(0.7f), fontSize = 16.sp, maxLines = 2, modifier = Modifier.align(Alignment.CenterHorizontally).padding(vertical = 4.dp))
        }
    }

    if (cityDialog) {
        var city by remember { mutableStateOf(prefs.g("city", "")) }
        AlertDialog(onDismissRequest = { cityDialog = false }, containerColor = p.card2,
            title = { Text("Weather city", color = p.text) },
            text = { Column { Body("Weather comes from Open-Meteo (free, no key). Type your city name."); MField(city, { city = it }, "City, e.g. Dhaka") } },
            confirmButton = { TextButton({ vm.set("city", city.trim()); cityDialog = false }) { Text("Save") } },
            dismissButton = { TextButton({ cityDialog = false }) { Text("Cancel") } })
    }
    if (chooser) Dialog({ chooser = false }) {
        Column(Modifier.fillMaxWidth().glass(28.dp).padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Choose your character", color = p.accent, fontSize = 22.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf("Purple room", "Neon AI room", "Pastel dream").forEachIndexed { i, n ->
                    val sel = style == i.toString()
                    Column(Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).border(2.dp, if (sel) p.accent else p.border, RoundedCornerShape(18.dp)).clickable { vm.set("avatar_style", i.toString()); chooser = false }.padding(6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        AvatarScene(i, false, 0f, Modifier.fillMaxWidth().height(170.dp).clip(RoundedCornerShape(14.dp)))
                        Text(n, color = if (sel) p.accent else p.text, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
                        if (sel) Text("✓ In use", color = p.accent, fontSize = 12.sp)
                    }
                }
            }
            PBtn("Use my own picture from gallery", { pick.launch("image/*") }, Modifier.fillMaxWidth())
            Body("Tap a picture to use it. Pictures you pick stay on this phone only.")
        }
    }
}

