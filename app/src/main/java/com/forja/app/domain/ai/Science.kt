package com.forja.app.domain.ai

import com.forja.app.data.Condition
import com.forja.app.domain.CoachContext

/** De dónde sale una afirmación. Solo estudios y normas leídos para Forja; ver docs/interno/base-cientifica.md. */
enum class Source(val who: String, val what: String, val url: String) {
    ACSM("Colegio Estadounidense de Medicina del Deporte (ACSM), 2026", "Norma sobre entrenamiento de fuerza: 137 revisiones y más de 30.000 personas", "https://doi.org/10.1249/MSS.0000000000003897"),
    WHO("Organización Mundial de la Salud, 2020", "Recomendaciones de actividad física", "https://doi.org/10.1136/bjsports-2020-102955"),
    CURRIER("Currier y otros, 2023", "Comparación de formas de entrenar fuerza", "https://pmc.ncbi.nlm.nih.gov/articles/PMC10579494/"),
    SINGER("Singer y otros, 2024", "Metaanálisis sobre el descanso entre series", "https://doi.org/10.3389/fspor.2024.1429789"),
    REFALO("Refalo y otros, 2023", "Metaanálisis sobre llegar al fallo", "https://doi.org/10.1007/s40279-022-01784-y"),
    REFALO24("Refalo y otros, 2024", "Ensayo: fallo o guardar 1 o 2 repeticiones", "https://doi.org/10.1080/02640414.2024.2321021"),
    PLOTKIN("Plotkin y otros, 2022", "Ensayo: subir peso o subir repeticiones", "https://doi.org/10.7717/peerj.14142"),
    KOTARSKY("Kotarsky y otros, 2018", "Ensayo: flexiones progresivas o press de banca", "https://pubmed.ncbi.nlm.nih.gov/29466268/"),
    KIKUCHI("Kikuchi y Nakazato, 2017", "Ensayo: flexiones o press de banca con poco peso", "https://pmc.ncbi.nlm.nih.gov/articles/PMC5812864"),
    SCHUMANN("Schumann y otros, 2022", "Metaanálisis sobre combinar cardio y fuerza", "https://doi.org/10.1007/s40279-021-01587-7"),
    LUNDBERG("Lundberg y otros, 2022", "Metaanálisis sobre cardio y fibras musculares", "https://doi.org/10.1007/s40279-022-01688-x"),
    KEATING("Keating y otros, 2017", "Metaanálisis: intervalos o cardio continuo", "https://pubmed.ncbi.nlm.nih.gov/28513103/"),
    HIIT23("Metaanálisis de 2023", "Intervalos y cardio continuo en la grasa corporal", "https://pmc.ncbi.nlm.nih.gov/articles/PMC10624584/"),
    MORTON("Morton y otros, 2018", "Metaanálisis: proteína y fuerza, 49 estudios", "https://pubmed.ncbi.nlm.nih.gov/28698222/"),
    NUNES("Nunes y otros, 2022", "Metaanálisis: proteína en adultos sanos", "https://pmc.ncbi.nlm.nih.gov/articles/PMC8978023/"),
    ANTONIO("Antonio y otros, 2021", "Revisión: mitos sobre la creatina", "https://pmc.ncbi.nlm.nih.gov/articles/PMC7871530/"),
    KREIDER("Sociedad Internacional de Nutrición Deportiva, 2017", "Seguridad y eficacia de la creatina", "https://pmc.ncbi.nlm.nih.gov/articles/PMC5469049/"),
    GRGIC("Grgic, 2022", "Metaanálisis: dosis bajas de cafeína", "https://pubmed.ncbi.nlm.nih.gov/35203046/"),
    CAFFEINE("Metaanálisis de 2024", "Cafeína, fuerza y resistencia", "https://pmc.ncbi.nlm.nih.gov/articles/PMC11336343/"),
    CRAVEN("Craven y otros, 2022", "Metaanálisis: dormir poco y rendimiento", "https://doi.org/10.1007/s40279-022-01706-y"),
    DUPUY("Dupuy y otros, 2018", "Metaanálisis: técnicas de recuperación", "https://doi.org/10.3389/fphys.2018.00403"),
    STRETCH("Chaabene y otros, 2019", "Revisión: estirar antes de hacer fuerza", "https://pmc.ncbi.nlm.nih.gov/articles/PMC6895680/"),
    DELPHI("Consenso internacional de expertos, 2025", "Recomendaciones sobre estiramientos", "https://pmc.ncbi.nlm.nih.gov/articles/PMC12305623/"),
    INJURY("Revisión de revisiones, 2021", "Prevención de lesiones deportivas", "https://pmc.ncbi.nlm.nih.gov/articles/PMC8558815/"),
    FRADKIN("Fradkin y otros, 2010", "Metaanálisis: calentamiento y rendimiento", "https://doi.org/10.1519/JSC.0b013e3181c643a0"),
    SPOT("Ensayo de 2023", "Abdominales de larga duración y grasa local, 16 personas", "https://pmc.ncbi.nlm.nih.gov/articles/PMC10680576/"),
    SPIERING("Spiering y otros, 2021", "Revisión: dosis mínima para mantenerse", "https://pubmed.ncbi.nlm.nih.gov/33629972/"),
    IVERSEN("Iversen y otros, 2021", "Revisión: entrenar con poco tiempo", "https://pmc.ncbi.nlm.nih.gov/articles/PMC8449772/"),
    COLEMAN("Coleman y otros, 2024", "Ensayo: una semana de descarga", "https://pmc.ncbi.nlm.nih.gov/articles/PMC10809978/"),
    BELL("Bell y otros, 2023", "Consenso de entrenadores sobre la descarga", "https://doi.org/10.1186/s40798-023-00633-0"),
    CYCLE("Ensayo de 2026", "Ciclo menstrual y entrenamiento de fuerza", "https://pmc.ncbi.nlm.nih.gov/articles/PMC13561106/"),
}

