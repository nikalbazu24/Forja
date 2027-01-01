package com.forja.app.work

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.forja.app.domain.PudoMood
import com.forja.app.ui.components.PudoArt
import com.forja.app.ForjaApp
import com.forja.app.ForjaActivity
import com.forja.app.R
import com.forja.app.data.AlertPrefs
import com.forja.app.data.SessionType
import com.forja.app.domain.InjuryRules
import com.forja.app.domain.StreakRules
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/** Pantalla que pidió abrir una notificación. "hoy" = lo que toca hoy; "corta" = la versión express. */
object DeepLink {
    const val EXTRA = "forja_route"
    var route by mutableStateOf<String?>(null)
    /** Pestaña principal que se debe mostrar. */
    var tab by mutableStateOf<Int?>(null)
}

enum class Alert(val label: String, val sub: String) {
    PLAN("Rutina del día", "En la mañana, con lo que te toca"),
    CLASS("Clases", "Una hora antes de cada clase"),
    STREAK("Racha en riesgo", "En la tarde, solo si aún no entrenas"),
    GROUP("Racha del grupo", "En la tarde, si tu entrenamiento puede salvar el día"),
    FOOD("Comida", "En la noche, y se responde ahí mismo"),
    MEASURE("Medidas", "Cuando toca volver a medirte"),
    INJURY("Molestias", "Todos los días, mientras siga activa"),
    MONTH("Resumen del mes", "El primer día de cada mes"),
}

val alertTones = listOf("Animoso", "Bromista", "Exigente", "Tranquilo")

