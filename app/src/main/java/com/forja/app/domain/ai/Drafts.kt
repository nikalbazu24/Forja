package com.forja.app.domain.ai

import com.forja.app.data.Condition
import com.forja.app.data.Equipment
import com.forja.app.data.ExKind
import com.forja.app.data.Exercise
import com.forja.app.data.ExerciseLibrary
import com.forja.app.data.Muscle
import com.forja.app.data.Pattern
import com.forja.app.data.PlannedExercise
import com.forja.app.data.Profile
import com.forja.app.data.RoutineDay
import com.forja.app.data.Style
import com.forja.app.domain.CaliRoutines
import com.forja.app.domain.CaliTips
import com.forja.app.domain.Calisthenics
import com.forja.app.domain.GearItem
import com.forja.app.domain.InjuryRules
import com.forja.app.domain.LocalCoach
import com.forja.app.domain.PlanBRules
import com.forja.app.domain.RoutineEngine
import kotlinx.serialization.Serializable

/** El nombre de un ejercicio en medio de una frase: «sentadilla con pulsos», pero «flexión en T». */
internal fun inline(name: String) = name.split(" ").joinToString(" ") { if (it.length == 1 && it != "A" && it != "Y") it else it.lowercase() }

/** De qué tipo es la segunda opción de un día. */
@Serializable
enum class Way(val label: String, val brief: String, val tail: String, val of: String) {
    CALI("Calistenia", "Calistenia", " en calistenia", "de calistenia"),
    HOME("En casa", "En casa", " en casa", "en casa"),
    GYM("Otra de gimnasio", "Otra", ", otra versión", "de gimnasio"),
}

/** Otra rutina para un día de tu semana. Tu plan no cambia: ese día eliges cuál hacer. */
@Serializable
data class SecondRoutine(val weekday: Int, val way: Way, val bar: Boolean = false, val day: RoutineDay, val extra: Set<Equipment> = emptySet())

/** La rutina que Pudo y tú están armando en el chat. Nada se guarda hasta que lo pides. [fresh] son los ejercicios que acaban de cambiar y [extra], lo que dijiste tener. */
data class Draft(val weekday: Int, val way: Way, val bar: Boolean, val minutes: Int, val noJump: Boolean = false, val out: Set<String> = emptySet(), val day: RoutineDay, val gym: RoutineDay, val fresh: Set<String> = emptySet(), val extra: Set<Equipment> = emptySet()) {
    val second get() = SecondRoutine(weekday, way, bar, day, extra)
}

/**
 * Arma una segunda opción para un día y la va cambiando con lo que le pides. Parte de la rutina de ese día: cada ejercicio se reemplaza
 * por uno del mismo movimiento. Nunca usa algo que choque con tus molestias, tu salud o lo que tienes para entrenar.
 */
class Drafts(private val engine: RoutineEngine) {

    // ───────────── Entender lo que pides ─────────────

    private fun has(m: String, regex: String) = Regex("\\b(?:$regex)\\b").containsMatchIn(m)
    private val noGym = """no (puedo|pueda|podre|alcanzo|alcance|voy|vaya|ire|pude|quiero)( a)?( ir| llegar)?( hoy)? al (gym|gimnasio|gim)|sin ir al (gym|gimnasio|gim)|(gym|gimnasio|gim) (esta |estara )?cerrado|cerro el (gym|gimnasio|gim)"""
    private val other = """paralel\w*|alternativ\w*|segund[oa] (opcion|rutina|version)|otras? (opcion|opciones|rutinas?|version)|opciones? de rutinas?|varias rutinas|plan b|de respaldo|(en vez|en lugar|envez) (de|del)( ir)?( al)? ?(gym|gimnasio|gim|pesas|maquinas)|$noGym"""
    private val make = """arm\w+|cre(a|ar|ame|arme|es|ases|e)|haz|hazme|hacer|hacerme|haga\w*|hicieras|genera\w*|dame|darme|pasame|quiero|quisiera|querria|necesito|prepara\w*|propon\w*|disena\w*|podrias|puedes|pudieses|pudieras|podemos|podriamos|gustaria|sugier\w*|recomiend\w*"""
    private val thing = """rutinas?|entrenamientos?|entreno|sesion|sesiones|opcion|opciones|alternativas?"""
    private val cali = """calistenia|calestenia|calistenias|peso corporal|con mi peso|(en|a) (la|una|el|un) (plaza|parque)|barras"""
    private val home = """(en|desde) (la |mi )?casa|en (un |el )?hotel|de viaje|sin (maquinas|gym|gimnasio|gim|equipo|equipamiento|implementos|pesas|nada)|con lo que tengo|con (mis |unas |las )?(mancuernas|bandas|pesas rusas)"""

    private fun days(m: String): List<Int> = (1..7).filter { has(m, LocalCoach.plain(dayName(it)) + "s?") }

    /** «Hazme una rutina paralela para el martes», «en vez del gym quiero calistenia», «hoy no puedo ir al gimnasio». */
    fun wants(message: String): Boolean {
        val m = LocalCoach.plain(message); val makes = has(m, make); val obj = has(m, thing); val way = has(m, cali) || has(m, home)
        if (has(m, "otra (vez|cosa)|amig\\w+|grupo") && !obj) return false
        return has(m, noGym) || (has(m, other) && (makes || way || obj)) || (makes && obj && (way || days(m).isNotEmpty())) || (makes && has(m, "calistenia") && (days(m).isNotEmpty() || has(m, "hoy|manana"))) ||
            (has(m, "cambi\\w+|reemplaz\\w+") && has(m, "por|a") && has(m, "rutina|dia|entrenamiento") && has(m, "calistenia"))
    }

