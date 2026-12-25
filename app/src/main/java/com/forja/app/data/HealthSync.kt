package com.forja.app.data

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.HealthConnectFeatures
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.*
import androidx.health.connect.client.request.AggregateGroupByPeriodRequest
import androidx.health.connect.client.request.AggregateRequest
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import com.forja.app.domain.HealthKind
import com.forja.app.domain.HealthPart
import com.forja.app.domain.HealthRules
import com.forja.app.domain.HealthWorkout
import com.forja.app.domain.SleepBit
import com.forja.app.widget.WidgetUpdater
import com.forja.app.work.HealthWorker
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.Period
import java.time.ZoneId
import kotlin.reflect.KClass

enum class HealthStatus { READY, UPDATE, MISSING }
/** Lo leído: los días, qué partes se pudieron leer y de qué apps vino. */
class HealthRead(val days: List<HealthDay>, val parts: Set<HealthPart>, val sources: Set<String>)

/** De dónde salen los datos del reloj. En las pruebas se reemplaza por uno de mentira. */
interface HealthSource {
    fun status(): HealthStatus
    fun permissions(parts: Set<HealthPart>): Set<String>
    suspend fun granted(): Set<String>
    /** Falso si Android no deja leer con la app cerrada o no diste ese permiso. */
    suspend fun background(): Boolean
    suspend fun read(from: LocalDate, to: LocalDate, basalPerDay: Float): HealthRead
}

/** Health Connect, el puente de salud de Android. Forja solo lee: nunca escribe ahí. */
class HealthConnectSource(private val context: Context) : HealthSource {
    private val client by lazy { HealthConnectClient.getOrCreate(context) }
    private val byPart: Map<HealthPart, List<KClass<out Record>>> = mapOf(
        HealthPart.SLEEP to listOf(SleepSessionRecord::class), HealthPart.WORKOUT to listOf(ExerciseSessionRecord::class),
        HealthPart.MOVE to listOf(StepsRecord::class, DistanceRecord::class, ActiveCaloriesBurnedRecord::class, TotalCaloriesBurnedRecord::class),
        HealthPart.PULSE to listOf(RestingHeartRateRecord::class, HeartRateRecord::class), HealthPart.WEIGHT to listOf(WeightRecord::class),
    )
    private fun can(k: KClass<out Record>, g: Set<String>) = HealthPermission.getReadPermission(k) in g

    override fun status() = when (runCatching { HealthConnectClient.getSdkStatus(context) }.getOrDefault(HealthConnectClient.SDK_UNAVAILABLE)) {
        HealthConnectClient.SDK_AVAILABLE -> HealthStatus.READY
        HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED -> HealthStatus.UPDATE
        else -> HealthStatus.MISSING
    }
    private fun canBackground() = runCatching { client.features.getFeatureStatus(HealthConnectFeatures.FEATURE_READ_HEALTH_DATA_IN_BACKGROUND) == HealthConnectFeatures.FEATURE_STATUS_AVAILABLE }.getOrDefault(false)
    override fun permissions(parts: Set<HealthPart>): Set<String> =
        parts.flatMap { byPart.getValue(it) }.map { HealthPermission.getReadPermission(it) }.toSet() + if (canBackground()) setOf(HealthPermission.PERMISSION_READ_HEALTH_DATA_IN_BACKGROUND) else emptySet()
    override suspend fun granted(): Set<String> = if (status() == HealthStatus.READY) client.permissionController.getGrantedPermissions() else emptySet()
    override suspend fun background() = canBackground() && HealthPermission.PERMISSION_READ_HEALTH_DATA_IN_BACKGROUND in granted()

    private suspend fun <T : Record> all(type: KClass<T>, range: TimeRangeFilter): List<T> {
        val out = mutableListOf<T>(); var page: String? = null
        do { val r = client.readRecords(ReadRecordsRequest(type, range, pageToken = page)); out += r.records; page = r.pageToken } while (!page.isNullOrEmpty())
        return out
    }

