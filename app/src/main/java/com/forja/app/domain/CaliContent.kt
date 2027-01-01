package com.forja.app.domain

import com.forja.app.data.Equipment
import com.forja.app.data.ExerciseLibrary
import com.forja.app.data.Level
import com.forja.app.data.PlannedExercise
import com.forja.app.data.Profile
import com.forja.app.data.RoutineDay

/** "3x8" son 3 series de 8; "3x20s", de 20 segundos. */
private fun dose(text: String): List<PlannedExercise> = text.trim().split(Regex("\\s+")).filter { it.isNotBlank() }.map { w ->
    val (id, d, rest) = w.split(":").let { Triple(it[0], it.getOrElse(1) { "1x30s" }, it.getOrNull(2)?.toInt()) }
    val (sets, n) = d.split("x"); val timed = n.endsWith("s"); val v = n.removeSuffix("s").toInt()
    PlannedExercise(id, sets.toInt(), reps = if (timed) 0 else v, seconds = if (timed) v else 0, restSeconds = rest ?: 60, note = if (id in CaliTips.sides) "Por cada lado." else "")
}

// ─────────────────────────── Metas ───────────────────────────

/** Algo que conviene poder hacer antes de ir por la habilidad. */
data class Need(val id: String, val amount: Int, val timed: Boolean = false) {
    val text: String get() = "${ExerciseLibrary.get(id)?.name ?: id}: ${if (timed) "$amount segundos" else "$amount seguidas"}"
}

/** Una habilidad que se persigue: qué necesitas antes, qué entrenar y en qué fijarte. */
data class Skill(
    val id: String, val name: String, val about: String, val target: String, val level: Level, val done: String,
    val ladders: List<String>, val needs: List<Need>, private val plan: String, val tips: List<String>,
) {
    val work: List<PlannedExercise> by lazy { dose(plan) }
    fun day(): RoutineDay = CaliRoutines.build("Camino a ${name.replaceFirstChar { it.lowercase() }}", "Habilidad", CaliRoutines.warm, work, CaliRoutines.calm)
}

enum class Ready { YES, NO, UNKNOWN }

