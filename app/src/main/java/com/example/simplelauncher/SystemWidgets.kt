package com.example.simplelauncher

import android.app.Activity
import android.app.AlertDialog
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Intent
import android.content.SharedPreferences
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import android.widget.Toast

class SystemWidgets(
    private val activity: Activity,
    private val prefs: SharedPreferences,
    private val onAdded: (Int) -> Unit
) {
    private val manager = AppWidgetManager.getInstance(activity)
    private val host = AppWidgetHost(activity.applicationContext, 1024)

    fun start() = try { host.startListening() } catch (e: Exception) { toast("Widgets could not refresh") }

    fun stop() = try { host.stopListening() } catch (e: Exception) { Unit }

    private fun newId(): Int {
        val id = host.allocateAppWidgetId()
        prefs.edit().putInt("pendingWidget", id).apply()
        return id
    }

    /** Android's own picker. Some phones do not ship it, so fall back to our list. */
    fun pickSystem() {
        val id = newId()
        val intent = Intent(AppWidgetManager.ACTION_APPWIDGET_PICK)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
            .putParcelableArrayListExtra(AppWidgetManager.EXTRA_CUSTOM_INFO, ArrayList<AppWidgetProviderInfo>())
            .putParcelableArrayListExtra(AppWidgetManager.EXTRA_CUSTOM_EXTRAS, ArrayList<Bundle>())
        try {
            activity.startActivityForResult(intent, PICK)
        } catch (e: Exception) {
            delete(id)
            pickFromList()
        }
    }

    fun pickFromList() {
        val pm = activity.packageManager
        val providers = manager.installedProviders.map { info ->
            val app = try {
                pm.getApplicationLabel(pm.getApplicationInfo(info.provider.packageName, 0))
            } catch (e: Exception) {
                info.provider.packageName
            }
            "$app: ${info.loadLabel(pm)}" to info
        }.sortedBy { it.first.lowercase() }
        AlertDialog.Builder(activity)
            .setTitle("All widgets")
            .setItems(providers.map { it.first }.toTypedArray()) { _, i -> bind(providers[i].second) }
            .show()
    }

    private fun bind(info: AppWidgetProviderInfo) {
        val id = newId()
        try {
            if (manager.bindAppWidgetIdIfAllowed(id, info.profile, info.provider, null)) return configure(id)
            val intent = Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, info.provider)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER_PROFILE, info.profile)
            activity.startActivityForResult(intent, BIND)
        } catch (e: Exception) {
            delete(id)
            toast("This phone would not allow that widget")
        }
    }

    fun onResult(request: Int, result: Int, data: Intent?): Boolean {
        if (request !in PICK..CONFIGURE) return false
        val pending = prefs.getInt("pendingWidget", -1)
        val id = data?.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, pending) ?: pending
        when {
            id == -1 -> Unit
            result != Activity.RESULT_OK -> delete(id)
            request == CONFIGURE -> onAdded(id)
            else -> configure(id)
        }
        return true
    }

    private fun configure(id: Int) {
        val info = manager.getAppWidgetInfo(id)
        if (info == null) {
            delete(id)
            toast("Could not add it. Try All installed widgets")
        } else if (info.configure == null) {
            onAdded(id)
        } else {
            try {
                host.startAppWidgetConfigureActivityForResult(activity, id, 0, CONFIGURE, null)
            } catch (e: Exception) {
                onAdded(id)
            }
        }
    }

    fun delete(id: Int) = host.deleteAppWidgetId(id)

    fun card(id: Int, widthDp: Int, editing: Boolean, onRemove: () -> Unit): View? {
        val info = manager.getAppWidgetInfo(id) ?: return null
        val density = activity.resources.displayMetrics.density
        val heightDp = (info.minHeight / density).toInt().coerceIn(110, 300)
        val widget = host.createView(activity, id, info)
        @Suppress("DEPRECATION")
        widget.updateAppWidgetSize(null, widthDp, heightDp, widthDp, heightDp)
        val frame = FrameLayout(activity)
        frame.addView(widget, FrameLayout.LayoutParams(-1, (heightDp * density).toInt()))
        if (editing) {
            val badge = TextView(activity)
            badge.text = "−"
            badge.contentDescription = "Remove widget"
            badge.gravity = Gravity.CENTER
            badge.setTextColor(-0x1000000)
            badge.setBackgroundResource(R.drawable.bg_badge)
            badge.setOnClickListener { onRemove() }
            val size = (32 * density).toInt()
            frame.addView(badge, FrameLayout.LayoutParams(size, size, Gravity.TOP or Gravity.END))
        }
        return frame
    }

    private fun toast(text: String) = Toast.makeText(activity, text, Toast.LENGTH_LONG).show()

    private companion object {
        const val PICK = 101
        const val BIND = 102
        const val CONFIGURE = 103
    }
}