/** Textos en la voz de Pudo: para cada aviso, frases por tono (animoso, bromista, exigente, tranquilo). Cada una es "título|texto". */
private object Phrases {
    val rest = listOf(
        listOf("Hoy se descansa, y también cuenta|El músculo crece mientras duermes. Yo ya empecé."),
        listOf("Día oficial de no hacer sentadillas|Tus piernas mandan saludos. Una caminata y quedamos bien."),
        listOf("Descanso planificado|Es parte del plan. Duerme bien y mañana con todo."),
        listOf("Hoy toca descansar|Un paseo suave o un estiramiento te van a caer bien."),
    )
    val plan = listOf(
        listOf("¿Vamos? Ya calenté|{t}: {d}.", "Hoy toca {t}|{d}. ¡Vamos a cerrar este día con todo!", "¡Arriba! Te espera {t}|{d}. Tu yo de la noche te lo va a agradecer.", "{n}, hoy se forja: {t}|{d}. Paso a paso, que tú puedes."),
        listOf("{t} reservó hora contigo para hoy|{d}. No la dejes plantada.", "Spoiler de hoy: {t}|{d}. El final es que quedas feliz y transpirado.", "Las pesas preguntaron por ti|{t}. {d}. Les dije que ibas."),
        listOf("{t}. Hoy.|{d}. Está en tu plan, se cumple.", "Tu tarea de hoy: {t}|{d}. Sin negociar contigo mismo.", "Nada se construye solo|Hoy {t}. {d}."),
        listOf("Hoy es día de {t}|{d}. A tu ritmo.", "Cuando puedas, te espera {t}|{d}. También hay versión corta.", "Un momento para ti: {t}|{d}. Respira y empieza suave."),
    )
    val sport = listOf(
        listOf("¡Hoy hay {t}!|A jugar con todo. Márcalo cuando vuelvas."), listOf("Hoy {t}: calienta esas rodillas|Prometo no preguntar el marcador. Bueno, sí."),
        listOf("{t} hoy|Llega a la hora, calienta y juega en serio."), listOf("Hoy tienes {t}|Disfrútalo, también suma a tu racha."),
    )
    val cls = listOf(
        listOf("{t} en una hora|Lleva agua y toalla. ¡Hoy la clase es tuya!", "¡Se viene {t}!|A las {h}. Prepárate, que vas a salir volando."),
        listOf("{t} te está guardando puesto|A las {h}. Llega antes que las excusas.", "Alerta de transpiración a las {h}|Es {t}. Camiseta de repuesto recomendada."),
        listOf("{t} a las {h}|Sal a tiempo. Lleva agua y toalla.", "Una hora para {t}|Come algo ligero y ve."),
        listOf("En una hora tienes {t}|Buen momento para tomar agua y prepararte con calma.", "{t} a las {h}|Te va a hacer bien salir un rato."),
    )
    val streak = listOf(
        listOf("Aún alcanzas|Son las {h} y tu racha de {s} sigue viva. Con 10 minutos basta.", "Tu racha de {s} sigue viva|Con 10 minutos la mantienes encendida. ¡Tú puedes!", "¡Todavía hay tiempo!|{s} de racha y un ratito para cuidarla.", "Falta poquito para cerrar el día|Una versión corta y la llama sigue."),
        listOf("Mis cachitos siguen prendidos|{s} de racha. Dame 10 minutos y no se apagan.", "{s} de racha te miran fijo|Haz 10 minutos y aquí no pasó nada.", "La llama pide leña|Con una versión corta se conforma, te lo juro.", "Tu racha escribió: ¿estás?|Visto a las {h}. Respóndele con 10 minutos."),
        listOf("Quedan pocas horas|{s} de trabajo. 10 minutos los protegen.", "No la cortes hoy|{s} no se regalan. Versión corta y listo.", "Decide ahora|10 minutos o empezar de cero."),
        listOf("Todavía hay tiempo|10 minutos suaves bastan. Si hoy no se puede, está bien.", "Tu racha está tranquila, esperando|Una caminata corta también cuenta.", "Un cierre suave para el día|Muévete un poco y a descansar."),
    )
    val start = listOf(
        listOf("¿Encendemos una racha hoy?|Con 10 minutos ya empiezas. ¡Hoy es buen día!"), listOf("Hay una llama buscando dueño|10 minutos y es tuya."),
        listOf("Día 1 es hoy|10 minutos. Mañana será día 2."), listOf("Un pequeño comienzo|10 minutos suaves para volver a moverte."),
    )
    val group = listOf(
        listOf("{s} con {g}|{f} para que hoy cuente, y a ti te toca. ¡Una versión corta también suma!", "{g} te espera|{f} para sumar el día. ¡Tú puedes!"),
        listOf("{g} mira el reloj|{f} para que hoy cuente. Mis cachitos dicen que eres tú.", "{s} de racha y un puesto vacío|{f}. Hasta una versión corta sirve."),
        listOf("{s} con {g}|{f} para cumplir hoy. Te toca a ti.", "Tu grupo cuenta contigo|{f} para cerrar el día. Versión corta y listo."),
        listOf("{s} con {g}|{f} para que hoy cuente. Si puedes, una versión suave ayuda.", "{g} sigue en marcha|{f} para sumar el día. Sin presión: también tienen comodín."),
    )
    /** Varios días sin verte: invita a volver, sin retar. */
    val miss = listOf(
        listOf("Se me apagaron los cachitos|¿Los prendemos? Volvamos con 10 minutos suaves.", "Te guardé el puesto|Cuando quieras empezamos de nuevo, poco a poco."),
        listOf("Mis cachitos están fríos|Dame 10 minutos y los prendemos. Ya tengo la banda puesta.", "Ya le conté todo a las pesas|Ahora faltas tú. Empezamos suave."),
        listOf("Hora de volver|10 minutos hoy. Mañana será más fácil.", "Retomamos hoy|Versión corta. Lo importante es empezar."),
        listOf("Aquí sigo|Cuando puedas, una versión suave de 10 minutos.", "Sin apuro|Volver también se hace poco a poco."),
    )
    val food = listOf(
        listOf("¿Cómo comiste hoy?|Un toque y listo. ¡Vas armando tu mes!", "¡Cerremos el día!|Marca cómo comiste y a descansar.", "Un segundo para tu comida de hoy|Cada día marcado te muestra cómo vas."),
        listOf("Confiesa: ¿ensalada o hamburguesa?|Prometo no contarle a nadie.", "El refrigerador no quiso declarar|Mejor cuéntame tú: ¿cómo comiste?", "Informe gastronómico del día|Sin juicios, solo datos y un poco de curiosidad."),
        listOf("Registra tu comida de hoy|Lo que no se anota no se mejora.", "Falta un dato: tu comida|Un toque. Ahora.", "Cierra el día completo|Marca cómo comiste."),
        listOf("¿Cómo te fue con la comida?|Sea lo que sea, anotarlo ya ayuda.", "Antes de descansar|Cuéntame cómo comiste hoy.", "Un registro sin culpas|Sano, más o menos o chatarra: todo sirve."),
    )
    val measure = listOf(
        listOf("¡A ver esos cambios!|Pasaron {w} semanas desde tu última evaluación."), listOf("La cinta métrica te extraña|{w} semanas sin verse. Es hora del reencuentro."),
        listOf("Toca medirse|Van {w} semanas. Sin datos no hay progreso."), listOf("Buen momento para medirte|Han pasado {w} semanas. Hazlo cuando puedas."),
    )
    val injury = listOf(
        listOf("¿Cómo va {z}?|Cuéntame y ajustamos juntos tu rutina."), listOf("Aquí Forja llamando a {z}, ¿me copian?|Dime si ya dejó de reclamar."),
        listOf("Reporte pendiente: {z}|Lo necesito para ajustar tu carga."), listOf("¿Cómo sigue {z}?|Sin apuro. Lo primero es que te recuperes."),
    )
    val month = listOf(
        listOf("¡Tu mes en Forja está listo!|Mira cómo comiste, cuánto entrenaste y tu meta para este mes."), listOf("Llegó el resumen del mes|Con todo lo que hiciste y hasta lo que te comiste."),
        listOf("Balance del mes|Revisa tus números y elige una meta para este."), listOf("Un mes más contigo|Mira con calma cómo te fue."),
    )
}

