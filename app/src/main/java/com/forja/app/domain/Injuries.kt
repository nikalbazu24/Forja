package com.forja.app.domain

import com.forja.app.data.Condition
import com.forja.app.data.ExKind
import com.forja.app.data.Exercise
import com.forja.app.data.ExerciseLibrary
import com.forja.app.data.Muscle
import com.forja.app.data.Pattern
import com.forja.app.data.Profile
import com.forja.app.data.RoutineDay
import kotlinx.serialization.Serializable

/** Un dolor o lesión contado por la persona. No es un diagnóstico: solo ordena lo que siente y ajusta la carga. */
@Serializable
data class Injury(
    val id: Long = 0,
    val day: Long = 0,
    val zones: List<String> = emptyList(),   // ids del atlas
    val names: List<String> = emptyList(),
    val groups: List<String> = emptyList(),
    val how: String = "",
    val since: String = "",
    val pain: Int = 4,
    val worse: List<String> = emptyList(),
    val flags: List<String> = emptyList(),
    val note: String = "",
    val level: Int = 1,                       // 0 leve · 1 bajar carga · 2 pausa y evaluación profesional
    val nextCheck: Long = 0,
    val history: List<String> = emptyList(),  // "epochDay|dolor|respuesta|qué sintió|si lo limitó"
    val active: Boolean = true,
    /** Cuánto dolía el primer día; -1 si no se sabe. */
    val firstPain: Int = -1,
) {
    val title: String get() = names.joinToString(", ").ifBlank { "Molestia" }
}

/**
 * Reglas locales para lesiones. La IA (ChatGPT) podrá reemplazar [readNote] y [level]
 * para interpretar mejor lo que la persona escribe.
 */
object InjuryRules {
    val howOptions = listOf("Entrenando", "Haciendo deporte", "Por un golpe o caída", "Al despertar", "De a poco", "No sé")
    val sinceOptions = listOf("Hoy", "Esta semana", "Más de 2 semanas", "Más de 3 meses")
    val worseOptions = listOf("Al mover", "Al cargar peso", "En reposo", "De noche")
    val flagOptions = listOf("Mucha hinchazón", "No puedo apoyar o mover", "Hormigueo o pérdida de fuerza", "Sonó un crujido fuerte", "Se ve deformado", "Presión en el pecho o me falta el aire")
    private val heart = flagOptions[5]
    /** Señal que no es muscular hasta que un médico diga lo contrario: se detiene todo el entrenamiento. */
    fun stopsAll(injuries: List<Injury>) = injuries.any { it.active && heart in it.flags }
    private val urgent = setOf("No puedo apoyar o mover", "Hormigueo o pérdida de fuerza", "Se ve deformado", "Presión en el pecho o me falta el aire")

    private class Rule(
        val label: String, val muscles: Set<Muscle>, val patterns: Set<Pattern>, val condition: Condition? = null,
        val impact: Boolean = false, val out: String, val into: String,
    )

    private val rules: Map<String, Rule> = mapOf(
        "rodilla" to Rule("la rodilla", emptySet(), setOf(Pattern.SQUAT, Pattern.LUNGE), Condition.KNEE, true, "Saltos, sentadillas y estocadas", "Glúteos, tren superior y core"),
        "hombro" to Rule("el hombro", setOf(Muscle.SHOULDERS), setOf(Pattern.OVERHEAD, Pattern.PUSH), Condition.SHOULDER, false, "Empujes, press sobre la cabeza y fondos", "Piernas y core sin cargar el hombro"),
        "lumbar" to Rule("la espalda baja", setOf(Muscle.LOWER_BACK), setOf(Pattern.HINGE), Condition.LOWER_BACK, false, "Peso muerto y cargas sobre la espalda", "Core suave y ejercicios con apoyo"),
        "cuello" to Rule("el cuello", setOf(Muscle.TRAPS), setOf(Pattern.OVERHEAD), null, false, "Press sobre la cabeza y trabajo de trapecio", "Piernas, core y brazos livianos"),
        "espalda" to Rule("la espalda", setOf(Muscle.BACK, Muscle.TRAPS), setOf(Pattern.PULL), null, false, "Remos y tirones pesados", "Piernas, empujes y core suave"),
        "pecho" to Rule("el pecho", setOf(Muscle.CHEST), setOf(Pattern.PUSH), null, false, "Press y flexiones", "Piernas, espalda y core"),
        "brazo" to Rule("el brazo", setOf(Muscle.BICEPS, Muscle.TRICEPS, Muscle.FOREARMS), setOf(Pattern.ARMS), null, false, "Ejercicios de brazo y agarres pesados", "Piernas y core sin cargar los brazos"),
        "muneca" to Rule("la muñeca o mano", setOf(Muscle.FOREARMS), emptySet(), Condition.WRIST, false, "Apoyos con la palma y agarres pesados", "Apoyo en antebrazos y piernas"),
        "core" to Rule("el abdomen", setOf(Muscle.ABS, Muscle.OBLIQUES), setOf(Pattern.CORE), null, false, "Abdominales y planchas", "Piernas y brazos con apoyo"),
        "cadera" to Rule("la cadera", setOf(Muscle.GLUTES, Muscle.ADDUCTORS), setOf(Pattern.LUNGE, Pattern.SQUAT), null, true, "Estocadas, sentadillas y saltos", "Tren superior y core"),
        "muslo" to Rule("el muslo", setOf(Muscle.QUADS, Muscle.HAMSTRINGS, Muscle.ADDUCTORS), setOf(Pattern.SQUAT, Pattern.HINGE, Pattern.LUNGE), null, true, "Carreras, saltos y piernas pesadas", "Tren superior y core"),
        "pierna" to Rule("la pierna", setOf(Muscle.CALVES), setOf(Pattern.CALF), null, true, "Saltos, trote y elevación de talones", "Tren superior, glúteos y core"),
        "tobillo" to Rule("el tobillo o pie", setOf(Muscle.CALVES), setOf(Pattern.CALF, Pattern.LUNGE), Condition.ANKLE, true, "Saltos, trote y cambios de dirección", "Ejercicios sentado y tren superior"),
    )
    private val lower = setOf("rodilla", "cadera", "muslo", "pierna", "tobillo")

