package com.forja.app.domain

import com.forja.app.data.ForjaJson
import com.forja.app.data.Goal
import com.forja.app.data.MealEntry
import com.forja.app.data.Profile
import kotlinx.serialization.Serializable
import kotlin.math.roundToInt

/** Un alimento del plato. Los valores son por una unidad (una taza, un huevo); [count] dice cuántas hay. */
@Serializable
data class FoodItem(
    val name: String, val count: Float = 1f, val unit: String = "porción", val units: String = "porciones",
    val grams: Float = 0f, val kcal: Float = 0f, val protein: Float = 0f, val carbs: Float = 0f, val fat: Float = 0f, val veg: Float = 0f,
    /** Cómo se marca según el catálogo: 1 sano, 2 más o menos, 3 chatarra, 0 sin clasificar. */
    val level: Int = 0,
) {
    val amount: String get() {
        val g = (grams * count).roundToInt()
        return "${MealRules.count(count)} ${if (count > 1f) units else unit}" + if (g > 0) ", $g g" else ""
    }
}

data class Totals(val kcal: Float = 0f, val protein: Float = 0f, val carbs: Float = 0f, val fat: Float = 0f, val veg: Float = 0f) {
    operator fun plus(o: Totals) = Totals(kcal + o.kcal, protein + o.protein, carbs + o.carbs, fat + o.fat, veg + o.veg)
}

/** Qué se ve en Comida. kcalGoal 0 = la meta aproximada según tus datos. */
@Serializable
data class FoodPrefs(val kcal: Boolean? = null, val protein: Boolean = true, val veg: Boolean = true, val kcalGoal: Int = 0, val consent: Boolean = false, val autoShot: Boolean = true) {
    /** Bajo los 18 años las calorías parten apagadas. */
    fun showKcal(p: Profile) = kcal ?: (p.currentAge() >= 18)
}

object MealRules {
    val slots = listOf("Desayuno", "Almuerzo", "Merienda", "Cena", "Snack")
    val levels = listOf("Sano", "Más o menos", "Chatarra")
    const val VEG_GOAL = 5

    fun slotFor(hour: Int) = when (hour) { in 4..11 -> 0; in 12..15 -> 1; in 16..19 -> 2; else -> 3 }
    fun items(m: MealEntry): List<FoodItem> = runCatching { ForjaJson.decodeFromString<List<FoodItem>>(m.itemsJson) }.getOrDefault(emptyList())
    fun total(items: List<FoodItem>) = items.fold(Totals()) { t, i -> t + Totals(i.kcal * i.count, i.protein * i.count, i.carbs * i.count, i.fat * i.count, i.veg * i.count) }
    fun totalOf(meals: List<MealEntry>) = meals.fold(Totals()) { t, m -> t + total(items(m)) }

    /**
     * La marca de una comida, según lo que pesa cada tipo de alimento en sus calorías.
     * Un poco de salsa no convierte el plato en chatarra; casi la mitad del plato, sí. 0 = no alcanza para saberlo.
     */
    fun autoLevel(items: List<FoodItem>): Int {
        val on = items.filter { it.count > 0f }.map { it.copy(level = FoodTable.level(it)) }
        val known = on.filter { it.level > 0 }.ifEmpty { return 0 }
        fun sum(l: List<FoodItem>) = l.sumOf { (it.kcal * it.count).toDouble() }
        val all = sum(on); val junk = sum(known.filter { it.level == 3 }); val mid = sum(known.filter { it.level == 2 })
        if (all < 5) return known.maxOf { it.level }
        if (sum(known) < all * 0.4) return 0
        return when {
            junk >= all * 0.45 && junk >= 60 -> 3
            junk >= all * 0.10 || junk + mid >= all * 0.45 -> 2
            else -> 1
        }
    }

    /** La marca del día sale de sus comidas: basta una chatarra para que el día no sea "sin chatarra". */
    fun dayLevel(meals: List<MealEntry>): Int = meals.maxOfOrNull { it.level } ?: 0

