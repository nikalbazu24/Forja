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
    val foodLevel: Int = 0,                // 0 sin marcar · 1 sano · 2 más o menos · 3 chatarra
    val foodWhat: String = "",             // qué fue (etiquetas separadas por coma)
    val foodWhy: String = "",              // qué pasó (etiquetas separadas por coma)
    val waterMl: Int = 0,                  // agua del día en ml (waterGlasses queda solo para leer respaldos antiguos)
) {
    /** Día sin ninguna marca: ni entrenamiento ni comida. */
    val blank: Boolean get() = !trained && !ateWell && foodLevel == 0
}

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

/** Una serie marcada en el checklist. En ejercicios por tiempo, reps guarda los segundos. */
@kotlinx.serialization.Serializable
@Entity(tableName = "set_logs", primaryKeys = ["epochDay", "exerciseId", "setIndex"])
data class SetLog(
    val epochDay: Long,
    val exerciseId: String,
    val setIndex: Int,
    val weight: Float,
    val reps: Int,
    val createdAt: Long = System.currentTimeMillis(),
)

/** Una evaluación de medidas (la del gimnasio o la tuya). */
@kotlinx.serialization.Serializable
@Entity(tableName = "measures")
data class MeasureEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val epochDay: Long,
    val valuesJson: String,
    val notes: String = "",
    val photo: String = "",
)

/** Un dolor o lesión, con su seguimiento (ver Injury). */
@kotlinx.serialization.Serializable
@Entity(tableName = "injuries")
data class InjuryEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val epochDay: Long,
    val json: String,
    val active: Boolean = true,
)

/** Una comida anotada: qué había en el plato y cómo la marcaste (1 sano, 2 más o menos, 3 chatarra). */
@kotlinx.serialization.Serializable
@Entity(tableName = "meals")
data class MealEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val epochDay: Long,
    val slot: Int,               // 0 desayuno, 1 almuerzo, 2 once, 3 cena, 4 colación
    val name: String,
    val level: Int,
    val itemsJson: String = "[]",
    val photo: String = "",      // miniatura; no va en el respaldo
    val createdAt: Long = System.currentTimeMillis(),
)

/** Lo que registró tu reloj en un día. Un 0 significa que no llegó ese dato. */
@kotlinx.serialization.Serializable
@Entity(tableName = "health")
data class HealthDay(
    @PrimaryKey val epochDay: Long,
    val sleepMin: Int = 0, val sleepStart: Long = 0, val sleepEnd: Long = 0,
    val steps: Int = 0, val meters: Int = 0, val activeKcal: Int = 0,
    val restHr: Int = 0, val weight: Float = 0f,
    val workoutsJson: String = "[]",
)

@Dao
interface ForjaDao {
    // ── Reloj ──
    @Upsert suspend fun upsertHealth(d: HealthDay)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertHealth(l: List<HealthDay>)
    @Query("SELECT * FROM health WHERE epochDay = :day") suspend fun healthDay(day: Long): HealthDay?
    @Query("SELECT * FROM health ORDER BY epochDay") fun healthFlow(): Flow<List<HealthDay>>
    @Query("SELECT * FROM health ORDER BY epochDay") suspend fun allHealth(): List<HealthDay>
    @Query("DELETE FROM health") suspend fun clearHealth()

    // ── Comidas ──
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertMeal(m: MealEntry): Long
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertMeals(l: List<MealEntry>)
    @Query("DELETE FROM meals WHERE id = :id") suspend fun deleteMeal(id: Long)
    @Query("DELETE FROM meals") suspend fun clearMeals()
    @Query("SELECT * FROM meals WHERE epochDay BETWEEN :from AND :to ORDER BY epochDay, slot, id") fun mealsFlow(from: Long, to: Long): Flow<List<MealEntry>>
    @Query("SELECT * FROM meals WHERE epochDay = :day") suspend fun mealsOn(day: Long): List<MealEntry>
    @Query("SELECT id, epochDay, slot, name, level, itemsJson, '' AS photo, createdAt FROM meals") suspend fun allMealsNoPhoto(): List<MealEntry>
    @Query("SELECT * FROM meals ORDER BY createdAt DESC LIMIT 60") suspend fun recentMeals(): List<MealEntry>

    // ── Checklist ──
    @Upsert suspend fun upsertSet(s: SetLog)
    @Query("DELETE FROM set_logs WHERE epochDay = :day AND exerciseId = :ex AND setIndex = :i") suspend fun deleteSet(day: Long, ex: String, i: Int)
    @Query("SELECT * FROM set_logs WHERE epochDay = :day") suspend fun setsOn(day: Long): List<SetLog>
    @Query("SELECT * FROM set_logs WHERE exerciseId = :ex AND epochDay = (SELECT MAX(epochDay) FROM set_logs WHERE exerciseId = :ex AND epochDay < :before) ORDER BY setIndex")
    suspend fun lastSets(ex: String, before: Long): List<SetLog>
    @Query("SELECT * FROM set_logs WHERE exerciseId = :ex AND epochDay = (SELECT MAX(epochDay) FROM set_logs WHERE exerciseId = :ex AND epochDay < :before AND weight > 0) ORDER BY setIndex")
    suspend fun lastWeighted(ex: String, before: Long): List<SetLog>
    @Query("SELECT * FROM set_logs WHERE exerciseId = :ex AND epochDay < :before ORDER BY weight DESC, reps DESC LIMIT 1")
    suspend fun bestSet(ex: String, before: Long): SetLog?
    @Query("SELECT * FROM set_logs ORDER BY epochDay") fun allSetsFlow(): Flow<List<SetLog>>