/** Programa y envía los avisos. Cada aviso se agenda para su próxima hora y se vuelve a agendar al sonar. */
object Reminders {
    private const val CHANNEL = "forja_avisos"
    private const val MAX_PER_DAY = 3
    private const val FIRE = "com.forja.app.FIRE"
    private const val ACT = "com.forja.app.ACT"

    private fun time(s: String, def: LocalTime) = runCatching { LocalTime.parse(s) }.getOrDefault(def)

    suspend fun schedule(context: Context) {
        val app = context.applicationContext as ForjaApp
        val on = app.repo.settings.reminders.first()
        val a = app.repo.settings.alerts.first()
        fun at(kind: Alert, t: LocalTime) {
            val now = LocalDateTime.now()
            var next = LocalDate.now().atTime(t)
            if (!next.isAfter(now)) next = next.plusDays(1)
            set(context, kind, 0, if (on && kind.name !in a.off) next else null)
        }
        at(Alert.PLAN, time(a.morning, LocalTime.of(7, 30)))
        at(Alert.STREAK, time(a.evening, LocalTime.of(20, 0)))
        at(Alert.FOOD, time(a.food, LocalTime.of(21, 30)))
        at(Alert.MONTH, LocalTime.of(10, 30)); at(Alert.INJURY, LocalTime.of(12, 30)); at(Alert.MEASURE, LocalTime.of(13, 0))
        // La próxima clase (hoy o en los próximos 7 días), una hora antes.
        val p = app.repo.profile.first()
        val now = LocalDateTime.now()
        val next = (0L..7L).asSequence().flatMap { d -> val day = LocalDate.now().plusDays(d); p.classesOn(day).asSequence().map { day.atStartOfDay().plusMinutes(it.minuteOfDay.toLong() - 60) } }.firstOrNull { it.isAfter(now) }
        set(context, Alert.CLASS, 0, if (on && Alert.CLASS.name !in a.off) next else null)
    }

    private fun set(context: Context, kind: Alert, extra: Int, at: LocalDateTime?) {
        val am = context.getSystemService(AlarmManager::class.java)
        val pi = PendingIntent.getBroadcast(
            context, 1000 + kind.ordinal * 10 + extra, Intent(context, AlertReceiver::class.java).setAction(FIRE).putExtra("kind", kind.name),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        if (at == null) am.cancel(pi)
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(), pi)
    }

