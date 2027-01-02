package com.forja.app.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.rawSettings: DataStore<Preferences> by preferencesDataStore(name = "forja_settings")
private val Context.dataStore: DataStore<Preferences> get() = SafeStore(rawSettings)

val ForjaJson = Json { ignoreUnknownKeys = true; encodeDefaults = true }

/** Preferencias pequeñas: perfil, personalidad del coach, widgets y contadores de racha. */
class Settings(private val context: Context) {
    private object K {
        val onboarded = booleanPreferencesKey("onboarded")
        val profile = stringPreferencesKey("profile")
        val personality = stringPreferencesKey("personality")
        val widget = stringPreferencesKey("widget_style")
        val shields = intPreferencesKey("shields")
        val lastSettled = longPreferencesKey("last_settled_day")
        val lastAward = intPreferencesKey("last_shield_award")
        val bestTrain = intPreferencesKey("best_train")
        val bestFood = intPreferencesKey("best_food")
        val reminders = booleanPreferencesKey("reminders")
        val tourDone = booleanPreferencesKey("tour_done")
        val news = intPreferencesKey("news_seen")
        val swipeSwap = booleanPreferencesKey("swap_swipe")
        val duoBubble = booleanPreferencesKey("duo_bubble")
        val pudoMet = booleanPreferencesKey("pudo_met")
        val moodAsked = androidx.datastore.preferences.core.longPreferencesKey("mood_asked")
        val daySwaps = stringPreferencesKey("day_swaps")
        val photo = stringPreferencesKey("photo")
        val gym = stringPreferencesKey("gym_schedule")
        val alerts = stringPreferencesKey("alert_prefs")
        val foodGoal = stringPreferencesKey("food_goal")      // "AAAA-MM|máximo de días"
        val measureWeeks = intPreferencesKey("measure_weeks")
        val theme = stringPreferencesKey("theme_mode")
        val colors = stringPreferencesKey("color_pick")
        val favorites = stringPreferencesKey("favorite_exercises")
        val workout = stringPreferencesKey("workout_state")
        val free = stringPreferencesKey("free_day")
        val seenAch = stringPreferencesKey("seen_achievements")
        val look = stringPreferencesKey("profile_look")
        val intro = booleanPreferencesKey("intro_on")
        val water = stringPreferencesKey("water_prefs")
        val foodPrefs = stringPreferencesKey("food_prefs")
        val health = stringPreferencesKey("health_prefs")
        val foodWho = stringPreferencesKey("food_who")
        val planB = stringPreferencesKey("plan_b")            // el cambio de hoy (moverlo, en casa o salir)
        val seconds = stringPreferencesKey("second_routines") // otras rutinas para los días de tu semana
        val gear = stringPreferencesKey("home_gear")          // implementos que tienes en casa
        val reasons = stringPreferencesKey("plan_b_reasons")  // "día|motivo" por línea: queda solo en el teléfono
        val waterLog = stringPreferencesKey("water_log")        // "día|250|500|…"
        val tipsSeen = stringPreferencesKey("tips_seen")
        val tipsSaved = stringPreferencesKey("tips_saved")
        val tipsToday = stringPreferencesKey("tips_today")      // "día|usar:ejercicio|luego:clave|…": solo vale por ese día
    }

    private val ds get() = context.dataStore

