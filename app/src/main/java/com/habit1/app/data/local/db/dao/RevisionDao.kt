package com.habit1.app.data.local.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.habit1.app.data.local.db.entity.RevisionItemEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface RevisionDao {
    @Query("SELECT * FROM revision_items ORDER BY is_completed ASC, due_date ASC, created_at DESC")
    fun observeAll(): Flow<List<RevisionItemEntity>>

    @Query("SELECT * FROM revision_items WHERE is_completed = 0 AND due_date <= :todayStr ORDER BY due_date ASC, created_at ASC")
    fun observeDueOnOrBefore(todayStr: String): Flow<List<RevisionItemEntity>>

    @Query("SELECT * FROM revision_items WHERE is_completed = 0 AND due_date <= :todayStr ORDER BY due_date ASC, created_at ASC")
    suspend fun getDueOnOrBefore(todayStr: String): List<RevisionItemEntity>

    @Query("SELECT * FROM revision_items WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): RevisionItemEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: RevisionItemEntity)

    @Query("DELETE FROM revision_items WHERE id = :id")
    suspend fun deleteById(id: String)
}
