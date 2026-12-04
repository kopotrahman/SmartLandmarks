package com.cse489.landmarks.work

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.cse489.landmarks.LandmarkApp
import com.cse489.landmarks.data.local.VisitEntity
import com.cse489.landmarks.data.local.VisitStatus
import com.cse489.landmarks.data.remote.ApiException
import com.cse489.landmarks.data.remote.VisitRequest
import com.cse489.landmarks.data.remote.apiCall
import com.google.gson.JsonParseException
import kotlinx.coroutines.delay
import java.io.IOException

/**
 * One background mechanism for both requirements:
 *  1. Drain the offline queue: QUEUED visits -> POST visit_landmark -> PENDING (with job_id)
 *  2. Poll get_job_status for PENDING jobs until done/failed, then write the distance to Room.
 * The UI observes Room, so results appear automatically.
 */
class VisitSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    private val repo = (appContext as LandmarkApp).repository
    private val dao = repo.visitDao
    private val api = repo.api

    override suspend fun doWork(): Result {
        Log.d(TAG, "Run #$runAttemptCount")
        return try {
            submitQueuedVisits()
            val stillPending = pollPendingJobs()
            if (stillPending) Result.retry() else Result.success()
        } catch (e: IOException) {
            Log.w(TAG, "Network problem, will retry with backoff", e)
            Result.retry()
        } catch (e: ApiException) {
            if (e.httpCode >= 500) Result.retry() else Result.success()
        }
    }

    /** Step 1: send every QUEUED visit and store the job_id. */
    private suspend fun submitQueuedVisits() {
        for (visit in dao.byStatus(VisitStatus.QUEUED)) {
            try {
                val res = apiCall {
                    api.visitLandmark(VisitRequest(visit.landmarkId, visit.userLat, visit.userLon))
                }
                if (res.jobId != null) {
                    dao.update(visit.copy(status = VisitStatus.PENDING, jobId = res.jobId, error = null))
                } else {
                    fail(visit, res.error ?: "Server did not return a job_id.")
                }
            } catch (e: ApiException) {
                if (e.httpCode >= 500) throw e // transient: retry the whole run later
                // 400/403/404 will not fix themselves by retrying.
                fail(visit, e.message ?: "Visit rejected (HTTP ${e.httpCode}).")
            } catch (e: JsonParseException) {
                fail(visit, "Unexpected response from the server.")
            }
        }
    }

    /**
     * Step 2: poll every PENDING job every 2 s for up to ~60 s inside this run.
     * Returns true if some jobs are still pending (the worker then asks WorkManager to retry).
     */
    private suspend fun pollPendingJobs(): Boolean {
        var anyCompleted = false
        val deadline = System.currentTimeMillis() + POLL_WINDOW_MS

        while (true) {
            val pending = dao.byStatus(VisitStatus.PENDING)
            if (pending.isEmpty()) break

            for (visit in pending) {
                val jobId = visit.jobId
                if (jobId == null) {
                    dao.update(visit.copy(status = VisitStatus.QUEUED)) // never got a job; resend
                    continue
                }
                try {
                    val res = apiCall { api.getJobStatus(jobId) }
                    when (res.status?.lowercase()) {
                        "done" -> {
                            dao.update(
                                visit.copy(
                                    status = VisitStatus.DONE,
                                    distance = res.distance,
                                    completedAt = System.currentTimeMillis()
                                )
                            )
                            anyCompleted = true
                        }
                        "failed", "error" -> fail(visit, res.error ?: "The server could not process this visit.")
                        else -> Unit // still "pending"
                    }
                } catch (e: ApiException) {
                    if (e.httpCode >= 500) throw e
                    fail(visit, e.message ?: "Job lookup failed (HTTP ${e.httpCode}).")
                } catch (e: JsonParseException) {
                    fail(visit, "Unexpected job status response from the server.")
                }
            }

            if (dao.byStatus(VisitStatus.QUEUED).isNotEmpty()) submitQueuedVisits()
            if (dao.byStatus(VisitStatus.PENDING).isEmpty()) break
            if (System.currentTimeMillis() > deadline) {
                if (anyCompleted) repo.refreshLandmarks()
                return true
            }
            delay(POLL_INTERVAL_MS) // suspends the worker coroutine, never the UI thread
        }

        // Scores/visit counts change after a visit, so refresh the cached landmarks.
        if (anyCompleted) repo.refreshLandmarks()
        return false
    }

    private suspend fun fail(visit: VisitEntity, message: String) {
        dao.update(
            visit.copy(
                status = VisitStatus.FAILED,
                error = message,
                completedAt = System.currentTimeMillis()
            )
        )
    }

    companion object {
        private const val TAG = "VisitSyncWorker"
        private const val POLL_INTERVAL_MS = 2_000L
        private const val POLL_WINDOW_MS = 60_000L
    }
}
