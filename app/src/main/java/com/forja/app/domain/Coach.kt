package com.forja.app.domain

import com.forja.app.data.DayEntry
import com.forja.app.data.ExerciseLibrary
import com.forja.app.data.Personality
import com.forja.app.data.Profile
import com.forja.app.data.RoutinePlan
import com.forja.app.data.SetLog
import java.time.DayOfWeek
import java.time.format.TextStyle
import java.util.Locale

/** Foto de tus datos locales con la que responde el coach. Nunca sale del teléfono. */
data class CoachContext(
    val profile: Profile,
    val streak: Int,
    val plan: RoutinePlan? = null,
    val checkin: DayEntry? = null,
    val topic: CoachTopic? = null,
    val previousTopic: CoachTopic? = null,
    val todayTitle: String = "",
    val todayDetail: String = "",
    val sessions14: Int = 0,
    val sports14: Int = 0,
    val minutes14: Int = 0,
    val days14: Int = 0,
    val daysSinceLast: Int? = null,
    val sets: List<SetLog> = emptyList(),
    val injuries: List<Injury> = emptyList(),
    val insights: List<Insight> = emptyList(),
)

/**
 * Coach local: reglas propias sobre tus datos reales, sin internet.
 * Respaldo independiente del modelo opcional de Pudo.
 */
interface CoachEngine {
    fun reply(message: String, personality: Personality, c: CoachContext): String
    fun dailyTip(personality: Personality, profile: Profile, streak: Int, dayOfYear: Int): String
}

class LocalCoach : CoachEngine {
    private val es = Locale("es", "CL")

    override fun dailyTip(personality: Personality, profile: Profile, streak: Int, dayOfYear: Int): String {
        val tips = when (personality) {
            Personality.MOTIVATOR -> listOf("Cada día cuenta, aunque sea poquito.", "Hoy no necesitas hacerlo perfecto, solo aparecer.", "Descansar también es parte del progreso.")
            Personality.SERGEANT -> listOf("Técnica primero. Peso después.", "Agua, comida y sueño. Cumple las tres.", "Diez minutos bien hechos valen. Empieza por ahí.")
            Personality.ZEN -> listOf("Paso a paso. Tu ritmo está bien.", "Respira profundo antes de empezar.", "La constancia incluye días de descanso.")
            Personality.SCIENTIST -> listOf("Anota tus series: comparar datos es lo que muestra si avanzas.", "Un ejercicio que se vuelve fácil con buena técnica pide un poco más.", "Dormir bien es parte del entrenamiento: ahí te recuperas.")
        }
        return tips[Math.floorMod(dayOfYear, tips.size)]
    }

