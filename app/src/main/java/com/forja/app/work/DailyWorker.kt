package com.forja.app.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.forja.app.ForjaApp
import kotlinx.coroutines.flow.first
import java.time.Duration
import java.time.LocalDateTime
import java.util.concurrent.TimeUnit

/** Corre una vez al día: cierra rachas, usa escudos, respalda y repone los avisos. */
class DailyWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val repo = (applicationContext as ForjaApp).repo
        repo.settleStreaks()
        runCatching { (applicationContext as ForjaApp).backup.let { b -> if (b.state.first().email != null) b.backupNow() } }
        // Los avisos se agendan aparte (Reminders); esto los repone por si el sistema los borró.
        runCatching { Reminders.schedule(applicationContext) }
        return Result.success()
    }

    companion object {
        fun schedule(context: Context) {
            val now = LocalDateTime.now()
            var next = now.withHour(20).withMinute(0).withSecond(0).withNano(0)
            if (!next.isAfter(now)) next = next.plusDays(1)
            val delay = Duration.between(now, next).toMinutes()
            val request = PeriodicWorkRequestBuilder<DailyWorker>(1, TimeUnit.DAYS)
                .setInitialDelay(delay, TimeUnit.MINUTES)
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork("forja_daily", ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}