    override suspend fun read(from: LocalDate, to: LocalDate, basalPerDay: Float): HealthRead = withContext(Dispatchers.IO) {
        val g = granted(); val zone = ZoneId.systemDefault(); val ok = mutableSetOf<HealthPart>(); val apps = mutableSetOf<String>()
        val days = (from.toEpochDay()..to.toEpochDay()).associateWith { HealthDay(it) }.toMutableMap()
        fun put(day: Long, change: (HealthDay) -> HealthDay) { days[day]?.let { days[day] = change(it) } }
        // Si una parte falla (permiso retirado, app ocupada), las demás se leen igual y lo guardado no se toca.
        suspend fun part(p: HealthPart, run: suspend () -> Boolean) { try { if (run()) ok += p } catch (e: CancellationException) { throw e } catch (_: Exception) { } }
        val local = TimeRangeFilter.between(from.atStartOfDay(), to.plusDays(1).atStartOfDay())
        fun instants(back: Long) = TimeRangeFilter.between(from.minusDays(back).atStartOfDay(zone).toInstant(), to.plusDays(1).atStartOfDay(zone).toInstant())

        part(HealthPart.SLEEP) {
            if (!can(SleepSessionRecord::class, g)) return@part false
            all(SleepSessionRecord::class, instants(1)).groupBy { it.endTime.atZone(it.endZoneOffset ?: zone).toLocalDate().toEpochDay() }.forEach { (day, l) ->
                val bits = l.map { r ->
                    val awake = r.stages.filter { it.stage == SleepSessionRecord.STAGE_TYPE_AWAKE || it.stage == SleepSessionRecord.STAGE_TYPE_OUT_OF_BED || it.stage == SleepSessionRecord.STAGE_TYPE_AWAKE_IN_BED }.sumOf { it.endTime.toEpochMilli() - it.startTime.toEpochMilli() }
                    apps += r.metadata.dataOrigin.packageName
                    SleepBit(r.metadata.dataOrigin.packageName, r.startTime.toEpochMilli(), r.endTime.toEpochMilli(), awake)
                }
                HealthRules.sleep(bits)?.let { (m, a, b) -> put(day) { it.copy(sleepMin = m, sleepStart = a, sleepEnd = b) } }
            }
            true
        }
        part(HealthPart.WORKOUT) {
            if (!can(ExerciseSessionRecord::class, g)) return@part false
            val hr = can(HeartRateRecord::class, g); val metrics = buildSet {
                if (hr) { add(HeartRateRecord.BPM_AVG); add(HeartRateRecord.BPM_MAX) }
                if (can(DistanceRecord::class, g)) add(DistanceRecord.DISTANCE_TOTAL)
                if (can(ActiveCaloriesBurnedRecord::class, g)) add(ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL)
                if (can(TotalCaloriesBurnedRecord::class, g)) add(TotalCaloriesBurnedRecord.ENERGY_TOTAL)
            }
            all(ExerciseSessionRecord::class, instants(0)).filter { it.metadata.dataOrigin.packageName != context.packageName && it.endTime > it.startTime }
                .map { r -> HealthWorkout(r.metadata.id, kind(r.exerciseType), r.startTime.toEpochMilli(), r.endTime.toEpochMilli(), r.metadata.dataOrigin.packageName) }
                .groupBy { java.time.Instant.ofEpochMilli(it.start).atZone(zone).toLocalDate().toEpochDay() }.forEach { (day, l) ->
                    val full = HealthRules.distinct(l).map { w ->
                        apps += w.app
                        if (metrics.isEmpty()) return@map w
                        val a = client.aggregate(AggregateRequest(metrics, TimeRangeFilter.between(java.time.Instant.ofEpochMilli(w.start), java.time.Instant.ofEpochMilli(w.end))))
                        val active = a[ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL]?.inKilocalories ?: 0.0
                        // Hay relojes que solo entregan el gasto total: se le descuenta lo que el cuerpo gasta en reposo en ese rato.
                        val net = (a[TotalCaloriesBurnedRecord.ENERGY_TOTAL]?.inKilocalories ?: 0.0) - basalPerDay * w.minutes / 1440.0
                        w.copy(meters = a[DistanceRecord.DISTANCE_TOTAL]?.inMeters?.toInt() ?: 0, kcal = (if (active > 0) active else if (net > 15) net else 0.0).toInt(),
                            avgHr = a[HeartRateRecord.BPM_AVG]?.toInt() ?: 0, maxHr = a[HeartRateRecord.BPM_MAX]?.toInt() ?: 0)
                    }
                    put(day) { it.copy(workoutsJson = HealthRules.encode(full)) }
                }
            true
        }
        part(HealthPart.MOVE) {
            val metrics = buildSet {
                if (can(StepsRecord::class, g)) add(StepsRecord.COUNT_TOTAL); if (can(DistanceRecord::class, g)) add(DistanceRecord.DISTANCE_TOTAL); if (can(ActiveCaloriesBurnedRecord::class, g)) add(ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL)
            }
            if (metrics.isEmpty()) return@part false
            client.aggregateGroupByPeriod(AggregateGroupByPeriodRequest(metrics, local, Period.ofDays(1))).forEach { r ->
                apps += r.result.dataOrigins.map { it.packageName }
                put(r.startTime.toLocalDate().toEpochDay()) { d ->
                    val active = r.result[ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL]?.inKilocalories?.toInt() ?: 0
                    d.copy(steps = r.result[StepsRecord.COUNT_TOTAL]?.toInt() ?: 0, meters = r.result[DistanceRecord.DISTANCE_TOTAL]?.inMeters?.toInt() ?: 0, activeKcal = active)
                }
            }
            days.values.toList().filter { it.activeKcal == 0 }.forEach { d -> put(d.epochDay) { it.copy(activeKcal = HealthRules.workouts(d).sumOf { w -> w.kcal }) } }
            true
        }
        part(HealthPart.PULSE) {
            if (!can(RestingHeartRateRecord::class, g)) return@part false
            client.aggregateGroupByPeriod(AggregateGroupByPeriodRequest(setOf(RestingHeartRateRecord.BPM_AVG), local, Period.ofDays(1))).forEach { r ->
                r.result[RestingHeartRateRecord.BPM_AVG]?.let { v -> put(r.startTime.toLocalDate().toEpochDay()) { it.copy(restHr = v.toInt()) } }
            }
            true
        }
        part(HealthPart.WEIGHT) {
            if (!can(WeightRecord::class, g)) return@part false
            all(WeightRecord::class, instants(0)).sortedBy { it.time }.forEach { r ->
                apps += r.metadata.dataOrigin.packageName
                r.weight.inKilograms.toFloat().takeIf { it in 25f..350f }?.let { kg -> put(r.time.atZone(r.zoneOffset ?: zone).toLocalDate().toEpochDay()) { it.copy(weight = Math.round(kg * 10) / 10f) } }
            }
            true
        }
        HealthRead(days.values.sortedBy { it.epochDay }, ok, apps.mapNotNull { names[it] }.toSet())
    }