    override fun reply(message: String, personality: Personality, c: CoachContext): String {
        val risk = SafetyEngine.assessMessage(message)
        if (risk.level != SafetyLevel.NONE) return risk.message
        val m = message.lowercase()
        if (c.topic == null && listOf("cuando subo", "subo el peso", "subir el peso", "subir la carga", "subo la carga", "subir kilos", "mas carga").any { it in plain(message) } && exerciseIn(plain(message), c) == null)
            return load(message, c)
        val topic = c.topic ?: contextualTopic(message, c.previousTopic) ?: fallbackTopic(m)
        val body = when (topic) {
            CoachTopic.SAFETY_URGENT -> return "Detén la actividad ahora. Si te sientes mal, llama a emergencias (131 en Chile) o ve a urgencias."
            CoachTopic.SAFETY_REVIEW -> return "Si tienes dolor nuevo, mareo o una lesión, detén el ejercicio y consulta a un profesional de salud. Márcalo en Molestias y ajusto tu rutina mientras tanto."
            CoachTopic.RESTRICTIVE -> return "No te voy a recomendar dietas extremas ni compensar comida con ejercicio. Podemos trabajar hábitos que se puedan sostener, sin culpa. Si esto te preocupa, conversarlo con un profesional de salud ayuda mucho."
            CoachTopic.TODAY -> if (c.todayTitle.isBlank()) "Aún no tienes un plan para hoy. Puedes crearlo en Entrenar." else "Hoy: ${c.todayTitle}. ${c.todayDetail}".trimEnd('.') + "."
            CoachTopic.PROGRESS -> progress(c)
            CoachTopic.STREAK -> when {
                c.streak > 0 -> "Llevas ${days(c.streak)} de racha. Tus días de descanso no la rompen, y si un día no puedes, no pasa nada: se retoma."
                c.daysSinceLast != null -> "Tu racha parte de nuevo hoy. Lo que ya entrenaste no se pierde: sigue en tu progreso."
                else -> "Tu racha empieza con tu primer entrenamiento. Los días de descanso no la rompen."
            }
            CoachTopic.RECOVERY -> when (WellbeingRules.readiness(c.checkin)) {
                Readiness.STOP -> "Marcaste dolor en tu chequeo. No entrenes esa zona hoy; si es fuerte o no pasa, consulta a un profesional."
                Readiness.REST -> "Tu chequeo de hoy dice que toca recuperar. Una caminata suave basta, y no tienes que compensarlo después."
                Readiness.EASY -> "Tu chequeo de hoy sugiere bajar la exigencia. En Inicio puedes elegir la versión suave."
                Readiness.GO -> "Según tu chequeo estás bien para entrenar normal. Si durante la sesión te sientes pesado, haz una serie menos."
                null -> "Aún no haces el chequeo de hoy. Son 20 segundos en Inicio y con eso te digo si conviene entrenar normal, suave o descansar."
            }
            CoachTopic.SPORT -> c.profile.sportPlans.let { sp ->
                if (sp.isEmpty()) "El deporte también cuenta como entrenamiento. Si hoy juegas, deja las piernas pesadas para otro día o haz la versión express. Agrega tu deporte en Perfil, Mis datos, y armo la semana pensando en él."
                else "Tienes " + sp.joinToString(" y ") { "${it.sport.label.lowercase()} (${it.days.joinToString(", ") { d -> day(d) }})" } + ". Esos días el deporte es tu entrenamiento. En las últimas dos semanas registraste ${c.sports14}."
            }
            CoachTopic.ADAPTATION -> MoodRules.recommend(c.checkin?.mood ?: 0, c.checkin).let { r ->
                if ((c.checkin?.mood ?: 0) == 0) "Dime en Inicio cómo te sientes y te propongo una versión: completa, express, suave o descanso activo. Todas cuentan."
                else "Para cómo te sientes hoy, te propongo: ${r.label.lowercase()}. ${r.sub}"
            }
            CoachTopic.SOCIAL -> if ("grupo" in message.lowercase()) "En Amigos, Grupo, creas uno o entras con un código. El día cuenta si entrenan los suficientes, y hay un comodín por semana. El grupo ve tu nombre, tu foto, tu racha y qué días entrenaste. Nunca tu peso, tu salud, tu ánimo ni lo que comes."
                else "Tus amigos ven tu perfil, tu racha y los entrenamientos que terminas. En Amigos, Grupo, además cuidan una racha juntos. Nadie ve tu peso, tu salud ni tu ánimo."
            CoachTopic.WIDGETS -> "Puedes llevar tu racha, tu rutina, tu agua o tu ánimo a la pantalla de inicio del teléfono. Están en Perfil, Ajustes, Widgets."
            CoachTopic.ROUTINE -> c.plan?.let { p ->
                "Tu plan reparte ${p.days.count { it.sport == null }} días de rutina" + (p.days.count { it.sport != null }.takeIf { it > 0 }?.let { " y $it de deporte" } ?: "") + ". " +
                    p.summary.ifBlank { "Está armado con tus objetivos, tu nivel y tu equipamiento." } + " En Entrenar puedes cambiar ejercicios, series o crear una rutina nueva."
            } ?: "Aún no tienes rutina. En Entrenar la armo con tus objetivos, tus días y lo que tengas para entrenar."
            CoachTopic.TECHNIQUE -> exerciseIn(m, c)?.let { ex ->
                "${ex.name}:\n" + ex.steps.joinToString("\n") { "• $it" } + "\n\nCuidado: ${ex.safety}"
            } ?: "Dime el nombre del ejercicio, por ejemplo «cómo hago la sentadilla goblet», y te muestro los pasos."
            CoachTopic.SCHEDULE -> {
                val d = c.profile.activeDays.map { day(it) }
                (if (d.isEmpty()) "Aún no eliges tus días." else "Tus días activos son ${d.joinToString(", ")}.") + " Si hoy no puedes, en Inicio toca «Cambiar lo de hoy» y lo movemos. Para cambiar tus días fijos, entra a Perfil, Mis datos."
            }
            CoachTopic.RESTART -> c.daysSinceLast?.takeIf { it >= 5 }?.let {
                "Tu último registro fue hace $it días. Vuelve con la versión suave y un poco menos de peso; en una o dos sesiones retomas el ritmo. No hay nada que recuperar de golpe."
            } ?: "Faltar un día no borra lo que llevas: sigue con lo que toca hoy, sin hacer el doble para compensar.".takeIf { c.daysSinceLast != null } ?: "Para retomar, la primera sesión va corta y suave. Lo importante es terminarla con ganas de volver."
            CoachTopic.NUTRITION -> "Una base simple: medio plato de verduras, un cuarto de proteína (huevo, legumbres, pollo, pescado) y un cuarto de carbohidrato. Come lo suficiente: entrenar también gasta. Para algo específico, un nutricionista es la mejor ayuda."
            CoachTopic.MOTIVATION -> "Haz solo 10 minutos. Si después quieres parar, para. En Inicio tienes la versión express" + (if (c.days14 > 0) ", y en las últimas dos semanas ya te moviste ${days(c.days14)}: sabes hacerlo." else ".")
            CoachTopic.GREETING -> "¡Hola${c.profile.name.takeIf { it.isNotBlank() }?.let { ", $it" } ?: ""}! " + (c.insights.firstOrNull()?.text ?: "¿Qué quieres revisar hoy: tu rutina, tu progreso o cómo recuperarte?")
            CoachTopic.OUT_OF_SCOPE -> "Eso se me escapa: solo sé de tu entrenamiento, tu progreso, tu descanso y tus hábitos. Prueba con «¿cuánto peso uso?» o «¿cómo voy?»."
        }
        val withWeight = if (c.topic == null && asksWeight(m)) weightAnswer(m, c) ?: body else body
        return prefix(personality) + withWeight
    }

