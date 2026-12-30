package com.example.simplelauncher

import android.animation.ObjectAnimator
import android.animation.ValueAnimator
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
    private val onLongClick: (AppInfo) -> Unit,
    private val onRemove: ((AppInfo) -> Unit)? = null
) : RecyclerView.Adapter<AppAdapter.Holder>() {

    val items = mutableListOf<AppInfo>()
    private var showLabels = true
    private var editing = false

    class Holder(view: View) : RecyclerView.ViewHolder(view) {
        val icon: ImageView = view.findViewById(R.id.icon)
        val label: TextView = view.findViewById(R.id.label)
        val badge: View = view.findViewById(R.id.badge)
        var jiggle: ObjectAnimator? = null
    }

    fun submit(apps: List<AppInfo>, labels: Boolean, editMode: Boolean = false) {
        items.clear()
        items.addAll(apps)
        showLabels = labels
        editing = editMode
        notifyDataSetChanged()
    }

    fun move(from: Int, to: Int) {
        if (from !in items.indices || to !in items.indices) return
        items.add(to, items.removeAt(from))
        notifyItemMoved(from, to)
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
        if (editing && onRemove != null) {
            holder.itemView.setOnLongClickListener(null)
            holder.itemView.isLongClickable = false
        } else {
            holder.itemView.setOnLongClickListener { onLongClick(app); true }
        }
        holder.badge.visibility = if (editing && onRemove != null) View.VISIBLE else View.GONE
        holder.badge.setOnClickListener { onRemove?.invoke(app) }
        jiggle(holder)
    }

    private fun jiggle(holder: Holder) {
        holder.jiggle?.cancel()
        holder.jiggle = null
        holder.itemView.rotation = 0f
        if (editing && onRemove != null) {
            holder.jiggle = ObjectAnimator.ofFloat(holder.itemView, View.ROTATION, -2f, 2f).apply {
                duration = 130
                repeatCount = ValueAnimator.INFINITE
                repeatMode = ValueAnimator.REVERSE
                start()
            }
        }
    }

    override fun onViewAttachedToWindow(holder: Holder) = jiggle(holder)

    override fun onViewDetachedFromWindow(holder: Holder) {
        holder.jiggle?.cancel()
    }
}