object Skills {
    private fun n(id: String, v: Int) = Need(id, v); private fun s(id: String, v: Int) = Need(id, v, true)
    val all = listOf(
        Skill("pushup", "Primera flexión completa", "Pecho al suelo y cuerpo en línea, sin apoyar las rodillas.", "pushup", Level.BEGINNER, "logró su primera flexión completa.",
            listOf("push", "core"), listOf(n("incline_pushup", 12), s("plank", 20)), "incline_pushup:3x8:90 r-knee-push-ups:3x6:90 plank:3x20s:60",
            listOf("Baja la altura del apoyo cada vez que completes 12: pared, mesa, silla, escalón, suelo.", "Practica también solo la bajada, contando hasta 4, y súbete con las rodillas.", "Aprieta glúteos y abdomen: si la cadera se hunde, el apoyo todavía debe estar más alto.")),
        Skill("pullup", "Primera dominada", "Del cuelgue hasta pasar la barbilla sobre la barra, sin impulso.", "r-chin-ups", Level.BEGINNER, "logró su primera dominada.",
            listOf("pull"), listOf(s("r-dead-hang", 30), n("r-inverted-row", 10)), "r-scapular-pull-ups:3x6:90 r-negative-pull-ups:4x3:120 r-inverted-row:3x8:90 r-dead-hang:2x20s:60",
            listOf("Las bajadas lentas son tu mejor herramienta: sube con una silla y baja en 4 o 5 segundos.", "Con las palmas hacia ti suele salir antes, porque ayuda más el bíceps.", "Pocas repeticiones, muy buenas y con descanso largo rinden más que llegar agotado.")),
        Skill("dip", "Primer fondo en paralelas", "Bajar hasta que el codo llegue cerca de 90 grados y subir.", "r-dips", Level.BEGINNER, "logró su primer fondo en paralelas.",
            listOf("dip", "push"), listOf(n("chair_dips", 12), s("r-triceps-dip-hold-bars", 15)), "r-triceps-dip-hold-bars:3x12s:90 chair_dips:3x8:90 incline_pushup:3x10:60",
            listOf("Primero domina el sostén arriba, con los hombros lejos de las orejas.", "Después entra con bajadas lentas y ayúdate con los pies para subir.", "Si sientes un pinchazo en la parte de adelante del hombro, baja menos recorrido.")),
        Skill("pistol", "Sentadilla a una pierna", "Bajar y subir con una sola pierna, la otra estirada al frente.", "r-pistol-squat", Level.INTERMEDIATE, "logró su primera sentadilla a una pierna.",
            listOf("leg", "calf"), listOf(n("bulgarian_split", 12), n("r-cossack-squat", 8)), "ankle_mobility:2x8:30 bulgarian_split:3x8:90 r-cossack-squat:3x6:90 r-shrimp-squat:3x3:120",
            listOf("Muchas veces lo que falta es tobillo, no fuerza: trabaja la movilidad en cada sesión.", "Siéntate en una silla con una pierna y baja la altura de a poco.", "Sostén un peso liviano al frente: hace contrapeso y ayuda al equilibrio.")),
        Skill("handstand", "Parada de manos", "Sostenerte sobre las manos, primero con la pared y después libre.", "r-handstand-hold", Level.INTERMEDIATE, "logró su parada de manos.",
            listOf("handstand", "core"), listOf(n("pike_pushup", 10), s("plank", 45)), "r-kneeling-wrist-stretch:2x30s:20 pike_pushup:3x6:90 r-handstand-hold:5x12s:90 hollow_hold:3x20s:60",
            listOf("De cara a la pared se aprende mejor la línea recta que de espalda.", "Practica corto y seguido: 10 minutos varios días rinden más que una sesión larga.", "Aprende a salir de lado antes de alejarte de la pared, y despeja el espacio.")),
        Skill("hspu", "Flexión en parada de manos", "Bajar la cabeza al suelo y volver a estirar los brazos.", "r-handstand-push-ups", Level.ADVANCED, "logró su primera flexión en parada de manos.",
            listOf("handstand", "push"), listOf(s("r-handstand-hold", 30), n("pike_pushup", 12)), "r-handstand-hold:3x20s:90 r-handstand-push-ups:4x2:150 pike_pushup:3x8:90 r-decline-push-up:3x8:90",
            listOf("Sube los pies a una silla en la flexión en pica para acercarte al peso real.", "Pon un cojín delgado y parte con bajadas lentas a un recorrido corto.", "Cabeza y manos forman un triángulo: no bajes la cabeza entre las manos.")),
        Skill("lsit", "L-sit", "Sostenerte con las piernas estiradas al frente, en ángulo recto.", "r-l-sit", Level.INTERMEDIATE, "logró su L-sit.",
            listOf("lsit", "core"), listOf(s("r-hanging-tuck-hold", 20), s("r-triceps-dip-hold-bars", 20)), "r-hanging-tuck-hold:3x12s:90 r-hanging-l-sit:4x6s:90 r-lying-leg-raise:3x10:60 r-seated-forward-fold:2x30s:20",
            listOf("Empuja el suelo y aleja los hombros de las orejas antes de levantar los pies.", "Parte con las rodillas recogidas, después estira una pierna y luego la otra.", "Si te dan calambres en el muslo, es normal al principio: suelta, respira y repite.")),
        Skill("dragon", "Dragon flag", "Bajar el cuerpo recto apoyando solo la espalda alta.", "r-dragon-flag", Level.ADVANCED, "logró su primer dragon flag.",
            listOf("lever", "core"), listOf(s("hollow_hold", 40), n("r-lying-leg-raise", 15)), "hollow_hold:3x30s:60 r-dragon-flag:4x3:150 r-lying-leg-raise:3x12:60",
            listOf("Comienza con las rodillas al pecho y estíralas a medida que lo controles.", "Solo cuenta la parte que bajas con la cadera firme: si se quiebra, ahí termina.", "Apoya los hombros, nunca el cuello.")),
        Skill("nordic", "Curl nórdico", "Bajar el cuerpo recto desde las rodillas, frenando con los femorales.", "r-nordic-hamstring-curl", Level.ADVANCED, "logró su primer curl nórdico completo.",
            listOf("hinge"), listOf(n("r-single-leg-glute-bridge", 12), n("single_leg_rdl", 12)), "r-nordic-hamstring-curl:3x3:150 r-single-leg-glute-bridge:3x10:60 single_leg_rdl:3x10:60",
            listOf("Necesitas algo que sujete muy bien los tobillos.", "Baja tan lento como puedas y vuelve ayudándote con las manos.", "Deja bastante dolor muscular los primeros días: parte con pocas repeticiones.")),
        Skill("muscleup", "Muscle-up", "Subir de la dominada al apoyo sobre la barra en un solo movimiento.", "r-muscle-ups", Level.ADVANCED, "logró su primer muscle-up.",
            listOf("pull", "dip"), listOf(n("r-pull-up", 10), n("r-straight-bar-dips", 8)), "r-pull-up:5x4:150 r-straight-bar-dips:4x6:120 r-negative-pull-ups:3x3:120 r-hanging-leg-raise:3x8:90",
            listOf("Practica dominadas rápidas llevando el pecho, no la barbilla, hacia la barra.", "Tira hacia atrás y luego rodea la barra: no subas en línea recta.", "Baja lento desde arriba pasando por la transición: ahí se aprende el giro.")),
        Skill("backlever", "Back lever", "Cuerpo horizontal bajo la barra, mirando al suelo.", "r-back-lever", Level.ADVANCED, "logró su back lever.",
            listOf("lever", "dip"), listOf(n("r-dips", 10), s("r-dead-hang", 45)), "r-hanging-pike:4x8s:120 r-back-lever:4x1:180 r-dips:3x8:120 superman:3x10:60",
            listOf("Hombros y codos necesitan meses para adaptarse: sube de a poco y sin dolor.", "Parte con las rodillas recogidas y ábrelas por etapas.", "Mantén los brazos estirados y los glúteos apretados.")),
        Skill("frontlever", "Front lever", "Cuerpo horizontal bajo la barra, mirando al techo.", "r-front-lever", Level.ADVANCED, "logró su front lever.",
            listOf("lever", "pull"), listOf(n("r-pull-up", 10), s("hollow_hold", 45)), "r-front-lever:5x1:180 r-pull-up:4x6:120 r-dragon-flag:3x4:120 hollow_hold:3x30s:60",
            listOf("Recoge las rodillas, luego una pierna, luego abiertas y al final juntas.", "Empuja la barra hacia la cadera con los brazos estirados.", "Las dominadas solas no bastan: dedícale series propias, cortas y frescas.")),
        Skill("planche", "Planche", "Cuerpo horizontal sobre las manos, sin apoyar los pies.", "r-planche", Level.ADVANCED, "logró su planche.",
            listOf("planche", "push"), listOf(n("pushup", 25), s("r-crow-pose", 20)), "r-kneeling-wrist-stretch:2x30s:20 r-planche-lean-floor:4x6:120 r-crow-pose:4x15s:90 r-pseudo-planche-push-ups:4x5:120",
            listOf("Es de las más largas: suele tomar años. Celebra cada inclinación nueva.", "Codos estirados y hombros adelantados a las manos, empujando el suelo.", "Cuida las muñecas: caliéntalas siempre y usa paralelas bajas si te molestan.")),
        Skill("flag", "Bandera humana", "Cuerpo horizontal sujeto a un poste.", "r-human-flag", Level.ADVANCED, "logró la bandera humana.",
            listOf("side", "pull"), listOf(s("side_plank", 45), n("r-pull-up", 8)), "r-side-plank-leg-lift-hold:3x20s:60 r-human-flag:5x1:180 r-pull-up:3x6:120 r-supine-windshield-wipers:3x8:60",
            listOf("El brazo de abajo empuja y el de arriba tira: los dos estirados.", "Entrena con las rodillas recogidas antes de estirarte.", "Trabaja los dos lados, aunque uno te salga mejor.")),
    )
    fun get(id: String): Skill? = all.firstOrNull { it.id == id }

