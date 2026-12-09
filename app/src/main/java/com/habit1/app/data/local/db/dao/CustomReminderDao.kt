package com.habit1.app.data.local.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.habit1.app.data.local.db.entity.CustomReminderEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface CustomReminderDao {
    @Query("SELECT * FROM custom_reminders ORDER BY created_at DESC")
    fun getAllFlow(): Flow<List<CustomReminderEntity>>

    @Query("SELECT * FROM custom_reminders WHERE is_enabled = 1")
    suspend fun getEnabledList(): List<CustomReminderEntity>

    @Query("SELECT * FROM custom_reminders WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): CustomReminderEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(reminder: CustomReminderEntity)

    @Query("UPDATE custom_reminders SET is_enabled = :enabled WHERE id = :id")
    suspend fun setEnabled(id: String, enabled: Boolean)

    @Query("DELETE FROM custom_reminders WHERE id = :id")
    suspend fun deleteById(id: String)
}