    /** Calorías de referencia: solo para adultos sin una condición que requiera indicación médica, y con peso y estatura anotados. */
    /** Lo que gasta tu cuerpo en reposo en un día. Mifflin-St Jeor con el promedio entre ambos sexos, porque Forja no lo pregunta. */
    fun basal(p: Profile): Float = 10f * (p.weightKg ?: 70f) + 6.25f * (p.heightCm ?: 168) - 5f * p.currentAge() - 78f
    /** Tu referencia sin contar el movimiento, para sumarle el que midió el reloj. */
    fun kcalBase(p: Profile): Int? {
        if (kcalGoal(p) == null) return null
        val goal = when (p.goal) { Goal.LOSE_WEIGHT -> if (p.bmi() >= 22f) 0.88f else 1f; Goal.MUSCLE -> 1.06f; else -> 1f }
        return ((basal(p) * 1.15f * goal) / 100f).roundToInt().times(100).coerceIn(1600, 4000)
    }
    fun kcalGoal(p: Profile, moved: Int): Int? = if (moved > 0) kcalBase(p)?.plus(moved) else kcalGoal(p)
    fun kcalGoal(p: Profile): Int? {
        val w = p.weightKg ?: return null; val h = p.heightCm ?: return null; val age = p.currentAge()
        if (age < 18 || p.gentleOnly) return null
        // Mifflin-St Jeor con el promedio entre ambos sexos, porque Forja no lo pregunta.
        val base = 10f * w + 6.25f * h - 5f * age - 78f
        val move = when (p.activeDays.size) { 0, 1 -> 1.35f; 2, 3 -> 1.45f; 4, 5 -> 1.55f; else -> 1.65f }
        val goal = when (p.goal) { Goal.LOSE_WEIGHT -> if (p.bmi() >= 22f) 0.88f else 1f; Goal.MUSCLE -> 1.06f; else -> 1f }
        return ((base * move * goal) / 100f).roundToInt().times(100).coerceIn(1600, 4000)
    }
    fun proteinGoal(p: Profile): Int? {
        val w = p.weightKg ?: return null
        if (p.currentAge() < 18 || p.gentleOnly) return null
        val per = if (listOf(Goal.MUSCLE, Goal.TONE, Goal.LOSE_WEIGHT).any { it in p.allGoals }) 1.6f else 1.2f
        return ((w * per) / 5f).roundToInt() * 5
    }

    fun count(c: Float): String {
        val whole = c.toInt(); val half = c - whole >= 0.25f
        return if (half) (if (whole == 0) "½" else "$whole ½") else "$whole"
    }
    fun kcal(v: Float) = WaterPrefs.thousands((v / 10f).roundToInt() * 10)
    fun num(v: Float) = WaterPrefs.thousands(v.roundToInt())
    fun one(v: Float) = MeasureRules.fmt((v * 10).roundToInt() / 10f)
}

/** Catálogo de comidas, salsas y bebidas con valores aproximados por porción y su marca. Va dentro de la app: funciona sin internet. */
object FoodTable {
    private class Row(val item: FoodItem, val keys: List<String>)
    // Sale de tools/foods.txt; el servidor usa el mismo catálogo.
    private val rows: List<Row> by lazy {
        FoodTable::class.java.getResourceAsStream("/foods.tsv")!!.bufferedReader().useLines { l -> l.filter { it.isNotBlank() }.map { line ->
            val c = line.split('\t'); fun n(i: Int) = c[i].toFloat()
            Row(FoodItem(c[0], n(11), c[3], c[4], n(5), n(6), n(7), n(8), n(9), n(10), c[2].toInt()), (listOf(c[0]) + c[12].split(",")).map { plain(it) }.filter { it.isNotEmpty() })
        }.toList() }
    }
    val all: List<FoodItem> by lazy { rows.map { it.item } }
    private val byName by lazy { HashMap<String, FoodItem>().apply { rows.forEach { r -> r.keys.drop(1).forEach { put(it, r.item) } }; rows.forEach { put(it.keys[0], it.item) } } }
    fun find(name: String): FoodItem? = byName[plain(name)]
    fun level(i: FoodItem): Int = if (i.level > 0) i.level else find(i.name)?.level ?: 0
    private val marks = Regex("\\p{Mn}")
    private fun plain(s: String) = java.text.Normalizer.normalize(s.trim().lowercase(), java.text.Normalizer.Form.NFD).replace(marks, "")
    /** Busca por nombre u otros nombres; varias palabras en cualquier orden. */
    fun search(q: String): List<FoodItem> {
        val k = plain(q); if (k.isEmpty()) return all
        val words = k.split(" ").filter { it.length > 2 || it == k }.ifEmpty { listOf(k) }
        return rows.filter { r -> r.keys.any { n -> words.all { it in n } } }.sortedBy { r -> if (r.keys[0] == k) 0 else if (r.keys[0].startsWith(k)) 1 else if (r.keys.any { it.startsWith(k) }) 2 else 3 }.map { it.item }
    }
}