    fun level(pain: Int, flags: List<String>): Int = when { flags.isNotEmpty() || pain >= 8 -> 2; pain >= 4 -> 1; else -> 0 }
    fun isUrgent(flags: List<String>) = flags.any { it in urgent }

    /** Busca en el texto libre señales de alerta y zonas nombradas. */
    fun readNote(text: String): Pair<List<String>, List<String>> {
        val t = " " + text.lowercase() + " "
        fun has(vararg w: String) = w.any { it in t }
        val negated = has("no está hinchad", "no esta hinchad", "sin hinchaz", "no se hinch")
        val flags = buildList {
            if (!negated && has("hinchad", "hinchó", "hincho ", "inflamad")) add(flagOptions[0])
            if (has("no puedo apoyar", "no puedo pisar", "no puedo mover", "no lo puedo mover", "no la puedo mover")) add(flagOptions[1])
            if (!has("sin hormigueo") && has("hormigue", "adormec", "se me duerme", "sin fuerza", "perdí fuerza", "pierdo fuerza")) add(flagOptions[2])
            if (has("cruji", "sonó", "tronó", "crack")) add(flagOptions[3])
            if (has("deform", "chueco", "se salió", "fuera de lugar")) add(flagOptions[4])
            if (has("falta el aire", "me ahogo", "cuesta respirar", "presión en el pecho", "presion en el pecho", "aprieta el pecho", "opresión", "opresion", "dolor de pecho", "dolor en el pecho")) add(flagOptions[5])
        }
        val words = mapOf(
            "rodilla" to listOf("rodilla"), "hombro" to listOf("hombro"), "lumbar" to listOf("lumbar", "espalda baja", "cintura"),
            "cuello" to listOf("cuello", "cervical"), "muneca" to listOf("muñeca", " mano ", "dedo"), "brazo" to listOf("codo", "bíceps", "biceps", "tríceps", "triceps", "antebrazo"),
            "tobillo" to listOf("tobillo", " pie ", "talón", "talon"), "pierna" to listOf("pantorrilla", "gemelo", "canilla"),
            "muslo" to listOf("muslo", "cuádriceps", "cuadriceps", "isquio"), "cadera" to listOf("cadera", "ingle", "glúteo", "gluteo"),
        )
        return flags to words.filter { (_, l) -> l.any { it in t } }.keys.toList()
    }

    fun levelTitle(l: Int) = listOf("Molestia leve", "Cuidado, bajemos la carga", "Mejor que te vea un profesional")[l.coerceIn(0, 2)]
    fun levelText(i: Injury) = if (heart in i.flags) "La presión en el pecho o la falta de aire pueden venir del corazón. Si lo sientes ahora, llama a una ambulancia (131 en Chile) o ve a urgencias. No entrenes hasta que te vea un médico."
    else when (i.level) {
        0 -> "Puedes seguir entrenando sin forzar la zona."
        1 -> "Sigues entrenando el resto del cuerpo mientras esta zona descansa."
        else -> "No entrenes esta zona hasta que te evalúe un médico o kinesiólogo." + if (isUrgent(i.flags)) " Por lo que marcaste, si no puedes apoyar, se ve deformado o pierdes fuerza, ve a urgencias." else ""
    }

