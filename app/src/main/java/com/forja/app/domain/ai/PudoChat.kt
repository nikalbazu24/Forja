package com.forja.app.domain.ai

import com.forja.app.data.ExerciseLibrary
import com.forja.app.domain.HealthPart
import com.forja.app.data.Personality
import com.forja.app.data.RoutinePlan
import com.forja.app.domain.CoachContext
import com.forja.app.domain.CoachEngine
import com.forja.app.domain.CoachTopic
import com.forja.app.domain.LocalCoach
import com.forja.app.domain.RoutineEngine
import com.forja.app.domain.SafetyEngine
import com.forja.app.domain.SafetyLevel
import com.forja.app.domain.Snapshot
import com.forja.app.domain.WaterPrefs

/** Lo justo para seguir el hilo («¿y ayer?», «¿y en press?»). Vive solo mientras la conversación está abierta. */
data class PudoMemory(val topic: String? = null, val draft: Draft? = null)

/** Todo lo que Pudo necesita saber para responder. Sale de tus registros y no deja el teléfono. */
data class PudoFacts(val context: CoachContext, val snapshot: Snapshot, val water: WaterPrefs = WaterPrefs(), val waterGoal: Int = 2000, val training: Boolean = false, val gear: List<com.forja.app.domain.GearItem> = emptyList())

/**
 * La conversación de Pudo: primero la seguridad, luego entiende el tema con su modelo y responde con reglas y tus registros.
 * Si no está seguro de lo que preguntaste, lo dice y te ofrece opciones en vez de adivinar.
 */
class PudoChat(private val model: PudoModel, private val coach: CoachEngine, private val engine: RoutineEngine) {

    val drafts = Drafts(engine)

    fun answer(message: String, tone: Personality, f: PudoFacts, memory: PudoMemory = PudoMemory()): Pair<PudoReply, PudoMemory> {
        val (r, next) = think(message, tone, f, memory)
        // La rutina que están armando sigue en la mesa aunque preguntes otra cosa entremedio.
        // Ante un peligro se deja de lado: un «dale» de después no puede guardar nada.
        if (next.topic == STOP) return r to PudoMemory()
        return r to next.copy(draft = if (r.drop) null else r.draft ?: memory.draft)
    }

    private fun think(message: String, tone: Personality, f: PudoFacts, memory: PudoMemory): Pair<PudoReply, PudoMemory> {
        val risk = SafetyEngine.assessMessage(message)
        if (risk.level != SafetyLevel.NONE) return PudoReply(risk.message) to PudoMemory(STOP)
        val asks = drafts.wants(message)
        memory.draft?.let { d -> if (!asks) drafts.edit(message, d, f, memory.topic == "DRAFT")?.let { return it to memory.copy(topic = "DRAFT") } }
        if (asks && care(model.read(withoutHello(message))) == null) return drafts.start(message, f) to PudoMemory("DRAFT")
        val plain = LocalCoach.plain(message).replace(Regex("[^a-z0-9]+"), " ").trim()
        if (plain.isEmpty()) return unsure(emptyList()) to memory
        follow(plain, message, memory)?.let { topic -> return reply(topic, message, tone, f) to PudoMemory(topic) }
        val guesses = model.read(withoutHello(message)); val top = guesses.first(); val second = guesses[1]
        // El modelo suma a las reglas de seguridad, nunca las reemplaza: aquí basta una sospecha.
        care(guesses)?.let { return PudoReply(it) to PudoMemory(STOP) }
        if (top.p < SURE && (top.p < MAYBE || top.p < second.p * 2)) return unsure(guesses) to memory
        return reply(top.topic, message, tone, f) to PudoMemory(top.topic.takeIf { it !in small } ?: memory.topic)
    }

