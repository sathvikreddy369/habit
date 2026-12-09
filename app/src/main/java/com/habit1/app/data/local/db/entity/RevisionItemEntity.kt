package com.habit1.app.data.local.db.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Date-based reminder or spaced-repetition revision item.
 * - One-time date reminder ([isSpacedRepetition] = false): due on [dueDate], marked completed on check.
 * - Spaced-repetition item ([isSpacedRepetition] = true): advances stages 0 (+3d) -> 1 (+7d) -> 2 (+21d) -> 3 (Mastered).
 */
@Entity(tableName = "revision_items")
data class RevisionItemEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: String,

    @ColumnInfo(name = "title")
    val title: String,

    @ColumnInfo(name = "note")
    val note: String? = null,

    @ColumnInfo(name = "habit_id")
    val habitId: String? = null,

    /** ISO-8601 YYYY-MM-DD due date. */
    @ColumnInfo(name = "due_date")
    val dueDate: String,

    @ColumnInfo(name = "is_spaced_repetition")
    val isSpacedRepetition: Boolean = false,

    /** 0 = initial (+3d), 1 = +7d, 2 = +21d, 3 = mastered/completed. */
    @ColumnInfo(name = "stage")
    val stage: Int = 0,

    @ColumnInfo(name = "is_completed")
    val isCompleted: Boolean = false,

    @ColumnInfo(name = "created_at")
    val createdAt: Long = System.currentTimeMillis(),

    @ColumnInfo(name = "completed_at")
    val completedAt: Long? = null
)
