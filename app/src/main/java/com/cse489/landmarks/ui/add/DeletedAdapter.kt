package com.cse489.landmarks.ui.add

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.cse489.landmarks.R
import com.cse489.landmarks.data.local.LandmarkEntity
import com.cse489.landmarks.util.Formatters
import com.google.android.material.button.MaterialButton

/** Soft-deleted landmarks with a Restore button. */
class DeletedAdapter(
    private val onRestore: (LandmarkEntity) -> Unit
) : ListAdapter<LandmarkEntity, DeletedAdapter.VH>(Diff) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH =
        VH(LayoutInflater.from(parent.context).inflate(R.layout.item_deleted, parent, false))

    override fun onBindViewHolder(holder: VH, position: Int) = holder.bind(getItem(position))

    inner class VH(view: View) : RecyclerView.ViewHolder(view) {
        private val title: TextView = view.findViewById(R.id.deletedTitle)
        private val sub: TextView = view.findViewById(R.id.deletedSub)
        private val restore: MaterialButton = view.findViewById(R.id.deletedRestore)

        fun bind(lm: LandmarkEntity) {
            title.text = lm.title
            sub.text = "ID ${lm.id} · ${Formatters.coords(lm.lat, lm.lon)}"
            restore.setOnClickListener { onRestore(lm) }
        }
    }

    private object Diff : DiffUtil.ItemCallback<LandmarkEntity>() {
        override fun areItemsTheSame(a: LandmarkEntity, b: LandmarkEntity) = a.id == b.id
        override fun areContentsTheSame(a: LandmarkEntity, b: LandmarkEntity) = a == b
    }
}
