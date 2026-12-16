package pl.cksslavia.slavsztanga.data

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.google.gson.Gson
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import pl.cksslavia.slavsztanga.data.db.OutboxDao
import retrofit2.HttpException
import java.io.IOException
import java.util.concurrent.TimeUnit

@HiltWorker
class SyncWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val dao: OutboxDao,
    private val api: SlavApi,
    private val gson: Gson,
    private val session: SessionStore,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        // Bez sesji nie wysyłamy; po zalogowaniu enqueue wywoła SlavApp/TodayViewModel.
        if (session.accessToken().isNullOrBlank()) return Result.success()
        val userId = session.userId()
        // Wpisy innego użytkownika czekają na jego zalogowanie; wpisy sprzed
        // migracji (userId == null) wysyłamy jak dotychczas.
        val rows = dao.all().filter { it.userId == null || userId == null || it.userId == userId }
        if (rows.isEmpty()) return Result.success()

        val parsed = rows.mapNotNull { row ->
            runCatching { gson.fromJson(row.payload, NewLog::class.java) }.getOrNull()
                ?.let { row to it }
        }
        // Same uszkodzone wpisy: zostają w outboxie, ale bez pętli ponowień.
        if (parsed.isEmpty()) return Result.failure()

        return try {
            api.sync(SyncBody(parsed.map { it.second }))
            parsed.forEach { dao.delete(it.first.clientId) }
            Result.success()
        } catch (_: IOException) {
            retryOrFail()
        } catch (e: HttpException) {
            // Błąd HTTP nie kasuje outboxa. 5xx/429/408 ponawiamy z backoffem,
            // inne 4xx wymagają poprawki danych, więc kończymy bez kasowania.
            if (e.code() == 408 || e.code() == 429 || e.code() >= 500) retryOrFail() else Result.failure()
        } catch (_: Exception) {
            retryOrFail()
        }
    }

    private fun retryOrFail(): Result =
        if (runAttemptCount >= 5) Result.failure() else Result.retry()

    companion object {
        private const val UNIQUE_NAME = "slav-sync"

        fun enqueue(context: Context) {
            val request = OneTimeWorkRequestBuilder<SyncWorker>()
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .build(),
                )
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                UNIQUE_NAME,
                ExistingWorkPolicy.APPEND_OR_REPLACE,
                request,
            )
        }
    }
}