    private fun way(m: String): Way? = when {
        has(m, cali) -> Way.CALI
        has(m, home) -> Way.HOME
        has(m, "otra (rutina|version|opcion) (de|del|para el|en el|de la) (gym|gimnasio|gim)") && !has(m, "vez|lugar") -> Way.GYM
        else -> null
    }

    // ───────────── Partir ─────────────

    fun start(message: String, f: PudoFacts): PudoReply {
        val m = LocalCoach.plain(message); val plan = f.context.plan; val today = f.snapshot.today.dayOfWeek.value
        if (InjuryRules.stopsAll(f.snapshot.injuries)) return PudoReply("Marcaste presión en el pecho o falta de aire, así que por ahora no armo rutinas. Primero que te vea un médico.")
        if (plan == null) return PudoReply("Aún no tienes rutina. En Entrenar la armo con tus objetivos, tus días y lo que tengas para entrenar. Después te hago la segunda opción.")
        val gym = plan.days.filter { it.sport == null && it.main.isNotEmpty() }.sortedBy { Math.floorMod(it.weekday - today, 7) }
        if (gym.isEmpty()) return PudoReply("Tu semana no tiene días de rutina: son solo deporte. Agrega un día en Perfil, Mis datos, y te armo las dos opciones.")
        val said = days(m).ifEmpty { if (has(m, "hoy")) listOf(today) else if (has(m, "manana") && !has(m, "(en|por|de) la manana")) listOf(today % 7 + 1) else emptyList() }
        val day = if (said.isEmpty()) gym.first() else gym.firstOrNull { it.weekday in said }
        val way = way(m)
        if (day == null) return PudoReply("El ${dayName(said.first())} no tienes rutina en tu plan. ¿Para cuál de estos la armo?", gym.sortedBy { it.weekday }.map { Choice(dayName(it.weekday).replaceFirstChar(Char::uppercase), ask(way ?: Way.CALI, it.weekday)) })
        if (way == null) return PudoReply("Claro. ¿Cómo quieres que sea la otra opción para tu ${dayName(day.weekday)}?", Way.entries.filter { it != Way.GYM || !has(m, noGym) }.map { Choice(it.label, ask(it, day.weekday)) })
        val p = f.context.profile
        val bar = way != Way.GYM && !has(m, "sin (una )?barra|no tengo barra") && (Equipment.BAR in p.equipment || has(m, "barras?|plaza|parque|paralelas"))
        val minutes = minutes(m) ?: day.estimatedMinutes.coerceIn(20, 45) / 5 * 5
        val d = build(day, way, bar, minutes, has(m, noJumpWords), emptySet(), f, things(m))
        if (d.day.main.size < 2) return PudoReply("Con lo que marcaste en tu salud y tus molestias no encuentro suficientes ejercicios para esa opción. Prueba con una caminata suave, o cuéntame si la quieres en casa o en el gimnasio.")
        val more = if (said.isEmpty() && gym.size > 1) "Partí por el ${dayName(day.weekday)}. " else ""
        return PudoReply("$more${compare(d)} Toca un ejercicio para cambiarlo, o dime qué ajustamos.", chips(d, f), draft = d)
    }

    private fun ask(w: Way, d: Int) = "Ármame una rutina ${if (w == Way.GYM) "nueva: otra rutina de gimnasio" else w.of} para el ${dayName(d)}"

    /** Los días de tu plan que aún no tienen esta segunda opción. */
    fun next(d: Draft, f: PudoFacts, have: List<SecondRoutine>): List<Choice> = f.context.plan?.days.orEmpty().filter { x -> x.sport == null && x.main.isNotEmpty() && x.weekday != d.weekday && have.none { it.weekday == x.weekday && it.way == d.way } }
        .sortedBy { Math.floorMod(it.weekday - d.weekday, 7) }.take(3).map { Choice("Armar la del ${dayName(it.weekday)}", ask(d.way, it.weekday)) }

    /** Una opción que ya guardaste, de vuelta en la mesa. */
    fun reopen(s: SecondRoutine, f: PudoFacts): PudoReply {
        val gym = f.context.plan?.days?.firstOrNull { it.weekday == s.weekday && it.sport == null && it.main.isNotEmpty() } ?: return PudoReply("El ${dayName(s.weekday)} ya no tiene rutina en tu plan. Puedes borrar esa opción en Entrenar.")
        val d = Draft(s.weekday, s.way, s.bar, s.day.estimatedMinutes.coerceIn(15, 75), day = s.day, gym = gym, extra = s.extra)
        return PudoReply("Esta es tu otra opción para el ${dayName(s.weekday)}. ¿Qué le cambiamos? Lo que guardes reemplaza a la anterior.", chips(d, f), draft = d)
    }

    private fun chips(d: Draft, f: PudoFacts): List<Choice> = listOfNotNull(
        if (d.way == Way.CALI) (if (d.bar) Choice("Sin barra") else Choice("Tengo una barra")) else if (d.way == Way.HOME && f.gear.isEmpty()) Choice("En calistenia") else null,
        Choice("Más corta").takeIf { d.minutes > 15 }, Choice("Más fácil"), Choice("Más difícil").takeIf { !f.context.profile.gentleOnly },
        Choice("Sin saltos").takeIf { d.day.main.any { ExerciseLibrary.get(it.exerciseId)?.impact == true } }, Choice("Otra distinta"), Choice("¿Por qué esta?", "¿Por qué elegiste estos ejercicios?"),
    )

