package com.example.simplelauncher

import android.app.Activity
import android.app.AlertDialog
import android.graphics.Rect
import android.hardware.camera2.CameraManager
import android.widget.LinearLayout
import androidx.recyclerview.widget.ItemTouchHelper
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
    private lateinit var folderAdapter: FolderAdapter
    private lateinit var widgets: LinearLayout
    private lateinit var systemWidgets: SystemWidgets
    private var editing = false
    private var battery = 0
    private var folderDialog: AlertDialog? = null

    private val packageReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = loadApps()
    }

    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, 0)
            val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
            battery = level * 100 / scale
            Widgets.refresh(context, widgets, battery)
        }
    }

    private val swipes by lazy {
        GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onLongPress(e: MotionEvent) {
                if (editing || home.visibility != View.VISIBLE) return
                val grid = findViewById<RecyclerView>(R.id.grid)
                val area = Rect()
                grid.getGlobalVisibleRect(area)
                val x = e.x.toInt()
                val y = e.y.toInt()
                if (area.contains(x, y) && grid.findChildViewUnder(e.x - area.left, e.y - area.top) == null) emptyMenu()
            }

            override fun onFling(e1: MotionEvent?, e2: MotionEvent, velocityX: Float, velocityY: Float): Boolean {
                if (e1 == null || (editing && library.visibility != View.VISIBLE)) return false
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
        homeAdapter = AppAdapter(iconDp, null, { if (editing) editMenu(it) else launch(it) }, ::appMenu, ::removeFromHome)
        libraryAdapter = AppAdapter(iconDp, null, ::libraryTap, ::appMenu)
        dockAdapter = AppAdapter(iconDp, if (tablet) 80 else null, { if (editing) editIcon(it) else launch(it) }, ::appMenu, ::toggleDock)
        folderAdapter = FolderAdapter(::openFolder)
        widgets = findViewById(R.id.widgets)
        setupGrid(R.id.folders, folderAdapter, if (tablet) 4 else 2)
        setupGrid(R.id.grid, homeAdapter, columns)
        setupGrid(R.id.libraryGrid, libraryAdapter, if (tablet) columns + 2 else columns)
        val dock = findViewById<RecyclerView>(R.id.dock)
        dock.layoutManager =
            if (tablet) LinearLayoutManager(this, RecyclerView.HORIZONTAL, false) else GridLayoutManager(this, 4)
        dock.adapter = dockAdapter
        enableDrag()
        home.setOnLongClickListener { if (!editing) emptyMenu(); true }
        findViewById<View>(R.id.control).setOnClickListener { ControlCenter.show(this) { SettingsDialog.show(this, prefs, ::applySettings) } }
        findViewById<View>(R.id.done).setOnClickListener { setEditing(false) }
        findViewById<View>(R.id.addApp).setOnClickListener { openLibrary() }
        findViewById<View>(R.id.addWidget).setOnClickListener { addWidget() }
        (getSystemService(CAMERA_SERVICE) as CameraManager).registerTorchCallback(ControlCenter.torchCallback, main)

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
        registerReceiver(batteryReceiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        systemWidgets = SystemWidgets(this, prefs) { saveWidgets(widgetIds() + "w:$it") }
        buildWidgets()
        applySettings()
        loadApps()
    }

    private fun setupGrid(id: Int, adapter: RecyclerView.Adapter<*>, span: Int) {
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
        dockAdapter.submit(dockApps, false, editing)
        var homeKeys = prefs.getString("home", null)?.split("\n")
        if (homeKeys == null && apps.isNotEmpty()) {
            homeKeys = (apps - dockApps.toSet()).take(columns * if (tablet) 4 else 3).map { it.key }
            saveHome(homeKeys)
        }
        homeAdapter.submit(homeKeys.orEmpty().mapNotNull { byKey[it] }, labels, editing)
        renderLibrary()
    }

    private fun renderLibrary() {
        val query = search.text.toString().trim()
        libraryAdapter.submit(apps.filter { it.label.contains(query, true) }, prefs.getBoolean("labels", true))
        folderAdapter.submit(apps)
        findViewById<View>(R.id.folders).visibility = if (query.isEmpty()) View.VISIBLE else View.GONE
        findViewById<View>(R.id.libraryGrid).visibility = if (query.isEmpty()) View.GONE else View.VISIBLE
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
        folderDialog?.dismiss()
        if (library.visibility == View.VISIBLE) closeLibrary() else setEditing(false)
    }

    override fun onResume() {
        super.onResume()
        Widgets.refresh(this, widgets, battery)
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() { // A home screen must not finish on Back.
        if (library.visibility == View.VISIBLE) closeLibrary() else if (editing) setEditing(false)
        currentFocus?.clearFocus()
    }

    override fun onDestroy() {
        unregisterReceiver(packageReceiver)
        unregisterReceiver(batteryReceiver)
        (getSystemService(CAMERA_SERVICE) as CameraManager).unregisterTorchCallback(ControlCenter.torchCallback)
        io.shutdown()
        super.onDestroy()
    }

    private fun setEditing(on: Boolean) {
        if (editing == on) return
        editing = on
        currentFocus?.clearFocus()
        keyboard().hideSoftInputFromWindow(home.windowToken, 0)
        findViewById<View>(R.id.editBar).visibility = if (on) View.VISIBLE else View.INVISIBLE
        buildWidgets()
        render()
    }

    private fun widgetIds(): List<String> =
        prefs.getString("widgets", if (tablet) "clock,battery" else "clock")!!
            .split(",").filter { it in Widgets.all || it.startsWith("w:") }

    private fun saveWidgets(ids: List<String>) {
        prefs.edit().putString("widgets", ids.joinToString(",")).apply()
        buildWidgets()
    }

    private fun buildWidgets() {
        val widthDp = if (tablet) 212 else resources.configuration.screenWidthDp - 32
        Widgets.build(this, widgets, widgetIds(), if (tablet) 1 else 2, editing, prefs, ::removeWidget) { key ->
            systemWidgets.card(key.drop(2).toInt(), widthDp, editing) { removeWidget(key) }
        }
        // On phones, cap the widget area so app icons stay visible.
        findViewById<View>(R.id.widgetScroll)?.let { scroll ->
            widgets.post {
                val limit = resources.displayMetrics.heightPixels * 2 / 5
                scroll.layoutParams = scroll.layoutParams.apply { height = if (widgets.height > limit) limit else -2 }
            }
        }
        Widgets.refresh(this, widgets, battery)
    }

    private fun addWidget() {
        val builtIn = Widgets.all.filterKeys { it !in widgetIds() }.map { (id, name) ->
            "Built-in: $name" to { saveWidgets(widgetIds() + id) }
        }
        menu("Add Widget", listOf<Pair<String, () -> Unit>>(
            "Android widget picker" to { systemWidgets.pickSystem() },
            "All installed widgets" to { systemWidgets.pickFromList() }
        ) + builtIn)
    }

    private fun removeWidget(id: String) {
        if (id.startsWith("w:")) systemWidgets.delete(id.drop(2).toInt())
        saveWidgets(widgetIds() - id)
    }

    private fun editIcon(app: AppInfo) {
        fun use(choice: String?) {
            IconStore.set(this, app.key, choice)
            loadApps()
        }
        val fixed = listOf<Pair<String, () -> Unit>>(
            "Choose from gallery" to {
                prefs.edit().putString("iconTarget", app.key).apply()
                val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*")
                try {
                    startActivityForResult(intent, PICK_IMAGE)
                } catch (e: Exception) {
                    toast("No gallery or file picker found")
                }
            },
            "Automatic" to { use(null) },
            "Original app icon" to { use("stock") }
        )
        menu("Edit Icon", fixed + IconStore.choices.map { (name, label) -> "iOS $label" to { use("ios:$name") } })
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (systemWidgets.onResult(requestCode, resultCode, data)) return
        val uri = data?.data
        val key = prefs.getString("iconTarget", null)
        if (requestCode != PICK_IMAGE || resultCode != RESULT_OK || uri == null || key == null) return
        val context = applicationContext
        io.execute {
            val saved = IconStore.import(context, uri, key)
            main.post { if (saved) loadApps() else toast("Could not read that image") }
        }
    }

    override fun onStart() {
        super.onStart()
        systemWidgets.start()
    }

    override fun onStop() {
        systemWidgets.stop()
        super.onStop()
    }

    private fun menu(title: String, actions: List<Pair<String, () -> Unit>>) {
        AlertDialog.Builder(this)
            .setTitle(title)
            .setItems(actions.map { it.first }.toTypedArray()) { _, i -> actions[i].second() }
            .show()
    }

    private fun emptyMenu() = menu("Home Screen", listOf("Edit Home Screen" to { setEditing(true) }))

    private fun appMenu(app: AppInfo) {
        folderDialog?.dismiss()
        val onHome = homeAdapter.items.any { it.key == app.key }
        val inDock = dockApps.any { it.key == app.key }
        menu(app.label, listOf(
            "Edit Home Screen" to { closeLibrary(); setEditing(true) },
            (if (onHome) "Remove from Home" else "Add to Home") to { if (onHome) removeFromHome(app) else addToHome(app) },
            (if (inDock) "Remove from Dock" else "Add to Dock") to { toggleDock(app) },
            "Edit Icon" to { editIcon(app) }
        ))
    }

    private fun editMenu(app: AppInfo) {
        fun shift(step: Int) {
            val from = homeAdapter.items.indexOfFirst { it.key == app.key }
            homeAdapter.move(from, from + step)
            saveHome(homeAdapter.items.map { it.key })
        }
        menu(app.label, listOf(
            "Move left" to { shift(-1) },
            "Move right" to { shift(1) },
            "Remove from Home" to { removeFromHome(app) },
            "Add to or remove from Dock" to { toggleDock(app) },
            "Edit Icon" to { editIcon(app) }
        ))
    }

    private fun saveHome(keys: List<String>) =
        prefs.edit().putString("home", keys.joinToString("\n")).apply()

    private fun addToHome(app: AppInfo) {
        val keys = homeAdapter.items.map { it.key }
        if (app.key !in keys) saveHome(keys + app.key)
        toast("Added to Home")
        render()
    }

    private fun removeFromHome(app: AppInfo) {
        saveHome(homeAdapter.items.map { it.key } - app.key)
        render()
    }

    private fun libraryTap(app: AppInfo) {
        if (editing) addToHome(app) else launch(app)
    }

    private fun openFolder(name: String, folderApps: List<AppInfo>) {
        val adapter = AppAdapter(if (tablet) 64 else 56, null, {
            if (!editing) folderDialog?.dismiss()
            libraryTap(it)
        }, ::appMenu)
        adapter.submit(folderApps, true)
        val grid = RecyclerView(this)
        grid.layoutManager = GridLayoutManager(this, if (tablet) 5 else 3)
        grid.adapter = adapter
        folderDialog = AlertDialog.Builder(this).setTitle(name).setView(grid).show()
        folderDialog?.window?.setBackgroundDrawableResource(R.drawable.bg_folder)
    }

    private fun enableDrag() {
        val directions = ItemTouchHelper.UP or ItemTouchHelper.DOWN or ItemTouchHelper.LEFT or ItemTouchHelper.RIGHT
        ItemTouchHelper(object : ItemTouchHelper.SimpleCallback(directions, 0) {
            override fun isLongPressDragEnabled() = editing

            override fun onMove(view: RecyclerView, from: RecyclerView.ViewHolder, to: RecyclerView.ViewHolder): Boolean {
                homeAdapter.move(from.bindingAdapterPosition, to.bindingAdapterPosition)
                return true
            }

            override fun onSwiped(holder: RecyclerView.ViewHolder, direction: Int) = Unit

            override fun clearView(view: RecyclerView, holder: RecyclerView.ViewHolder) {
                super.clearView(view, holder)
                saveHome(homeAdapter.items.map { it.key })
            }
        }).attachToRecyclerView(findViewById(R.id.grid))
    }

    private fun toast(text: String) = Toast.makeText(this, text, Toast.LENGTH_SHORT).show()

    private companion object {
        const val PICK_IMAGE = 104
    }
}
