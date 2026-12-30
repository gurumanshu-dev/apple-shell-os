package com.example.simplelauncher

import android.content.Context
import android.graphics.*
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import java.io.File

object IconStore {
    private class Preset(val name: String, val label: String, val res: Int, val match: Regex)

    private fun preset(name: String, label: String, res: Int, match: String) = Preset(name, label, res, Regex(match))

    private val presets = listOf(
        preset("settings", "Settings", R.drawable.ios_settings, "settings"),
        preset("camera", "Camera", R.drawable.ios_camera, "camera"),
        preset("phone", "Phone", R.drawable.ios_phone, "phone|dialer"),
        preset("messages", "Messages", R.drawable.ios_messages, "messages|messaging|sms"),
        preset("browser", "Safari", R.drawable.ios_browser, "chrome|browser|internet|samsung internet"),
        preset("photos", "Photos", R.drawable.ios_photos, "photos|gallery"),
        preset("music", "Music", R.drawable.ios_music, "music|yt music|youtube music|samsung music"),
        preset("notes", "Notes", R.drawable.ios_notes, "notes|samsung notes|keep notes"),
        preset("calculator", "Calculator", R.drawable.ios_calculator, "calculator"),
        preset("clock", "Clock", R.drawable.ios_clock, "clock"),
        preset("mail", "Mail", R.drawable.ios_mail, "gmail|email|mail"),
        preset("maps", "Maps", R.drawable.ios_maps, "maps|google maps"),
        preset("files", "Files", R.drawable.ios_files, "files|my files|file manager|files by google")
    )

    val choices: List<Pair<String, String>> get() = presets.map { it.name to it.label }

    private fun prefs(context: Context) = context.getSharedPreferences("launcher", Context.MODE_PRIVATE)

    /** Saved choice first, then an automatic iOS match, then the app's own icon. */
    fun icon(context: Context, key: String, label: String, stock: () -> Drawable, size: Int): Bitmap {
        val choice = prefs(context).getString("icon:$key", null)
        if (choice?.startsWith("file:") == true) {
            val file = File(context.filesDir, choice.removePrefix("file:"))
            BitmapFactory.decodeFile(file.path)?.let {
                return squircle(BitmapDrawable(context.resources, it), size, true)
            }
        }
        val preset = when {
            choice == "stock" -> null
            choice?.startsWith("ios:") == true -> presets.find { it.name == choice.removePrefix("ios:") }
            else -> presets.find { it.match.matches(label.trim().lowercase()) }
        }
        return if (preset != null) squircle(context.getDrawable(preset.res)!!, size, true)
        else squircle(stock(), size, false)
    }

    /** Copies a gallery image into app storage as a small square. Call off the main thread. */
    fun import(context: Context, uri: Uri, key: String): Boolean = try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri).use { BitmapFactory.decodeStream(it, null, bounds) }
        val options = BitmapFactory.Options()
        options.inSampleSize = (minOf(bounds.outWidth, bounds.outHeight) / 192).coerceAtLeast(1)
        val image = context.contentResolver.openInputStream(uri).use { BitmapFactory.decodeStream(it, null, options) }!!
        val side = minOf(image.width, image.height)
        val square = Bitmap.createBitmap(image, (image.width - side) / 2, (image.height - side) / 2, side, side)
        val name = "icon_${System.currentTimeMillis()}.png"
        File(context.filesDir, name).outputStream().use {
            Bitmap.createScaledBitmap(square, 192, 192, true).compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        set(context, key, "file:$name")
        true
    } catch (e: Exception) {
        false
    }

    fun set(context: Context, key: String, choice: String?) {
        val old = prefs(context).getString("icon:$key", null)
        if (old?.startsWith("file:") == true) File(context.filesDir, old.removePrefix("file:")).delete()
        prefs(context).edit().putString("icon:$key", choice).apply()
    }

    private fun squircle(drawable: Drawable, size: Int, fullBleed: Boolean): Bitmap {
        val source = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(source)
        if (fullBleed) {
            drawable.setBounds(0, 0, size, size)
            drawable.draw(canvas)
        } else if (Build.VERSION.SDK_INT >= 26 && drawable is AdaptiveIconDrawable) {
            // Draw the layers directly to replace the system mask with our own.
            val inset = size / 4
            canvas.drawColor(Color.WHITE)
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
