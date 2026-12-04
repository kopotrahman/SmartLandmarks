package com.cse489.landmarks.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
abstract class LandmarkDao {

    @Query("SELECT * FROM landmarks WHERE isActive = 1")
    abstract fun observeActive(): Flow<List<LandmarkEntity>>

    @Query("SELECT * FROM landmarks WHERE isActive = 0 ORDER BY updatedAt DESC")
    abstract fun observeDeleted(): Flow<List<LandmarkEntity>>

    @Query("SELECT * FROM landmarks WHERE id = :id")
    abstract fun observe(id: Int): Flow<LandmarkEntity?>

    @Upsert
    abstract suspend fun upsertAll(items: List<LandmarkEntity>)

    @Query("UPDATE landmarks SET isActive = 0, updatedAt = :now WHERE isActive = 1 AND id NOT IN (:keepIds)")
    abstract suspend fun deactivateAllExcept(keepIds: List<Int>, now: Long)

    @Query("UPDATE landmarks SET isActive = 0, updatedAt = :now WHERE isActive = 1")
    abstract suspend fun deactivateAll(now: Long)

    @Query("UPDATE landmarks SET isActive = :active, updatedAt = :now WHERE id = :id")
    abstract suspend fun setActive(id: Int, active: Boolean, now: Long)

    /** Replace the cache with a fresh server snapshot. Anything not returned is treated as deleted. */
    @Transaction
    open suspend fun replaceWithServerSnapshot(items: List<LandmarkEntity>, now: Long) {
        upsertAll(items)
        val activeIds = items.filter { it.isActive }.map { it.id }
        if (activeIds.isEmpty()) deactivateAll(now) else deactivateAllExcept(activeIds, now)
    }
}

@Dao
interface VisitDao {

    @Insert
    suspend fun insert(visit: VisitEntity): Long

    @Update
    suspend fun update(visit: VisitEntity)

    @Query("SELECT * FROM visits ORDER BY createdAt DESC LIMIT 200")
    fun observeRecent(): Flow<List<VisitEntity>>

    @Query("SELECT * FROM visits WHERE status = :status ORDER BY createdAt ASC")
    suspend fun byStatus(status: String): List<VisitEntity>

    @Query("SELECT COUNT(*) FROM visits WHERE status IN ('QUEUED', 'PENDING')")
    fun observeOutstandingCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM visits WHERE status IN ('QUEUED', 'PENDING')")
    suspend fun outstandingCount(): Int

    @Query("SELECT * FROM visits WHERE notified = 0 AND status IN ('DONE', 'FAILED') ORDER BY completedAt ASC")
    fun observeUnnotified(): Flow<List<VisitEntity>>

    @Query("UPDATE visits SET notified = 1 WHERE localId = :localId")
    suspend fun markNotified(localId: Long)

    @Query("UPDATE visits SET status = 'QUEUED', error = NULL, jobId = NULL, notified = 0, completedAt = NULL WHERE localId = :localId")
    suspend fun requeue(localId: Long)
}
