package com.forja.app.domain.ai

import com.forja.app.data.ExKind
import com.forja.app.data.ExerciseLibrary
import com.forja.app.data.Goal
import com.forja.app.data.Muscle
import com.forja.app.data.Pattern
import com.forja.app.data.Profile
import com.forja.app.data.RoutinePlan

/** Tu rutina comparada con lo que recomiendan la ACSM y la OMS. Cuenta series; no inventa puntajes. */
class PlanReview private constructor(val sets: Map<Zone, Float>, val days: Map<Zone, Int>, val cardioMinutes: Int, private val profile: Profile) {

    /** Zonas grandes: una serie cuenta entera para el músculo principal y media para los que ayudan. */
    enum class Zone(val label: String, val muscles: Set<Muscle>) {
        CHEST("pecho", setOf(Muscle.CHEST)), BACK("espalda", setOf(Muscle.BACK)), SHOULDERS("hombros", setOf(Muscle.SHOULDERS)),
        QUADS("cuádriceps", setOf(Muscle.QUADS)), POSTERIOR("glúteos y femorales", setOf(Muscle.GLUTES, Muscle.HAMSTRINGS)), ABS("abdomen", setOf(Muscle.ABS, Muscle.OBLIQUES)),
    }

    private val growth = profile.allGoals.any { it == Goal.MUSCLE || it == Goal.TONE }
    val target = if (growth) 10f else 4f
    val low get() = Zone.entries.filter { (sets[it] ?: 0f) < target * .85f }.sortedBy { sets[it] ?: 0f }
    val once get() = Zone.entries.filter { (days[it] ?: 0) < 2 }

    private fun n(f: Float) = Math.round(f).let { "$it" }
    fun volumeLine(): String? = if (sets.isEmpty()) null else "En tu rutina: " + Zone.entries.filter { it in sets }.sortedByDescending { sets[it] }.joinToString(", ") { "${it.label} ${n(sets.getValue(it))}" } + " series por semana."
    fun cardioLine(): String = if (cardioMinutes == 0) "Tu rutina no tiene cardio anotado. Caminar entre semana también suma." else "Tu rutina suma unos $cardioMinutes minutos entre cardio y deporte."

    fun text(): String {
        if (sets.isEmpty()) return "Tu plan no tiene días de fuerza. Para la salud se recomiendan al menos 2 por semana, además del cardio."
        val good = mutableListOf<String>(); val watch = mutableListOf<String>()
        if (once.isEmpty()) good += "trabajas todos los grupos grandes 2 o más veces por semana"
        else watch += "${once.joinToString(" y ") { it.label }} ${if (once.size == 1) "aparece" else "aparecen"} menos de 2 veces por semana"
        if (low.isEmpty()) good += if (growth) "llegas a unas 10 series semanales por grupo" else "tienes series suficientes para mantener y mejorar tu salud"
        else if (growth) watch += "para ganar músculo faltan series en ${low.take(3).joinToString(" y ") { "${it.label} (${n(sets[it] ?: 0f)})" }}; la referencia son unas 10 por semana"
        if (cardioMinutes >= 150) good += "cumples los 150 minutos de actividad que recomienda la OMS"
        else watch += if (cardioMinutes == 0) "no hay cardio en tu rutina; la OMS recomienda unos 150 minutos de actividad a la semana, y caminar rápido cuenta" else "sumas unos $cardioMinutes de los 150 minutos semanales de actividad que recomienda la OMS; caminar rápido cuenta"
        return buildString {
            append("Revisé tu rutina con lo que recomiendan la ACSM y la OMS.")
            if (good.isNotEmpty()) append("\n\nBien: ${good.joinToString("; ")}.")
            if (watch.isNotEmpty()) append("\n\nPara mirar: ${watch.joinToString("; ")}.")
            if (profile.gentleOnly) append("\n\nPor tu condición, no subas la exigencia sin tu médico.")
            else if (growth && low.isNotEmpty() && profile.minutesPerSession < 45) append("\n\nCon ${profile.minutesPerSession} minutos por sesión es normal quedar por debajo: igual vas a avanzar. Un día o unos minutos más ayudarían.")
        }
    }

    companion object {
        fun of(plan: RoutinePlan, profile: Profile): PlanReview {
            val sets = HashMap<Zone, Float>(); val days = HashMap<Zone, Int>(); var cardio = 0
            plan.days.forEach { d ->
                if (d.sport != null) { cardio += d.estimatedMinutes; return@forEach }
                val today = HashMap<Zone, Float>()
                d.main.forEach { pe ->
                    val ex = ExerciseLibrary.get(pe.exerciseId) ?: return@forEach
                    if (ex.kind == ExKind.CARDIO || ex.pattern == Pattern.CARDIO) { cardio += pe.sets * pe.seconds / 60; return@forEach }
                    if (ex.kind == ExKind.MOBILITY) return@forEach
                    Zone.entries.forEach { z ->
                        val w = if (ex.primary.any { it in z.muscles }) 1f else if (ex.secondary.any { it in z.muscles }) .5f else 0f
                        if (w > 0) { sets.merge(z, pe.sets * w, Float::plus); today.merge(z, pe.sets * w, Float::plus) }
                    }
                }
                today.filterValues { it >= 2f }.keys.forEach { days.merge(it, 1, Int::plus) }
            }
            return PlanReview(sets, days, cardio, profile)
        }
    }
}