    /** Elige una frase distinta a la última de ese aviso. */
    private fun phrase(context: Context, key: String, bank: List<List<String>>, tone: Int): Pair<String, String> {
        val list = bank[tone.coerceIn(0, bank.lastIndex)]
        val sp = context.getSharedPreferences("forja_avisos", Context.MODE_PRIVATE)
        val lastOne = sp.getInt("last_$key", -1)
        val i = list.indices.filter { it != lastOne || list.size == 1 }.random()
        sp.edit().putInt("last_$key", i).apply()
        return list[i].substringBefore("|") to list[i].substringAfter("|")
    }

    private fun allowedToday(context: Context): Boolean {
        val sp = context.getSharedPreferences("forja_avisos", Context.MODE_PRIVATE)
        val today = LocalDate.now().toEpochDay()
        val n = if (sp.getLong("day", 0) == today) sp.getInt("count", 0) else 0
        if (n >= MAX_PER_DAY) return false
        sp.edit().putLong("day", today).putInt("count", n + 1).apply()
        return true
    }

    /** Ejemplo para la pantalla de avisos. */
    fun sample(kind: Alert, tone: Int, name: String): Pair<String, String> {
        val bank = when (kind) {
            Alert.PLAN -> Phrases.plan; Alert.CLASS -> Phrases.cls; Alert.STREAK -> Phrases.streak; Alert.FOOD -> Phrases.food
            Alert.MEASURE -> Phrases.measure; Alert.INJURY -> Phrases.injury; Alert.MONTH -> Phrases.month; Alert.GROUP -> Phrases.group
        }
        val s = bank[tone.coerceIn(0, 3)].first()
        val v = mapOf("t" to if (kind == Alert.CLASS) "Body Pump" else "piernas y glúteos", "d" to "7 ejercicios, 50 minutos", "h" to if (kind == Alert.CLASS) "19:00" else "20:00", "s" to "12 días", "w" to "4", "z" to "la rodilla", "g" to "Los de siempre", "f" to "Falta una persona", "n" to name.ifBlank { "Vamos" })
        return fill(s.substringBefore("|"), v) to fill(s.substringAfter("|"), v)
    }

    private fun fill(t: String, v: Map<String, String>): String {
        var o = t
        v.forEach { (k, x) -> o = o.replace("{$k}", x) }
        return o.replaceFirstChar { it.uppercase() }
    }

    /** El aviso del grupo lo pide la sincronización, que sabe cómo va el día. */
    suspend fun fireGroup(context: Context, g: com.forja.app.data.TeamGroup) {
        if (!allowedToday(context)) return
        val a = (context.applicationContext as ForjaApp).repo.settings.alerts.first(); val n = g.need - g.trained
        val (t, b) = phrase(context, "group", Phrases.group, a.tone)
        val v = mapOf("s" to com.forja.app.domain.GroupRules.days(g.streak), "g" to g.name, "f" to if (n == 1) "Falta una persona" else "Faltan $n personas")
        notify(context, Alert.GROUP, fill(t, v), fill(b, v), "grupo", listOf("Versión corta" to "open:corta"))
    }

    private class Msg(val key: String, val bank: List<List<String>>, val vars: Map<String, String>, val route: String, val actions: List<Pair<String, String>> = emptyList(), val pudo: PudoMood? = null)

    /** El Pudo de cada aviso. */
    fun pudo(kind: Alert): PudoMood = when (kind) {
        Alert.PLAN, Alert.CLASS, Alert.MEASURE -> PudoMood.READY; Alert.STREAK, Alert.GROUP -> PudoMood.WATCH
        Alert.FOOD -> PudoMood.FOOD; Alert.INJURY -> PudoMood.CARE; Alert.MONTH -> PudoMood.PROUD
    }

