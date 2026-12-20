package com.cse489.landmarks.ui

import android.location.Location
import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.cse489.landmarks.LandmarkApp
import com.cse489.landmarks.R
import com.cse489.landmarks.data.local.VisitEntity
import com.cse489.landmarks.data.local.VisitStatus
import com.cse489.landmarks.data.remote.ApiException
import com.cse489.landmarks.data.remote.userMessage
import com.cse489.landmarks.ui.activity.ActivityFragment
import com.cse489.landmarks.ui.add.AddFragment
import com.cse489.landmarks.ui.list.LandmarksFragment
import com.cse489.landmarks.ui.map.MapFragment
import com.cse489.landmarks.util.Formatters
import com.cse489.landmarks.util.LocationHelper
import com.cse489.landmarks.util.NetworkMonitor
import com.cse489.landmarks.work.SyncScheduler
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import kotlinx.coroutines.launch
import java.io.IOException

class MainActivity : AppCompatActivity() {

    private val repo by lazy { (application as LandmarkApp).repository }
    private val landmarksVm: LandmarksViewModel by viewModels()

    private lateinit var bottomNav: BottomNavigationView
    private lateinit var offlineBanner: TextView
    private lateinit var root: View

    private var pendingLocationCallback: ((Location?) -> Unit)? = null
    private var wasOnline = true

