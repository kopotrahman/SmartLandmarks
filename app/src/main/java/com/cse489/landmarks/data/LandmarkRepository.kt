package com.cse489.landmarks.data

import android.content.Context
import com.cse489.landmarks.data.local.AppDatabase
import com.cse489.landmarks.data.local.LandmarkEntity
import com.cse489.landmarks.data.local.VisitEntity
import com.cse489.landmarks.data.local.VisitStatus
import com.cse489.landmarks.data.remote.ApiException
import com.cse489.landmarks.data.remote.ApiService
import com.cse489.landmarks.data.remote.LandmarkDto
import com.cse489.landmarks.data.remote.apiCall
import com.cse489.landmarks.work.SyncScheduler
import kotlinx.coroutines.flow.Flow
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File

/**
 * Single source of truth: Room holds everything, the UI only observes Room.
 * Network results (and WorkManager) write into Room.
 */
class LandmarkRepository(
    private val context: Context,
    val api: ApiService,
    db: AppDatabase
) {
    private val landmarkDao = db.landmarkDao()
    val visitDao = db.visitDao()

    val activeLandmarks: Flow<List<LandmarkEntity>> = landmarkDao.observeActive()
    val deletedLandmarks: Flow<List<LandmarkEntity>> = landmarkDao.observeDeleted()
    val recentVisits: Flow<List<VisitEntity>> = visitDao.observeRecent()
    val outstandingVisits: Flow<Int> = visitDao.observeOutstandingCount()
    val unnotifiedVisits: Flow<List<VisitEntity>> = visitDao.observeUnnotified()

    fun observeLandmark(id: Int): Flow<LandmarkEntity?> = landmarkDao.observe(id)

    /** Fetch from the API and overwrite the cache. On failure the cache is left untouched. */
    suspend fun refreshLandmarks(): Result<Int> = runCatching {
        val dtos = apiCall { api.getLandmarks() }
        val now = System.currentTimeMillis()
        val entities = dtos.mapNotNull { it.toEntity(now) }
        landmarkDao.replaceWithServerSnapshot(entities, now)
        entities.count { it.isActive }
    }

    /**
     * Save the visit locally (status QUEUED) and hand it to WorkManager.
     * Works the same online and offline: the worker only runs when a network is available.
     */
    suspend fun queueVisit(landmarkId: Int, title: String, lat: Double, lon: Double): Long {
        val id = visitDao.insert(
            VisitEntity(
                landmarkId = landmarkId,
                landmarkTitle = title,
                userLat = lat,
                userLon = lon,
                createdAt = System.currentTimeMillis()
            )
        )
        SyncScheduler.enqueue(context)
        return id
    }

    suspend fun retryVisit(localId: Long) {
        visitDao.requeue(localId)
        SyncScheduler.enqueue(context)
    }

    suspend fun markNotified(localId: Long) = visitDao.markNotified(localId)

    suspend fun createLandmark(title: String, lat: Double, lon: Double, image: File?): Result<String> =
        runCatching {
            val text = "text/plain".toMediaType()
            val imagePart = image?.let {
                MultipartBody.Part.createFormData(
                    "image", it.name, it.asRequestBody("image/jpeg".toMediaType())
                )
            }
            val res = apiCall {
                api.createLandmark(
                    title = title.toRequestBody(text),
                    lat = lat.toString().toRequestBody(text),
                    lon = lon.toString().toRequestBody(text),
                    image = imagePart
                )
            }
            if (res.id == null) throw ApiException(200, res.error, res.error ?: "Server did not return an id.")
            // Pick up the new landmark + its image path. If that fails, cache it ourselves so it still shows.
            refreshLandmarks().onFailure {
                res.id.toIntOrNull()?.let { newId ->
                    landmarkDao.upsertAll(
                        listOf(
                            LandmarkEntity(
                                id = newId, title = title, lat = lat, lon = lon, image = null,
                                score = 0.0, visitCount = 0, avgDistance = null,
                                isActive = true, updatedAt = System.currentTimeMillis()
                            )
                        )
                    )
                }
            }
            res.id
        }

    suspend fun deleteLandmark(id: Int): Result<Unit> = runCatching {
        val res = apiCall { api.deleteLandmark(id) }
        if (res.error != null) throw ApiException(200, res.error, res.error)
        landmarkDao.setActive(id, false, System.currentTimeMillis())
    }

    suspend fun restoreLandmark(id: Int): Result<Unit> = runCatching {
        val res = apiCall { api.restoreLandmark(id) }
        if (res.error != null) throw ApiException(200, res.error, res.error)
        landmarkDao.setActive(id, true, System.currentTimeMillis())
        refreshLandmarks()
        Unit
    }

    private fun LandmarkDto.toEntity(now: Long): LandmarkEntity? {
        val id = id ?: return null
        val lat = lat ?: return null
        val lon = lon ?: return null
        return LandmarkEntity(
            id = id,
            title = title?.takeIf { it.isNotBlank() } ?: "Landmark #$id",
            lat = lat,
            lon = lon,
            image = image,
            score = score ?: 0.0,
            visitCount = visitCount ?: 0,
            avgDistance = avgDistance,
            isActive = (isActive ?: 1) != 0,
            updatedAt = now
        )
    }
}
