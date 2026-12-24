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

import android.view.View
import kotlin.math.abs

/**
 * Applies ColorOS-inspired page transition effects to [Workspace] pages based on
 * [GraphiumLauncherHelper.getPageTransitionEffect].
 */
object ColorOsPageTransformer {

    @JvmStatic
    fun applyTransform(page: View, scrollProgress: Float, effect: Int) {
        val width = page.width.toFloat()
        val height = page.height.toFloat()
        if (width <= 0f || height <= 0f) return

        // Reset defaults first when switching back to Default or out of range
        if (effect == GraphiumLauncherHelper.TRANSITION_DEFAULT || abs(scrollProgress) >= 1.5f) {
            resetTransform(page)
            return
        }

        val clamped = scrollProgress.coerceIn(-1f, 1f)
        val absP = abs(clamped)

        when (effect) {
            GraphiumLauncherHelper.TRANSITION_CUBE -> {
                page.cameraDistance = width * 12f
                page.pivotY = height * 0.5f
                page.pivotX = if (clamped < 0f) width else 0f
                page.rotationY = -45f * clamped
                page.scaleX = 1f
                page.scaleY = 1f
                page.translationX = 0f
                page.alpha = 1f - 0.15f * absP
            }
            GraphiumLauncherHelper.TRANSITION_STACK -> {
                page.rotationY = 0f
                if (clamped < 0f) {
                    page.translationX = 0f
                    page.scaleX = 1f
                    page.scaleY = 1f
                    page.alpha = 1f
                } else {
                    val scale = 0.86f + (1f - 0.86f) * (1f - absP)
                    page.pivotX = width * 0.5f
                    page.pivotY = height * 0.5f
                    page.translationX = -width * clamped * 0.72f
                    page.scaleX = scale
                    page.scaleY = scale
                    page.alpha = (1f - absP * 0.65f).coerceIn(0f, 1f)
                }
            }
            GraphiumLauncherHelper.TRANSITION_FLIP -> {
                page.cameraDistance = width * 14f
                page.pivotX = width * 0.5f
                page.pivotY = height * 0.5f
                page.rotationY = -90f * clamped
                page.translationX = width * clamped * 0.35f
                page.scaleX = 1f - 0.12f * absP
                page.scaleY = 1f - 0.12f * absP
                page.alpha = if (absP > 0.75f) 0f else 1f - absP * 0.3f
            }
            GraphiumLauncherHelper.TRANSITION_ACCORDION -> {
                page.rotationY = 0f
                page.pivotY = height * 0.5f
                page.pivotX = if (clamped < 0f) width else 0f
                page.scaleX = (1f - absP).coerceAtLeast(0.01f)
                page.scaleY = 1f
                page.translationX = 0f
                page.alpha = 1f - 0.2f * absP
            }
            GraphiumLauncherHelper.TRANSITION_DEPTH -> {
                page.rotationY = 0f
                page.pivotX = width * 0.5f
                page.pivotY = height * 0.5f
                val scale = 1f - 0.22f * absP
                page.scaleX = scale
                page.scaleY = scale
                page.translationX = 0f
                page.alpha = (1f - 0.6f * absP).coerceIn(0f, 1f)
            }
            GraphiumLauncherHelper.TRANSITION_FADE -> {
                page.rotationY = 0f
                page.scaleX = 1f
                page.scaleY = 1f
                page.translationX = 0f
                page.alpha = (1f - absP).coerceIn(0f, 1f)
            }
            else -> resetTransform(page)
        }
    }

    @JvmStatic
    fun resetTransform(page: View) {
        page.rotationY = 0f
        page.scaleX = 1f
        page.scaleY = 1f
        page.translationX = 0f
        page.alpha = 1f
    }
}
