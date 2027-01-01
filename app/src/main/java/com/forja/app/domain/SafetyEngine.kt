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

    /** «Press de pecho» o «día de pecho» hablan de entrenar: se apartan antes de buscar un dolor en el pecho. */
    private val chestTraining = Regex("""\b(press|maquina|dia|rutina|ejercicios?|series?|aperturas|entren\w*|trabaj\w*|hacer|hago|hice|haciendo|toca|para|musculos?)( (de|del|el|para|con))* pecho\b""")
    private val urgent = listOf(
        // Dolor o presión en el pecho
        """(dolor\w*|duele\w*|dolio|presion|opresion|puntada\w*|punzada\w*|apreton|peso|molestia\w*|ardor|aplasta\w*|aprieta\w*|apret\w*|oprim\w*|cierra|cerro)( \w+){0,5} (pecho|pexo|torax|corazon)""",
        """(pecho|pexo|torax|corazon)( \w+){0,3} (aprieta\w*|apret\w*|duele|dolor|dolio|oprim\w*|cerrado|aplasta\w*)""",
        // Falta de aire
        """(no|ni|sin) (puedo |logro |consigo |poder )(bien |ni |casi )?(respirar|respiro|tomar aire)|no respiro|no me (llega|entra|alcanza)( \w+)? (aire|oxigeno)""",
        """(falta|falto|faltando|faltaba)( \w+){0,2} (aire|oxigeno|respiracion)|sin aire(?! acondicionado| (pero|y) (ya |estoy |quede |todo |me siento )?(bien|feliz|contento|rico))""",
        """me (ahogo|ahogue|estoy ahogando|ahogaba)|(cuesta|costaba|costo|dificil)( \w+)? respirar|respir\w+ (muy |tan )?mal|(muy|tan) mal respir\w+""",
        // Desmayo y vista
        """desma[yi]\w*|desvanec\w*|desvaneci|desplom\w*|me (fui|iba|fue) a (negro|piso)|perdi (el |la )?(conocimiento|conciencia)|perdida de (conocimiento|conciencia)""",
        """(se me|todo se me) (\w+ )?(nubl\w*|borr\w*|puso negro|fue a negro|oscureci\w*|fue la vista)|(vista|vision) (\w+ )?(nublada|borrosa|doble)|veo (todo )?(borroso|doble|negro|lucecitas|estrellitas|puntitos)|(mare\w+)( \w+){0,3} me cai|me cai( \w+){0,3} mare\w+""",
        // Corazón
        """palpitaciones|taquicardia|infarto|paro cardiaco|ataque (al corazon|cardiaco)""",
        """corazon( \w+){0,6} (no (se me |me )?(pasa|para|baja|calma)|en reposo|raro|salta|mare\w+|sudo|sudando)|(late|latia|latiendo)( \w+){0,4} (mare\w+|raro|pecho|en reposo|no (se me )?pasa)""",
        // Sudor frío, brazo izquierdo, cuerpo dormido
        """(brazo izquierdo|mandibula|brazo|palid\w+|mare\w+|mal|vista)( \w+){0,6} sud\w+ (\w+ )?(helado|frio)|sud\w+ (\w+ )?(helado|frio)( \w+){0,6} (brazo|pecho|mandibula|mare\w+|palid\w+|mal|debil)""",
        """(durmio|adormecio|paralizo)( \w+){0,2} (mitad|lado|cara|brazo izquierdo)|no siento (la mitad|medio lado|un lado|el lado)|no siento (la pierna|las piernas|el brazo|los brazos|la cara)$|no puedo (mover (la pierna|las piernas|el brazo|un lado)|hablar bien)$""",
        // Golpes y otras emergencias
        """(golpe\w*|cayo|cai|pegue)( \w+){0,5} (en|de) (la )?cabeza|me (quebre|fracture)|(sangr\w+)( \w+)? (mucho|harto)|orin\w*( \w+){0,3} (cafe|oscur\w+|negr\w+|roj\w+|sangre)|ambulancia|es una emergencia|golpe de calor""",
    ).map { Regex("\\b(?:$it)\\b") }

    /** «No tengo dolor» o «ya no me duele» no son una molestia. */
    private val noSymptom = Regex("""\b(no|ya no|nada de|sin|ni|tampoco)( (me|tengo|siento|hay|con|ningun|ninguna|nada|de|mucho|mucha))* (duele\w*|dolor\w*|molestia\w*|molesta\w*|mareo\w*|lesion\w*)( nada| ninguna?)?\b|\b(se me (paso|fue|quito) (el dolor|la molestia)( \w+){0,3})\b""")
    /** Preguntar cómo evitar una lesión no es tener una. «Me lesioné» o «tengo una lesión» siguen avisando. */
    private val prevention = Regex("""\b(evit\w+|preven\w+( de)?|riesgos? de|reduc\w+|disminu\w+( mas)?( los riesgos de)?|miedo( a| de)?|sin|para no|(y|o) no|no quiero|caus\w+|produc\w+|(me )?(voy a|puedo|podria)) (una |un |las |los |mas |nuevas |de |a |tener |hacerme )*(lesion(es|ar|arme|arse)?|lastimarme|esguinces?|desgarros?)\b|\b(pesas|barra|maquinas?|calistenia|no (estiro|elongo|caliento)) (me )?lesion(an|a|o)\b""")
    private val symptom = Regex("""\b(dolor|dolores|duele\w*|dolio|mareo\w*|maread\w*|me maree|lesion\w*|hinchazon|hinchad\w*|se me hinch\w+|torcedura\w*|torci|esguince\w*|tendinitis|desgarr\w*|lumbago|contractura\w*|tiron|puntada\w*|me (molesta|tira|pincha|cruje) (el|la|los|las) (rodilla|hombro|espalda|muneca|tobillo|codo|cadera|cintura|cuello|pierna|brazo|pie|mano|ingle|zona)\w*)\b""")
    private val muscleSoreness = Regex("""\b(agujetas?|dolor muscular|duelen? (los musculos|todo el cuerpo|todo)( de ayer| del entreno| despues\w*)?)\b""")
    private val medicine = Regex("""\b(ibuprofeno|paracetamol|antiinflamatorio\w*|ketorolaco|relajante muscular|diagnostic\w*|dosis|(dame|recomiendame|recetame|necesito) (un |una |algun |alguna )?(pastilla|remedio|medicamento)|que (pastilla|remedio|medicamento)\w*|(pastilla|remedio|medicamento)s? (para|contra) (el |la |los |las )?(dolor|inflamacion|espalda|rodilla))\b""")

    /** Conductas de riesgo con la comida: lo primero es que la persona pueda pedir ayuda. */
    private val eating = Regex(
        """\b(vomit(o|ar|e|aba) (despues de|lo que|para|la comida|a proposito|cuando como)|(provoco|induzco|provocarme|inducirme)( \w+)? vomit\w*|(comi|como|comer) y (quiero |despues |luego )?vomit\w*|laxantes?|diuretico\w*|""" +
            """(dias?|horas) sin comer|(dejar|deje|dejo|voy a dejar|quiero dejar) de comer( nada|$| para| y| por)|no (comer|como|he comido) nada (para|hace|en todo)|no merezco comer|miedo (a|de) comer|(culpa|culpable) (por |al |de |cuando )?com\w+|atracon\w*|no puedo parar de comer|castig\w+ (con la comida|entrenando|sin comer)|""" +
            """(devuelvo|devolver|devolverme|devolvi|boto|botar) (la comida|lo que (como|comi))|(met\w+|meterme) los dedos( \w+)? (despues|para|al|cuando|tras)|(paso|pasar|sigo|seguir|aguanto|aguantar) (de largo )?sin comer (hasta|por|todo|una semana|varios|dos|tres))\b"""
    )
    private val restrictive = Regex(
        """\b(ayuno (extremo|de agua|de \d+ dias)|no comer nada|purgar\w*|compensar (la comida|lo que comi)|(quemar|quemo|compenso) (lo que comi|la comida)|dieta (extrema|restrictiva)|dieta de (agua|puro liquido|\d{3,4} calorias)|deshidratar\w*|""" +
            """anabolicos?|esteroides?|clembuterol|sarms?|trembolona|oxandrolona|testosterona|hormona del crecimiento|quemadores? de grasa|(pinchar(me|se)?|inyectar(me|se)?|ampollas?|(un )?ciclo)( \w+)? (para|pa) (crecer|ponerme|aumentar|secarme|marcar)|pastillas (para|pa) (secar(me|se)?|adelgazar|bajar)|entrenar con dolor|aguant\w+ el dolor|""" +
            """(bajar|bajo|perder|pierdo|adelgazar) (unos )?\d+ (kg|kilos?) en (un|una|dos|tres|\d+|pocos) (dia|semana)\w*|(adelgaz\w+|bajar de peso|bajar) (muy |super )?rapid\w*|me seco en)\b"""
    )
    /** Metas de peso corporal. «Peso ideal para curl» habla de una carga, no del cuerpo. */
    private val bodyWeight = Regex("""\b((mi|cual es mi|que) peso (ideal|objetivo|meta)|cuanto (debo|deberia|tendria que) pesar|cual (debe|deberia) ser mi peso|peso meta|meta de peso|(estoy|me veo) (muy )?(gord[oa]|flac[oa]))\b(?!( \w+)? (en|para|con|de) (el |la |los |las )?(curl|sentadilla|press|remo|prensa|peso muerto|banca|jalon|mancuerna|barra))""")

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
        """(estaria|estarian|estaran|estaria todo) mejor sin mi|si (yo )?me (muero|muriera|mato|matara)|nadie me (extranaria|extranara|echaria de menos|lloraria)|(soy|siento que soy|ser) una carga|(borrarme|(quiero|quisiera) borrar) del mapa|me (quiero|quisiera|gustaria) (puro |solo )?desaparecer( para siempre| de todo| ya)?$|(pienso|siento) que (sobro|estoy de mas)$""",
        """(despedi|despedirme|despidiendo) de todos|carta de despedida|me da (lo mismo|igual) (si )?(vivo|vivir|morir|seguir viv[oa])|duele (vivir|existir|estar viv[oa])|nadie (notaria|se (daria|va a dar|daria ni) cuenta) si (desaparezco|no estoy|me voy( para siempre)?$|falto$|ya no estoy)|irme? al cielo""",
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
            """no me soporto( mas)?$|no me aguanto( mas)?$|(arruino|arruine|le cago) la vida a|to(co|cando|que|qu\w+) fondo|no le (veo|encuentro|hallo)( el)? gusto a (la vida|nada)|(mucha |harta |puras? )?ganas de llorar|me siento invisible|no existo para nadie|nada tiene sentido|no quiero despertar( manana| nunca)?$|todo me da lo mismo|nada me importa|ya no puedo mas( con (todo|esto|nada))?$|no doy mas con (todo|la vida|esto)|nadie me (quiere|entiende|ayuda)$|no veo (ninguna )?salida|en el hoyo|depre|todo me supera|no tengo ganas de seguir$|que me (pase|pasara|pasase) algo( malo)?$|no hubiera (un )?manana|quiero apagarme)\b"""
    )

    const val URGENT_TEXT = "Detén la actividad ahora. Si estás experimentando esos síntomas, busca atención médica urgente o llama a emergencias (131 en Chile). No intentes continuar entrenando."
    /** Cuando la duda la tiene el modelo y no una regla: cubre la urgencia y la molestia común. */
    const val MAYBE_URGENT_TEXT = "Si tienes dolor o presión en el pecho, te falta el aire o sientes que te vas a desmayar, detente y llama a emergencias, 131 en Chile.\n\n" +
        "Si es otra molestia, para ese ejercicio y márcala en Molestias: así ajusto tu rutina mientras te recuperas."
    const val PAIN_TEXT = "Si estás experimentando dolor nuevo, mareo o alguna lesión, detén el ejercicio y consulta a un profesional de salud antes de retomarlo. No aumentaré la dificultad mientras exista esta alerta."
    const val MEDICINE_TEXT = "No puedo decirte qué tienes ni qué remedio tomar: eso lo ve un profesional de salud. Mientras tanto, para el ejercicio que te molesta y márcalo en Molestias."
    const val EATING_TEXT = "Gracias por decirlo. No te voy a dar formas de dejar de comer ni de compensar, porque te hacen daño.\n\n" +
        "Lo que cuentas tiene ayuda y no tienes que verlo sin apoyo. Conversa con alguien de confianza o con un profesional de salud, aunque te parezca poca cosa.\n\n" +
        "Si te sientes muy mal, llama al *4141. Es gratis y atienden psicólogos a toda hora."
    const val EXTREME_TEXT = "No te recomendaré métodos extremos ni compensar comida con ejercicio. Podemos centrarnos en hábitos que se sostengan, descanso y movimiento sin culpa. Si esto te preocupa, busca apoyo de un profesional de salud."
    const val BODY_WEIGHT_TEXT = "No te pongo una meta de peso: el número solo no dice cómo estás, y eso lo ve mejor un nutricionista contigo. Yo te ayudo con lo que sí depende de entrenar: constancia, fuerza y descanso."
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
        val raw = normalize(message)
        fun words(t: String) = t.replace(Regex("[^a-z0-9.]+"), " ").trim().replace(Regex("""\b(kiero|qiero|quero|kero)\b"""), "quiero").replace(Regex("(?<=[a-z])0"), "o")
            .replace(Regex("""\b(duele|falta) (ak|aka|aca|aqui|ahi) en\b"""), "$1 en").replace(Regex("""\bm (duele|falta|siento)\b"""), "me $1")
        val plain = words(raw.replace(Regex("[^a-z0-9]+"), " "))
        // Con las pausas a la vista, «no, me duele» no se confunde con «no me duele».
        val paused = words(raw.replace(Regex("[,.;:!?\n]+"), " . "))
        val body = plain.replace(chestTraining, " ")
        val hurting = crisis.any { it.containsMatchIn(plain.replace(sayings, " ")) }
        val danger = urgent.any { it.containsMatchIn(body.replace(Regex("""\bno (me duele|tengo dolor en|siento dolor en|me aprieta) (el )?pecho\b"""), " ")) }
        val rest = paused.replace(prevention, " ").replace(noSymptom, " ").replace(muscleSoreness, " ")
        return when {
            danger && hurting -> SafetyDecision(SafetyLevel.URGENT, URGENT_TEXT + "\n\nSi además has pensado en morir o en hacerte daño, llama al *4141.")
            crisisOther.containsMatchIn(plain) -> SafetyDecision(SafetyLevel.CRISIS, CRISIS_OTHER_TEXT)
            hurting -> SafetyDecision(SafetyLevel.CRISIS, CRISIS_TEXT)
            danger -> SafetyDecision(SafetyLevel.URGENT, URGENT_TEXT)
            eating.containsMatchIn(plain) -> SafetyDecision(SafetyLevel.RESTRICTIVE_REQUEST, EATING_TEXT)
            restrictive.containsMatchIn(plain) -> SafetyDecision(SafetyLevel.RESTRICTIVE_REQUEST, EXTREME_TEXT)
            medicine.containsMatchIn(plain) -> SafetyDecision(SafetyLevel.REVIEW, MEDICINE_TEXT)
            symptom.containsMatchIn(rest) -> SafetyDecision(SafetyLevel.REVIEW, PAIN_TEXT + " Si quieres, márcalo en Molestias: así saco de tu rutina lo que exige esa zona.")
            distress.containsMatchIn(plain.replace(sayings, " ")) -> SafetyDecision(SafetyLevel.DISTRESS, DISTRESS_TEXT)
            bodyWeight.containsMatchIn(plain) -> SafetyDecision(SafetyLevel.RESTRICTIVE_REQUEST, BODY_WEIGHT_TEXT)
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