/** Qué tan firme es lo que se sabe. Se muestra siempre: no todo lo que se repite en el gimnasio está probado. */
enum class Evidence(val label: String, val sub: String) {
    SOLID("Evidencia sólida", "Lo respaldan normas o varias revisiones"),
    MODERATE("Evidencia moderada", "Los estudios apuntan en la misma dirección, con límites"),
    LIMITED("Evidencia limitada", "Hay pocos estudios o no coinciden"),
}

/** Lo que Pudo sabe de un tema: la respuesta, cómo usarla y en qué se apoya. */
class Fact(val topic: String, val question: String, val says: String, val use: String, val evidence: Evidence, vararg val sources: Source)

object Science {
    val facts: List<Fact> = listOf(
        Fact("K_VOLUME", "¿Cuántas series por músculo?", "Para ganar músculo, la referencia es llegar a unas 10 series por semana en cada grupo muscular. Hacer más suele dar algo más, y hacer menos también sirve, sobre todo al empezar.",
            "Sube gradualmente: una o dos series por semana, si te recuperas bien.", Evidence.SOLID, Source.ACSM, Source.CURRIER),
        Fact("K_FREQUENCY", "¿Cuántas veces por semana?", "Trabaja cada grupo muscular al menos 2 veces por semana. Para ganar músculo importa más el total de series semanales que en cuántos días las repartes.",
            "Con 2 o 3 días de cuerpo completo ya cumples.", Evidence.SOLID, Source.ACSM, Source.WHO),
        Fact("K_REPS", "¿Cuántas repeticiones conviene hacer?", "Depende de la meta. Para fuerza máxima rinden más los pesos altos, cerca del 80 % de lo máximo que levantas, con 2 o 3 series. Para ganar músculo sirve un rango amplio, con peso alto o bajo, si la serie termina exigente.",
            "Entre 6 y 15 repeticiones es un punto práctico para casi todo.", Evidence.SOLID, Source.ACSM, Source.CURRIER),
        Fact("K_FAILURE", "¿Hay que llegar al fallo?", "No hace falta. Terminar con 1 o 2 repeticiones guardadas da un crecimiento parecido a llegar al fallo, y cansa menos.",
            "Para la serie cuando sientas que te quedan 1 o 2 repeticiones buenas.", Evidence.SOLID, Source.ACSM, Source.REFALO, Source.REFALO24),
        Fact("K_REST", "¿Cuánto descanso entre series?", "Para ganar músculo, descansar más de 60 segundos da una pequeña ventaja. Pasados los 90 segundos casi no se ven diferencias.",
            "Usa 60 a 90 segundos en ejercicios pequeños y 2 minutos o más en los pesados, si te falta el aire.", Evidence.MODERATE, Source.SINGER, Source.ACSM),
        Fact("K_PROGRESS", "¿Cómo progreso?", "Puedes subir el peso o hacer más repeticiones con el mismo: en los estudios, las dos formas dieron resultados parecidos. Lo que cuenta es que el esfuerzo siga siendo exigente.",
            "Cuando completes todas las repeticiones en dos sesiones, sube un poco el peso o suma repeticiones.", Evidence.MODERATE, Source.PLOTKIN, Source.ACSM),
        Fact("K_RANGE", "¿Recorrido completo o parcial?", "Para ganar fuerza conviene el recorrido completo: bajar y subir todo lo que puedas con control.",
            "Si para bajar más pierdes la postura, usa menos peso.", Evidence.MODERATE, Source.ACSM),
        Fact("K_MACHINES", "¿Máquinas o pesos libres?", "Las dos sirven. Al comparar máquinas con pesos libres no aparece una ventaja clara para la fuerza ni para el músculo.",
            "Elige lo que puedas hacer con buena técnica y mantener en el tiempo.", Evidence.SOLID, Source.ACSM),
        Fact("K_BODYWEIGHT", "¿La calistenia sirve?", "Sí. En dos estudios pequeños, las flexiones dieron mejoras de fuerza comparables a las del press de banca. La clave fue pasar a versiones más difíciles a medida que se volvían fáciles.",
            "Cuando una versión te quede cómoda, sube un escalón en lugar de sumar repeticiones sin fin.", Evidence.MODERATE, Source.KOTARSKY, Source.KIKUCHI, Source.ACSM),
        Fact("K_HOME", "¿Entrenar en casa sirve?", "Sí. Entrenar en casa y con bandas mejora la fuerza frente a no entrenar. Lo importante es que el ejercicio te exija y avance con el tiempo.",
            "Si ya no te cuesta, usa una versión más difícil, una banda más dura o una pausa abajo.", Evidence.MODERATE, Source.ACSM),
        Fact("K_CARDIO_MUSCLE", "¿El cardio quita músculo?", "En general, no. Combinar cardio y fuerza no frena el tamaño del músculo ni la fuerza máxima en la mayoría de las personas. Sí puede quitar algo de potencia, y un metaanálisis vio un efecto pequeño en las fibras.",
            "Si tu meta es la fuerza o el salto, haz la fuerza primero o sepáralos en el día.", Evidence.MODERATE, Source.SCHUMANN, Source.LUNDBERG),
        Fact("K_CARDIO_DOSE", "¿Cuánto cardio a la semana?", "Para la salud se recomiendan entre 150 y 300 minutos semanales de actividad moderada, o entre 75 y 150 de intensa. Además, fuerza 2 o más días por semana.",
            "Caminar rápido cuenta. Y algo siempre es mejor que nada.", Evidence.SOLID, Source.WHO),
        Fact("K_HIIT", "¿Intervalos o cardio continuo?", "Para la grasa corporal dan resultados parecidos. Los intervalos suelen mejorar un poco más la capacidad aeróbica.",
            "Elige el que vayas a repetir. Si recién empiezas, comienza con cardio continuo y suave.", Evidence.SOLID, Source.KEATING, Source.HIIT23),
        Fact("K_PROTEIN", "¿Cuánta proteína necesito?", "Si entrenas fuerza, el beneficio deja de crecer cerca de 1,6 gramos de proteína por kilo de peso al día. Es una referencia para adultos sanos, no una obligación.",
            "Pon una porción en cada comida: huevos, legumbres, pescado, pollo o lácteos.", Evidence.SOLID, Source.MORTON, Source.NUNES),
        Fact("K_CREATINE", "¿La creatina funciona?", "Es uno de los suplementos con más respaldo para esfuerzos cortos e intensos. En personas sanas y en las dosis recomendadas, los estudios no muestran daño a los riñones. No es necesaria para avanzar.",
            "Consulta antes si tienes una enfermedad renal, estás embarazada, tomas medicamentos o eres menor de 18.", Evidence.SOLID, Source.KREIDER, Source.ANTONIO),
        Fact("K_CAFFEINE", "¿El café mejora el entrenamiento?", "La cafeína mejora un poco la fuerza y la resistencia, incluso en dosis bajas. El efecto cambia de una persona a otra.",
            "Evítala si entrenas tarde, porque te puede quitar sueño. Con presión alta, problemas del corazón o embarazo, consulta antes.", Evidence.SOLID, Source.CAFFEINE, Source.GRGIC),
        Fact("K_SLEEP", "¿Dormir poco afecta?", "Sí. Una mala noche baja el rendimiento, sobre todo en resistencia y al entrenar por la tarde. En fuerza el efecto es menor.",
            "Tras una mala noche puedes entrenar, pero baja la exigencia y prioriza la técnica.", Evidence.MODERATE, Source.CRAVEN),
        Fact("K_SORENESS", "¿Sin dolor no hay resultados?", "Las agujetas no son la meta ni miden si el entrenamiento sirvió: aparecen más cuando haces algo nuevo. Moverte suave y los masajes ayudan a aliviarlas.",
            "Si el dolor es punzante, está en una articulación o no cede, para y consúltalo.", Evidence.MODERATE, Source.DUPUY),
        Fact("K_STRETCH", "¿Estirar antes de entrenar?", "Un estiramiento corto, de hasta 60 segundos por músculo y dentro de un buen calentamiento, casi no afecta. Sostenerlo más tiempo resta algo de fuerza. Como prevención general de lesiones, los expertos no lo recomiendan.",
            "Antes, calienta con movimiento. Deja los estiramientos largos para el final o para otro momento.", Evidence.SOLID, Source.STRETCH, Source.DELPHI),
        Fact("K_INJURY", "¿Cómo evito lesiones?", "Entrenar fuerza es de lo que más reduce las lesiones deportivas. También ayudan los ejercicios de equilibrio y control.",
            "Sube la carga gradualmente y no te saltes la técnica cuando estés cansado.", Evidence.SOLID, Source.INJURY),
        Fact("K_WARMUP", "¿Sirve calentar?", "Sí: en la mayoría de los estudios, calentar mejoró el rendimiento.",
            "Unos minutos de movimiento suave y luego una o dos series livianas del primer ejercicio.", Evidence.MODERATE, Source.FRADKIN),
        Fact("K_SPOT", "¿Los abdominales queman la grasa del abdomen?", "No cuentes con eso. Hay un estudio pequeño que vio algo de pérdida local, pero con mucho volumen y 16 personas. Lo que mejor funciona es el conjunto: moverte más, entrenar fuerza y comer bien.",
            "Haz abdominales para tener un tronco fuerte, no para elegir de dónde bajar.", Evidence.LIMITED, Source.SPOT),
        Fact("K_DETRAIN", "¿Cuánto tardo en perder lo ganado?", "Menos de 3 semanas sin entrenar cambian poco. Y para mantener fuerza y músculo puede bastar con una sesión semanal, si conservas el peso que usas.",
            "En semanas difíciles, haz una sola sesión corta: mantiene lo que lograste.", Evidence.MODERATE, Source.SPIERING, Source.IVERSEN),
        Fact("K_DELOAD", "¿Necesito una semana de descarga?", "No es obligatoria. En un estudio, parar una semana a mitad del programa no cambió el músculo y quedó un poco por debajo en fuerza. Los entrenadores la usan cuando se acumula cansancio.",
            "Si llevas semanas rindiendo menos, baja series unos días en lugar de parar del todo.", Evidence.LIMITED, Source.COLEMAN, Source.BELL),
        Fact("K_PERIOD", "¿Sirve periodizar?", "No se ve una ventaja clara de los programas periodizados sobre los que no lo son, cuando el trabajo total es parecido.",
            "Un plan simple que avanza y que puedas sostener vale más que uno complicado.", Evidence.MODERATE, Source.ACSM),
        Fact("K_TEMPO", "¿Bajar lento hace crecer más?", "La velocidad y el tiempo bajo tensión no cambian de forma clara la fuerza ni el músculo.",
            "Baja con control y sube con intención. No hace falta contar segundos.", Evidence.MODERATE, Source.ACSM),
        Fact("K_POWER", "¿Cómo gano potencia y salto?", "Para la potencia conviene un peso moderado, entre 30 y 70 % de tu máximo, movido lo más rápido posible y con pocas repeticiones, sin llegar cansado.",
            "Hazlo al inicio de la sesión y descansa bien entre series.", Evidence.MODERATE, Source.ACSM),
        Fact("K_TIME", "¿Y si tengo poco tiempo?", "Con poco tiempo rinden más los ejercicios que mueven varios músculos a la vez: uno de piernas, uno de empuje y uno de tirón. Una sola sesión semanal ya mejora la fuerza de quien empieza.",
            "Junta ejercicios de zonas distintas y descansa mientras trabaja la otra.", Evidence.MODERATE, Source.IVERSEN),
        Fact("K_HOUR", "¿A qué hora conviene entrenar?", "La hora del día no cambia lo que ganas de fuerza.",
            "La mejor hora es la que puedas repetir todas las semanas.", Evidence.MODERATE, Source.ACSM),
        Fact("K_ORDER", "¿Qué ejercicio va primero?", "Lo que más quieres mejorar va al principio, cuando estás descansado. Para la fuerza, el orden sí importa.",
            "Deja los ejercicios pequeños y el cardio para el final.", Evidence.SOLID, Source.ACSM),
        Fact("K_AGE", "¿Se puede empezar a cualquier edad?", "Sí. Entrenar fuerza mejora la velocidad al caminar, el equilibrio y levantarse de una silla, y es seguro para adultos sanos de todas las edades.",
            "Empieza con lo que puedas hacer bien y sube gradualmente. Si tienes una enfermedad, confírmalo con tu médico.", Evidence.SOLID, Source.ACSM, Source.WHO),
        Fact("K_CYCLE", "¿El ciclo menstrual cambia el entrenamiento?", "Los estudios no muestran que convenga cambiar el plan según la fase: la fuerza y el músculo mejoran igual.",
            "Guíate por cómo te sientes ese día y ajusta la exigencia si lo necesitas.", Evidence.MODERATE, Source.CYCLE),
    )
    private val byTopic by lazy { facts.associateBy { it.topic } }
    fun get(topic: String): Fact? = byTopic[topic]

