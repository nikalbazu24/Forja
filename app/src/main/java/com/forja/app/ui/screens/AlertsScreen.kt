package com.forja.app.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.forja.app.LocalRepo
import com.forja.app.data.AlertPrefs
import com.forja.app.data.Profile
import com.forja.app.ui.components.*
import com.forja.app.ui.theme.Fx
import com.forja.app.work.Alert
import com.forja.app.work.Reminders
import com.forja.app.work.alertTones
import kotlinx.coroutines.launch

@Composable
fun AlertsScreen(onBack: () -> Unit) {
    val repo = LocalRepo.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val on by repo.settings.reminders.collectAsState(initial = true)
    val prefs by repo.settings.alerts.collectAsState(initial = AlertPrefs())
    val profile by repo.profile.collectAsState(initial = Profile())
    fun save(a: AlertPrefs) = scope.launch { repo.settings.setAlerts(a); Reminders.schedule(context.applicationContext) }

    ScreenScaffold("Avisos", onBack) {
        ForjaCard { SwitchRow("Recibir avisos", on, "Máximo 3 al día, sin contar tus clases") { v -> scope.launch { repo.settings.setReminders(v); Reminders.schedule(context.applicationContext) } } }
        if (!on) return@ScreenScaffold
        // Si Android los tiene bloqueados, aquí se nota y se arregla: antes la app parecía avisar y no llegaba nada.
        var allowed by remember { mutableStateOf(true) }
        androidx.lifecycle.compose.LifecycleResumeEffect(Unit) { allowed = androidx.core.app.NotificationManagerCompat.from(context).areNotificationsEnabled(); onPauseOrDispose { } }
        if (!allowed) ForjaCard(border = Fx.Danger) {
            Text("Android tiene bloqueados los avisos", style = MaterialTheme.typography.titleMedium)
            Text("Actívalos en los ajustes del teléfono y vuelve aquí.", style = MaterialTheme.typography.bodyMedium, color = Fx.Soft)
            Spacer(Modifier.height(12.dp))
            PrimaryButton("Abrir ajustes", Modifier.fillMaxWidth(), ink = true) {
                runCatching { context.startActivity(android.content.Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, context.packageName)) }
            }
        }
        Text("¿Cómo quieres que te hable?", style = MaterialTheme.typography.titleLarge)
        Chips(alertTones, listOf(alertTones[prefs.tone.coerceIn(0, 3)])) { save(prefs.copy(tone = alertTones.indexOf(it))) }
        listOf(Alert.PLAN, Alert.STREAK, Alert.FOOD).forEach { k ->
            val (t, b) = Reminders.sample(k, prefs.tone, profile.name)
            ForjaCard(color = Fx.Surface2) { Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) { Column(Modifier.weight(1f)) {
                Text("${k.label} · ${when (k) { Alert.PLAN -> prefs.morning; Alert.STREAK -> prefs.evening; else -> prefs.food }}", style = MaterialTheme.typography.labelSmall, color = Fx.Sub)
                Text(t, style = MaterialTheme.typography.titleSmall)
                Text(b, style = MaterialTheme.typography.bodyMedium, color = Fx.Soft)
            }; com.forja.app.ui.components.Pudo(Reminders.pudo(k), Modifier.size(76.dp)) } }
        }
        SecondaryButton("Enviarme uno de prueba", Modifier.fillMaxWidth()) {
            val (t, b) = Reminders.sample(Alert.PLAN, prefs.tone, profile.name)
            Reminders.notify(context, Alert.PLAN, t, b, "hoy", listOf("Ver rutina" to "open:hoy"))
        }
        SectionTitle("A qué hora")
        SecondaryButton("Rutina del día: ${prefs.morning}", Modifier.fillMaxWidth(), icon = Icons.Rounded.Schedule) { pickTime(context, prefs.morning) { save(prefs.copy(morning = it)) } }
        SecondaryButton("Racha en riesgo: ${prefs.evening}", Modifier.fillMaxWidth(), icon = Icons.Rounded.Schedule) { pickTime(context, prefs.evening) { save(prefs.copy(evening = it)) } }
        SecondaryButton("Comida: ${prefs.food}", Modifier.fillMaxWidth(), icon = Icons.Rounded.Schedule) { pickTime(context, prefs.food) { save(prefs.copy(food = it)) } }
        SectionTitle("Qué avisos quieres")
        ForjaCard {
            Alert.entries.forEach { a -> SwitchRow(a.label, a.name !in prefs.off, a.sub) { v -> save(prefs.copy(off = if (v) prefs.off - a.name else prefs.off + a.name)) } }
        }
        Text("Nunca repite la misma frase dos veces seguidas. Algunos teléfonos retrasan los avisos para ahorrar batería: si te pasa, saca a Forja del ahorro de batería en los ajustes de Android.", style = MaterialTheme.typography.bodySmall, color = Fx.Sub)
    }
}
