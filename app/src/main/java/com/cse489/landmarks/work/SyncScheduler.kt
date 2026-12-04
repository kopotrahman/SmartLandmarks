package com.cse489.landmarks.work

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit

object SyncScheduler {
    const val UNIQUE_WORK = "visit_sync"

    /**
     * One unique chain of VisitSyncWorker runs. It:
     *  - waits for connectivity (NetworkType.CONNECTED),
     *  - survives app restarts (WorkManager persists it),
     *  - retries with exponential backoff.
     * APPEND_OR_REPLACE makes sure a visit added while a run is already in progress
     * still gets picked up by a follow-up run.
     */
    fun enqueue(context: Context) {
        val request = OneTimeWorkRequestBuilder<VisitSyncWorker>()
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()
            )
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 10, TimeUnit.SECONDS)
            .addTag(UNIQUE_WORK)
            .build()

        WorkManager.getInstance(context)
            .enqueueUniqueWork(UNIQUE_WORK, ExistingWorkPolicy.APPEND_OR_REPLACE, request)
    }
}
