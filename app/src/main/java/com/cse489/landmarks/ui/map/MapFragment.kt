package com.cse489.landmarks.ui.map

import android.os.Bundle
import android.view.View
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.cse489.landmarks.R
import com.cse489.landmarks.data.local.LandmarkEntity
import com.cse489.landmarks.ui.LandmarkSheet
import com.cse489.landmarks.ui.LandmarksViewModel
import com.cse489.landmarks.util.Formatters
import com.cse489.landmarks.util.ScoreColors
import com.google.android.material.floatingactionbutton.FloatingActionButton
import kotlinx.coroutines.launch
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker

class MapFragment : Fragment(R.layout.fragment_map) {

    private val vm: LandmarksViewModel by activityViewModels()
    private var map: MapView? = null
    private val markers = mutableListOf<Marker>()

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val mapView = view.findViewById<MapView>(R.id.map)
        map = mapView
        mapView.setTileSource(TileSourceFactory.MAPNIK)
        mapView.setMultiTouchControls(true)
        mapView.zoomController.setVisibility(CustomZoomButtonsController.Visibility.SHOW_AND_FADEOUT)
        mapView.minZoomLevel = 3.0
        centerOnBangladesh()

        view.findViewById<FloatingActionButton>(R.id.fabCenter).setOnClickListener { centerOnBangladesh() }

        val legendMin = view.findViewById<TextView>(R.id.legendMin)
        val legendMax = view.findViewById<TextView>(R.id.legendMax)

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    vm.mapFocus.collect { focus ->
                        if (focus != null) {
                            map?.controller?.setZoom(15.0)
                            map?.controller?.setCenter(GeoPoint(focus.first, focus.second))
                            vm.mapFocus.value = null
                        }
                    }
                }
                vm.landmarks.collect { list ->
                    renderMarkers(list)
                    val min = list.minOfOrNull { it.score } ?: 0.0
                    val max = list.maxOfOrNull { it.score } ?: 0.0
                    legendMin.text = "Low ${Formatters.score(min)}"
                    legendMax.text = "High ${Formatters.score(max)}"
                }
            }
        }
    }

    private fun centerOnBangladesh() {
        map?.controller?.setZoom(7.0)
        map?.controller?.setCenter(GeoPoint(23.6850, 90.3563))
    }

    private fun renderMarkers(list: List<LandmarkEntity>) {
        val mapView = map ?: return
        mapView.overlays.removeAll(markers)
        markers.clear()

        val min = list.minOfOrNull { it.score } ?: 0.0
        val max = list.maxOfOrNull { it.score } ?: 0.0

        for (lm in list) {
            val marker = Marker(mapView).apply {
                position = GeoPoint(lm.lat, lm.lon)
                title = lm.title
                snippet = "Score ${Formatters.score(lm.score)}"
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                icon = ScoreColors.markerDrawable(requireContext(), ScoreColors.colorFor(lm.score, min, max))
                setOnMarkerClickListener { _, _ ->
                    if (childFragmentManager.findFragmentByTag(LandmarkSheet.TAG) == null) {
                        LandmarkSheet.newInstance(lm.id).show(childFragmentManager, LandmarkSheet.TAG)
                    }
                    true
                }
            }
            markers.add(marker)
        }
        mapView.overlays.addAll(markers)
        mapView.invalidate()
    }

    override fun onResume() {
        super.onResume()
        map?.onResume()
    }

    override fun onPause() {
        map?.onPause()
        super.onPause()
    }

    override fun onDestroyView() {
        map?.onDetach()
        map = null
        markers.clear()
        super.onDestroyView()
    }
}
