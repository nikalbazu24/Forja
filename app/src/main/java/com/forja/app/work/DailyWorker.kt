package com.forja.app.work

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.forja.app.ForjaApp
import com.forja.app.MainActivity
import com.forja.app.R
import com.forja.app.domain.StreakRules
import kotlinx.coroutines.flow.first
import java.time.Duration
import java.time.LocalDateTime
import java.util.concurrent.TimeUnit

/** Corre cada día a las 20:00: cierra rachas, usa escudos y recuerda lo que falta marcar. */
class DailyWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val repo = (applicationContext as ForjaApp).repo
        repo.settleStreaks()
        runCatching { (applicationContext as ForjaApp).backup.let { b -> if (b.state.first().email != null) b.backupNow() } }
        if (!repo.settings.reminders.first()) return Result.success()
        val profile = repo.profile.first()
        val today = repo.today()
        val day = repo.dayFlow(today).first()
        val streak = repo.currentStreaks()
        val needsTrain = !StreakRules.isRestDay(today, profile.activeDays, day) && day?.trained != true
        val needsFood = day?.ateWell != true
        val text = when {
            needsTrain && streak.train > 0 -> "Tu racha de ${streak.train} días te espera. Aún estás a tiempo de entrenar hoy."
            needsTrain -> "Hoy es día de entrenamiento. Aunque sean 10 minutos, cuentan."
            needsFood -> "¿Comiste bien hoy? Márcalo para cuidar tu racha de alimentación."
            else -> null
        } ?: return Result.success()
        notify(applicationContext, text)
        return Result.success()
    }

    companion object {
        private const val CHANNEL = "forja_rachas"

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

        private fun notify(context: Context, text: String) {
            if (Build.VERSION.SDK_INT >= 33 &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) return
            val nm = context.getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "Recordatorios de racha", NotificationManager.IMPORTANCE_DEFAULT))
            val pi = PendingIntent.getActivity(
                context, 0, Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            val n = NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_launcher_mono)
                .setContentTitle("Forja")
                .setContentText(text)
                .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setContentIntent(pi)
                .setAutoCancel(true)
                .build()
            runCatching { NotificationManagerCompat.from(context).notify(1, n) }
        }
    }
}
