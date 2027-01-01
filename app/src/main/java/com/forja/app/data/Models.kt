package com.forja.app.data

import kotlinx.serialization.Serializable

@Serializable
enum class Goal(val label: String, val sub: String) {
    LOSE_WEIGHT("Bajar de peso", "Fuerza, cardio y buenos hábitos"),
    TONE("Tonificar", "Firmeza y definición"),
    MUSCLE("Ganar músculo", "Fuerza que aumenta semana a semana"),
    ENDURANCE("Resistencia", "Rendir más en tu deporte"),
    HEALTH("Salud general", "Moverte mejor y sentirte bien"),
}

/** Forma de repartir los músculos en la semana. */
@Serializable
enum class Split(val label: String, val sub: String) {
    AUTO("Que decida el coach", "Lo armo según tus objetivos, días y deportes."),
    FULL_BODY("Cuerpo completo", "Todo el cuerpo cada día. Ideal con poco tiempo o para bajar de peso."),
    UPPER_LOWER("Superior / inferior", "Alternas tren superior y piernas. Buen equilibrio fuerza-descanso."),
    PPL("Empuje / Tirón / Piernas", "Cada día un tipo de movimiento. Clásico para ganar músculo."),
    GROUPS("Por grupos musculares", "Pecho y tríceps, espalda y bíceps, piernas, hombros. Más volumen por músculo."),
}

/** Con qué se construye la fuerza: cargas o versiones cada vez más difíciles de tu propio peso. */
@Serializable
enum class Style(val label: String, val sub: String) {
    CLASSIC("Clásica", "Pesas, máquinas o ejercicios en casa, según lo que tengas."),
    CALISTHENICS("Calistenia", "Tu propio peso, con versiones cada vez más difíciles."),
    MIXED("Las dos", "Pesas o máquinas, más flexiones, dominadas y fondos."),
}

@Serializable
enum class Level(val label: String, val sub: String, val rank: Int) {
    BEGINNER("Principiante", "Nunca o casi nunca entreno", 1),
    INTERMEDIATE("Intermedio", "Entreno hace algunos meses", 2),
    ADVANCED("Avanzado", "Entreno hace más de un año", 3),
}

@Serializable
enum class Equipment(val label: String) {
    NONE("Sin equipamiento (en casa)"),
    DUMBBELLS("Mancuernas"),
    BANDS("Bandas elásticas"),
    BAR("Barra o paralelas"),
    GYM("Gimnasio completo"),
}

@Serializable
enum class Condition(val label: String, val advice: String) {
    KNEE("Rodilla", "Evitamos saltos y flexión profunda de rodilla."),
    LOWER_BACK("Zona lumbar", "Evitamos cargar peso sobre la espalda baja y la flexión con carga."),
    SHOULDER("Hombro", "Evitamos empujar peso por encima de la cabeza y los fondos."),
    WRIST("Muñeca", "Cambiamos apoyos de mano por antebrazos o puños."),
    ANKLE("Tobillo", "Evitamos saltos e impacto."),
    HYPERTENSION("Presión alta", "Nada de aguantar la respiración al hacer fuerza; intensidad moderada."),
    HEART("Condición cardíaca", "Solo intensidad suave y con autorización médica."),
    ASTHMA("Asma", "Calentamiento largo y cardio progresivo; ten tu inhalador a mano."),
    DIABETES("Diabetes", "Controla tu glucosa antes y después; lleva algo dulce por si acaso."),
    PREGNANCY("Embarazo", "Solo ejercicio suave, sin impacto ni tumbarse boca arriba largo rato, y con control médico."),
}

