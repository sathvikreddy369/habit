package com.habit1.app.data.repository

import android.content.Context
import android.net.Uri
import com.habit1.app.data.backup.BackupCrypto
import com.habit1.app.data.backup.BackupExportSummary
import com.habit1.app.data.backup.BackupExporter
import com.habit1.app.data.backup.BackupImporter
import com.habit1.app.data.backup.BackupPreviewInfo
import com.habit1.app.data.backup.BackupRestoreSummary
import com.habit1.app.data.backup.BackupValidationResult
import com.habit1.app.data.backup.BackupValidator
import com.habit1.app.data.backup.RestoreMode
import com.habit1.app.data.backup.model.BackupEnvelopeDto
import com.habit1.app.data.local.db.AppDatabase
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.ByteArrayOutputStream
import java.io.InputStream

class BackupRepositoryImpl(
    private val context: Context,
    private val database: AppDatabase,
    private val exporter: BackupExporter,
    private val importer: BackupImporter,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) : BackupRepository {

    private val jsonParser = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    @Volatile
    private var cachedEnvelope: BackupEnvelopeDto? = null

    override suspend fun exportBackup(uri: Uri): Result<BackupExportSummary> =
        exportBackup(uri, passphrase = null)

    override suspend fun exportBackup(uri: Uri, passphrase: String?): Result<BackupExportSummary> = withContext(ioDispatcher) {
        try {
            val outputStream = context.contentResolver.openOutputStream(uri)
                ?: return@withContext Result.failure(IllegalStateException("Unable to open output stream for URI: $uri"))

            if (passphrase.isNullOrBlank()) {
                val summary = exporter.exportToStream(outputStream)
                Result.success(summary)
            } else {
                val baos = ByteArrayOutputStream()
                val summary = exporter.exportToStream(baos)
                val encryptedJson = BackupCrypto.encrypt(baos.toString("UTF-8"), passphrase)
                outputStream.use { os ->
                    os.write(encryptedJson.toByteArray(Charsets.UTF_8))
                    os.flush()
                }
                Result.success(summary)
            }
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    override suspend fun isEncryptedBackup(uri: Uri): Boolean = withContext(ioDispatcher) {
        try {
            val raw = readRawText(uri) ?: return@withContext false
            BackupCrypto.isEncryptedBackup(raw)
        } catch (_: Exception) {
            false
        }
    }

    override suspend fun inspectBackup(uri: Uri): Result<BackupPreviewInfo> =
        inspectBackup(uri, passphrase = null)

    override suspend fun inspectBackup(uri: Uri, passphrase: String?): Result<BackupPreviewInfo> = withContext(ioDispatcher) {
        try {
            val envelope = readAndParseEnvelope(uri, passphrase).getOrElse {
                cachedEnvelope = null
                return@withContext Result.failure(it)
            }

            val existingHabitIds = database.habitDao().getAllHabitsList().map { it.id }.toSet()
            val existingGoalIds = database.dailyGoalDao().getAllGoalsList().map { it.id }.toSet()
            val existingRecordKeys = database.habitRecordDao().getAllRecordsList().map {
                Pair(it.habitId, it.date)
            }.toSet()

            when (val result = BackupValidator.validate(envelope, existingHabitIds, existingGoalIds, existingRecordKeys)) {
                is BackupValidationResult.Valid -> {
                    cachedEnvelope = envelope
                    Result.success(result.preview)
                }
                is BackupValidationResult.Invalid -> {
                    cachedEnvelope = null
                    Result.failure(IllegalStateException(result.error.message))
                }
            }
        } catch (t: Throwable) {
            cachedEnvelope = null
            Result.failure(t)
        }
    }

    override suspend fun restoreBackup(uri: Uri, mode: RestoreMode): Result<BackupRestoreSummary> = withContext(ioDispatcher) {
        try {
            val envelope = cachedEnvelope ?: readAndParseEnvelope(uri).getOrElse { return@withContext Result.failure(it) }
            restoreBackup(envelope, mode)
        } catch (t: Throwable) {
            cachedEnvelope = null
            Result.failure(t)
        }
    }

    override suspend fun restoreBackup(envelope: BackupEnvelopeDto, mode: RestoreMode): Result<BackupRestoreSummary> = withContext(ioDispatcher) {
        try {
            val existingHabitIds = database.habitDao().getAllHabitsList().map { it.id }.toSet()
            val existingGoalIds = database.dailyGoalDao().getAllGoalsList().map { it.id }.toSet()
            val existingRecordKeys = database.habitRecordDao().getAllRecordsList().map {
                Pair(it.habitId, it.date)
            }.toSet()

            when (val validation = BackupValidator.validate(envelope, existingHabitIds, existingGoalIds, existingRecordKeys)) {
                is BackupValidationResult.Valid -> {
                    val summary = importer.restore(envelope, mode)
                    cachedEnvelope = null
                    Result.success(summary)
                }
                is BackupValidationResult.Invalid -> {
                    cachedEnvelope = null
                    Result.failure(IllegalStateException(validation.error.message))
                }
            }
        } catch (t: Throwable) {
            cachedEnvelope = null
            Result.failure(t)
        }
    }

    private fun readRawText(uri: Uri): String? {
        val inputStream = context.contentResolver.openInputStream(uri) ?: return null
        val bytes = inputStream.use { stream ->
            readStreamWithLimit(stream, BackupValidator.MAX_FILE_SIZE_BYTES)
        }
        return String(bytes, Charsets.UTF_8)
    }

    private fun readAndParseEnvelope(uri: Uri, passphrase: String? = null): Result<BackupEnvelopeDto> {
        return try {
            val rawText = readRawText(uri)
                ?: return Result.failure(IllegalStateException("Unable to open input stream for selected backup file."))
            val jsonString = if (BackupCrypto.isEncryptedBackup(rawText)) {
                if (passphrase.isNullOrBlank()) {
                    return Result.failure(IllegalArgumentException("Backup is encrypted. Please enter your passphrase."))
                }
                BackupCrypto.decrypt(rawText, passphrase).getOrElse {
                    return Result.failure(it)
                }
            } else {
                rawText
            }
            val envelope = try {
                jsonParser.decodeFromString<BackupEnvelopeDto>(jsonString)
            } catch (jsonEx: Exception) {
                return Result.failure(IllegalArgumentException("Selected file is not a valid Habit1 backup archive (must be a valid JSON backup)."))
            }
            Result.success(envelope)
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    private fun readStreamWithLimit(inputStream: InputStream, maxBytes: Long): ByteArray {
        val buffer = ByteArray(8192)
        val baos = ByteArrayOutputStream()
        var totalRead = 0L
        var bytesRead: Int

        while (inputStream.read(buffer).also { bytesRead = it } != -1) {
            totalRead += bytesRead
            if (totalRead > maxBytes) {
                throw IllegalStateException("File size exceeds maximum limit of ${maxBytes / (1024 * 1024)} MB.")
            }
            baos.write(buffer, 0, bytesRead)
        }
        return baos.toByteArray()
    }
}
