package com.forja.app.data

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.forja.app.BuildConfig
import com.forja.app.ForjaApp
import com.forja.app.ForjaActivity
import com.forja.app.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.TimeUnit

// ─────────────────────────── Modelos ───────────────────────────

@Serializable
data class Likes(
    val schedule: String = "",
    val music: String = "",
    val exercise: String = "",
    val food: String = "",
)

@Serializable
data class FriendProfile(
    val id: String,
    val code: String = "",
    val name: String = "",
    val motto: String = "",
    val color: String = "#FF6A2B",
    val photo: String = "",
    val sports: List<String> = emptyList(),
    val likes: Likes = Likes(),
    val streak: Int = 0,
    val best: Int = 0,
    val food: Int = 0,
    @SerialName("active_total") val activeTotal: Int = 0,
    @SerialName("perfect_total") val perfectTotal: Int = 0,
    val week: List<Boolean> = emptyList(),
    @SerialName("trained_today") val trainedToday: Boolean = false,
    @SerialName("perfect_today") val perfectToday: Boolean = false,
    val away: Boolean = false,    // más de una semana sin abrir Forja
    val station: String = "",     // dónde entrenó hoy: rack · court · cardio · mat
) {
    val weekActive: Int get() = week.count { it }
}

@Serializable
data class FeedEvent(
    val id: Long,
    @SerialName("profile_id") val profileId: String,
    val kind: String,
    val text: String,
    @SerialName("created_at") val createdAt: String,
    val vamos: Int = 0,
    val punos: Int = 0,
    val fuego: Int = 0,
    val mine: List<String> = emptyList(),
)

/** Una persona que bloqueaste. */
@Serializable
data class Blocked(val id: String, val name: String = "", val color: String = "#FF6A2B")

/** Lo que alguien reportó. Solo lo ve quien administra Forja. */
@Serializable
data class Report(
    val id: Long, val kind: String, val body: String = "", val contact: String = "", val extra: String = "",
    @SerialName("created_at") val createdAt: String = "", val about: String? = null,
    @SerialName("about_name") val aboutName: String = "", @SerialName("about_photo") val aboutPhoto: String = "", val hidden: Boolean = false,
)

@Serializable
data class Nudge(val id: Long, val from: String, @SerialName("from_id") val fromId: String, val kind: String)

data class Account(val id: String, val secret: String, val code: String) {
    /** Código para recuperar la cuenta en otro teléfono. */
    val recovery: String get() = "$id:$secret"
}

data class Badge(val name: String, val earned: Boolean, val color: Long, val icon: String)

/** Insignias calculadas desde las estadísticas públicas del perfil. */
fun badgesFor(p: FriendProfile): List<Badge> = listOf(
    Badge("Primera semana", p.best >= 7, 0xFFFF6A2B, "check"),
    Badge("30 días", p.best >= 30, 0xFFE0307A, "flame"),
    Badge("10 días perfectos", p.perfectTotal >= 10, 0xFF9BE15D, "star"),
    Badge("50 días activos", p.activeTotal >= 50, 0xFF5DA9FF, "bolt"),
)

class SocialException(message: String) : Exception(message)

// ─────────────────────────── Servidor ───────────────────────────

object SocialApi {
    /** Solo para las pruebas: responde en vez del servidor. */
    internal var transport: (suspend (String, JsonObject) -> String)? = null

    val enabled: Boolean get() = transport != null || (BuildConfig.SUPABASE_URL.isNotBlank() && BuildConfig.SUPABASE_KEY.isNotBlank())

