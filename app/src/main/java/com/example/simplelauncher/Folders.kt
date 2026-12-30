package com.example.simplelauncher

import android.content.pm.ApplicationInfo
import android.os.Build
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView

object Categories {
    private const val SOCIAL = "Social"
    private const val GAMES = "Games"
    private const val MEDIA = "Media & Entertainment"
    private const val WORK = "Productivity & Tools"
    private const val CREATE = "Creativity & Photos"
    private const val SYSTEM = "Utilities & System"
    private const val OTHER = "Other"
    val order = listOf(SOCIAL, GAMES, MEDIA, WORK, CREATE, SYSTEM, OTHER)

    private val keywords = listOf(
        SOCIAL to "whatsapp|facebook|instagram|telegram|snapchat|twitter|discord|messag|linkedin|reddit",
        GAMES to "game|chess|ludo|puzzle|racing",
        MEDIA to "youtube|music|video|netflix|spotify|hotstar|radio|player|news",
        CREATE to "camera|gallery|photo|editor|canva|draw|paint",
        WORK to "docs|sheets|slides|office|mail|calendar|note|drive|map|pdf|classroom|meet|zoom",
        SYSTEM to "settings|clock|calculator|file|contacts|dialer|phone|browser|chrome"
    ).map { it.first to Regex(it.second) }

    @Suppress("DEPRECATION")
    fun of(info: ApplicationInfo, label: String): String {
        if (Build.VERSION.SDK_INT >= 26) {
            when (info.category) {
                ApplicationInfo.CATEGORY_SOCIAL -> return SOCIAL
                ApplicationInfo.CATEGORY_GAME -> return GAMES
                ApplicationInfo.CATEGORY_AUDIO, ApplicationInfo.CATEGORY_VIDEO,
                ApplicationInfo.CATEGORY_NEWS -> return MEDIA
                ApplicationInfo.CATEGORY_IMAGE -> return CREATE
                ApplicationInfo.CATEGORY_PRODUCTIVITY, ApplicationInfo.CATEGORY_MAPS -> return WORK
            }
        }
        if (info.flags and ApplicationInfo.FLAG_IS_GAME != 0) return GAMES
        val text = "${info.packageName} $label".lowercase()
        keywords.firstOrNull { it.second.containsMatchIn(text) }?.let { return it.first }
        return if (info.flags and ApplicationInfo.FLAG_SYSTEM != 0) SYSTEM else OTHER
    }
}

class FolderAdapter(private val onOpen: (String, List<AppInfo>) -> Unit) :
    RecyclerView.Adapter<FolderAdapter.Holder>() {
    private var folders: List<Pair<String, List<AppInfo>>> = emptyList()

    class Holder(view: View) : RecyclerView.ViewHolder(view)

    fun submit(apps: List<AppInfo>) {
        val groups = apps.groupBy { it.category }
        folders = Categories.order.mapNotNull { name -> groups[name]?.let { name to it } }
        notifyDataSetChanged()
    }

    override fun getItemCount() = folders.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        Holder(LayoutInflater.from(parent.context).inflate(R.layout.item_folder, parent, false))

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val (name, apps) = folders[position]
        listOf(R.id.mini1, R.id.mini2, R.id.mini3, R.id.mini4).forEachIndexed { i, id ->
            holder.itemView.findViewById<ImageView>(id).setImageBitmap(apps.getOrNull(i)?.icon)
        }
        holder.itemView.findViewById<TextView>(R.id.folderName).text = "$name (${apps.size})"
        holder.itemView.setOnClickListener { onOpen(name, apps) }
    }
}