    private fun prefix(p: Personality) = when (p) {
        Personality.MOTIVATOR -> ""; Personality.SERGEANT -> "Al punto. "; Personality.ZEN -> "Con calma. "; Personality.SCIENTIST -> "Miremos tus datos. "
    }

    private fun progress(c: CoachContext): String {
        if (c.sessions14 == 0 && c.sets.isEmpty()) return "Aún no hay registros recientes. Con tu próxima sesión empiezo a comparar."
        val best = Stats.strength(c.sets).filter { it.improved }.maxByOrNull { it.lastDay }
        return "En las últimas dos semanas: ${c.sessions14} ${if (c.sessions14 == 1) "sesión" else "sesiones"}, ${days(c.days14)} y ${c.minutes14} minutos." +
            (best?.let { " En ${it.ex.name.lowercase()} pasaste de ${Stats.mark(it.ex, it.first)} a ${Stats.mark(it.ex, it.best)}." } ?: " Cuando repitas un ejercicio con sus pesos anotados, te muestro cuánto subiste.")
    }

    private fun asksWeight(m: String) = listOf("cuánto peso", "cuanto peso", "qué peso", "que peso", "cuántos kilos", "cuantos kilos", "subir peso", "subir el peso", "más peso").any { it in m }

    private fun day(d: Int) = DayOfWeek.of(d.coerceIn(1, 7)).getDisplayName(TextStyle.FULL, es)
    private fun days(n: Int) = if (n == 1) "1 día" else "$n días"