    private fun kind(t: Int): HealthKind = when (t) {
        ExerciseSessionRecord.EXERCISE_TYPE_WALKING -> HealthKind.WALK
        ExerciseSessionRecord.EXERCISE_TYPE_RUNNING, ExerciseSessionRecord.EXERCISE_TYPE_RUNNING_TREADMILL -> HealthKind.RUN
        ExerciseSessionRecord.EXERCISE_TYPE_BIKING, ExerciseSessionRecord.EXERCISE_TYPE_BIKING_STATIONARY -> HealthKind.BIKE
        ExerciseSessionRecord.EXERCISE_TYPE_SWIMMING_POOL, ExerciseSessionRecord.EXERCISE_TYPE_SWIMMING_OPEN_WATER -> HealthKind.SWIM
        ExerciseSessionRecord.EXERCISE_TYPE_BASKETBALL -> HealthKind.BASKET
        ExerciseSessionRecord.EXERCISE_TYPE_SOCCER -> HealthKind.FOOTBALL
        ExerciseSessionRecord.EXERCISE_TYPE_VOLLEYBALL -> HealthKind.VOLLEY
        ExerciseSessionRecord.EXERCISE_TYPE_TENNIS, ExerciseSessionRecord.EXERCISE_TYPE_SQUASH, ExerciseSessionRecord.EXERCISE_TYPE_RACQUETBALL -> HealthKind.TENNIS
        ExerciseSessionRecord.EXERCISE_TYPE_MARTIAL_ARTS, ExerciseSessionRecord.EXERCISE_TYPE_BOXING -> HealthKind.MARTIAL
        ExerciseSessionRecord.EXERCISE_TYPE_DANCING -> HealthKind.DANCE
        ExerciseSessionRecord.EXERCISE_TYPE_YOGA, ExerciseSessionRecord.EXERCISE_TYPE_PILATES, ExerciseSessionRecord.EXERCISE_TYPE_STRETCHING -> HealthKind.YOGA
        ExerciseSessionRecord.EXERCISE_TYPE_ROCK_CLIMBING -> HealthKind.CLIMB
        ExerciseSessionRecord.EXERCISE_TYPE_HIKING -> HealthKind.HIKE
        ExerciseSessionRecord.EXERCISE_TYPE_STRENGTH_TRAINING, ExerciseSessionRecord.EXERCISE_TYPE_WEIGHTLIFTING, ExerciseSessionRecord.EXERCISE_TYPE_CALISTHENICS -> HealthKind.STRENGTH
        ExerciseSessionRecord.EXERCISE_TYPE_HIGH_INTENSITY_INTERVAL_TRAINING, ExerciseSessionRecord.EXERCISE_TYPE_ELLIPTICAL, ExerciseSessionRecord.EXERCISE_TYPE_ROWING_MACHINE, ExerciseSessionRecord.EXERCISE_TYPE_STAIR_CLIMBING_MACHINE,
        ExerciseSessionRecord.EXERCISE_TYPE_BOOT_CAMP, ExerciseSessionRecord.EXERCISE_TYPE_EXERCISE_CLASS -> HealthKind.GYM
        else -> HealthKind.OTHER
    }

