package com.cse489.landmarks.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.core.os.bundleOf
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import coil.load
import com.cse489.landmarks.LandmarkApp
import com.cse489.landmarks.R
import com.cse489.landmarks.data.ApiConfig
import com.cse489.landmarks.util.Formatters
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.google.android.material.button.MaterialButton
import kotlinx.coroutines.launch

/** Landmark details shown when a map marker or list item is tapped. */
class LandmarkSheet : BottomSheetDialogFragment() {

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View =
        inflater.inflate(R.layout.sheet_landmark, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val id = requireArguments().getInt(ARG_ID)
        val repo = (requireActivity().application as LandmarkApp).repository
        val main = requireActivity() as MainActivity

        val image = view.findViewById<ImageView>(R.id.sheetImage)
        val title = view.findViewById<TextView>(R.id.sheetTitle)
        val score = view.findViewById<TextView>(R.id.sheetScore)
        val details = view.findViewById<TextView>(R.id.sheetDetails)
        val visit = view.findViewById<MaterialButton>(R.id.sheetVisit)
        val delete = view.findViewById<MaterialButton>(R.id.sheetDelete)

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                repo.observeLandmark(id).collect { lm ->
                    if (lm == null || !lm.isActive) {
                        // Deleted elsewhere / no longer in the data: close instead of crashing.
                        dismissAllowingStateLoss()
                        return@collect
                    }
                    title.text = lm.title
                    score.text = "Score ${Formatters.score(lm.score)}"
                    details.text = buildString {
                        append("Visits: ${lm.visitCount}\n")
                        append("Average distance: ${Formatters.distance(lm.avgDistance)}\n")
                        append("Location: ${Formatters.coords(lm.lat, lm.lon)}")
                    }
                    image.load(ApiConfig.imageUrl(lm.image)) {
                        crossfade(true)
                        placeholder(R.drawable.ic_placeholder)
                        error(R.drawable.ic_placeholder)
                    }
                    visit.setOnClickListener {
                        main.visitLandmark(lm.id, lm.title)
                        dismiss()
                    }
                    delete.setOnClickListener {
                        main.confirmDelete(lm.id, lm.title)
                        dismiss()
                    }
                }
            }
        }
    }

    companion object {
        private const val ARG_ID = "landmark_id"
        const val TAG = "landmark_sheet"

        fun newInstance(id: Int) = LandmarkSheet().apply { arguments = bundleOf(ARG_ID to id) }
    }
}