    /** ¿Ya tienes esto? Solo lo sabe si registraste ese escalón; si no, hay que probarlo. */
    fun ready(need: Need, p: Profile): Ready {
        val l = Calisthenics.ladders.firstOrNull { l -> l.id in p.skills && l.steps.any { it.id == need.id } } ?: return Ready.UNKNOWN
        return if (p.skills.getValue(l.id) > l.steps.indexOfFirst { it.id == need.id }) Ready.YES else Ready.NO
    }

    /** Por salud, equipo o edad, si esta meta tiene sentido para ti. */
    fun fits(s: Skill, p: Profile): Boolean = Calisthenics.ladders.firstNotNullOfOrNull { l -> l.steps.firstOrNull { it.id == s.target } }?.let { Calisthenics.canDo(it, p) } ?: false
}

// ─────────────────────────── Rutinas listas ───────────────────────────

data class CaliRoutine(val id: String, val name: String, val about: String, val level: Level, val bar: Boolean, val focus: String, private val warm: String, private val main: String, private val cool: String) {
    val day: RoutineDay by lazy { CaliRoutines.build(name, focus, warm, dose(main), cool) }
}

object CaliRoutines {
    internal const val warm = "hip_circles:1x40s high_knees_march:1x60s r-kneeling-wrist-stretch:1x30s"
    private const val warmLegs = "hip_circles:1x40s ankle_mobility:1x40s high_knees_march:1x60s"
    private const val warmBar = "high_knees_march:1x60s thoracic_rotation:1x40s r-dead-hang:1x15s"
    internal const val calm = "r-childs-pose:1x40s chest_stretch:1x30s r-kneeling-wrist-stretch:1x30s"
    private const val calmLegs = "hamstring_stretch:1x40s hip_flexor_stretch:1x40s r-pigeon-stretch:1x40s"
    private const val calmBar = "r-childs-pose:1x40s chest_stretch:1x40s r-puppy-pose:1x40s"

    internal fun build(name: String, focus: String, warm: String, main: List<PlannedExercise>, cool: String): RoutineDay {
        val d = RoutineDay(name, focus, 1, dose(warm), main, dose(cool), 0)
        return d.copy(estimatedMinutes = minutes(d))
    }
    private fun minutes(d: RoutineDay) = ((d.warmup + d.main + d.cooldown).sumOf { it.sets * (if (it.seconds > 0) it.seconds else it.reps * 4) * (if (it.note.isNotBlank()) 2 else 1) + it.sets * it.restSeconds.coerceAtMost(150) * (if (it in d.main) 1 else 0) } / 60.0).let { Math.round(it / 5).toInt() * 5 }.coerceAtLeast(5)