    // ───────────── Armar ─────────────

    private fun things(m: String): Set<Equipment> = setOfNotNull(Equipment.DUMBBELLS.takeIf { has(m, "con (mis |unas |las )?(mancuernas|pesas|pesas rusas)|tengo (unas |dos )?(mancuernas|pesas)") }, Equipment.BANDS.takeIf { has(m, "con (mi |mis |una |unas |las )?bandas?( elasticas?)?|tengo (una |unas )?bandas?") })
    fun profile(p: Profile, way: Way, bar: Boolean, gear: List<GearItem>, extra: Set<Equipment> = emptySet()): Profile = when (way) {
        Way.CALI -> p.copy(style = Style.CALISTHENICS, equipment = setOfNotNull(Equipment.NONE, Equipment.BAR.takeIf { bar }))
        Way.HOME -> p.copy(equipment = PlanBRules.equipment(gear) + extra + setOfNotNull(Equipment.BAR.takeIf { bar }))
        Way.GYM -> p.copy(equipment = p.equipment + Equipment.GYM)
    }

    /** Ejercicios de cuello: no reemplazan un trabajo de espalda. */
    private val neck = setOf("r-chin-tuck-hold", "r-isometric-neck-side")

    /** Todo lo que se puede usar en esta opción, ya sin lo que pediste sacar. */
    private inner class Kit(val way: Way, val bar: Boolean, noJump: Boolean, val out: Set<String>, val f: PudoFacts, extra: Set<Equipment>) {
        val p = profile(f.context.profile, way, bar, f.gear, extra); private val hurt = f.snapshot.injuries; private val rank = p.level.rank
        private val strict = Condition.HEART in p.conditions || Condition.PREGNANCY in p.conditions
        private val things = f.gear.map { it.gear }.toSet()
        private val own = ExerciseLibrary.all.map { it.id }.toSet()
        private fun fine(e: Exercise, jump: Boolean) = ExerciseLibrary.available(p, listOf(e)).isNotEmpty() && InjuryRules.conflicts(e, hurt) == null && (!strict || e.id in own) && (jump || !e.impact) &&
            e.difficulty <= rank + 1 && (way == Way.GYM || PlanBRules.needs[e.id].let { n -> n == null || n in things || (way == Way.CALI && n != com.forja.app.domain.Gear.ROPE) })
        private val noJump = noJump
        val all: List<Exercise> = (if (way == Way.HOME) ExerciseLibrary.all + ExerciseLibrary.everything.filter { bar && it.id in Calisthenics.barMoves } else ExerciseLibrary.everything).distinctBy { it.id }.filter { it.id !in neck && fine(it, !noJump) }
        private val ids = all.map { it.id }.toSet()
        fun ok(id: String) = id in ids
        private val blocked = Calisthenics.ladders.flatMap { l -> l.steps.map { it.id } }.filter { it !in ids || it in out }.toSet()

        /** El escalón que te toca en la escalera de ese movimiento. */
        private fun step(pattern: Pattern, arm: Boolean, used: Set<String>): PlannedExercise? {
            val l = Calisthenics.ladders.firstOrNull { (if (arm) Pattern.PULL else pattern) in it.patterns } ?: return null; val at = Calisthenics.current(l, p)
            // Primero tu escalón; si ya está, el que sigue, y recién después uno más simple.
            val order = listOf(at, at + 1) + (at - 1 downTo 0) + (at + 2..l.steps.lastIndex)
            val s = order.mapNotNull { l.steps.getOrNull(it) }.firstOrNull { it.id !in used && it.id !in blocked && (l.steps.indexOf(it) <= at || (it.exercise?.difficulty ?: 3) <= rank) } ?: return null
            return Calisthenics.planned(s, 3, p, side(s.id), "")
        }
        fun side(id: String) = if (id in CaliTips.sides) "Por cada lado." else ""
        fun dose(e: Exercise, like: PlannedExercise?): PlannedExercise {
            Calisthenics.find(e.id)?.takeIf { way != Way.GYM && e.equipment == Equipment.NONE || e.id in Calisthenics.barMoves }?.let { (l, i) -> return Calisthenics.planned(l.steps[i], (like?.sets ?: 3).coerceIn(2, 4), p, side(e.id), "") }
            val long = e.kind == ExKind.CARDIO && way != Way.GYM
            return PlannedExercise(e.id, if (long) 3 else (like?.sets ?: 3).coerceIn(2, 4), reps = if (e.timed) 0 else like?.reps?.takeIf { it > 0 } ?: 12, seconds = if (e.timed) (if (long) 30 else like?.seconds?.takeIf { it in 10..90 } ?: 30) else 0,
                restSeconds = (like?.restSeconds ?: 60).coerceIn(30, 120), note = side(e.id))
        }
        fun ranked(l: List<Exercise>, near: Int = rank) = l.sortedWith(compareBy({ if (way == Way.HOME && it.equipment != Equipment.NONE) 0 else 1 }, { if (it.id in own) 0 else 1 }, { kotlin.math.abs(it.difficulty - near) }, { it.name.length }))

        /** Hasta [n] reemplazos para un ejercicio: el mismo movimiento primero y después los mismos músculos. */
        fun instead(e: Exercise, used: Set<String>, n: Int = 1): List<Exercise> {
            if (way == Way.GYM) return RoutineChanges.alternatives(e.id, p, hurt, used + out).filter { ok(it.id) }.take(n)
            val free = all.filter { it.id !in used && it.id !in out && it.id != e.id && (it.kind == e.kind || (it.kind != ExKind.MOBILITY && e.kind != ExKind.MOBILITY && it.kind != ExKind.CARDIO && e.kind != ExKind.CARDIO)) }
            val move = ranked(free.filter { it.pattern == e.pattern && it.primary.any { m -> m in e.primary } }); val same = ranked(free.filter { it.primary.firstOrNull() in e.primary }); val close = ranked(free.filter { it.pattern == e.pattern })
            return (move + same + close).distinctBy { it.id }.take(n)
        }

        fun replace(pe: PlannedExercise, used: Set<String>): PlannedExercise? {
            val e = ExerciseLibrary.get(pe.exerciseId) ?: return null
            if (way == Way.GYM && e.kind == ExKind.CARDIO && e.id !in out && ok(e.id) && e.id !in used) return pe
            if (way == Way.GYM) return instead(e, used).firstOrNull()?.let { RoutineChanges.replace(pe, it).copy(note = side(it.id), reason = why(e)) }
            if (way == Way.HOME && ok(e.id) && e.id !in used && e.id !in out) return pe.copy(reason = pe.reason.ifBlank { "Igual que en el gimnasio." })
            val curl = e.pattern == Pattern.ARMS && Muscle.TRICEPS !in e.primary
            val s = if (way == Way.CALI && e.kind != ExKind.CARDIO && e.kind != ExKind.MOBILITY) step(e.pattern, curl, used)?.takeIf { !curl || bar } else null
            val x = s?.copy(sets = pe.sets.coerceIn(2, 4)) ?: instead(e, used).firstOrNull()?.let { dose(it, pe) }
                // Sin barra no hay con qué tirar: algo de espalda va igual.
                ?: (if (e.pattern == Pattern.PULL) listOf("superman", "r-reverse-tabletop-hold", "r-reverse-plank").firstOrNull { it !in used && it !in out && ok(it) }?.let { dose(ExerciseLibrary.get(it)!!, pe) } else null) ?: return null
            return x.copy(reason = if (x.exerciseId == e.id) "Igual que en tu rutina." else why(e))
        }
        fun why(e: Exercise) = "En vez de ${inline(e.name)}."
        fun step(pattern: Pattern, used: Set<String>) = if (way == Way.CALI) step(pattern, false, used) else null
        fun first(pattern: Pattern, used: Set<String>): PlannedExercise? = step(pattern, used) ?: ranked(all.filter { it.pattern == pattern && it.id !in used && it.id !in out && it.kind != ExKind.MOBILITY }).firstOrNull()?.let { dose(it, null) }
        fun forMuscles(ms: Set<Muscle>, used: Set<String>): PlannedExercise? = ranked(all.filter { it.id !in used && it.id !in out && (it.kind == ExKind.STRENGTH || it.kind == ExKind.CORE) && it.primary.firstOrNull() in ms })
            .let { l -> (if (way == Way.CALI) l.firstOrNull { Calisthenics.find(it.id)?.let { (x, i) -> i <= Calisthenics.current(x, p) } == true } else null) ?: l.firstOrNull() }?.let { dose(it, null) }
    }