@Serializable
data class Profile(
    val name: String = "",
    val age: Int = 30,
    val birthDate: String? = null,   // AAAA-MM-DD; si existe, la edad se calcula desde aquí
    val weightKg: Float? = null,
    val heightCm: Int? = null,
    val level: Level = Level.BEGINNER,
    val goal: Goal = Goal.HEALTH,          // objetivo principal (el primero elegido)
    val goals: List<Goal> = emptyList(),   // todos los objetivos elegidos, en orden
    val daysPerWeek: Int = 3,
    val minutesPerSession: Int = 40,
    val trainingDays: List<Int> = listOf(1, 3, 5), // 1 = lunes … 7 = domingo
    val equipment: Set<Equipment> = setOf(Equipment.NONE),
    val conditions: Set<Condition> = emptySet(),
    val medicalRestriction: Boolean = false,
    val sleepHours: Float = 7f,
    val sports: List<String> = emptyList(),          // (antiguo, sin uso)
    val sportPlans: List<SportPlan> = emptyList(),   // deportes que se suman al plan
    val split: Split = Split.AUTO,                     // cómo repartir los músculos (intermedio+)
    val classPlans: List<ClassPlan> = emptyList(),    // clases del gimnasio (semanales o de un solo día)
    val style: Style = Style.CLASSIC,                  // pesas, calistenia o las dos
    val skills: Map<String, Int> = emptyMap(),         // escalón de cada escalera de calistenia
    val skillGoal: String = "",                        // la habilidad de calistenia que persigues
    val skillsDone: Set<String> = emptySet(),          // las que ya lograste
) {
    val sportDays: List<Int> get() = sportPlans.flatMap { it.days }.distinct().sorted()
    /** Días de gimnasio: los elegidos, menos los días de deporte (ese día el deporte es el entrenamiento). */
    val gymDays: List<Int> get() = (trainingDays - sportDays.toSet() - classPlans.filter { it.weekly && it.mode == ClassMode.REPLACE }.map { it.weekday }.toSet()).distinct().sorted()
    /** Días activos (gimnasio + deporte): los demás son descanso y no rompen la racha. */
    val activeDays: List<Int> get() = (trainingDays + sportDays + classPlans.filter { it.weekly }.map { it.weekday }).distinct().sorted()
    /** Clases que tocan en una fecha (sin las que avisaste que no ibas), por hora. */
    fun classesOn(date: java.time.LocalDate): List<ClassPlan> = classPlans.filter { it.on(date) }.sortedBy { it.minuteOfDay }
    fun sportOn(weekday: Int): SportPlan? = sportPlans.firstOrNull { weekday in it.days }

    val gentleOnly: Boolean
        get() = medicalRestriction || Condition.HEART in conditions || Condition.PREGNANCY in conditions
    val noImpact: Boolean
        get() = gentleOnly || age >= 60 || Condition.KNEE in conditions || Condition.ANKLE in conditions ||
            (weightKg != null && heightCm != null && bmi() >= 32f)

    /** Edad real calculada desde la fecha de nacimiento (o la guardada si no hay fecha). */
    fun currentAge(today: java.time.LocalDate = java.time.LocalDate.now()): Int =
        birthDate?.let { runCatching { java.time.Period.between(java.time.LocalDate.parse(it), today).years }.getOrNull() } ?: age

    fun withBirthDate(date: java.time.LocalDate): Profile = copy(birthDate = date.toString(), age = java.time.Period.between(date, java.time.LocalDate.now()).years)

    val allGoals: List<Goal>
        get() = (listOf(goal) + goals).distinct()

    /** Marca o desmarca un objetivo; el primero de la lista queda como principal. */
    fun toggleGoal(g: Goal): Profile {
        val list = if (goals.isEmpty()) mutableListOf() else allGoals.toMutableList()
        if (g in list) { if (list.size > 1) list.remove(g) } else list.add(g)
        if (list.isEmpty()) list.add(g)
        return copy(goal = list.first(), goals = list)
    }

    fun bmi(): Float {
        val w = weightKg ?: return 0f
        val h = (heightCm ?: return 0f) / 100f
        return w / (h * h)
    }
}

@Serializable
enum class Sport(val label: String, val team: Boolean, val legHeavy: Boolean, val upperHeavy: Boolean) {
    BASKETBALL("Básquetbol", true, true, false),
    FOOTBALL("Fútbol", true, true, false),
    VOLLEYBALL("Vóleibol", true, true, true),
    RUNNING("Running", false, true, false),
    SWIMMING("Natación", false, false, true),
    CYCLING("Ciclismo", false, true, false),
    TENNIS("Tenis / pádel", false, true, true),
    MARTIAL("Artes marciales", false, true, true),
    DANCE("Baile", false, true, false),
    YOGA("Yoga / pilates", false, false, false),
    CLIMBING("Escalada", false, false, true),
    HIKING("Trekking", false, true, false),
}

@Serializable
data class SportPlan(val sport: Sport, val days: List<Int>, val minutes: Int = 60)

/** Una actividad hecha, antes de guardarla. */
data class Activity(val type: SessionType, val title: String, val minutes: Int)

@Serializable
enum class SessionType(val label: String) {
    ROUTINE("Rutina de Forja"),
    GYM("Gimnasio"),
    SPORT_TEAM("Deporte grupal"),
    SPORT_SOLO("Deporte individual"),
    CLASS("Clase de gimnasio"),
    CARDIO("Caminar / trotar / bici"),
    OTHER("Otro"),
}

