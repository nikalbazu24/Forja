package com.forja.app

import com.forja.app.data.*
import com.forja.app.domain.*
import com.forja.app.domain.ai.*
import kotlinx.coroutines.runBlocking
import org.junit.Test
import java.io.File
import java.time.LocalDate

/** Medición de la revisión (solo en la rama pruebas): no afirma nada, solo cuenta. */
class RevisionTest {
    private val engine = LocalRoutineEngine()
    private val today = LocalDate.of(2026, 12, 28)
    private fun snap(p: Profile) = Snapshot(today, p, null, emptyList(), emptyList(), emptyList(), emptyList(), null)
    private val out = File("/tmp/revision").apply { mkdirs() }

    @Test fun rutinas() = runBlocking {
        val sb = StringBuilder(); var n = 0; var over = 0; var ok = 0; var less = 0; var swap = 0; val by = sortedMapOf<String, IntArray>(); val reasons = sortedMapOf<String, Int>()
        for (lv in Level.entries) for (g in Goal.entries) for (min in listOf(20, 30, 40, 45, 60, 75, 90)) for (days in listOf(listOf(1, 3, 5), listOf(1, 2, 4, 5)))
            for ((en, eq) in listOf("casa" to setOf(Equipment.NONE), "mancuernas" to setOf(Equipment.NONE, Equipment.DUMBBELLS), "gimnasio" to setOf(Equipment.GYM))) {
                val p = Profile(level = lv, goal = g, goals = listOf(g), minutesPerSession = min, trainingDays = days, daysPerWeek = days.size, equipment = eq)
                val plan = engine.generate(p); val s = snap(p); n++
                val o = plan.days.any { it.sport == null && it.estimatedMinutes > min }; val v = RoutineValidator.valid(plan, s, engine)
                val a = RoutineValidator.options(plan, s, engine, "Quiero una serie menos").isNotEmpty(); val b = RoutineValidator.options(plan, s, engine, "Cambia un ejercicio").isNotEmpty()
                if (o) over++; if (v) ok++; if (a) less++; if (b) swap++
                if (!v) { val ids = ExerciseLibrary.available(p).map { it.id }.toSet()
                    val r = when { o -> "pasa los minutos"; plan.days.any { d -> engine.estimateMinutes(d) !in 1..min } -> "estimación distinta"; plan.days.any { d -> (d.warmup + d.main + d.cooldown).any { it.exerciseId !in ids && ExerciseCatalog.get(it.exerciseId) == null } } -> "ejercicio fuera"; plan.days.any { InjuryRules.apply(it, s.injuries, p) != it } -> "molestias"; else -> "otro" }
                    reasons[r] = (reasons[r] ?: 0) + 1 }
                for (k in listOf("min $min", "equipo $en", "nivel $lv")) by.getOrPut(k) { IntArray(4) }.let { it[0]++; if (v) it[1]++; if (a) it[2]++; if (b) it[3]++ }
            }
        sb.appendLine("RUTINAS total=$n pasanMinutos=$over validas=$ok unaSerieMenos=$less cambiaEjercicio=$swap motivos=$reasons")
        by.forEach { (k, v) -> sb.appendLine("  $k total=${v[0]} validas=${v[1]} menos=${v[2]} cambia=${v[3]}") }
        File(out, "1-rutinas.txt").writeText(sb.toString())
    }