    suspend fun rpc(fn: String, body: JsonObject): String = withContext(Dispatchers.IO) {
        transport?.let { return@withContext it(fn, body) }
        val conn = (URL("${BuildConfig.SUPABASE_URL}/rest/v1/rpc/$fn").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"; doOutput = true
            connectTimeout = 12_000; readTimeout = 20_000
            setRequestProperty("apikey", BuildConfig.SUPABASE_KEY)
            setRequestProperty("Authorization", "Bearer ${BuildConfig.SUPABASE_KEY}")
            setRequestProperty("Content-Type", "application/json")
        }
        conn.outputStream.use { it.write(body.toString().toByteArray()) }
        val code = conn.responseCode
        val text = (if (code in 200..299) conn.inputStream else conn.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
        if (code !in 200..299) {
            val msg = runCatching { ForjaJson.parseToJsonElement(text).jsonObject["message"]?.jsonPrimitive?.content }.getOrNull()
            throw SocialException(friendly(msg ?: "Error $code"))
        }
        text
    }

    private fun friendly(msg: String) = when {
        "codigo no encontrado" in msg -> "No encontramos ese código. Revísalo e intenta de nuevo."
        "propio codigo" in msg -> "Ese es tu propio código."
        "grupo no encontrado" in msg -> "No encontramos ese grupo. Revisa el código: quizás lo cambiaron."
        "grupo lleno" in msg -> "Ese grupo ya tiene 12 personas."
        "muchos grupos" in msg -> "Puedes estar en 5 grupos a la vez. Sal de uno para entrar a otro."
        "no estas a cargo" in msg -> "Solo quien está a cargo del grupo puede hacer eso."
        "persona bloqueada" in msg -> "Bloqueaste a esta persona. Desbloquéala en Ajustes, Privacidad y mis datos."
        "muchos reportes" in msg -> "Ya llegaron varios reportes hoy. Prueba mañana."
        "no autorizado" in msg -> "Tu cuenta no es válida en este teléfono. Usa tu código de recuperación."
        else -> "No se pudo conectar. Revisa tu internet."
    }
}

// ─────────────────────────── Repositorio de amigos ───────────────────────────

private val Context.rawSocial by preferencesDataStore(name = "forja_social")
private val Context.socialStore get() = SafeStore(rawSocial)

class SocialRepository(private val context: Context, private val repo: ForjaRepository) {
    private object K {
        val id = stringPreferencesKey("id")
        val secret = stringPreferencesKey("secret")
        val code = stringPreferencesKey("code")
        val me = stringPreferencesKey("me_cache")
        val friends = stringPreferencesKey("friends_cache")
        val lastLevel = stringPreferencesKey("last_level")
        val teamName = stringPreferencesKey("team_name")
        val pact = androidx.datastore.preferences.core.intPreferencesKey("pact")
        val duo = stringPreferencesKey("duo")
        val terms = stringPreferencesKey("terms")
        val admin = stringPreferencesKey("admin")
        val seenReport = stringPreferencesKey("seen_report")
        val seenInvite = stringPreferencesKey("seen_invite")
        val fullSync = stringPreferencesKey("full_sync")
        val groups = stringPreferencesKey("groups_cache")
        val groupPhotos = stringPreferencesKey("groups_photos_day")
        val group = stringPreferencesKey("group_open")
        val groupAlert = stringPreferencesKey("group_alert")
    }

    // ───────── Cuidar el equipo: condiciones, bloquear, reportar y borrar ─────────

    /** Falso mientras no aceptes las condiciones de uso; null mientras se lee. */
    val terms: Flow<Boolean> = context.socialStore.data.map { it[K.terms] == TERMS }
    suspend fun acceptTerms() { context.socialStore.edit { it[K.terms] = TERMS } }

    suspend fun block(id: String, on: Boolean) {
        SocialApi.rpc("forja_block", auth(acc()).withArgs("p_other" to JsonPrimitive(id), "p_on" to JsonPrimitive(on)))
        runCatching { refreshAll() }
    }

    suspend fun blocked(): List<Blocked> = ForjaJson.decodeFromString(ListSerializer(Blocked.serializer()), SocialApi.rpc("forja_blocked", auth(acc())))

    /** Llega a quien administra Forja. Sirve también sin perfil de equipo. */
    suspend fun report(kind: String, text: String, extra: String = "", contact: String = "", about: String? = null) {
        val a = account.first()
        val args = arrayOf<Pair<String, kotlinx.serialization.json.JsonElement>>(
            "p_kind" to JsonPrimitive(kind), "p_text" to JsonPrimitive(text.trim().take(1500)), "p_extra" to JsonPrimitive(extra.take(6000)), "p_contact" to JsonPrimitive(contact.trim().take(120)),
        )
        val body = (if (a != null) auth(a) else JsonObject(emptyMap())).withArgs(*args)
        SocialApi.rpc("forja_report", if (about != null) body.withArgs("p_about" to JsonPrimitive(about)) else body)
    }

    /** Los reportes por revisar, o null si este perfil no administra Forja. */
    suspend fun reports(): List<Report>? {
        val a = account.first() ?: return null
        val res = SocialApi.rpc("forja_reports", auth(a)).trim()
        val list = if (res.isEmpty() || res == "null") null else ForjaJson.decodeFromString(ListSerializer(Report.serializer()), res)
        context.socialStore.edit { if (list != null) it[K.admin] = "1" else it.remove(K.admin) }
        return list
    }

    suspend fun closeReport(id: Long, hide: Boolean?) {
        val body = auth(acc()).withArgs("p_report" to JsonPrimitive(id))
        SocialApi.rpc("forja_report_close", if (hide != null) body.withArgs("p_hide" to JsonPrimitive(hide)) else body)
    }

    /** Lo nuevo desde el último aviso; vacío para todos los que no administran. */
    suspend fun freshReports(): List<Report> {
        val p = context.socialStore.data.first(); if (p[K.admin] == null) return emptyList()
        val list = reports().orEmpty(); val seen = p[K.seenReport]?.toLongOrNull() ?: 0L
        val fresh = list.filter { it.id > seen }
        if (fresh.isNotEmpty()) context.socialStore.edit { it[K.seenReport] = fresh.maxOf { r -> r.id }.toString() }
        return fresh
    }