    /** Revisa si el aviso aún tiene sentido y lo envía. */
    suspend fun fire(context: Context, kind: Alert) {
        val app = context.applicationContext as ForjaApp
        runCatching { com.forja.app.widget.WidgetUpdater.updateAll(context) }
        val repo = app.repo
        val a: AlertPrefs = repo.settings.alerts.first()
        if (!repo.settings.onboarded.first() || !repo.settings.reminders.first() || kind.name in a.off) return
        val p = repo.profile.first()
        val today = repo.today()
        val day = repo.dayFlow(today).first()
        val streak = repo.currentStreaks()
        if (kind in setOf(Alert.PLAN, Alert.CLASS, Alert.STREAK) && com.forja.app.domain.InjuryRules.stopsAll(repo.activeInjuries.first())) return
        val r = repo.resolvedToday()
        val rest = StreakRules.isRestDay(today, p.activeDays, day)
        val msg: Msg? = when (kind) {
            Alert.PLAN -> when {
                day?.trained == true -> null
                r.day?.sport != null -> Msg("sport", Phrases.sport, mapOf("t" to r.day!!.sport!!.label.lowercase()), "inicio")
                r.day != null -> {
                    val n = r.day.warmup.size + r.day.main.size + r.day.cooldown.size
                    val extra = r.classes.firstOrNull()?.let { " Y a las ${it.time}, ${it.name}" } ?: ""
                    Msg("plan", Phrases.plan, mapOf("t" to r.day.title.lowercase(), "d" to "$n ejercicios, ${r.day.estimatedMinutes} minutos$extra", "n" to p.name.ifBlank { "Vamos" }), "hoy", listOf("Ver rutina" to "open:hoy", "Mover a otro día" to "open:cambiar"))
                }
                r.classes.isNotEmpty() -> Msg("plan", Phrases.plan, mapOf("t" to r.classes.first().name, "d" to "Clase a las ${r.classes.first().time}", "n" to p.name.ifBlank { "Vamos" }), "classes")
                rest && today.dayOfWeek.value == 7 -> Msg("rest", Phrases.rest, emptyMap(), "inicio", pudo = PudoMood.REST)   // el descanso solo se avisa el domingo
                else -> null
            }
            Alert.CLASS -> {
                val now = LocalTime.now().toSecondOfDay() / 60
                r.classes.firstOrNull { it.minuteOfDay in (now + 1)..(now + 75) }?.let { c ->
                    Msg("class", Phrases.cls, mapOf("t" to c.name, "h" to c.time), "classes", listOf("Ver clase" to "open:classes", "Hoy no puedo" to "skip:${c.id}"))
                }
            }
            Alert.STREAK -> if (rest || day?.trained == true) null else {
                val s = streak.train
                val acts = listOf("Hacer versión corta" to "open:corta", "Ya entrené" to "trained")
                if (s > 0) Msg("streak", Phrases.streak, mapOf("s" to if (s == 1) "1 día" else "$s días", "h" to a.evening), "corta", acts)
                else if (repo.pudoNow() == PudoMood.MISS) Msg("miss", Phrases.miss, emptyMap(), "corta", acts, PudoMood.MISS)
                else Msg("start", Phrases.start, emptyMap(), "corta", acts, PudoMood.READY)
            }
            Alert.FOOD -> if (day != null && (day.foodLevel > 0 || day.ateWell)) null
                else Msg("food", Phrases.food, emptyMap(), "comida", listOf("Sano" to "food:1", "Más o menos" to "food:2", "Chatarra" to "food:3"))
            Alert.MEASURE -> {
                val last = repo.measures.first().lastOrNull()
                val passed = last?.let { today.toEpochDay() - it.epochDay } ?: 0
                val due = repo.settings.measureWeeks.first() * 7
                // El día justo y, si no te mides, una vez por semana.
                if (last != null && passed >= due && (passed - due) % 7 == 0L) Msg("measure", Phrases.measure, mapOf("w" to "${passed / 7}"), "measures?add=true", listOf("Agregar" to "open:measures?add=true")) else null
            }
            Alert.INJURY -> repo.activeInjuries.first().firstOrNull { InjuryRules.due(it, today.toEpochDay()) }?.let { i ->
                Msg("injury", Phrases.injury, mapOf("z" to InjuryRules.label(i)), "injury", listOf("Responder" to "open:injury"))
            }
            Alert.MONTH -> if (today.dayOfMonth == 1 && repo.sessionsBetween(today.minusMonths(1), today.minusDays(1)).isNotEmpty()) Msg("month", Phrases.month, emptyMap(), "diary?tab=1&back=1") else null
            Alert.GROUP -> null   // lo envía fireGroup
        }
        if (msg == null || (kind != Alert.CLASS && kind != Alert.INJURY && !allowedToday(context))) return
        val (t, b) = phrase(context, msg.key, msg.bank, a.tone)
        notify(context, kind, fill(t, msg.vars), fill(b, msg.vars), msg.route, msg.actions, msg.pudo ?: pudo(kind))
    }

