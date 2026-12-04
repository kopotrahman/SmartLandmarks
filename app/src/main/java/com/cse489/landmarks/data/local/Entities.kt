package com.cse489.landmarks.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "landmarks")
data class LandmarkEntity(
    @PrimaryKey val id: Int,
    val title: String,
    val lat: Double,
    val lon: Double,
    val image: String?,
    val score: Double,
    val visitCount: Int,
    val avgDistance: Double?,
    /** false = soft-deleted on the server (or missing from the latest fetch). */
    val isActive: Boolean,
    val updatedAt: Long
)

object VisitStatus {
    /** Saved locally, not yet sent (offline or waiting for WorkManager). */
    const val QUEUED = "QUEUED"
    /** Sent; server returned a job_id that we are polling. */
    const val PENDING = "PENDING"
    const val DONE = "DONE"
    const val FAILED = "FAILED"
}

@Entity(tableName = "visits")
data class VisitEntity(
    @PrimaryKey(autoGenerate = true) val localId: Long = 0,
    val landmarkId: Int,
    val landmarkTitle: String,
    val userLat: Double,
    val userLon: Double,
    val createdAt: Long,
    val status: String = VisitStatus.QUEUED,
    val jobId: Long? = null,
    val distance: Double? = null,
    val error: String? = null,
    val completedAt: Long? = null,
    /** Whether the user has been shown the final result (success/failure message). */
    val notified: Boolean = false
)