    /** Borra el perfil del servidor, con amistades, actividad y reacciones. */
    suspend fun deleteAccount() {
        SocialApi.rpc("forja_delete_account", auth(acc()))
        context.socialStore.edit { it.clear() }
        _me.value = null; _friends.value = emptyList(); _feed.value = emptyList(); _duels.value = emptySet(); _groups.value = null; _shared.value = emptyList()
        repo.onChanged?.invoke()
    }

    // ───────── Entrenar juntos ─────────

    /** La sesión compartida de hoy, si la hay. */
    val duo: Flow<DuoLink?> = context.socialStore.data.map { p ->
        p[K.duo]?.let { runCatching { ForjaJson.decodeFromString(DuoLink.serializer(), it) }.getOrNull() }?.takeIf { it.day == repo.today().toEpochDay() }
    }

    private suspend fun saveDuo(d: DuoLink?) {
        context.socialStore.edit { if (d == null) it.remove(K.duo) else it[K.duo] = ForjaJson.encodeToString(DuoLink.serializer(), d) }
    }

    suspend fun duoUpdate(change: (DuoLink) -> DuoLink) { duo.first()?.let { saveDuo(change(it)) } }

    private suspend fun sendPlan(friend: FriendProfile, day: RoutineDay, done: Boolean, on: java.time.LocalDate? = null): String {
        fun clean(l: List<PlannedExercise>) = l.map { it.copy(note = "", reason = "") }
        val plan = DuoPlan(day.focus, clean(day.warmup), clean(day.main), clean(day.cooldown), day.estimatedMinutes, done, on?.toString().orEmpty())
        return SocialApi.rpc("forja_duo_invite", auth(acc()).withArgs("p_friend" to JsonPrimitive(friend.id), "p_title" to JsonPrimitive(day.title), "p_plan" to ForjaJson.encodeToJsonElement(DuoPlan.serializer(), plan)))
    }

    /** Le manda a un amigo una rutina que ya hiciste. Le aparece en Inicio hasta que la abra, y queda en Amigos. */
    suspend fun sendRoutine(friend: FriendProfile, day: RoutineDay, on: java.time.LocalDate) { sendPlan(friend, day, done = true, on = on) }

    /** A todo el grupo. Devuelve a cuántas personas les llegó. */
    suspend fun sendRoutine(group: TeamGroup, day: RoutineDay, on: java.time.LocalDate): Int {
        val to = group.members.filter { !it.me && !it.blocked }; var last: Throwable? = null
        val ok = to.count { m -> runCatching { sendPlan(FriendProfile(m.id, name = m.name), day, done = true, on = on) }.onFailure { last = it }.isSuccess }
        if (ok == 0) throw last ?: SocialException("En este grupo todavía no hay nadie más.")
        return ok
    }

    private val _shared = MutableStateFlow<List<SharedRoutine>>(emptyList())
    /** Lo que te compartieron, de lo más nuevo a lo más antiguo. */
    val shared: StateFlow<List<SharedRoutine>> = _shared
    suspend fun refreshShared() {
        val a = account.first() ?: return
        val res = SocialApi.rpc("forja_shared", auth(a)).trim()
        _shared.value = if (res.isEmpty() || res == "null") emptyList() else ForjaJson.decodeFromString(ListSerializer(SharedRoutine.serializer()), res)
    }
    /** [keep]: la viste y sigue en tu lista; si no, sale de ella. */
    suspend fun markShared(id: Long, keep: Boolean) {
        _shared.value = if (keep) _shared.value.map { if (it.id == id) it.copy(fresh = false) else it } else _shared.value.filter { it.id != id }
        SocialApi.rpc("forja_shared_mark", auth(acc()).withArgs("p_shared" to JsonPrimitive(id), "p_keep" to JsonPrimitive(keep)))
    }

    suspend fun duoInvite(friend: FriendProfile, index: Int, day: RoutineDay) {
        val res = sendPlan(friend, day, done = false)
        saveDuo(DuoLink(res.trim().toLong(), friend.name, repo.today().toEpochDay(), index))
    }

    /** La invitación que está esperando respuesta. */
    suspend fun duoInbox(): DuoInvite? {
        val a = account.first() ?: return null
        val res = SocialApi.rpc("forja_duo_inbox", auth(a)).trim()
        return if (res.isEmpty() || res == "null") null else ForjaJson.decodeFromString(DuoInvite.serializer(), res)
    }

    /** La invitación, solo la primera vez que se ve: para avisar una sola vez. */
    suspend fun freshInvite(): DuoInvite? = duoInbox()?.takeIf { it.id > (context.socialStore.data.first()[K.seenInvite]?.toLongOrNull() ?: 0L) }?.also { i -> context.socialStore.edit { it[K.seenInvite] = i.id.toString() } }

