package com.mrluma.maya.ui

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController

data class Pal(
    val name: String, val desc: String, val bg: Color, val bg2: Color, val card: Color, val card2: Color,
    val border: Color, val accent: Color, val accent2: Color, val accent3: Color, val text: Color = Color(0xFFF2F4FF), val sub: Color = Color(0xFF9AA6D8)
)

val Pals = listOf(
    Pal("Aurora Galaxy", "Deep violet night with electric blue glow", Color(0xFF070A24), Color(0xFF3A22A0), Color(0xFF262B6E), Color(0xFF141A4A), Color(0xFF4A4FB0), Color(0xFF38B6FF), Color(0xFF7C5CFF), Color(0xFFD08CFF)),
    Pal("Midnight Blue", "The deep navy with neon blue", Color(0xFF030814), Color(0xFF1B1D5E), Color(0xFF16204F), Color(0xFF0B1235), Color(0xFF2B3C8C), Color(0xFF38B6FF), Color(0xFF3D6BFF), Color(0xFF8B6CFF)),
    Pal("Rose Blossom", "Deep plum with soft pink and violet glow", Color(0xFF16040F), Color(0xFF4A1450), Color(0xFF3A1244), Color(0xFF240A2E), Color(0xFF7A2E78), Color(0xFFFF6CB6), Color(0xFFD94CC0), Color(0xFFB88CFF)),
    Pal("Emerald Night", "Dark forest green with fresh mint accents", Color(0xFF03120D), Color(0xFF0E3A33), Color(0xFF0F3A30), Color(0xFF082219), Color(0xFF1F6B55), Color(0xFF2EE6B8), Color(0xFF1DB98A), Color(0xFF8CF0C8))
)

val LocalPal = compositionLocalOf { Pals[0] }
val Gold = Color(0xFFE8B96A)
val Green = Color(0xFF5BE3A0)
val Red = Color(0xFFFF6B6B)

@Composable fun Modifier.glass(r: Dp = 26.dp): Modifier {
    val p = LocalPal.current; val s = RoundedCornerShape(r)
    return this.clip(s).background(Brush.verticalGradient(listOf(p.card, p.card2))).border(1.dp, p.border, s)
}

@Composable fun rememberOnline(): State<Boolean> {
    val ctx = LocalContext.current
    val s = remember { mutableStateOf(true) }
    DisposableEffect(Unit) {
        val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        s.value = cm.activeNetwork != null
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) { s.value = true }
            override fun onLost(network: Network) { s.value = cm.activeNetwork != null }
        }
        runCatching { cm.registerDefaultNetworkCallback(cb) }
        onDispose { runCatching { cm.unregisterNetworkCallback(cb) } }
    }
    return s
}

@Composable fun IconBtn(icon: ImageVector, onClick: () -> Unit, size: Dp = 46.dp, tint: Color? = null, round: Boolean = false) {
    val p = LocalPal.current
    val shape = if (round) CircleShape else RoundedCornerShape(16.dp)
    Box(Modifier.size(size).clip(shape).background(p.card2).border(1.dp, p.accent.copy(alpha = 0.5f), shape).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = tint ?: p.accent, modifier = Modifier.size(size * 0.5f))
    }
}

@Composable fun StatusPill() {
    val p = LocalPal.current; val online by rememberOnline()
    Row(Modifier.clip(RoundedCornerShape(50)).background(p.card2).border(1.dp, p.border, RoundedCornerShape(50)).padding(horizontal = 18.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(9.dp).clip(CircleShape).background(if (online) Green else p.sub))
        Spacer(Modifier.width(8.dp))
        Text(if (online) "ONLINE" else "OFFLINE", color = p.sub, fontSize = 13.sp, letterSpacing = 2.sp)
    }
}

@Composable fun TopBar(nav: NavController) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        IconBtn(Icons.AutoMirrored.Filled.ArrowBack, { nav.popBackStack() })
        StatusPill()
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            IconBtn(Icons.Filled.GraphicEq, { nav.navigate("conversation") }, round = true)
            IconBtn(Icons.Filled.Bolt, { nav.navigate("automation") }, round = true)
        }
    }
}