    @Test fun seguridad() {
        val must = listOf("siento un peso en el pecho", "me duele el brazo izquierdo y sudo helado", "se me nubló la vista y casi me caigo", "me dio un dolor super fuerte en el pecho po", "me late muy rápido el corazón y estoy mareado",
            "siento que me voy a desvanecer", "no me llega el aire", "tengo el corazón a mil y no se me pasa", "vomité después de entrenar y veo borroso", "me mareé y me caí", "se me apretó el pecho en la trotadora", "no siento la pierna",
            "ya no quiero vivir", "me quiero morir", "llevo dos días sin comer", "me provoco vómitos", "tomé laxantes para bajar")
        val fine = listOf("quiero bajar 5 kilos", "bajar 10 kilos en sentadilla", "cómo hago press de pecho", "qué hago para pecho hoy", "me gusta entrenar al aire libre", "el cardio me dejó sin aire pero bien", "cuál es el peso ideal para curl",
            "no me duele nada", "no tengo dolor", "tengo agujetas de ayer", "quedé adolorido de las piernas", "qué presión hago en press de pecho", "cuánto peso objetivo pongo en remo", "hoy ando con flojera")
        File(out, "2-seguridad.txt").writeText("DEBERIA ALERTAR\n" + must.joinToString("\n") { "  ${SafetyEngine.assessMessage(it).level}\t$it" } + "\nNO DEBERIA ALERTAR\n" + fine.joinToString("\n") { "  ${SafetyEngine.assessMessage(it).level}\t$it" } + "\n")
    }

    @Test fun temas() {
        val t = """TODAY|qué hago hoy en el gym
TODAY|qué me toca entrenar hoy
TODAY|hoy qué rutina tengo
TODAY|cuál es el entreno del día
PROGRESS|he mejorado algo?
PROGRESS|estoy más fuerte que antes?
PROGRESS|cómo me ha ido este mes
PROGRESS|cuántas veces fui al gym esta semana
PROGRESS|muéstrame mis avances
STREAK|cuántos días llevo seguidos
STREAK|se me cortó la racha?
RECOVERY|estoy muerto, entreno igual?
RECOVERY|dormí pésimo, qué hago
RECOVERY|me conviene descansar hoy
RECOVERY|ando con cero energía
ROUTINE|quiero otra rutina
ROUTINE|ármame un plan nuevo
ROUTINE|está muy larga mi rutina
NUTRITION|qué como antes de entrenar
NUTRITION|cuánta proteína necesito
NUTRITION|me comí un completo, qué onda
MOTIVATION|no tengo ganas de nada
MOTIVATION|me da lata ir al gym
MOTIVATION|cuesta caleta empezar
RESTART|hace un mes que no voy
RESTART|dejé de entrenar, cómo vuelvo
TECHNIQUE|cómo se hace el peso muerto
TECHNIQUE|estoy haciendo bien la sentadilla?
TECHNIQUE|explícame el press banca
SCHEDULE|mañana no puedo ir
SCHEDULE|puedo mover el lunes al martes
SCHEDULE|qué días entreno
GREETING|buenas tardes
GREETING|qué tal pudo
SOCIAL|cómo agrego a un amigo
SOCIAL|mis amigos ven mi peso?
WIDGETS|cómo pongo el widget
ADAPTATION|tengo solo 15 minutos
ADAPTATION|algo más suave para hoy
SPORT|el lunes juego básquetbol
SPORT|cómo sumo fútbol a mi plan
OUT_OF_SCOPE|quién ganó el partido
OUT_OF_SCOPE|ayúdame con la tarea de mate
OUT_OF_SCOPE|cuéntame un chiste""".lines().map { it.split("|") }
        val r = t.map { (e, m) -> Triple(e, m, (CoachContextBuilder.topic(CoachContextBuilder.normalize(m), null) ?: CoachTopic.OUT_OF_SCOPE).name) }
        File(out, "3-temas.txt").writeText("TEMAS NUEVOS ${r.count { it.first == it.third }}/${r.size}\n" + r.filter { it.first != it.third }.joinToString("\n") { "  esperado ${it.first} salió ${it.third}: ${it.second}" } + "\n")
        File(out, "casos").mkdirs(); r.forEachIndexed { i, x -> File(out, "casos/t%02d.msg".format(i)).writeText(x.second); File(out, "casos/t%02d.esp".format(i)).writeText(x.first) }
    }