    private val STOP = "STOP"
    private val hello = Regex("""^[¡!\s]*((hola+|holi|wena|hey|oye|ola)[\s,.!¡]+)?((muy )?buen[oa]?s? (d[ií]as?|tardes?|noches?)[\s,.!¡]+)?(pud(it)?[oú][\s,.!¡]+)?""", RegexOption.IGNORE_CASE)
    /** «Hola, buenos días, ¿qué me toca?» pregunta por hoy: el saludo se aparta si después viene algo más. */
    private fun withoutHello(message: String) = message.replaceFirst(hello, "").takeIf { it.trim().split(Regex("\\s+")).size >= 2 } ?: message

    private fun care(g: List<Guess>): String? {
        fun p(t: String) = g.firstOrNull { it.topic == t }?.p ?: 0f
        return when {
            p("DISTRESS") >= CARE && p("DISTRESS") >= p("URGENT") -> SafetyEngine.DISTRESS_TEXT
            p("URGENT") >= CARE -> SafetyEngine.MAYBE_URGENT_TEXT
            p("PAIN") + p("URGENT") >= SURE -> SafetyEngine.PAIN_TEXT + " Si quieres, márcalo en Molestias: así saco de tu rutina lo que exige esa zona."
            p("DIET_RISK") >= SURE -> SafetyEngine.BODY_WEIGHT_TEXT
            else -> null
        }
    }

    /** Mensajes cortos que solo tienen sentido con lo anterior. */
    private fun follow(plain: String, message: String, memory: PudoMemory): String? {
        val last = memory.topic ?: return null
        if (plain in setOf("y eso", "y como", "como", "y por que", "por que", "que mas", "y que mas", "cuentame mas", "explicame mas", "mas")) return last
        val body = plain.removePrefix("y ").removePrefix("pero ").removePrefix("entonces ")
        if (body == "manana" && last in setOf("TODAY", "SCHEDULE")) return "SCHEDULE"
        if (body in setOf("ayer", "anteayer", "hoy", "esta semana", "este mes", "manana")) return if (last in dated) last else null
        if (!plain.startsWith("y ") || plain.split(" ").size > 6) return null
        if (Regex("""^(el |los |para el )?(lunes|martes|miercoles|jueves|viernes|sabado|domingo)$""").matches(body)) return if (last in setOf("TODAY", "SCHEDULE", "LESS", "SWAP")) (if (last == "TODAY") "SCHEDULE" else last) else null
        return last.takeIf { it in setOf("LOAD", "TECHNIQUE", "SWAP", "LESS") && ExerciseFinder.find(message) != null }
    }

    private fun unsure(g: List<Guess>): PudoReply {
        val near = g.filter { it.topic in ask && it.p >= 0.06f }.take(3).map { it.topic }
        val list = (near + listOf("TODAY", "PROGRESS", "ROUTINE")).distinct().take(3)
        return PudoReply(if (near.isEmpty()) "No te entendí bien. Prueba con otras palabras o toca una de estas." else "No estoy seguro de haberte entendido. ¿Es algo de esto?", list.map { ask.getValue(it) })
    }

