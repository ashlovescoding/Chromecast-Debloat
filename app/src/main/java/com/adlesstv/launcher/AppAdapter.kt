package com.adlesstv.launcher

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView

/**
 * RecyclerView adapter displaying tvOS-style 16:9 rounded app tiles with smooth focus scaling.
 */
class AppAdapter(
    private val onAppClick: (AppInfo) -> Unit,
    private val onAppLongClick: (AppInfo) -> Unit
) : RecyclerView.Adapter<AppAdapter.AppViewHolder>() {

    private var items: List<AppInfo> = emptyList()

    fun submitList(newItems: List<AppInfo>) {
        items = newItems
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): AppViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_app_card, parent, false)
        return AppViewHolder(view)
    }

    override fun onBindViewHolder(holder: AppViewHolder, position: Int) {
        holder.bind(items[position])
    }

    override fun getItemCount(): Int = items.size

    inner class AppViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val tileContainer: FrameLayout = itemView.findViewById(R.id.tileContainer)
        private val bannerImage: ImageView = itemView.findViewById(R.id.ivBanner)
        private val iconImage: ImageView = itemView.findViewById(R.id.ivIcon)
        private val labelText: TextView = itemView.findViewById(R.id.tvLabel)
        private val badgeText: TextView = itemView.findViewById(R.id.tvBadge)

        init {
            tileContainer.clipToOutline = true
        }

        fun bind(app: AppInfo) {
            labelText.text = app.label

            if (app.banner != null) {
                bannerImage.setImageDrawable(app.banner)
                bannerImage.visibility = View.VISIBLE
                iconImage.visibility = View.GONE
            } else {
                iconImage.setImageDrawable(app.icon)
                iconImage.visibility = View.VISIBLE
                bannerImage.visibility = View.GONE
            }

            badgeText.visibility = when {
                app.isHidden -> {
                    badgeText.text = itemView.context.getString(R.string.badge_hidden)
                    View.VISIBLE
                }
                app.isPinned -> {
                    badgeText.text = itemView.context.getString(R.string.badge_pinned)
                    View.VISIBLE
                }
                else -> View.GONE
            }

            itemView.alpha = if (app.isHidden) 0.45f else 1.0f
            updateFocusVisuals(itemView.hasFocus(), animate = false)

            itemView.setOnClickListener { onAppClick(app) }
            itemView.setOnLongClickListener {
                onAppLongClick(app)
                true
            }

            itemView.setOnFocusChangeListener { _, hasFocus ->
                updateFocusVisuals(hasFocus, animate = true)
            }
        }

        private fun updateFocusVisuals(hasFocus: Boolean, animate: Boolean) {
            val scale = if (hasFocus) 1.09f else 1.0f
            val elevation = if (hasFocus) 20f else 4f
            labelText.setTextColor(if (hasFocus) 0xFFFFFFFF.toInt() else 0x99FFFFFF.toInt())
            tileContainer.isSelected = hasFocus
            tileContainer.elevation = elevation

            if (animate) {
                itemView.animate()
                    .scaleX(scale)
                    .scaleY(scale)
                    .setDuration(140)
                    .start()
            } else {
                itemView.scaleX = scale
                itemView.scaleY = scale
            }
        }
    }
}
