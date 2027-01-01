package com.forja.app.domain.ai

import com.forja.app.data.Exercise
import com.forja.app.data.ExerciseLibrary
import com.forja.app.data.Muscle
import com.forja.app.data.RoutinePlan
import com.forja.app.domain.LocalCoach

/** Encuentra de qué ejercicio o músculo hablas aunque no escribas el nombre completo («la sentadilla», «lagartijas», «press banca»). */
object ExerciseFinder {
    // Palabras que no identifican un ejercicio («peso» aparece en casi todas las preguntas de carga).
    private val noise = setOf("de", "con", "en", "la", "el", "las", "los", "a", "al", "una", "un", "para", "y", "del", "por", "sin", "o", "peso", "subir", "subida", "saltar", "posicion", "estiramiento", "hacer")
    private val aliases = listOf(
        "lagartija" to "flexion brazo", "push up" to "flexion brazo", "estocada" to "zancada", "press militar" to "press hombro", "desarrollo militar" to "press hombro", "trotar" to "trote", "correr" to "trote", "trotadora" to "trote",
        "bici" to "bicicleta", "cuerda" to "saltar cuerda", "escalera" to "escalera", "mountain climber" to "escalador", "jumping jack" to "salto tijera", "puente gluteo" to "puente gluteo", "pull up" to "dominada",
        "bulgara" to "sentadilla bulgara", "goblet" to "sentadilla goblet", "hip thrust" to "hip thrust", "face pull" to "jalon cara", "dead bug" to "bicho muerto", "fondo" to "fondo", "abdominal" to "crunch",
    )

    fun stem(w: String) = when {
        w.length > 5 && w.endsWith("ones") -> w.dropLast(2); w.length > 5 && w.endsWith("ales") -> w.dropLast(2)
        w.length > 4 && w.endsWith("s") && !w.endsWith("ps") -> w.dropLast(1); else -> w
    }
    fun words(s: String) = LocalCoach.plain(s).split(Regex("[^a-z0-9]+")).filter { it.isNotBlank() }.map(::stem)

    private fun near(a: String, b: String): Boolean {
        if (a == b) return true
        if (a.length < 6 || b.length < 6 || kotlin.math.abs(a.length - b.length) > 1) return false
        var i = 0; while (i < a.length && i < b.length && a[i] == b[i]) i++
        var j = 0; while (j < a.length - i && j < b.length - i && a[a.length - 1 - j] == b[b.length - 1 - j]) j++
        return maxOf(a.length, b.length) - i - j <= 1
    }

    private val hello = Regex("^ (hola )?(muy )?(buen|bueno|buena) (dias?|tarde|noche)(?= .)")
    private fun line(message: String) = (" " + words(message).joinToString(" ") + " ").replace(hello, " ")
    private fun tokens(message: String): Set<String> {
        val line = line(message); val w = line.trim().split(" ")
        return (w + aliases.filter { (k, _) -> " $k " in line }.flatMap { it.second.split(" ") }).toSet()
    }
    private val names by lazy { ExerciseLibrary.everything.associate { it.id to words(it.name).filter { w -> w !in noise }.distinct() } }
    private val full by lazy { ExerciseLibrary.everything.associate { it.id to words(it.name) } }

    /** Zonas, implementos y palabras de todos los días: ayudan a elegir entre dos ejercicios, pero solas no nombran ninguno («está ocupada la máquina», «termino muerto»). */
    private val weak = setOf(
        "maquina", "cambio", "postura", "cargada", "muerto", "rack", "dia", "dias", "bueno", "levantamiento", "barra", "mancuerna", "banda", "polea", "disco", "kettlebell", "banco", "suelo", "pared", "agarre", "abierto", "cerrado", "alto", "bajo", "lado", "lateral", "frente", "atra", "abajo", "arriba",
        "equilibrio", "fuerza", "pie", "mano", "codo", "talon", "rodilla", "tobillo", "muneca", "cuello", "cadera", "cintura", "cuerpo", "pierna", "brazo", "hombro", "pecho", "espalda", "gluteo", "cuadricep", "cuadriceps", "femoral", "isquiotibial", "aductor", "aductore", "pantorrilla", "gemelo", "bicep", "biceps", "tricep", "triceps", "antebrazo", "trapecio", "abdomen", "core",
    )
    /** Si dices solo «press» o «peso muerto», se entiende el más común. */
    private val usual = setOf("Press de banca con mancuernas", "Peso muerto convencional", "Prensa de piernas", "Remo con mancuerna", "Curl de bíceps", "Hip thrust en banco")

