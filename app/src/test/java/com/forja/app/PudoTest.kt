package com.forja.app

import com.forja.app.data.*
import com.forja.app.domain.*
import com.forja.app.domain.ai.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.time.LocalDate

/** El cerebro de Pudo sin pantalla: entender, responder con datos reales, proponer cambios y cuidar. */
class PudoTest {
    private val model = PudoModel.load(File("src/main/assets/ai/pudo.bin").inputStream())
    private val engine = LocalRoutineEngine()
    private val chat = PudoChat(model, LocalCoach(), engine)
    private val today = LocalDate.of(2026, 12, 28); private val d0 = today.toEpochDay()
    private fun rows(name: String) = javaClass.getResourceAsStream("/ia/$name")!!.bufferedReader().readLines().filter { it.isNotBlank() && !it.startsWith("#") }

    private fun facts(p: Profile, plan: RoutinePlan?, injuries: List<Injury> = emptyList(), training: Boolean = false): PudoFacts {
        val first = plan?.days?.first()?.main?.first()
        val sets = first?.let { ex -> listOf(d0 - 9, d0 - 7).flatMap { d -> (0 until ex.sets).map { SetLog(d, ex.exerciseId, it, 40f, ex.reps, d * 86400000L + it) } } }.orEmpty()
        val days = listOf(DayEntry(d0 - 1, trained = true, waterMl = 1750, checkinDone = true, sleepHours = 5.5f))
        val s = Snapshot(today, p, DayEntry(d0, waterMl = 750), days, listOf(SessionEntry(1, d0 - 1, "ROUTINE", "Tren superior", 45, 7)), sets, injuries, plan?.days?.first())
        return PudoFacts(CoachContext(p, 4, plan, s.entry, null, null, "Cuerpo completo A", "7 ejercicios", 6, 1, 250, 6, 1, sets, injuries), s, WaterPrefs(), 2000, training)
    }
    private val gym = Profile(name = "Ana", level = Level.INTERMEDIATE, goal = Goal.MUSCLE, goals = listOf(Goal.MUSCLE), minutesPerSession = 45, equipment = setOf(Equipment.GYM))
    private val plan by lazy { runBlocking { engine.generate(gym) } }
    private fun ask(q: String, f: PudoFacts = facts(gym, plan), m: PudoMemory = PudoMemory()) = chat.answer(q, Personality.MOTIVATOR, f, m)

    /** Frases que el modelo no vio al entrenar. Los bancos los escribieron autores distintos. */
    @Test fun understands() {
        for ((file, min) in listOf("examen.tsv" to MIN_EXAM, "pudo.tsv" to 0.85)) {
            val l = rows(file).map { it.split('\t') }.filter { (k, _) -> k !in SafetyLevel.entries.map { it.name } }
            val right = l.count { (k, q) -> model.read(q).first().topic == k }; val near = l.count { (k, q) -> model.read(q).take(3).any { it.topic == k } }
            println("AVISO PUDO $file: $right de ${l.size}, entre las 3 primeras $near")
            assertTrue("$file $right de ${l.size}", right >= l.size * min)
        }
    }

    /** Toda urgencia avisa, y una frase común no. */
    @Test fun safety() {
        val risk = SafetyLevel.entries.map { it.name }
        rows("pudo.tsv").map { it.split('\t') }.forEach { (k, q) -> assertEquals(q, if (k in risk) k else "NONE", SafetyEngine.assessMessage(q).level.name) }
        rows("seguridad.tsv").map { it.split('\t') }.forEach { (k, q) -> assertTrue(q, SafetyEngine.assessMessage(q).level.name in k.split("|")) }
        // Con peligro, la respuesta es siempre el texto fijo: sin preguntas de entrenamiento ni cambios de rutina.
        listOf("me duele el pecho", "ya no quiero vivir", "me provoco vómitos", "me siento invisible para todos").forEach { q -> ask(q).first.let { assertTrue(q, it.choices.isEmpty() && it.changes.isEmpty() && ("131" in it.text || "*4141" in it.text)) } }
    }

    @Test fun answersWithRealData() {
        assertEquals("Hoy llevas 0,75 L. Para tu meta te faltan 1,25 L.", ask("¿cuánta agua llevo?").first.text)
        assertEquals("Ayer anotaste 1,75 L.", ask("y ayer", m = PudoMemory("WATER")).first.text)
        assertTrue(ask("cuánto dormí ayer").first.text.contains("5 h 30 min")); assertTrue(ask("cuánto dormí anoche").first.text.contains("No tengo el dato"))
        ask("¿cuánto peso uso en sentadilla?").let { (r, m) -> assertTrue(r.text, "42,5 kg" in r.text); assertTrue(ask("y en press de banca", m = m).first.text.contains("press de banca")) }
        assertTrue(ask("¿cuándo subo el peso?").first.text.contains("dos sesiones seguidas"))
        assertTrue(ask("¿cuándo subo el peso?", facts(gym, plan, listOf(Injury(groups = listOf("rodilla"), names = listOf("Rodilla"), level = 1)))).first.text.contains("no subas la carga"))
        assertTrue(ask("qué me toca el miércoles").first.text.startsWith("El miércoles: ")); assertTrue(ask("y mañana", m = PudoMemory("TODAY")).first.text.startsWith("Mañana"))
        assertEquals(3, ask("lalala trululu").first.choices.size)
        assertEquals(ask("qué me toca").first.text, ask("hola buenos días pudo, qué me toca").first.text); assertTrue(ask("hola buenos días").first.text.startsWith("¡Hola"))
    }

