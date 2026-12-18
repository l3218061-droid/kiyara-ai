package com.jarvis.hud.ui

import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.jarvis.hud.R
import com.jarvis.hud.data.ChatMessage
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class ChatAdapter(
    private val items: MutableList<ChatMessage>
) : RecyclerView.Adapter<ChatAdapter.VH>() {

    private val timeFmt = SimpleDateFormat("HH:mm", Locale.getDefault())

    class VH(view: View) : RecyclerView.ViewHolder(view) {
        val rootRow: LinearLayout = view.findViewById(R.id.rootRow)
        val bubble: LinearLayout = view.findViewById(R.id.bubbleContainer)
        val sender: TextView = view.findViewById(R.id.tvSender)
        val message: TextView = view.findViewById(R.id.tvMessage)
        val timestamp: TextView = view.findViewById(R.id.tvTimestamp)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val v = LayoutInflater.from(parent.context).inflate(R.layout.item_message, parent, false)
        return VH(v)
    }

    override fun getItemCount(): Int = items.size

    override fun onBindViewHolder(holder: VH, position: Int) {
        val msg = items[position]
        val ctx = holder.itemView.context

        if (msg.fromUser) {
            holder.rootRow.gravity = Gravity.END
            holder.bubble.setBackgroundResource(R.drawable.bg_msg_user)
            holder.sender.text = "USER"
            holder.sender.setTextColor(ContextCompat.getColor(ctx, R.color.hud_cyan_soft))
        } else {
            holder.rootRow.gravity = Gravity.START
            holder.bubble.setBackgroundResource(R.drawable.bg_msg_jarvis)
            holder.sender.text = if (!msg.tag.isNullOrBlank()) "KIYARA // ${msg.tag}" else "KIYARA"
            holder.sender.setTextColor(ContextCompat.getColor(ctx, R.color.hud_cyan))
        }

        holder.message.text = msg.text
        holder.timestamp.text = timeFmt.format(Date(msg.timestamp))
    }

    fun append(msg: ChatMessage) {
        items.add(msg)
        notifyItemInserted(items.size - 1)
    }

    fun replaceAll(newItems: List<ChatMessage>) {
        items.clear()
        items.addAll(newItems)
        notifyDataSetChanged()
    }
}