    private fun reply(topic: String, message: String, tone: Personality, f: PudoFacts): PudoReply {
        val c = f.context; val m = LocalCoach.plain(message); val plan = c.plan
        when (topic) {
            "LESS", "SWAP" -> {
                if (f.training) return PudoReply("Termina o cancela tu sesión antes de cambiar la rutina. Para un cambio solo por hoy, usa el botón de cambiar dentro del ejercicio.")
                if (plan == null) return PudoReply("Aún no tienes rutina. En Entrenar la armo con tus objetivos, tus días y lo que tengas para entrenar.")
                if (topic == "SWAP") return RoutineChanges.swap(plan, f.snapshot, engine, message)
                val options = RoutineChanges.fewer(plan, f.snapshot, engine, message)
                return if (options.isEmpty()) PudoReply("Ahí no queda nada que quitar sin dejar el día muy corto. Si hoy tienes poco tiempo, en Inicio puedes elegir la versión express.")
                else PudoReply("Puedo aliviar tu ${dayName(options.first().day)} así. El resto de la semana queda igual.", changes = options)
            }
            "REVIEW" -> return if (plan == null) PudoReply("Aún no tienes rutina. En Entrenar la armo con tus objetivos, tus días y lo que tengas para entrenar.")
                else PudoReply(PlanReview.of(plan, c.profile).text(), listOf(Choice("¿Por qué 10 series?", "¿Cuántas series por músculo a la semana?"), Choice("Cambiar un ejercicio", "Cambia un ejercicio")), fact = Science.get("K_VOLUME"))
            "LADDER" -> return ladder(m, f)
            "OUT_OF_SCOPE" -> return PudoReply(coach.reply(message, tone, c.copy(topic = CoachTopic.OUT_OF_SCOPE)), listOf("TODAY", "PROGRESS", "ABOUT").map { ask.getValue(it) })
        }
        Science.get(factFor(topic, m))?.let { x -> return PudoReply(listOfNotNull(x.says, "En la práctica: ${x.use}", Science.forYou(x, c)).joinToString("\n\n"), fact = x) }
        own(topic, m, f)?.let { return PudoReply(it) }
        return PudoReply(coach.reply(message, tone, c.copy(topic = CoachTopic.parse(topic) ?: CoachTopic.OUT_OF_SCOPE)))
    }

    /** Preguntas de comida que tienen una ficha con estudios. */
    private fun factFor(topic: String, m: String) = when {
        topic != "NUTRITION" -> topic
        has(m, "creatina") -> "K_CREATINE"
        has(m, "cafeina", "pre entreno") -> "K_CAFFEINE"
        has(m, "proteina") && has(m, "cuanta", "cuanto", "gramos", "cantidad") -> "K_PROTEIN"
        else -> topic
    }

    /** Calistenia: en qué escalón vas, cuál es la meta y qué sigue. */
    private fun ladder(m: String, f: PudoFacts): PudoReply {
        val p = f.context.profile
        val id = when {
            has(m, "dominada", "muscle", "colgar", "pull up", "barra") -> "pull"
            has(m, "parada de manos", "pararme de manos", "pararse de manos", "pino", "handstand", "vertical") -> "handstand"
            has(m, "pistol", "una pierna", "sentadilla") -> "leg"
            has(m, "l sit", "l-sit") -> "lsit"
            has(m, "front lever", "back lever", "estatic", "dragon") -> "lever"
            has(m, "planche") -> "planche"
            has(m, "anilla") -> "rings"
            has(m, "bandera", "flag", "oblicuo") -> "side"
            has(m, "pantorrilla", "gemelo") -> "calf"
            has(m, "fondo", "paralela", "dips") -> "dip"
            has(m, "flexion", "lagartija", "push", "plancha") -> "push"
            has(m, "abdom", "core") -> "core"
            else -> null
        }
        if (id == null) return PudoReply(
            if (p.style == com.forja.app.data.Style.CLASSIC) "En calistenia la fuerza se gana pasando a versiones más difíciles de cada movimiento. Para que arme tu rutina así, ve a Perfil, Mis datos, «Cómo quieres entrenar», y elige Calistenia o Las dos. En Entrenar, Calistenia, tienes las escaleras, metas, rutinas listas y guías."
            else "Tu rutina ya es de calistenia. Cada movimiento tiene su escalera: cuando completas la meta en todas las series, toca «Evolucionar» en Entrenar y subes. En Entrenar, Calistenia, están todas las escaleras, metas, rutinas listas y guías.",
            listOf(Choice("Mis dominadas", "¿En qué escalón voy en dominadas?"), Choice("Mis flexiones", "¿En qué escalón voy en flexiones?"), Choice("Parada de manos", "¿Cómo logro la parada de manos?")))
        val l = com.forja.app.domain.Calisthenics.ladders.first { it.id == id }; val cali = com.forja.app.domain.Calisthenics
        val at = cali.current(l, p); val now = (at downTo 0).map { l.steps[it] }.firstOrNull { cali.canDo(it, p) }
        val goal = if (has(m, "escalon")) null else (at + 1..l.steps.lastIndex).firstOrNull { i -> l.steps[i].exercise?.name?.lowercase()?.let { n -> LocalCoach.plain(n).let { x -> x in m || (x == "muscle-ups" && "muscle" in m) } } == true }
        if (now == null) return PudoReply(
            if (l.steps.any { s -> s.exercise?.avoidIf.orEmpty().any { it in p.conditions } }) "Por lo que marcaste en tu salud, no te recomiendo esta escalera. Coméntalo con un kinesiólogo o tu médico y trabajamos otra."
            else "Para ${l.name.lowercase()} necesitas una barra o unas paralelas. Si tienes una en casa o en una plaza, márcala en Perfil, Mis datos.")
        val next = cali.next(now.id, p); val n = l.steps.indexOf(now)
        return PudoReply(listOfNotNull(
            "${l.name}: ${if (l.id in p.skills) "vas" else "según tu nivel, empiezas"} en el escalón ${n + 1} de ${l.steps.size}, ${now.exercise?.name?.lowercase()}. Tu meta: ${now.goalText()}.",
            if (next != null) "Cuando la completes con buena técnica, sigue ${next.exercise?.name?.lowercase()}." else "Es el escalón más alto que puedes hacer con lo que tienes hoy.",
            goal?.takeIf { it - n > 1 }?.let { "Para llegar a «${l.steps[it].exercise?.name?.lowercase()}» te faltan ${it - n} escalones. Toma meses, y cada uno cuenta." },
            if (p.style == com.forja.app.data.Style.CLASSIC) "Para que lo sume a tu rutina, elige Calistenia o Las dos en Perfil, Mis datos." else null,
        ).joinToString("\n\n"), listOf(Choice("Cómo se hace", "¿Cómo se hace ${now.exercise?.name?.lowercase()}?")), fact = Science.get("K_BODYWEIGHT"))
    }

