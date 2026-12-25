package com.forja.app.domain

import com.forja.app.data.Condition
import com.forja.app.data.Profile
import kotlinx.serialization.Serializable
import java.util.Locale
import kotlin.math.roundToInt

enum class WaterUnit(val label: String) { LITERS("Litros"), ML("ml"), GLASSES("Vasos"), BOTTLES("Botellas") }

/** Cómo anotas el agua: tu meta (0 = la sugerida), la unidad y cuánto lleva cada botón. Siempre se guarda en mililitros. */
@Serializable
data class WaterPrefs(val goalMl: Int = 0, val unit: WaterUnit = WaterUnit.LITERS, val cups: List<Int> = listOf(250, 500, 1000)) {
    /** [extra] es lo que se suma por tu movimiento del día. */
    fun goal(p: Profile, extra: Int = 0) = (if (goalMl > 0) goalMl else suggested(p)) + extra
    fun withCup(i: Int, ml: Int) = copy(cups = cups.mapIndexed { k, v -> if (k == i) ml.coerceIn(50, 3000) else v })

    fun amount(ml: Int): String = when (unit) {
        WaterUnit.LITERS -> liters(ml)
        WaterUnit.ML -> "${thousands(ml)} ml"
        WaterUnit.GLASSES -> count(ml, cups[0], "vaso", "vasos")
        WaterUnit.BOTTLES -> count(ml, cups[1], "botella", "botellas")
    }

    companion object {
        val names = listOf("Vaso", "Botella", "Grande")
        const val MAX_DAY = 10_000
        private val cl = Locale("es", "CL")
        fun suggested(p: Profile) = WellbeingRules.waterGoal(p) * 250
        /** Con estas condiciones la cantidad de líquido la define un médico: no se sugiere una propia. */
        fun askDoctor(p: Profile) = p.medicalRestriction || Condition.HEART in p.conditions
        fun size(ml: Int) = if (ml < 1000) "$ml ml" else liters(ml)
        fun thousands(n: Int) = "%,d".format(cl, n)
        private fun liters(ml: Int): String {
            val c = (ml / 10f).roundToInt()                       // centésimas de litro
            val dec = "%02d".format(c % 100).trimEnd('0')
            return "${c / 100}${if (dec.isEmpty()) "" else ",$dec"} L"
        }
        private fun count(ml: Int, one: Int, a: String, b: String): String {
            val t = (ml * 10f / one).roundToInt()
            return "${t / 10}${if (t % 10 == 0) "" else ",${t % 10}"} ${if (t == 10) a else b}"
        }
    }
}
