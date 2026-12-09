package com.habit1.app.domain.reminder

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.habit1.app.HabitApplication
import com.habit1.app.data.local.db.AppDatabase
import com.habit1.app.data.local.db.entity.RevisionItemEntity
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(application = HabitApplication::class, sdk = [34])
class RevisionAndMigration8To9Test {

    private lateinit var context: HabitApplication
    private lateinit var db: AppDatabase

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = AppDatabase.buildInMemoryDatabase(context)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun spacedRepetition_advancesStages3d7d21dAndCompletes() {
        val today = LocalDate.of(2026, 12, 9)
        val initial = RevisionItemEntity(
            id = "rev-1",
            title = "OS Deadlocks",
            dueDate = "2026-12-09",
            isSpacedRepetition = true,
            stage = 0
        )

        val afterStage0 = RevisionScheduleCalculator.completeOrAdvance(initial, today)
        assertFalse(afterStage0.isCompleted)
        assertEquals(1, afterStage0.stage)
        assertEquals("2026-12-16", afterStage0.dueDate)

        val afterStage1 = RevisionScheduleCalculator.completeOrAdvance(afterStage0, LocalDate.of(2026, 12, 16))
        assertFalse(afterStage1.isCompleted)
        assertEquals(2, afterStage1.stage)
        assertEquals("2027-01-06", afterStage1.dueDate)

        val afterStage2 = RevisionScheduleCalculator.completeOrAdvance(afterStage1, LocalDate.of(2027, 1, 6))
        assertTrue(afterStage2.isCompleted)
        assertEquals(3, afterStage2.stage)
    }

    @Test
    fun oneTimeDateReminder_completesImmediatelyAndDaoFiltersDue() = runBlocking {
        val dao = db.revisionDao()
        dao.upsert(
            RevisionItemEntity(
                id = "due-today",
                title = "Submit form",
                dueDate = "2026-12-09",
                isSpacedRepetition = false
            )
        )
        dao.upsert(
            RevisionItemEntity(
                id = "future-item",
                title = "Exam fee",
                dueDate = "2026-12-15",
                isSpacedRepetition = false
            )
        )

        val due = dao.getDueOnOrBefore("2026-12-09")
        assertEquals(1, due.size)
        assertEquals("due-today", due.first().id)

        val completed = RevisionScheduleCalculator.completeOrAdvance(due.first(), LocalDate.of(2026, 12, 9))
        assertTrue(completed.isCompleted)
        dao.upsert(completed)

        assertTrue(dao.getDueOnOrBefore("2026-12-09").isEmpty())
    }

    @Test
    fun migration8To9_createsRevisionItemsTable() {
        val dbFile = File(context.cacheDir, "migration_8_9_test.db").apply {
            if (exists()) delete()
        }
        val helper: SupportSQLiteOpenHelper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbFile.absolutePath)
                .callback(object : SupportSQLiteOpenHelper.Callback(8) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL("CREATE TABLE IF NOT EXISTS `habits` (`id` TEXT NOT NULL PRIMARY KEY, `name` TEXT NOT NULL)")
                    }
                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )
        val sqliteDb = helper.writableDatabase
        AppDatabase.MIGRATION_8_9.migrate(sqliteDb)

        sqliteDb.insert(
            "revision_items",
            SQLiteDatabase.CONFLICT_ABORT,
            ContentValues().apply {
                put("id", "rev-mig-1")
                put("title", "Pay exam fee")
                put("due_date", "2026-12-15")
                put("is_spaced_repetition", 0)
                put("stage", 0)
                put("is_completed", 0)
                put("created_at", 1000L)
            }
        )
        sqliteDb.query("SELECT title, due_date, is_completed FROM revision_items WHERE id = 'rev-mig-1'").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("Pay exam fee", c.getString(0))
            assertEquals("2026-12-15", c.getString(1))
            assertEquals(0, c.getInt(2))
        }
        helper.close()
        dbFile.delete()
    }
}
