package com.mrluma.maya.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.mrluma.maya.data.g
import java.io.File

private data class MI(val title: String, val route: String, val icon: ImageVector, val tint: Color)

@Composable
fun MenuScreen(nav: NavController, vm: MayaVM) {
    val p = LocalPal.current; val ctx = LocalContext.current
    val prefs by vm.prefs.collectAsState()
    val ts = prefs.g("profile_ts", "0")
    val photo = remember(ts) { File(ctx.filesDir, "profile.jpg").takeIf { it.exists() }?.let { BitmapFactory.decodeFile(it.path) }?.asImageBitmap() }
    val groups = listOf(
        "ACCOUNT" to listOf(MI("Profile", "profile", Icons.Filled.Person, Color(0xFF3FA9D6)), MI("Saved People", "people", Icons.Filled.Group, Color(0xFFB45CC8))),
        "ASSISTANT" to listOf(MI("Chat", "chats", Icons.Filled.ChatBubbleOutline, Color(0xFF4B7BEC)), MI("Conversation", "conversation", Icons.Filled.Mic, Color(0xFF7C5CFF)),
            MI("Camera Vision", "camera", Icons.Filled.CameraAlt, Color(0xFF1FB8A6)), MI("Reminders", "reminders", Icons.Filled.Notifications, Color(0xFFD9A441)),
            MI("Expenses", "expenses", Icons.Filled.Payments, Color(0xFF3DBE8B)), MI("Messages & Drafts", "messages", Icons.Filled.Message, Color(0xFF39B0FF)), MI("Memory", "memory", Icons.Filled.Memory, Color(0xFF9B7BFF))),
        "AI & VOICE" to listOf(MI("AI Model", "aimodel", Icons.Filled.AutoAwesome, Color(0xFF9B6BFF)), MI("Voice Engine", "voiceengine", Icons.Filled.RecordVoiceOver, Color(0xFF3D8BFF)),
            MI("Voice Pack", "voicepack", Icons.Filled.GraphicEq, Color(0xFF8B5CF6)), MI("Language", "language", Icons.Filled.Language, Color(0xFF5A6CF0)), MI("API Key", "apikey", Icons.Filled.VpnKey, Color(0xFFC98A4B))),
        "APPEARANCE & SETTINGS" to listOf(MI("Themes", "themes", Icons.Filled.Palette, Color(0xFFD35FA8)), MI("Preferences", "prefs", Icons.Filled.Tune, Color(0xFF5B7BD8)),
            MI("Smart Features", "smart", Icons.Filled.AutoAwesome, Color(0xFF8E5CE0)), MI("About MAYA AI", "about", Icons.Filled.Info, Color(0xFF6C86C8))),
        "CONTROL & SECURITY" to listOf(MI("Permissions", "permissions", Icons.Filled.VerifiedUser, Color(0xFF2FA88A)), MI("Automation", "automation", Icons.Filled.Bolt, Color(0xFF3D7BFF)),
            MI("Screen Scan", "scan", Icons.Filled.Fullscreen, Color(0xFF2BA7A0)), MI("Edge Glow", "glow", Icons.Filled.Star, Color(0xFFC9A04B)), MI("Floating Avatar", "floating", Icons.Filled.Layers, Color(0xFF7A6CF0))),
        "DEVELOPER" to listOf(MI("Termux Integration", "termux", Icons.Filled.Terminal, Color(0xFF3FA37A)), MI("Code Builder", "code", Icons.Filled.Code, Color(0xFF4B8BEC)),
            MI("Website Builder", "website", Icons.Filled.Web, Color(0xFF9C6BF0)), MI("APK Builder", "apk", Icons.Filled.Android, Color(0xFF59B84B)), MI("Project History", "history", Icons.Filled.History, Color(0xFFB08A4B)))
    )
    Column(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(p.bg2, p.bg))).statusBarsPadding().navigationBarsPadding()) {
        TopBar(nav)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(84.dp).clip(CircleShape).border(3.dp, Brush.sweepGradient(listOf(p.accent, p.accent3, p.accent)), CircleShape).clickable { nav.navigate("profile") }, contentAlignment = Alignment.Center) {
                    if (photo != null) Image(photo, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    else Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(p.accent2, p.accent))), contentAlignment = Alignment.Center) { Text("M", color = Color.White, fontSize = 38.sp, fontWeight = FontWeight.Bold) }
                }
                Spacer(Modifier.width(16.dp))
                Column {
                    Text(prefs.g("ai_name", "MAYA"), color = p.text, fontSize = 30.sp, fontWeight = FontWeight.SemiBold)
                    Text("YOUR AI COMPANION", color = p.sub, fontSize = 13.sp, letterSpacing = 3.sp)
                    Text("v1.0.0", color = Color.White, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp).clip(RoundedCornerShape(50)).background(p.accent2).padding(horizontal = 14.dp, vertical = 4.dp))
                }
            }
            groups.forEach { (label, items) ->
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 10.dp)) {
                    Box(Modifier.width(3.dp).height(16.dp).background(p.accent)); Spacer(Modifier.width(8.dp))
                    Text(label, color = p.sub, fontSize = 13.sp, letterSpacing = 3.sp)
                }
                Column(Modifier.fillMaxWidth().glass(26.dp).padding(8.dp)) {
                    items.forEach { m ->
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).clickable { nav.navigate(m.route) }.padding(horizontal = 8.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(52.dp).clip(RoundedCornerShape(16.dp)).background(Brush.linearGradient(listOf(m.tint, m.tint.copy(0.55f)))), contentAlignment = Alignment.Center) { Icon(m.icon, null, tint = Color.White, modifier = Modifier.size(26.dp)) }
                            Spacer(Modifier.width(16.dp))
                            Text(m.title, color = p.text, fontSize = 18.sp, modifier = Modifier.weight(1f))
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = m.tint)
                        }
                    }
                }
            }
            Text("Developed by ${prefs.g("developer", "Sohan")} · Mr Luma", color = p.sub, fontSize = 14.sp, modifier = Modifier.padding(top = 14.dp))
            Text("MAYA AI v1.0.0", color = p.sub, fontSize = 14.sp, modifier = Modifier.padding(bottom = 24.dp))
        }
    }
}
