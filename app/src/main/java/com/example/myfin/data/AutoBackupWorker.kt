package com.example.myfin.data

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import androidx.work.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.security.GeneralSecurityException
import java.text.SimpleDateFormat
import java.util.*
import java.util.concurrent.TimeUnit

class AutoBackupWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        var createdFile: DocumentFile? = null
        try {
            val db = AppDatabase.getDatabase(applicationContext)
            val dao = db.budgetDao()
            val profile = dao.getUserProfileDirect() ?: return@withContext Result.success()

            if (!profile.autoBackupEnabled || profile.autoBackupTreeUri.isNullOrBlank()) {
                return@withContext Result.success()
            }

            val treeUri = Uri.parse(profile.autoBackupTreeUri)
            val rootDir = DocumentFile.fromTreeUri(applicationContext, treeUri)
                ?: return@withContext Result.failure()

            if (!rootDir.canWrite()) return@withContext Result.failure()

            val securityManager = SecurityManager(applicationContext)
            val (backupKey, modeName) = securityManager.resolveAutoBackupPassphrase(profile.dateOfBirth)
                ?: return@withContext Result.failure()

            val plainJson = VaultBackupManager.buildFullBackupJson(dao, profile).toString()
            val keyMode = if (modeName == "DOB") BackupKeyMode.DOB else BackupKeyMode.CUSTOM
            val jsonPayload = VaultBackupManager.encryptBackupJson(plainJson, backupKey, keyMode)
            val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val existingNames = rootDir.listFiles().mapNotNull { it.name }.toSet()
            var fileName = "MyFin_AutoBackup_$timestamp.json"
            if (fileName in existingNames) {
                fileName = "MyFin_AutoBackup_${timestamp}_${System.currentTimeMillis() % 1000}.json"
            }
            val backupFile = rootDir.createFile("application/json", fileName)
                ?: return@withContext Result.failure()
            createdFile = backupFile

            val written = applicationContext.contentResolver.openOutputStream(backupFile.uri)?.use { os ->
                os.write(jsonPayload.toByteArray(Charsets.UTF_8))
                os.flush()
                true
            } ?: false

            if (!written) {
                runCatching { backupFile.delete() }
                return@withContext Result.failure()
            }

            // Rolling retention: prune only after the new backup has been completely written and flushed
            val existingAutoBackups = rootDir.listFiles()
                .filter { it.isFile && (it.name?.startsWith("MyFin_AutoBackup_") == true) }
                .sortedWith(
                    compareByDescending<DocumentFile> { it.lastModified() }
                        .thenByDescending { it.name.orEmpty() }
                )

            existingAutoBackups.drop(5).forEach { oldFile ->
                if (oldFile.uri != backupFile.uri) {
                    runCatching { oldFile.delete() }
                }
            }

            dao.updateLastAutoBackupTimestamp(System.currentTimeMillis())
            Result.success()
        } catch (_: SecurityException) {
            runCatching { createdFile?.delete() }
            Result.failure()
        } catch (_: IllegalArgumentException) {
            runCatching { createdFile?.delete() }
            Result.failure()
        } catch (_: GeneralSecurityException) {
            runCatching { createdFile?.delete() }
            Result.failure()
        } catch (e: Exception) {
            e.printStackTrace()
            runCatching { createdFile?.delete() }
            Result.retry()
        }
    }

    companion object {
        private const val WORK_NAME = "MyFinWeeklyAutoBackup"

        fun scheduleWeekly(context: Context) {
            val request = PeriodicWorkRequestBuilder<AutoBackupWorker>(7, TimeUnit.DAYS)
                .setConstraints(
                    Constraints.Builder()
                        .setRequiresBatteryNotLow(true)
                        .setRequiresStorageNotLow(true)
                        .build()
                )
                .build()

            WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request
            )
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context.applicationContext).cancelUniqueWork(WORK_NAME)
        }
    }
}