    private fun kit(d: Draft, f: PudoFacts) = Kit(d.way, d.bar, d.noJump, d.out, f, d.extra)
    private fun count(min: Int) = when { min <= 15 -> 3; min <= 20 -> 4; min <= 30 -> 5; min <= 40 -> 6; else -> 7 }
    private fun ids(l: List<PlannedExercise>) = l.map { it.exerciseId }.toSet()
    private fun muscles(day: RoutineDay) = day.main.flatMap { ExerciseLibrary.get(it.exerciseId)?.primary.orEmpty() }.filter { it != Muscle.HEART }.toSet()

    fun build(gym: RoutineDay, way: Way, bar: Boolean, minutes: Int, noJump: Boolean, out: Set<String>, f: PudoFacts, extra: Set<Equipment> = emptySet()): Draft {
        val k = Kit(way, bar, noJump, out, f, extra); val main = mutableListOf<PlannedExercise>()
        gym.main.forEach { pe -> if (main.size < count(minutes)) k.replace(pe, ids(main))?.let { main += it } }
        val base = if (way == Way.GYM) gym else CaliRoutines.build("", "", CaliRoutines.warm, main, CaliRoutines.calm)
        val day = gym.copy(title = gym.title.removeSuffix(way.tail) + way.tail, warmup = base.warmup.filter { k.ok(it.exerciseId) }, main = main, cooldown = base.cooldown.filter { k.ok(it.exerciseId) }, sport = null)
        return fit(Draft(gym.weekday, way, bar, minutes, noJump, out, day, gym, extra = extra), k, grow = true)
    }