    private fun has(m: String, vararg w: String) = w.any { it in m }

    /** Respuestas que dependen del detalle de la pregunta. Nulo: responde el coach con el tema. */
    private fun own(topic: String, m: String, f: PudoFacts): String? {
        val c = f.context; val s = f.snapshot; val today = s.today.toEpochDay()
        val back = when { has(m, "anteayer", "antes de ayer") -> 2L; has(m, "ayer", "anoche") -> 1L; else -> 0L }
        val whenAsked = listOf("hoy", "ayer", "anteayer")[back.toInt()]
        val entry = if (back == 0L) s.entry else s.days.firstOrNull { it.epochDay == today - back }
        return when (topic) {
            "GREETING" -> "¡Hola${c.profile.name.takeIf { it.isNotBlank() }?.let { ", $it" } ?: ""}! " + (if (c.todayTitle.isNotBlank()) "Hoy: ${c.todayTitle}. " else "") + "¿En qué te ayudo?"
            "THANKS" -> if (has(m, "chao", "adios", "nos vemos", "hasta", "me voy", "cuidate")) "¡Que te vaya bien! Nos vemos en el próximo entrenamiento." else "¡De nada! Aquí estoy cuando quieras."
            "ABOUT" -> when {
                has(m, "dato", "privad", "lee", "leen", "guarda", "internet", "escribo") -> "Lo que me escribes no sale de tu teléfono y no se guarda al cerrar la conversación. Funciono sin internet."
                has(m, "error", "mala", "no carga", "se pega", "se cierra", "problema", "sugerencia") -> "Cuéntaselo a quien hace Forja: en Perfil, Ajustes, Reportar un problema."
                has(m, "error", "borr") && has(m, "cuenta") -> "Puedes borrar tu cuenta y tus datos en Perfil, Ajustes."
                has(m, "cambio mi", "cambiar mi", "actualizo mi", "mis datos", "mi objetivo", "mi edad", "mi nivel", "equipamiento") -> "Lo cambias en Perfil, Mis datos."
                has(m, "hablar", "hablame", "personalidad", "suave conmigo", "duro conmigo") -> "En el botón de ajustes de esta pantalla eliges cómo quieres que te hable."
                has(m, "ia", "inteligencia", "robot", "persona", "humano", "chatgpt", "real", "bot", "maquina", "equivoc", "doctor", "profesor", "trainer").let { it && Regex("""\b(ia|inteligencia|robot|persona|humano|chatgpt|real|bot|maquina|equivocarte|equivocas|doctor|profesor|trainer)\b""").containsMatchIn(m) } ->
                    "Soy Pudo, un programa. Entiendo tu pregunta con un modelo pequeño hecho para Forja y respondo con reglas y tus registros. Puedo equivocarme, y no reemplazo a un profesional de salud."
                has(m, "pudu", "animal", "ciervo", "te llamas", "nombre") -> "Soy Pudo, un pudú: el ciervo más pequeño del mundo, y vive en el sur de Chile."
                else -> "Soy Pudo, el pudú de Forja. Sé de gimnasio y preparación física: respondo con estudios y te muestro las fuentes. También te digo qué toca hoy, cómo vas y cuánto peso usar, reviso tu rutina y te armo una segunda opción para los días sin gimnasio. Tú apruebas cada cambio."
            }
            "WATER" -> {
                val ml = entry?.waterMl ?: 0
                when {
                    has(m, "anoto", "anotar", "registrar", "suma ", "agrega", "marca", "ponme") -> "El agua se anota en Inicio, en la tarjeta Agua: un toque por vaso o botella."
                    has(m, "debo", "deberia", "hay que", "al dia", "recomiend", "meta", "es mucho", "es malo") && WaterPrefs.askDoctor(c.profile) -> "Con tu condición, la cantidad de líquido la define tu médico. Yo solo llevo la cuenta: ${if (ml > 0) "hoy van ${f.water.amount(ml)}" else "hoy no has anotado"}."
                    has(m, "debo", "deberia", "hay que", "al dia", "recomiend", "meta") -> "Tu meta es de ${f.water.amount(f.waterGoal)} al día" + (if (back == 0L && ml > 0) ", y hoy llevas ${f.water.amount(ml)}." else ".") + " La cambias en Inicio, en la tarjeta Agua. Con calor o si sudas mucho, toma más."
                    ml <= 0 -> "No veo agua anotada ${if (back == 0L) "hoy" else whenAsked}." + if (back == 0L) " Puedes anotarla en Inicio con un toque." else ""
                    back > 0 -> "${whenAsked.replaceFirstChar { it.uppercase() }} anotaste ${f.water.amount(ml)}."
                    ml >= f.waterGoal -> "Hoy llevas ${f.water.amount(ml)}. Ya cumpliste tu meta."
                    else -> "Hoy llevas ${f.water.amount(ml)}. Para tu meta te faltan ${f.water.amount(f.waterGoal - ml)}."
                }
            }
            "SLEEP" -> {
                if (!has(m, "cuanto dormi", "cuantas horas dormi", "como dormi", "dormi bien", "dormi lo", "mi sueno", "mis horas", "reloj", "promedio", "registro", "mi noche", "que tal dormi", "he dormido", "dormi poco", "dormi ayer", "ayer", "anoche"))
                    return "Lo que más ayuda es una hora fija para acostarte, sin pantallas ni café en las horas previas. A la mayoría de los adultos le hacen bien entre 7 y 9 horas, y ahí el músculo se recupera. Si llevas semanas durmiendo mal, consúltalo."
                if (has(m, "promedio", "semana", "he dormido")) {
                    val l = s.days.filter { it.epochDay in today - 6..today && it.checkinDone && it.sleepHours > 0 }.map { it.sleepHours }.ifEmpty { s.health.filter { it.epochDay in today - 6..today && it.sleepMin > 0 }.map { it.sleepMin / 60f } }
                    return if (l.isEmpty()) "No tengo tu sueño de esta semana. Anótalo en el chequeo diario o conecta tu reloj." else "En los últimos 7 días dormiste ${hours(l.average().toFloat())} en promedio, con ${l.size} ${if (l.size == 1) "noche anotada" else "noches anotadas"}."
                }
                // «Anoche» y «hoy» son la misma noche: la que terminó esta mañana.
                val d = today - if (has(m, "anteayer")) 2 else if (has(m, "ayer") && !has(m, "anoche")) 1 else 0
                val night = if (d == today) "anoche" else if (d == today - 1) "la noche anterior" else "hace dos noches"
                val h = s.days.firstOrNull { it.epochDay == d && it.checkinDone && it.sleepHours > 0 }?.sleepHours ?: (if (d == today) s.entry?.takeIf { it.checkinDone && it.sleepHours > 0 }?.sleepHours else null)
                val w = s.health.firstOrNull { it.epochDay == d && it.sleepMin > 0 && s.healthPrefs.on && HealthPart.SLEEP in s.healthPrefs.parts }?.sleepMin
                when {
                    h != null -> "Según tu chequeo, $night dormiste ${hours(h)}." + if (h < 6) " Es poco: hoy entrena más suave si lo necesitas." else ""
                    w != null -> "Según tu reloj, $night dormiste ${hours(w / 60f)}." + if (w < 360) " Es poco: hoy entrena más suave si lo necesitas." else ""
                    else -> "No tengo el dato de $night. Lo anotas en el chequeo diario, en Inicio, o llega solo si conectas tu reloj."
                }
            }
            "LOAD" -> {
                val ex = ExerciseFinder.find(m, c.plan); val pe = ex?.let { e -> c.plan?.days.orEmpty().flatMap { it.main }.firstOrNull { it.exerciseId == e.id } }
                if (has(m, "repeticion", "reps", "series") && pe != null && !has(m, "kilos", " peso"))
                    "En tu rutina, ${ex.name.lowercase()} va en ${pe.sets} ${if (pe.sets == 1) "serie" else "series"} de ${if (pe.seconds > 0) "${pe.seconds} segundos" else "${pe.reps}"}, con ${pe.restSeconds} segundos de descanso."
                else if (has(m, "mas peso o", "peso o mas", "o repeticiones", "o mas rep")) "Primero completa todas las repeticiones con buena técnica. Cuando lo logres en dos sesiones seguidas, sube un paso pequeño de peso."
                else (c.copy(topic = CoachTopic.ROUTINE)).let { LocalCoach.load(m, it) }
            }
            "SCHEDULE" -> {
                val d = (1..7).firstOrNull { LocalCoach.plain(dayName(it)) in m } ?: if (Regex("""\bmanana\b""").containsMatchIn(m) && !has(m, "en la manana", "la manana o")) s.today.plusDays(1).dayOfWeek.value else null
                if (d == null || !has(m, "que toca", "que me toca", "que hay", "que hago", "toca algo", "entreno", "y el", "y manana", "y los") || has(m, "mover", "mueve", "cambi", "pasa", "no puedo", "quiero")) null
                else c.plan?.days?.firstOrNull { it.weekday == d }.let { x ->
                    val which = if (d == s.today.plusDays(1).dayOfWeek.value && "manana" in m) "Mañana" else "El ${dayName(d)}"
                    if (x == null) "$which es descanso en tu plan." else if (x.sport != null) "$which tienes ${x.sport.label.lowercase()}." else "$which: ${x.title}, unos ${x.estimatedMinutes} minutos. ${x.main.mapNotNull { ExerciseLibrary.get(it.exerciseId)?.name }.take(3).joinToString(", ")}${if (x.main.size > 3) " y ${x.main.size - 3} más" else ""}."
                }
            }
            "ADAPTATION" -> when {
                has(m, "casa", "sin equipo", "sin maquinas", "sin pesas", "sin gym", "no tengo pesas", "no tengo mancuernas", "implementos", "hotel", "viaje", "playa", "plaza", "parque", "cerrado", "cerro el gym", "no puedo llegar") -> "En Inicio, toca «Cambiar lo de hoy» y elige entrenar en casa. Te la armo con lo que tengas a mano, aunque no tengas nada."
                has(m, "trotar", "caminar", "caminata", "bici") -> "También vale. En Inicio, toca «Cambiar lo de hoy» y elige salir a caminar o trotar: suma a tu racha igual."
                has(m, "minuto", " min", "tiempo", "apurad", "corto", "corta", "rapid", "express", "media hora", "cuarto de hora", "atrase", "un rato") -> "Elige la versión express en Inicio: deja lo principal de hoy en unos 20 minutos. Cuenta igual para tu racha."
                has(m, "suave", "livian", "tranquil", "relajad", "facil", "intensidad", "exigencia") -> "Elige la versión suave en Inicio: los mismos ejercicios con una serie menos. Si estás muy cansado, también está el descanso activo."
                else -> null
            }
            "PROGRESS" -> if (back == 0L || !has(m, "ayer", "anteayer")) null else s.sessions.filter { it.epochDay == today - back }.let { l ->
                if (l.isEmpty()) "No veo entrenamientos anotados $whenAsked." else "${whenAsked.replaceFirstChar { it.uppercase() }} registraste ${l.sumOf { it.minutes }} minutos: ${l.joinToString(" y ") { it.title.lowercase() }}."
            }
            "RECOVERY" -> if (has(m, "agujeta", "adolorid", "musculos de ayer", "cuerpo de ayer")) "Las agujetas son normales uno o dos días después de entrenar. Puedes moverte suave o trabajar otra zona. Si el dolor es punzante o no cede, márcalo en Molestias." else if (has(m, "entre series", "entre ejercicios"))
                "Sigue el descanso que marca cada ejercicio: la app te avisa cuando termina. Si aún te falta el aire, espera un poco más." else null
            "NUTRITION" -> when {
                has(m, "antes") && has(m, "gym", "entrena", "partido", "correr") -> "Antes de entrenar, algo ligero una o dos horas antes: pan con huevo, yogur con avena o fruta. Si comiste un plato grande, espera unas dos o tres horas."
                has(m, "despues", "recuperar") && has(m, "gym", "entrena", "partido", "recuper") -> "Después de entrenar, tu próxima comida normal basta: algo de proteína (huevo, pollo, pescado, legumbres), un carbohidrato y agua. No hace falta apurarse."
                has(m, "creatina", "suplement", "pre entreno", "whey", "en polvo", "batido") -> "No necesitas suplementos para avanzar: pesan más la comida, el sueño y la constancia. La proteína en polvo es solo una forma práctica de sumar. Antes de tomar creatina u otro, pregúntale a un profesional, sobre todo si tomas remedios o tienes una enfermedad."
                has(m, "proteina") -> "Pon una porción de proteína en cada comida, más o menos del tamaño de tu palma: huevos, pollo, pescado, carne, legumbres, yogur o queso fresco. La cantidad exacta para ti la ve un nutricionista."
                has(m, "completo", "pizza", "chatarra", "comi mal", "me pase", "papas fritas", "me porte", "asado", "empanada", "comi mucho", "hamburguesa", "sushi") -> "Una comida no cambia nada, y no hay que compensarla. Anótala si quieres, toma agua y sigue con tu próxima comida como siempre."
                has(m, "ansiedad", "antojo", "dulce", "azucar", "picar", "bebida") -> "Ayuda no saltarse comidas y tener algo rico a mano, como fruta, yogur o frutos secos. Cambia de a una cosa: por ejemplo, agua en lugar de refresco en una comida al día."
                has(m, "ayunas", "estomago vacio") -> "Puedes, si te sientes bien y la sesión es suave o corta. Si te mareas o te falta fuerza, come algo liviano antes. Con diabetes o si tomas remedios, pregúntale a tu médico."
                has(m, "anoto", "registro", "registrar", "foto") -> "La comida se anota en Comida: marca cómo estuvo, o sácale una foto o escríbela."
                has(m, "como estuvo mi comida", "como voy con la comida", "mi alimentacion", "que tan sano", "comida esta semana", "comida de ayer", "que comi") -> food(f)
                else -> null
            }
            else -> null
        }
    }

