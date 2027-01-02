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
        for ((file, min) in listOf("examen.tsv" to MIN_EXAM, "pudo.tsv" to 0.85, "ciencia.tsv" to MIN_EXAM)) {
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

    /** Cada tema de ciencia que el modelo reconoce tiene su ficha, con práctica, evidencia y fuentes. */
    @Test fun science() {
        assertEquals(Science.facts.size, Science.facts.map { it.topic }.toSet().size)
        Science.facts.forEach { f -> assertTrue(f.topic, f.sources.isNotEmpty() && f.says.length in 30..420 && f.use.length in 20..200 && f.sources.all { it.url.startsWith("https://") }) }
        val known = model.read("hola").map { it.topic }.filter { it.startsWith("K_") }.toSet()
        assertEquals(Science.facts.map { it.topic }.toSet(), known)
        ask("¿hay que llegar al fallo?").first.let { assertEquals("K_FAILURE", it.fact?.topic) }
        ask("¿cuántas series por músculo a la semana?").first.let { assertEquals("K_VOLUME", it.fact?.topic); assertTrue(it.text, "En tu rutina: " in it.text) }
        // Una urgencia nunca se responde con una ficha.
        assertNull(ask("me duele el pecho al hacer cardio").first.fact)
        ask("revisa mi rutina").first.let { assertTrue(it.text, it.text.startsWith("Revisé tu rutina") && "Bien: " in it.text) }
    }

    /** Ninguna rutina queda vacía, larga o con algo que no puedes hacer; y cada meta cumplida sube un escalón. */
    @Test fun calisthenics() = runBlocking {
        Calisthenics.ladders.flatMap { it.steps }.forEach { assertNotNull(it.id, it.exercise) }
        val bar = setOf(Equipment.NONE, Equipment.BAR)
        for (st in listOf(Style.CALISTHENICS, Style.MIXED)) for (lv in Level.entries) for (eq in listOf(setOf(Equipment.NONE), bar, setOf(Equipment.GYM))) for (m in listOf(20, 45, 90)) for (days in listOf(listOf(2, 5), listOf(1, 3, 5), listOf(1, 2, 4, 5))) for (c in listOf(emptySet(), setOf(Condition.WRIST), setOf(Condition.SHOULDER), setOf(Condition.KNEE), setOf(Condition.PREGNANCY))) {
            val p = Profile(level = lv, goal = Goal.MUSCLE, style = st, equipment = eq, minutesPerSession = m, trainingDays = days, conditions = c)
            engine.generate(p).days.forEach { d ->
                val t = "$st $lv $eq $m $days $c ${d.main.map { it.exerciseId }}"; val ex = d.main.map { ExerciseLibrary.get(it.exerciseId)!! }
                assertTrue(t, d.main.size >= 2 && d.estimatedMinutes <= m && ex.toSet().size == ex.size && ex.none { e -> e.avoidIf.any { it in c } })
                assertTrue(t, ex.all { e -> e.equipment != Equipment.GYM || Equipment.GYM in eq || (Equipment.BAR in eq && e.id in Calisthenics.barMoves) })
            }
        }
        val p = Profile(level = Level.BEGINNER, goal = Goal.MUSCLE, style = Style.CALISTHENICS, equipment = bar, minutesPerSession = 45); val first = engine.generate(p)
        val done = first.copy(days = first.days.map { d -> d.copy(main = d.main.map { pe -> Calisthenics.find(pe.exerciseId)?.let { (l, i) -> l.steps[i] }?.let { if (it.timed) pe.copy(seconds = it.goal) else pe.copy(reps = it.goal) } ?: pe }) })
        val logs = done.days.flatMap { it.main }.flatMap { pe -> (0 until pe.sets).map { SetLog(d0 - 2, pe.exerciseId, it, 0f, maxOf(pe.reps, pe.seconds)) } }
        val (next, why) = engine.evolve(done, p, listOf(SessionEntry(1, d0 - 4, "ROUTINE", "A", 40, 6), SessionEntry(2, d0 - 2, "ROUTINE", "B", 40, 6)), logs)
        assertTrue(why.toString(), why.any { "Subes de escalón" in it }); val q = Calisthenics.remember(next, p)
        assertTrue(Calisthenics.current(Calisthenics.ladders.first(), q) > Calisthenics.current(Calisthenics.ladders.first(), p))
        ask("cómo saco el muscle up", facts(p, first)).first.let { assertTrue(it.text, "escalón" in it.text && "muscle-ups" in it.text) }
        // Músculo en 4 días: cada zona, dos veces por semana.
        PlanReview.of(engine.generate(gym.copy(trainingDays = listOf(1, 2, 4, 5), minutesPerSession = 60)), gym).let { assertTrue(it.once.toString(), it.once.isEmpty()) }
    }

    /** Metas, rutinas listas y consejos: todo existe, se puede hacer con lo que dice pedir y respeta la salud. */
    @Test fun calisthenicsContent() {
        Calisthenics.ladders.forEach { l -> assertTrue(l.id, l.start.size == 3 && l.start.all { it in l.steps.indices }); l.steps.forEach { assertTrue(it.id, CaliTips.of(it.id).length > 10 && it.from < it.goal) } }
        val all = Skills.all.map { it.day() } + CaliRoutines.all.map { it.day }
        all.forEach { d -> (d.warmup + d.main + d.cooldown).forEach { assertNotNull("${d.title} ${it.exerciseId}", ExerciseLibrary.get(it.exerciseId)) }; assertTrue(d.title, d.main.size >= 3 && d.estimatedMinutes in 5..60) }
        Skills.all.forEach { s -> assertTrue(s.id, Calisthenics.find(s.target) != null && s.needs.all { Calisthenics.find(it.id) != null } && s.ladders.all { Calisthenics.ladder(it) != null }) }
        val none = Profile(level = Level.ADVANCED, equipment = setOf(Equipment.NONE)); val bar = none.copy(equipment = setOf(Equipment.NONE, Equipment.BAR))
        CaliRoutines.all.forEach { r -> assertEquals(r.id, emptyList<String>(), CaliRoutines.fit(r.day, if (r.bar) bar else none).second) }
        for (d in all) for (c in Condition.entries) for (p in listOf(none, bar)) assertTrue("${d.title} $c", CaliRoutines.fit(d, p.copy(conditions = setOf(c))).first.main.none { c in ExerciseLibrary.get(it.exerciseId)!!.avoidIf })
        assertEquals(mapOf("push" to 1, "handstand" to 0, "pull" to 0), Calisthenics.place(0, 0, null, null, null, 5)); assertEquals(emptyMap<String, Int>(), Calisthenics.place(null, null, null, null, null, null))
    }

    /** El grupo: lo que se cuenta de cada día y lo que dice la pizarra. */
    @Test fun groupRules() {
        val d = LocalDate.of(2027, 1, 1)   // viernes
        fun e(t: Boolean, rest: Boolean = false) = DayEntry(d.toEpochDay(), trained = t, swappedRest = rest)
        assertEquals(listOf("y", "m", "r", "x", "r", "r"), listOf(GroupRules.state(e(true), d, listOf(5)), GroupRules.state(null, d, listOf(5)), GroupRules.state(null, d, listOf(1)), GroupRules.state(e(true), d, listOf(1)), GroupRules.state(e(false, true), d, listOf(5)), GroupRules.state(null, d, listOf(5), stopped = true)))
        fun g(me: Char, trained: Int, need: Int, status: String = "missed", streak: Int = 4) = TeamGroup("g", streak = streak, trained = trained, need = need, status = status, members = listOf(GroupMember("a", me = true, week = "mmmm$me.."), GroupMember("b", "Cami", week = "yyyym.."), GroupMember("c", "Pipe", week = "yyyym..", paused = true)))
        assertEquals("Falta una persona para que hoy cuente. Puedes ser tú.", GroupRules.line(g('m', 1, 2), d)); assertEquals("Ya sumaste. Faltan 2 personas para que hoy cuente.", GroupRules.line(g('y', 1, 3), d))
        assertEquals("Hoy el grupo cumplió, y tú sumaste.", GroupRules.line(g('x', 2, 2, "done"), d)); assertEquals(listOf("b"), GroupRules.waiting(g('m', 1, 2), d).map { it.id })
        assertNotNull(GroupRules.nudgeMe(listOf(g('m', 1, 2)), d)); listOf(g('r', 1, 2), g('m', 2, 2, "done"), g('m', 0, 4), g('m', 1, 2, streak = 0)).forEach { assertNull(GroupRules.nudgeMe(listOf(it), d)) }
        assertEquals("El comodín salvó el martes", GroupRules.pass(g('m', 1, 2).copy(savedOn = "2026-12-29")).first); assertEquals("Mejor racha: 9 días. Faltan 3 para llegar a 7.", GroupRules.sub(g('m', 1, 2).copy(best = 9)))
    }

    /** Las novedades existen, son claras y están en español neutro. */
    @Test fun news() {
        val l = News.parse(File("src/main/assets/novedades.json").readText())
        assertEquals(l.map { it.id }, l.map { it.id }.distinct()); assertTrue(l.all { n -> n.title.length in 8..60 && n.items.size in 1..6 && n.items.all { it.text.length in 15..220 } })
        assertEquals(emptyList<NewsEntry>(), News.fresh(l, l.first().id)); assertEquals(l.first(), News.fresh(l, 0).first())
    }

    /** Pudo entiende modismos, pero habla en español neutro. */
    @Test fun speaksNeutral() {
        val local = Regex("""\b(al tiro|altiro|cachai|bac[aá]n|pega|fome|polola?|caleta|porfa|po|wena|guata|once|liviano y anda|hno|bkn|dale|andas|chico|partes|partir|bota el aire|polera)\b""", RegexOption.IGNORE_CASE)
        (rows("examen.tsv") + rows("pudo.tsv") + rows("ciencia.tsv") + Science.facts.map { "x\t${it.question}" }).map { it.substringAfter('\t') }.forEach { q -> Personality.entries.forEach { t -> chat.answer(q, t, facts(gym, plan)).first.let { r -> assertNull("$q -> ${r.text}", local.find(r.text)) } } }
    }
    private companion object { const val MIN_EXAM = 0.8 }

    // ───────── La segunda rutina que arman juntos en el chat ─────────

    private val weekly = gym.copy(trainingDays = listOf(1, 2, 3, 5), daysPerWeek = 4)
    private val weeklyPlan by lazy { runBlocking { engine.generate(weekly) } }

    /** La frase tal como la escribió una persona: antes respondía con el horario y ahora arma la rutina. */
    @Test fun secondRoutineFromChat() {
        val f = facts(weekly, weeklyPlan)
        val (r, m) = ask("hola amigo, quisiera que me pudieses crear una rutina paralela para los dias que tengo agendado ejercicios, por ejemplo, el martes en vez de ir al gym, quisiera hacer calistenia de vez en cuando", f)
        val d = r.draft!!; assertEquals(2, d.weekday); assertEquals(Way.CALI, d.way); assertTrue(d.day.main.size >= 4); assertEquals(d, m.draft)
        assertTrue(d.day.main.all { ExerciseLibrary.get(it.exerciseId)!!.equipment == Equipment.NONE })
        // Lo demás se ajusta conversando, y otra pregunta entremedio no la bota.
        fun say(q: String, mem: PudoMemory) = ask(q, f, mem)
        val (short, m1) = say("más corta", m); assertTrue(short.draft!!.day.estimatedMinutes < d.day.estimatedMinutes)
        val (water, m2) = say("¿cuánta agua llevo?", m1); assertNull(water.draft); assertEquals(m1.draft, m2.draft); assertFalse(say("sí", m2).first.save); assertTrue(say("guárdala", m2).first.save)
        val (bar, m3) = say("tengo una barra", m2); assertTrue(bar.draft!!.bar); ask("arma calistenia con barra para el ${dayName(weeklyPlan.days.first { x -> x.main.any { ExerciseLibrary.get(it.exerciseId)!!.pattern == Pattern.PULL } }.weekday)}", f).first.draft!!.let { x -> assertTrue(x.bar && x.day.main.any { ExerciseLibrary.get(it.exerciseId)!!.pattern == Pattern.PULL }) }
        val (abs, m4) = say("más abdomen", m3); assertEquals(bar.draft!!.day.main.size + 1, abs.draft!!.day.main.size)
        val (why, _) = say("¿por qué elegiste estos ejercicios?", m4); assertEquals(abs.draft!!.day, why.draft!!.day); assertTrue("equivalente" in why.text)
        val (push, _) = say("no me gustan las flexiones", m4); assertTrue(push.draft!!.day.main.none { ExerciseLibrary.get(it.exerciseId)!!.name.startsWith("Flexi") })
        val (fri, _) = say("mejor para el viernes", m4); assertEquals(5, fri.draft!!.weekday)
        listOf("me gusta, guárdala", "dale", "listo", "guarda esa").forEach { q -> say(q, m4).first.let { assertTrue(q, it.save); assertEquals(m4.draft, it.draft) } }
        say("descártala", m4).let { (x, left) -> assertTrue(x.drop); assertNull(left.draft) }
        // El peligro siempre va primero, también a mitad de una rutina.
        say("me duele el pecho", m4).let { (x, left) -> assertTrue("131" in x.text); assertNull(x.draft); assertNull(left.draft) }
    }

    @Test fun secondRoutineAsks() {
        val f = facts(weekly, weeklyPlan)
        assertEquals(listOf("Calistenia", "En casa"), ask("hoy no puedo ir al gym", f).first.choices.map { it.label })
        ask("Ármame otra opción para el martes", f).first.choices.let { c -> assertEquals(3, c.size); c.forEach { x -> assertEquals(x.label, 2, ask(x.question, f).first.draft!!.weekday) } }
        assertEquals(listOf("Lunes", "Martes", "Miércoles", "Viernes"), ask("hazme una rutina para el jueves", f).first.choices.map { it.label })
        assertNull(ask("hazme una rutina de calistenia para el martes", facts(weekly, null)).first.draft)
        assertNull(ask("hazme una rutina de calistenia para el martes", facts(weekly, weeklyPlan, listOf(Injury(flags = listOf("Presión en el pecho o me falta el aire"))))).first.draft)
        // Estas siguen yendo donde siempre.
        listOf("¿qué me toca hoy?", "cambia un ejercicio", "quiero una serie menos", "revisa mi rutina", "¿cuándo subo el peso?", "qué me toca el martes").forEach { assertNull(it, ask(it, f).first.draft) }
    }

    /** Con cualquier perfil, lo que arma se puede hacer: con lo que tienes, sin chocar con tus molestias y sin repetir. */
    @Test fun secondRoutinesAreSafe() = runBlocking {
        val hurts = listOf(emptyList(), listOf(Injury(groups = listOf("rodilla"), names = listOf("Rodilla"), level = 1)), listOf(Injury(groups = listOf("hombro"), names = listOf("Hombro"), level = 1)))
        var n = 0; var few = 0
        for (lv in Level.entries) for (g in Goal.entries) for (min in listOf(20, 45, 75)) for (cond in listOf(emptySet(), setOf(Condition.HEART))) {
            val p = Profile(level = lv, goal = g, goals = listOf(g), minutesPerSession = min, trainingDays = listOf(1, 3, 5), daysPerWeek = 3, equipment = setOf(Equipment.GYM), conditions = cond); val pl = engine.generate(p)
            for (hurt in hurts) for (gear in listOf(emptyList(), listOf(GearItem(Gear.DUMBBELLS, 8f)))) for (q in listOf("calistenia para el miércoles", "calistenia en la plaza para el miércoles", "rutina en casa para el miércoles", "otra rutina de gimnasio para el miércoles")) {
                val f = facts(p, pl, hurt).copy(gear = gear); val tag = "$lv $g $min $cond ${hurt.size} $q"
                var (r, m) = ask("hazme una $q", f); val d = r.draft; if (d == null) { few++; continue }
                n++
                fun check(x: Draft, step: String) {
                    val own = chat.drafts.profile(p, x.way, x.bar, gear, x.extra); val ids = x.day.main.map { it.exerciseId }
                    assertEquals("$tag $step", ids.size, ids.toSet().size); assertTrue("$tag $step", ids.size >= 2 && x.day.main.all { it.sets in 1..5 && (it.reps > 0 || it.seconds > 0) })
                    (x.day.warmup + x.day.main + x.day.cooldown).forEach { pe -> val e = ExerciseLibrary.get(pe.exerciseId)!!
                        assertTrue("$tag $step ${e.name}", ExerciseLibrary.available(own, listOf(e)).isNotEmpty()); assertNull("$tag $step ${e.name}", InjuryRules.conflicts(e, hurt)) }
                }
                check(d, "inicio")
                if (gear.isEmpty()) for (step in listOf("más corta", "más difícil", "más abdomen", "otra distinta", "sin saltos", "más fácil", "más larga")) { val (x, y) = ask(step, f, m); x.draft?.let { check(it, step) }; m = y }
            }
        }
        println("AVISO SEGUNDAS $n armadas, $few sin suficientes ejercicios"); assertTrue("$few de ${n + few}", few <= (n + few) * 0.1)
    }
}
