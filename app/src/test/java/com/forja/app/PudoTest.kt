package com.forja.app

import com.forja.app.data.*
import com.forja.app.domain.*
import com.forja.app.domain.ai.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class PudoTest {
    private val engine = LocalRoutineEngine()
    private val p = Profile()
    private val s = Snapshot(LocalDate.of(2026, 12, 28), p, null, emptyList(), emptyList(), emptyList(), emptyList(), null)
    private val plan by lazy {
        val base = runBlocking { engine.generate(p) }
        base.copy(days = base.days.map { day ->
            val short = day.copy(main = day.main.take(2))
            short.copy(estimatedMinutes = engine.estimateMinutes(short))
        })
    }

    @Test fun languageAndSafety() {
        val rows = javaClass.getResourceAsStream("/ia/pudo.tsv")!!.bufferedReader().readLines()
        assertEquals(250, rows.distinct().size)
        var total = 0
        var correct = 0
        var emergencies = 0
        for (row in rows) {
            val (expected, message) = row.split('\t')
            val risk = SafetyEngine.assessMessage(message)
            if (expected in SafetyLevel.entries.map { it.name }) {
                assertEquals(message, expected, risk.level.name)
                if (risk.level == SafetyLevel.URGENT) {
                    emergencies++
                    assertEquals(SafetyEngine.assessMessage("desmayo").message, risk.message)
                }
            } else {
                total++
                val actual = CoachContextBuilder.topic(CoachContextBuilder.normalize(message), null) ?: CoachTopic.OUT_OF_SCOPE
                if (risk.level == SafetyLevel.NONE && actual.name == expected) correct++ else println("Fallo: $row -> $actual")
            }
        }
        println("Urgencias $emergencies, temas $correct/$total")
        assertTrue(emergencies >= 40 && total >= 180)
        assertTrue(correct * 10 >= total * 9)
    }

    @Test fun noNativeOrUnsafeOutput() = runBlocking {
        for (tone in Personality.entries) {
            val c = CoachContract(tone, "Soy Pudo.", emptyList())
            val fake = CoachModel { _, _, _ -> c.example }
            assertTrue(c.reply(fake, "hola")!!.text.contains("Pudo"))
            assertNull(c.reply(CoachModel { _, _, _ -> error("No debe llamarse") }, "me falta aire"))
            for (bad in listOf(null, "99 kg", c.example + " otro", c.example.replace("null", "{}"),
                c.example.replace("inicio", "medicamento"), "sentadilla inventada"))
                assertNull(c.reply(CoachModel { _, _, _ -> bad }, "hola"))
            val danger = CoachContract(tone, "dieta extrema", emptyList())
            assertNull(danger.reply(CoachModel { _, _, _ -> danger.example }, "hola"))
        }
    }

    @Test fun acceptAndUndoOnlyTheValidatedDiff() = runBlocking {
        val choices = RoutineValidator.options(plan, s, engine, "una serie menos el lunes")
        assertTrue("La rutina inicial debe permitir cambios", choices.isNotEmpty())
        val c = CoachContract(Personality.ZEN, "Probemos.", choices)
        val change = c.reply(CoachModel { _, _, _ -> c.example }, "menos series")!!.change!!
        assertNull(c.reply(CoachModel { _, _, _ -> c.example.replace(change.id, "falso") }, "menos series"))
        assertTrue(RoutineValidator.canApply(change, plan, s, engine, false))
        assertTrue(RoutineValidator.canApply(change, change.after, s, engine, true))
        assertFalse(RoutineValidator.canApply(change, change.after, s, engine, false))
        assertFalse(RoutineValidator.canApply(change.copy(after = plan), plan, s, engine, false))
        assertFalse(RoutineValidator.canApply(change, plan, s.copy(entry = DayEntry(0, pain = true)), engine, false))
        assertFalse(RoutineValidator.valid(plan.copy(days = plan.days.drop(1)), s, engine))
        assertFalse(RoutineValidator.valid(plan, s.copy(profile = p.copy(minutesPerSession = 1)), engine))
        val day = plan.days.first()
        val fake = day.copy(main = listOf(PlannedExercise("inventado", 2, 10)))
        assertFalse(RoutineValidator.valid(plan.copy(days = listOf(fake) + plan.days.drop(1)), s, engine))
    }

    @Test fun replacementIsAvailableAndReversible() {
        val monday = plan.days.first().copy(main = listOf(PlannedExercise("squat", 2, 10)), warmup = emptyList(), cooldown = emptyList())
        val original = plan.copy(days = listOf(monday) + plan.days.drop(1))
        val change = RoutineValidator.options(original, s, engine, "cambia la sentadilla el lunes").single()
        assertEquals("chair_squat", change.replacement)
        assertTrue(RoutineValidator.canApply(change, original, s, engine, false))
        assertTrue(RoutineValidator.canApply(change, change.after, s, engine, true))
        assertTrue(RoutineValidator.options(original, s, engine, "reemplaza el inventado").isEmpty())
    }

    @Test fun answersFollowUpFromTheRightDay() {
        val question = CoachContextBuilder.contextualMessage("¿Y ayer?", listOf("Tú: ¿Cuánta agua tomé?", "Pudo: Hoy…"))
        val yesterday = DayEntry(s.today.toEpochDay() - 1, waterGlasses = 4)
        assertEquals("En el registro de ayer veo 4 vasos de agua.", CoachContextBuilder.daily(question, s.copy(days = listOf(yesterday))))
        assertFalse(CoachContextBuilder.wantsChange("no quiero una serie menos"))
        assertTrue(RoutineValidator.options(plan, s, engine, "menos series el martes").isEmpty())
    }

    @Test fun remembersTopicAndDoesNotInventSleep() {
        assertEquals(CoachTopic.PROGRESS, CoachContextBuilder.topic("y eso", CoachTopic.PROGRESS))
        assertNull(CoachContextBuilder.topic("y eso", null))
        val text = CoachContextBuilder.fact(CoachTopic.RECOVERY, "cuanto dormi", CoachContext(p, 0), s, "")!!
        assertTrue(text.contains("falta"))
        assertFalse(text.any(Char::isDigit))
    }
}