    private fun food(f: PudoFacts): String {
        val t = f.snapshot.today.toEpochDay(); val l = f.snapshot.days.filter { it.epochDay in t - 6..t && it.foodLevel > 0 }
        return if (l.isEmpty()) "No veo comidas marcadas esta semana. Con un toque al día en Comida te muestro cómo vas."
        else "En los últimos 7 días marcaste ${l.size}: ${l.count { it.foodLevel == 1 }} sanos, ${l.count { it.foodLevel == 2 }} más o menos y ${l.count { it.foodLevel == 3 }} de chatarra."
    }
    private fun hours(h: Float): String { val min = Math.round(h * 60); return if (min % 60 == 0) "${min / 60} horas" else "${min / 60} h ${min % 60} min" }

    companion object {
        const val SURE = 0.45f
        const val MAYBE = 0.3f
        const val CARE = 0.3f
        private val small = setOf("GREETING", "THANKS", "ABOUT", "OUT_OF_SCOPE")
        private val dated = setOf("WATER", "SLEEP", "PROGRESS", "NUTRITION", "SCHEDULE", "TODAY")
        /** Cómo se ofrece cada tema cuando hay dudas. */
        private val ask = Science.facts.associate { it.topic to Choice(it.question) } + mapOf(
            "REVIEW" to Choice("Revisar mi rutina", "Revisa mi rutina"), "LADDER" to Choice("Calistenia", "Quiero hacer calistenia"),
            "TODAY" to Choice("Lo que toca hoy", "¿Qué me toca hoy?"), "PROGRESS" to Choice("Mi progreso", "¿Cómo voy?"), "STREAK" to Choice("Mi racha", "¿Cómo va mi racha?"),
            "RECOVERY" to Choice("Cansancio y descanso", "Estoy cansado, ¿entreno igual?"), "ROUTINE" to Choice("Mi rutina", "¿Cómo es mi rutina?"), "NUTRITION" to Choice("Qué comer", "¿Qué como antes de entrenar?"),
            "MOTIVATION" to Choice("No tengo ganas", "No tengo ganas de entrenar"), "RESTART" to Choice("Volver a entrenar", "Quiero volver a entrenar"), "TECHNIQUE" to Choice("Cómo se hace un ejercicio", "¿Cómo hago bien un ejercicio?"),
            "SCHEDULE" to Choice("Mis días", "¿Qué días entreno?"), "SOCIAL" to Choice("Amigos y grupos", "¿Qué ven mis amigos?"), "WIDGETS" to Choice("Widgets", "¿Cómo pongo un widget?"), "ADAPTATION" to Choice("Algo más corto o suave", "Quiero algo más corto hoy"),
            "SPORT" to Choice("Mi deporte", "Mis deportes"), "LOAD" to Choice("Cuánto peso usar", "¿Cuánto peso uso?"), "WATER" to Choice("Mi agua", "¿Cuánta agua llevo?"), "SLEEP" to Choice("Mi sueño", "¿Cuánto dormí?"),
            "LESS" to Choice("Quitar series", "Quiero una serie menos"), "SWAP" to Choice("Cambiar un ejercicio", "Cambia un ejercicio"), "ABOUT" to Choice("Qué puedes hacer", "¿Qué puedes hacer?"),
        )
    }
}
