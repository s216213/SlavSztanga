package pl.cksslavia.slavsztanga.data

import com.google.gson.Gson
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import pl.cksslavia.slavsztanga.data.db.CacheDao
import pl.cksslavia.slavsztanga.data.db.OfflineCacheEntity
import pl.cksslavia.slavsztanga.data.db.OutboxDao
import pl.cksslavia.slavsztanga.data.db.OutboxEntity
import java.lang.reflect.Type
import javax.inject.Inject
import javax.inject.Singleton

/** Dane z cache offline wraz z czasem ostatniego pobrania z serwera. */
data class Cached<T>(val value: T, val updatedAt: Long)

/**
 * Cache odczytu i kolejka zapisu offline, zawsze w zakresie bieżącego
 * konta. Cache czyścimy przy wylogowaniu/zmianie konta; kolejka zapisu
 * zostaje per konto (wpisów nie wolno kasować przy wylogowaniu — mają
 * dojść po ponownym zalogowaniu tego samego konta), ale inne konto ich
 * nie widzi ani nie wysyła.
 */
@Singleton
class OfflineStore @Inject constructor(
    private val cache: CacheDao,
    private val outbox: OutboxDao,
    private val session: SessionStore,
    private val gson: Gson,
    private val flagStore: FlagStore,
) {
    suspend fun <T> read(key: String, type: Type): Cached<T>? {
        val userId = session.userId() ?: return null
        val row = cache.read(userId, key) ?: return null
        val value = runCatching { gson.fromJson<T>(row.json, type) }.getOrNull() ?: return null
        return Cached(value, row.updatedAt)
    }

    suspend fun <T> read(key: String, clazz: Class<T>): Cached<T>? = read(key, clazz as Type)

    suspend fun write(key: String, value: Any) {
        val userId = session.userId() ?: return
        cache.write(
            OfflineCacheEntity(
                userId = userId,
                cacheKey = key,
                json = gson.toJson(value),
                updatedAt = System.currentTimeMillis(),
            ),
        )
    }

    /** Wylogowanie: cache odczytu znika z urządzenia. */
    suspend fun clearCacheOnLogout() {
        session.userId()?.let { cache.deleteUser(it) }
    }

    /** Zmiana konta: cache poprzedniego konta nie zostaje na urządzeniu. */
    suspend fun pruneOtherUsersCache() {
        session.userId()?.let { cache.deleteOthers(it) }
    }

    /**
     * Kolejka zapisu offline. Flaga offline=false wyłącza kolejkę:
     * nic nie trafia do outboxa i zwracamy false, żeby wywołujący
     * pokazał błąd zapisu zamiast komunikatu „zapisano offline".
     */
    suspend fun enqueue(kind: String, clientId: String, payload: Any): Boolean {
        if (!flagStore.current.offline) return false
        // Bez konta nie kolejkujemy: wpis bez właściciela mógłby wysłać się
        // pod cudzym kontem albo wisieć bez możliwości usunięcia.
        val userId = session.userId()?.takeIf { it.isNotBlank() } ?: return false
        outbox.insert(
            OutboxEntity(
                clientId = clientId,
                payload = gson.toJson(payload),
                userId = userId,
                kind = kind,
                createdAt = System.currentTimeMillis(),
            ),
        )
        return true
    }

    // Strumienie podążają za bieżącym kontem (zmiana konta bez restartu
    // nie pokazuje ani nie wysyła cudzej kolejki).
    @OptIn(ExperimentalCoroutinesApi::class)
    fun pendingFlow(): Flow<Int> = session.userIdFlow.flatMapLatest { userId ->
        userId?.let { outbox.countFlow(it) } ?: flowOf(0)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun conflictFlow(): Flow<Int> = session.userIdFlow.flatMapLatest { userId ->
        userId?.let { outbox.conflictCountFlow(it) } ?: flowOf(0)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun failedFlow(): Flow<List<OutboxEntity>> = session.userIdFlow.flatMapLatest { userId ->
        userId?.let { outbox.failedFlow(it) } ?: flowOf(emptyList())
    }

    /** Ręczne usunięcie wpisu z błędem (tylko własnego konta). */
    suspend fun deleteFailed(clientId: String) {
        val userId = session.userId() ?: return
        outbox.deleteForUser(clientId, userId)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun lastUpdatedFlow(): Flow<Long?> = session.userIdFlow.flatMapLatest { userId ->
        userId?.let { cache.lastUpdatedFlow(it) } ?: flowOf(null)
    }
}
