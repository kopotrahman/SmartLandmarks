package com.cse489.landmarks

import android.app.Application
import com.cse489.landmarks.data.LandmarkRepository
import com.cse489.landmarks.data.local.AppDatabase
import com.cse489.landmarks.data.remote.ApiClient
import com.cse489.landmarks.work.SyncScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.osmdroid.config.Configuration
import java.io.File

class LandmarkApp : Application() {

    /** Simple manual dependency injection. */
    val repository: LandmarkRepository by lazy {
        LandmarkRepository(this, ApiClient.service, AppDatabase.get(this))
    }

    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()

        // osmdroid: identify the app to the tile server and keep the tile cache in app storage.
        Configuration.getInstance().apply {
            userAgentValue = packageName
            osmdroidBasePath = File(cacheDir, "osmdroid")
            osmdroidTileCache = File(cacheDir, "osmdroid/tiles")
        }

        // After a restart, make sure any queued/pending visits get processed.
        appScope.launch {
            if (repository.visitDao.outstandingCount() > 0) SyncScheduler.enqueue(this@LandmarkApp)
        }
    }
}