    /** Sesión corta para practicar un escalón, sin lo que no puedas hacer. */
    fun practice(name: String, focus: String, main: List<PlannedExercise>, p: Profile): RoutineDay = fit(build(name, focus, warm, main, calm), p).first

    private fun r(id: String, name: String, about: String, level: Level, bar: Boolean, focus: String, warm: String, main: String, cool: String) = CaliRoutine(id, name, about, level, bar, focus, warm, main, cool)
    private val L1 = Level.BEGINNER; private val L2 = Level.INTERMEDIATE; private val L3 = Level.ADVANCED

    val all = listOf(
        r("primeros", "Primeros pasos", "Cinco movimientos básicos para aprender la técnica sin prisa.", L1, false, "Cuerpo completo", warm,
            "incline_pushup:3x8 chair_squat:3x10 glute_bridge:3x12 bird_dog:2x8:45 plank:3x20s:45", calm),
        r("doce", "Corta y completa", "Para el día en que no alcanza el tiempo. Una vuelta también cuenta.", L1, false, "Cuerpo completo", "high_knees_march:1x60s",
            "squat:2x12:30 incline_pushup:2x10:30 glute_bridge:2x12:30 plank:2x25s:30", "r-childs-pose:1x30s"),
        r("silencio", "Sin saltos ni ruido", "Lenta y controlada, ideal para un departamento de noche.", L1, false, "Cuerpo completo", "cat_cow:1x40s hip_circles:1x40s",
            "split_squat:3x8 r-knee-push-ups:3x8 r-single-leg-glute-bridge:3x8 superman:3x10:45 dead_bug:3x8:45", calm),
        r("casa1", "Cuerpo completo en casa", "Empuje, piernas, glúteos y abdomen, sin implementos.", L1, false, "Cuerpo completo", warm,
            "squat:3x12 r-knee-push-ups:3x8 r-bodyweight-reverse-lunge:3x8 superman:3x10:45 r-reverse-tabletop-hold:2x20s:45 dead_bug:3x8:45", calm),
        r("casa2", "Casa, un paso más", "Más exigente, todavía sin implementos.", L2, false, "Cuerpo completo", warm,
            "bulgarian_split:3x8:75 pushup:4x8:75 pike_pushup:3x6:75 single_leg_rdl:3x10 r-reverse-plank:3x20s:45 hollow_hold:3x25s:45", calm),
        r("empuje", "Empuje sin equipo", "Pecho, hombros y tríceps con tres tipos de flexión.", L2, false, "Pecho, hombros y tríceps", warm,
            "pushup:4x10:75 pike_pushup:4x8:90 r-diamond-push-ups:3x8:75 r-spiderman-push-up:3x6 r-plank-knee-tuck:3x30s:45", calm),
        r("piernas", "Piernas sin pesas", "Una pierna a la vez, para que el peso del cuerpo alcance.", L2, false, "Piernas y glúteos", warmLegs,
            "bulgarian_split:4x8:90 r-cossack-squat:3x6:75 r-single-leg-glute-bridge:3x12 r-reverse-nordic-curl:3x6:75 r-single-leg-calf-raise:3x12:45 wall_sit:2x40s:45", calmLegs),
        r("potencia", "Saltos y potencia", "Pocas repeticiones, rápidas y con buen descanso.", L2, false, "Potencia", warmLegs,
            "jump_squat:4x6:90 r-plyo-push-up:4x5:90 r-plyo-lunge:3x6:90 mountain_climbers:3x30s:60 hollow_hold:3x20s:45", calmLegs),
        r("core1", "Abdomen para empezar", "Para sumar al final de cualquier día.", L1, false, "Abdomen", "cat_cow:1x40s",
            "dead_bug:3x8:30 plank:3x25s:30 side_plank:2x20s:30 r-reverse-crunches:2x10:30", "r-cobra-stretch:1x30s"),
        r("core2", "Abdomen de calistenia", "La base de las palancas y del dragon flag.", L3, false, "Abdomen", "cat_cow:1x40s r-kneeling-wrist-stretch:1x30s",
            "hollow_hold:4x30s:45 r-dragon-flag:4x3:120 r-side-plank-leg-lift-hold:3x20s:45 r-supine-windshield-wipers:3x8:60 r-v-sit:3x8:60", "r-cobra-stretch:1x40s"),
        r("manos", "Practicar la parada de manos", "Intentos cortos, para repetir varios días a la semana.", L2, false, "Equilibrio y hombros", "r-kneeling-wrist-stretch:2x30s r-downward-dog:1x40s",
            "r-handstand-hold:6x12s:75 pike_pushup:3x6:75 r-crow-pose:3x12s:60", "r-childs-pose:1x40s r-kneeling-wrist-stretch:1x30s"),
        r("movilidad", "Movilidad para calistenia", "Muñecas, hombros, caderas y tobillos. Sirve en un día de descanso.", L1, false, "Movilidad", "cat_cow:1x60s",
            "r-kneeling-wrist-stretch:2x30s:10 r-deep-squat-hold:2x40s:20 r-worlds-greatest-stretch:2x40s:10 r-puppy-pose:2x40s:10 r-downward-dog:2x40s:10 r-thoracic-bridge:2x5:30", "r-childs-pose:1x60s"),
        r("barra1", "Tu primera barra", "Aprender a colgarte, tirar y bajar con control.", L1, true, "Espalda y agarre", warmBar,
            "r-scapular-pull-ups:3x6:75 r-inverted-row:3x8:90 r-negative-pull-ups:3x3:120 r-hanging-knee-raise:3x6:75 r-dead-hang:2x20s:60", calmBar),
        r("parque", "Parque completo", "Barra, paralelas y suelo: todo el cuerpo en una sesión.", L2, true, "Cuerpo completo", warmBar,
            "r-chin-ups:4x5:120 r-dips:4x6:120 bulgarian_split:3x10:90 pushup:3x10:75 r-hanging-knee-raise:3x8:75", calmBar),
        r("parque1", "Parque para empezar", "La misma idea, con versiones accesibles.", L1, true, "Cuerpo completo", warmBar,
            "r-inverted-row:3x6:90 incline_pushup:3x10:75 squat:3x12:60 r-triceps-dip-hold-bars:3x10s:75 r-negative-pull-ups:3x3:120", calmBar),
        r("tiron", "Tirón", "Espalda y bíceps con cuatro agarres.", L2, true, "Espalda y bíceps", warmBar,
            "r-pull-up:4x5:120 r-chin-ups:3x5:120 r-inverted-row:3x10:90 r-hanging-leg-raise:3x6:75 r-flexed-arm-hang:2x12s:60", calmBar),
        r("paralelas", "Empuje con paralelas", "Fondos y flexiones para pecho y tríceps.", L2, true, "Pecho y tríceps", warm,
            "r-dips:4x8:120 r-decline-push-up:3x10:90 pike_pushup:3x8:90 r-triceps-dip-hold-bars:3x20s:60 r-close-grip-push-ups:2x10:60", calm),
        r("torso", "Torso completo", "Alterna tirar y empujar para aprovechar el descanso.", L2, true, "Espalda, pecho y hombros", warmBar,
            "r-chin-ups:4x5:90 pushup:4x10:60 r-inverted-row:3x10:75 pike_pushup:3x8:75 r-hanging-knee-raise:3x10:60", calmBar),
        r("escalera", "Volumen de dominadas", "Muchas series cortas, lejos del fallo, para sumar repeticiones limpias.", L2, true, "Espalda", warmBar,
            "r-pull-up:8x3:75 r-scapular-pull-ups:3x8:60 r-dead-hang:3x30s:60", calmBar),
        r("fuerza", "Fuerza en la barra", "Versiones difíciles, pocas repeticiones y descansos largos.", L3, true, "Fuerza", warmBar,
            "r-archer-pull-ups:4x4:150 r-straight-bar-dips:4x6:150 r-pseudo-planche-push-ups:3x6:120 r-toes-to-bar:3x6:90 r-l-sit:4x8s:75", calmBar),
        r("muscle", "Camino al muscle-up", "Tirón rápido, fondos en barra y bajadas lentas.", L3, true, "Fuerza y potencia", warmBar,
            "r-pull-up:5x4:150 r-straight-bar-dips:4x6:120 r-pause-pull-up:3x4:120 r-toes-to-bar:3x6:90", calmBar),
        r("estatica", "Palancas y L-sit", "Sostenes cortos, con calma entre series.", L3, true, "Fuerza estática", warmBar,
            "r-front-lever:5x1:150 r-l-sit:5x8s:90 r-planche-lean-floor:4x6:120 r-dragon-flag:3x4:120", calmBar),
    )
    fun get(id: String): CaliRoutine? = all.firstOrNull { it.id == id }