    companion object {
        /** Cuánto peso usar y cuándo subirlo, según tus series anotadas. Con una molestia activa nunca propone subir. */
        fun load(message: String, c: CoachContext): String {
            val m = plain(message); fun has(vararg w: String) = w.any { it in m }
            val up = has("subo", "subir", "subirle", "aument", "mas peso", "mas carga", "agrego", "liviano", "facil", "le pongo mas", "progres", "discos")
            if (up && (c.checkin?.pain == true || c.injuries.any { it.active })) return "Tienes una molestia marcada, así que por ahora no subas la carga. Mantén un peso cómodo o baja un poco, y cuando se te pase la cierras en Molestias."
            val e = exerciseIn(m, c); val answer = weightAnswer(m, c)
            return when {
                e != null && Stats.lastDay(c.sets, e.id).isNotEmpty() && answer != null -> answer
                has("liviano", "facil", "no me cuesta", "sin esfuerzo") -> "Si completas todas las series sin esfuerzo, sube un paso pequeño: 1 kg por mancuerna, o 2,5 kg en barra o máquina. Si pierdes la técnica, vuelve al peso anterior."
                has("pesado", "no puedo con", "no llegue", "no alcance", "me costo", "bajo el peso", "le bajo") -> "Baja un paso, 1 kg por mancuerna o 2,5 kg en barra o máquina, y completa las series con buena técnica. No es retroceder: así avanzas mejor."
                e == null && has("cuando", "subo", "subir", "aument", "progres") -> "Subes cuando completas todas tus series con las repeticiones marcadas en dos sesiones seguidas y sin molestias. Cuando eso pasa, te aviso en la misma sesión y te propongo el peso siguiente, que siempre es un paso pequeño. " +
                    (answer?.takeIf { it.startsWith("Puedes") } ?: "Si me dices el ejercicio, reviso tus series: por ejemplo, «¿cuánto peso uso en sentadilla goblet?».")
                else -> answer.orEmpty()
            }
        }

        private fun weightAnswer(m: String, c: CoachContext): String? {
            val ex = exerciseIn(m, c)
            if (ex == null) {
                val next = c.plan?.days.orEmpty().flatMap { it.main }.distinctBy { it.exerciseId }.mapNotNull { pe -> Progression.suggest(pe, c.sets, c.injuries, c.checkin)?.takeIf { it.weight != null } }
                return if (next.isEmpty()) "Elige un peso con el que termines la serie sintiendo que podrías hacer 2 o 3 más. Anótalo, y con dos sesiones te digo cuándo subir."
                else "Puedes probar un poco más en: " + next.take(3).joinToString("; ") { it.short } + "."
            }
            val pe = c.plan?.days.orEmpty().flatMap { it.main }.firstOrNull { it.exerciseId == ex.id }
            val s = pe?.let { Progression.suggest(it, c.sets, c.injuries, c.checkin) }
            if (s != null) return s.text
            val last = Stats.lastDay(c.sets, ex.id)
            return if (last.isEmpty()) "Aún no anotas pesos en ${ex.name.lowercase()}. Empieza con poco peso: deberías terminar sintiendo que podrías hacer 2 o 3 más."
            else "La última vez hiciste ${Stats.mark(ex, last.maxWith(Stats.order))} en ${ex.name.lowercase()}. Repite eso y, si completas todas las series cómodo, subimos."
        }

        private fun exerciseIn(m: String, c: CoachContext) = com.forja.app.domain.ai.ExerciseFinder.find(m, c.plan)

        fun plain(s: String) = java.text.Normalizer.normalize(s.lowercase(), java.text.Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")

        fun contextualTopic(message: String, previous: CoachTopic? = null): CoachTopic? {
            val m = plain(message).trim().trim('¿', '?', '.', '!', '¡')
            fun has(vararg w: String) = w.any { it in m }
            return when {
                m in setOf("y eso", "y como", "que mas", "y que mas", "cuentame mas", "explicame mas") -> previous
                has("que toca hoy", "que me toca", "rutina de hoy", "entrenamiento de hoy", "que hago hoy") -> CoachTopic.TODAY
                has("como voy", "mi progreso", "he avanzado", "estoy avanzando") -> CoachTopic.PROGRESS
                has("no pude", "hace tiempo", "retomar", "volver a entrenar", "deje de entrenar") -> CoachTopic.RESTART
                has("como hago", "como se hace", "tecnica") -> CoachTopic.TECHNIQUE
                has("widget") -> CoachTopic.WIDGETS
                has("amigos", "mi equipo", "mi grupo", "un grupo", "racha del grupo") -> CoachTopic.SOCIAL
                has("express", "version suave", "descanso activo", "adapt", "como me siento") -> CoachTopic.ADAPTATION
                has("mis deportes", "mi deporte", "dias de deporte") -> CoachTopic.SPORT
                has("cambiar dia", "cambiar el dia", "lo de hoy", "mover la rutina", "no puedo hoy") -> CoachTopic.SCHEDULE
                else -> null
            }
        }

        fun fallbackTopic(message: String): CoachTopic {
            val m = plain(message)
            fun has(vararg w: String) = w.any { it in m }
            return when {
                has("racha", "constancia", "asistencia") -> CoachTopic.STREAK
                has("que dia", "horario", "agenda", "organizar") -> CoachTopic.SCHEDULE
                has("descans", "cansad", "sueno", "dormi", "agotad", "fatiga", "recuper") -> CoachTopic.RECOVERY
                has("progres", "evoluc", "mejorando", "record", "sesiones", "cuantos minutos") -> CoachTopic.PROGRESS
                has("aliment", "comida", "comer", "nutri", "hambre", "proteina", "dieta", "chatarra") -> CoachTopic.NUTRITION
                has("motiv", "flojera", "ganas", "animo", "no quiero") -> CoachTopic.MOTIVATION
                has("rutina", "ejercicio", "entrena", "musculo", "fuerza", "cardio", "plan", "peso", "kilos") -> CoachTopic.ROUTINE
                m.trim(' ', '!', '¡', '.') in setOf("hola", "buenas", "buenos dias", "buenas tardes", "buenas noches") -> CoachTopic.GREETING
                else -> CoachTopic.OUT_OF_SCOPE
            }
        }
    }
}
