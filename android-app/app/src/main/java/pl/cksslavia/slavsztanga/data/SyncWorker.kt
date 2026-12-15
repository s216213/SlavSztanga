package pl.cksslavia.slavsztanga.data

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.google.gson.Gson
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import pl.cksslavia.slavsztanga.data.db.OutboxDao

@HiltWorker
class SyncWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val dao: OutboxDao,
    private val api: SlavApi,
    private val gson: Gson,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val rows = dao.all()
        if (rows.isEmpty()) return Result.success()
        return try {
            val logs = rows.map { gson.fromJson(it.payload, NewLog::class.java) }
            api.sync(SyncBody(logs))
            rows.forEach { dao.delete(it.clientId) }
            Result.success()
        } catch (_: Exception) {
            Result.retry()
        }
    }
}
