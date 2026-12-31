package com.forja.app.domain

/** Pudo, el pudú de Forja. Cada ánimo responde a algo que pasó de verdad en tu día. */
enum class PudoMood(val key: String, val label: String) {
    READY("listo", "te saluda"),
    STRONG("fuerte", "levanta una mancuerna"),
    PROUD("orgullo", "está orgulloso"),
    WATCH("ojo", "mira la hora"),
    MISS("pena", "te extraña"),
    REST("sueno", "descansa"),
    FOOD("comida", "come una manzana"),
    CARE("cuidado", "te cuida"),
}

object PudoRules {
    /** Desde esta hora, si te toca y no has entrenado, mira el reloj. */
    const val LATE = 19

    /**
     * Lo que ya hiciste manda; después la salud, y recién ahí la hora o los días sin verte.
     * Solo te extraña si se cortó la racha: los descansos del plan no cuentan como ausencia.
     */
    fun mood(trained: Boolean, hurt: Boolean, training: Boolean, rest: Boolean, streak: Int, daysSince: Int?, hour: Int): PudoMood = when {
        hurt -> PudoMood.CARE
        trained -> PudoMood.PROUD
        training -> PudoMood.STRONG
        streak == 0 && (daysSince ?: 0) >= 3 -> PudoMood.MISS
        rest || hour < 5 -> PudoMood.REST
        hour >= LATE -> PudoMood.WATCH
        else -> PudoMood.READY
    }

    private val lines = mapOf(
        PudoMood.READY to listOf("¿Vamos? Ya calenté", "Me puse el cintillo. Falta que tú vengas", "Hoy tengo ganas de mover fierros", "Las pesas preguntaron por ti"),
        PudoMood.STRONG to listOf("Una más. Yo te cuento", "Vas bien. No sueltes la técnica", "Respira y dale"),
        PudoMood.PROUD to listOf("¡Se pudo! Mira cómo arden", "Eso fue tuyo y de nadie más", "Me tienes saltando", "Mis cachitos no se apagan contigo"),
        PudoMood.WATCH to listOf("Aún alcanzas: 10 minutos", "No es por apurarte, pero miré la hora", "Una versión corta y dormimos tranquilos"),
        PudoMood.MISS to listOf("Se me apagaron los cachitos", "Te guardé el puesto", "Volvamos suave, sin apuro"),
        PudoMood.REST to listOf("Hoy se descansa. Yo ya empecé", "El músculo crece mientras duermes", "Shhh, estoy recuperando"),
        PudoMood.FOOD to listOf("¿Y tú, qué comiste hoy?", "Yo voy en la manzana"),
        PudoMood.CARE to listOf("Vamos con calma", "Primero te recuperas", "Hoy te cuido yo"),
    )

    /** Una frase por día: cambia cada mañana, no cada vez que miras. */
    fun line(m: PudoMood, day: Long): String = lines.getValue(m).let { it[Math.floorMod(day, it.size.toLong()).toInt()] }

    /** Cómo se ve Pudo al proponerte cada versión de la rutina. */
    fun of(a: Adaptation): PudoMood = when (a) {
        Adaptation.NORMAL -> PudoMood.READY; Adaptation.PLUS -> PudoMood.STRONG; Adaptation.EXPRESS -> PudoMood.WATCH
        Adaptation.SOFT, Adaptation.LIGHT -> PudoMood.CARE; Adaptation.REST -> PudoMood.REST
    }

    /** Pudo para cada una de las cinco caritas de ánimo, de agotado a a tope. */
    val faces = listOf(PudoMood.REST, PudoMood.MISS, PudoMood.WATCH, PudoMood.READY, PudoMood.PROUD)
}
