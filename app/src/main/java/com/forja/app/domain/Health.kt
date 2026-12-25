package com.forja.app.domain

import com.forja.app.data.DayEntry
import com.forja.app.data.ForjaJson
import com.forja.app.data.HealthDay
import com.forja.app.data.Profile
import com.forja.app.data.SessionEntry
import com.forja.app.data.SessionType
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlin.math.roundToInt

/** Lo que se puede traer del reloj. Cada parte se pide por separado. */
enum class HealthPart(val label: String, val sub: String) {
    SLEEP("Sueño", "Llena tu chequeo del día"), WORKOUT("Entrenos", "Te pregunta antes de sumarlos"),
    MOVE("Pasos y calorías", "Lo que te mueves en el día"), PULSE("Pulso", "En reposo y en cada entreno"), WEIGHT("Peso", "Se suma a tus medidas"),
}

/** Qué actividad vio el reloj, con el mismo nombre que usa Forja. */
enum class HealthKind(val title: String, val type: SessionType) {
    WALK("Caminata", SessionType.CARDIO), RUN("Running", SessionType.SPORT_SOLO), BIKE("Ciclismo", SessionType.SPORT_SOLO), SWIM("Natación", SessionType.SPORT_SOLO),
    BASKET("Básquetbol", SessionType.SPORT_TEAM), FOOTBALL("Fútbol", SessionType.SPORT_TEAM), VOLLEY("Vóleibol", SessionType.SPORT_TEAM), TENNIS("Tenis / pádel", SessionType.SPORT_SOLO),
    MARTIAL("Artes marciales", SessionType.SPORT_SOLO), DANCE("Baile", SessionType.SPORT_SOLO), YOGA("Yoga / pilates", SessionType.SPORT_SOLO), CLIMB("Escalada", SessionType.SPORT_SOLO),
    HIKE("Trekking", SessionType.SPORT_SOLO), STRENGTH("Fuerza", SessionType.GYM), GYM("Gimnasio", SessionType.GYM), OTHER("Otra actividad", SessionType.OTHER),
}

/** Un entreno que registró el reloj. choice: 0 por confirmar, 1 sumado a Forja, 2 no contar. */
@Serializable
data class HealthWorkout(
    val id: String, val kind: HealthKind, val start: Long, val end: Long, val app: String = "",
    val meters: Int = 0, val kcal: Int = 0, val avgHr: Int = 0, val maxHr: Int = 0, val choice: Int = 0, val sessionId: Long = 0,
) { val minutes: Int get() = ((end - start) / 60_000).toInt() }

/** Un tramo de sueño, como lo entrega cada app. */
data class SleepBit(val app: String, val start: Long, val end: Long, val awake: Long = 0)

/** Tu conexión con el reloj y en qué se usa cada dato. */
@Serializable
data class HealthPrefs(
    val on: Boolean = false, val app: Int = 0, val parts: Set<HealthPart> = HealthPart.entries.toSet(), val hidden: Boolean = false,
    val lastSync: Long = 0, val sources: Set<String> = emptySet(),
    val sleep: Boolean = true, val routine: Boolean = true, val food: Boolean = true, val water: Boolean = true, val move: Boolean = true, val weight: Boolean = true,
    /** Último peso del reloj que ya pasó a tus datos: si después lo corriges a mano, no se pisa. */
    val weightSeen: String = "",
)

/** Reglas de los datos del reloj. Lo que no llegó vale 0 y se muestra como «Sin registro». */
object HealthRules {
    /** Menos de esto se considera dormir poco, igual que en el chequeo del día. */
    const val SHORT = 390
    private const val MIN_WORKOUT = 10

    fun workouts(d: HealthDay?): List<HealthWorkout> = d?.let { runCatching { ForjaJson.decodeFromString<List<HealthWorkout>>(it.workoutsJson) }.getOrNull() }.orEmpty()
    fun encode(l: List<HealthWorkout>): String = ForjaJson.encodeToString(l)

    fun time(min: Int) = "${min / 60} h" + if (min % 60 > 0) " ${"%02d".format(min % 60).removePrefix("0")} min" else ""
    fun km(meters: Int) = MeasureRules.fmt((meters / 100f).roundToInt() / 10f) + " km"

    /** El sueño de un día. Si dos apps midieron la misma noche, vale la que registró más; nunca se suman. */
    fun sleep(bits: List<SleepBit>): Triple<Int, Long, Long>? {
        val best = bits.groupBy { it.app }.values.maxByOrNull { l -> l.sumOf { it.end - it.start - it.awake } } ?: return null
        val min = (best.sumOf { (it.end - it.start - it.awake).coerceAtLeast(0) } / 60_000).toInt().coerceAtMost(24 * 60)
        val night = best.maxByOrNull { it.end - it.start }!!
        return if (min <= 0) null else Triple(min, night.start, night.end)
    }

    /** El mismo entreno puede venir de dos apps: queda el más largo. */
    fun distinct(l: List<HealthWorkout>): List<HealthWorkout> {
        val keep = mutableListOf<HealthWorkout>()
        l.sortedByDescending { it.end - it.start }.forEach { w ->
            if (keep.none { k -> k.app != w.app && (minOf(k.end, w.end) - maxOf(k.start, w.start)) * 2 >= (w.end - w.start) }) keep += w
        }
        return keep.sortedBy { it.start }
    }

