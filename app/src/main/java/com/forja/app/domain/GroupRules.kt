package com.forja.app.domain

import com.forja.app.data.DayEntry
import com.forja.app.data.GroupMember
import com.forja.app.data.TeamGroup
import java.time.LocalDate

/** Textos y reglas del grupo que no necesitan internet. La racha la calcula el servidor, igual para todos. */
object GroupRules {
    /** Lo único que el grupo sabe de un día tuyo: entrenaste, descansabas o te tocaba y no entrenaste. Una molestia que detiene todo cuenta como descanso. */
    fun state(e: DayEntry?, date: LocalDate, active: List<Int>, stopped: Boolean = false): String {
        val rest = stopped || active.isEmpty() || StreakRules.isRestDay(date, active, e)
        return if (e?.trained == true) { if (rest) "x" else "y" } else if (rest) "r" else "m"
    }

    val rules = listOf(
        Triple("half", "La mitad de quienes les tocaba entrenar", "Recomendado. Un mal día de alguien no arruina al grupo."),
        Triple("all", "Todos a quienes les tocaba", "Para grupos chicos y exigentes."),
        Triple("one", "Con que entrene una persona", "Para partir suave."),
    )
    fun rule(id: String) = (rules.firstOrNull { it.first == id } ?: rules[0]).second

    fun did(c: Char) = c == 'y' || c == 'x'
    fun today(m: GroupMember, d: LocalDate): Char = m.week.getOrElse(d.dayOfWeek.value - 1) { '.' }
    fun left(g: TeamGroup) = (g.need - g.trained).coerceAtLeast(1)
    fun people(n: Int) = if (n == 1) "1 persona" else "$n personas"
    fun days(n: Int) = if (n == 1) "1 día" else "$n días"

    /** Qué pasa hoy con el grupo, en una frase. */
    fun line(g: TeamGroup, d: LocalDate): String {
        val me = g.me?.let { today(it, d) } ?: '.'
        val n = left(g)
        return when {
            g.status == "done" -> if (did(me)) "Hoy el grupo cumplió, y tú sumaste." else "Hoy el grupo ya cumplió."
            g.status == "rest" -> "Hoy descansan todos. La racha sigue igual."
            did(me) -> if (n == 1) "Ya sumaste. Falta una persona para que hoy cuente." else "Ya sumaste. Faltan $n personas para que hoy cuente."
            n == 1 -> if (me == 'm') "Falta una persona para que hoy cuente. Puedes ser tú." else "Falta una persona para que hoy cuente."
            else -> "Faltan $n personas para que hoy cuente."
        }
    }

    /** A quién le toca hoy y todavía no entrena. */
    fun waiting(g: TeamGroup, d: LocalDate) = g.members.filter { !it.me && !it.blocked && !it.paused && today(it, d) == 'm' }

    fun pass(g: TeamGroup): Pair<String, String> {
        val on = g.savedOn?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
            ?: return "1 comodín esta semana" to "Si un día no llegan, salva la racha del grupo."
        val day = listOf("lunes", "martes", "miércoles", "jueves", "viernes", "sábado", "domingo")[on.dayOfWeek.value - 1]
        return "El comodín salvó el $day" to "El lunes tienen uno nuevo."
    }

    private val marks = listOf(3, 7, 14, 21, 30, 50, 75, 100, 150, 200, 300, 365)
    /** La próxima meta redonda de la racha. */
    fun next(streak: Int): Int? = marks.firstOrNull { it > streak }
    fun sub(g: TeamGroup): String {
        val n = next(g.streak)
        return listOfNotNull(if (g.best > g.streak) "Mejor racha: ${days(g.best)}." else if (g.streak >= 3) "Es la mejor que han tenido." else null,
            n?.let { if (it - g.streak == 1) "Falta 1 para llegar a $it." else "Faltan ${it - g.streak} para llegar a $it." }).joinToString(" ")
    }

    fun say(m: GroupMember): String {
        val names = listOf("lunes", "martes", "miércoles", "jueves", "viernes", "sábado", "domingo")
        val done = names.filterIndexed { i, _ -> did(m.week.getOrElse(i) { '.' }) }
        return (if (m.me) "Tú" else m.name) + if (done.isEmpty()) ": sin entrenamientos esta semana" else ": entrenó ${done.joinToString(", ")}"
    }

    /** Un solo aviso al día, en la tarde, y solo si tú puedes cambiar el resultado. */
    fun nudgeMe(groups: List<TeamGroup>, d: LocalDate): TeamGroup? =
        groups.filter { g -> g.streak > 0 && g.status == "missed" && g.need - g.trained in 1..2 && g.me?.let { today(it, d) == 'm' } == true }.maxByOrNull { it.streak }
}
