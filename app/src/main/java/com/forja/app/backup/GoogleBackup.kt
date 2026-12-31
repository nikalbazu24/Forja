package com.forja.app.backup

import android.content.Context
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.forja.app.BuildConfig
import com.forja.app.data.DayEntry
import com.forja.app.data.ForjaJson
import com.forja.app.data.ForjaRepository
import com.forja.app.data.RoutineEntry
import com.forja.app.data.SessionEntry
import com.forja.app.data.SocialApi
import com.forja.app.data.SocialRepository
import com.forja.app.widget.WidgetUpdater
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.security.SecureRandom

private val Context.rawBackup by preferencesDataStore(name = "forja_backup")
private val Context.backupStore get() = com.forja.app.data.SafeStore(rawBackup)

@Serializable
data class BackupData(
    val v: Int = 1,
    val at: Long = 0,
    val settings: Map<String, String> = emptyMap(),
    val social: Map<String, String> = emptyMap(),
    val days: List<DayEntry> = emptyList(),
    val sessions: List<SessionEntry> = emptyList(),
    val routines: List<RoutineEntry> = emptyList(),
    val sets: List<com.forja.app.data.SetLog> = emptyList(),
    val measures: List<com.forja.app.data.MeasureEntry> = emptyList(),
    val injuries: List<com.forja.app.data.InjuryEntry> = emptyList(),
    val meals: List<com.forja.app.data.MealEntry> = emptyList(),   // sin fotos
    val health: List<com.forja.app.data.HealthDay> = emptyList(),
)

data class BackupState(val email: String?, val lastBackup: Long)

class BackupException(msg: String) : Exception(msg)

/**
 * Respaldo con Google: inicia sesión con tu cuenta de Google (Supabase Auth)
 * y guarda una copia de todo (perfil, rachas, sesiones, rutina y cuenta de amigos).
 */
class GoogleBackup(private val context: Context, private val repo: ForjaRepository, private val social: SocialRepository) {
    private object K {
        val access = stringPreferencesKey("access")
        val refresh = stringPreferencesKey("refresh")
        val expires = longPreferencesKey("expires")
        val email = stringPreferencesKey("email")
        val last = longPreferencesKey("last_backup")
    }

    val state: Flow<BackupState> = context.backupStore.data.map { BackupState(it[K.email], it[K.last] ?: 0L) }

    // ───────── Sesión ─────────