@Serializable
enum class Personality(val label: String, val sub: String) {
    MOTIVATOR("Motivador", "Te anima siempre"),
    SERGEANT("Sargento", "Directo y exigente"),
    ZEN("Zen", "Calma y constancia"),
    SCIENTIST("Científico", "Te explica el porqué"),
}

@Serializable
data class PlannedExercise(
    val exerciseId: String,
    val sets: Int,
    val reps: Int = 0,        // si es por repeticiones
    val seconds: Int = 0,     // si es por tiempo
    val restSeconds: Int = 60,
    val note: String = "",
    val reason: String = "",   // por qué está este ejercicio en tu rutina
)

@Serializable
data class RoutineDay(
    val title: String,
    val focus: String,
    val weekday: Int, // 1..7
    val warmup: List<PlannedExercise>,
    val main: List<PlannedExercise>,
    val cooldown: List<PlannedExercise>,
    val estimatedMinutes: Int,
    val why: String = "",
    val sport: Sport? = null,
)

@Serializable
data class RoutinePlan(
    val name: String,
    val goal: Goal,
    val days: List<RoutineDay>,
    val notes: List<String>,
    val week: Int = 1,
    val summary: String = "",
)

/** Sesión en curso. Vive en el teléfono: si lo bloqueas, cierras la app o se reinicia, sigue donde estaba. */
@Serializable
data class WorkoutState(
    val day: Long,
    val index: Int,
    val adapt: String = "NORMAL",
    val title: String = "",
    val startedAt: Long = System.currentTimeMillis(),
    val pausedAt: Long = 0,
    val pausedMs: Long = 0,
    val restUntil: Long = 0,
    val restTotal: Int = 0,
    val swaps: Map<String, String> = emptyMap(),              // ejercicio del plan → el que haces hoy
    val removed: Set<String> = emptySet(),
    val added: List<PlannedExercise> = emptyList(),
) {
    fun elapsedMs(now: Long = System.currentTimeMillis()): Long = ((if (pausedAt > 0) pausedAt else now) - startedAt - pausedMs).coerceAtLeast(0)
}

@Serializable
data class WidgetStyle(
    val accent: Long = 0xFFFF6A2B,   // (antiguo)
    val light: Boolean = false,      // (antiguo)
    val showFood: Boolean = true,
    val theme: Int = 0,              // 0 Como la app · 1 Océano · 2 Lima · 3 Violeta · 4 Mono
    val background: Int = 4,         // 0 Oscuro · 1 Claro · 2 Vidrio · 3 Degradado · 4 Automático (sigue al teléfono)
)

/** Temas de color para los widgets (también se usan en la vista previa de la app). */
data class WidgetTheme(val name: String, val accent: Long, val gradient: List<Long>)

val WidgetThemes = listOf(
    WidgetTheme("Como la app", 0xFFFF6A2B, listOf(0xFFFFB23F, 0xFFFF5A3C, 0xFFE0307A)),
    WidgetTheme("Océano", 0xFF5DA9FF, listOf(0xFF5DE0FF, 0xFF5DA9FF, 0xFF7B5CFF)),
    WidgetTheme("Lima", 0xFF9BE15D, listOf(0xFFD8F25D, 0xFF9BE15D, 0xFF2EC4B6)),
    WidgetTheme("Violeta", 0xFFB78CFF, listOf(0xFFFF8AD8, 0xFFB78CFF, 0xFF6A5CFF)),
    WidgetTheme("Mono", 0xFFF4F1EC, listOf(0xFFFFFFFF, 0xFFA7A39C)),
)
val WidgetBackgrounds = listOf("Oscuro", "Claro", "Vidrio", "Degradado", "Automático")

/** Nivel de la llama según la racha. */
enum class FlameLevel(val label: String, val colors: List<Long>) {
    NONE("Sin racha", listOf(0xFF5A5650, 0xFF3A3E46)),
    SPARK("Chispa", listOf(0xFFFFB23F, 0xFFFF6A2B)),
    FIRE("Fuego", listOf(0xFFFFE38A, 0xFFFF5A3C)),
    LEGEND("Fuego legendario", listOf(0xFFFFB23F, 0xFFE0307A));

    companion object {
        fun of(streak: Int) = when { streak <= 0 -> NONE; streak < 7 -> SPARK; streak < 30 -> FIRE; else -> LEGEND }
    }
}