@Composable fun Page(nav: NavController, title: String, subtitle: String, icon: ImageVector, tint: Color, content: @Composable ColumnScope.() -> Unit) {
    val p = LocalPal.current
    Column(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(p.bg2, p.bg))).statusBarsPadding().navigationBarsPadding()) {
        TopBar(nav)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).imePadding().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(Modifier.fillMaxWidth().glass(28.dp).background(Brush.horizontalGradient(listOf(tint.copy(alpha = 0.28f), Color.Transparent))).padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(64.dp).clip(RoundedCornerShape(20.dp)).background(Brush.linearGradient(listOf(tint, tint.copy(alpha = 0.5f)))), contentAlignment = Alignment.Center) { Icon(icon, null, tint = Color.White, modifier = Modifier.size(32.dp)) }
                Spacer(Modifier.width(16.dp))
                Column { Text(title, color = p.text, fontSize = 26.sp, fontWeight = FontWeight.SemiBold); Text(subtitle, color = p.sub, fontSize = 14.sp) }
            }
            content()
            Spacer(Modifier.height(28.dp))
        }
    }
}

@Composable fun MCard(title: String? = null, content: @Composable ColumnScope.() -> Unit) {
    val p = LocalPal.current
    Column(Modifier.fillMaxWidth().glass().padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (title != null) Text(title, color = p.accent, fontSize = 19.sp)
        content()
    }
}

@Composable fun Body(text: String, color: Color? = null) { Text(text, color = color ?: LocalPal.current.sub, fontSize = 14.sp, lineHeight = 21.sp) }

@Composable fun PBtn(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, color: Color? = null, enabled: Boolean = true, filled: Boolean = false) {
    val c = (color ?: LocalPal.current.accent).let { if (enabled) it else it.copy(alpha = 0.35f) }
    val s = RoundedCornerShape(50)
    Box(modifier.clip(s).background(if (filled) c else c.copy(alpha = 0.12f)).border(1.dp, c, s).clickable(enabled = enabled, onClick = onClick).padding(horizontal = 18.dp, vertical = 11.dp), contentAlignment = Alignment.Center) {
        Text(text, color = if (filled) Color(0xFF05102A) else c, fontSize = 14.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable fun SwitchRow(text: String, checked: Boolean, onChange: (Boolean) -> Unit, sub: String? = null) {
    val p = LocalPal.current
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { Text(text, color = p.text, fontSize = 15.sp); if (sub != null) Text(sub, color = p.sub, fontSize = 12.sp) }
        Spacer(Modifier.width(12.dp))
        Switch(checked, onChange, colors = SwitchDefaults.colors(checkedTrackColor = p.accent2, checkedThumbColor = Color.White, uncheckedTrackColor = p.bg, uncheckedThumbColor = p.sub))
    }
}

@Composable fun MField(value: String, onChange: (String) -> Unit, label: String, modifier: Modifier = Modifier.fillMaxWidth(), singleLine: Boolean = true, password: Boolean = false, keyboard: KeyboardType = KeyboardType.Text, minLines: Int = 1) {
    val p = LocalPal.current
    OutlinedTextField(value, onChange, modifier = modifier, label = { Text(label) }, singleLine = singleLine, minLines = minLines,
        visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = KeyboardOptions(keyboardType = keyboard), shape = RoundedCornerShape(18.dp),
        colors = OutlinedTextFieldDefaults.colors(focusedTextColor = p.text, unfocusedTextColor = p.text, focusedBorderColor = p.accent, unfocusedBorderColor = p.border,
            focusedLabelColor = p.accent, unfocusedLabelColor = p.sub, cursorColor = p.accent))
}

@Composable fun MSlider(value: Float, onDone: (Float) -> Unit, range: ClosedFloatingPointRange<Float>, label: (Float) -> String) {
    val p = LocalPal.current
    var v by remember(value) { mutableFloatStateOf(value) }
    Text(label(v), color = p.accent, fontSize = 15.sp)
    Slider(v, { v = it }, valueRange = range, onValueChangeFinished = { onDone(v) },
        colors = SliderDefaults.colors(thumbColor = p.accent, activeTrackColor = p.accent, inactiveTrackColor = p.card2))
}

@Composable fun ChoiceRow(title: String, sub: String? = null, selected: Boolean, enabled: Boolean = true, onClick: () -> Unit) {
    val p = LocalPal.current
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(if (selected) p.accent.copy(alpha = 0.15f) else Color.Transparent)
        .border(1.dp, if (selected) p.accent else p.border.copy(alpha = 0.5f), RoundedCornerShape(16.dp)).clickable(enabled = enabled, onClick = onClick).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, color = if (enabled) p.text else p.sub, fontSize = 16.sp)
            if (sub != null) Text(sub, color = p.sub, fontSize = 12.sp)
        }
        if (selected) Text("✓", color = p.accent, fontSize = 18.sp)
    }
}
