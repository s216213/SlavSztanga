package pl.cksslavia.slavsztanga.data.db

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase

@Entity(tableName = "outbox")
data class OutboxEntity(
    @PrimaryKey val clientId: String,
    val payload: String,
)

@Entity(tableName = "schedule_cache")
data class ScheduleCache(
    @PrimaryKey val id: Int = 1,
    val json: String,
)

@Dao
interface OutboxDao {
    @Query("select * from outbox")
    suspend fun all(): List<OutboxEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(row: OutboxEntity)

    @Query("delete from outbox where clientId = :id")
    suspend fun delete(id: String)
}

@Dao
interface CacheDao {
    @Query("select * from schedule_cache where id = 1")
    suspend fun read(): ScheduleCache?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun write(row: ScheduleCache)
}

@Database(entities = [OutboxEntity::class, ScheduleCache::class], version = 1, exportSchema = false)
abstract class AppDb : RoomDatabase() {
    abstract fun outbox(): OutboxDao
    abstract fun cache(): CacheDao
}