    /** Ajusta la rutina a los minutos pedidos: recorta de a poco o suma ejercicios para los mismos músculos. */
    private fun fit(d: Draft, k: Kit, grow: Boolean): Draft {
        val main = d.day.main.toMutableList(); var warm = d.day.warmup; var cool = d.day.cooldown
        fun now() = d.day.copy(warmup = warm, main = main, cooldown = cool)
        fun est() = engine.estimateMinutes(now())
        if (grow) {
            val want = muscles(d.gym); var tries = 0
            while (main.size < count(d.minutes) + 1 && est() < d.minutes - 4 && tries++ < 6) {
                val used = ids(main)
                fun lacks(p: Pattern) = main.none { ExerciseLibrary.get(it.exerciseId)?.pattern == p }
                val x = (if (lacks(Pattern.CORE)) k.first(Pattern.CORE, used)?.copy(reason = "Abdomen firme para cerrar.") else null)
                    ?: want.filter { m -> main.count { ExerciseLibrary.get(it.exerciseId)?.primary?.firstOrNull() == m } < 2 }.let { k.forMuscles(it.toSet().ifEmpty { want }, used) }?.copy(reason = "Para completar los músculos de ese día.")
                    ?: listOf(Pattern.PUSH, Pattern.SQUAT, Pattern.HINGE, Pattern.LUNGE, Pattern.CORE).firstNotNullOfOrNull { k.first(it, used) }?.copy(reason = "Para completar la sesión.") ?: break
                main += x
            }
            var i = 0
            while (est() < d.minutes - 6 && i < main.size) { if (main[i].sets in 1..3 && main[i].seconds < 120) main[i] = main[i].copy(sets = main[i].sets + 1); i++ }
        }
        while (est() > d.minutes) {
            val fat = main.indices.filter { main[it].sets > 2 }.maxByOrNull { main[it].sets * 10 + it }
            when {
                main.size > count(d.minutes) -> main.removeAt(main.lastIndex)
                fat != null -> main[fat] = main[fat].copy(sets = main[fat].sets - 1)
                main.any { it.restSeconds > 75 } -> main.indices.forEach { main[it] = main[it].copy(restSeconds = main[it].restSeconds.coerceAtMost(75)) }
                cool.size > 1 -> cool = cool.dropLast(1)
                warm.size > 1 -> warm = warm.dropLast(1)
                main.size > 3 -> main.removeAt(main.lastIndex)
                else -> break
            }
        }
        val day = now(); val worked = muscles(day).take(3).joinToString(", ") { it.label.lowercase() }
        return d.copy(day = day.copy(estimatedMinutes = engine.estimateMinutes(day), why = "Tu segunda opción del ${dayName(d.weekday)}. Trabaja $worked."))
    }

    // ───────────── Analizar ─────────────

    private fun zones(day: RoutineDay): Map<PlanReview.Zone, Float> = PlanReview.Zone.entries.associateWith { z ->
        day.main.sumOf { pe -> ExerciseLibrary.get(pe.exerciseId)?.let { e -> pe.sets * (if (e.primary.any { it in z.muscles }) 1.0 else if (e.secondary.any { it in z.muscles }) .5 else 0.0) } ?: 0.0 }.toFloat()
    }.filterValues { it >= 1.5f }

    private fun list(l: List<String>) = if (l.size < 2) l.joinToString() else l.dropLast(1).joinToString(", ") + " y " + l.last()

    private fun compare(d: Draft) = judge(d).second
    private fun judge(d: Draft): Pair<String, String> {
        val g = zones(d.gym); val n = zones(d.day); val both = g.keys.filter { it in n }; val less = g.keys.filter { it !in n || n.getValue(it) < g.getValue(it) * .4f }
        val what = when (d.way) { Way.CALI -> if (d.bar) "calistenia con barra" else "calistenia sin barra"; Way.HOME -> "una rutina en casa"; Way.GYM -> "otra rutina de gimnasio" }
        val covers = when {
            g.isEmpty() || both.isEmpty() -> "Trabaja ${list(n.keys.map { it.label })}."
            less.isEmpty() -> "Trabaja lo mismo que tu ${dayName(d.weekday)}: ${list(both.map { it.label })}."
            else -> "Cubre ${list((both - less.toSet()).ifEmpty { both }.map { it.label })}. Trabaja menos ${list(less.map { it.label })}." +
                if (PlanReview.Zone.BACK in less && !d.bar && d.way != Way.GYM) " Si tienes una barra cerca, dime y sumo espalda." else ""
        }
        return covers to "Te armé $what para el ${dayName(d.weekday)}. $covers"
    }

    /** Ejercicio por ejercicio: qué reemplaza y para qué está. */
    private fun explain(d: Draft): String = buildString {
        append("Miré qué movimientos tiene tu ${dayName(d.weekday)} y busqué uno equivalente para cada uno.\n")
        d.day.main.forEach { pe -> ExerciseLibrary.get(pe.exerciseId)?.let { e -> append("\n• ${e.name}: ${list(e.primary.take(2).map { it.label.lowercase() })}. ${pe.reason}".trimEnd()) } }
        append("\n\n" + judge(d).first)
        if (d.way == Way.CALI) append(" En calistenia avanzas pasando a una versión más difícil, no agregando kilos.")
    }

    // ───────────── Cambiar lo que ya está en la mesa ─────────────

    private val noJumpWords = "sin (saltos|saltar|impacto|ruido)|no (quiero|puedo) saltar|nada de saltos"
    private fun minutes(m: String): Int? = (Regex("""\b(\d{2}) ?(min|mins|minutos?|m|')(?= |$)""").find(m)?.groupValues?.get(1)?.toIntOrNull() ?: when { has(m, "media hora") -> 30; has(m, "tres cuartos( de hora)?") -> 45; has(m, "una hora") -> 60; has(m, "cuarto de hora") -> 15; else -> null })?.coerceIn(15, 75)

    private val yes = Regex("""^((ya|si+|sip|dale|ok|okey|listo|lista|perfect[oa]|genial|excelente|buenisim[oa]|bien|gracias|pudo|me (gusta|encanta|sirve|tinca)( asi| mucho)?|(asi )?esta (bien|perfect[oa]|buen[oa]|genial)|dejala asi|guarda\w*( la| esta| esa)?( rutina)?( asi)?|la apruebo|aprobada|usa esa|por ?favor|porfa)( |$))+$""")
    private val no = Regex("""\b(descartala|olvidala|borrala|eliminala|ya no la quiero|no la quiero|cancelala|dejemosla)\b""")