    private companion object {
        val names = mapOf(
            "com.sec.android.app.shealth" to "Samsung Health", "com.garmin.android.apps.connectmobile" to "Garmin Connect", "com.fitbit.FitbitMobile" to "Google Health",
            "com.google.android.apps.fitness" to "Google Fit", "com.xiaomi.wearable" to "Mi Fitness", "com.mi.health" to "Mi Fitness", "com.huami.watch.hmwatchmanager" to "Zepp", "com.withings.wiscale2" to "Withings",
            "com.ouraring.oura" to "Oura", "com.whoop.android" to "Whoop", "fi.polar.polarflow" to "Polar Flow", "com.strava" to "Strava",
        )
    }
}

/** Trae los datos del reloj, los ordena por día y los reparte en la app. */
class HealthHub(private val context: Context, private val repo: ForjaRepository, var source: HealthSource = HealthConnectSource(context)) {
    enum class Sync { OFF, RECENT, NO_PERMISSION, FAILED, DONE }
    private val lock = Mutex()
    private val settings get() = repo.settings
    private val dao get() = repo.backupDao

    /** Después de elegir los permisos en Android. Devuelve si quedó conectado. */
    suspend fun connect(): Boolean {
        val pf = settings.health.first(); val got = source.granted()
        if (source.permissions(pf.parts).none { it in got && !it.endsWith("BACKGROUND") }) return false
        settings.setHealth { it.copy(on = true, lastSync = 0) }
        sync(force = true)
        HealthWorker.schedule(context)
        return true
    }

    suspend fun disconnect(erase: Boolean) = lock.withLock {
        HealthWorker.cancel(context)
        settings.setHealth { it.copy(on = false, lastSync = 0, sources = emptySet(), hidden = true) }
        val today = dao.day(repo.today().toEpochDay())
        if (today != null && !today.checkinDone && today.sleepHours > 0) dao.upsertDay(today.copy(sleepHours = 0f))
        if (erase) dao.clearHealth()
        WidgetUpdater.updateAll(context)
    }