    fun story(i: Injury): String = listOf(
        if (i.how.isNotBlank()) "Empezó: ${i.how.lowercase()}." else "",
        if (i.since.isNotBlank()) "Desde: ${i.since.lowercase()}." else "",
        "Dolor ${i.pain} de 10.",
        if (i.worse.isNotEmpty()) "Duele más ${i.worse.joinToString(" y ") { it.lowercase() }}." else "",
        if (i.flags.isNotEmpty()) "Señales: ${i.flags.joinToString(", ") { it.lowercase() }}." else "",
        if (i.note.isNotBlank()) "“${i.note.trim()}”" else "",
    ).filter { it.isNotBlank() }.joinToString(" ")

    /** Qué sale, qué entra y a qué poner ojo. */
    fun changes(i: Injury): List<Pair<String, String>> {
        val r = i.groups.mapNotNull { rules[it] }
        return if (heart in i.flags) listOf("Pausa" to "Todo el entrenamiento, hasta que te vea un médico.")
        else if (i.level == 2) listOf(
            "Pausa" to "Todo lo que use ${r.joinToString(" y ") { it.label }.ifBlank { "esta zona" }}, hasta que te evalúen.",
            "Sigue" to "Solo lo que no la toca y no te provoque dolor.",
        ) else listOf(
            (if (i.level == 0) "Baja" else "Sale") to r.joinToString(". ") { it.out } + ".",
            "Entra" to r.joinToString(". ") { it.into } + ".",
            "Ojo" to "Si un ejercicio duele más de 3 de 10, páralo y cámbialo.",
        )
    }

    fun report(i: Injury): String = buildString {
        append("Informe de Forja: ${i.title}\n")
        append("Fecha: ${java.time.LocalDate.ofEpochDay(i.day).format(java.time.format.DateTimeFormatter.ofPattern("dd-MM-yyyy"))}\n\n")
        append(story(i)).append("\n\n")
        if (i.history.isNotEmpty()) {
            append("Seguimiento:\n")
            notes(i).forEach { n -> append("• ${java.time.LocalDate.ofEpochDay(n.day).format(java.time.format.DateTimeFormatter.ofPattern("dd-MM"))}: ${line(n)}\n") }
            append("\n")
        }
        append("Este registro ordena lo que siente la persona. No es un diagnóstico ni reemplaza una evaluación médica.")
    }

    val signOptions = listOf("Rigidez", "Hinchazón", "Pinchazos", "Debilidad", "Tirantez", "Nada nuevo")
    val limitOptions = listOf("No", "Un poco", "Mucho")
    /** Una línea del registro diario. */
    class Note(val day: Long, val pain: Int, val answer: String, val signs: List<String>, val limit: String)
    fun notes(i: Injury): List<Note> = i.history.mapNotNull { h -> val p = h.split("|"); val d = p[0].toLongOrNull() ?: return@mapNotNull null; Note(d, p.getOrNull(1)?.toIntOrNull() ?: 0, p.getOrElse(2) { "" }, p.getOrElse(3) { "" }.split(",").filter { it.isNotBlank() }, p.getOrElse(4) { "" }) }
    private fun line(n: Note) = listOf(if (n.answer.isBlank()) "" else n.answer.lowercase(), "dolor ${n.pain} de 10", n.signs.joinToString(" y ") { it.lowercase() }, when (n.limit) { "" -> ""; "No" -> "no lo limitó"; else -> "lo limitó ${n.limit.lowercase()}" }).filter { it.isNotBlank() }.joinToString(", ")
    /** Hoy conviene que lo vea un profesional: duele mucho, empeora con dolor, o hay hinchazón o debilidad que limita. */
    fun worrying(answer: String, pain: Int, signs: Collection<String>, limit: String) = pain >= 8 || (answer == "Peor" && pain >= 5) || (limit == "Mucho" && ("Hinchazón" in signs || "Debilidad" in signs))

    /** El último día que contaste cómo seguía. */
    fun lastAnswer(i: Injury): Long = i.history.lastOrNull()?.substringBefore("|")?.toLongOrNull() ?: i.day
    /** Mientras siga activa, se pregunta todos los días, una vez por día. */
    fun due(i: Injury, today: Long): Boolean = i.active && today > lastAnswer(i)

