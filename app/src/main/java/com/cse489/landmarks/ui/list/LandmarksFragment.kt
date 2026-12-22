package com.cse489.landmarks.ui.list

import android.annotation.SuppressLint
import android.os.Bundle
import android.view.View
import android.widget.SeekBar
import android.widget.TextView
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import com.cse489.landmarks.R
import com.cse489.landmarks.ui.LandmarkSheet
import com.cse489.landmarks.ui.LandmarksViewModel
import com.cse489.landmarks.ui.MainActivity
import com.cse489.landmarks.util.Formatters
import com.google.android.material.button.MaterialButton
import com.google.android.material.textfield.TextInputEditText
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

class LandmarksFragment : Fragment(R.layout.fragment_landmarks) {

    private val vm: LandmarksViewModel by activityViewModels()

    /** The SeekBar spans the lowest to the highest score in this many steps. */
    private val seekSteps = 100

    @SuppressLint("NotifyDataSetChanged")
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val main = requireActivity() as MainActivity
        val swipe = view.findViewById<SwipeRefreshLayout>(R.id.swipe)
        val recycler = view.findViewById<RecyclerView>(R.id.recycler)
        val sortButton = view.findViewById<MaterialButton>(R.id.sortButton)
        val minSeek = view.findViewById<SeekBar>(R.id.minScoreSeek)
        val minLabel = view.findViewById<TextView>(R.id.minScoreLabel)
        val countLabel = view.findViewById<TextView>(R.id.countLabel)
        val empty = view.findViewById<TextView>(R.id.emptyText)

        val adapter = LandmarkAdapter(
            onClick = { lm ->
                if (childFragmentManager.findFragmentByTag(LandmarkSheet.TAG) == null) {
                    LandmarkSheet.newInstance(lm.id).show(childFragmentManager, LandmarkSheet.TAG)
                }
            },
            onVisit = { lm -> main.visitLandmark(lm.id, lm.title) },
            onLongPress = { lm -> main.confirmDelete(lm.id, lm.title) }
        )
        recycler.layoutManager = LinearLayoutManager(requireContext())
        recycler.adapter = adapter

        view.findViewById<TextInputEditText>(R.id.searchInput).doAfterTextChanged {
            vm.searchQuery.value = it?.toString().orEmpty()
        }

        swipe.setOnRefreshListener { vm.refresh() }

        sortButton.setOnClickListener { vm.sortDescending.value = !vm.sortDescending.value }

        minSeek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar, progress: Int, fromUser: Boolean) {
                if (!fromUser) return
                val all = vm.landmarks.value
                val low = all.minOfOrNull { it.score } ?: return
                val high = all.maxOf { it.score }
                vm.minScore.value = when (progress) {
                    0 -> null // far left: no minimum, show everything
                    seekSteps -> high
                    else -> low + (high - low) * progress / seekSteps
                }
            }
            override fun onStartTrackingTouch(seekBar: SeekBar) {}
            override fun onStopTrackingTouch(seekBar: SeekBar) {}
        })

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    vm.visibleLandmarks.collect { list ->
                        val all = vm.landmarks.value
                        val range = (all.minOfOrNull { it.score } ?: 0.0) to (all.maxOfOrNull { it.score } ?: 0.0)
                        val rangeChanged = range != adapter.scoreRange
                        adapter.scoreRange = range
                        adapter.submitList(list) { if (rangeChanged) adapter.notifyDataSetChanged() }
                        countLabel.text = "Showing ${list.size} of ${all.size}"
                        empty.visibility = if (list.isEmpty()) View.VISIBLE else View.GONE
                        val query = vm.searchQuery.value.trim()
                        empty.text = when {
                            all.isEmpty() -> "No landmarks yet. Pull down to refresh."
                            query.isEmpty() -> "No landmarks match this minimum score."
                            vm.minScore.value == null -> "No landmarks match \"$query\"."
                            else -> "No landmarks match \"$query\" with this minimum score."
                        }
                    }
                }
                launch {
                    vm.landmarks.collect { all ->
                        // SeekBar range follows the lowest and highest score (both may be negative).
                        val low = all.minOfOrNull { it.score } ?: 0.0
                        val high = all.maxOfOrNull { it.score } ?: 0.0
                        val current = vm.minScore.value
                        val min = current?.takeIf { it > low && it <= high }
                        if (min != current) vm.minScore.value = min
                        minSeek.max = seekSteps
                        minSeek.isEnabled = high > low
                        minSeek.progress =
                            if (min == null) 0 else ((min - low) / (high - low) * seekSteps).roundToInt()
                    }
                }
                launch {
                    vm.minScore.collect { min -> minLabel.text = "Min score: ${min?.let(Formatters::score) ?: "Any"}" }
                }
                launch {
                    vm.sortDescending.collect { desc ->
                        sortButton.text = if (desc) "Score: high → low" else "Score: low → high"
                    }
                }
                launch {
                    vm.refreshing.collect { swipe.isRefreshing = it }
                }
            }
        }
    }
}