    /** La última novedad que viste. */
    val newsSeen: Flow<Int> = ds.data.map { it[K.news] ?: 0 }
    suspend fun setNewsSeen(id: Int) = ds.edit { it[K.news] = id }
    val onboarded: Flow<Boolean> = ds.data.map { it[K.onboarded] ?: false }
    val profile: Flow<Profile> = ds.data.map { p ->
        p[K.profile]?.let { runCatching { ForjaJson.decodeFromString<Profile>(it) }.getOrNull() } ?: Profile()
    }
    val personality: Flow<Personality> = ds.data.map { p ->
        p[K.personality]?.let { runCatching { Personality.valueOf(it) }.getOrNull() } ?: Personality.MOTIVATOR
    }
    val widgetStyle: Flow<WidgetStyle> = ds.data.map { p ->
        p[K.widget]?.let { runCatching { ForjaJson.decodeFromString<WidgetStyle>(it) }.getOrNull() } ?: WidgetStyle()
    }
    val shields: Flow<Int> = ds.data.map { it[K.shields] ?: 0 }
    val bestTrain: Flow<Int> = ds.data.map { it[K.bestTrain] ?: 0 }
    val bestFood: Flow<Int> = ds.data.map { it[K.bestFood] ?: 0 }
    val reminders: Flow<Boolean> = ds.data.map { it[K.reminders] ?: true }
    val tourDone: Flow<Boolean> = ds.data.map { it[K.tourDone] ?: false }
    suspend fun setTourDone() = ds.edit { it[K.tourDone] = true }
    /** Cambiar ejercicios deslizando (en vez de la cuadrícula de opciones). */
    val swipeSwap: Flow<Boolean> = ds.data.map { it[K.swipeSwap] ?: false }
    suspend fun setSwipeSwap(v: Boolean) = ds.edit { it[K.swipeSwap] = v }
    /** Pudo se presenta una sola vez. */
    val pudoMet: Flow<Boolean> = ds.data.map { it[K.pudoMet] ?: false }
    suspend fun setPudoMet() = ds.edit { it[K.pudoMet] = true }
    val moodAsked: Flow<Long> = ds.data.map { it[K.moodAsked] ?: 0L }
    suspend fun setMoodAsked(day: Long) = ds.edit { it[K.moodAsked] = day }
    val duoBubble: Flow<Boolean> = ds.data.map { it[K.duoBubble] ?: false }
    suspend fun setDuoBubble(v: Boolean) = ds.edit { it[K.duoBubble] = v }
    /** Cambios "solo por hoy" hechos desde la rutina: "día;índice;viejo>nuevo;…". */
    val daySwaps: Flow<String> = ds.data.map { it[K.daySwaps].orEmpty() }
    suspend fun setDaySwaps(v: String) = ds.edit { it[K.daySwaps] = v }
    val photo: Flow<String> = ds.data.map { it[K.photo].orEmpty() }
    suspend fun setPhoto(p: String) = ds.edit { it[K.photo] = p }

    val gym: Flow<GymSchedule> = ds.data.map { p -> p[K.gym]?.let { runCatching { ForjaJson.decodeFromString<GymSchedule>(it) }.getOrNull() } ?: GymSchedule() }
    suspend fun setGym(g: GymSchedule) = ds.edit { it[K.gym] = ForjaJson.encodeToString(g) }
    val alerts: Flow<AlertPrefs> = ds.data.map { p -> p[K.alerts]?.let { runCatching { ForjaJson.decodeFromString<AlertPrefs>(it) }.getOrNull() } ?: AlertPrefs() }
    suspend fun setAlerts(a: AlertPrefs) = ds.edit { it[K.alerts] = ForjaJson.encodeToString(a) }
    val foodGoal: Flow<String> = ds.data.map { it[K.foodGoal].orEmpty() }
    suspend fun setFoodGoal(v: String) = ds.edit { it[K.foodGoal] = v }
    val measureWeeks: Flow<Int> = ds.data.map { it[K.measureWeeks] ?: 4 }
    suspend fun setMeasureWeeks(n: Int) = ds.edit { it[K.measureWeeks] = n }

