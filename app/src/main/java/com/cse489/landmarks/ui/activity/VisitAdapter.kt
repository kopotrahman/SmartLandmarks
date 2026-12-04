package com.cse489.landmarks.ui.activity

import android.content.res.ColorStateList
import android.graphics.Color
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.cse489.landmarks.R
import com.cse489.landmarks.data.local.VisitEntity
import com.cse489.landmarks.data.local.VisitStatus
import com.cse489.landmarks.util.Formatters
import com.google.android.material.button.MaterialButton

class VisitAdapter(
    private val onRetry: (VisitEntity) -> Unit
) : ListAdapter<VisitEntity, VisitAdapter.VH>(Diff) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH =
        VH(LayoutInflater.from(parent.context).inflate(R.layout.item_visit, parent, false))

    override fun onBindViewHolder(holder: VH, position: Int) = holder.bind(getItem(position))

    inner class VH(view: View) : RecyclerView.ViewHolder(view) {
        private val title: TextView = view.findViewById(R.id.visitTitle)
        private val time: TextView = view.findViewById(R.id.visitTime)
        private val distance: TextView = view.findViewById(R.id.visitDistance)
        private val status: TextView = view.findViewById(R.id.visitStatus)
        private val retry: MaterialButton = view.findViewById(R.id.visitRetry)

        fun bind(v: VisitEntity) {
            title.text = v.landmarkTitle
            time.text = Formatters.time(v.createdAt)

            val (label, color, distanceText) = when (v.status) {
                VisitStatus.DONE -> Triple("Done", "#2E7D32", "Distance: ${Formatters.distance(v.distance)}")
                VisitStatus.PENDING -> Triple("Processing", "#1565C0", "Server is calculating… (job #${v.jobId})")
                VisitStatus.QUEUED -> Triple("Queued", "#EF6C00", "Waiting for internet to sync")
                else -> Triple("Failed", "#C62828", v.error ?: "Unknown error")
            }
            status.text = label
            status.backgroundTintList = ColorStateList.valueOf(Color.parseColor(color))
            distance.text = distanceText

            retry.visibility = if (v.status == VisitStatus.FAILED) View.VISIBLE else View.GONE
            retry.setOnClickListener { onRetry(v) }
        }
    }

    private object Diff : DiffUtil.ItemCallback<VisitEntity>() {
        override fun areItemsTheSame(a: VisitEntity, b: VisitEntity) = a.localId == b.localId
        override fun areContentsTheSame(a: VisitEntity, b: VisitEntity) = a == b
    }
}
