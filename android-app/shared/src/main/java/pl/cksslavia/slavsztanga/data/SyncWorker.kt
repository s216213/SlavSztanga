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
import pl.cksslavia.slavsztanga.data.db.OutboxEntity
import pl.cksslavia.slavsztanga.util.SyncDecision
import pl.cksslavia.slavsztanga.util.SyncLogic
import retrofit2.HttpException
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Synchronizacja kolejki offline obu aplikacji.
 *
 * - wpisy zawodnika (log) idą paczką POST /sync; wynik per wpis:
 *   ok = usuń, assignment_gone = dosyłać jako trening wolny (plan
 *   zniknął, serie nie giną), inny błąd = wpis zostaje z komunikatem;
 * - operacje trenera (plan_save/plan_assign/attendance) idą pojedynczo
 *   w kolejności zapisu; 409 przy edycji planu = konflikt (serwer
 *   wygrywa, wpis oznaczony, szkic zostaje na telefonie);
 * - sieć/5xx = ponowienie z backoffem; wpisy innego konta czekają na
 *   jego zalogowanie i nigdy nie wysyłają się pod cudzym kontem.
 */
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
        if (session.accessToken().isNullOrBlank()) return Result.success()
        // Flaga offline=false: kolejka jest wyłączona, nic nie wysyłamy.
        if (!FlagStore.cached(applicationContext).offline) return Result.success()
        // Tylko wpisy bieżącego konta: bez userId nic nie wysyłamy, a wpisy
        // bez właściciela (stare wersje) nigdy nie idą pod cudzym kontem.
        val userId = session.userId()?.takeIf { it.isNotBlank() } ?: return Result.success()
        val rows = dao.all().filter { it.userId == userId }
            .filter { !SyncLogic.isBlockedError(it.lastError) }
        if (rows.isEmpty()) return Result.success()

        var retry = false
        val logs = rows.filter { it.kind == OutboxEntity.KIND_LOG }
        if (logs.isNotEmpty()) {
            retry = syncLogs(logs) || retry
        }
        for (row in rows.filter { it.kind != OutboxEntity.KIND_LOG }) {
            retry = syncTrainerRow(row) || retry
        }
        return if (retry) retryOrFail() else Result.success()
    }

    /** true = trzeba ponowić (sieć/serwer), false = rozstrzygnięte. */
    private suspend fun syncLogs(rows: List<OutboxEntity>): Boolean {
        val parsed = mutableListOf<Pair<OutboxEntity, NewLog>>()
        for (row in rows) {
            val log = runCatching { gson.fromJson(row.payload, NewLog::class.java) }.getOrNull()
            if (log == null) {
                // Nieparsowalny wpis: błąd trwały z możliwością usunięcia,
                // zamiast cichego wiszenia w kolejce na zawsze.
                dao.markError(row.clientId, "invalid:Uszkodzony wpis treningu — nie da się go wysłać. Możesz go usunąć.")
            } else {
                parsed += row to log
            }
        }
        if (parsed.isEmpty()) return false
        val response = try {
            api.sync(SyncBody(parsed.map { it.second }))
        } catch (_: IOException) {
            return true
        } catch (e: HttpException) {
            return SyncLogic.classifyHttp(e.code()) == SyncDecision.RETRY
        } catch (_: Exception) {
            return true
        }
        val byClient = parsed.associateBy { it.second.clientId }
        var retry = false
        for (result in response.results) {
            val (row, log) = byClient[result.clientId] ?: continue
            when (SyncLogic.classifySyncCode(result.code)) {
                SyncDecision.DONE -> dao.delete(row.clientId)
                SyncDecision.RESEND_FREE -> retry = resendFree(row, log) || retry
                SyncDecision.CONFLICT ->
                    dao.markError(row.clientId, "conflict:${result.error ?: "konflikt zapisu"}")
                else -> dao.markError(row.clientId, result.error ?: "Serwer odrzucił wpis")
            }
        }
        return retry
    }

    /** Plan zniknął w międzyczasie: serie dochodzą jako trening wolny. */
    private suspend fun resendFree(row: OutboxEntity, log: NewLog): Boolean {
        val free = log.copy(
            assignmentId = null,
            title = log.title ?: "Trening z planu (zapis offline)",
        )
        return try {
            api.createLog(free)
            dao.delete(row.clientId)
            false
        } catch (_: com.google.gson.JsonParseException) {
            dao.markError(row.clientId, "invalid:Uszkodzony wpis kolejki — nie da się go wysłać. Możesz go usunąć.")
            false
        } catch (_: NullPointerException) {
            // Gson potrafi zwrócić null dla payloadu "null" — wpis uszkodzony.
            dao.markError(row.clientId, "invalid:Uszkodzony wpis kolejki — nie da się go wysłać. Możesz go usunąć.")
            false
        } catch (_: IOException) {
            true
        } catch (e: HttpException) {
            if (SyncLogic.classifyHttp(e.code()) == SyncDecision.RETRY) {
                true
            } else {
                dao.markError(row.clientId, "Serwer odrzucił wpis (${e.code()})")
                false
            }
        } catch (_: Exception) {
            true
        }
    }

    private suspend fun syncTrainerRow(row: OutboxEntity): Boolean {
        return try {
            when (row.kind) {
                OutboxEntity.KIND_PLAN_SAVE -> {
                    val queued = gson.fromJson(row.payload, QueuedPlanSave::class.java)
                    val saved = if (queued.planId == null) {
                        api.createPlanQueued(
                            queued.body.copy(clientId = queued.clientId),
                        )
                    } else {
                        api.patchPlanQueued(
                            queued.planId,
                            queued.body.copy(baseUpdatedAt = queued.baseUpdatedAt),
                        )
                    }
                    api.replacePlanItemsQueued(
                        saved.id,
                        PlanItemsSaveBody(
                            items = queued.items,
                            baseUpdatedAt = saved.updatedAt ?: queued.baseUpdatedAt,
                        ),
                    )
                }
                OutboxEntity.KIND_PLAN_ASSIGN -> {
                    val queued = gson.fromJson(row.payload, QueuedPlanAssign::class.java)
                    api.assignPlanQueued(
                        queued.planId,
                        AssignSaveBody(
                            date = queued.date,
                            athleteIds = queued.athleteIds,
                            groupId = queued.groupId,
                            clientId = queued.clientId,
                        ),
                    )
                }
                OutboxEntity.KIND_ATTENDANCE -> {
                    val body = gson.fromJson(row.payload, AttendanceSaveBody::class.java)
                    api.markAttendanceQueued(body)
                }
                else -> {
                    dao.markError(row.clientId, "invalid:Nieznany rodzaj wpisu kolejki — możesz go usunąć.")
                    return false
                }
            }
            dao.delete(row.clientId)
            false
        } catch (_: IOException) {
            true
        } catch (e: HttpException) {
            when (SyncLogic.classifyHttp(e.code())) {
                SyncDecision.RETRY -> true
                SyncDecision.CONFLICT -> {
                    dao.markError(
                        row.clientId,
                        "conflict:Plan zmienił się na serwerze — szkic został na telefonie",
                    )
                    false
                }
                else -> {
                    dao.markError(row.clientId, "Serwer odrzucił zapis (${e.code()})")
                    false
                }
            }
        } catch (_: Exception) {
            true
        }
    }

    private fun retryOrFail(): Result =
        if (runAttemptCount >= 5) Result.failure() else Result.retry()

    companion object {
        private const val UNIQUE_NAME = "slav-sync"

        fun enqueue(context: Context) {
            if (!FlagStore.cached(context).offline) return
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