    val theme: Flow<String> = ds.data.map { it[K.theme] ?: "SYSTEM" }
    suspend fun setTheme(v: String) = ds.edit { it[K.theme] = v }
    /** La paleta que eligió la persona. */
    val colors: Flow<com.forja.app.domain.ColorPick> = ds.data.map { p -> p[K.colors]?.let { runCatching { ForjaJson.decodeFromString<com.forja.app.domain.ColorPick>(it) }.getOrNull() } ?: com.forja.app.domain.ColorPick() }
    suspend fun setColors(c: com.forja.app.domain.ColorPick) = ds.edit { it[K.colors] = ForjaJson.encodeToString(c) }
    val look: Flow<ProfileLook> = ds.data.map { p -> p[K.look]?.let { runCatching { ForjaJson.decodeFromString<ProfileLook>(it) }.getOrNull() } ?: ProfileLook() }
    suspend fun setLook(l: ProfileLook) = ds.edit { it[K.look] = ForjaJson.encodeToString(l) }
    val foodPrefs: Flow<com.forja.app.domain.FoodPrefs> = ds.data.map { p -> p[K.foodPrefs]?.let { runCatching { ForjaJson.decodeFromString<com.forja.app.domain.FoodPrefs>(it) }.getOrNull() } ?: com.forja.app.domain.FoodPrefs() }
    suspend fun setFoodPrefs(f: com.forja.app.domain.FoodPrefs) = ds.edit { it[K.foodPrefs] = ForjaJson.encodeToString(f) }
    private fun healthOf(p: Preferences) = p[K.health]?.let { runCatching { ForjaJson.decodeFromString<com.forja.app.domain.HealthPrefs>(it) }.getOrNull() } ?: com.forja.app.domain.HealthPrefs()
    val health: Flow<com.forja.app.domain.HealthPrefs> = ds.data.map { healthOf(it) }
    suspend fun setHealth(change: (com.forja.app.domain.HealthPrefs) -> com.forja.app.domain.HealthPrefs) = ds.edit { it[K.health] = ForjaJson.encodeToString(change(healthOf(it))) }
    /** Número al azar que solo sirve para contar las fotos del día. No dice quién eres. */
    /** El cambio de hoy. Uno de otro día ya no vale. */
    val planB: Flow<com.forja.app.domain.PlanB?> = ds.data.map { p -> p[K.planB]?.let { runCatching { ForjaJson.decodeFromString<com.forja.app.domain.PlanB>(it) }.getOrNull() } }
    suspend fun setPlanB(b: com.forja.app.domain.PlanB?) = ds.edit { p -> if (b == null) p.remove(K.planB) else p[K.planB] = ForjaJson.encodeToString(b) }
    val seconds: Flow<List<com.forja.app.domain.ai.SecondRoutine>> = ds.data.map { p -> p[K.seconds]?.let { runCatching { ForjaJson.decodeFromString<List<com.forja.app.domain.ai.SecondRoutine>>(it) }.getOrNull() }.orEmpty() }
    suspend fun setSeconds(l: List<com.forja.app.domain.ai.SecondRoutine>) = ds.edit { it[K.seconds] = ForjaJson.encodeToString(l) }
    val gear: Flow<List<com.forja.app.domain.GearItem>> = ds.data.map { p -> p[K.gear]?.let { runCatching { ForjaJson.decodeFromString<List<com.forja.app.domain.GearItem>>(it) }.getOrNull() }.orEmpty() }
    suspend fun setGear(g: List<com.forja.app.domain.GearItem>) = ds.edit { it[K.gear] = ForjaJson.encodeToString(g) }
    suspend fun addReason(day: Long, reason: String) = ds.edit { p ->
        val l = p[K.reasons].orEmpty().lines().filter { it.isNotBlank() && !it.startsWith("$day|") }
        p[K.reasons] = (l + "$day|$reason").takeLast(60).joinToString("\n")
    }
    suspend fun dropReason(day: Long) = ds.edit { p -> p[K.reasons] = p[K.reasons].orEmpty().lines().filter { it.isNotBlank() && !it.startsWith("$day|") }.joinToString("\n") }

    suspend fun foodWho(): String { ds.edit { if (it[K.foodWho] == null) it[K.foodWho] = java.util.UUID.randomUUID().toString() }; return ds.data.first()[K.foodWho]!! }
    val water: Flow<com.forja.app.domain.WaterPrefs> = ds.data.map { p -> p[K.water]?.let { runCatching { ForjaJson.decodeFromString<com.forja.app.domain.WaterPrefs>(it) }.getOrNull() }?.takeIf { it.cups.size == 3 } ?: com.forja.app.domain.WaterPrefs() }
    suspend fun setWater(w: com.forja.app.domain.WaterPrefs) = ds.edit { it[K.water] = ForjaJson.encodeToString(w) }
    fun waterLog(day: Long): Flow<List<Int>> = ds.data.map { p -> p[K.waterLog]?.split("|")?.takeIf { it.first() == "$day" }?.drop(1)?.mapNotNull { it.toIntOrNull() }.orEmpty() }
    suspend fun setWaterLog(day: Long, l: List<Int>) = ds.edit { it[K.waterLog] = (listOf("$day") + l.takeLast(40)).joinToString("|") }
    val intro: Flow<Boolean> = ds.data.map { it[K.intro] ?: true }
    suspend fun setIntro(on: Boolean) = ds.edit { it[K.intro] = on }
    /** Consejos que ya viste; null = aún no abres el nuevo Coach. */
    val tipsSeen: Flow<Set<String>?> = ds.data.map { p -> p[K.tipsSeen]?.split("\n")?.toSet() }
    suspend fun setTipsSeen(keys: Set<String>) = ds.edit { it[K.tipsSeen] = keys.joinToString("\n") }
    val tipsSaved: Flow<List<com.forja.app.domain.Tip>> = ds.data.map { p -> p[K.tipsSaved]?.let { runCatching { ForjaJson.decodeFromString<List<com.forja.app.domain.Tip>>(it) }.getOrNull() }.orEmpty() }
    suspend fun toggleTip(t: com.forja.app.domain.Tip) = ds.edit { p ->
        val l = p[K.tipsSaved]?.let { runCatching { ForjaJson.decodeFromString<List<com.forja.app.domain.Tip>>(it) }.getOrNull() }.orEmpty()
        p[K.tipsSaved] = ForjaJson.encodeToString(if (l.any { it.id == t.id }) l.filter { it.id != t.id } else l + t)
    }
    fun tipsToday(day: Long): Flow<Set<String>> = ds.data.map { p -> p[K.tipsToday]?.split("|")?.takeIf { it.first() == "$day" }?.drop(1)?.toSet().orEmpty() }
    suspend fun markTip(day: Long, mark: String, on: Boolean) = ds.edit { p ->
        val l = p[K.tipsToday]?.split("|")?.takeIf { it.first() == "$day" }?.drop(1)?.toSet().orEmpty()
        p[K.tipsToday] = (listOf("$day") + (if (on) l + mark else l - mark)).joinToString("|")
    }
    val favorites: Flow<Set<String>> = ds.data.map { p -> p[K.favorites].orEmpty().split(",").filter { it.isNotBlank() }.toSet() }
    suspend fun toggleFavorite(id: String) = ds.edit { p ->
        val f = p[K.favorites].orEmpty().split(",").filter { it.isNotBlank() }.toSet()
        p[K.favorites] = (if (id in f) f - id else f + id).joinToString(",")
    }
    val workout: Flow<WorkoutState?> = ds.data.map { p -> p[K.workout]?.takeIf { it.isNotBlank() }?.let { runCatching { ForjaJson.decodeFromString<WorkoutState>(it) }.getOrNull() } }
    suspend fun setWorkout(w: WorkoutState?) = ds.edit { p -> if (w == null) p.remove(K.workout) else p[K.workout] = ForjaJson.encodeToString(w) }
    /** Una rutina suelta para hacer hoy, fuera de tu plan (calistenia). */
    val freeDay: Flow<RoutineDay?> = ds.data.map { p -> p[K.free]?.let { runCatching { ForjaJson.decodeFromString<RoutineDay>(it) }.getOrNull() } }
    suspend fun setFreeDay(d: RoutineDay) = ds.edit { it[K.free] = ForjaJson.encodeToString(d) }
    /** null = primera vez que se calculan (los que ya tenías no se celebran todos juntos). */
    val seenAchievements: Flow<Set<String>?> = ds.data.map { p -> p[K.seenAch]?.split(",")?.filter { it.isNotBlank() }?.toSet() }
    suspend fun setSeenAchievements(ids: Set<String>) = ds.edit { it[K.seenAch] = ids.joinToString(",") }

