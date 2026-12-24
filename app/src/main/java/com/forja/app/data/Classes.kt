package com.forja.app.data

import kotlinx.serialization.Serializable
import java.time.LocalDate

/** Qué trabaja sobre todo una clase: sirve para ajustar la rutina del mismo día. */
enum class ClassWork(val drops: String) {
    STRENGTH("los ejercicios de fuerza repetidos"),
    CARDIO("el cardio"),
    LEGS("los ejercicios de piernas"),
    MOBILITY("los estiramientos finales"),
}

data class GymClass(
    val name: String, val group: String, val focus: String, val intensity: String,
    val minutes: Int, val work: ClassWork, val about: String, val impact: Boolean = false,
)

object GymClasses {
    val groups = listOf("Fuerza", "Cardio", "Combate", "Cuerpo y mente", "Mixtas", "Agua")

    val all: List<GymClass> = listOf(
        GymClass("Body Pump", "Fuerza", "Cuerpo completo con barra", "Alta", 55, ClassWork.STRENGTH, "Fuerza con barra y muchas repeticiones. Trabaja piernas, pecho, espalda y brazos en una sola clase."),
        GymClass("TRX", "Fuerza", "Suspensión, core y espalda", "Media", 45, ClassWork.STRENGTH, "Fuerza con tu propio peso colgado de cintas. Mucho trabajo de core y espalda."),
        GymClass("Funcional", "Fuerza", "Movimientos de cuerpo completo", "Alta", 50, ClassWork.STRENGTH, "Empujar, tirar, cargar y agacharse con distintos implementos.", impact = true),
        GymClass("CrossFit", "Fuerza", "Fuerza, técnica y resistencia", "Muy alta", 60, ClassWork.STRENGTH, "Levantamientos y circuitos por tiempo. Exige buena técnica.", impact = true),
        GymClass("Calistenia", "Fuerza", "Fuerza con tu propio peso", "Alta", 60, ClassWork.STRENGTH, "Dominadas, fondos, flexiones y sus progresiones."),
        GymClass("GAP", "Fuerza", "Glúteos, abdomen y piernas", "Media", 45, ClassWork.LEGS, "Trabajo localizado de glúteos, abdomen y piernas."),
        GymClass("Kettlebell", "Fuerza", "Pesas rusas", "Alta", 45, ClassWork.STRENGTH, "Balanceos y levantamientos con pesa rusa. Mucha cadera y core."),
        GymClass("Fit Woman", "Fuerza", "Tonificación, cuerpo completo", "Media", 50, ClassWork.STRENGTH, "Clase de tonificación general."),
        GymClass("Zumba", "Cardio", "Baile, cardio", "Media", 50, ClassWork.CARDIO, "Cardio bailando. Ideal para sumar minutos activos sin cargar los músculos."),
        GymClass("HIIT", "Cardio", "Intervalos, corazón y piernas", "Muy alta", 40, ClassWork.CARDIO, "Esfuerzos cortos y fuertes con pausas breves. Sube mucho las pulsaciones.", impact = true),
        GymClass("Spinning", "Cardio", "Bicicleta, piernas y corazón", "Alta", 45, ClassWork.LEGS, "Bicicleta con música y cambios de resistencia. Cansa bastante las piernas."),
        GymClass("Indoor Cycling", "Cardio", "Bicicleta, piernas y corazón", "Alta", 45, ClassWork.LEGS, "Bicicleta con música y cambios de resistencia. Cansa bastante las piernas."),
        GymClass("Intensity", "Cardio", "Spinning con circuitos intensos", "Muy alta", 50, ClassWork.LEGS, "Bicicleta mezclada con circuitos intensos. Exige mucho a las piernas y al corazón.", impact = true),
        GymClass("Step", "Cardio", "Coreografía con escalón", "Media", 50, ClassWork.LEGS, "Subir y bajar un escalón con ritmo. Piernas y coordinación.", impact = true),
        GymClass("Aeróbica", "Cardio", "Coreografía, cardio", "Media", 50, ClassWork.CARDIO, "Cardio con pasos coreografiados.", impact = true),
        GymClass("Tabata", "Cardio", "20 segundos fuerte, 10 de pausa", "Muy alta", 30, ClassWork.CARDIO, "Intervalos muy cortos e intensos.", impact = true),
        GymClass("Kangoo Jumps", "Cardio", "Saltos con botas de rebote", "Alta", 45, ClassWork.LEGS, "Cardio con botas que amortiguan el impacto.", impact = true),
        GymClass("Baile entretenido", "Cardio", "Baile, cardio", "Media", 50, ClassWork.CARDIO, "Baile para moverse y pasarlo bien."),
        GymClass("Body Combat", "Combate", "Golpes al aire, cardio", "Alta", 55, ClassWork.CARDIO, "Movimientos de artes marciales sin contacto.", impact = true),
        GymClass("Kick boxing", "Combate", "Puños y patadas", "Alta", 60, ClassWork.CARDIO, "Técnica de golpes, saco y resistencia.", impact = true),
        GymClass("Boxeo", "Combate", "Puños, hombros y resistencia", "Alta", 60, ClassWork.CARDIO, "Técnica de puños, saco y trabajo de pies.", impact = true),
        GymClass("Artes marciales", "Combate", "Técnica y cuerpo completo", "Alta", 60, ClassWork.CARDIO, "Clase técnica de tu disciplina.", impact = true),
        GymClass("Yoga", "Cuerpo y mente", "Movilidad, equilibrio y respiración", "Suave", 60, ClassWork.MOBILITY, "Posturas, equilibrio y respiración."),
        GymClass("Flowback", "Cuerpo y mente", "Yoga: movilidad y equilibrio", "Suave", 50, ClassWork.MOBILITY, "Clase de yoga. Trabaja movilidad, equilibrio y respiración, y ayuda a soltar la espalda."),
        GymClass("Pilates", "Cuerpo y mente", "Core y control", "Media", 50, ClassWork.MOBILITY, "Control del core, postura y movilidad."),
        GymClass("Stretching", "Cuerpo y mente", "Estiramientos", "Suave", 45, ClassWork.MOBILITY, "Estiramientos guiados para recuperar."),
        GymClass("Body Balance", "Cuerpo y mente", "Yoga, taichí y pilates", "Suave", 55, ClassWork.MOBILITY, "Mezcla de yoga, taichí y pilates."),
        GymClass("Barre", "Cuerpo y mente", "Postura, glúteos y piernas", "Media", 50, ClassWork.LEGS, "Movimientos cortos inspirados en la barra de ballet."),
        GymClass("Movilidad", "Cuerpo y mente", "Articulaciones sueltas", "Suave", 40, ClassWork.MOBILITY, "Trabajo articular para moverte mejor."),
        GymClass("M-Modality", "Mixtas", "Multimodal: fuerza y cardio", "Alta", 50, ClassWork.STRENGTH, "Circuito que mezcla fuerza, cardio y movimientos funcionales.", impact = true),
        GymClass("Circuito", "Mixtas", "Estaciones de fuerza y cardio", "Alta", 45, ClassWork.STRENGTH, "Rotas por estaciones de fuerza y cardio.", impact = true),
        GymClass("Bootcamp", "Mixtas", "Entrenamiento tipo militar", "Muy alta", 50, ClassWork.STRENGTH, "Fuerza y carrera en grupo, con mucha intensidad.", impact = true),
        GymClass("Aquagym", "Agua", "Cardio sin impacto", "Suave", 45, ClassWork.CARDIO, "Ejercicio en el agua, muy amable con las articulaciones."),
        GymClass("Natación guiada", "Agua", "Cuerpo completo sin impacto", "Media", 50, ClassWork.CARDIO, "Técnica y resistencia en piscina."),
    )