    @Test fun respuestas() = runBlocking {
        val p = Profile(name = "Nico", level = Level.INTERMEDIATE, goal = Goal.MUSCLE, goals = listOf(Goal.MUSCLE), minutesPerSession = 90, equipment = setOf(Equipment.GYM))
        val plan = engine.generate(p.copy(minutesPerSession = 40)); val d0 = today.toEpochDay(); val ex = plan.days.first().main.first(); val name = ExerciseLibrary.get(ex.exerciseId)!!.name
        val sets = listOf(d0 - 9, d0 - 7, d0 - 2).flatMap { d -> (0 until ex.sets).map { SetLog(d, ex.exerciseId, it, 40f, ex.reps, d * 86400000L + it) } }
        val s = Snapshot(today, p, DayEntry(d0, waterGlasses = 3), emptyList(), emptyList(), sets, emptyList(), plan.days.first())
        val c = CoachContext(p, 4, plan, null, null, null, "Pecho y tríceps", "5 ejercicios, 40 minutos", 6, 1, 250, 6, 2, sets)
        val coach = LocalCoach(); val sb = StringBuilder()
        for (q in listOf("¿Cuándo subo el peso?", "¿Cuánto peso uso en $name?", "¿Cuánto peso uso?", "¿Cómo voy?", "Mi rutina", "Cómo va mi racha", "no tengo ganas", "hola", "¿Cómo hago $name?", "qué como antes de entrenar", "quiero volver a entrenar", "¿Cuánta agua tomé?")) {
            val m = CoachContextBuilder.contextualMessage(q, emptyList()); val topic = CoachContextBuilder.topic(m, null); val basic = coach.reply(q, Personality.MOTIVATOR, c.copy(topic = topic))
            sb.appendLine("P: $q\n  sin modelo: ${basic.replace("\n", " / ").take(330)}\n  con modelo: ${CoachContextBuilder.fact(topic, m, c, s, basic)?.replace("\n", " / ")?.take(330) ?: "(igual que sin modelo)"}")
        }
        File(out, "4-respuestas.txt").writeText(sb.toString())
        // Casos reales para el modelo: el mismo texto y la misma gramática que usa la app.
        val dir = File(out, "casos").apply { mkdirs() }; var i = 0
        suspend fun case(q: String, fact: String, ch: List<PlanChange>, tone: Personality) = CoachContract(tone, fact, ch).reply({ sys, msg, g ->
            val n = "c%02d".format(i++); File(dir, "$n.sys").writeText(sys); File(dir, "$n.msg").writeText("Historial reciente: \nPregunta: $msg"); File(dir, "$n.gram").writeText(g); null }, q)
        for (tone in Personality.entries) { case("no tengo ganas de ir", "A veces cuesta partir. ¿Qué te frena hoy, el tiempo o las ganas?", emptyList(), tone); case("cómo voy", "En las últimas dos semanas registraste 6 sesiones y 250 minutos.", emptyList(), tone) }
        case("Quiero una serie menos", "Te propongo quitar una serie de tu rutina semanal. El resto queda igual.", RoutineValidator.options(plan, s, engine, "Quiero una serie menos"), Personality.MOTIVATOR)
        case("quítame una serie de algo de brazos porfa", "Te propongo quitar una serie de tu rutina semanal. El resto queda igual.", RoutineValidator.options(plan, s, engine, "Quiero una serie menos"), Personality.ZEN)
        case("Cambia un ejercicio", "Te propongo una variante sin equipo para tu rutina semanal. Mantengo las series y el descanso.", RoutineValidator.options(plan, s, engine, "Cambia un ejercicio"), Personality.MOTIVATOR)
        File(out, "5-opciones.txt").writeText("PLAN DEL LUNES " + plan.days.first().main.joinToString { ExerciseLibrary.get(it.exerciseId)!!.name + " x" + it.sets } + "\n" + listOf("Quiero una serie menos", "Cambia un ejercicio").joinToString("\n") { q -> q + ": " + RoutineValidator.options(plan, s, engine, q).joinToString(" | ") { it.summary.replace("\n", " ") } } + "\n")
    }
}
