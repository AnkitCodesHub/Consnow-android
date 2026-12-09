package com.Consnow.core.database.dao

import androidx.room.*
import com.Consnow.core.database.entity.PendingLockEvent

@Dao
interface PendingLockEventDao {

    @Insert
    suspend fun insert(event: PendingLockEvent): Long

    @Query("SELECT * FROM pending_lock_events WHERE synced = 0 ORDER BY occurredAt ASC")
    suspend fun getUnsynced(): List<PendingLockEvent>

    @Query("UPDATE pending_lock_events SET synced = 1 WHERE id = :id")
    suspend fun markSynced(id: Long)

    @Query("DELETE FROM pending_lock_events WHERE synced = 1")
    suspend fun deleteAllSynced()
}