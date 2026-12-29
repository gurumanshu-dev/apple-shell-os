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
                AppInfo(
                    it.loadLabel(pm).toString(),
                    ComponentName(it.activityInfo.packageName, it.activityInfo.name),
                    rounded(it.loadIcon(pm), iconPx)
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

    private fun rounded(drawable: Drawable, size: Int): Bitmap {
        val source = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(source)
        if (Build.VERSION.SDK_INT >= 26 && drawable is AdaptiveIconDrawable) {
            // Draw the layers directly to replace the system mask with our own.
            val inset = size / 4
            listOfNotNull(drawable.background, drawable.foreground).forEach {
                it.setBounds(-inset, -inset, size + inset, size + inset)
                it.draw(canvas)
            }
        } else {
            canvas.drawColor(Color.WHITE)
            val pad = size / 10
            drawable.setBounds(pad, pad, size - pad, size - pad)
            drawable.draw(canvas)
        }
        val result = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.shader = BitmapShader(source, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        val s = size.toFloat()
        Canvas(result).drawRoundRect(0f, 0f, s, s, s * 0.22f, s * 0.22f, paint)
        source.recycle()
        return result
    }
}
