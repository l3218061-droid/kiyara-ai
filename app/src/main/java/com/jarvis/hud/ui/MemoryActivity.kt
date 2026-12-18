package com.jarvis.hud.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.ImageButton
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.tabs.TabLayout
import com.jarvis.hud.R
import com.jarvis.hud.ai.DeviceActions
import com.jarvis.hud.data.JarvisStore
import com.jarvis.hud.databinding.ActivityMemoryBinding
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MemoryActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMemoryBinding
    private lateinit var store: JarvisStore
    private lateinit var device: DeviceActions
    private lateinit var adapter: ArchiveAdapter
    private var currentTab = 0

    data class DisplayEntry(val id: String, val text: String, val meta: String)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMemoryBinding.inflate(layoutInflater)
        setContentView(binding.root)

        store = JarvisStore(this)
        device = DeviceActions(this)

        adapter = ArchiveAdapter { entry -> deleteEntry(entry) }
        binding.rvArchive.layoutManager = LinearLayoutManager(this)
        binding.rvArchive.adapter = adapter

        binding.btnBack.setOnClickListener { finish() }
        binding.btnAdd.setOnClickListener { showAddDialog() }

        binding.tabLayout.addTab(binding.tabLayout.newTab().setText("MEMORIES"))
        binding.tabLayout.addTab(binding.tabLayout.newTab().setText("NOTES"))
        binding.tabLayout.addTab(binding.tabLayout.newTab().setText("REMINDERS"))

        binding.tabLayout.addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: TabLayout.Tab) {
                currentTab = tab.position
                refreshList()
            }
            override fun onTabUnselected(tab: TabLayout.Tab) {}
            override fun onTabReselected(tab: TabLayout.Tab) {}
        })

        refreshList()
    }

    private fun refreshList() {
        val fmt = SimpleDateFormat("MMM d, h:mm a", Locale.getDefault())
        val rows = when (currentTab) {
            0 -> store.getMemories().map {
                DisplayEntry(it.id, it.text, "Stored ${fmt.format(Date(it.createdAt))}")
            }
            1 -> store.getNotes().map {
                DisplayEntry(it.id, it.text, "Saved ${fmt.format(Date(it.createdAt))}")
            }
            else -> store.getReminders().map {
                DisplayEntry(it.id, it.text, "Due ${fmt.format(Date(it.triggerAt))}")
            }
        }
        adapter.submit(rows)
        binding.tvEmpty.visibility = if (rows.isEmpty()) View.VISIBLE else View.GONE
    }

    private fun deleteEntry(entry: DisplayEntry) {
        when (currentTab) {
            0 -> store.deleteMemory(entry.id)
            1 -> store.deleteNote(entry.id)
            else -> {
                val removed = store.deleteReminder(entry.id)
                if (removed != null) device.cancelReminder(removed)
            }
        }
        refreshList()
    }

    private fun showAddDialog() {
        val title = when (currentTab) {
            0 -> "Add Memory"
            1 -> "Add Note"
            else -> "Add Reminder (in minutes)"
        }
        val input = EditText(this).apply {
            hint = when (currentTab) {
                0 -> "e.g. I prefer concise technical answers"
                1 -> "e.g. Order replacement sensor module"
                else -> "e.g. Check build in 15 min"
            }
            setPadding(40, 28, 40, 28)
        }
        AlertDialog.Builder(this)
            .setTitle(title)
            .setView(input)
            .setPositiveButton("Save") { _, _ ->
                val text = input.text?.toString()?.trim().orEmpty()
                if (text.isEmpty()) return@setPositiveButton
                when (currentTab) {
                    0 -> store.addMemory(text)
                    1 -> store.addNote(text)
                    else -> {
                        val minutes = Regex("(\\d+)").find(text)?.groupValues?.get(1)?.toLongOrNull() ?: 15L
                        val triggerAt = System.currentTimeMillis() + minutes * 60_000L
                        val item = store.addReminder(text, triggerAt)
                        device.scheduleReminder(item)
                        Toast.makeText(this, "Reminder scheduled in $minutes min.", Toast.LENGTH_SHORT).show()
                    }
                }
                refreshList()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private class ArchiveAdapter(
        private val onDelete: (DisplayEntry) -> Unit
    ) : RecyclerView.Adapter<ArchiveAdapter.VH>() {

        private val data = mutableListOf<DisplayEntry>()

        class VH(view: View) : RecyclerView.ViewHolder(view) {
            val text: TextView = view.findViewById(R.id.tvItemText)
            val meta: TextView = view.findViewById(R.id.tvItemMeta)
            val btnDelete: ImageButton = view.findViewById(R.id.btnDeleteItem)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val v = LayoutInflater.from(parent.context).inflate(R.layout.item_archive, parent, false)
            return VH(v)
        }

        override fun getItemCount(): Int = data.size

        override fun onBindViewHolder(holder: VH, position: Int) {
            val item = data[position]
            holder.text.text = item.text
            holder.meta.text = item.meta
            holder.btnDelete.setOnClickListener { onDelete(item) }
        }

        fun submit(items: List<DisplayEntry>) {
            data.clear()
            data.addAll(items)
            notifyDataSetChanged()
        }
    }
}
