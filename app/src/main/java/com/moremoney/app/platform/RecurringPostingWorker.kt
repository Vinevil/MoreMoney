package com.moremoney.app.platform

import android.content.Context
import android.database.sqlite.SQLiteDatabaseLockedException
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequest
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.moremoney.app.AppPreferences
import com.moremoney.app.data.LedgerRepository
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.first
import java.io.IOException
import java.time.Duration
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit

@EntryPoint
@InstallIn(SingletonComponent::class)
interface RecurringPostingDependencies {
    fun ledgerRepository(): LedgerRepository
    fun appPreferences(): AppPreferences
}

class RecurringPostingWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        val dependencies = EntryPointAccessors.fromApplication(applicationContext, RecurringPostingDependencies::class.java)
        val preferences = dependencies.appPreferences()
        val repository = dependencies.ledgerRepository()
        return try {
            if (preferences.settings.first().onboarded) {
                repository.processRecurring(includeDemo = false)
                PlatformWidgets.refreshFrom(applicationContext, repository, preferences)
            }
            Result.success()
        } catch (_: SQLiteDatabaseLockedException) {
            Result.retry()
        } catch (_: IOException) {
            Result.retry()
        }
    }

    companion object {
        private const val WORK_NAME = "post_local_recurring_entries"

        fun schedule(context: Context) {
            val now = ZonedDateTime.now()
            val nextDay = now.toLocalDate().plusDays(1).atTime(0, 15).atZone(now.zone)
            val delay = Duration.between(now, nextDay).toMillis()
            val request = PeriodicWorkRequest.Builder(RecurringPostingWorker::class.java, 1, TimeUnit.DAYS)
                .setInitialDelay(delay, TimeUnit.MILLISECONDS)
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}