    suspend fun sync(force: Boolean = false): Sync = lock.withLock {
        val pf = settings.health.first(); val now = System.currentTimeMillis(); val today = repo.today()
        if (!pf.on) return Sync.OFF
        if (!force && now - pf.lastSync in 0..120_000) return Sync.RECENT
        try {
            val got = source.granted()
            if (source.permissions(pf.parts).none { it in got && !it.endsWith("BACKGROUND") }) return Sync.NO_PERMISSION
            // Los relojes a veces entregan tarde: siempre se repasan los últimos 3 días.
            val gap = if (pf.lastSync == 0L) 29 else ((now - pf.lastSync) / 86_400_000L + 3).toInt().coerceIn(3, 29)
            val r = source.read(today.minusDays(gap.toLong()), today, com.forja.app.domain.MealRules.basal(settings.profile.first()))
            val parts = r.parts intersect pf.parts
            if (parts.isEmpty()) return Sync.FAILED
            r.days.forEach { d ->
                val old = dao.healthDay(d.epochDay); val new = HealthRules.merge(old, d, parts)
                if (new != (old ?: HealthDay(d.epochDay))) dao.upsertHealth(new)
                if (pf.sleep) putSleep(new, old, today.toEpochDay())
            }
            if (pf.weight) putWeight()
            settings.setHealth { it.copy(lastSync = now, sources = if (r.sources.isEmpty()) it.sources else r.sources) }
            WidgetUpdater.updateAll(context)
            Sync.DONE
        } catch (e: CancellationException) { throw e } catch (_: Exception) { Sync.FAILED }
    }

    /** El sueño pasa al chequeo del día, salvo que lo hayas corregido a mano. En días antiguos no crea registros nuevos. */
    private suspend fun putSleep(d: HealthDay, old: HealthDay?, today: Long) {
        if (d.sleepMin <= 0) return
        val e = dao.day(d.epochDay) ?: if (d.epochDay == today) DayEntry(today) else return
        val h = d.sleepMin / 60f; val before = (old?.sleepMin ?: 0) / 60f
        val mine = e.checkinDone && kotlin.math.abs(e.sleepHours - before) > 0.02f
        if (!mine && kotlin.math.abs(e.sleepHours - h) > 0.005f) dao.upsertDay(e.copy(sleepHours = h))
    }

    /** El peso más nuevo pasa a tus datos una sola vez, si no anotaste uno posterior en Medidas. */
    private suspend fun putWeight() {
        val d = dao.allHealth().filter { it.weight > 0 }.maxByOrNull { it.epochDay } ?: return
        val key = "${d.epochDay}|${d.weight}"
        if (settings.health.first().weightSeen == key) return
        val byHand = dao.allMeasures().filter { "peso" in com.forja.app.domain.MeasureRules.values(it) }.maxOfOrNull { it.epochDay } ?: Long.MIN_VALUE
        if (d.epochDay > byHand) { val p = settings.profile.first(); if (p.weightKg != d.weight) settings.saveProfile(p.copy(weightKg = d.weight)) }
        settings.setHealth { it.copy(weightSeen = key) }
    }

    /** Enciende o apaga en qué se usa un dato. */
    suspend fun use(change: (com.forja.app.domain.HealthPrefs) -> com.forja.app.domain.HealthPrefs) {
        val was = settings.health.first(); settings.setHealth(change); val now = settings.health.first(); val t = repo.today().toEpochDay()
        if (was.sleep && !now.sleep) dao.day(t)?.takeIf { !it.checkinDone }?.let { dao.upsertDay(it.copy(sleepHours = 0f)) }
        if (!was.sleep && now.sleep) dao.healthDay(t)?.let { putSleep(it, null, t) }
        if (!was.weight && now.weight) putWeight()
        WidgetUpdater.updateAll(context)
    }

    suspend fun answer(day: Long, id: String, choice: Int, sessionId: Long = 0) {
        val d = dao.healthDay(day) ?: return
        dao.upsertHealth(d.copy(workoutsJson = HealthRules.encode(HealthRules.workouts(d).map { if (it.id == id) it.copy(choice = choice, sessionId = sessionId) else it })))
    }
}
