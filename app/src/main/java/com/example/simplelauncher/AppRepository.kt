package com.example.simplelauncher

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.*
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.provider.MediaStore

object AppRepository {
    /** Call off the main thread. Returns all apps and the preferred dock packages. */
    fun load(context: Context, iconPx: Int): Pair<List<AppInfo>, List<String>> {
        val pm = context.packageManager
        val main = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = pm.queryIntentActivities(main, 0)
            .filter { it.activityInfo.packageName != context.packageName }
            .map {
                val label = it.loadLabel(pm).toString()
                AppInfo(
                    label,
                    ComponentName(it.activityInfo.packageName, it.activityInfo.name),
                    IconStore.icon(
                        context, ComponentName(it.activityInfo.packageName, it.activityInfo.name).flattenToString(),
                        label, { it.loadIcon(pm) }, iconPx
                    ),
                    Categories.of(it.activityInfo.applicationInfo, label)
                )
            }
            .sortedBy { it.label.lowercase() }
        val preferred = listOf(
            Intent(Intent.ACTION_DIAL),
            Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:")),
            Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com")),
            Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA),
            Intent(Intent.ACTION_VIEW, MediaStore.Images.Media.EXTERNAL_CONTENT_URI),
            Intent(android.provider.Settings.ACTION_SETTINGS)
        ).mapNotNull { pm.resolveActivity(it, 0)?.activityInfo?.packageName }
        return apps to preferred
    }
}
