package com.example.simplelauncher

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView

class AppAdapter(
    private val iconDp: Int,
    private val itemWidthDp: Int?,
    private val onClick: (AppInfo) -> Unit,
    private val onLongClick: (AppInfo) -> Unit
) : RecyclerView.Adapter<AppAdapter.Holder>() {

    private var items: List<AppInfo> = emptyList()
    private var showLabels = true

    class Holder(view: View) : RecyclerView.ViewHolder(view) {
        val icon: ImageView = view.findViewById(R.id.icon)
        val label: TextView = view.findViewById(R.id.label)
    }

    fun submit(apps: List<AppInfo>, labels: Boolean) {
        items = apps
        showLabels = labels
        notifyDataSetChanged()
    }

    override fun getItemCount() = items.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_app, parent, false)
        val density = parent.resources.displayMetrics.density
        itemWidthDp?.let { view.layoutParams.width = (it * density).toInt() }
        val holder = Holder(view)
        holder.icon.layoutParams.width = (iconDp * density).toInt()
        holder.icon.layoutParams.height = (iconDp * density).toInt()
        return holder
    }

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val app = items[position]
        holder.icon.setImageBitmap(app.icon)
        holder.label.text = app.label
        holder.label.visibility = if (showLabels) View.VISIBLE else View.GONE
        holder.itemView.contentDescription = app.label
        holder.itemView.setOnClickListener { onClick(app) }
        holder.itemView.setOnLongClickListener { onLongClick(app); true }
    }
}