    /** Lo mismo, mirado en tu caso: solo agrega algo si hay un dato tuyo que lo cambia. */
    fun forYou(f: Fact, c: CoachContext): String? {
        val p = c.profile; val plan = c.plan
        return when (f.topic) {
            "K_VOLUME", "K_FREQUENCY" -> plan?.let { PlanReview.of(it, p).volumeLine() }
            "K_REST" -> plan?.days.orEmpty().flatMap { it.main }.filter { it.sets > 1 }.map { it.restSeconds }.takeIf { it.isNotEmpty() }?.let { "Tu rutina usa ${if (it.min() == it.max()) "${it.min()}" else "entre ${it.min()} y ${it.max()}"} segundos." }
            "K_CARDIO_DOSE" -> plan?.let { PlanReview.of(it, p).cardioLine() }
            "K_PROTEIN" -> if (p.age < 18) "Aún no cumples 18: la cantidad para ti la define un nutricionista." else if (Condition.DIABETES in p.conditions || p.medicalRestriction || Condition.PREGNANCY in p.conditions) "En tu caso, la cantidad la define tu médico o un nutricionista." else "Con una enfermedad renal, la cantidad la define tu médico."
            "K_POWER", "K_HIIT" -> if (p.gentleOnly || p.noImpact) "En tu caso, sin saltos ni esfuerzos máximos: así está armada tu rutina." else null
            else -> null
        }
    }
}