    /** Lo que pesa más no hace falta cada 15 minutos: al entrenar se sube al momento. */
    suspend fun fullSyncDue(now: Long = System.currentTimeMillis()): Boolean {
        val last = context.socialStore.data.first()[K.fullSync]?.toLongOrNull() ?: 0L
        return (now - last > 55 * 60_000L).also { if (it) context.socialStore.edit { p -> p[K.fullSync] = now.toString() } }
    }

    suspend fun duoAnswer(invite: DuoInvite, accept: Boolean) {
        SocialApi.rpc("forja_duo_answer", auth(acc()).withArgs("p_duo" to JsonPrimitive(invite.id), "p_accept" to JsonPrimitive(accept)))
        if (!accept) return
        val p = invite.plan
        val day = RoutineDay(invite.title, p.focus, repo.today().dayOfWeek.value, p.warmup, p.main, p.cooldown, p.minutes)
        if (repo.settings.workout.first()?.index == -1) repo.settings.setWorkout(null)
        saveDuo(DuoLink(invite.id, invite.from, repo.today().toEpochDay(), -1, day, joined = !p.done, over = p.done))
    }

    /** Sube mi avance y trae el del otro. */
    suspend fun duoSync(id: Long, state: DuoState?, end: Boolean = false): DuoReply {
        var args = auth(acc()).withArgs("p_duo" to JsonPrimitive(id), "p_end" to JsonPrimitive(end))
        if (state != null) args = args.withArgs("p_state" to ForjaJson.encodeToJsonElement(DuoState.serializer(), state))
        return ForjaJson.decodeFromString(DuoReply.serializer(), SocialApi.rpc("forja_duo_sync", args))
    }

    /** Cancela la invitación o deja de mostrar al otro. */
    suspend fun duoLeave(id: Long) {
        runCatching { duoSync(id, null, end = true) }
        duoUpdate { it.copy(over = true) }
    }

    val teamName: Flow<String> = context.socialStore.data.map { it[K.teamName] ?: "Los Brasas" }
    suspend fun setTeamName(n: String) { context.socialStore.edit { it[K.teamName] = n.take(24) } }
    val pact: Flow<Int> = context.socialStore.data.map { it[K.pact] ?: 0 }
    suspend fun setPact(i: Int) { context.socialStore.edit { it[K.pact] = i } }

    /** Cambia la foto en Inicio y, si hay cuenta de amigos, también en tu perfil público. */
    suspend fun setPhoto(photo: String) {
        repo.settings.setPhoto(photo)
        if (SocialApi.enabled && account.first() != null) {
            val prof = buildJsonObject { put("photo", photo) }
            runCatching { SocialApi.rpc("forja_update_profile", auth(acc()).withArgs("p_profile" to prof)); refreshMe() }
        }
    }

    /** Copia de todo lo guardado (para el respaldo con Google). */
    suspend fun exportPrefs(): Map<String, String> = context.socialStore.data.first().asMap()
        .filterKeys { it.name !in setOf(K.me.name, K.friends.name, K.groups.name, K.groupPhotos.name, K.groupAlert.name) }
        .mapKeys { it.key.name }.mapValues { it.value.toString() }

    suspend fun importPrefs(m: Map<String, String>) {
        context.socialStore.edit { p ->
            m.forEach { (k, v) -> if (k == K.pact.name) p[K.pact] = v.toIntOrNull() ?: 0 else p[stringPreferencesKey(k)] = v }
        }
        _me.value = null; _groups.value = null
    }

    val account: Flow<Account?> = context.socialStore.data.map { p ->
        val id = p[K.id]; val secret = p[K.secret]
        if (id != null && secret != null) Account(id, secret, p[K.code].orEmpty()) else null
    }

    private val _friends = MutableStateFlow<List<FriendProfile>>(emptyList())
    val friends: StateFlow<List<FriendProfile>> = _friends
    private val _me = MutableStateFlow<FriendProfile?>(null)
    val me: StateFlow<FriendProfile?> = _me
    private val _feed = MutableStateFlow<List<FeedEvent>>(emptyList())
    val feed: StateFlow<List<FeedEvent>> = _feed
    private val _duels = MutableStateFlow<Set<String>>(emptySet())
    val duels: StateFlow<Set<String>> = _duels

    private suspend fun acc(): Account = account.first() ?: throw SocialException("Primero crea tu perfil.")

    private fun auth(a: Account) = buildJsonObject { put("p_id", a.id); put("p_secret", a.secret) }
    private fun JsonObject.withArgs(vararg pairs: Pair<String, kotlinx.serialization.json.JsonElement>) =
        JsonObject(this + pairs.toMap())

    suspend fun loadCache() {
        val p = context.socialStore.data.first()
        p[K.me]?.let { runCatching { _me.value = ForjaJson.decodeFromString(FriendProfile.serializer(), it) } }
        if (_groups.value == null) p[K.groups]?.let { runCatching { _groups.value = ForjaJson.decodeFromString(ListSerializer(TeamGroup.serializer()), it) } }
        p[K.friends]?.let { runCatching { _friends.value = ForjaJson.decodeFromString(ListSerializer(FriendProfile.serializer()), it) } }
    }