    // ── Medidas ──
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertMeasure(m: MeasureEntry): Long
    @Query("DELETE FROM measures WHERE id = :id") suspend fun deleteMeasure(id: Long)
    @Query("SELECT * FROM measures ORDER BY epochDay, id") fun measuresFlow(): Flow<List<MeasureEntry>>

    // ── Lesiones ──
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertInjury(i: InjuryEntry): Long
    @Query("DELETE FROM injuries WHERE id = :id") suspend fun deleteInjury(id: Long)
    @Query("SELECT * FROM injuries ORDER BY active DESC, epochDay DESC, id DESC") fun injuriesFlow(): Flow<List<InjuryEntry>>

    @Query("SELECT MIN(epochDay) FROM days") suspend fun firstDay(): Long?
    @Query("SELECT * FROM sessions WHERE epochDay BETWEEN :from AND :to ORDER BY epochDay") suspend fun sessionsBetween(from: Long, to: Long): List<SessionEntry>
    @Query("DELETE FROM sessions WHERE epochDay = :day AND type = :type AND title = :title") suspend fun deleteSessionNamed(day: Long, type: String, title: String)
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

    @Query("SELECT * FROM sessions WHERE id = :id") suspend fun session(id: Long): SessionEntry?
    @Upsert suspend fun updateSession(s: SessionEntry)

    @Query("DELETE FROM set_logs WHERE epochDay = :day") suspend fun deleteSetsOn(day: Long)
    @Query("DELETE FROM set_logs WHERE epochDay = :day AND exerciseId IN (:keys)") suspend fun deleteSetsOf(day: Long, keys: List<String>)

    @Query("DELETE FROM sessions WHERE id = :id")
    suspend fun deleteSession(id: Long)

    @Query("SELECT * FROM sessions ORDER BY epochDay DESC, createdAt DESC LIMIT :limit")
    fun sessionsFlow(limit: Int = 2000): Flow<List<SessionEntry>>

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
    @Query("SELECT * FROM set_logs") suspend fun allSets(): List<SetLog>
    @Query("SELECT * FROM measures") suspend fun allMeasures(): List<MeasureEntry>
    @Query("SELECT * FROM injuries") suspend fun allInjuries(): List<InjuryEntry>
    @Query("DELETE FROM set_logs") suspend fun clearSets()
    @Query("DELETE FROM measures") suspend fun clearMeasures()
    @Query("DELETE FROM injuries") suspend fun clearInjuries()
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertSets(l: List<SetLog>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertMeasures(l: List<MeasureEntry>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertInjuries(l: List<InjuryEntry>)
    @Query("DELETE FROM days") suspend fun clearDays()
    @Query("DELETE FROM sessions") suspend fun clearSessions()
    @Query("DELETE FROM routines") suspend fun clearRoutines()
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertDays(l: List<DayEntry>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertSessions(l: List<SessionEntry>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertRoutines(l: List<RoutineEntry>)
}

@Database(entities = [DayEntry::class, SessionEntry::class, RoutineEntry::class, SetLog::class, MeasureEntry::class, InjuryEntry::class, MealEntry::class, HealthDay::class], version = 8, exportSchema = true)
abstract class ForjaDatabase : RoomDatabase() {
    abstract fun dao(): ForjaDao

    companion object {
        fun create(context: Context): ForjaDatabase =
            Room.databaseBuilder(context, ForjaDatabase::class.java, "forja.db").addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8).build()

        /** v8: datos del reloj, por día. */
        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `health` (`epochDay` INTEGER NOT NULL, `sleepMin` INTEGER NOT NULL, `sleepStart` INTEGER NOT NULL, `sleepEnd` INTEGER NOT NULL, `steps` INTEGER NOT NULL, `meters` INTEGER NOT NULL, `activeKcal` INTEGER NOT NULL, `restHr` INTEGER NOT NULL, `weight` REAL NOT NULL, `workoutsJson` TEXT NOT NULL, PRIMARY KEY(`epochDay`))")
            }
        }

        /** v7: comidas. */
        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `meals` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `epochDay` INTEGER NOT NULL, `slot` INTEGER NOT NULL, `name` TEXT NOT NULL, `level` INTEGER NOT NULL, `itemsJson` TEXT NOT NULL, `photo` TEXT NOT NULL, `createdAt` INTEGER NOT NULL)")
            }
        }

        /** v6: el agua pasa de vasos a mililitros. */
        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE days ADD COLUMN waterMl INTEGER NOT NULL DEFAULT 0")
                db.execSQL("UPDATE days SET waterMl = waterGlasses * 250")
            }
        }

        /** v5: comida detallada, checklist con pesos, medidas y lesiones. */
        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE days ADD COLUMN foodLevel INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE days ADD COLUMN foodWhat TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE days ADD COLUMN foodWhy TEXT NOT NULL DEFAULT ''")
                db.execSQL("UPDATE days SET foodLevel = 1 WHERE ateWell = 1")
                db.execSQL("CREATE TABLE IF NOT EXISTS `set_logs` (`epochDay` INTEGER NOT NULL, `exerciseId` TEXT NOT NULL, `setIndex` INTEGER NOT NULL, `weight` REAL NOT NULL, `reps` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, PRIMARY KEY(`epochDay`, `exerciseId`, `setIndex`))")
                db.execSQL("CREATE TABLE IF NOT EXISTS `measures` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `epochDay` INTEGER NOT NULL, `valuesJson` TEXT NOT NULL, `notes` TEXT NOT NULL, `photo` TEXT NOT NULL)")
                db.execSQL("CREATE TABLE IF NOT EXISTS `injuries` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `epochDay` INTEGER NOT NULL, `json` TEXT NOT NULL, `active` INTEGER NOT NULL)")
            }
        }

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