    private val locationPermission =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
            val callback = pendingLocationCallback
            pendingLocationCallback = null
            if (result.values.any { it }) {
                if (callback != null) fetchLocation(callback)
            } else {
                showErrorDialog("Location permission needed", "Allow location access to visit landmarks and auto-fill coordinates.")
                callback?.invoke(null)
            }
        }

    private val tabs = linkedMapOf(
        R.id.nav_map to "map",
        R.id.nav_landmarks to "landmarks",
        R.id.nav_activity to "activity",
        R.id.nav_add to "add"
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        root = findViewById(R.id.root)
        offlineBanner = findViewById(R.id.offlineBanner)
        bottomNav = findViewById(R.id.bottomNav)
        setSupportActionBar(findViewById<MaterialToolbar>(R.id.toolbar))

        bottomNav.setOnItemSelectedListener { showTab(it.itemId); true }
        if (savedInstanceState == null) {
            showTab(R.id.nav_map) // first menu item is already selected
        } else {
            updateTitle(bottomNav.selectedItemId)
        }

        observeConnectivity()
        observeVisitResults()
        observeRefreshErrors()
    }

    // ---------------- Navigation (show/hide keeps map + scroll state) ----------------

    private fun showTab(itemId: Int) {
        val tag = tabs[itemId] ?: return
        val fm = supportFragmentManager
        val tx = fm.beginTransaction().setReorderingAllowed(true)
        tabs.values.forEach { t ->
            if (t != tag) fm.findFragmentByTag(t)?.let { tx.hide(it) }
        }
        val existing = fm.findFragmentByTag(tag)
        if (existing == null) tx.add(R.id.container, createFragment(tag), tag) else tx.show(existing)
        tx.commit()
        updateTitle(itemId)
    }

    private fun createFragment(tag: String): Fragment = when (tag) {
        "map" -> MapFragment()
        "landmarks" -> LandmarksFragment()
        "activity" -> ActivityFragment()
        else -> AddFragment()
    }

    private fun updateTitle(itemId: Int) {
        supportActionBar?.title = when (itemId) {
            R.id.nav_landmarks -> "Landmarks"
            R.id.nav_activity -> "Visit History"
            R.id.nav_add -> "Add / View"
            else -> "Smart Landmarks"
        }
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.main_menu, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == R.id.action_refresh) {
            landmarksVm.refresh()
            SyncScheduler.enqueue(this)
            return true
        }
        return super.onOptionsItemSelected(item)
    }

    // ---------------- Shared actions used by the fragments ----------------

    /** Asks for permission if needed, then returns a location (or null) to [onResult]. */
    fun withLocation(onResult: (Location?) -> Unit) {
        if (LocationHelper.hasPermission(this)) {
            fetchLocation(onResult)
        } else {
            pendingLocationCallback = onResult
            locationPermission.launch(LocationHelper.PERMISSIONS)
        }
    }

    private fun fetchLocation(onResult: (Location?) -> Unit) {
        lifecycleScope.launch { onResult(LocationHelper.currentLocation(this@MainActivity)) }
    }

    /** Visit flow: GPS -> save locally -> WorkManager sends + polls in the background. */
    fun visitLandmark(landmarkId: Int, title: String) {
        snackbar("Getting your location…")
        withLocation { location ->
            if (location == null) {
                showErrorDialog(
                    "Location unavailable",
                    "Could not get your current location. Turn on GPS/location services and try again."
                )
                return@withLocation
            }
            lifecycleScope.launch {
                repo.queueVisit(landmarkId, title, location.latitude, location.longitude)
                if (NetworkMonitor.isOnline(this@MainActivity)) {
                    snackbar("Visit to \"$title\" sent. Waiting for the server to calculate the distance…")
                } else {
                    snackbar("You're offline. Visit to \"$title\" is queued and will sync automatically.")
                }
            }
        }
    }

    fun confirmDelete(landmarkId: Int, title: String) {
        MaterialAlertDialogBuilder(this)
            .setTitle("Delete landmark?")
            .setMessage("\"$title\" will be hidden (soft delete). You can restore it from the Add / View tab.")
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Delete") { _, _ ->
                lifecycleScope.launch {
                    repo.deleteLandmark(landmarkId)
                        .onSuccess {
                            Snackbar.make(root, "\"$title\" deleted", Snackbar.LENGTH_LONG)
                                .setAnchorView(bottomNav)
                                .setAction("Undo") { restoreLandmark(landmarkId, title) }
                                .show()
                        }
                        .onFailure { showError(it, "Could not delete") }
                }
            }
            .show()
    }

    fun restoreLandmark(landmarkId: Int, title: String) {
        lifecycleScope.launch {
            repo.restoreLandmark(landmarkId)
                .onSuccess { snackbar("\"$title\" restored") }
                .onFailure { showError(it, "Could not restore") }
        }
    }

    /** The new pin may be far from the current map view, so offer to jump to it. */
    fun showLandmarkCreated(id: String, lat: Double, lon: Double) {
        Snackbar.make(root, "Landmark created (id $id)", Snackbar.LENGTH_LONG)
            .setAnchorView(bottomNav)
            .setAction("View on map") {
                landmarksVm.mapFocus.value = lat to lon
                bottomNav.selectedItemId = R.id.nav_map
            }
            .show()
    }

    fun snackbar(message: String) {
        Snackbar.make(root, message, Snackbar.LENGTH_LONG).setAnchorView(bottomNav).show()
    }

    fun showError(error: Throwable, title: String = "Something went wrong") {
        val extra = if (error is ApiException && error.isInvalidKey) "\n\nSet your key in ApiConfig.kt and rebuild." else ""
        showErrorDialog(title, error.userMessage() + extra)
    }

    fun showErrorDialog(title: String, message: String) {
        if (isFinishing || isDestroyed) return
        MaterialAlertDialogBuilder(this)
            .setTitle(title)
            .setMessage(message)
            .setPositiveButton("OK", null)
            .show()
    }

    // ---------------- Observers ----------------

    private fun observeConnectivity() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                NetworkMonitor.observe(this@MainActivity).collect { online ->
                    offlineBanner.visibility = if (online) View.GONE else View.VISIBLE
                    if (online && !wasOnline) {
                        Toast.makeText(this@MainActivity, "Back online — syncing…", Toast.LENGTH_SHORT).show()
                        landmarksVm.refresh()
                        SyncScheduler.enqueue(this@MainActivity)
                    }
                    wasOnline = online
                }
            }
        }
    }

    /** Shows success/failure once per finished visit job (also after an app restart). */
    private fun observeVisitResults() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                repo.unnotifiedVisits.collect { finished ->
                    finished.forEach { visit ->
                        repo.markNotified(visit.localId)
                        showVisitResult(visit)
                    }
                }
            }
        }
    }

    private fun showVisitResult(visit: VisitEntity) {
        if (visit.status == VisitStatus.DONE) {
            Snackbar.make(
                root,
                "Visited \"${visit.landmarkTitle}\" — distance ${Formatters.distance(visit.distance)}",
                Snackbar.LENGTH_LONG
            ).setAnchorView(bottomNav).show()
        } else {
            showErrorDialog(
                "Visit failed",
                "\"${visit.landmarkTitle}\": ${visit.error ?: "Unknown error"}\n\nYou can retry it from the Activity tab."
            )
        }
    }

    private fun observeRefreshErrors() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                landmarksVm.errors.collect { error ->
                    if (error is IOException) {
                        snackbar("Offline — showing saved landmarks.")
                    } else {
                        showError(error, "Could not load landmarks")
                    }
                }
            }
        }
    }
}
