package com.forja.app.domain

import com.forja.app.data.DayEntry
import com.forja.app.data.ForjaJson
import com.forja.app.data.Goal
import com.forja.app.data.MeasureEntry
import com.forja.app.data.SessionEntry
import com.forja.app.data.SessionType
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import java.time.LocalDate

/** Resumen del mes: comida y entrenamiento, sin juzgar. */
data class MonthReport(
    val good: Int, val soSo: Int, val junk: Int,
    val junkByWeekday: List<Int>, val pattern: String, val advice: String, val nextMax: Int,
    val activeDays: Int, val routines: Int, val classes: Int, val sports: Int, val others: Int, val minutes: Int,
)

object FoodRules {
    val what = listOf("Comida rápida", "Frituras", "Dulces", "Bebida", "Alcohol")
    val why = listOf("Con amigos", "Antojo", "Sin tiempo", "Estrés", "Celebración")
    val labels = listOf("Sin marcar", "Sano", "Más o menos", "Chatarra")
    private val names = listOf("lunes", "martes", "miércoles", "jueves", "viernes", "sábado", "domingo")

    fun month(days: List<DayEntry>, sessions: List<SessionEntry>): MonthReport {
        fun level(d: DayEntry) = if (d.foodLevel > 0) d.foodLevel else if (d.ateWell) 1 else 0
        val junkDays = days.filter { level(it) == 3 }
        val by = (1..7).map { w -> junkDays.count { LocalDate.ofEpochDay(it.epochDay).dayOfWeek.value == w } }
        val topWhy = junkDays.flatMap { it.foodWhy.split(",") }.filter { it.isNotBlank() }.groupingBy { it }.eachCount().maxByOrNull { it.value }
        val topWhat = junkDays.flatMap { it.foodWhat.split(",") }.filter { it.isNotBlank() }.groupingBy { it }.eachCount().maxByOrNull { it.value }
        val weekend = by[4] + by[5] + by[6]
        val n = junkDays.size
        val pattern = when {
            n == 0 -> "No marcaste ningún día de chatarra."
            n >= 3 && weekend * 10 >= n * 7 -> "Casi siempre es entre viernes y domingo. En la semana vas muy bien."
            n >= 3 && by.max() * 2 >= n -> "Se repite sobre todo los ${names[by.indexOf(by.max())]}${if (by.indexOf(by.max()) >= 5) "s" else ""}."
            else -> "No hay un día fijo: aparece repartida en la semana."
        } + (topWhy?.takeIf { it.value >= 2 }?.let { " Lo más común: ${it.key.lowercase()}." } ?: "")
        val nextMax = when { n == 0 -> 2; n <= 2 -> n; else -> (n * 2 + 2) / 3 }
        val advice = when {
            n == 0 -> "Sigue igual. Un gusto de vez en cuando también cabe en una vida sana."
            topWhy?.key == "Sin tiempo" -> "Deja dos comidas listas el domingo: así el apuro no decide por ti."
            topWhy?.key == "Estrés" -> "Prueba 10 minutos de caminata antes de decidir qué comer. Muchas veces baja las ganas."
            topWhat?.key == "Bebida" -> "Empieza por lo más fácil: cambia un refresco al día por agua con gas o agua con limón."
            n >= 3 && weekend * 10 >= n * 7 -> "Elige un solo gusto para el fin de semana y disfrútalo con calma."
            else -> "Elige con anticipación qué días te darás un gusto. Planificado se disfruta más."
        }
        fun c(t: SessionType) = sessions.count { it.type == t.name }
        val sports = c(SessionType.SPORT_TEAM) + c(SessionType.SPORT_SOLO)
        return MonthReport(
            days.count { level(it) == 1 }, days.count { level(it) == 2 }, n, by, pattern, advice, nextMax,
            days.count { it.trained }, c(SessionType.ROUTINE), c(SessionType.CLASS), sports,
            sessions.size - c(SessionType.ROUTINE) - c(SessionType.CLASS) - sports, sessions.sumOf { it.minutes },
        )
    }
}

