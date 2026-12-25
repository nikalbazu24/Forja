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
data class FoodPrefs(val kcal: Boolean? = null, val protein: Boolean = true, val veg: Boolean = true, val kcalGoal: Int = 0, val consent: Boolean = false) {
    /** Bajo los 18 años las calorías parten apagadas. */
    fun showKcal(p: Profile) = kcal ?: (p.currentAge() >= 18)
}

object MealRules {
    val slots = listOf("Desayuno", "Almuerzo", "Once", "Cena", "Colación")
    val levels = listOf("Sano", "Más o menos", "Chatarra")
    const val VEG_GOAL = 5

    fun slotFor(hour: Int) = when (hour) { in 4..11 -> 0; in 12..15 -> 1; in 16..19 -> 2; else -> 3 }
    fun items(m: MealEntry): List<FoodItem> = runCatching { ForjaJson.decodeFromString<List<FoodItem>>(m.itemsJson) }.getOrDefault(emptyList())
    fun total(items: List<FoodItem>) = items.fold(Totals()) { t, i -> t + Totals(i.kcal * i.count, i.protein * i.count, i.carbs * i.count, i.fat * i.count, i.veg * i.count) }
    fun totalOf(meals: List<MealEntry>) = meals.fold(Totals()) { t, m -> t + total(items(m)) }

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

/** Alimentos comunes con valores aproximados por porción, para anotar sin internet. */
object FoodTable {
    private fun f(n: String, u: String, us: String, g: Int, k: Int, p: Double, c: Double, f: Double, v: Double = 0.0) = FoodItem(n, 1f, u, us, g.toFloat(), k.toFloat(), p.toFloat(), c.toFloat(), f.toFloat(), v.toFloat())
    val all = listOf(
        f("Marraqueta", "pan", "panes", 100, 270, 9.0, 56.0, 1.0), f("Hallulla", "pan", "panes", 90, 280, 8.0, 50.0, 5.0), f("Pan de molde integral", "rebanada", "rebanadas", 30, 75, 3.5, 13.0, 1.0),
        f("Pan pita", "pan", "panes", 60, 165, 5.5, 33.0, 0.7), f("Avena", "taza", "tazas", 80, 300, 10.0, 54.0, 6.0).copy(count = 0.5f), f("Cereal", "taza", "tazas", 30, 115, 2.0, 25.0, 0.8), f("Granola", "taza", "tazas", 100, 460, 10.0, 64.0, 18.0).copy(count = 0.5f),
        f("Arroz cocido", "taza", "tazas", 160, 205, 4.0, 45.0, 0.4), f("Fideos cocidos", "taza", "tazas", 140, 220, 8.0, 43.0, 1.3), f("Quinoa cocida", "taza", "tazas", 185, 220, 8.0, 39.0, 3.6),
        f("Papas cocidas", "unidad", "unidades", 150, 130, 3.0, 30.0, 0.2), f("Puré de papas", "taza", "tazas", 210, 220, 4.0, 35.0, 8.0), f("Papas fritas", "porción", "porciones", 120, 370, 4.0, 48.0, 18.0),
        f("Porotos", "taza", "tazas", 180, 225, 15.0, 40.0, 1.0), f("Lentejas", "taza", "tazas", 200, 230, 18.0, 40.0, 0.8), f("Garbanzos", "taza", "tazas", 165, 270, 14.5, 45.0, 4.2), f("Choclo", "taza", "tazas", 165, 160, 5.0, 34.0, 2.0, 2.0),
        f("Pollo a la plancha", "pechuga", "pechugas", 150, 250, 46.0, 0.0, 5.5), f("Pollo asado con piel", "trutro", "trutros", 130, 290, 31.0, 0.0, 18.0), f("Carne de vacuno", "bistec", "bistecs", 130, 270, 35.0, 0.0, 14.0), f("Carne molida", "porción", "porciones", 100, 250, 26.0, 0.0, 15.0),
        f("Cerdo", "chuleta", "chuletas", 130, 300, 34.0, 0.0, 18.0), f("Pescado a la plancha", "filete", "filetes", 150, 190, 36.0, 0.0, 4.0), f("Salmón", "filete", "filetes", 150, 310, 33.0, 0.0, 19.0), f("Atún en lata", "lata", "latas", 110, 125, 28.0, 0.0, 1.0),
        f("Huevo", "unidad", "unidades", 50, 72, 6.3, 0.4, 5.0), f("Jamón de pavo", "lámina", "láminas", 20, 22, 3.5, 0.6, 0.6), f("Vienesa", "unidad", "unidades", 45, 130, 5.0, 2.0, 11.0), f("Longaniza", "unidad", "unidades", 80, 260, 12.0, 2.0, 23.0),
        f("Leche descremada", "vaso", "vasos", 200, 70, 7.0, 10.0, 0.3), f("Leche entera", "vaso", "vasos", 200, 125, 6.5, 9.6, 6.6), f("Yogur", "unidad", "unidades", 125, 100, 5.0, 16.0, 1.8), f("Yogur griego", "unidad", "unidades", 115, 85, 10.0, 5.0, 2.5),
        f("Queso", "lámina", "láminas", 25, 90, 6.0, 0.5, 7.0), f("Quesillo", "rebanada", "rebanadas", 40, 40, 5.0, 1.5, 1.6), f("Proteína en polvo", "medida", "medidas", 30, 120, 24.0, 3.0, 1.5),
        f("Palta", "palta", "paltas", 150, 240, 3.0, 13.0, 22.0, 1.8).copy(count = 0.5f), f("Tomate", "unidad", "unidades", 120, 22, 1.0, 4.7, 0.2, 1.5), f("Lechuga", "taza", "tazas", 50, 8, 0.6, 1.5, 0.1, 0.6), f("Ensalada mixta", "plato", "platos", 150, 40, 2.0, 8.0, 0.4, 1.9),
        f("Zanahoria", "unidad", "unidades", 80, 33, 0.7, 7.7, 0.2, 1.0), f("Brócoli", "taza", "tazas", 150, 52, 3.5, 10.0, 0.6, 1.9), f("Verduras salteadas", "taza", "tazas", 150, 90, 3.0, 12.0, 4.0, 1.9), f("Zapallo", "taza", "tazas", 200, 60, 2.0, 14.0, 0.3, 2.0),
        f("Plátano", "unidad", "unidades", 120, 105, 1.3, 27.0, 0.4, 1.5), f("Manzana", "unidad", "unidades", 170, 90, 0.4, 24.0, 0.3, 2.0), f("Naranja", "unidad", "unidades", 150, 70, 1.4, 17.0, 0.2, 1.9), f("Uvas", "taza", "tazas", 150, 104, 1.1, 27.0, 0.2, 1.9), f("Frutillas", "taza", "tazas", 150, 48, 1.0, 12.0, 0.5, 1.9), f("Sandía", "tajada", "tajadas", 280, 85, 1.7, 21.0, 0.4, 3.0),
        f("Aceite", "cucharada", "cucharadas", 13, 118, 0.0, 0.0, 13.5), f("Mayonesa", "cucharada", "cucharadas", 14, 95, 0.1, 0.4, 10.3), f("Mantequilla", "cucharadita", "cucharaditas", 5, 36, 0.0, 0.0, 4.1), f("Azúcar", "cucharadita", "cucharaditas", 4, 16, 0.0, 4.0, 0.0), f("Mermelada", "cucharada", "cucharadas", 20, 50, 0.1, 13.0, 0.0), f("Manjar", "cucharada", "cucharadas", 20, 63, 1.4, 11.0, 1.5), f("Mantequilla de maní", "cucharada", "cucharadas", 16, 95, 4.0, 3.0, 8.0),
        f("Maní", "puñado", "puñados", 30, 170, 7.7, 4.8, 14.8), f("Almendras", "puñado", "puñados", 30, 174, 6.3, 6.5, 15.0), f("Chocolate", "cuadrado", "cuadrados", 10, 54, 0.7, 6.0, 3.1), f("Galletas dulces", "unidad", "unidades", 12, 58, 0.7, 8.4, 2.4), f("Queque", "trozo", "trozos", 70, 260, 4.0, 36.0, 11.0), f("Helado", "bola", "bolas", 65, 135, 2.3, 16.0, 7.0),
        f("Empanada de pino", "unidad", "unidades", 230, 560, 20.0, 62.0, 26.0), f("Completo", "unidad", "unidades", 230, 560, 15.0, 45.0, 36.0), f("Hamburguesa", "unidad", "unidades", 220, 540, 27.0, 41.0, 29.0), f("Pizza", "trozo", "trozos", 110, 295, 12.0, 34.0, 12.0), f("Sushi", "pieza", "piezas", 30, 48, 1.6, 7.5, 1.2), f("Sopaipilla", "unidad", "unidades", 55, 190, 3.0, 25.0, 9.0), f("Cazuela", "plato", "platos", 450, 370, 28.0, 42.0, 10.0, 1.0), f("Charquicán", "plato", "platos", 350, 380, 20.0, 45.0, 13.0, 1.5),
        f("Café solo", "taza", "tazas", 200, 3, 0.2, 0.0, 0.0), f("Café con leche", "taza", "tazas", 250, 85, 5.0, 8.0, 3.5), f("Té", "taza", "tazas", 200, 2, 0.0, 0.5, 0.0), f("Bebida", "vaso", "vasos", 200, 84, 0.0, 21.0, 0.0), f("Bebida sin azúcar", "vaso", "vasos", 200, 1, 0.0, 0.0, 0.0), f("Jugo natural", "vaso", "vasos", 200, 90, 1.0, 21.0, 0.3), f("Cerveza", "lata", "latas", 350, 150, 1.5, 13.0, 0.0), f("Vino", "copa", "copas", 150, 125, 0.1, 4.0, 0.0),
    )
    private fun plain(s: String) = java.text.Normalizer.normalize(s.lowercase(), java.text.Normalizer.Form.NFD).replace(Regex("\\p{Mn}"), "")
    fun search(q: String): List<FoodItem> { val k = plain(q.trim()); return if (k.isEmpty()) all else all.filter { k in plain(it.name) }.sortedBy { !plain(it.name).startsWith(k) } }
}
