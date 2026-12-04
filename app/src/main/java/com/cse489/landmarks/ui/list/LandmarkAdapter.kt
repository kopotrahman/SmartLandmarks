package com.cse489.landmarks.ui.list

import android.content.res.ColorStateList
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import coil.load
import com.cse489.landmarks.R
import com.cse489.landmarks.data.ApiConfig
import com.cse489.landmarks.data.local.LandmarkEntity
import com.cse489.landmarks.util.Formatters
import com.cse489.landmarks.util.ScoreColors
import com.google.android.material.button.MaterialButton

class LandmarkAdapter(
    private val onClick: (LandmarkEntity) -> Unit,
    private val onVisit: (LandmarkEntity) -> Unit,
    private val onLongPress: (LandmarkEntity) -> Unit
) : ListAdapter<LandmarkEntity, LandmarkAdapter.VH>(Diff) {

    /** Score range of all landmarks, used to colour the score badge like the map markers. */
    var scoreRange: Pair<Double, Double> = 0.0 to 0.0

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH =
        VH(LayoutInflater.from(parent.context).inflate(R.layout.item_landmark, parent, false))

    override fun onBindViewHolder(holder: VH, position: Int) = holder.bind(getItem(position))

    inner class VH(view: View) : RecyclerView.ViewHolder(view) {
        private val image: ImageView = view.findViewById(R.id.itemImage)
        private val title: TextView = view.findViewById(R.id.itemTitle)
        private val score: TextView = view.findViewById(R.id.itemScore)
        private val meta: TextView = view.findViewById(R.id.itemMeta)
        private val visit: MaterialButton = view.findViewById(R.id.itemVisit)

        fun bind(lm: LandmarkEntity) {
            title.text = lm.title
            score.text = Formatters.score(lm.score)
            score.backgroundTintList = ColorStateList.valueOf(
                ScoreColors.colorFor(lm.score, scoreRange.first, scoreRange.second)
            )
            meta.text = "${lm.visitCount} visits · avg ${Formatters.distance(lm.avgDistance)}"
            image.load(ApiConfig.imageUrl(lm.image)) {
                crossfade(true)
                placeholder(R.drawable.ic_placeholder)
                error(R.drawable.ic_placeholder)
            }
            itemView.setOnClickListener { onClick(lm) }
            itemView.setOnLongClickListener { onLongPress(lm); true }
            visit.setOnClickListener { onVisit(lm) }
        }
    }

    private object Diff : DiffUtil.ItemCallback<LandmarkEntity>() {
        override fun areItemsTheSame(a: LandmarkEntity, b: LandmarkEntity) = a.id == b.id
        override fun areContentsTheSame(a: LandmarkEntity, b: LandmarkEntity) = a == b
    }
}