data class Metric(val key: String, val name: String, val unit: String, val better: Int) // better: -1 bajar, 1 subir, 0 depende

object MeasureRules {
    val body = listOf(
        Metric("peso", "Peso", "kg", 0), Metric("grasa", "Grasa corporal", "%", -1), Metric("musculo", "Masa muscular", "kg", 1),
        Metric("agua", "Agua corporal", "%", 0), Metric("visceral", "Grasa visceral", "nivel", -1), Metric("basal", "Metabolismo basal", "kcal", 0),
    )
    val tape = listOf(
        Metric("cintura", "Cintura", "cm", -1), Metric("cadera", "Cadera", "cm", 0), Metric("pecho", "Pecho", "cm", 0),
        Metric("brazo_d", "Brazo derecho", "cm", 0), Metric("brazo_i", "Brazo izquierdo", "cm", 0),
        Metric("muslo_d", "Muslo derecho", "cm", 0), Metric("muslo_i", "Muslo izquierdo", "cm", 0),
        Metric("pantorrilla", "Pantorrilla", "cm", 0), Metric("cuello", "Cuello", "cm", 0),
    )
    val fitness = listOf(
        Metric("flexiones", "Flexiones en 1 min", "", 1), Metric("plancha", "Plancha", "s", 1),
        Metric("pulso", "Pulso en reposo", "lpm", -1), Metric("sistolica", "Presión alta", "mmHg", 0), Metric("diastolica", "Presión baja", "mmHg", 0),
    )
    val groups = listOf("Composición" to body, "Contornos" to tape, "Condición" to fitness)
    private val ser = MapSerializer(String.serializer(), Float.serializer())

    fun values(m: MeasureEntry): Map<String, Float> = runCatching { ForjaJson.decodeFromString(ser, m.valuesJson) }.getOrDefault(emptyMap())
    fun encode(v: Map<String, Float>): String = ForjaJson.encodeToString(ser, v)
    fun fmt(v: Float): String = if (v == v.toInt().toFloat()) v.toInt().toString() else "%.1f".format(java.util.Locale("es", "CL"), v)

    /** Si subir es bueno, malo o neutro, según la medida y tus objetivos. */
    fun direction(m: Metric, goals: List<Goal>): Int = when (m.key) {
        "peso" -> if (Goal.LOSE_WEIGHT in goals && Goal.MUSCLE !in goals) -1 else 0
        "pecho", "brazo_d", "brazo_i", "muslo_d", "muslo_i" -> if (Goal.MUSCLE in goals && Goal.LOSE_WEIGHT !in goals) 1 else 0
        else -> m.better
    }

    /** Lectura corta entre dos evaluaciones. */
    fun reading(prev: Map<String, Float>, now: Map<String, Float>, goals: List<Goal>): String {
        fun d(k: String): Float? { val a = prev[k]; val b = now[k]; return if (a != null && b != null) b - a else null }
        val fat = d("grasa"); val mus = d("musculo"); val waist = d("cintura"); val weight = d("peso")
        return when {
            fat != null && mus != null && fat < 0 && mus > 0 -> "Bajaste grasa y subiste músculo a la vez: es el mejor escenario posible."
            fat != null && fat < 0 && mus != null && mus < -0.3f -> "Bajaste grasa, pero también algo de músculo. Cuida la proteína y no te saltes los días de fuerza."
            fat != null && fat < 0 -> "Bajó tu porcentaje de grasa: vas en la dirección correcta."
            mus != null && mus > 0.2f -> "Subió tu masa muscular: la fuerza está dando resultado."
            waist != null && waist < 0 -> "Bajó tu cintura, una de las medidas que mejor refleja la salud."
            weight != null && kotlin.math.abs(weight) < 0.5f -> "Tu peso está estable. Mira los contornos: ahí suelen verse los cambios primero."
            fat != null && fat > 0.5f -> "La grasa subió un poco. Revisa tu resumen de comida del mes: ahí suele estar la pista."
            else -> "Aún son cambios pequeños. La tendencia se ve mejor con la próxima evaluación."
        }
    }
}
