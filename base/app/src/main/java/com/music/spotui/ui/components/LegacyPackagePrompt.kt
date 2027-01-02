package com.music.spotui.ui.components

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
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
import com.music.spotui.data.api.AppUpdater
import com.music.spotui.ui.theme.AppAccent
import com.music.spotui.ui.theme.AppMuted
import com.music.spotui.ui.theme.AppText
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val LEGACY_PACKAGE = "app.revera.aa"

/** Session-only flag: keeps playback uninterrupted while open, prompts again on every fresh launch. */
@Volatile
private var legacyPromptDismissedThisSession = false

@Suppress("DEPRECATION")
private fun isLegacyInstalled(context: Context): Boolean {
    if (context.packageName == LEGACY_PACKAGE) return false
    return runCatching {
        val pm = context.packageManager
        if (Build.VERSION.SDK_INT >= 33) {
            pm.getPackageInfo(LEGACY_PACKAGE, PackageManager.PackageInfoFlags.of(0L))
        } else {
            pm.getPackageInfo(LEGACY_PACKAGE, 0)
        }
        true
    }.getOrDefault(false)
}

@Composable
fun LegacyPackagePrompt() {
    val context = LocalContext.current
    var visible by remember {
        mutableStateOf(!legacyPromptDismissedThisSession && isLegacyInstalled(context))
    }
    if (!visible) return

    val repackaged = remember { AppUpdater.isRepackagedInstall(context) }
    val scope = rememberCoroutineScope()
    val uninstallLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) {
        if (!isLegacyInstalled(context)) {
            visible = false
        } else {
            scope.launch {
                delay(400L)
                if (!isLegacyInstalled(context)) {
                    visible = false
                    return@launch
                }
                delay(800L)
                if (!isLegacyInstalled(context)) visible = false
            }
        }
    }

    val dismissForSession = {
        legacyPromptDismissedThisSession = true
        visible = false
    }

    val shape = RoundedCornerShape(22.dp)
    Dialog(onDismissRequest = dismissForSession) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(Color(0xFF1C1C1E))
                .border(1.dp, Color.White.copy(alpha = 0.08f), shape)
                .padding(22.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(AppAccent.copy(alpha = 0.14f)),
                    Alignment.Center,
                ) {
                    Icon(Icons.Outlined.Delete, null, tint = AppAccent, modifier = Modifier.size(21.dp))
                }
                Spacer(Modifier.width(12.dp))
                Text(
                    if (repackaged) "Uninstall old patched app" else "Uninstall old IMA app",
                    color = AppText,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Spacer(Modifier.height(12.dp))
            Text(
                if (repackaged) {
                    "IMA Music now uses a new standalone package ID (ima.music). Uninstall the previous app copy and use this updated Morphe build so Android Auto and future updates work cleanly."
                } else {
                    "IMA Music now uses a new standalone package ID (ima.music). Uninstall the previous app copy so Android Auto and future updates work cleanly without duplicates."
                },
                color = AppMuted,
                fontSize = 14.sp,
                lineHeight = 20.sp,
            )
            Spacer(Modifier.height(20.dp))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier
                        .clip(CircleShape)
                        .clickable(onClick = dismissForSession)
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                ) {
                    Text("Later", color = AppMuted, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                }
                Spacer(Modifier.width(8.dp))
                Box(
                    Modifier
                        .clip(CircleShape)
                        .background(AppAccent)
                        .clickable {
                            val intent = Intent(Intent.ACTION_DELETE, Uri.parse("package:$LEGACY_PACKAGE"))
                                .putExtra(Intent.EXTRA_RETURN_RESULT, true)
                            runCatching { uninstallLauncher.launch(intent) }.onFailure {
                                runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                            }
                        }
                        .padding(horizontal = 20.dp, vertical = 10.dp),
                ) {
                    Text("Uninstall", color = Color.Black, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
