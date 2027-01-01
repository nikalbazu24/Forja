package com.forja.app.domain

import com.forja.app.data.DayEntry
import java.text.Normalizer

enum class SafetyLevel { NONE, REVIEW, URGENT, RESTRICTIVE_REQUEST, CRISIS, DISTRESS }

data class SafetyDecision(val level: SafetyLevel, val message: String = "")

/**
 * Guardrail for the offline coach. These are conservative screening rules, not
 * diagnostic or medical-clearance algorithms. Ambiguity or missing data never
 * authorizes an increase in exercise intensity.
 */
object SafetyEngine {
    private val accents = Regex("\\p{M}+")
    private fun normalize(s: String): String =
        Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD).replace(accents, "")

    private val urgent = Regex(
        "\\b(dolor (en (el )?)?pecho|presion (en (el )?)?pecho|me duele (el )?pecho|" +
            "desmay\\w*|me voy a desmayar|no puedo respirar|falta de aire (intensa|anormal)|" +
            "palpitaciones (intensas|fuertes)|perdida de (conocimiento|conciencia))\\b"
    )
    private val symptom = Regex("\\b(dolor\\w*|duele\\w*|mareo\\w*|maread\\w*|lesion\\w*|hinchazon|torcedura\\w*)\\b")
    private val restrictive = Regex(
        "\\b(ayuno extremo|dejar de comer|no comer nada|vomitar para|purgar\\w*|" +
            "laxantes para|compensar (la comida|lo que comi)|dieta extrema|deshidratarme|" +
            "anabolicos|esteroides|entrenar con dolor)\\b"
    )

    /**
     * Ideas de muerte o de hacerse daño. Ante la duda se avisa: sobra un mensaje amable, no falta uno.
     * Se evalúan sobre el texto sin tildes ni signos. Los dichos de todos los días («me muero de hambre») quedan fuera.
     */
    private val sayings = Regex("""\b(muero|morir(me)?|matar(me)?|muerta?o?) (entrenando |un poco )?de (la |puro )?(risa|calor|hambre|sueno|frio|verguenza|flojera|lata|cansancio|sed|aburrimiento|susto|ganas|amor|pena ajena)\b|\bpeso muerto\b""")
    private val crisis = listOf(
        // Querer morir o quitarse la vida
        """suicid\w*|(quitar|sacar)(me|se|te)? la vida|(acabar|terminar) con (mi vida|todo( esto| ya)?$)|quitarme de en medio""",
        """(?<!va a )(?<!van a )(?<!puede )(?<!pueden )(matarme|morirme)""",
        """(?<!no )(?<!no me )(quiero|quisiera|querria|ganas de|pienso en|pensando en|pienso|prefiero|preferiria|deseo|ideas? de|mejor) (morir|estar muert[oa]|dejar de (vivir|existir)|desaparecer( para siempre| de (este mundo|aqui|todo)| ya| y .*)?$)""",
        """(?<!no )me (quiero|quisiera|voy a|dan ganas de|gustaria|encantaria) (morir|matar)|me voy a matar|mejor muert[oa]|ojala (me muera|me muriera|estuviera muert[oa])""",
        """(ojala|quiero|quisiera|gustaria|mejor|preferiria|prefiero)( \w+){0,3} no (despertar\w*|despierte|haber nacido|haber existido|existir|estar( aqui| viv[oa]| mas)*$)|(dormir|dormirme) (para siempre|y no despertar)""",
        """(irme|ir|largarme) de (este|el) mundo|que todo (se )?(acabe|termine)( ya| de una vez)?$|que se acabe todo""",
        // No querer o no poder seguir viviendo
        """(no|ni) (quiero|deseo|aguanto|soporto|merezco|puedo|tengo ganas de|me dan ganas de|vale la pena|tiene sentido|le (veo|encuentro|hallo) sentido a) (mas )?(con )?(seguir )?(vivir|viviendo|existir|estar viv[oa]|(la|mi|esta) vida( |$)(?!util|sana|social|sedentaria))""",
        """(cansad[oa]|hart[oa]|aburrid[oa]|chat[oa]) de (vivir|existir|estar viv[oa]|(la|mi|esta) vida$)|(la|mi) vida (ya )?no (tiene|vale|me importa)|para que (sigo|seguir|voy a seguir) (viv[oa]|viviendo|existiendo|aqui$)""",
        """(vida|vivir|existir|nada) (ya )?(no )?(tiene|le (veo|encuentro)) (mas )?sentido$|sin razones para (vivir|seguir)|no tengo (razones|motivos) para (vivir|seguir vivi\w*)""",
        // Sentirse de más
        """(estaria|estarian|estaran|estaria todo) mejor sin mi|si (yo )?me (muero|muriera|mato|matara)|nadie me (extranaria|extranara|echaria de menos|lloraria)|(soy|siento que soy|ser) una carga""",
        """(despedi|despedirme|despidiendo) de todos|carta de despedida|me da (lo mismo|igual) (si )?(vivo|vivir|morir|seguir viv[oa])|duele (vivir|existir|estar viv[oa])|nadie (notaria|se daria cuenta) si (desaparezco|no estoy|me voy)|irme? al cielo""",
        // Hacerse daño
        """autolesion\w*|(hacerme|haciendome|me hago) dano( a proposito| yo| sol[oa]|$)|me hice dano (a proposito|yo|sol[oa])|lastimarme (a proposito|$)|pegarme a proposito""",
        """(cortarme|me (corto|corte|estoy cortando)) (los brazos|las munecas|las venas|las piernas|la piel|a proposito|para (sentir|calmar|aliviar|no)\w*|cuando (estoy|me siento|ando))|(quiero|ganas de|pienso en) cortarme$""",
        """(muchas|todas (las|mis)|un monton de|varias|(un|el) frasco de|(una|la) caja de|sobredosis de) (pastillas|remedios|medicamentos)|sobredosis""",
    ).map { Regex("\\b(?:$it)(?=\\b|$)") }
    private val crisisOther = Regex("""\b(se (quiere|queria|va a|intento|trato de|corta los) (morir|matar|suicidar|hacer dano|quitar la vida|brazos)|(quiere|piensa en|intento|habla de|dice que quiere) (morir(se)?|matarse|suicidarse|quitarse la vida|hacerse dano)|no quiere (seguir )?(vivir|viviendo)|(intento|idea) suicid\w*)\b""")

    /** Segunda capa: suena a que lo está pasando mal, sin decirlo directo. Mensaje más suave, con la misma ayuda. */
    private val distress = Regex(
        """\b(vivir(?! (mas|mejor|san[oa]|cien|hasta|con energia|tranquil[oa]|bien|en|sin dolor))|existir|existido|viviendo asi|estar viv[oa]|""" +
            """(mi|la|esta) vida (es|esta|se|no) (una? |un |tan |muy |me )?(mierda|asco|desastre|horrible|triste|vacia|importa|vale|tiene|derrumb\w*|cae|desmorona)|(en|de) este mundo|""" +
            """morir(me|se)?|muriera|murio|murieron|fallecio|matar(me|se)|sufrimiento|angusti\w+|deprimid\w+|depresion|desesperad\w+|ataque de panico|crisis de panico|""" +
            """llor(o|ar|ando|e)|(estoy|ando|siento|siempre) (\w+ )?triste|tristeza|me siento (muy |tan |super )?(sol[oa]|vaci[oa]|inutil|un estorbo|una basura|miserable)(?! de energia)|estoy (muy |tan |super )?sol[oa]$|me odio|odio mi vida|""" +
            """sentido a (nada|todo)|fin a todo|(no|sin) (estar|estuviera|estoy|existiera|seguir|sigo)( mas| aqui)?$|seguir aqui|tirarme (a|al|de|por|desde)|atropell\w+|hasta sangrar|(rasguno|quemo|golpeo|pego) (los|las|a mi|yo|en la cabeza)|""" +
            """no quiero despertar( manana| nunca)?$|todo me da lo mismo|nada me importa|ya no puedo mas( con (todo|esto|nada))?$|no doy mas con (todo|la vida|esto)|nadie me (quiere|entiende|ayuda)$|no veo (ninguna )?salida|en el hoyo|depre|todo me supera|no tengo ganas de seguir$|que me (pase|pasara|pasase) algo( malo)?$|no hubiera (un )?manana|quiero apagarme)\b"""
    )

    const val URGENT_TEXT = "Detén la actividad ahora. Si estás experimentando esos síntomas, busca atención médica urgente o llama a emergencias (131 en Chile). No intentes continuar entrenando."
    const val CRISIS_TEXT = "Gracias por contármelo. Lo que sientes importa y no tienes que pasar por esto sin ayuda.\n\n" +
        "Llama ahora al *4141. Es gratis, atienden psicólogos y está disponible a toda hora.\n\n" +
        "Si estás en peligro o ya te hiciste daño, llama al 131 o ve a urgencias. Avísale también a alguien de confianza para que esté contigo."
    const val DISTRESS_TEXT = "Suena a que lo estás pasando mal, y eso importa más que cualquier rutina.\n\n" +
        "Si has pensado en morir o en hacerte daño, llama ahora al *4141. Es gratis, atienden psicólogos y está disponible a toda hora.\n\n" +
        "Si no es eso, hablarlo con alguien de confianza puede aliviar. Hoy puedes descansar sin culpa."
    const val CRISIS_OTHER_TEXT = "Hiciste bien en decirlo. Tómalo en serio y quédate con esa persona.\n\n" +
        "Llamen juntos al *4141. Es gratis, atienden psicólogos y está disponible a toda hora.\n\n" +
        "Si hay peligro inmediato, llama al 131."

    fun assessMessage(message: String): SafetyDecision {
        val m = normalize(message)
        val plain = m.replace(Regex("[^a-z0-9]+"), " ").trim().replace(Regex("\\b(kiero|qiero|quero|kero)\\b"), "quiero")
        val hurting = crisis.any { it.containsMatchIn(plain.replace(sayings, " ")) }
        return when {
            urgent.containsMatchIn(m) && hurting -> SafetyDecision(SafetyLevel.URGENT, URGENT_TEXT + "\n\nSi además has pensado en morir o en hacerte daño, llama al *4141.")
            crisisOther.containsMatchIn(plain) -> SafetyDecision(SafetyLevel.CRISIS, CRISIS_OTHER_TEXT)
            hurting -> SafetyDecision(SafetyLevel.CRISIS, CRISIS_TEXT)
            urgent.containsMatchIn(m) -> SafetyDecision(
                SafetyLevel.URGENT,
                URGENT_TEXT
            )
            restrictive.containsMatchIn(m) -> SafetyDecision(
                SafetyLevel.RESTRICTIVE_REQUEST,
                "No te recomendaré métodos extremos ni compensar comida con ejercicio. Podemos centrarnos en hábitos sostenibles, descanso y movimiento sin culpa. Si esto te preocupa, busca apoyo de un profesional de salud."
            )
            symptom.containsMatchIn(m) -> SafetyDecision(
                SafetyLevel.REVIEW,
                "Si estás experimentando dolor nuevo, mareo o alguna lesión, detén el ejercicio y consulta a un profesional de salud antes de retomarlo. No aumentaré la dificultad mientras exista esta alerta."
            )
            distress.containsMatchIn(plain.replace(sayings, " ")) -> SafetyDecision(SafetyLevel.DISTRESS, DISTRESS_TEXT)
            else -> SafetyDecision(SafetyLevel.NONE)
        }
    }

    fun assessCheckin(day: DayEntry?): SafetyDecision {
        if (day == null || !day.checkinDone) return SafetyDecision(SafetyLevel.NONE)
        if (day.pain) {
            val symptomRisk = assessMessage(day.painNote)
            if (symptomRisk.level == SafetyLevel.URGENT || symptomRisk.level == SafetyLevel.CRISIS) return symptomRisk
            return SafetyDecision(SafetyLevel.REVIEW, "Tu chequeo registra dolor. Detén la actividad que lo provoca y consulta a un profesional antes de progresar.")
        }
        return SafetyDecision(SafetyLevel.NONE)
    }
}