    suspend fun register(name: String, color: String) {
        val res = SocialApi.rpc("forja_register", buildJsonObject { put("p_name", name); put("p_color", color) })
        val o = ForjaJson.parseToJsonElement(res).jsonObject
        context.socialStore.edit {
            it[K.id] = o["id"]!!.jsonPrimitive.content
            it[K.secret] = o["secret"]!!.jsonPrimitive.content
            it[K.code] = o["code"]!!.jsonPrimitive.content
        }
        pushStats()
        refreshMe()
    }

    suspend fun recover(recovery: String) {
        val parts = recovery.trim().split(":")
        if (parts.size != 2) throw SocialException("El código de recuperación no es válido.")
        val res = SocialApi.rpc("forja_me", buildJsonObject { put("p_id", parts[0]); put("p_secret", parts[1]) })
        val me = ForjaJson.decodeFromString(FriendProfile.serializer(), res)
        context.socialStore.edit { it[K.id] = parts[0]; it[K.secret] = parts[1]; it[K.code] = me.code }
        _me.value = me
        refreshAll()
    }

    suspend fun refreshMe() {
        val res = SocialApi.rpc("forja_me", auth(acc()))
        val me = ForjaJson.decodeFromString(FriendProfile.serializer(), res)
        _me.value = me
        context.socialStore.edit { it[K.me] = res }
        if (me.photo.isNotBlank() && repo.settings.photo.first() != me.photo) repo.settings.setPhoto(me.photo)
    }

    suspend fun refreshAll() {
        val a = acc()
        runCatching { refreshMe() }
        val f = SocialApi.rpc("forja_friends", auth(a))
        _friends.value = ForjaJson.decodeFromString(ListSerializer(FriendProfile.serializer()), f)
        context.socialStore.edit { it[K.friends] = f }
        val feed = SocialApi.rpc("forja_feed", auth(a))
        _feed.value = ForjaJson.decodeFromString(ListSerializer(FeedEvent.serializer()), feed)
        val d = SocialApi.rpc("forja_duels", auth(a))
        _duels.value = ForjaJson.parseToJsonElement(d).let { (it as? JsonArray)?.map { e -> e.jsonPrimitive.content }?.toSet() ?: emptySet() }
    }

    suspend fun updateProfile(name: String, motto: String, color: String, photo: String?, sports: List<String>, likes: Likes) {
        val profile = buildJsonObject {
            put("name", name); put("motto", motto); put("color", color)
            if (photo != null) put("photo", photo)
            put("sports", buildJsonArray { sports.forEach { add(JsonPrimitive(it)) } })
            put("likes", ForjaJson.encodeToJsonElement(Likes.serializer(), likes))
        }
        SocialApi.rpc("forja_update_profile", auth(acc()).withArgs("p_profile" to profile))
        refreshMe()
    }

    suspend fun addFriend(code: String): FriendProfile {
        val res = SocialApi.rpc("forja_add_friend", auth(acc()).withArgs("p_code" to JsonPrimitive(code)))
        val f = ForjaJson.decodeFromString(FriendProfile.serializer(), res)
        refreshAll()
        return f
    }

    suspend fun removeFriend(id: String) {
        SocialApi.rpc("forja_remove_friend", auth(acc()).withArgs("p_friend" to JsonPrimitive(id)))
        refreshAll()
    }

    suspend fun react(eventId: Long, kind: String) {
        SocialApi.rpc("forja_react", auth(acc()).withArgs("p_event" to JsonPrimitive(eventId), "p_kind" to JsonPrimitive(kind)))
        val feed = SocialApi.rpc("forja_feed", auth(acc()))
        _feed.value = ForjaJson.decodeFromString(ListSerializer(FeedEvent.serializer()), feed)
    }

    suspend fun nudge(to: String, kind: String) {
        SocialApi.rpc("forja_nudge", auth(acc()).withArgs("p_to" to JsonPrimitive(to), "p_kind" to JsonPrimitive(kind)))
        if (kind == "duelo") _duels.value = _duels.value + to
    }

    // ───────── Grupos ─────────

    private val _groups = MutableStateFlow<List<TeamGroup>?>(null)
    /** Tus grupos; null mientras no se han leído nunca. */
    val groups: StateFlow<List<TeamGroup>?> = _groups
    /** El grupo que estabas mirando. */
    val openGroup: Flow<String> = context.socialStore.data.map { it[K.group].orEmpty() }
    suspend fun openGroup(id: String) { context.socialStore.edit { it[K.group] = id } }

