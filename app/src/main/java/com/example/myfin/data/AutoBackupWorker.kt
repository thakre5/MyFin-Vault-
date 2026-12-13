package com.example.myfin.data

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.documentfile.provider.DocumentFile
import androidx.work.*
import com.example.myfin.MainActivity
import com.example.myfin.R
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
            val resolvedPassphrase = securityManager.resolveAutoBackupPassphrase(profile.dateOfBirth)
            if (resolvedPassphrase == null) {
                Log.w(TAG, "Auto-backup skipped: missing encryption passphrase or Recovery DOB.")
                notifyMissingPassphrase()
                return@withContext Result.failure(workDataOf("error" to "MISSING_PASSPHRASE"))
            }
            val (backupKey, modeName) = resolvedPassphrase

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

            // Rolling retention: cache lastModified() once per file before sorting to avoid O(N log N) SAF queries
            val existingAutoBackups = rootDir.listFiles()
                .filter { it.isFile && (it.name?.startsWith("MyFin_AutoBackup_") == true) }
                .map { file -> Triple(file, file.lastModified(), file.name.orEmpty()) }
                .sortedWith(
                    compareByDescending<Triple<DocumentFile, Long, String>> { it.second }
                        .thenByDescending { it.third }
                )
                .map { it.first }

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

    private fun notifyMissingPassphrase() {
        val hasPermission = ContextCompat.checkSelfPermission(
            applicationContext,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) return

        ReminderScheduler.createNotificationChannels(applicationContext)
        val launchIntent = Intent(applicationContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            applicationContext,
            NOTIFICATION_ID_MISSING_KEY,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(applicationContext, ReminderScheduler.CHANNEL_ID_REMINDERS)
            .setSmallIcon(R.drawable.ic_stat_myfin_vault)
            .setContentTitle("Weekly Auto-Backup Paused")
            .setContentText("Set a Recovery DOB or Restore Key in Settings to resume encrypted auto-backups.")
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()

        runCatching {
            NotificationManagerCompat.from(applicationContext).notify(NOTIFICATION_ID_MISSING_KEY, notification)
        }
    }

    companion object {
        private const val TAG = "AutoBackupWorker"
        private const val WORK_NAME = "MyFinWeeklyAutoBackup"
        private const val NOTIFICATION_ID_MISSING_KEY = 1003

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
