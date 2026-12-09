package com.habit1.app.platform.reminder

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import com.habit1.app.data.repository.BackupRepository
import com.habit1.app.platform.receiver.AlarmReceiver
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

interface AutoBackupScheduler {
    fun scheduleWeeklyBackup(zoneId: ZoneId = ZoneId.systemDefault())
    fun cancelWeeklyBackup()
}

/**
 * Battery-conscious weekly local backup scheduler using inexact AlarmManager alarms
 * and SAF directory tree permissions. Retains the most recent 5 auto-backup files.
 */
class AlarmManagerAutoBackupScheduler(
    private val context: Context
) : AutoBackupScheduler {

    companion object {
        const val AUTO_BACKUP_REQUEST_CODE = 889900
        val AUTO_BACKUP_URI: Uri = Uri.parse("habit1://autobackup")
        const val MAX_RETAINED_BACKUPS = 5

        suspend fun executeAutoBackupToTree(
            context: Context,
            treeUriString: String,
            backupRepository: BackupRepository
        ): Result<Unit> {
            return try {
                val treeUri = Uri.parse(treeUriString)
                val treeDocId = DocumentsContract.getTreeDocumentId(treeUri)
                val parentDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, treeDocId)
                val filename = "habit1_auto_backup_${LocalDate.now()}.json"

                val newFileUri = DocumentsContract.createDocument(
                    context.contentResolver,
                    parentDocUri,
                    "application/json",
                    filename
                ) ?: return Result.failure(IllegalStateException("Could not create auto-backup file"))

                val exportResult = backupRepository.exportBackup(newFileUri)
                if (exportResult.isSuccess) {
                    pruneOldAutoBackups(context, treeUri, treeDocId)
                }
                exportResult.map { Unit }
            } catch (t: Throwable) {
                Result.failure(t)
            }
        }

        private fun pruneOldAutoBackups(context: Context, treeUri: Uri, treeDocId: String) {
            try {
                val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, treeDocId)
                val autoFiles = mutableListOf<Pair<String, Uri>>()
                context.contentResolver.query(
                    childrenUri,
                    arrayOf(
                        DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                        DocumentsContract.Document.COLUMN_DISPLAY_NAME
                    ),
                    null,
                    null,
                    null
                )?.use { cursor ->
                    while (cursor.moveToNext()) {
                        val docId = cursor.getString(0) ?: continue
                        val name = cursor.getString(1) ?: continue
                        if (name.startsWith("habit1_auto_backup_") && name.endsWith(".json")) {
                            autoFiles.add(name to DocumentsContract.buildDocumentUriUsingTree(treeUri, docId))
                        }
                    }
                }
                if (autoFiles.size > MAX_RETAINED_BACKUPS) {
                    autoFiles.sortedBy { it.first }
                        .dropLast(MAX_RETAINED_BACKUPS)
                        .forEach { (_, uri) ->
                            DocumentsContract.deleteDocument(context.contentResolver, uri)
                        }
                }
            } catch (_: Exception) {
                // Best-effort pruning
            }
        }
    }

    private val alarmManager: AlarmManager =
        context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    override fun scheduleWeeklyBackup(zoneId: ZoneId) {
        cancelWeeklyBackup()
        val now = LocalDateTime.now(zoneId)
        val nextRun = now.plusDays(7).with(LocalTime.of(2, 30))
        val triggerEpochMillis = nextRun.atZone(zoneId).toInstant().toEpochMilli()

        val intent = Intent(context, AlarmReceiver::class.java).apply {
            action = AlarmReceiver.ACTION_AUTO_BACKUP
            data = AUTO_BACKUP_URI
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            AUTO_BACKUP_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerEpochMillis, pendingIntent)
    }

    override fun cancelWeeklyBackup() {
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            action = AlarmReceiver.ACTION_AUTO_BACKUP
            data = AUTO_BACKUP_URI
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            AUTO_BACKUP_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pendingIntent != null) {
            alarmManager.cancel(pendingIntent)
            pendingIntent.cancel()
        }
    }
}