    /** Nulo: el mensaje no habla de la rutina que están armando. */
    fun edit(message: String, d: Draft, f: PudoFacts, last: Boolean = true): PudoReply? {
        val m = LocalCoach.plain(message).replace(Regex("[^a-z0-9 ]+"), " ").replace(Regex(" +"), " ").trim()
        // Un «sí» suelto solo la guarda si era lo último de lo que hablaban.
        if (yes.matches(m) && m != "gracias" && (last || "guard" in m)) return PudoReply("", draft = d, save = true)
        if (no.containsMatchIn(m)) return PudoReply("Listo, la descarté. Cuando quieras armamos otra.", drop = true)
        if (m.split(" ").size > 24) return null
        if (has(m, "por ?que (elegiste|esta|estos|esa|pusiste)|explica\\w*|que (trabaja|trabajo con)|analic\\w+|analiz\\w+|compar\\w+|que (te parece|opinas)|es buena")) return PudoReply(explain(d), chips(d, f).dropLast(1), draft = d.copy(fresh = emptySet()))

        var x = d; val said = mutableListOf<String>()
        // 1. Lo que obliga a armarla de nuevo: el día, el lugar o querer otra.
        val to = days(m).firstOrNull { it != d.weekday && has(m, "(para|mejor|en|pasala|cambiala|hazla)( al| el| los)?( \\w+)? ${LocalCoach.plain(dayName(it))}s?|^(el )?${LocalCoach.plain(dayName(it))}s?") }
        if (to != null) {
            val g = f.context.plan?.days?.firstOrNull { it.weekday == to && it.sport == null && it.main.isNotEmpty() } ?: return PudoReply("El ${dayName(to)} no tienes rutina en tu plan, así que la dejé en el ${dayName(d.weekday)}.", chips(d, f), draft = d)
            x = build(g, d.way, d.bar, d.minutes, d.noJump, d.out, f, d.extra); return PudoReply(compare(x), chips(x, f), draft = x)
        }
        val barYes = has(m, "(tengo|hay|con|agrega|usa|sumale)( una| la| mi)? (barra|barras|paralelas)|(en|a) (la|una|el|un) (plaza|parque)") && !has(m, "no (tengo|hay)|sin"); val barNo = has(m, "sin (la |una )?barras?|no (tengo|hay) (una )?barras?")
        val extra = d.extra + things(m)
        val go = when { has(m, "en calistenia|de calistenia|mejor calistenia|calistenia") && d.way != Way.CALI -> Way.CALI; has(m, "con (mis |unas |las )?(mancuernas|pesas|bandas|implementos)|con lo que tengo|en casa") && d.way == Way.GYM || (extra != d.extra || has(m, "con (mis |los )?implementos|con lo que tengo")) && d.way != Way.GYM -> Way.HOME; has(m, "(en|de|para) (el )?(gym|gimnasio|gim)") && !has(m, "vez|lugar|no") && d.way != Way.GYM -> Way.GYM; else -> null }
        val again = has(m, "otra (distinta|diferente|rutina|opcion|version|cosa)|^otra( mas)?|distinta|diferente|no me (gusta|convence|sirve|tinca)( esta| esa| mucho| la rutina)?$|hazla de nuevo|armala de nuevo|desde cero|cambiala (toda|entera|completa)|cambia todo")
        if (go != null || (barYes && !d.bar) || (barNo && d.bar) || again) {
            val out = if (again) ids(d.day.main).let { now -> if (d.out.size > 30) now else d.out + now } else d.out
            x = build(d.gym, go ?: d.way, if (barYes) true else if (barNo) false else d.bar, minutes(m) ?: d.minutes, d.noJump || has(m, noJumpWords), out, f, extra)
            if (x.day.main.size < 3 && again) return PudoReply("Con lo que tienes no me quedan más ejercicios distintos para ese día. Te dejo la de antes; si quieres, cambiamos uno por uno.", chips(d, f), draft = d)
            if (go == Way.HOME && f.gear.isEmpty() && extra.isEmpty()) said += "Aún no me dices qué tienes en casa, así que va sin implementos. Los marcas en Inicio, «Cambiar lo de hoy», «No puedo ir al gimnasio»."
            x = x.copy(fresh = ids(x.day.main) - ids(d.day.main))
            return PudoReply((listOf(compare(x)) + said).joinToString(" "), chips(x, f), draft = x)
        }

        // 2. Ajustes que conservan lo demás.
        var k = kit(x, f)
        if (has(m, noJumpWords) && !x.noJump) {
            x = x.copy(noJump = true); k = kit(x, f); val jumps = x.day.main.filter { ExerciseLibrary.get(it.exerciseId)?.impact == true }
            x = jumps.fold(x) { a, pe -> swapOne(a, pe.exerciseId, null, k) ?: a.copy(day = a.day.copy(main = a.day.main - pe)) }
            said += if (jumps.isEmpty()) "No tiene saltos, y así la dejo." else "Saqué los saltos."
        }
        val min = minutes(m) ?: when { has(m, "(mas|un poco mas) (corta|corto|breve|rapida)|menos (tiempo|minutos)|acort\\w+|(muy|demasiado) larg[ao]|reduc\\w+") -> x.minutes - 10; has(m, "mas (larga|largo|tiempo|minutos|completa)|alarg\\w+|(muy|demasiado) cort[ao]") -> x.minutes + 10; else -> null }?.coerceIn(15, 75)
        if (min != null && min != x.minutes) {
            val was = x; x = fit(x.copy(minutes = min), k, grow = min > x.minutes); val gone = ids(was.day.main) - ids(x.day.main); val more = ids(x.day.main) - ids(was.day.main)
            said += "Ahora dura unos ${x.day.estimatedMinutes} minutos." + (if (gone.isNotEmpty()) " Saqué ${list(gone.map { name(it) })}." else if (min < was.minutes) " Bajé las series y dejé los mismos ejercicios." else "") + (if (more.isNotEmpty()) " Sumé ${list(more.map { name(it) })}." else "")
        } else if (min != null) said += "Ya está en unos ${x.day.estimatedMinutes} minutos."
        val push = when { has(m, "mas (facil|suave|liviana|liviano|simple|tranquila)|(muy|demasiado) (dificil|dura|exigente|pesada|intensa)|menos (dificil|exigente|intensa)|no (puedo|soy capaz)$") -> -1; has(m, "mas (dificil|dura|intensa|intenso|exigente|pesada|desafiante|avanzada)|(muy|demasiado) (facil|suave|simple)|subele") -> 1; else -> 0 }
        if (push != 0) {
            if (push > 0 && f.context.profile.gentleOnly) said += "Por tu condición no le subo la exigencia sin tu médico."
            else if (push > 0 && (f.context.checkin?.pain == true)) said += "Hoy marcaste dolor, así que no le subo la exigencia."
            else { val (y, t) = harder(x, push, k); x = y; said += t }
        }
        Regex("""\b(una|1|dos|2)? ?series? (mas|menos)\b|\b(mas|menos) series\b""").find(m)?.let { r -> val up = "mas" in r.value; x = setsBy(x, if (up) 1 else -1); said += if (up) "Sumé una serie a cada ejercicio de fuerza." else "Quité una serie donde se podía." }

        // 3. Un ejercicio en particular.
        val here = x.day.main.map { it.exerciseId }; val named = ExerciseFinder.among(message, here); val zone = ExerciseFinder.muscle(message)
        val swap = has(m, "cambia\\w*|cambio|reemplaza\\w*|sustituye|modifica"); val take = has(m, "quita\\w*|saca\\w*|elimina\\w*|borra\\w*|sacar|quitar"); val hate = has(m, "sin|no me gustan?|no quiero|no puedo( hacer)?|odio|no se hacer|evita\\w*|nada de")
        val add = has(m, "agreg\\w+|suma\\w*|pon|ponle|ponme|incluy\\w+|anad\\w+|mete\\w*|mas|falta\\w*|trabaj\\w+|quiero") && !swap && !take && !hate
        when {
            swap || take || hate -> {
                val parts = m.split(" por ", " y pon ", limit = 2); val first = ExerciseFinder.among(parts[0], here).ifEmpty { family(parts[0], here) }
                val hit = first.ifEmpty { if (zone.isEmpty()) emptyList() else here.filter { id -> ExerciseLibrary.get(id)?.primary?.firstOrNull() in zone } }
                if (hit.isEmpty()) { if (said.isEmpty()) {
                    val other = ExerciseFinder.find(parts[0])
                    if (hate && other != null) { x = x.copy(out = x.out + kin(other)); said += "Eso no está en esta rutina, y no lo voy a poner." }
                    else if (swap || take) return PudoReply("¿Cuál ${if (take) "saco" else "cambio"}?", here.map { Choice(name(it, true), "${if (take) "Quita" else "Cambia"} ${name(it)}") }, draft = d.copy(fresh = emptySet()))
                    else return null
                } } else {
                    val wanted = parts.getOrNull(1)?.takeIf { swap }?.let { ExerciseFinder.find(it) }
                    val all = if (hate || first.isEmpty() || (take && family(parts[0], here).size > 1)) (if (first.isEmpty()) hit else family(parts[0], here).ifEmpty { first.take(1) }) else first.take(1)
                    for (id in all) {
                        if (hate) { x = x.copy(out = x.out + (if (first.isEmpty()) setOf(id) else ExerciseLibrary.get(id)?.let(::kin).orEmpty())); k = kit(x, f) }
                        val old = name(id)
                        if (wanted != null && !k.ok(wanted.id)) { said += "${wanted.name} no va con esta opción, con tu nivel o con tus molestias, así que busqué otro." }
                        else if (wanted != null && wanted.id in here) said += "${wanted.name} ya está en la rutina, así que busqué otro."
                        val y = if (take && x.day.main.size > 3) remove(x, id) else swapOne(x, id, wanted?.takeIf { k.ok(it.id) && it.id !in here }, k)
                        if (y == null) { if (x.day.main.size > 2) { x = remove(x, id); said += "Saqué $old; no encontré otro parecido." } else said += "No encontré otro parecido a $old."; continue }
                        said += if (take && x.day.main.size > 3) "Saqué $old." else "Cambié $old por ${name((ids(y.day.main) - ids(x.day.main)).firstOrNull() ?: id)}."
                        x = y
                    }
                }
            }
            add && (named.isEmpty() || said.isEmpty()) -> {
                val e = ExerciseFinder.find(message)?.takeIf { it.id !in here }
                val pe = if (e != null) (if (k.ok(e.id)) k.dose(e, null) else null) else if (zone.isNotEmpty()) k.forMuscles(zone, here.toSet() + x.out) else if (has(m, "cardio")) k.first(Pattern.CARDIO, here.toSet()) else null
                if (pe != null) { x = x.copy(day = x.day.copy(main = x.day.main + pe.copy(reason = "Lo pediste tú."))).let(::timed); said += "Sumé ${name(pe.exerciseId)}. Ahora son unos ${x.day.estimatedMinutes} minutos." }
                else if (e != null) { val why = if (InjuryRules.conflicts(e, f.snapshot.injuries) != null) "choca con la molestia que marcaste" else if (!ExerciseLibrary.available(k.p, listOf(e)).any()) "necesita algo que esta opción no usa" else "es muy exigente para tu nivel por ahora"; said += "${e.name} $why." }
                else if (zone.isNotEmpty() && said.isEmpty()) said += "No encontré más ejercicios para esa zona con lo que tienes."
            }
        }
        if (said.isEmpty()) return null
        x = x.copy(fresh = ids(x.day.main) - ids(d.day.main)).let(::timed)
        return PudoReply(said.joinToString(" "), chips(x, f), draft = x)
    }

