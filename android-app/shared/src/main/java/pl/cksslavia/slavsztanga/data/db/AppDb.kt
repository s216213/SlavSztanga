package pl.cksslavia.slavsztanga.data.db

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

/**
 * Kolejka zapisu offline (outbox). Rodzaje: log (wpis zawodnika),
 * plan_save / plan_assign / attendance (trener). Każdy wpis należy do
 * konta (userId) i wysyła się tylko po zalogowaniu tego konta — cudze
 * wpisy na urządzeniu nie są widoczne ani wysyłane pod innym kontem.
 * lastError: "conflict:..." = serwer wygrywa, wpis czeka na ręczne
 * rozstrzygnięcie; inny błąd trwały też zostaje, żeby nic nie ginęło.
 */
@Entity(tableName = "outbox")
data class OutboxEntity(
    @PrimaryKey val clientId: String,
    val payload: String,
    val userId: String? = null,
    val kind: String = KIND_LOG,
    val createdAt: Long = 0,
    val lastError: String? = null,
) {
    companion object {
        const val KIND_LOG = "log"
        const val KIND_PLAN_SAVE = "plan_save"
        const val KIND_PLAN_ASSIGN = "plan_assign"
        const val KIND_ATTENDANCE = "attendance"
    }
}

/**
 * Cache odczytu offline: ostatnie dane z serwera per konto i klucz
 * (plan tygodnia, dziennik, rekordy, obecność, panel trenera...).
 * Czyszczony przy wylogowaniu i zmianie konta.
 */
@Entity(tableName = "offline_cache", primaryKeys = ["userId", "cacheKey"])
data class OfflineCacheEntity(
    val userId: String,
    val cacheKey: String,
    val json: String,
    val updatedAt: Long = 0,
)

@Dao
interface OutboxDao {
    @Query("select * from outbox order by createdAt asc")
    suspend fun all(): List<OutboxEntity>

    @Query("select count(*) from outbox where userId = :userId")
    fun countFlow(userId: String): Flow<Int>

    @Query(
        "select count(*) from outbox where userId = :userId " +
            "and lastError like 'conflict:%'",
    )
    fun conflictCountFlow(userId: String): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(row: OutboxEntity)

    @Query("update outbox set lastError = :error where clientId = :id")
    suspend fun markError(id: String, error: String?)

    @Query("delete from outbox where clientId = :id")
    suspend fun delete(id: String)

    /** Wpisy z błędem trwałym bieżącego konta (do pokazania i usunięcia). */
    @Query(
        "select * from outbox where userId = :userId and lastError is not null " +
            "order by createdAt asc",
    )
    fun failedFlow(userId: String): Flow<List<OutboxEntity>>

    /** Usunięcie tylko własnego wpisu — cudzej kolejki nie ruszamy. */
    @Query("delete from outbox where clientId = :id and userId = :userId")
    suspend fun deleteForUser(id: String, userId: String)
}

@Dao
interface CacheDao {
    @Query("select * from offline_cache where userId = :userId and cacheKey = :key")
    suspend fun read(userId: String, key: String): OfflineCacheEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun write(row: OfflineCacheEntity)

    @Query("delete from offline_cache where userId = :userId")
    suspend fun deleteUser(userId: String)

    @Query("delete from offline_cache where userId != :userId")
    suspend fun deleteOthers(userId: String)

    @Query("select max(updatedAt) from offline_cache where userId = :userId")
    fun lastUpdatedFlow(userId: String): Flow<Long?>
}

@Database(
    entities = [OutboxEntity::class, OfflineCacheEntity::class],
    version = 3,
    exportSchema = false,
)
abstract class AppDb : RoomDatabase() {
    abstract fun outbox(): OutboxDao
    abstract fun cache(): CacheDao
}

// v2: outbox kluczowany użytkownikiem, cache planu per użytkownik.
// Stary cache (jeden wiersz bez właściciela) kasujemy, outboxa nie ruszamy.
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE outbox ADD COLUMN userId TEXT")
        db.execSQL("DROP TABLE IF EXISTS schedule_cache")
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS schedule_cache " +
                "(userId TEXT NOT NULL, json TEXT NOT NULL, PRIMARY KEY(userId))",
        )
    }
}

// v3 (1.4.0, tryb offline pełny): ogólny cache per konto+klucz zamiast
// samego planu; outbox zyskuje rodzaj operacji, czas i ostatni błąd
// (konflikty). Istniejący cache planu i wpisy kolejki przechodzą dalej.
val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE outbox ADD COLUMN kind TEXT NOT NULL DEFAULT 'log'")
        db.execSQL("ALTER TABLE outbox ADD COLUMN createdAt INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE outbox ADD COLUMN lastError TEXT")
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS offline_cache (" +
                "userId TEXT NOT NULL, cacheKey TEXT NOT NULL, json TEXT NOT NULL, " +
                "updatedAt INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(userId, cacheKey))",
        )
        db.execSQL(
            "INSERT OR REPLACE INTO offline_cache (userId, cacheKey, json, updatedAt) " +
                "SELECT userId, 'schedule', json, 0 FROM schedule_cache",
        )
        db.execSQL("DROP TABLE IF EXISTS schedule_cache")
    }
}
