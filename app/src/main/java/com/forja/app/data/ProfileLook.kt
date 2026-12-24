package com.forja.app.data

import kotlinx.serialization.Serializable

/** Cómo se ve tu tarjeta de perfil. Queda en tu teléfono (y en tu respaldo); no cambia el color de la app. */
@Serializable
data class ProfileLook(
    val color: String = "#D2431B",
    val cover: String = "pulse",                              // pulse, hills, plates, plain
    val avatar: String = "",                                  // "" = tu foto o, si no hay, tu inicial
    val soft: Boolean = false,                                // cuadrado suave en vez de círculo
    val phrase: String = "",
    val stats: List<String> = listOf("streak", "sessions", "week"),
    val medals: List<String> = emptyList(),                   // vacío = los tres más recientes
) {
    /** Marca o desmarca, siempre entre 1 y [MAX]; al pasar del máximo sale el más antiguo. */
    fun toggleStat(id: String) = copy(stats = if (id in stats) (if (stats.size > 1) stats - id else stats) else (stats + id).takeLast(MAX))
    fun toggleMedal(id: String) = copy(medals = if (id in medals) medals - id else (medals + id).takeLast(MAX))

    companion object {
        const val MAX = 3
        val colors = listOf("#D2431B" to "Naranjo", "#A62458" to "Frambuesa", "#6B4AA8" to "Violeta", "#1F62A8" to "Azul", "#1F7552" to "Verde", "#34353D" to "Grafito")
        val covers = listOf("pulse" to "Latido", "hills" to "Cerros", "plates" to "Discos", "plain" to "Liso")
        val phrases = listOf("Un día a la vez.", "Vuelvo, siempre vuelvo.", "Hoy también cuenta.")
    }
}