    /**
     * La rutina a tu medida: lo que no puedes hacer por equipo o por salud cambia por un escalón accesible de la misma escalera, o sale.
     * Devuelve también qué cambió, para decírtelo. Sin [checkGear] solo mira la salud: sirve para la rutina que te mandó otra persona.
     */
    fun fit(day: RoutineDay, p: Profile, checkGear: Boolean = true): Pair<RoutineDay, List<String>> {
        val notes = mutableListOf<String>()
        fun ok(pe: PlannedExercise): Boolean {
            val ex = ExerciseLibrary.get(pe.exerciseId) ?: return false
            val gear = !checkGear || ex.equipment == Equipment.NONE || Equipment.GYM in p.equipment || (Equipment.BAR in p.equipment && ex.id in Calisthenics.barMoves) || (ex.equipment != Equipment.GYM && ex.equipment in p.equipment)
            return gear && ex.avoidIf.none { it in p.conditions } && !(ex.impact && p.noImpact) && !((p.gentleOnly || p.age >= 65) && ex.difficulty >= 3)
        }
        val used = mutableSetOf<String>()
        val main = day.main.mapNotNull { pe ->
            val name = ExerciseLibrary.get(pe.exerciseId)?.name ?: return@mapNotNull null
            if (ok(pe)) return@mapNotNull pe.takeIf { used.add(pe.exerciseId) }
            val at = Calisthenics.find(pe.exerciseId)
            val to = at?.let { (l, i) -> (i downTo 0).map { l.steps[it] }.firstOrNull { it.id !in used && day.main.none { o -> o.exerciseId == it.id } && Calisthenics.canDo(it, p) } }
            if (to == null) { notes += "Quité $name."; null }
            else { used += to.id; notes += "Cambié $name por ${to.exercise!!.name}."; PlannedExercise(to.id, pe.sets, if (to.timed) 0 else to.from, if (to.timed) to.from else 0, pe.restSeconds, if (to.id in CaliTips.sides) "Por cada lado." else "") }
        }
        val d = day.copy(warmup = day.warmup.filter(::ok), main = main, cooldown = day.cooldown.filter(::ok))
        return (if (notes.isEmpty() && d.warmup == day.warmup && d.cooldown == day.cooldown) day else d.copy(estimatedMinutes = minutes(d))) to notes
    }
}

