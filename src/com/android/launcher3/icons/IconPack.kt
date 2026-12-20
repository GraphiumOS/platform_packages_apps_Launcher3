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

package com.android.launcher3.icons

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Resources
import android.graphics.drawable.Drawable
import android.util.Log
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory

/**
 * An installed icon pack. Only its resources are read; none of its code runs. Packs list their
 * icons in an appfilter.xml, as drawables for "ComponentInfo{package/class}".
 */
class IconPack
private constructor(
    /** Changes when another pack is chosen or this one is updated. */
    val id: String,
    private val packageName: String,
    private val resources: Resources,
    private val drawables: Map<ComponentName, String>,
) {

    /** The pack's icon for [component], or null if it has none. */
    @Suppress("DiscouragedApi") // Another package's drawables can only be found by name.
    fun getIcon(component: ComponentName, density: Int): Drawable? {
        val name = drawables[component] ?: return null
        return runCatching {
                val res = resources.getIdentifier(name, "drawable", packageName)
                if (res == 0) null else resources.getDrawableForDensity(res, density, null)
            }
            .getOrNull()
    }

    companion object {
        private const val TAG = "IconPack"
        private const val PREFIX = "ComponentInfo{"

        /** The intent actions that icon packs declare. */
        private val ACTIONS = listOf("org.adw.launcher.THEMES", "com.novalauncher.THEME")

        /** Installed icon packs as package name to label, sorted by label. */
        @JvmStatic
        fun installed(context: Context): List<Pair<String, String>> {
            val pm = context.packageManager
            return ACTIONS.flatMap { pm.queryIntentActivities(Intent(it), 0) }
                .map { it.activityInfo.applicationInfo }
                .distinctBy { it.packageName }
                .map { it.packageName to it.loadLabel(pm).toString() }
                .sortedBy { it.second.lowercase() }
        }

        /** Reads the pack, or returns null if none is chosen or it cannot be read. */
        @JvmStatic
        fun load(context: Context, packageName: String): IconPack? {
            if (packageName.isEmpty()) return null
            return try {
                val pm = context.packageManager
                val version = pm.getPackageInfo(packageName, 0).longVersionCode
                val resources = pm.getResourcesForApplication(packageName)
                IconPack(
                    "$packageName:$version",
                    packageName,
                    resources,
                    readAppFilter(resources, packageName),
                )
            } catch (e: Exception) {
                Log.w(TAG, "Unable to load icon pack $packageName", e)
                null
            }
        }

        @Suppress("DiscouragedApi")
        private fun readAppFilter(
            resources: Resources,
            packageName: String,
        ): Map<ComponentName, String> {
            val xml = resources.getIdentifier("appfilter", "xml", packageName)
            if (xml != 0) {
                return resources.getXml(xml).use { parse(it) }
            }
            return resources.assets.open("appfilter.xml").use { stream ->
                val parser = XmlPullParserFactory.newInstance().newPullParser()
                parser.setInput(stream, null)
                parse(parser)
            }
        }

        private fun parse(parser: XmlPullParser): Map<ComponentName, String> {
            val result = HashMap<ComponentName, String>()
            while (parser.next() != XmlPullParser.END_DOCUMENT) {
                if (parser.eventType != XmlPullParser.START_TAG || parser.name != "item") continue
                val component = parser.getAttributeValue(null, "component") ?: continue
                val drawable = parser.getAttributeValue(null, "drawable") ?: continue
                if (!component.startsWith(PREFIX) || !component.endsWith("}")) continue
                val name =
                    ComponentName.unflattenFromString(
                        component.substring(PREFIX.length, component.length - 1)
                    ) ?: continue
                result[name] = drawable
            }
            return result
        }
    }
}