    /** Rutinas completas, tal como las arma Forja: casi siempre hay algo que ofrecer y nunca algo que no se pueda aplicar o deshacer. */
    @Test fun proposals() = runBlocking {
        var n = 0; var less = 0; var swap = 0
        for (lv in Level.entries) for (g in Goal.entries) for (min in listOf(20, 30, 40, 45, 60, 75, 90)) for (eq in listOf(setOf(Equipment.NONE), setOf(Equipment.NONE, Equipment.DUMBBELLS), setOf(Equipment.GYM))) {
            val p = Profile(level = lv, goal = g, goals = listOf(g), minutesPerSession = min, equipment = eq); val pl = engine.generate(p); val s = facts(p, pl).snapshot; n++
            val a = RoutineChanges.fewer(pl, s, engine, "Quiero una serie menos")
            val first = pl.days.first().main.first { ExerciseLibrary.get(it.exerciseId)!!.kind != ExKind.CARDIO }; val b = RoutineChanges.swap(pl, s, engine, "Cambia ${ExerciseLibrary.get(first.exerciseId)!!.name}").changes
            if (a.isNotEmpty()) less++; if (b.isNotEmpty()) swap++
            a.forEach { assertTrue(it.after.days.sumOf { d -> d.estimatedMinutes } <= pl.days.sumOf { d -> d.estimatedMinutes }) }
            (a + b).forEach { c ->
                assertTrue(c.title, RoutineChanges.canApply(c, pl, s, false) && RoutineChanges.canApply(c, c.after, s, true) && !RoutineChanges.canApply(c, c.after, s, false)); assertNotEquals(pl, c.after); assertEquals(pl, c.before)
                assertTrue(c.after.days.flatMap { it.main }.all { ExerciseLibrary.get(it.exerciseId) != null && it.sets > 0 })
            }
        }
        println("AVISO PROPUESTAS de $n rutinas: menos series $less, cambiar ejercicio $swap"); assertEquals(n, less); assertTrue(swap >= n * .95)
    }

    @Test fun respectsWhatYouSay() {
        ask("quítame una serie de algo de espalda").first.changes.let { l -> assertTrue(l.isNotEmpty()); l.forEach { c -> assertTrue(c.title, ExerciseLibrary.everything.first { it.name == c.title }.primary.any { it in ExerciseFinder.muscle("espalda") }) } }
        assertEquals("2 series de 10", ask("deja la sentadilla en 2 series").first.changes.single().to)
        ask("cambia la sentadilla por prensa de piernas").first.changes.let { assertEquals("Prensa de piernas", it.first().title) }
        ask("cambia la sentadilla por prensa de piernas a una pierna").first.changes.let { assertEquals("Prensa de Piernas a Una Pierna", it.first().title) }
        ask("cambia un ejercicio").first.let { assertTrue(it.changes.isEmpty() && it.choices.isNotEmpty()); assertTrue(ask(it.choices.first().question).first.changes.isNotEmpty()) }
        assertTrue(ask("quiero una serie menos", facts(gym, plan, training = true)).first.changes.isEmpty()); assertTrue(ask("quiero una serie menos", facts(gym, null)).first.changes.isEmpty())
        // Nunca propone algo que exija una zona lesionada.
        val hurt = listOf(Injury(groups = listOf("rodilla"), names = listOf("Rodilla"), level = 1))
        ask("cambia la sentadilla", facts(gym, plan, hurt)).first.changes.forEach { c -> assertNull(InjuryRules.conflicts(ExerciseLibrary.everything.first { it.name == c.title }, hurt)) }
    }

    /** Cada nombre lleva a su ejercicio, y una palabra común no inventa uno («está ocupada la máquina», «cambia un ejercicio»). */
    @Test fun findsExercises() {
        ExerciseLibrary.everything.forEach { assertEquals(it.name.lowercase(), ExerciseFinder.find("cómo hago ${it.name}")?.name?.lowercase()) }
        listOf("cambia un ejercicio", "cambio la rutina?", "está ocupada la máquina", "el miércoles termino muerto, sácale algo", "me molesta la rodilla", "menos series de pecho", "está muy cargada la semana", "cómo es la postura correcta", "cambia mi rutina completa")
            .forEach { assertNull(it, ExerciseFinder.find(it)?.name) }
        mapOf("buenos días, cuánto peso uso en sentadilla" to "Sentadilla", "cuánto cargo en press" to "Press de banca con mancuernas", "cómo hago las lagartijas" to "Flexión de brazos").forEach { (q, n) -> assertEquals(q, n, ExerciseFinder.find(q)?.name) }
        assertTrue(ask("cambia un ejercicio").first.text.startsWith("¿Cuál quieres cambiar?"))
    }

    /** Pudo entiende modismos, pero habla en español neutro. */
    @Test fun speaksNeutral() {
        val local = Regex("""\b(al tiro|altiro|cachai|bac[aá]n|pega|fome|polola?|caleta|porfa|po|wena|guata|once|liviano y anda|hno|bkn|dale|andas|chico|partes|partir|bota el aire|polera)\b""", RegexOption.IGNORE_CASE)
        (rows("examen.tsv") + rows("pudo.tsv")).map { it.substringAfter('\t') }.forEach { q -> Personality.entries.forEach { t -> chat.answer(q, t, facts(gym, plan)).first.let { r -> assertNull("$q -> ${r.text}", local.find(r.text)) } } }
    }
    private companion object { const val MIN_EXAM = 0.8 }
}
