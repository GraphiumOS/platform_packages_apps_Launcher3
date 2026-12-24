/*
 * Copyright (C) 2026 GraphiumOS
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.android.launcher3

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Bundle
import android.os.Environment
import android.os.StatFs
import android.text.format.Formatter
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.android.launcher3.settings.AdditionalSettingsActivity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * ColorOS-inspired Shelf panel showing date/greeting, device telemetry, quick notes,
 * and fast shortcuts.
 */
class GraphiumShelfActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        setContent {
            val isDark = isSystemInDarkTheme()
            val scheme =
                if (isDark) dynamicDarkColorScheme(this) else dynamicLightColorScheme(this)
            MaterialTheme(colorScheme = scheme) {
                ShelfScreen(isDark = isDark, onBack = { finish() })
            }
        }
    }
}

@Composable
private fun ShelfScreen(isDark: Boolean, onBack: () -> Unit) {
    val context = LocalContext.current
    val accent = MaterialTheme.colorScheme.primary
    val bg = if (isDark) Color(0xFF0A0D14) else Color(0xFFF3F6FB)
    val card = if (isDark) Color(0xFF141923) else Color.White
    val border = if (isDark) Color(0xFF232B3A) else Color(0xFFE1E8F2)
    val textPrimary = if (isDark) Color(0xFFF4F7FC) else Color(0xFF111827)
    val textSecondary = if (isDark) Color(0xFF9AA6BA) else Color(0xFF5B6577)

    val batteryPct = remember { readBatteryPercent(context) }
    val storageText = remember { readFreeStorage(context) }
    val dateStr = remember {
        SimpleDateFormat("EEEE, MMM d", Locale.getDefault()).format(Date())
    }

    val notePrefs = remember { context.getSharedPreferences("graphium_shelf", Context.MODE_PRIVATE) }
    var noteText by remember { mutableStateOf(notePrefs.getString("quick_note", "") ?: "") }

    Column(
        modifier =
            Modifier.fillMaxSize()
                .background(bg)
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier =
                    Modifier.size(40.dp)
                        .clip(CircleShape)
                        .background(card)
                        .border(1.dp, border, CircleShape)
                        .clickable(onClick = onBack),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint = textPrimary,
                    modifier = Modifier.size(20.dp),
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column {
                Text(
                    text = "Graphium Shelf",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = textPrimary,
                )
                Text(text = dateStr, fontSize = 12.sp, color = textSecondary)
            }
        }

        // Telemetry Cards
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            ShelfCard(card, border, Modifier.weight(1f)) {
                Text("Battery", fontSize = 12.sp, color = textSecondary)
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "$batteryPct%",
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    color = accent,
                )
            }
            ShelfCard(card, border, Modifier.weight(1f)) {
                Text("Free Storage", fontSize = 12.sp, color = textSecondary)
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = storageText,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = textPrimary,
                )
            }
        }

        // Quick Actions
        ShelfCard(card, border, Modifier.fillMaxWidth()) {
            Text(
                "Quick Tools",
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = textPrimary,
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                QuickPill("Customise", accent, Modifier.weight(1f)) {
                    context.startActivity(
                        Intent(context, AdditionalSettingsActivity::class.java)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                }
                QuickPill("Hidden Apps", accent, Modifier.weight(1f)) {
                    context.startActivity(
                        Intent(context, GraphiumHiddenAppsActivity::class.java)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                }
                QuickPill("Lock Screen", accent, Modifier.weight(1f)) {
                    GraphiumLauncherHelper.lockScreen(context)
                }
            }
        }

        // Quick Note
        ShelfCard(card, border, Modifier.fillMaxWidth()) {
            Text(
                "Quick Note",
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = textPrimary,
            )
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = noteText,
                onValueChange = {
                    noteText = it
                    notePrefs.edit().putString("quick_note", it).apply()
                },
                placeholder = { Text("Jot down a quick thought...") },
                modifier = Modifier.fillMaxWidth().height(140.dp),
            )
        }
    }
}

@Composable
private fun ShelfCard(
    cardColor: Color,
    borderColor: Color,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Column(
        modifier =
            modifier
                .clip(RoundedCornerShape(20.dp))
                .background(cardColor)
                .border(1.dp, borderColor, RoundedCornerShape(20.dp))
                .padding(16.dp),
    ) {
        content()
    }
}

@Composable
private fun QuickPill(
    label: String,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Box(
        modifier =
            modifier
                .clip(RoundedCornerShape(14.dp))
                .background(accent.copy(alpha = 0.14f))
                .clickable(onClick = onClick)
                .padding(vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = accent,
        )
    }
}

private fun readBatteryPercent(context: Context): Int {
    val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
    val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
    return if (level >= 0 && scale > 0) (level * 100) / scale else 100
}

private fun readFreeStorage(context: Context): String {
    val stat = StatFs(Environment.getDataDirectory().path)
    return Formatter.formatShortFileSize(context, stat.availableBytes)
}