    /** Respuesta al seguimiento: ajusta el nivel. Si respondes dos veces el mismo día, vale la última. */
    fun followUp(i: Injury, answer: String, pain: Int, today: Long, signs: List<String> = emptyList(), limit: String = ""): Injury {
        val before = i.history.filter { it.substringBefore("|") != "$today" }
        val hist = before + "$today|$pain|$answer|${signs.joinToString(",")}|$limit"
        val first = if (i.firstPain >= 0) i.firstPain else if (i.history.isEmpty()) i.pain else -1
        if (answer == "Ya no me duele") return i.copy(active = false, pain = 0, history = hist, firstPain = first)
        val tooLong = today - i.day >= 14 && answer != "Mejor"
        val level = when {
            worrying(answer, pain, signs, limit) || tooLong -> 2
            // Preguntando a diario, un mal día con poco dolor baja la carga; si se repite o duele harto, pide evaluación.
            answer == "Peor" -> if (i.level == 2 || before.lastOrNull()?.split("|")?.getOrNull(2) == "Peor") 2 else 1
            i.level == 2 && isUrgent(i.flags) -> 2      // solo un profesional levanta una señal de alerta
            answer == "Mejor" -> level(pain, emptyList())
            else -> maxOf(i.level.coerceAtMost(2), level(pain, emptyList()))
        }
        return i.copy(pain = pain, level = level, history = hist, nextCheck = today + 1, firstPain = first)
    }

    private fun hits(ex: Exercise, r: Rule, level: Int): Boolean {
        val cond = r.condition != null && r.condition in ex.avoidIf
        val impact = r.impact && ex.impact
        if (level == 0) return cond || impact
        val primary = ex.primary.any { it in r.muscles } || ex.pattern in r.patterns
        return cond || impact || primary || (level == 2 && ex.secondary.any { it in r.muscles })
    }

    fun conflicts(ex: Exercise, injuries: List<Injury>): Injury? =
        injuries.firstOrNull { i -> i.active && i.groups.any { g -> rules[g]?.let { hits(ex, it, i.level) } == true } }

    fun label(i: Injury): String = i.groups.mapNotNull { rules[it]?.label }.distinct().joinToString(" y ").ifBlank { "tu molestia" }

    /** Aviso para una clase que exige la zona lesionada. */
    fun classWarning(cls: com.forja.app.data.GymClass, injuries: List<Injury>): String? {
        if (stopsAll(injuries)) return "Marcaste presión en el pecho o falta de aire. No vayas a clases hasta que te vea un médico."
        val i = injuries.firstOrNull { it.active } ?: return null
        val legs = i.groups.any { it in lower } && (cls.impact || cls.work == com.forja.app.data.ClassWork.LEGS || cls.work == com.forja.app.data.ClassWork.STRENGTH)
        val upper = i.groups.any { it !in lower } && (cls.work == com.forja.app.data.ClassWork.STRENGTH || cls.group == "Combate")
        if (!legs && !upper) return null
        return if (i.level == 2) "Estás cuidando ${label(i)}. No te recomiendo esta clase hasta que te evalúen."
        else "Estás cuidando ${label(i)}. Avísale a tu instructor antes de empezar y sáltate lo que duela."
    }

    /** Cambia o quita los ejercicios que exigen la zona lesionada. */
    fun apply(day: RoutineDay, injuries: List<Injury>, profile: Profile): RoutineDay {
        val act = injuries.filter { it.active }
        if (act.isEmpty()) return day
        val used = (day.warmup + day.main + day.cooldown).map { it.exerciseId }.toMutableSet()
        val pool = ExerciseLibrary.available(profile).filter { conflicts(it, act) == null && (it.kind == ExKind.STRENGTH || it.kind == ExKind.CORE) }
        val main = day.main.mapNotNull { pe ->
            val ex = ExerciseLibrary.get(pe.exerciseId) ?: return@mapNotNull null
            val inj = conflicts(ex, act)
            if (inj == null) {
                // Molestia leve: el ejercicio sigue, con una serie menos si toca la zona.
                val soft = act.any { i -> i.level == 0 && i.groups.any { g -> rules[g]?.let { hits(ex, it, 1) } == true } }
                return@mapNotNull if (soft) pe.copy(sets = (pe.sets - 1).coerceAtLeast(1), note = "Con menos peso: estás cuidando la zona.") else pe
            }
            if (ex.kind == ExKind.CARDIO) return@mapNotNull null
            val alt = pool.firstOrNull { it.id !in used && it.kind == ex.kind } ?: pool.firstOrNull { it.id !in used } ?: return@mapNotNull null
            used += alt.id
            pe.copy(
                exerciseId = alt.id,
                reps = if (alt.timed) 0 else pe.reps.takeIf { it > 0 } ?: 12,
                seconds = if (alt.timed) (pe.seconds.takeIf { it in 1..90 } ?: 30) else 0,
                note = "", reason = "Reemplaza a ${ex.name.lowercase()} mientras cuidas ${label(inj)}.",
            )
        }
        fun clean(l: List<com.forja.app.data.PlannedExercise>) = l.filter { pe -> ExerciseLibrary.get(pe.exerciseId)?.let { conflicts(it, act) == null } == true }
        return day.copy(warmup = clean(day.warmup), main = main, cooldown = clean(day.cooldown))
    }
}
