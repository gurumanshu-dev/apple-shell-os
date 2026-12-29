package com.example.simplelauncher

import android.app.Activity
import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.SharedPreferences
import android.provider.Settings
import android.widget.Button
import android.widget.CheckBox
import android.widget.RadioGroup

object SettingsDialog {
    private val choices = listOf(R.id.wpSystem, R.id.wpSunset, R.id.wpOcean, R.id.wpMidnight)

    fun show(activity: Activity, prefs: SharedPreferences, onChange: () -> Unit) {
        val view = activity.layoutInflater.inflate(R.layout.dialog_settings, null)
        val group = view.findViewById<RadioGroup>(R.id.wallpapers)
        group.check(choices[prefs.getInt("wallpaper", 1).coerceIn(0, 3)])
        group.setOnCheckedChangeListener { _, id ->
            prefs.edit().putInt("wallpaper", choices.indexOf(id)).apply()
            onChange()
        }
        val labels = view.findViewById<CheckBox>(R.id.showLabels)
        labels.isChecked = prefs.getBoolean("labels", true)
        labels.setOnCheckedChangeListener { _, checked ->
            prefs.edit().putBoolean("labels", checked).apply()
            onChange()
        }
        view.findViewById<Button>(R.id.pickWallpaper).setOnClickListener {
            open(activity, Intent(Intent.ACTION_SET_WALLPAPER))
        }
        view.findViewById<Button>(R.id.defaultLauncher).setOnClickListener {
            open(activity, Intent(Settings.ACTION_HOME_SETTINGS))
        }
        AlertDialog.Builder(activity)
            .setTitle(R.string.settings)
            .setView(view)
            .setPositiveButton(android.R.string.ok, null)
            .show()
    }

    private fun open(activity: Activity, intent: Intent) {
        try {
            activity.startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            activity.startActivity(Intent(Settings.ACTION_SETTINGS))
        }
    }
}
