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

package com.android.launcher3.shapes

import android.graphics.PathMeasure
import android.graphics.Region
import com.android.launcher3.R
import com.android.launcher3.folder.ClippedFolderIconLayoutRule
import com.android.launcher3.graphics.ShapeDelegate

/** A shape the user can give to folder icons. Paths are within [0, 0, 100, 100]. */
data class FolderShape(val key: String, val titleId: Int, val create: (() -> ShapeDelegate)?)

object FolderShapes {
    /** Folders follow the icon shape */
    const val DEFAULT_KEY = ""

    private const val CAPSULE_PATH =
        "M50 0C74 0 93 19 93 43L93 57C93 81 74 100 50 100C26 100 7 81 7 57L7 43C7 19 26 0 50 0Z"
    private const val CLOVER_PATH =
        "M50 12C60 0 80 -1 90 10C101 20 100 40 88 50C100 60 101 80 90 90C80 101 60 100 50 88" +
            "C40 100 20 101 10 90C-1 80 0 60 12 50C0 40 -1 20 10 10C20 -1 40 0 50 12Z"
    private const val TEARDROP_PATH =
        "M50 0C77.6 0 100 22.4 100 50L100 88C100 94.6 94.6 100 88 100L50 100" +
            "C22.4 100 0 77.6 0 50C0 22.4 22.4 0 50 0Z"

    private fun path(key: String, titleId: Int, pathString: String) =
        FolderShape(key, titleId) { ShapeDelegate.GenericPathShape(pathString) }

    @JvmField
    val all: List<FolderShape> =
        listOf(
            FolderShape(DEFAULT_KEY, R.string.folder_shape_default, null),
            FolderShape("circle", R.string.folder_shape_circle) { ShapeDelegate.Circle() },
            FolderShape("rounded", R.string.folder_shape_rounded) {
                ShapeDelegate.RoundedSquare(.6f)
            },
            FolderShape("square", R.string.folder_shape_square) {
                ShapeDelegate.RoundedSquare(.25f)
            },
            path("capsule", R.string.folder_shape_capsule, CAPSULE_PATH),
            path("clover", R.string.folder_shape_clover, CLOVER_PATH),
            path("flower", R.string.folder_shape_flower, ShapesProvider.SEVEN_SIDED_COOKIE_PATH),
            path("cookie", R.string.folder_shape_cookie, ShapesProvider.FOUR_SIDED_COOKIE_PATH),
            path("arch", R.string.folder_shape_arch, ShapesProvider.ARCH_PATH),
            path("teardrop", R.string.folder_shape_teardrop, TEARDROP_PATH),
        )

    fun find(key: String): FolderShape = all.firstOrNull { it.key == key } ?: all[0]

    private const val SIZE = 1000
    private const val OUTLINE_POINTS = 64
    private const val MIN_CONTENT_SCALE = .5f

    /**
     * The largest scale, up to 1, at which the preview icons of a folder of shape [folder] are
     * entirely inside of it, for any number of them. [icon] is the shape of the icons.
     */
    fun contentScale(folder: ShapeDelegate, icon: ShapeDelegate): Float {
        val inside =
            Region().apply { setPath(folder.getPath(SIZE.toFloat()), Region(0, 0, SIZE, SIZE)) }

        val outline = PathMeasure(icon.getPath(ShapeDelegate.DEFAULT_PATH_SIZE), true)
        val point = FloatArray(2)
        val iconPoints =
            List(OUTLINE_POINTS) {
                outline.getPosTan(outline.length * it / OUTLINE_POINTS, point, null)
                point[0] to point[1]
            }

        // Where the icons of the preview are, when not shrunk
        val rule = ClippedFolderIconLayoutRule()
        rule.init(SIZE, ShapeDelegate.DEFAULT_PATH_SIZE, false, 2)
        val points =
            (2..ClippedFolderIconLayoutRule.MAX_NUM_ITEMS_IN_PREVIEW).flatMap { count ->
                (0 until count).flatMap { index ->
                    val params = rule.computePreviewItemDrawingParams(index, count, null)
                    iconPoints.map { (x, y) ->
                        (params.transX + x * params.scale) to (params.transY + y * params.scale)
                    }
                }
            }

        val center = SIZE / 2f
        fun fits(scale: Float) =
            points.all { (x, y) ->
                inside.contains(
                    (center + (x - center) * scale).toInt(),
                    (center + (y - center) * scale).toInt(),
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
}
