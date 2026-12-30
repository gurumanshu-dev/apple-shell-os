package com.example.simplelauncher

import android.app.Activity
import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.os.StatFs
import android.text.Editable
import android.text.TextWatcher
import android.text.format.DateFormat
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import java.util.Calendar

object Widgets {
    val all = linkedMapOf(
        "clock" to "Clock & Date", "battery" to "Battery & Storage",
        "notes" to "Quick Notes", "calendar" to "Calendar"
    )

    fun build(
        activity: Activity, container: LinearLayout, ids: List<String>, columns: Int,
        editing: Boolean, prefs: SharedPreferences, onRemove: (String) -> Unit, system: (String) -> View?
    ) {
        container.removeAllViews()
        val density = activity.resources.displayMetrics.density
        val height = (128 * density).toInt()
        val margin = (4 * density).toInt()
        val rows = mutableListOf<List<String>>()
        var pending = mutableListOf<String>()
        ids.forEach {
            if (it.startsWith("w:")) {
                if (pending.isNotEmpty()) rows.add(pending)
                pending = mutableListOf()
                rows.add(listOf(it))
            } else {
                pending.add(it)
                if (pending.size == columns) {
                    rows.add(pending)
                    pending = mutableListOf()
                }
            }
        }
        if (pending.isNotEmpty()) rows.add(pending)
        rows.forEach { chunk ->
            if (chunk[0].startsWith("w:")) {
                system(chunk[0])?.let { container.addView(it, LinearLayout.LayoutParams(-1, -2).apply { setMargins(margin, margin, margin, margin) }) }
                return@forEach
            }
            val row = LinearLayout(activity)
            chunk.forEach { id ->
                val card = activity.layoutInflater.inflate(R.layout.widget, row, false)
                card.tag = id
                card.findViewById<TextView>(R.id.title).text = all[id]
                card.findViewById<View>(R.id.remove).apply {
                    visibility = if (editing) View.VISIBLE else View.GONE
                    setOnClickListener { onRemove(id) }
                }
                if (id == "clock") {
                    card.findViewById<View>(R.id.clock).visibility = View.VISIBLE
                    card.findViewById<View>(R.id.date).visibility = View.VISIBLE
                    card.findViewById<View>(R.id.body).visibility = View.GONE
                }
                if (id == "notes") setupNote(card, editing, prefs)
                if (id == "calendar") card.setOnClickListener {
                    try {
                        activity.startActivity(
                            Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALENDAR)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    } catch (e: Exception) {
                        android.widget.Toast.makeText(activity, "No calendar app", android.widget.Toast.LENGTH_SHORT).show()
                    }
                }
                row.addView(card, LinearLayout.LayoutParams(0, height, 1f).apply { setMargins(margin, margin, margin, margin) })
            }
            // Keep a lone widget at half width in two-column mode.
            repeat(columns - chunk.size) { row.addView(View(activity), LinearLayout.LayoutParams(0, 0, 1f)) }
            container.addView(row, LinearLayout.LayoutParams(-1, -2))
        }
    }

    private fun setupNote(card: View, editing: Boolean, prefs: SharedPreferences) {
        card.findViewById<View>(R.id.body).visibility = View.GONE
        val note = card.findViewById<EditText>(R.id.note)
        note.visibility = View.VISIBLE
        note.isSaveEnabled = false
        note.isEnabled = !editing
        note.setText(prefs.getString("note", ""))
        note.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) = Unit
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                prefs.edit().putString("note", s.toString()).apply()
            }
        })
    }

    fun refresh(context: Context, container: View, battery: Int) {
        fun body(id: String) = container.findViewWithTag<View>(id)?.findViewById<TextView>(R.id.body)
        body("battery")?.let {
            val stat = StatFs(context.filesDir.path)
            val gb = 1_000_000_000.0
            it.text = "Battery $battery%%\n%.1f GB free\nof %.1f GB".format(stat.availableBytes / gb, stat.totalBytes / gb)
                .replace("%%", "%")
        }
        body("calendar")?.let {
            val day = Calendar.getInstance()
            val today = DateFormat.format("EEEE, d MMM", day)
            day.add(Calendar.DAY_OF_YEAR, 1)
            val next = DateFormat.format("EEE d", day)
            val alarms = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val alarm = alarms.nextAlarmClock?.let { a -> DateFormat.format("EEE h:mm a", a.triggerTime) } ?: "none"
            it.text = "$today\nTomorrow: $next\nNext alarm: $alarm"
        }
    }
}
