package com.music.spotui.ui.components

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import app.myspoti.power.BatteryExemption
import com.music.spotui.ui.theme.AppAccent
import com.music.spotui.ui.theme.AppMuted
import com.music.spotui.ui.theme.AppText

@Composable
fun BatteryBackgroundPrompt() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("ima_announcements", Context.MODE_PRIVATE) }
    var visible by remember {
        mutableStateOf(!BatteryExemption.isExempt(context) && !prefs.getBoolean("battery_prompt_dismissed_v1", false))
    }
    if (!visible) return
    val closeOnce = {
        prefs.edit().putBoolean("battery_prompt_dismissed_v1", true).apply()
        visible = false
    }
    val shape = RoundedCornerShape(22.dp)
    Dialog(onDismissRequest = closeOnce) {
        Column(
            modifier = Modifier.fillMaxWidth().clip(shape).background(Color(0xFF1C1C1E))
                .border(1.dp, Color.White.copy(alpha = 0.08f), shape).padding(22.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(38.dp).clip(CircleShape).background(AppAccent.copy(alpha = 0.14f)), Alignment.Center) {
                    Icon(Icons.Outlined.BatteryChargingFull, null, tint = AppAccent, modifier = Modifier.size(21.dp))
                }
                Spacer(Modifier.width(12.dp))
                Text("Allow background playback", color = AppText, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(12.dp))
            Text("Allow background activity to play nonstop music.", color = AppMuted, fontSize = 14.sp, lineHeight = 20.sp)
            Spacer(Modifier.height(20.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.clip(CircleShape).clickable(onClick = closeOnce).padding(horizontal = 16.dp, vertical = 10.dp)) {
                    Text("Not now", color = AppMuted, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                }
                Spacer(Modifier.width(8.dp))
                Box(
                    Modifier.clip(CircleShape).background(AppAccent)
                        .clickable { closeOnce(); BatteryExemption.request(context) }
                        .padding(horizontal = 20.dp, vertical = 10.dp),
                ) {
                    Text("Allow", color = Color.Black, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
