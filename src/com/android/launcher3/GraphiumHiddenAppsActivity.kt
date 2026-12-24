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

import android.content.Intent
import android.os.Bundle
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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

/**
 * ColorOS-style Hidden Space vault allowing users to launch or unhide hidden apps.
 */
class GraphiumHiddenAppsActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        setContent {
            val isDark = isSystemInDarkTheme()
            val scheme =
                if (isDark) dynamicDarkColorScheme(this) else dynamicLightColorScheme(this)
            MaterialTheme(colorScheme = scheme) {
                HiddenAppsScreen(isDark = isDark, onBack = { finish() })
            }
        }
    }
}

@Composable
private fun HiddenAppsScreen(isDark: Boolean, onBack: () -> Unit) {
    val context = LocalContext.current
    val pm = context.packageManager
    val accent = MaterialTheme.colorScheme.primary
    val bg = if (isDark) Color(0xFF0A0D14) else Color(0xFFF3F6FB)
    val card = if (isDark) Color(0xFF141923) else Color.White
    val border = if (isDark) Color(0xFF232B3A) else Color(0xFFE1E8F2)
    val textPrimary = if (isDark) Color(0xFFF4F7FC) else Color(0xFF111827)
    val textSecondary = if (isDark) Color(0xFF9AA6BA) else Color(0xFF5B6577)

    var hiddenSet by remember { mutableStateOf(GraphiumLauncherHelper.getHiddenApps(context)) }

    Column(
        modifier =
            Modifier.fillMaxSize()
                .background(bg)
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(16.dp),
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
                    text = "Hidden Apps",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = textPrimary,
                )
                Text(
                    text = "${hiddenSet.size} apps hidden from drawer",
                    fontSize = 12.sp,
                    color = textSecondary,
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        if (hiddenSet.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = "No hidden apps.\nHide apps from Graphium Customisation → App Drawer.",
                    fontSize = 14.sp,
                    color = textSecondary,
                )
            }
        } else {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                hiddenSet.sorted().forEach { pkg ->
                    val label =
                        remember(pkg) {
                            try {
                                pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
                            } catch (_: Throwable) {
                                pkg
                            }
                        }
                    Row(
                        modifier =
                            Modifier.fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(card)
                                .border(1.dp, border, RoundedCornerShape(16.dp))
                                .clickable {
                                    val launch = pm.getLaunchIntentForPackage(pkg)
                                    if (launch != null) {
                                        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        context.startActivity(launch)
                                    }
                                }
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = label,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium,
                                color = textPrimary,
                            )
                            Text(text = pkg, fontSize = 11.sp, color = textSecondary)
                        }
                        TextButton(
                            onClick = {
                                GraphiumLauncherHelper.setAppHidden(context, pkg, false)
                                hiddenSet = GraphiumLauncherHelper.getHiddenApps(context)
                            },
                        ) {
                            Text("Unhide", color = accent)
                        }
                    }
                }
            }
        }
    }
}
