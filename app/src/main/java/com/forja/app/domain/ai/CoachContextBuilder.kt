package com.forja.app.domain.ai

import com.forja.app.data.*
import com.forja.app.domain.*

object CoachContextBuilder {
    fun normalize(message: String) = LocalCoach.plain(message)
        .replace(Regex("""[^a-z0-9 ]"""), " ").trim()
        .replace(Regex("""\b(pudo|po|porfa|oye|cachai)\b"""), "").trim()
        .replace(Regex("""\b(q|ke|k)\b"""), "que")
        .replace("toka", "toca").replace("entreno de oy", "entrenamiento de hoy")
        .replace("rutna", "rutina").replace("rutina d hoy", "rutina de hoy")
        .replace("raxa", "racha").replace("toy raja", "estoy cansado")
        .replace("sin pilas", "cansado").replace("progrezo", "progreso")
        .replace(Regex("""\b(wena|wenas|holi|ola)\b"""), "hola").replace(Regex("""\s+"""), " ")

    fun contextualMessage(message: String, history: List<String>): String {
        val m = normalize(message)
        if (m !in setOf("y ayer", "ayer", "y hoy", "y anteayer")) return m
        val last = history.asReversed().filter { it.startsWith("Tú: ") }
            .map { normalize(it.removePrefix("Tú: ")) }
            .firstOrNull { it !in setOf("y ayer", "ayer", "y hoy", "y anteayer") } ?: return m
        val subject = when {
            "dormi" in last || "sueno" in last -> "sueno"
            "agua" in last || "vasos" in last -> "agua"
            "sesiones" in last || "minutos" in last || "como voy" in last -> "minutos"
            else -> return m
        }
        return "$subject $m"
    }

    fun daily(m: String, s: Snapshot): String? {
        val whenAsked = when {
            "anteayer" in m -> "anteayer"
            "ayer" in m -> "ayer"
            else -> "hoy"
        }
        val date = s.today.toEpochDay() - when (whenAsked) { "ayer" -> 1L; "anteayer" -> 2L; else -> 0L }
        val day = if (whenAsked == "hoy") s.entry else s.days.firstOrNull { it.epochDay == date }
        return when {
            Regex("""\b(agua|vasos)\b""").containsMatchIn(m) -> day?.waterGlasses?.takeIf { it > 0 }?.let {
                "En el registro de $whenAsked veo $it " + if (it == 1) "vaso de agua." else "vasos de agua."
            } ?: "No veo agua registrada para $whenAsked."
            "dormi" in m || "sueno" in m -> {
                val hours = day?.takeIf { it.checkinDone }?.sleepHours?.takeIf { it.isFinite() && it > 0 }
                val sleep = s.health.firstOrNull { it.epochDay == date && s.healthPrefs.on && HealthPart.SLEEP in s.healthPrefs.parts }?.sleepMin
                when {
                    hours != null -> "En el chequeo de $whenAsked anotaste ${hours.toString().removeSuffix(".0").replace('.', ',')} horas de sueño."
                    sleep != null && sleep > 0 -> "Tu reloj registró $sleep minutos de sueño para $whenAsked."
                    else -> "Me falta el dato de sueño de $whenAsked."
                }
            }
            ("minutos" in m || "sesiones" in m) && (whenAsked != "hoy" || "hoy" in m) -> {
                val sessions = s.sessions.filter { it.epochDay == date }
                if (sessions.isEmpty()) "No veo sesiones registradas para $whenAsked."
                else "En el registro de $whenAsked veo ${sessions.sumOf { it.minutes }} minutos de entrenamiento."
            }
            else -> null
        }
    }

    fun topic(m: String, previous: CoachTopic?): CoachTopic? = LocalCoach.contextualTopic(m, previous)
        ?: LocalCoach.fallbackTopic(m).takeUnless { it == CoachTopic.OUT_OF_SCOPE }

    fun wantsSwap(m: String) = listOf("cambia un ejercicio", "cambiar un ejercicio", "reemplaza", "sustituye", "otra variante", "cambia la ", "cambia el ").any { it in m } &&
        !listOf("el dia", "la hora", "la rutina", "la carga", "el peso de").any { it in m }

    fun wantsChange(m: String) = !Regex("""\b(no|nunca|evita)\b""").containsMatchIn(m) && (wantsSwap(m) || listOf("menos series", "una serie menos", "acorta mi rutina", "acorta la rutina", "reducir series",
        "quita una serie", "bajar series", "aliviana mi rutina", "rutina mas corta").any { it in m })

    fun fact(topic: CoachTopic?, m: String, c: CoachContext, s: Snapshot, basic: String): String? {
        daily(m, s)?.let { return it }
        if (topic != CoachTopic.TECHNIQUE && listOf("peso", "kilos", "carga", "kg").any { it in m }) return ProgressionEngine.history(m, c)
        return when (topic) {
            CoachTopic.GREETING -> "Soy Pudo, el pudú que te acompaña en Forja. ¿Cómo te sientes hoy?"
            CoachTopic.PROGRESS -> if (c.sessions14 == 0) "No veo sesiones recientes para comparar."
                else "En las últimas dos semanas registraste ${c.sessions14} " +
                    (if (c.sessions14 == 1) "sesión" else "sesiones") + " y ${c.minutes14} minutos."
            CoachTopic.STREAK -> if (c.streak == 0) "No tienes una racha activa." else "Tu racha lleva ${c.streak} " + if (c.streak == 1) "día." else "días."
            CoachTopic.RECOVERY -> if (c.checkin?.checkinDone != true) "Me falta tu chequeo de hoy. ¿Cómo andas de energía?"
            else basic
            CoachTopic.ROUTINE -> c.plan?.let { "Tu rutina tiene ${it.days.size} días. Si quieres, puedo proponerte menos series." }
                ?: "Aún no veo una rutina activa. Puedes crearla en Entrenar."
            CoachTopic.TODAY -> s.todayRoutine?.let { day ->
                val names = day.main.mapNotNull { ExerciseLibrary.get(it.exerciseId)?.name }
                if (names.isEmpty()) null else "Hoy tienes ${names.joinToString(", ")}."
            } ?: basic
            CoachTopic.MOTIVATION -> "A veces cuesta partir. ¿Qué te frena hoy, el tiempo o las ganas?"
            CoachTopic.RESTART -> "Podemos volver de a poco. ¿Quieres que revisemos tu rutina?"
            CoachTopic.SOCIAL, CoachTopic.WIDGETS, CoachTopic.NUTRITION, CoachTopic.ADAPTATION,
            CoachTopic.SCHEDULE, CoachTopic.SPORT, CoachTopic.TECHNIQUE -> basic.takeUnless { it.any(Char::isDigit) }
            else -> null
        }
    }
}

object ProgressionEngine {
    fun history(m: String, c: CoachContext): String {
        val ex = c.plan?.days.orEmpty().flatMap { it.main }.mapNotNull { ExerciseLibrary.get(it.exerciseId) }
            .filter { LocalCoach.plain(it.name) in m }.maxByOrNull { it.name.length }
            ?: return "¿De qué ejercicio de tu rutina hablamos? Dime su nombre para revisar tus series."
        val last = c.sets.filter { it.exerciseId == ex.id && it.weight > 0 && it.weight.isFinite() }
            .maxByOrNull { it.createdAt } ?: return "No veo un peso registrado para ${ex.name}."
        return "En tu última serie con peso de ${ex.name} registraste ${last.weight} kg. No voy a cambiar la carga."
    }
}