    /** Tus últimas dos semanas, día por día: entrenaste, descansabas o te tocaba. Es todo lo que el grupo recibe. */
    private suspend fun pushDays() {
        val p = repo.profile.first(); val t = repo.today(); val from = t.minusDays(13)
        val days = repo.daysBetween(from, t).first().associateBy { it.epochDay }
        val stop = repo.activeInjuries.first().filter { com.forja.app.domain.InjuryRules.stopsAll(listOf(it)) }.minOfOrNull { it.day }
        val states = buildJsonObject {
            (0L..13L).map { from.plusDays(it) }.forEach { d -> put(d.toString(), com.forja.app.domain.GroupRules.state(days[d.toEpochDay()], d, p.activeDays, stop != null && d.toEpochDay() >= stop)) }
        }
        SocialApi.rpc("forja_days", auth(acc()).withArgs("p_plan" to buildJsonArray { p.activeDays.forEach { add(JsonPrimitive(it)) } }, "p_days" to states))
    }

    /** Sube tus días y trae los grupos. Las fotos viajan una vez al día o cuando llega alguien nuevo. */
    suspend fun refreshGroups() {
        val a = account.first() ?: return
        if (_groups.value == null) loadCache()
        val old = _groups.value.orEmpty(); val day = repo.today().toString()
        suspend fun ask(photos: Boolean) = ForjaJson.decodeFromString(ListSerializer(TeamGroup.serializer()),
            SocialApi.rpc("forja_groups", auth(a).withArgs("p_day" to JsonPrimitive(day), "p_photos" to JsonPrimitive(photos))).takeIf { it != "null" } ?: "[]")
        if (old.isNotEmpty()) pushDays()
        val known = old.flatMap { it.members }.associateBy { it.id }
        val withPhotos = known.isEmpty() || context.socialStore.data.first()[K.groupPhotos] != day
        var list = ask(withPhotos); var fresh = withPhotos
        if (!withPhotos && list.any { g -> g.members.any { it.id !in known } }) { list = ask(true); fresh = true }
        if (!fresh) list = list.map { g -> g.copy(members = g.members.map { m -> if (m.blocked) m else m.copy(photo = known[m.id]?.photo.orEmpty()) }) }
        _groups.value = list
        context.socialStore.edit { it[K.groups] = ForjaJson.encodeToString(ListSerializer(TeamGroup.serializer()), list); if (fresh) it[K.groupPhotos] = day }
    }

    private suspend fun entered(res: String): String {
        val id = res.trim().trim('"'); openGroup(id)
        runCatching { pushStats(); pushDays() }
        context.socialStore.edit { it.remove(K.groupPhotos) }
        refreshGroups()
        return id
    }

    suspend fun createGroup(name: String, color: String, rule: String): String = entered(SocialApi.rpc("forja_group_create",
        auth(acc()).withArgs("p_name" to JsonPrimitive(name), "p_color" to JsonPrimitive(color), "p_rule" to JsonPrimitive(rule), "p_day" to JsonPrimitive(repo.today().toString()))))

    suspend fun joinGroup(code: String): String = entered(SocialApi.rpc("forja_group_join", auth(acc()).withArgs("p_code" to JsonPrimitive(code), "p_day" to JsonPrimitive(repo.today().toString()))))

    /** Solo quien está a cargo. Una meta de 0 vuelve a la automática. */
    suspend fun editGroup(id: String, name: String, color: String, rule: String, goal: Int) {
        SocialApi.rpc("forja_group_edit", auth(acc()).withArgs("p_group" to JsonPrimitive(id), "p_name" to JsonPrimitive(name), "p_color" to JsonPrimitive(color), "p_rule" to JsonPrimitive(rule), "p_goal" to JsonPrimitive(goal)))
        refreshGroups()
    }

    /** Te vas tú o, si estás a cargo, sacas a [member]. */
    suspend fun leaveGroup(id: String, member: String? = null) {
        val body = auth(acc()).withArgs("p_group" to JsonPrimitive(id))
        SocialApi.rpc("forja_group_leave", if (member == null) body else body.withArgs("p_member" to JsonPrimitive(member)))
        refreshGroups()
    }

    suspend fun cheer(memberId: String) {
        nudge(memberId, "animo")
        _groups.value = _groups.value?.map { g -> g.copy(members = g.members.map { if (it.id == memberId) it.copy(cheered = true) else it }) }
    }

    suspend fun reactInGroup(eventId: Long, kind: String) {
        fun FeedEvent.flip(): FeedEvent {
            val on = kind !in mine; val n = if (on) 1 else -1
            return copy(mine = if (on) mine + kind else mine - kind, vamos = vamos + if (kind == "vamos") n else 0, punos = punos + if (kind == "punos") n else 0, fuego = fuego + if (kind == "fuego") n else 0)
        }
        fun turn() { _groups.value = _groups.value?.map { g -> g.copy(feed = g.feed.map { if (it.id == eventId) it.flip() else it }) } }
        turn()
        runCatching { SocialApi.rpc("forja_react", auth(acc()).withArgs("p_event" to JsonPrimitive(eventId), "p_kind" to JsonPrimitive(kind))) }.onFailure { turn(); throw it }
    }

