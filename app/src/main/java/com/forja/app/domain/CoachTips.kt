package com.forja.app.domain

import com.forja.app.data.RoutinePlan
import kotlinx.serialization.Serializable
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Los apartados del Coach. */
enum class TipArea(val label: String) { TRAIN("Entrenar"), PROGRESS("Progreso"), RECOVER("Recuperar"), FOOD("Comer"), CARE("Cuidarte") }

/**
 * Un consejo del Coach. Siempre dice de qué dato tuyo sale.
 * [key] identifica su contenido: si cambia, vuelve a contar como nuevo. [cmd] es lo que hace el botón:
 * "go:ruta", "tab:n", "day:n" (sumar un día), "load:ejercicio" (usar el peso propuesto hoy), "goal:AAAA-MM|n" o "checkin".
 */
@Serializable
data class Tip(
    val id: String, val area: TipArea, val icon: String, val title: String, val sub: String, val text: String, val source: String,
    val action: String = "", val cmd: String = "", val key: String = id, val weight: Int = 0,
)

/** Todos los consejos de la app, en un solo lugar. Reglas propias sobre tus registros, sin internet. */
object CoachTips {
    private val es = Locale("es", "CL")
    private fun n(k: Int, one: String, many: String) = "$k ${if (k == 1) one else many}"

    /** El consejo destacado: el más importante que no hayas dejado para después hoy. */
    fun top(tips: List<Tip>, later: Set<String> = emptySet()): Tip? = tips.filter { it.weight > 0 && it.key !in later }.maxByOrNull { it.weight }