    private fun name(id: String, cap: Boolean = false) = ExerciseLibrary.get(id)?.name.orEmpty().let { if (cap) it else inline(it) }
    /** «Sentadillas» son todas las sentadillas de la rutina, aunque cada una tenga su apellido. */
    private fun family(m: String, here: List<String>): List<String> {
        val said = ExerciseFinder.words(m).filter { it.length > 3 }.toSet()
        return here.filter { id -> ExerciseFinder.words(ExerciseLibrary.get(id)?.name.orEmpty()).firstOrNull()?.let { it.length > 3 && it in said } == true }
    }
    /** «No me gustan las flexiones» saca toda la familia, no solo una. */
    private fun kin(e: Exercise): Set<String> { val w = ExerciseFinder.words(e.name).first(); return if (w.length < 4) setOf(e.id) else ExerciseLibrary.everything.filter { ExerciseFinder.words(it.name).firstOrNull() == w }.map { it.id }.toSet() }
    private fun timed(d: Draft) = d.copy(day = d.day.copy(estimatedMinutes = engine.estimateMinutes(d.day)))

    private fun swapOne(d: Draft, id: String, to: Exercise?, k: Kit): Draft? {
        val i = d.day.main.indexOfFirst { it.exerciseId == id }; if (i < 0) return null
        val pe = d.day.main[i]; val e = ExerciseLibrary.get(id) ?: return null; val alt = to ?: k.instead(e, ids(d.day.main) + id).firstOrNull() ?: return null
        return timed(d.copy(day = d.day.copy(main = d.day.main.mapIndexed { n, x -> if (n == i) k.dose(alt, pe).copy(reason = pe.reason.takeIf { it.startsWith("En vez de") } ?: k.why(e)) else x })))
    }