    private fun score(ex: Exercise, said: Set<String>, line: String): Int {
        val name = names[ex.id].orEmpty().ifEmpty { return 0 }; val whole = full[ex.id].orEmpty(); val named = " ${whole.joinToString(" ")} " in line
        val stretch = "estiramiento" in whole; val stretching = said.any { it.startsWith("estir") || it.startsWith("elong") }
        if (stretch && !stretching) return 0
        val hit = name.filter { n -> said.any { it == n || (it !in weak && near(it, n)) } }; val miss = name - hit.toSet()
        val strong = hit.filter { it !in weak || (it == "muerto" && " peso muerto " in line) }
        if (hit.isEmpty() || (strong.isEmpty() && !named && !stretch) || (name.first() !in hit && hit.size < 2)) return 0
        return strong.size * 10 + (hit.size - strong.size) * 5 - miss.size * 2 + (if (miss.isEmpty()) 12 else 0) + (if (ex.name in usual) 2 else 0) +
            (if (named) whole.size * 2 else 0)   // dijiste el nombre completo: gana el más largo que calce
    }

    /** [boost] inclina la balanza hacia tu rutina: «la sentadilla» es la que tú haces. */
    fun find(message: String, plan: RoutinePlan? = null, boost: Int = 20): Exercise? {
        val said = tokens(message); val line = line(message); val mine = plan?.days.orEmpty().flatMap { it.warmup + it.main + it.cooldown }.map { it.exerciseId }.toSet(); val own = ExerciseLibrary.all.map { it.id }.toSet()
        return ExerciseLibrary.everything.map { it to score(it, said, line) }.filter { it.second > 0 }
            .maxByOrNull { (ex, sc) -> sc + (if (ex.id in mine) boost else 0) + (if (ex.id in own) 3 else 0) }?.first
    }

    /** Solo entre los ejercicios dados, del que más calza al que menos. */
    fun among(message: String, ids: List<String>): List<String> {
        val said = tokens(message); val line = line(message)
        return ids.mapNotNull { id -> ExerciseLibrary.get(id)?.let { id to score(it, said, line) } }.filter { it.second > 0 }.sortedByDescending { it.second }.map { it.first }.distinct()
    }

    private val legs = setOf(Muscle.QUADS, Muscle.HAMSTRINGS, Muscle.GLUTES, Muscle.CALVES, Muscle.ADDUCTORS)
    private val muscles = mapOf(
        "pecho" to setOf(Muscle.CHEST), "pectoral" to setOf(Muscle.CHEST), "espalda" to setOf(Muscle.BACK, Muscle.LOWER_BACK, Muscle.TRAPS), "dorsal" to setOf(Muscle.BACK), "lumbar" to setOf(Muscle.LOWER_BACK),
        "pierna" to legs, "gluteo" to setOf(Muscle.GLUTES), "poto" to setOf(Muscle.GLUTES), "trasero" to setOf(Muscle.GLUTES), "cuadricep" to setOf(Muscle.QUADS), "cuadriceps" to setOf(Muscle.QUADS), "femoral" to setOf(Muscle.HAMSTRINGS), "isquiotibial" to setOf(Muscle.HAMSTRINGS),
        "pantorrilla" to setOf(Muscle.CALVES), "gemelo" to setOf(Muscle.CALVES), "brazo" to setOf(Muscle.BICEPS, Muscle.TRICEPS, Muscle.FOREARMS), "biceps" to setOf(Muscle.BICEPS), "triceps" to setOf(Muscle.TRICEPS), "antebrazo" to setOf(Muscle.FOREARMS),
        "hombro" to setOf(Muscle.SHOULDERS), "trapecio" to setOf(Muscle.TRAPS), "abdomen" to setOf(Muscle.ABS, Muscle.OBLIQUES), "abdominal" to setOf(Muscle.ABS, Muscle.OBLIQUES), "abdominale" to setOf(Muscle.ABS, Muscle.OBLIQUES), "core" to setOf(Muscle.ABS, Muscle.OBLIQUES), "guata" to setOf(Muscle.ABS, Muscle.OBLIQUES),
    )
    fun muscle(message: String): Set<Muscle> = words(message).mapNotNull { muscles[it] }.flatten().toSet()
}