// ─────────────────────────── Guías ───────────────────────────

data class CaliGuide(val id: String, val title: String, val text: String, val points: List<String>)

/** Lo que se aprende entrenando. Son guías prácticas; lo que tiene estudios detrás lo responde Pudo con sus fuentes. */
object CaliGuides {
    val all = listOf(
        CaliGuide("subir", "Cuándo subir de escalón", "En calistenia no agregas kilos: cambias a una versión más difícil. El cambio funciona cuando la anterior ya te sale bien, no cuando te aburre.",
            listOf("Sube cuando completes la meta en todas las series, con 1 o 2 repeticiones guardadas.", "En el escalón nuevo harás menos repeticiones. Es lo esperado.", "Si no llegas ni al mínimo, mezcla: una serie del nuevo y dos del anterior.", "Bajar un escalón después de una pausa también es entrenar bien.")),
        CaliGuide("base", "Por dónde empezar", "Con cuatro movimientos cubres casi todo: empujar, tirar, piernas y abdomen. Las habilidades vistosas salen de ahí.",
            listOf("Dos o tres días por semana, con un día entre medio, bastan para empezar.", "Si no tienes barra, el remo bajo una mesa firme ayuda a entrenar la espalda. Revisa antes que no se dé vuelta.", "Deja las palancas y la planche para cuando tengas 10 dominadas y 20 flexiones limpias.")),
        CaliGuide("munecas", "Muñecas sin molestias", "Las flexiones y la parada de manos cargan la muñeca doblada. Necesita calentamiento y tiempo.",
            listOf("Antes de apoyar peso, haz círculos y estira palmas y dorso, 30 segundos cada uno.", "Reparte el peso en toda la mano y empuja con la base de los dedos.", "Si te molestan, usa paralelas bajas o los puños: la muñeca queda recta.", "Si el dolor sigue fuera del entrenamiento, para y consulta.")),
        CaliGuide("hombros", "Hombros y escápulas", "La escápula es el hueso plano detrás del hombro. Moverla bien hace que tirar y empujar se sientan más firmes.",
            listOf("En la barra, antes de doblar los codos, baja los hombros.", "En la flexión, termina empujando el suelo un poco más.", "Por cada serie de empuje, intenta hacer una de tirón.")),
        CaliGuide("agarre", "Agarre y callos", "Al principio suelen cansarse las manos antes que la espalda. Mejora rápido si te cuelgas seguido.",
            listOf("Toma la barra con la base de los dedos, no con el centro de la palma.", "Suma 2 o 3 cuelgues de 20 segundos al final.", "Lima los callos para que no se levanten, y no entrenes barra con la piel abierta.")),
        CaliGuide("hueco", "El cuerpo hueco", "Es la posición de las palancas, la parada de manos y la dominada limpia: costillas abajo, glúteos firmes y cadera apenas hacia adelante.",
            listOf("Practícalo en el suelo: la zona lumbar no se despega.", "Si se despega, sube las piernas o dobla las rodillas.", "Después busca la misma sensación colgado y en la flexión.")),
        CaliGuide("bajadas", "Usa las bajadas lentas", "Puedes bajar con control algo que todavía no logras subir. Sirve para la primera dominada, los fondos y el muscle-up.",
            listOf("Sube con ayuda y baja contando hasta 4 o 5.", "Con 3 a 5 repeticiones por serie basta.", "Dejan más dolor muscular que lo habitual: empieza con pocas.")),
        CaliGuide("mezclar", "Calistenia y pesas juntas", "Se llevan bien. Muchas personas tiran y empujan con su cuerpo, y usan pesas para las piernas.",
            listOf("Pon primero lo que más te importa, cuando estás descansado.", "Las habilidades van al principio y cortas.", "Cuenta las series por músculo, sin importar si fueron con pesas o con tu cuerpo.", "En Mis datos elige «Las dos» y armo tu rutina así.")),
        CaliGuide("seguro", "Revisa dónde te cuelgas", "Casi todos los sustos vienen de una barra suelta o de un suelo mojado, no del ejercicio.",
            listOf("Cuélgate con suavidad antes de la primera serie.", "Las barras de puerta se revisan cada vez, y el marco también.", "Despeja el suelo y no practiques parada de manos cerca de vidrios o muebles.", "Con niños cerca, retira la barra al terminar.")),
        CaliGuide("codos", "Codos que reclaman", "Suelen molestar cuando subes muy rápido el número de dominadas, fondos o sostenes con brazos estirados.",
            listOf("Baja a la mitad las series que molestan por una o dos semanas.", "Cambia el agarre: palmas enfrentadas suele sentirse mejor.", "Anótalo en Molestias y ajusto tu rutina.", "Si duele en reposo o dura más de dos semanas, consulta con un kinesiólogo.")),
        CaliGuide("practica", "Las habilidades se practican", "Equilibrio y coordinación mejoran con intentos frescos, no con cansancio.",
            listOf("Entre 10 y 15 minutos, varios días a la semana.", "Termina el intento antes de perder la forma.", "Grábate de lado: lo que sientes y lo que pasa no siempre coinciden.")),
        CaliGuide("meses", "Cuánto demora", "Depende de tu peso, tu altura, tu historia y tu constancia, así que nadie puede prometerte una fecha.",
            listOf("Una primera dominada suele tomar meses si partes de cero.", "Un front lever o una planche suelen tomar años.", "Anota repeticiones y segundos: ahí se ve el avance que el espejo no muestra.")),
    )
}