    /** El aviso de la tarde: como mucho uno al día, y solo si tu entrenamiento puede cambiar el resultado. */
    suspend fun groupAtRisk(hour: Int): TeamGroup? {
        val day = repo.today()
        if (hour !in 18..21 || context.socialStore.data.first()[K.groupAlert] == day.toString()) return null
        if (!repo.settings.reminders.first() || "GROUP" in repo.settings.alerts.first().off) return null
        return com.forja.app.domain.GroupRules.nudgeMe(_groups.value.orEmpty(), day)?.also { context.socialStore.edit { it[K.groupAlert] = day.toString() } }
    }

    suspend fun inbox(): List<Nudge> {
        val a = account.first() ?: return emptyList()
        val res = SocialApi.rpc("forja_inbox", auth(a))
        return ForjaJson.decodeFromString(ListSerializer(Nudge.serializer()), res)
    }

    val canShare: Flow<Boolean> = account.map { it != null && SocialApi.enabled }

    /** Cuenta un avance a tu equipo (una vez por tipo y día). */
    suspend fun shareProgress(kind: String, text: String) {
        val a = account.first() ?: return
        SocialApi.rpc("forja_push_stats", auth(a).withArgs("p_stats" to statsJson(), "p_event_kind" to JsonPrimitive(kind), "p_event_text" to JsonPrimitive(text.take(140))))
        runCatching { refreshAll() }
    }

    private suspend fun statsJson(): JsonObject {
        val s = repo.currentStreaks()
        val day = repo.dayFlow().first()
        val trained = day?.trained == true
        val perfect = trained && day?.ateWell == true
        return buildJsonObject {
            put("streak", s.train); put("best", s.bestTrain); put("food", s.food)
            put("active_total", repo.activeDaysCount()); put("perfect_total", repo.perfectDaysCount())
            put("week", buildJsonArray { s.week.forEach { add(JsonPrimitive(it.trained)) } })
            put("trained_today", trained); put("perfect_today", perfect)
            put("station", if (!trained) "" else stationFor(repo.lastSessionToday(), day?.adaptation.orEmpty()))
        }
    }

    /** Sube tus estadísticas públicas y, si corresponde, una "chispa" para tus amigos. */
    suspend fun pushStats() {
        val a = account.first() ?: return
        if (!SocialApi.enabled) return
        val s = repo.currentStreaks()
        val day = repo.dayFlow().first()
        val trained = day?.trained == true
        val perfect = trained && day?.ateWell == true
        val stats = statsJson()
        val events = mutableListOf<Pair<String, String>>()
        if (trained) {
            val last = repo.lastSessionToday()
            events += "train" to when {
                last == null -> "marcó su entrenamiento de hoy."
                last.type == SessionType.CLASS.name -> "fue a ${last.title} · ${last.minutes} min."
                last.type == SessionType.SPORT_TEAM.name || last.type == SessionType.SPORT_SOLO.name -> "jugó ${last.title.lowercase()} · ${last.minutes} min."
                else -> "completó ${last.title} · ${last.minutes} min."
            }
        }
        if (perfect) events += "perfect" to "cerró un día perfecto: entrenó y comió sano."
        val level = FlameLevel.of(s.train)
        val lastLevel = context.socialStore.data.first()[K.lastLevel]
        if (level != FlameLevel.NONE && level != FlameLevel.SPARK && lastLevel != level.name) {
            events += "level" to "llegó a ${level.label}: ${s.train} días seguidos."
            context.socialStore.edit { it[K.lastLevel] = level.name }
        }
        if (events.isEmpty()) {
            SocialApi.rpc("forja_push_stats", auth(a).withArgs("p_stats" to stats))
        } else events.forEach { (kind, text) ->
            SocialApi.rpc("forja_push_stats", auth(a).withArgs("p_stats" to stats, "p_event_kind" to JsonPrimitive(kind), "p_event_text" to JsonPrimitive(text)))
        }
        if (!_groups.value.isNullOrEmpty()) runCatching { refreshGroups() }
    }

    private fun stationFor(last: SessionEntry?, adaptation: String): String {
        if (adaptation == "REST") return "mat"
        last ?: return "rack"
        val t = last.title.lowercase()
        return when {
            last.type == SessionType.CLASS.name -> when (GymClasses.get(last.title).work) {
                ClassWork.MOBILITY -> "mat"; ClassWork.STRENGTH -> "rack"; else -> "cardio"
            }
            last.type == SessionType.SPORT_TEAM.name || last.type == SessionType.SPORT_SOLO.name -> "court"
            listOf("cardio", "correr", "trote", "bici", "hiit", "natación", "caminata").any { it in t } -> "cardio"
            listOf("movilidad", "yoga", "estir", "descanso").any { it in t } -> "mat"
            else -> "rack"
        }
    }

    private var pushJob: Job? = null

    /** Sincroniza unos segundos después del último cambio, para no enviar de más. */
    fun pushSoon(scope: CoroutineScope) {
        pushJob?.cancel()
        pushJob = scope.launch { delay(2500); runCatching { pushStats() } }
    }