    private fun harder(d: Draft, dir: Int, k: Kit): Pair<Draft, String> {
        val used = ids(d.day.main).toMutableSet(); var moved = 0
        val main = d.day.main.map { pe ->
            val (l, i) = Calisthenics.find(pe.exerciseId) ?: return@map bump(pe, dir)
            val to = if (d.way == Way.GYM) null else (if (dir > 0) i + 1..l.steps.lastIndex else i - 1 downTo 0).firstNotNullOfOrNull { n -> l.steps[n].takeIf { it.id !in used && it.id !in d.out && k.ok(it.id) } }
            if (to == null) bump(pe, dir) else { moved++; used += to.id; Calisthenics.planned(to, pe.sets, k.p, k.side(to.id), pe.reason) }
        }
        val x = timed(d.copy(day = d.day.copy(main = main)))
        return x to if (dir > 0) (if (moved > 0) "Le subí la dificultad: $moved ${if (moved == 1) "ejercicio pasa" else "ejercicios pasan"} a una versión más difícil." else "Le subí las repeticiones.")
        else (if (moved > 0) "La dejé más accesible: $moved ${if (moved == 1) "ejercicio pasa" else "ejercicios pasan"} a una versión más simple." else "Le bajé las repeticiones.")
    }
    private fun bump(pe: PlannedExercise, dir: Int) = if (pe.seconds > 0) pe.copy(seconds = (pe.seconds + 10 * dir).coerceIn(10, maxOf(90, pe.seconds))) else pe.copy(reps = (pe.reps + 3 * dir).coerceIn(4, 20))
    private fun setsBy(d: Draft, n: Int) = timed(d.copy(day = d.day.copy(main = d.day.main.map { pe -> if (ExerciseLibrary.get(pe.exerciseId)?.kind == ExKind.CARDIO) pe else pe.copy(sets = (pe.sets + n).coerceIn(minOf(2, pe.sets), 5)) })))

    // ───────────── Con el dedo ─────────────

    fun remove(d: Draft, id: String): Draft = if (d.day.main.size <= 2) d else timed(d.copy(fresh = emptySet(), day = d.day.copy(main = d.day.main.filter { it.exerciseId != id })))
    /** Reemplazos para un ejercicio de la rutina que están armando. */
    fun options(d: Draft, id: String, f: PudoFacts): List<Exercise> = ExerciseLibrary.get(id)?.let { kit(d, f).instead(it, ids(d.day.main), 3) }.orEmpty()
    fun swap(d: Draft, id: String, to: String, f: PudoFacts): Draft = ExerciseLibrary.get(to)?.let { swapOne(d, id, it, kit(d, f)) }?.copy(fresh = setOf(to)) ?: d
}
