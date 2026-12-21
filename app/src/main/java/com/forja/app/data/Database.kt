package com.forja.app.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Upsert
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

/** Un día del calendario: rachas y chequeo de cómo te sientes. */
@kotlinx.serialization.Serializable
@Entity(tableName = "days")
data class DayEntry(
    @PrimaryKey val epochDay: Long,
    val trained: Boolean = false,
    val ateWell: Boolean = false,
    val shieldUsedTrain: Boolean = false,
    val shieldUsedFood: Boolean = false,
    val checkinDone: Boolean = false,
    val sleepHours: Float = 0f,
    val energy: Int = 3,      // 1..5
    val soreness: Int = 1,    // 1..5
    val stress: Int = 2,      // 1..5
    val waterGlasses: Int = 0,
    val pain: Boolean = false,
    val painNote: String = "",
    val swappedRest: Boolean = false,      // este día se cambió por descanso (la rutina se movió)
    val swappedTraining: Boolean = false,  // este día recibió una rutina movida desde otro día
    val routineOverride: Int = -1,         // índice del día de rutina que se hace aquí (si se movió)
    val mood: Int = 0,                     // ánimo del día 1..5 (0 = sin responder)
    val adaptation: String = "",           // adaptación elegida para la rutina de hoy
)

/** Una sesión de actividad física registrada. */
@kotlinx.serialization.Serializable
@Entity(tableName = "sessions")
data class SessionEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val epochDay: Long,
    val type: String,
    val title: String,
    val minutes: Int,
    val effort: Int,          // 1..10 (qué tan duro se sintió)
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val feel: String = "",    // cómo se sintió (etiquetas separadas por coma, opcional)
)

@kotlinx.serialization.Serializable
@Entity(tableName = "routines")
data class RoutineEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val createdAt: Long = System.currentTimeMillis(),
    val active: Boolean = true,
    val planJson: String,
)

@Dao
interface ForjaDao {
    @Query("SELECT * FROM days WHERE epochDay = :day")
    fun dayFlow(day: Long): Flow<DayEntry?>

    @Query("SELECT * FROM days WHERE epochDay = :day")
    suspend fun day(day: Long): DayEntry?

    @Query("SELECT * FROM days WHERE epochDay BETWEEN :from AND :to ORDER BY epochDay")
    fun daysFlow(from: Long, to: Long): Flow<List<DayEntry>>

    @Query("SELECT * FROM days WHERE epochDay BETWEEN :from AND :to ORDER BY epochDay")
    suspend fun days(from: Long, to: Long): List<DayEntry>

    @Upsert
    suspend fun upsertDay(day: DayEntry)

    @Insert
    suspend fun insertSession(s: SessionEntry): Long

    @Query("DELETE FROM sessions WHERE id = :id")
    suspend fun deleteSession(id: Long)

    @Query("SELECT * FROM sessions ORDER BY epochDay DESC, createdAt DESC LIMIT :limit")
    fun sessionsFlow(limit: Int = 200): Flow<List<SessionEntry>>

    @Query("SELECT * FROM sessions WHERE epochDay >= :from ORDER BY epochDay DESC")
    suspend fun sessionsSince(from: Long): List<SessionEntry>

    @Query("SELECT COUNT(*) FROM sessions WHERE epochDay = :day")
    suspend fun sessionCount(day: Long): Int

    @Query("SELECT COUNT(*) FROM days WHERE trained = 1")
    suspend fun activeDaysCount(): Int

    @Query("SELECT COUNT(*) FROM days WHERE trained = 1 AND ateWell = 1")
    suspend fun perfectDaysCount(): Int

    @Query("SELECT * FROM sessions WHERE epochDay = :day ORDER BY createdAt DESC LIMIT 1")
    suspend fun lastSessionOn(day: Long): SessionEntry?

    @Query("SELECT * FROM routines WHERE active = 1 ORDER BY createdAt DESC LIMIT 1")
    fun activeRoutineFlow(): Flow<RoutineEntry?>

    @Query("SELECT * FROM routines WHERE active = 1 ORDER BY createdAt DESC LIMIT 1")
    suspend fun activeRoutine(): RoutineEntry?

    @Query("UPDATE routines SET active = 0")
    suspend fun deactivateRoutines()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRoutine(r: RoutineEntry): Long

    // ── Respaldo ──
    @Query("SELECT * FROM days") suspend fun allDays(): List<DayEntry>
    @Query("SELECT * FROM sessions") suspend fun allSessions(): List<SessionEntry>
    @Query("SELECT * FROM routines") suspend fun allRoutines(): List<RoutineEntry>
    @Query("DELETE FROM days") suspend fun clearDays()
    @Query("DELETE FROM sessions") suspend fun clearSessions()
    @Query("DELETE FROM routines") suspend fun clearRoutines()
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertDays(l: List<DayEntry>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertSessions(l: List<SessionEntry>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertRoutines(l: List<RoutineEntry>)
}

@Database(entities = [DayEntry::class, SessionEntry::class, RoutineEntry::class], version = 4, exportSchema = true)
abstract class ForjaDatabase : RoomDatabase() {
    abstract fun dao(): ForjaDao

    companion object {
        fun create(context: Context): ForjaDatabase =
            Room.databaseBuilder(context, ForjaDatabase::class.java, "forja.db").addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4).build()

        /** v4: cómo se sintió cada sesión. */
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE sessions ADD COLUMN feel TEXT NOT NULL DEFAULT ''")
            }
        }

        /** v3: ánimo del día y adaptación elegida. */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE days ADD COLUMN mood INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE days ADD COLUMN adaptation TEXT NOT NULL DEFAULT ''")
            }
        }

        /** v2: permite cambiar días (mover la rutina) sin perder datos. */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE days ADD COLUMN swappedRest INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE days ADD COLUMN swappedTraining INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE days ADD COLUMN routineOverride INTEGER NOT NULL DEFAULT -1")
            }
        }
    }
}