    companion object {
        /** Cambia cuando cambian las condiciones, y se vuelven a pedir. */
        private const val TERMS = "2027-01"
        private const val CHANNEL = "forja_amigos"

        fun notifyInvite(context: Context, i: DuoInvite) {
            if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
            context.getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel(CHANNEL, "Amigos", NotificationManager.IMPORTANCE_DEFAULT))
            val pi = PendingIntent.getActivity(context, 5, Intent(context, ForjaActivity::class.java).putExtra(com.forja.app.work.DeepLink.EXTRA, if (i.plan.done) "compartida/${i.id}" else "inicio"), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            val n = NotificationCompat.Builder(context, CHANNEL).setSmallIcon(R.drawable.ic_launcher_mono)
                .setContentTitle(if (i.plan.done) "${i.from} te compartió su rutina" else "${i.from} te invita a entrenar")
                .setContentText(if (i.plan.done) "${i.title}, ${i.plan.main.size} ${if (i.plan.main.size == 1) "ejercicio" else "ejercicios"}. Toca para verla." else "${i.title}. Ábrela en Inicio.")
                .setLargeIcon(com.forja.app.ui.components.PudoArt.portrait(context, com.forja.app.domain.PudoMood.STRONG))
                .setContentIntent(pi).setAutoCancel(true).build()
            runCatching { NotificationManagerCompat.from(context).notify(98, n) }
        }

        fun notifyReports(context: Context, reports: List<Report>) {
            if (reports.isEmpty()) return
            if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
            context.getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel(CHANNEL, "Amigos", NotificationManager.IMPORTANCE_DEFAULT))
            val open = Intent(context, ForjaActivity::class.java).putExtra(com.forja.app.work.DeepLink.EXTRA, "reports")
            val pi = PendingIntent.getActivity(context, 4, open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            val n = NotificationCompat.Builder(context, CHANNEL).setSmallIcon(R.drawable.ic_launcher_mono)
                .setContentTitle(if (reports.size == 1) "Llegó un reporte" else "Llegaron ${reports.size} reportes")
                .setContentText(reports.first().body.ifBlank { "Toca para revisarlo" }.take(120))
                .setContentIntent(pi).setAutoCancel(true).build()
            runCatching { NotificationManagerCompat.from(context).notify(99, n) }
        }

        fun notifyNudges(context: Context, nudges: List<Nudge>) {
            if (nudges.isEmpty()) return
            if (Build.VERSION.SDK_INT >= 33 &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) return
            val nm = context.getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "Amigos", NotificationManager.IMPORTANCE_DEFAULT))
            val pi = PendingIntent.getActivity(context, 3, Intent(context, ForjaActivity::class.java).putExtra(com.forja.app.work.DeepLink.EXTRA, "grupo"), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            nudges.forEach { n ->
                val text = if (n.kind == "duelo") "${n.from} te retó a un duelo: ¿quién suma más días activos esta semana?"
                else "${n.from} te manda ánimo para hoy."
                val notification = NotificationCompat.Builder(context, CHANNEL)
                    .setSmallIcon(R.drawable.ic_launcher_mono)
                    .setContentTitle(if (n.kind == "duelo") "¡Duelo!" else "¡Ánimo!")
                    .setContentText(text)
                    .setLargeIcon(com.forja.app.ui.components.PudoArt.portrait(context, if (n.kind == "duelo") com.forja.app.domain.PudoMood.STRONG else com.forja.app.domain.PudoMood.PROUD))
                    .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                    .setContentIntent(pi).setAutoCancel(true).build()
                runCatching { NotificationManagerCompat.from(context).notify(100 + (n.id % 1000).toInt(), notification) }
            }
        }

        fun schedule(context: Context) {
            val req = PeriodicWorkRequestBuilder<SocialWorker>(15, TimeUnit.MINUTES)   // lo mínimo que permite Android
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork("forja_social", ExistingPeriodicWorkPolicy.UPDATE, req)
        }
    }
}

/** Cada 15 minutos mira si te mandaron una rutina, ánimo o un duelo; una vez por hora, además, pone al día tus rachas y grupos. */
class SocialWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        if (!SocialApi.enabled) return Result.success()
        val social = (applicationContext as ForjaApp).social
        runCatching { social.loadCache() }
        runCatching { if (social.fullSyncDue()) social.pushStats() }
        runCatching { social.groupAtRisk(java.time.LocalTime.now().hour)?.let { com.forja.app.work.Reminders.fireGroup(applicationContext, it) } }
        runCatching { SocialRepository.notifyNudges(applicationContext, social.inbox()) }
        runCatching { social.freshInvite()?.let { SocialRepository.notifyInvite(applicationContext, it) } }
        runCatching { SocialRepository.notifyReports(applicationContext, social.freshReports()) }
        return Result.success()
    }
}
