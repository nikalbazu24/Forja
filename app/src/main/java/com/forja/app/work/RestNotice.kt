package com.forja.app.work

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.forja.app.ForjaActivity
import com.forja.app.R

/** Cuenta regresiva del descanso en la barra de notificaciones y la pantalla bloqueada. No suena y se quita sola. */
object RestNotice {
    private const val CHANNEL = "forja_descanso"
    private const val ID = 4100

    fun show(context: Context, until: Long) {
        val nm = context.getSystemService(NotificationManager::class.java)
        if (!nm.areNotificationsEnabled()) return
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "Descanso entre series", NotificationManager.IMPORTANCE_LOW))
        val open = PendingIntent.getActivity(context, ID, Intent(context, ForjaActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP), PendingIntent.FLAG_IMMUTABLE)
        val n = NotificationCompat.Builder(context, CHANNEL).setSmallIcon(R.drawable.ic_launcher_mono).setContentTitle("Descansa").setContentText("Toca para volver a tu sesión").setLargeIcon(face(context))
            .setWhen(until).setUsesChronometer(true).setChronometerCountDown(true).setOngoing(true).setOnlyAlertOnce(true).setSilent(true)
            .setTimeoutAfter((until - System.currentTimeMillis()).coerceAtLeast(1000)).setVisibility(NotificationCompat.VISIBILITY_PUBLIC).setContentIntent(open).build()
        runCatching { nm.notify(ID, n) }
    }

    private var face: android.graphics.Bitmap? = null
    private var faceOf = ""
    private fun face(context: Context) = face.takeIf { faceOf == com.forja.app.ui.theme.Fx.look.toString() } ?: com.forja.app.ui.components.PudoArt.portrait(context, com.forja.app.domain.PudoMood.STRONG, 192).also { face = it; faceOf = com.forja.app.ui.theme.Fx.look.toString() }

    fun cancel(context: Context) = context.getSystemService(NotificationManager::class.java).cancel(ID)
}
