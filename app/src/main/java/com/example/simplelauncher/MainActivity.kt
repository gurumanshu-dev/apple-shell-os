package com.example.simplelauncher

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.BatteryManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.TextWatcher
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import java.util.concurrent.Executors
import kotlin.math.abs

class MainActivity : Activity() {
    private val io = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private val prefs by lazy { getSharedPreferences("launcher", MODE_PRIVATE) }

    private var apps: List<AppInfo> = emptyList()
    private var preferred: List<String> = emptyList()
    private var dockApps: List<AppInfo> = emptyList()
    private var tablet = false
    private var columns = 4

    private lateinit var home: View
    private lateinit var library: View
    private lateinit var search: EditText
    private lateinit var homeAdapter: AppAdapter
    private lateinit var dockAdapter: AppAdapter
    private lateinit var libraryAdapter: AppAdapter

    private val packageReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = loadApps()
    }

    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, 0)
            val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
            findViewById<TextView>(R.id.battery)?.text = getString(R.string.battery, level * 100 / scale)
        }
    }

    private val swipes by lazy {
        GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onFling(e1: MotionEvent?, e2: MotionEvent, velocityX: Float, velocityY: Float): Boolean {
                if (e1 == null) return false
                val dx = e2.x - e1.x
                val dy = e2.y - e1.y
                if (abs(dx) < 80 * resources.displayMetrics.density || abs(dx) < abs(dy) * 1.5f) return false
                val isOpen = library.visibility == View.VISIBLE
                if (dx < 0 && !isOpen) openLibrary() else if (dx > 0 && isOpen) closeLibrary() else return false
                return true
            }
        })
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val config = resources.configuration
        tablet = config.smallestScreenWidthDp >= 600
        setContentView(if (tablet) R.layout.activity_tablet else R.layout.activity_phone)
        home = findViewById(R.id.home)
        library = findViewById(R.id.library)
        search = findViewById(R.id.search)

        columns = when {
            tablet -> ((config.screenWidthDp - 260) / 100).coerceIn(4, 8)
            config.screenWidthDp > config.screenHeightDp -> 6
            else -> 4
        }
        val iconDp = if (tablet) 64 else 56
        homeAdapter = AppAdapter(iconDp, null, ::launch, ::toggleDock)
        libraryAdapter = AppAdapter(iconDp, null, ::launch, ::toggleDock)
        dockAdapter = AppAdapter(iconDp, if (tablet) 80 else null, ::launch, ::toggleDock)
        setupGrid(R.id.grid, homeAdapter, columns)
        setupGrid(R.id.libraryGrid, libraryAdapter, if (tablet) columns + 2 else columns)
        val dock = findViewById<RecyclerView>(R.id.dock)
        dock.layoutManager =
            if (tablet) LinearLayoutManager(this, RecyclerView.HORIZONTAL, false) else GridLayoutManager(this, 4)
        dock.adapter = dockAdapter

        search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) = Unit
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) = Unit
            override fun afterTextChanged(s: Editable?) = renderLibrary()
        })
        findViewById<View>(R.id.settings).setOnClickListener { SettingsDialog.show(this, prefs, ::applySettings) }
        findViewById<View>(R.id.quickSearch)?.setOnClickListener {
            openLibrary()
            search.post {
                search.requestFocus()
                keyboard().showSoftInput(search, InputMethodManager.SHOW_IMPLICIT)
            }
        }

        val packages = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addDataScheme("package")
        }
        registerReceiver(packageReceiver, packages)
        if (tablet) registerReceiver(batteryReceiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        applySettings()
        loadApps()
    }

    private fun setupGrid(id: Int, adapter: AppAdapter, span: Int) {
        val view = findViewById<RecyclerView>(id)
        view.layoutManager = GridLayoutManager(this, span)
        view.adapter = adapter
        view.itemAnimator = null
    }

    private fun loadApps() {
        val iconDp = if (tablet) 64 else 56
        val px = (iconDp * resources.displayMetrics.density).toInt().coerceAtMost(144)
        val context = applicationContext
        io.execute {
            val result = AppRepository.load(context, px)
            main.post {
                if (isDestroyed) return@post
                apps = result.first
                preferred = result.second
                render()
            }
        }
    }

    private fun render() {
        val max = if (tablet) 6 else 4
        val byKey = apps.associateBy { it.key }
        val keys = prefs.getString("dock", null)?.split("\n")
            ?: (preferred.mapNotNull { p -> apps.firstOrNull { it.component.packageName == p } } + apps)
                .map { it.key }.distinct()
        dockApps = keys.mapNotNull { byKey[it] }.take(max)
        val labels = prefs.getBoolean("labels", true)
        dockAdapter.submit(dockApps, false)
        homeAdapter.submit((apps - dockApps.toSet()).take(columns * if (tablet) 4 else 5), labels)
        renderLibrary()
    }

    private fun renderLibrary() {
        val query = search.text.toString().trim()
        libraryAdapter.submit(apps.filter { it.label.contains(query, true) }, prefs.getBoolean("labels", true))
    }

    private fun applySettings() {
        when (prefs.getInt("wallpaper", 1)) {
            0 -> window.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            2 -> window.setBackgroundDrawableResource(R.drawable.bg_ocean)
            3 -> window.setBackgroundDrawableResource(R.drawable.bg_midnight)
            else -> window.setBackgroundDrawableResource(R.drawable.bg_sunset)
        }
        render()
    }

    private fun launch(app: AppInfo) {
        val intent = Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)
            .setComponent(app.component)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        try {
            startActivity(intent)
        } catch (e: Exception) {
            Toast.makeText(this, R.string.launch_failed, Toast.LENGTH_SHORT).show()
            loadApps()
        }
    }

    /** Long press adds or removes a dock app; a full dock replaces its last slot. */
    private fun toggleDock(app: AppInfo) {
        val keys = dockApps.map { it.key }.toMutableList()
        val removed = keys.remove(app.key)
        if (!removed) {
            if (keys.size >= if (tablet) 6 else 4) keys.removeAt(keys.lastIndex)
            keys.add(app.key)
        }
        prefs.edit().putString("dock", keys.joinToString("\n")).apply()
        Toast.makeText(this, if (removed) R.string.dock_removed else R.string.dock_added, Toast.LENGTH_SHORT).show()
        render()
    }

    private fun openLibrary() {
        home.visibility = View.GONE
        library.visibility = View.VISIBLE
        library.translationX = library.resources.displayMetrics.widthPixels.toFloat()
        library.animate().translationX(0f).setDuration(180).start()
    }

    private fun closeLibrary() {
        keyboard().hideSoftInputFromWindow(search.windowToken, 0)
        search.text.clear()
        search.clearFocus()
        library.visibility = View.GONE
        home.visibility = View.VISIBLE
    }

    private fun keyboard() = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        // Cancel the pending tap when the gesture was a page swipe.
        if (swipes.onTouchEvent(event)) event.action = MotionEvent.ACTION_CANCEL
        return super.dispatchTouchEvent(event)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        closeLibrary()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() = closeLibrary() // A home screen must not finish on Back.

    override fun onDestroy() {
        unregisterReceiver(packageReceiver)
        if (tablet) unregisterReceiver(batteryReceiver)
        io.shutdown()
        super.onDestroy()
    }
}