    /** La clase del catálogo; si escribiste un nombre propio, una genérica. */
    fun get(name: String): GymClass = all.firstOrNull { it.name.equals(name, ignoreCase = true) }
        ?: GymClass(name, "Mixtas", "Clase de tu gimnasio", "Media", 50, ClassWork.CARDIO, "Clase que agregaste tú.")
}

@Serializable
enum class ClassMode(val label: String) { REPLACE("Cambia la rutina"), ADJUST("Rutina ajustada"), BOTH("Rutina completa") }

/** Una clase agregada a tu semana. */
@Serializable
data class ClassPlan(
    val id: String,
    val name: String,
    val weekday: Int,             // 1..7
    val time: String,             // HH:mm
    val mode: ClassMode = ClassMode.ADJUST,
    val weekly: Boolean = true,
    val date: Long? = null,       // si no es semanal, el día exacto
    val skips: List<Long> = emptyList(),
) {
    val minuteOfDay: Int get() = time.split(":").let { (it.getOrNull(0)?.toIntOrNull() ?: 0) * 60 + (it.getOrNull(1)?.toIntOrNull() ?: 0) }
    fun on(d: LocalDate): Boolean = d.toEpochDay() !in skips && if (weekly) d.dayOfWeek.value == weekday else date == d.toEpochDay()
}

@Serializable
data class ScheduledClass(val weekday: Int, val time: String, val name: String)

@Serializable
data class GymSchedule(val name: String = "", val classes: List<ScheduledClass> = emptyList()) {
    fun on(weekday: Int) = classes.filter { it.weekday == weekday }.sortedBy { it.time }

    companion object {
        /** Horario de Pianura Center (diciembre de 2026). Se puede editar en la app. */
        val pianura: GymSchedule = run {
            val rows = listOf(
                "08:15" to listOf("Body Pump", "HIIT", "HIIT", "HIIT", "Intensity", "", ""),
                "09:00" to listOf("Zumba", "M-Modality/Zumba", "Zumba", "M-Modality/Zumba", "Zumba", "GAP", ""),
                "10:00" to listOf("TRX", "Flowback", "Body Pump", "Flowback", "TRX", "Zumba", "Fit Woman"),
                "11:00" to listOf("", "", "", "", "", "Body Pump", ""),
                "12:00" to listOf("", "", "", "", "", "Spinning", ""),
                "19:00" to listOf("M-Modality/HIIT", "Body Pump", "M-Modality/GAP", "Body Pump", "M-Modality/Flowback", "", ""),
                "20:00" to listOf("Indoor Cycling", "Zumba", "Intensity", "Zumba", "Intensity", "", ""),
            )
            GymSchedule("Pianura Center", rows.flatMap { (t, cols) ->
                cols.flatMapIndexed { i, c -> c.split("/").filter { it.isNotBlank() }.map { ScheduledClass(i + 1, t, it) } }
            })
        }
    }
}

/** Cómo te habla Forja en las notificaciones y cuándo. */
@Serializable
data class AlertPrefs(
    val tone: Int = 0,                       // 0 animoso · 1 bromista · 2 exigente · 3 tranquilo
    val off: Set<String> = emptySet(),
    val morning: String = "07:30",
    val evening: String = "20:00",
    val food: String = "21:30",
)