    /** Une lo recién leído con lo guardado: solo cambian las partes que se pudieron leer, y tus respuestas se conservan. */
    fun merge(old: HealthDay?, new: HealthDay, read: Set<HealthPart>): HealthDay {
        val o = old ?: HealthDay(new.epochDay); val said = workouts(o).associateBy { it.id }
        val w = if (HealthPart.WORKOUT !in read) o.workoutsJson else {
            val fresh = workouts(new).map { x -> said[x.id]?.let { s -> x.copy(choice = s.choice, sessionId = s.sessionId) } ?: x }
            encode(fresh + said.values.filter { s -> s.choice == 1 && fresh.none { it.id == s.id } })
        }
        val sl = HealthPart.SLEEP in read; val mv = HealthPart.MOVE in read
        return HealthDay(
            new.epochDay, if (sl) new.sleepMin else o.sleepMin, if (sl) new.sleepStart else o.sleepStart, if (sl) new.sleepEnd else o.sleepEnd,
            if (mv) new.steps else o.steps, if (mv) new.meters else o.meters, if (mv) new.activeKcal else o.activeKcal,
            if (HealthPart.PULSE in read) new.restHr else o.restHr, if (HealthPart.WEIGHT in read) new.weight else o.weight, w,
        )
    }

    /** Qué entreno del reloj corresponde a algo que ya anotaste en Forja ese día. Así nada se cuenta dos veces. */
    fun linked(d: HealthDay?, sessions: List<SessionEntry>): Map<String, SessionEntry> {
        val all = workouts(d); val mine = all.filter { it.choice == 1 }.map { it.sessionId }.toSet()
        val free = sessions.filter { it.epochDay == d?.epochDay && it.id !in mine }.toMutableList(); val out = mutableMapOf<String, SessionEntry>()
        all.filter { it.choice != 1 }.sortedByDescending { it.end - it.start }.forEach { w -> free.firstOrNull { same(w, it) }?.let { out[w.id] = it; free.remove(it) } }
        return out
    }
    private fun same(w: HealthWorkout, s: SessionEntry): Boolean = s.title.equals(w.kind.title, true) || when (w.kind) {
        HealthKind.STRENGTH, HealthKind.GYM, HealthKind.OTHER -> s.type in setOf(SessionType.ROUTINE.name, SessionType.GYM.name, SessionType.CLASS.name)
        HealthKind.WALK, HealthKind.RUN, HealthKind.HIKE -> s.type == SessionType.CARDIO.name
        HealthKind.BIKE -> s.type in setOf(SessionType.CARDIO.name, SessionType.CLASS.name)
        HealthKind.DANCE, HealthKind.YOGA, HealthKind.MARTIAL -> s.type == SessionType.CLASS.name
        else -> false
    }
    /** Los que faltan por confirmar. Un movimiento de menos de 10 minutos no se pregunta. */
    fun pending(d: HealthDay?, sessions: List<SessionEntry>): List<HealthWorkout> { val l = linked(d, sessions); return workouts(d).filter { it.choice == 0 && it.id !in l && it.minutes >= MIN_WORKOUT } }
    /** Los que cuentan como tu entreno del día: los sumados y los que calzan con lo que anotaste. */
    fun counted(d: HealthDay?, sessions: List<SessionEntry>): List<HealthWorkout> { val l = linked(d, sessions); return workouts(d).filter { it.id in l || (it.choice == 1 && sessions.any { s -> s.id == it.sessionId }) } }

    /** Si dormiste poco, la rutina de hoy parte con una serie menos. Tu elección siempre manda. */
    fun version(entry: DayEntry?, d: HealthDay?, p: HealthPrefs): Adaptation? =
        if (p.on && p.sleep && p.routine && d != null && d.sleepMin in 1 until SHORT && WellbeingRules.readiness(entry).let { it == Readiness.EASY || it == Readiness.REST }) Adaptation.LIGHT else null

    /** Agua extra según lo que te moviste. No se toca una meta que pusiste tú ni la que definió tu médico. */
    fun water(d: HealthDay?, p: HealthPrefs, w: WaterPrefs, who: Profile): Int =
        if (!p.on || !p.water || w.goalMl > 0 || WaterPrefs.askDoctor(who)) 0 else when (d?.activeKcal ?: 0) { in 0..299 -> 0; in 300..499 -> 250; in 500..799 -> 500; else -> 750 }

    /** Calorías de movimiento que entran en tu referencia de Comida. */
    fun food(d: HealthDay?, p: HealthPrefs, f: FoodPrefs): Int = if (!p.on || !p.food || f.kcalGoal > 0) 0 else ((d?.activeKcal ?: 0) / 10f).roundToInt() * 10

    /** Lo que duermes de verdad: promedio de tus últimas noches medidas (mínimo 5). */
    fun sleepAverage(days: List<HealthDay>, today: Long): Int? = days.filter { it.epochDay in today - 13..today && it.sleepMin > 0 }.takeIf { it.size >= 5 }?.map { it.sleepMin }?.average()?.roundToInt()
    fun profile(p: Profile, days: List<HealthDay>, h: HealthPrefs, today: Long): Profile =
        (if (h.on && h.sleep) sleepAverage(days, today) else null)?.let { p.copy(sleepHours = ((it / 6f).roundToInt() / 10f).coerceIn(3f, 11f)) } ?: p

    /** Pulso en reposo claramente sobre tu propio promedio. No es un diagnóstico: solo una señal para ir suave. */
    fun pulseUp(days: List<HealthDay>, today: Long): Pair<Int, Int>? {
        val now = days.firstOrNull { it.epochDay == today }?.restHr?.takeIf { it > 0 } ?: return null
        val before = days.filter { it.epochDay in today - 21 until today && it.restHr > 0 }.takeIf { it.size >= 7 }?.map { it.restHr }?.average()?.roundToInt() ?: return null
        return if (now - before >= 7) now to before else null
    }
}
