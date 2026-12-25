package com.forja.app.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.forja.app.ForjaApp
import java.util.concurrent.TimeUnit

/** Actualiza los datos del reloj durante el día, si Android lo permite y diste ese permiso. */
class HealthWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val hub = (applicationContext as ForjaApp).repo.health
        runCatching { if (hub.source.background()) hub.sync() }
        return Result.success()
    }

    companion object {
        fun schedule(context: Context) { runCatching { WorkManager.getInstance(context).enqueueUniquePeriodicWork("forja_health", ExistingPeriodicWorkPolicy.KEEP, PeriodicWorkRequestBuilder<HealthWorker>(3, TimeUnit.HOURS).build()) } }
        fun cancel(context: Context) { runCatching { WorkManager.getInstance(context).cancelUniqueWork("forja_health") } }
    }
}
