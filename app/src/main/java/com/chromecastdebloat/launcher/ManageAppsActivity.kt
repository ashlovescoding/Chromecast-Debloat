package com.chromecastdebloat.launcher

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView

/**
 * Dedicated Settings sub-page to toggle which installed apps appear on the home screen row.
 */
class ManageAppsActivity : AppCompatActivity() {

    private lateinit var repository: AppRepository
    private lateinit var recyclerView: RecyclerView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_manage_apps)

        repository = AppRepository(this)
        recyclerView = findViewById(R.id.rvManageApps)
        recyclerView.layoutManager = LinearLayoutManager(this)

        val apps = repository.loadAllApps().toMutableList()
        recyclerView.adapter = ManageAppsAdapter(apps) { position ->
            val app = apps[position]
            val nowOnHome = repository.toggleOnHome(app.packageName)
            apps[position] = app.copy(isOnHome = nowOnHome)
            recyclerView.adapter?.notifyItemChanged(position)
        }
    }

    private class ManageAppsAdapter(
        private val items: List<AppInfo>,
        private val onToggle: (Int) -> Unit
    ) : RecyclerView.Adapter<ManageAppsAdapter.ViewHolder>() {

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
            val view = LayoutInflater.from(parent.context)
                .inflate(R.layout.item_manage_app, parent, false)
            return ViewHolder(view)
        }

        override fun onBindViewHolder(holder: ViewHolder, position: Int) {
            holder.bind(items[position]) { onToggle(position) }
        }

        override fun getItemCount(): Int = items.size

        class ViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
            private val icon: ImageView = itemView.findViewById(R.id.ivAppIcon)
            private val name: TextView = itemView.findViewById(R.id.tvAppName)
            private val status: TextView = itemView.findViewById(R.id.tvStatus)

            fun bind(app: AppInfo, onClick: () -> Unit) {
                icon.setImageDrawable(app.icon)
                name.text = app.label
                status.text = itemView.context.getString(
                    if (app.isOnHome) R.string.status_added else R.string.status_off
                )
                updateColors(itemView.hasFocus(), app.isOnHome)

                itemView.setOnClickListener { onClick() }
                itemView.setOnFocusChangeListener { _, hasFocus ->
                    updateColors(hasFocus, app.isOnHome)
                }
            }

            private fun updateColors(hasFocus: Boolean, isOnHome: Boolean) {
                name.setTextColor(if (hasFocus) 0xFF0D1117.toInt() else 0xFFFFFFFF.toInt())
                val statusColor = when {
                    hasFocus && isOnHome -> 0xFF059669.toInt()
                    hasFocus -> 0xFF475569.toInt()
                    isOnHome -> 0xFF58A6FF.toInt()
                    else -> 0x80FFFFFF.toInt()
                }
                status.setTextColor(statusColor)
            }
        }
    }
}
