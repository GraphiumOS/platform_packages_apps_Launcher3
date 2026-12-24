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

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts

/**
 * Prompts device credential / biometric authentication before launching a locked app.
 */
class GraphiumAppLockActivity : ComponentActivity() {

    private var targetIntent: Intent? = null

    private val confirmLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode == Activity.RESULT_OK) {
                launchTarget()
            } else {
                Toast.makeText(this, "Authentication required", Toast.LENGTH_SHORT).show()
            }
            finish()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        targetIntent = intent.getParcelableExtra(EXTRA_TARGET_INTENT, Intent::class.java)
        if (targetIntent == null) {
            finish()
            return
        }

        val km = getSystemService(KeyguardManager::class.java)
        @Suppress("DEPRECATION")
        val confirmIntent =
            km?.createConfirmDeviceCredentialIntent(
                getString(R.string.app_name),
                "Verify identity to open app",
            )
        if (confirmIntent != null) {
            confirmLauncher.launch(confirmIntent)
        } else {
            // Device has no lock screen configured; allow launch.
            launchTarget()
            finish()
        }
    }

    private fun launchTarget() {
        val target = targetIntent ?: return
        target.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        startActivity(target)
    }

    companion object {
        private const val EXTRA_TARGET_INTENT = "extra_target_intent"

        @JvmStatic
        fun createUnlockIntent(context: Context, targetIntent: Intent): Intent {
            return Intent(context, GraphiumAppLockActivity::class.java).apply {
                putExtra(EXTRA_TARGET_INTENT, targetIntent)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
    }
}