    fun all(s: Snapshot, plan: RoutinePlan?): List<Tip> {
        val today = s.today.toEpochDay(); val p = HealthRules.profile(s.profile, s.health, s.healthPrefs, today); val slept = if (s.healthPrefs.on && s.healthPrefs.sleep) HealthRules.sleepAverage(s.health, today) else null
        // Con una alarma de salud activa no hay consejos ni metas: primero el médico.
        if (InjuryRules.stopsAll(s.injuries)) return listOf(
            Tip("stop", TipArea.CARE, "medical", "Tu entrenamiento está en pausa", "Primero, una evaluación médica",
                "Marcaste presión en el pecho o falta de aire. No retomes hasta que un profesional de salud te evalúe. Si lo sientes ahora, llama al 131.",
                "Sale de lo que marcaste en Molestias.", "Ver lo que marqué", "go:injury", weight = 100),
        )
        val out = mutableListOf<Tip>()
        val ready = WellbeingRules.readiness(s.entry)
        val undone = s.entry?.trained != true
        val monday = s.today.minusDays((s.today.dayOfWeek.value - 1).toLong())

        // ── Entrenar
        s.todayRoutine?.takeIf { undone }?.let { d ->
            d.main.firstNotNullOfOrNull { pe -> Progression.suggest(pe, s.sets, s.injuries, s.entry, today)?.let { pe to it } }?.let { (pe, g) ->
                val up = g.reps != null || (g.weight ?: 0f) > (Stats.lastDay(s.sets, pe.exerciseId, today).maxOfOrNull { it.weight } ?: 0f)
                out += Tip("load", TipArea.TRAIN, "up", if (up) "Hoy puedes subir un poco" else "Hoy, un poco menos de peso", g.short, g.text, "Sale de tus dos últimas sesiones con ese ejercicio.",
                    g.weight?.let { "Usar ${MeasureRules.fmt(it)} kg hoy" } ?: "Usar ${g.reps} repeticiones hoy", "load:${pe.exerciseId}", "load-${g.short}", 70)
            }
            if (d.why.isNotBlank()) out += Tip("why", TipArea.TRAIN, "gym", "Por qué toca esto hoy", d.title, d.why, "Sale de tu rutina y tus días de deporte.", "Ver la rutina", "tab:1", weight = 30)
        }
        if (s.sessions.isEmpty()) out += Tip("first", TipArea.TRAIN, "gym", "Tu primera sesión", "Empieza con poco peso", "Anota con qué peso hiciste cada serie. Desde la segunda vez podré decirte cuánto avanzaste.", "Aún no tienes sesiones registradas.", "Ver la rutina", "tab:1", weight = 65)
        else if (s.sets.isEmpty()) out += Tip("sets", TipArea.TRAIN, "gym", "Un dato que ayuda mucho", "Marca tus series con peso", "Anota el peso de cada serie mientras entrenas. Con eso te digo cuándo conviene subir.", "Aún no marcas series con peso.", "Ver la rutina", "tab:1", weight = 40)
        val fewer = Insights.lowConsistency(s)
        if (fewer != null) out += Tip("days", TipArea.TRAIN, "calendar", fewer.title, "Un plan que te quede cómodo", fewer.text, "Sale de tus últimas 4 semanas.", "Cambiar mis días", "go:profile", weight = 60)
        Coaching.advise(p).forEach { a ->
            // Si vienes haciendo menos días de los que planificaste, o recién vuelves, no se pide sumar otro.
            if (a.addDay != null && (fewer != null || s.comingBack || s.injuries.isNotEmpty())) return@forEach
            out += when {
                a.title.startsWith("¿Sumamos") -> Tip("add", TipArea.TRAIN, "calendar", a.title, a.addDay?.let { "El ${Coaching.dayName(it)} está libre" } ?: "Para llegar antes a tu objetivo", a.text, "Sale de tu objetivo y tus días activos.",
                    a.addDay?.let { "Sumar el ${Coaching.dayName(it)}" }.orEmpty(), a.addDay?.let { "day:$it" }.orEmpty())
                a.title == "Meta de la semana" -> Tip("who", TipArea.TRAIN, "walk", "150 minutos a la semana", "La meta de la OMS", a.text, "Sale de tus días, minutos y deportes.")
                a.title == "Constancia" -> Tip("steady", TipArea.TRAIN, "up", a.title, "Sumar semanas seguidas", a.text, "Sale de tu objetivo: tonificar.")
                a.title == "Sube poco a poco" -> Tip("slow", TipArea.TRAIN, "up", a.title, "El cardio, sin apuro", a.text, "Sale de tu objetivo: resistencia.")
                a.title == "Muévete entre días" -> Tip("move", TipArea.TRAIN, "walk", a.title, "Caminar también suma", a.text, "Sale de tu objetivo: salud general.")
                a.title.startsWith("Descansar") -> Tip("rest", TipArea.RECOVER, "spa", a.title, "Deja un día libre", a.text, "Sale de tus días activos.")
                a.title == "Tu sueño" && slept != null -> Tip("sleep", TipArea.RECOVER, "moon", a.title, "En promedio, ${HealthRules.time(slept)}", "Con 7 a 9 horas recuperas mejor, tienes menos hambre y rindes más. Prueba acostarte 20 minutos antes esta semana.", "Sale de tus últimas noches, según tu reloj.", "Ver mi sueño", "go:health", "sleep-${slept / 30}", 35)
                a.title == "Tu sueño" -> Tip("sleep", TipArea.RECOVER, "moon", a.title, "Duermes ${MeasureRules.fmt(p.sleepHours)} horas", "Con 7 a 9 horas recuperas mejor, tienes menos hambre y rindes más. Prueba acostarte 20 minutos antes esta semana.", "Sale de Mis datos.", "Actualizar mis datos", "go:profile")
                a.title == "La comida manda" -> Tip("plate", TipArea.FOOD, "food", a.title, "Medio plato de verduras", a.text, "Sale de tu objetivo: bajar de peso.")
                a.title == "Proteína" -> Tip("protein", TipArea.FOOD, "food", "Proteína en cada comida", "Huevo, pollo, legumbres o lácteos", "El músculo la necesita para recuperarse y crecer. Repartirla en el día es más fácil que juntarla en la cena.", "Sale de tu objetivo: ganar músculo.")
                a.title == "Con tu médico" -> Tip("doctor", TipArea.CARE, "medical", a.title, "Antes de empezar", a.text, "Sale de lo que marcaste en Tu salud.")
                a.title == "Diabetes" -> Tip("sugar", TipArea.CARE, "medical", a.title, "Mide tu glucosa", a.text, "Sale de lo que marcaste en Tu salud.")
                a.title == "Presión alta" -> Tip("pressure", TipArea.CARE, "medical", a.title, "Respira al hacer fuerza", a.text, "Sale de lo que marcaste en Tu salud.")
                a.title == "Asma" -> Tip("asthma", TipArea.CARE, "medical", a.title, "Calentamiento largo", a.text, "Sale de lo que marcaste en Tu salud.")
                a.title == "Equilibrio" -> Tip("balance60", TipArea.CARE, "spa", a.title, "Ejercicios a una pierna", a.text, "Sale de tu edad.")
                a.title.startsWith("Cuida tus") -> Tip("joints", TipArea.CARE, "spa", a.title, "Bajo impacto para empezar", a.text, "Sale de tu peso y estatura.")
                else -> Tip("sport", TipArea.RECOVER, "sport", "Antes y después de tu ${a.title.removePrefix("Tu ")}", "Calienta 10 minutos", a.text, "Sale de tu deporte de la semana.")
            }
        }
        if (plan != null) {
            val about = listOf("Tus días de deporte", "Tienes muchos", "Combinamos", "Duermes menos")
            val text = (listOf(plan.summary) + plan.notes.filter { x -> about.any { x.startsWith(it) } }).filter { it.isNotBlank() }.joinToString("\n\n")
            if (text.isNotBlank()) out += Tip("plan", TipArea.TRAIN, "gym", "Cómo funciona tu plan", "La idea detrás de tu semana", text, "Sale de cómo se armó tu rutina.", "Editar mi rutina", "go:routine_edit")
        }

        // ── Progreso
        if (s.sessions.isNotEmpty()) {
            val weeks = Stats.weeks(s.sessions, s.sets, s.today, 8); val days = weeks.last().minutes.count { it > 0 }; val goal = p.activeDays.size
            val left = goal - days
            out += if (goal in 1..days) Tip("week", TipArea.PROGRESS, "chart", "Semana cumplida", "$days de $goal días y ${weeks.last().total} minutos", "Hiciste los días que te propusiste. Lo que queda de semana es para disfrutarlo.\n\n${Insights.readWeeks(weeks, goal)}", "Sale de tus sesiones registradas.", "Ver mi progreso", "tab:2", "weekdone-$monday", 45)
            else Tip("week", TipArea.PROGRESS, "chart", "Cómo va tu semana", if (goal > 0) "$days de $goal días y ${weeks.last().total} minutos" else "${weeks.last().total} minutos", (if (goal > 0) "Para completarla te ${if (left == 1) "queda 1 día activo" else "quedan $left días activos"}.\n\n" else "") + Insights.readWeeks(weeks, goal), "Sale de tus sesiones registradas.", "Ver mi progreso", "tab:2", weight = 10)
        }
        Insights.record(s)?.let { r -> out += Tip("record", TipArea.PROGRESS, "trophy", r.title, "Tu mejor marca de estos días", r.text, "Sale de tus series marcadas.", "Ver mi fuerza", "go:progress/strength", "record-${r.title}-${r.text}", 55) }
        Insights.balance(s)?.let { b -> out += Tip("back", TipArea.PROGRESS, "balance", b.title, "Más pecho que espalda este mes", b.text, "Sale de tus series de las últimas 4 semanas.", "Editar mi rutina", "go:routine_edit", weight = 50) }
        val groups = Stats.muscleSets(s.sets, today - 28)
        if (groups.sum() >= 12) {
            val zero = Stats.groups.zip(groups).filter { it.second == 0 }.map { it.first.lowercase() }
            out += Tip("muscles", TipArea.PROGRESS, "body", "Qué músculos trabajaste", if (zero.isEmpty()) "Todos los grupos en 4 semanas" else "Sin series de ${zero.first()}",
                (if (zero.isNotEmpty()) "En 4 semanas no marcaste series de ${zero.joinToString(" ni de ")}. " else "") + "No tienen que quedar iguales: las piernas suelen llevar más series, y los brazos ya ayudan en pecho y espalda.", "Sale de tus series de las últimas 4 semanas.", "Ver músculos", "go:progress/muscles")
        }
        Achievements.all(s).filter { !it.earned && it.goal > 1 && it.now > 0 }.maxByOrNull { it.now / it.goal.toFloat() }?.let { a ->
            out += Tip("goal", TipArea.PROGRESS, "trophy", "Un logro cerca: ${a.title.replaceFirstChar { it.lowercase() }}", "Llevas ${a.now} de ${a.goal}", "${a.how}. Te ${if (a.goal - a.now == 1) "falta 1" else "faltan ${a.goal - a.now}"}.", "Sale de lo que ya registraste.", "Ver mis logros", "go:achievements", "goal-${a.id}")
        }

        // ── Recuperar
        if (s.comingBack) out += Tip("return", TipArea.RECOVER, "spa", "Qué bueno verte", "Hoy, la versión suave", "Pasaron ${s.daysSinceLast} días desde tu último registro. Hoy basta con una serie menos y sin buscar récords.", "Sale de tus sesiones registradas.", "Ver qué toca hoy", "tab:0", "return-${s.lastSession}", 90)
        if (ready == Readiness.EASY || ready == Readiness.REST) out += Tip("ready", TipArea.RECOVER, "spa", ready.label, if (ready == Readiness.REST) "Caminar suave ya suma" else "Una serie menos por ejercicio",
            if (ready == Readiness.REST) "Por cómo dormiste y te sientes, hoy rinde más recuperar. Un descanso así no te hace perder lo avanzado." else (if (s.entry?.checkinDone == true) "Por tu chequeo" else "Por cómo dormiste") + ", hoy conviene bajar un poco: una serie menos por ejercicio y sin buscar récords.", if (s.entry?.checkinDone == true) "Sale de tu chequeo de hoy." else "Sale de lo que midió tu reloj anoche.", "Ver qué toca hoy", "tab:0", "ready-$today-$ready", 80)

        if (s.healthPrefs.on) {
            HealthRules.pulseUp(s.health, today)?.let { (now, avg) -> out += Tip("pulse", TipArea.RECOVER, "spa", "Tu pulso en reposo subió", "$now hoy, $avg en promedio", "Puede pasar por dormir mal, por estrés, por calor o por un entreno fuerte. Hoy ve suave y descansa. Si te sientes mal o sigue alto varios días, consulta a un profesional de salud.", "Sale de lo que midió tu reloj.", "Ver mi pulso", "go:health", "pulse-$today", 60) }
            val steps = s.health.filter { it.epochDay in today - 7 until today && it.steps > 0 }.map { it.steps }
            if (s.healthPrefs.move && steps.size >= 4 && steps.average() < 5000) out += Tip("steps", TipArea.TRAIN, "walk", "Más pasos en tu día", "En promedio, ${WaterPrefs.thousands(steps.average().toInt())} al día", "Una caminata de 10 minutos después de almorzar suma cerca de mil pasos y ayuda a recuperar mejor entre entrenos.", "Sale de tus últimos 7 días, según tu reloj.", "Ver mis pasos", "go:health", "steps-$monday", 20)
        }

        // ── Comer
        val month = YearMonth.from(s.today)
        val r = FoodRules.month(s.days.filter { YearMonth.from(LocalDate.ofEpochDay(it.epochDay)) == month }, emptyList())
        val total = r.good + r.soSo + r.junk
        if (total >= 5) {
            val next = month.plusMonths(1); val name = month.format(DateTimeFormatter.ofPattern("MMMM", es))
            out += Tip("food", TipArea.FOOD, "calendar", "Tu comida de $name", "${r.good} ${if (r.good == 1) "día sano" else "días sanos"} de $total", "${r.pattern} ${r.advice}", "Sale de lo que marcaste cada día.",
                "Meta de ${next.format(DateTimeFormatter.ofPattern("MMMM", es))}: máximo ${n(r.nextMax, "día", "días")} de chatarra", "goal:$next|${r.nextMax}", "food-$month")
        } else out += Tip("foodlog", TipArea.FOOD, "calendar", "Anota cómo comes", "Un toque al día en Inicio", "Marca si comiste sano, más o menos o chatarra. Con 5 días te muestro cuándo aparece la chatarra y qué probar.", "Este mes llevas ${n(total, "día marcado", "días marcados")}.", "Marcar mis días", "go:diary")

        // ── Cuidarte
        if (ready == Readiness.STOP && s.injuries.isEmpty()) out += Tip("pain", TipArea.CARE, "medical", "Cuidemos ese dolor", "Marca dónde te duele", "Muéstrame la zona y saco de tu rutina lo que la exige. ${Readiness.STOP.advice}", "Sale de tu chequeo de hoy.", "Marcar la zona", "go:injury", "pain-$today", 100)
        s.injuries.forEach { i ->
            out += Tip("injury-${i.id}", TipArea.CARE, "healing", "Estamos cuidando ${InjuryRules.label(i)}", if (InjuryRules.due(i, today)) "Cuéntame cómo sigue" else "Tu rutina está adaptada", "Saqué o cambié los ejercicios que exigen esa zona. Si el dolor sube, o no baja en unos días, consulta a un profesional de salud.", "Sale de lo que marcaste en Molestias.", "Contar cómo va", "go:injury", "injury-${i.id}-${InjuryRules.lastAnswer(i)}", if (InjuryRules.due(i, today)) 75 else 0)
        }
        if (plan != null) {
            val care = plan.notes.filter { x -> listOf("Por tu condición", "Calentamiento más", "Eres menor", "Rutina sin impacto", "Empezamos", "Siempre").any { x.startsWith(it) } || p.conditions.any { c -> x.startsWith("${c.label}:") } }
            if (care.isNotEmpty()) out += Tip("care", TipArea.CARE, "shield", "Cuidados de tu rutina", if (p.conditions.isEmpty()) "Cuándo detenerte" else "Según lo que marcaste", care.joinToString("\n\n"), "Sale de Mis datos y tu rutina.", "Ver mis datos", "go:profile")
        }
        return out.sortedBy { it.area.ordinal }
    }
}
