package com.cse489.landmarks.ui.add

import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.TextView
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import coil.load
import com.cse489.landmarks.R
import com.cse489.landmarks.ui.MainActivity
import com.cse489.landmarks.util.ImageUtils
import com.cse489.landmarks.util.NetworkMonitor
import com.google.android.material.button.MaterialButton
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import kotlinx.coroutines.launch
import java.util.Locale

class AddFragment : Fragment(R.layout.fragment_add) {

    private val vm: AddViewModel by viewModels()
    private val main get() = requireActivity() as MainActivity

    private var cameraUri: Uri? = null

    private val pickImage = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) vm.setImage(uri)
    }

    private val takePhoto = registerForActivityResult(ActivityResultContracts.TakePicture()) { saved ->
        val uri = cameraUri
        if (saved && uri != null) vm.setImage(uri)
    }

    private lateinit var titleLayout: TextInputLayout
    private lateinit var latLayout: TextInputLayout
    private lateinit var lonLayout: TextInputLayout
    private lateinit var titleInput: TextInputEditText
    private lateinit var latInput: TextInputEditText
    private lateinit var lonInput: TextInputEditText
    private lateinit var locationStatus: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        cameraUri = savedInstanceState?.getString(KEY_CAMERA_URI)?.let(Uri::parse)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        cameraUri?.let { outState.putString(KEY_CAMERA_URI, it.toString()) }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        titleLayout = view.findViewById(R.id.titleLayout)
        latLayout = view.findViewById(R.id.latLayout)
        lonLayout = view.findViewById(R.id.lonLayout)
        titleInput = view.findViewById(R.id.titleInput)
        latInput = view.findViewById(R.id.latInput)
        lonInput = view.findViewById(R.id.lonInput)
        locationStatus = view.findViewById(R.id.locationStatus)

        val preview = view.findViewById<ImageView>(R.id.imagePreview)
        val imageHint = view.findViewById<TextView>(R.id.imageHint)
        val imageProgress = view.findViewById<ProgressBar>(R.id.imageProgress)
        val removeImage = view.findViewById<MaterialButton>(R.id.removeImage)
        val submit = view.findViewById<MaterialButton>(R.id.submitButton)
        val submitProgress = view.findViewById<ProgressBar>(R.id.submitProgress)
        val deletedRecycler = view.findViewById<RecyclerView>(R.id.deletedRecycler)
        val deletedEmpty = view.findViewById<TextView>(R.id.deletedEmpty)

        view.findViewById<MaterialButton>(R.id.useLocation).setOnClickListener { fillCurrentLocation() }
        view.findViewById<MaterialButton>(R.id.pickGallery).setOnClickListener {
            pickImage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        }
        view.findViewById<MaterialButton>(R.id.takePhoto).setOnClickListener {
            val uri = ImageUtils.newCameraUri(requireContext())
            cameraUri = uri
            takePhoto.launch(uri)
        }
        removeImage.setOnClickListener { vm.clearImage() }
        submit.setOnClickListener { validateAndSubmit() }

        val deletedAdapter = DeletedAdapter(onRestore = { lm -> main.restoreLandmark(lm.id, lm.title) })
        deletedRecycler.layoutManager = LinearLayoutManager(requireContext())
        deletedRecycler.adapter = deletedAdapter

        // Requirement: auto-fetch GPS for a new entry.
        if (!vm.autoLocationDone && latInput.text.isNullOrBlank() && lonInput.text.isNullOrBlank()) {
            vm.autoLocationDone = true
            fillCurrentLocation()
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    vm.imageFile.collect { file ->
                        if (file != null) {
                            preview.load(file) { crossfade(true) }
                            imageHint.text = "${file.length() / 1024} KB JPEG ready to upload"
                            removeImage.visibility = View.VISIBLE
                        } else {
                            preview.setImageResource(R.drawable.ic_placeholder)
                            imageHint.text = "Optional · JPEG/PNG/WebP · compressed to under 2 MB"
                            removeImage.visibility = View.GONE
                        }
                    }
                }
                launch {
                    vm.processingImage.collect { imageProgress.visibility = if (it) View.VISIBLE else View.GONE }
                }
                launch {
                    vm.submitting.collect { busy ->
                        submit.isEnabled = !busy
                        submit.text = if (busy) "Uploading…" else "Add landmark"
                        submitProgress.visibility = if (busy) View.VISIBLE else View.GONE
                    }
                }
                launch {
                    vm.deleted.collect { list ->
                        deletedAdapter.submitList(list)
                        deletedEmpty.visibility = if (list.isEmpty()) View.VISIBLE else View.GONE
                    }
                }
                launch {
                    vm.events.collect { event ->
                        when (event) {
                            is AddViewModel.Event.Created -> {
                                main.showLandmarkCreated(event.id, event.lat, event.lon)
                                titleInput.setText("")
                                titleLayout.error = null
                            }
                            is AddViewModel.Event.Error -> main.showError(event.error, "Could not add landmark")
                        }
                    }
                }
            }
        }
    }

    private fun fillCurrentLocation() {
        locationStatus.text = "Getting GPS location…"
        main.withLocation { location ->
            if (!isAdded || view == null) return@withLocation
            if (location == null) {
                locationStatus.text = "Location unavailable — enter coordinates manually."
            } else {
                latInput.setText(String.format(Locale.US, "%.6f", location.latitude))
                lonInput.setText(String.format(Locale.US, "%.6f", location.longitude))
                locationStatus.text = "Filled from GPS (±${location.accuracy.toInt()} m)"
            }
        }
    }

    private fun validateAndSubmit() {
        val title = titleInput.text?.toString()?.trim().orEmpty()
        val lat = latInput.text?.toString()?.trim()?.toDoubleOrNull()
        val lon = lonInput.text?.toString()?.trim()?.toDoubleOrNull()

        titleLayout.error = if (title.isEmpty()) "Title is required" else null
        latLayout.error = if (lat == null || lat !in -90.0..90.0) "Latitude must be between -90 and 90" else null
        lonLayout.error = if (lon == null || lon !in -180.0..180.0) "Longitude must be between -180 and 180" else null
        if (title.isEmpty() || lat == null || lon == null || lat !in -90.0..90.0 || lon !in -180.0..180.0) return

        if (!NetworkMonitor.isOnline(requireContext())) {
            main.showErrorDialog("You're offline", "Adding a landmark needs an internet connection. Please try again when you're online.")
            return
        }
        vm.submit(title, lat, lon)
    }

    companion object {
        private const val KEY_CAMERA_URI = "camera_uri"
    }
}
