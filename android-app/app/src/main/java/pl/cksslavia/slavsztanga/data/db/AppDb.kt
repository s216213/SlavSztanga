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

@Entity(tableName = "outbox")
data class OutboxEntity(
    @PrimaryKey val clientId: String,
    val payload: String,
    val userId: String? = null,
)

@Entity(tableName = "schedule_cache")
data class ScheduleCache(
    @PrimaryKey val userId: String,
    val json: String,
)

@Dao
interface OutboxDao {
    @Query("select * from outbox")
    suspend fun all(): List<OutboxEntity>

    @Query("select count(*) from outbox")
    fun countFlow(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(row: OutboxEntity)

    @Query("delete from outbox where clientId = :id")
    suspend fun delete(id: String)
}

@Dao
interface CacheDao {
    @Query("select * from schedule_cache where userId = :userId")
    suspend fun read(userId: String): ScheduleCache?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun write(row: ScheduleCache)
}

@Database(entities = [OutboxEntity::class, ScheduleCache::class], version = 2, exportSchema = false)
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