    private fun open(context: Context, route: String, code: Int): PendingIntent = PendingIntent.getActivity(
        context, code, Intent(context, ForjaActivity::class.java).setAction("forja.open.$route").putExtra(DeepLink.EXTRA, route).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    fun notify(context: Context, kind: Alert, title: String, text: String, route: String, actions: List<Pair<String, String>> = emptyList(), mood: PudoMood = pudo(kind)) {
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel(CHANNEL, "Avisos de Forja", NotificationManager.IMPORTANCE_DEFAULT))
        val id = 200 + kind.ordinal
        val b = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_launcher_mono).setColor(com.forja.app.ui.theme.Fx.look.day.ring)
            .setContentTitle(title).setContentText(text).setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(open(context, route, 2000 + kind.ordinal * 10)).setAutoCancel(true)
            .setLargeIcon(PudoArt.portrait(context, mood))
        actions.forEachIndexed { i, (label, act) ->
            val code = 2001 + kind.ordinal * 10 + i
            val pi = if (act.startsWith("open:")) open(context, act.removePrefix("open:"), code) else PendingIntent.getBroadcast(
                context, code, Intent(context, AlertReceiver::class.java).setAction(ACT).putExtra("act", act).putExtra("nid", id),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            b.addAction(0, label, pi)
        }
        runCatching { NotificationManagerCompat.from(context).notify(id, b.build()) }
    }

    /** Botones que se responden desde la misma notificación, sin abrir la app. */
    suspend fun act(context: Context, act: String) {
        val repo = (context.applicationContext as ForjaApp).repo
        when {
            act.startsWith("food:") -> repo.setFood(act.removePrefix("food:").toInt())
            act == "trained" -> repo.logSession(SessionType.GYM, "Entrenamiento", repo.profile.first().minutesPerSession, 6, "")
            act.startsWith("skip:") -> repo.saveClassPlans { l -> l.map { if (it.id == act.removePrefix("skip:")) it.copy(skips = (it.skips + repo.today().toEpochDay()).takeLast(20)) else it } }
        }
    }

    fun handle(context: Context, intent: Intent, done: () -> Unit) {
        val app = context.applicationContext as ForjaApp
        app.appScope.launch {
            runCatching {
                when (intent.action) {
                    FIRE -> Alert.entries.firstOrNull { it.name == intent.getStringExtra("kind") }?.let { fire(context, it) }
                    ACT -> {
                        NotificationManagerCompat.from(context).cancel(intent.getIntExtra("nid", 0))
                        act(context, intent.getStringExtra("act").orEmpty())
                    }
                }
            }
            runCatching { schedule(context) }
            done()
        }
    }
}

class AlertReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val r = goAsync()
        Reminders.handle(context.applicationContext, intent) { r.finish() }
    }
}

/** Al reiniciar el teléfono, actualizar la app o cambiar la hora, se vuelven a agendar los avisos. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action !in setOf(Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED, Intent.ACTION_TIMEZONE_CHANGED, Intent.ACTION_TIME_CHANGED)) return
        val r = goAsync()
        Reminders.handle(context.applicationContext, Intent()) { r.finish() }
    }
}
