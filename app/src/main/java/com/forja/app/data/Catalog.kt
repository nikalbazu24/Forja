package com.forja.app.data

import kotlinx.serialization.Serializable

@Serializable
private data class CatalogEntry(
    val id: String, val name: String, val cat: String, val gear: String, val equipment: Equipment, val kind: ExKind, val pattern: Pattern,
    val primary: List<Muscle>, val secondary: List<Muscle> = emptyList(), val difficulty: Int = 1, val timed: Boolean = false, val impact: Boolean = false,
    val description: String = "", val steps: List<String> = emptyList(), val mistakes: List<String> = emptyList(), val avoid: List<Condition> = emptyList(),
)

@Serializable
private data class CatalogFile(val own: Map<String, String>, val ownGear: Map<String, String>, val items: List<CatalogEntry>)

/**
 * Biblioteca grande por familias (RepDB, repdb.co). Sirve para buscar y cambiar ejercicios;
 * las rutinas automáticas siguen armándose con los ejercicios propios, que están revisados a mano.
 */
object ExerciseCatalog {
    val categories = listOf(
        "Sentadillas", "Prensa de piernas", "Peso muerto y bisagra", "Zancadas y subidas", "Glúteos y cadera", "Cuádriceps", "Femoral", "Pantorrillas",
        "Press de pecho y flexiones", "Aperturas", "Jalones y dominadas", "Remos", "Press de hombro", "Elevaciones y trapecio", "Bíceps y antebrazo", "Tríceps",
        "Abdomen y core", "Cardio", "Fuerza avanzada", "Movilidad y estiramientos", "Yoga, pilates y equilibrio",
    )

    private val file: CatalogFile by lazy {
        val text = ExerciseCatalog::class.java.classLoader!!.getResourceAsStream("catalog.json")!!.bufferedReader(Charsets.UTF_8).use { it.readText() }
        ForjaJson.decodeFromString(CatalogFile.serializer(), text)
    }
    private val entries by lazy { file.items.associateBy { it.id } }

    val items: List<Exercise> by lazy {
        file.items.map {
            Exercise(id = it.id, name = it.name, kind = it.kind, pattern = it.pattern, primary = it.primary, secondary = it.secondary, equipment = it.equipment,
                difficulty = it.difficulty, timed = it.timed, impact = it.impact, description = it.description, steps = it.steps,
                breathing = "Suelta el aire al hacer la fuerza.", mistakes = it.mistakes, safety = "Empieza con poco peso y detente si algo duele.", easier = "", harder = "", avoidIf = it.avoid.toSet())
        }
    }
    private val byId by lazy { items.associateBy { it.id } }

    fun get(id: String): Exercise? = byId[id]
    fun category(id: String): String = entries[id]?.cat ?: file.own[id] ?: ""

    /** Con qué se hace, con más detalle que el equipamiento del perfil. */
    fun gear(ex: Exercise): String = entries[ex.id]?.gear ?: file.ownGear[ex.id] ?: when (ex.equipment) {
        Equipment.NONE -> "Sin nada"; Equipment.DUMBBELLS -> "Mancuernas"; Equipment.BANDS -> "Banda"; Equipment.BAR -> "Barra"; Equipment.GYM -> "Máquina"
    }
}