    /** Abre el selector de cuentas de Google. Necesita el contexto de la pantalla (Activity). */
    suspend fun signIn(activityContext: Context): String {
        if (!enabled) throw BackupException("El inicio con Google aún no está configurado.")
        val raw = ByteArray(24).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }
        val hashed = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray()).joinToString("") { "%02x".format(it) }
        // 1º el botón "Acceder con Google" (muestra todas las cuentas); si falla, el selector clásico.
        val cm = CredentialManager.create(activityContext)
        val signIn = GetSignInWithGoogleOption.Builder(BuildConfig.GOOGLE_WEB_CLIENT_ID).setNonce(hashed).build()
        val classic = GetGoogleIdOption.Builder()
            .setServerClientId(BuildConfig.GOOGLE_WEB_CLIENT_ID)
            .setFilterByAuthorizedAccounts(false)
            .setAutoSelectEnabled(false)
            .setNonce(hashed)
            .build()
        val result = try {
            cm.getCredential(activityContext, GetCredentialRequest.Builder().addCredentialOption(signIn).build())
        } catch (e: GetCredentialCancellationException) {
            throw BackupException("Cancelaste el inicio de sesión.")
        } catch (e: GetCredentialException) {
            try {
                cm.getCredential(activityContext, GetCredentialRequest.Builder().addCredentialOption(classic).build())
            } catch (e2: GetCredentialCancellationException) {
                throw BackupException("Cancelaste el inicio de sesión.")
            } catch (e2: GetCredentialException) {
                throw BackupException(explain(e2))
            }
        }
        val cred = result.credential
        if (cred !is CustomCredential || cred.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) throw BackupException("No se pudo leer tu cuenta de Google (${cred.type}).")
        val idToken = GoogleIdTokenCredential.createFrom(cred.data).idToken
        val body = buildJsonObject { put("provider", "google"); put("id_token", idToken); put("nonce", raw) }
        val res = http("POST", "/auth/v1/token?grant_type=id_token", body.toString(), null)
        return saveSession(res)
    }

    private fun explain(e: GetCredentialException): String = when (e) {
        is NoCredentialException -> "Google no encontró una cuenta en este teléfono. Revisa que tengas tu cuenta agregada en Android y prueba de nuevo. (Si recién publicamos esta versión, puede faltar registrar su firma en Google.)"
        else -> "Google respondió: ${e.message ?: e.type} [${e.javaClass.simpleName}]"
    }

    private suspend fun saveSession(res: String): String {
        val o = ForjaJson.parseToJsonElement(res).jsonObject
        val access = o["access_token"]?.jsonPrimitive?.content ?: throw BackupException("Google no devolvió una sesión.")
        val refresh = o["refresh_token"]?.jsonPrimitive?.content.orEmpty()
        val expiresIn = o["expires_in"]?.jsonPrimitive?.longOrNull ?: 3600L
        val email = o["user"]?.jsonObject?.get("email")?.jsonPrimitive?.content.orEmpty()
        context.backupStore.edit {
            it[K.access] = access; it[K.refresh] = refresh
            it[K.expires] = System.currentTimeMillis() + (expiresIn - 60) * 1000
            if (email.isNotBlank()) it[K.email] = email
        }
        return email
    }

    private suspend fun token(): String {
        val p = context.backupStore.data.first()
        val access = p[K.access] ?: throw BackupException("Inicia sesión con Google primero.")
        if ((p[K.expires] ?: 0L) > System.currentTimeMillis()) return access
        val refresh = p[K.refresh] ?: throw BackupException("Tu sesión expiró. Vuelve a iniciar con Google.")
        val res = http("POST", "/auth/v1/token?grant_type=refresh_token", buildJsonObject { put("refresh_token", refresh) }.toString(), null)
        saveSession(res)
        return context.backupStore.data.first()[K.access]!!
    }

    /** Borra el respaldo y tu usuario del servidor, y cierra la sesión en este teléfono. */
    suspend fun deleteRemote() {
        job?.cancel()
        http("POST", "/rest/v1/rpc/forja_backup_delete", "{}", token())
        signOut()
    }

    suspend fun signOut() { context.backupStore.edit { it.clear() } }

    // ───────── Respaldo ─────────

    suspend fun backupNow() {
        val dao = repo.backupDao
        val data = BackupData(
            at = System.currentTimeMillis(),
            settings = repo.settings.exportPrefs(),
            social = social.exportPrefs(),
            days = dao.allDays(), sessions = dao.allSessions(), routines = dao.allRoutines(),
            sets = dao.allSets(), measures = dao.allMeasures(), injuries = dao.allInjuries(), meals = dao.allMealsNoPhoto(), health = dao.allHealth(),
        )
        val dataJson = ForjaJson.encodeToString(BackupData.serializer(), data)
        val uid = userId()
        val row = "{\"user_id\":\"$uid\",\"data\":$dataJson,\"updated_at\":\"now()\"}"
        http("POST", "/rest/v1/backups?on_conflict=user_id", row.replace("\"now()\"", "\"${java.time.Instant.now()}\""), token(),
            extra = mapOf("Prefer" to "resolution=merge-duplicates,return=minimal"))
        context.backupStore.edit { it[K.last] = data.at }
    }

    /** Fecha (ms) del respaldo guardado en la nube, o null si no hay. */
    suspend fun remoteBackupAt(): Long? {
        val res = http("GET", "/rest/v1/backups?select=data->at", null, token())
        val arr = ForjaJson.parseToJsonElement(res).jsonArray
        return arr.firstOrNull()?.jsonObject?.values?.firstOrNull()?.jsonPrimitive?.longOrNull
    }

    /** Reemplaza todo lo del teléfono por el respaldo de la nube. */
    suspend fun restore(): Boolean {
        val res = http("GET", "/rest/v1/backups?select=data", null, token())
        val arr = ForjaJson.parseToJsonElement(res).jsonArray
        val obj = arr.firstOrNull()?.jsonObject?.get("data") as? JsonObject ?: return false
        val data = ForjaJson.decodeFromJsonElement(BackupData.serializer(), obj)
        val dao = repo.backupDao
        dao.clearDays(); dao.clearSessions(); dao.clearRoutines(); dao.clearSets(); dao.clearMeasures(); dao.clearInjuries(); dao.clearMeals(); dao.clearHealth()
        dao.insertDays(data.days.map { if (it.waterMl == 0 && it.waterGlasses > 0) it.copy(waterMl = it.waterGlasses * 250) else it }); dao.insertSessions(data.sessions); dao.insertRoutines(data.routines)
        dao.insertSets(data.sets); dao.insertMeasures(data.measures); dao.insertInjuries(data.injuries); dao.insertMeals(data.meals); dao.insertHealth(data.health)
        social.importPrefs(data.social)
        repo.settings.importPrefs(data.settings)
        context.backupStore.edit { it[K.last] = data.at }
        runCatching { social.refreshAll() }
        runCatching { WidgetUpdater.updateAll(context) }
        return true
    }

    private var job: Job? = null

    /** Respaldo automático, un minuto después del último cambio. */
    fun backupSoon(scope: CoroutineScope) {
        job?.cancel()
        job = scope.launch {
            delay(60_000)
            if (context.backupStore.data.first()[K.access] != null) runCatching { backupNow() }
        }
    }

    private suspend fun userId(): String {
        val res = http("GET", "/auth/v1/user", null, token())
        return ForjaJson.parseToJsonElement(res).jsonObject["id"]?.jsonPrimitive?.content ?: throw BackupException("No se pudo leer tu usuario.")
    }

    private suspend fun http(method: String, path: String, body: String?, bearer: String?, extra: Map<String, String> = emptyMap()): String = withContext(Dispatchers.IO) {
        val conn = (URL(BuildConfig.SUPABASE_URL + path).openConnection() as HttpURLConnection).apply {
            requestMethod = method; connectTimeout = 15000; readTimeout = 30000
            setRequestProperty("apikey", BuildConfig.SUPABASE_KEY)
            setRequestProperty("Authorization", "Bearer ${bearer ?: BuildConfig.SUPABASE_KEY}")
            setRequestProperty("Content-Type", "application/json")
            extra.forEach { (k, v) -> setRequestProperty(k, v) }
            if (body != null) { doOutput = true; outputStream.use { it.write(body.toByteArray()) } }
        }
        val code = conn.responseCode
        val text = (if (code in 200..299) conn.inputStream else conn.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
        if (code !in 200..299) throw BackupException(if ("provider_disabled" in text) "Tu cuenta de Google está bien, pero el respaldo aún no está encendido en el servidor de Forja. Falta activar Google en Supabase." else when (code) {
            400, 422 -> "El servidor rechazó la cuenta de Google ($code): ${text.take(160)}"
            401, 403 -> "Tu sesión expiró. Vuelve a iniciar con Google."
            else -> "No se pudo conectar con el respaldo ($code)."
        })
        text
    }

    companion object {
        val enabled: Boolean get() = BuildConfig.GOOGLE_WEB_CLIENT_ID.isNotBlank() && SocialApi.enabled
    }
}
