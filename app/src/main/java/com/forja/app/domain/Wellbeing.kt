package com.forja.app.domain

import com.forja.app.data.DayEntry
import com.forja.app.data.Personality
import com.forja.app.data.Profile

/** Cómo llegas hoy al entrenamiento, según el chequeo diario. */
enum class Readiness(val label: String, val advice: String) {
    GO("Listo para entrenar", "Haz tu rutina normal. ¡A forjar!"),
    EASY("Hoy, versión suave", "Haz una serie menos por ejercicio, usa las versiones más fáciles y no busques récords."),
    REST("Hoy toca recuperar", "Descanso activo: camina 20 minutos suave y estira. Tu racha no se rompe en un día de descanso planificado."),
    STOP("Para y consulta", "Con dolor agudo no entrenes esa zona. Si el dolor es fuerte, aparece con hinchazón o dura más de 48 horas, consulta a un profesional de salud."),
}

object WellbeingRules {
    fun readiness(d: DayEntry?): Readiness? {
        if (d == null || !d.checkinDone) return null
        if (d.pain) return Readiness.STOP
        var score = 0
        if (d.sleepHours in 0.1f..4.9f) score -= 2 else if (d.sleepHours < 6.5f) score -= 1
        score += when (d.energy) { 1 -> -2; 2 -> -1; 4, 5 -> 1; else -> 0 }
        score += when (d.soreness) { 5 -> -2; 4 -> -1; else -> 0 }
        score += when (d.stress) { 5 -> -1; 4 -> -1; else -> 0 }
        return when {
            score <= -3 -> Readiness.REST
            score <= -1 -> Readiness.EASY
            else -> Readiness.GO
        }
    }

    /** Recomendación de agua: unos 35 ml por kilo (aprox. vasos de 250 ml). */
    fun waterGoal(p: Profile): Int {
        val kg = p.weightKg ?: 70f
        return ((kg * 35f) / 250f).toInt().coerceIn(6, 14)
    }
}

/**
 * Coach. Hoy responde con reglas seguras; la IA (ChatGPT) reemplazará [LocalCoach]
 * implementando [CoachEngine], con la misma personalidad y los mismos límites.
 */
interface CoachEngine {
    suspend fun reply(message: String, personality: Personality, profile: Profile, streak: Int): String
    fun dailyTip(personality: Personality, profile: Profile, streak: Int, dayOfYear: Int): String
}

class LocalCoach : CoachEngine {

    override fun dailyTip(personality: Personality, profile: Profile, streak: Int, dayOfYear: Int): String {
        val name = profile.name.ifBlank { "campeón" }
        val tips = when (personality) {
            Personality.MOTIVATOR -> listOf(
                "¡Vas en $streak días, $name! Cada día cuenta, aunque sea poquito.",
                "Hoy no necesitas ser perfecto, solo aparecer. ¡Tú puedes!",
                "Un vaso de agua al despertar y ya empezaste ganando el día.",
                "Recuerda: el músculo se construye descansando. Duerme bien hoy.",
            )
            Personality.SERGEANT -> listOf(
                "Racha de $streak. No la regales hoy.",
                "Las excusas no queman calorías. Muévete.",
                "Técnica primero. Peso después. Sin discusión.",
                "Agua, proteína, sueño. Cumple las tres.",
            )
            Personality.ZEN -> listOf(
                "Paso a paso. $streak días de constancia ya son una forma de cuidarte.",
                "Respira profundo antes de empezar: cuerpo y mente juntos.",
                "Escucha a tu cuerpo: a veces avanzar es descansar.",
                "Come despacio, sin pantallas. Tu cuerpo te dirá cuándo basta.",
            )
            Personality.SCIENTIST -> listOf(
                "Dato: entrenar fuerza 2–3 veces por semana mejora la sensibilidad a la insulina y el ánimo.",
                "Dormir menos de 6 horas reduce la recuperación muscular y aumenta el hambre al día siguiente.",
                "Para crecer, el músculo necesita estímulo progresivo: sube reps o carga cuando se vuelva fácil.",
                "La hidratación afecta el rendimiento: perder 2% de agua corporal ya lo reduce.",
            )
        }
        return tips[dayOfYear % tips.size]
    }

    override suspend fun reply(message: String, personality: Personality, profile: Profile, streak: Int): String {
        val m = message.lowercase()
        fun has(vararg w: String) = w.any { it in m }
        val base = when {
            has("pecho", "desmay", "mare", "no puedo respirar", "palpita") ->
                "Eso puede ser serio. Detén el ejercicio ahora. Si el dolor en el pecho, el mareo o la falta de aire no pasan en pocos minutos, llama al 131 (SAMU) o ve a urgencias."
            has("duele", "dolor", "lesion", "lesión", "torc", "hinch") ->
                "Si hay dolor agudo, no entrenes esa zona hoy. Trabaja lo que no duela, aplica frío 15 minutos y, si sigue más de 48 horas, hay hinchazón o no puedes apoyar, consulta a un kinesiólogo o médico."
            has("cansad", "sueño", "dormí", "dormi", "agotad") ->
                "Haz el chequeo del día: si dormiste poco, hoy toca la versión suave o descanso activo. Recuperar también es entrenar."
            has("flojera", "ganas", "motiv", "no quiero") ->
                "Haz solo 10 minutos. Si después quieres parar, para. Casi siempre, empezar es lo más difícil."
            has("comida", "comer", "chatarra", "dieta", "hambre", "proteína", "proteina") ->
                "Base simple: medio plato de verduras, un cuarto de proteína (huevo, pollo, legumbres, pescado) y un cuarto de carbohidrato. Agua en vez de bebidas. Y marca tu día de comida sana."
            has("rutina", "ejercicio", "entren", "músculo", "musculo", "peso", "bajar") ->
                "En la pestaña Rutina puedes generar o evolucionar tu plan según tu objetivo. Cuando se conecte la IA, podré ajustarlo conversando contigo."
            else ->
                "Soy tu coach de entrenamiento: solo hablo de ejercicio, alimentación, descanso y tus rachas. Pronto tendré IA para conversar contigo de verdad."
        }
        val prefix = when (personality) {
            Personality.MOTIVATOR -> "¡Bien que me cuentas! "
            Personality.SERGEANT -> "Escucha. "
            Personality.ZEN -> "Tranquilo. "
            Personality.SCIENTIST -> "Veamos los datos. "
        }
        return prefix + base
    }
}