// ─────────────────────────── Un consejo por escalón ───────────────────────────

object CaliTips {
    /** Ejercicios que se hacen por lado. */
    val sides = setOf("split_squat", "bulgarian_split", "single_leg_rdl", "side_plank", "r-single-leg-glute-bridge", "r-cossack-squat", "r-shrimp-squat", "r-pistol-squat", "r-archer-push-ups", "r-archer-pull-ups",
        "r-single-leg-calf-raise", "r-side-plank-leg-lift-hold", "r-bodyweight-reverse-lunge", "r-human-flag", "r-thoracic-bridge", "bird_dog", "dead_bug", "r-worlds-greatest-stretch", "ankle_mobility", "r-plyo-lunge", "r-supine-windshield-wipers")
    private val tips = mapOf(
        "r-wall-push-ups" to "Aleja los pies de la pared para hacerla más difícil.", "incline_pushup" to "Lleva el pecho al borde, no la cabeza. Cada semana busca un apoyo más bajo.",
        "r-knee-push-ups" to "De las rodillas a la cabeza, una sola línea.", "pushup" to "Codos a unos 45 grados del cuerpo y pecho casi al suelo.",
        "r-close-grip-push-ups" to "Manos al ancho de los hombros y codos pegados al cuerpo.", "r-diamond-push-ups" to "Si te molestan las muñecas, separa un poco las manos.",
        "r-decline-push-up" to "Mientras más altos los pies, más trabaja el hombro.", "r-archer-push-ups" to "El brazo estirado solo acompaña: el peso va al que dobla.",
        "r-pseudo-planche-push-ups" to "Manos a la altura de la cintura y hombros por delante de ellas.", "r-dead-hang" to "Cuerpo quieto y respiración tranquila. Suma segundos de a 5.",
        "r-scapular-pull-ups" to "Los codos no se doblan: solo bajan los hombros.", "r-inverted-row" to "Mientras más horizontal el cuerpo, más difícil.",
        "r-negative-pull-ups" to "Baja contando hasta 4. Cuando llegues a 6 controladas, prueba una dominada.", "r-chin-ups" to "Parte con los brazos estirados y pasa la barbilla sin estirar el cuello.",
        "r-pull-up" to "Piensa en llevar los codos a los bolsillos.", "r-pause-pull-up" to "Detente 2 segundos arriba, con el pecho cerca de la barra.",
        "r-archer-pull-ups" to "Sube hacia una mano y deja que la otra acompañe estirada.", "r-muscle-ups" to "Tira alto y rápido, y pasa los codos por encima de la barra.",
        "chair_dips" to "Espalda cerca de la silla y silla contra la pared.", "r-triceps-dip-hold-bars" to "Brazos estirados y hombros lejos de las orejas.",
        "r-dips" to "Inclínate un poco adelante para el pecho, recto para el tríceps.", "r-straight-bar-dips" to "La barra toca la parte baja del pecho. Piernas un poco adelante.",
        "r-ring-dips" to "Anillas pegadas al cuerpo. Arriba, gira las palmas hacia adelante.", "chair_squat" to "Toca la silla sin dejarte caer.",
        "squat" to "Baja hasta donde los talones sigan en el suelo.", "split_squat" to "El peso va en la pierna de adelante.",
        "bulgarian_split" to "Si te cuesta el equilibrio, apoya una mano.", "r-cossack-squat" to "Talón del lado que baja siempre en el suelo.",
        "r-shrimp-squat" to "La rodilla de atrás toca suave, sobre una colchoneta.", "r-pistol-squat" to "Brazos al frente para equilibrar. Baja lento.",
        "glute_bridge" to "Empuja con los talones y aprieta arriba 1 segundo.", "r-single-leg-glute-bridge" to "La cadera sube pareja, sin girar.",
        "single_leg_rdl" to "La espalda y la pierna de atrás se mueven juntas.", "r-nordic-hamstring-curl" to "Frena la caída lo más que puedas y amortigua con las manos.",
        "r-bodyweight-overhead-press" to "Sube los brazos pegados a las orejas, sin arquear la espalda.", "pike_pushup" to "La cabeza baja por delante de las manos.",
        "r-handstand-hold" to "Empuja el suelo y aprieta glúteos. Mira entre las manos.", "r-handstand-push-ups" to "Baja lento y con un cojín. Mejor una buena que tres a medias.",
        "dead_bug" to "La espalda baja no se despega del suelo.", "plank" to "Aprieta glúteos y abdomen. Si tiemblas, vas bien.",
        "hollow_hold" to "Si la zona lumbar se levanta, sube más las piernas.", "r-lying-leg-raise" to "Baja solo hasta donde la espalda siga apoyada.",
        "r-hanging-knee-raise" to "Sube la pelvis, no solo las rodillas.", "r-hanging-leg-raise" to "Sin balanceo: pausa 1 segundo abajo.",
        "r-toes-to-bar" to "Empuja la barra con los brazos estirados mientras suben los pies.", "r-hanging-tuck-hold" to "Rodillas sobre la cadera y hombros activos.",
        "r-hanging-l-sit" to "Estira primero una pierna si aún no salen las dos.", "r-l-sit" to "Empuja el suelo con fuerza antes de despegar los pies.",
        "r-ring-l-sit" to "Primero estabiliza el sostén; después levanta las piernas.", "r-hanging-pike" to "Brazos estirados y giro lento, sin impulso.",
        "r-dragon-flag" to "El cuerpo baja como una tabla. Si se quiebra, recoge las rodillas.", "r-back-lever" to "Parte recogido. Sal del ejercicio si sientes dolor en el hombro o el codo.",
        "r-front-lever" to "Parte con las rodillas recogidas y 5 segundos firmes.", "r-high-plank" to "Empuja el suelo hasta separar las escápulas.",
        "r-planche-lean-floor" to "Inclínate hasta que los hombros pasen las manos, sin doblar los codos.", "r-crow-pose" to "Mira al frente, no al suelo, y pon un cojín delante.",
        "r-planche" to "Empieza recogido. Codos siempre estirados.", "r-ring-dead-hang" to "Deja que las anillas giren solas.",
        "r-ring-row" to "Camina hacia adelante para hacerlo más difícil.", "r-ring-support-hold" to "Anillas quietas y pegadas a la cadera.",
        "r-ring-push-up" to "Arriba, junta las manos y gira un poco las palmas.", "r-rings-inverted-row" to "Cuerpo recto y codos cerca de las costillas.",
        "r-ring-muscle-up" to "Necesitas el agarre falso: la muñeca sobre la anilla.", "wall_sit" to "Muslos paralelos al suelo y espalda pegada.",
        "r-reverse-nordic-curl" to "Inclínate hacia atrás sin quebrar la cadera.", "r-sissy-squat" to "Sujétate con una mano. Si la rodilla duele, vuelve al anterior.",
        "calf_raise" to "Pausa 1 segundo arriba y baja completo.", "r-donkey-calf-raise" to "Inclínate con las manos apoyadas y estira bien abajo.",
        "r-single-leg-calf-raise" to "En el borde de un escalón ganas recorrido.", "side_plank" to "Cadera arriba: del hombro al tobillo, una línea.",
        "r-supine-windshield-wipers" to "Baja solo hasta donde controles los hombros.", "r-side-plank-leg-lift-hold" to "La pierna sube sin que la cadera caiga.",
        "r-human-flag" to "Abajo empujas, arriba tiras. Parte recogido.", "superman" to "Sube poco y sin tirones, mirando al suelo.",
        "r-reverse-tabletop-hold" to "Dedos hacia los pies y pecho abierto.", "r-reverse-plank" to "Aprieta glúteos para que la cadera no caiga.",
        "r-thoracic-bridge" to "Gira el pecho, no solo el brazo.", "r-plyo-push-up" to "Empuja tan rápido que las manos se despeguen. Cae blando.",
        "r-clap-push-ups" to "Hazla sobre una superficie que amortigüe.", "jump_squat" to "Cae suave, con las rodillas apuntando a los pies.",
        "r-plyo-lunge" to "Cambia de pierna en el aire y estabiliza antes de repetir.",
    )
    fun of(id: String): String = tips[id].orEmpty()
}