    /** Todo lo guardado en ajustes, como texto, para el respaldo. */
    suspend fun exportPrefs(): Map<String, String> = ds.data.first().asMap().mapKeys { it.key.name }.mapValues { (k, v) -> typeOf(v) + v.toString() }
    suspend fun importPrefs(m: Map<String, String>) = ds.edit { p ->
        m.forEach { (k, raw) ->
            val t = raw.take(2); val v = raw.drop(2)
            when (t) {
                "b:" -> p[booleanPreferencesKey(k)] = v.toBoolean()
                "i:" -> v.toIntOrNull()?.let { p[intPreferencesKey(k)] = it }
                "l:" -> v.toLongOrNull()?.let { p[longPreferencesKey(k)] = it }
                else -> p[stringPreferencesKey(k)] = v
            }
        }
    }
    private fun typeOf(v: Any) = when (v) { is Boolean -> "b:"; is Int -> "i:"; is Long -> "l:"; else -> "s:" }

    suspend fun saveProfile(p: Profile) = ds.edit {
        it[K.profile] = ForjaJson.encodeToString(p)
        if (it[K.onboarded] != true) it[K.news] = runCatching { News.read(context).maxOf { n -> n.id } }.getOrDefault(0)   // recién instalada: nada que anunciar
        it[K.onboarded] = true
    }
    suspend fun setPersonality(p: Personality) = ds.edit { it[K.personality] = p.name }
    suspend fun setWidgetStyle(w: WidgetStyle) = ds.edit { it[K.widget] = ForjaJson.encodeToString(w) }
    suspend fun setReminders(on: Boolean) = ds.edit { it[K.reminders] = on }

    suspend fun shieldsNow(): Int = ds.data.first()[K.shields] ?: 0
    suspend fun setShields(n: Int) = ds.edit { it[K.shields] = n.coerceIn(0, MAX_SHIELDS) }
    suspend fun lastSettled(): Long? = ds.data.first()[K.lastSettled]
    suspend fun setLastSettled(day: Long) = ds.edit { it[K.lastSettled] = day }
    suspend fun lastAward(): Int = ds.data.first()[K.lastAward] ?: 0
    suspend fun setLastAward(n: Int) = ds.edit { it[K.lastAward] = n }
    suspend fun updateBest(train: Int, food: Int) = ds.edit {
        if (train > (it[K.bestTrain] ?: 0)) it[K.bestTrain] = train
        if (food > (it[K.bestFood] ?: 0)) it[K.bestFood] = food
    }

    companion object { const val MAX_SHIELDS = 2 }
}
