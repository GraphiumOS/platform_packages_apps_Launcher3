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

package com.android.launcher3.Gfolder

import android.content.Context
import android.graphics.Matrix
import android.graphics.Path
import android.graphics.PathMeasure
import android.graphics.RectF
import android.graphics.Region
import com.android.launcher3.graphics.ShapeDelegate
import com.android.launcher3.graphics.ThemeManager
import com.android.launcher3.shapes.FolderShapes
import kotlin.math.roundToInt

/** The folder shape the user picked, on the glass tile of a large folder. */
object GfolderShape {

    /** The outline of the picked shape stretched over [bounds], or null to keep the usual tile. */
    @JvmStatic
    fun outline(context: Context, bounds: RectF): Path? {
        val state = ThemeManager.INSTANCE.get(context).iconState
        if (state.folderShapeKey == FolderShapes.DEFAULT_KEY) return null
        val size = ShapeDelegate.DEFAULT_PATH_SIZE
        return state.folderShape.getPath(size).apply {
            transform(
                Matrix().apply {
                    setRectToRect(RectF(0f, 0f, size, size), bounds, Matrix.ScaleToFit.FILL)
                }
            )
        }
    }

    /**
     * The largest scale, up to 1, at which icons drawn in [icons], shrunk towards the middle of
     * [glass], are entirely inside of the picked shape.
     */
    @JvmStatic
    fun contentScale(context: Context, glass: RectF, icons: List<RectF>): Float {
        val outline = outline(context, glass) ?: return 1f
        val inside =
            Region().apply {
                setPath(
                    outline,
                    Region(0, 0, glass.right.roundToInt() + 1, glass.bottom.roundToInt() + 1),
                )
            }

        val size = ShapeDelegate.DEFAULT_PATH_SIZE
        val icon = PathMeasure(ThemeManager.INSTANCE.get(context).iconShape.getPath(size), true)
        val point = FloatArray(2)
        val iconPoints =
            List(OUTLINE_POINTS) {
                icon.getPosTan(icon.length * it / OUTLINE_POINTS, point, null)
                point[0] / size to point[1] / size
            }
        val points =
            icons.flatMap { bounds ->
                iconPoints.map { (x, y) ->
                    (bounds.left + x * bounds.width()) to (bounds.top + y * bounds.height())
                }
            }

        fun fits(scale: Float) =
            points.all { (x, y) ->
                inside.contains(
                    (glass.centerX() + (x - glass.centerX()) * scale).toInt(),
                    (glass.centerY() + (y - glass.centerY()) * scale).toInt(),
                )
            }

        if (fits(1f)) return 1f
        var low = MIN_CONTENT_SCALE
        var high = 1f
        repeat(8) {
            val middle = (low + high) / 2
            if (fits(middle)) low = middle else high = middle
        }
        return low
    }

    private const val OUTLINE_POINTS = 32
    private const val MIN_CONTENT_SCALE = .4f
}
