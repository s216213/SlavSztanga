package pl.cksslavia.slavsztanga.di

import android.content.Context
import androidx.room.Room
import com.google.gson.Gson
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import okhttp3.OkHttpClient
import pl.cksslavia.slavsztanga.shared.BuildConfig
import pl.cksslavia.slavsztanga.data.SessionStore
import pl.cksslavia.slavsztanga.data.SlavApi
import pl.cksslavia.slavsztanga.data.TokenAuthenticator
import pl.cksslavia.slavsztanga.data.db.AppDb
import pl.cksslavia.slavsztanga.data.db.CacheDao
import pl.cksslavia.slavsztanga.data.db.MIGRATION_1_2
import pl.cksslavia.slavsztanga.data.db.MIGRATION_2_3
import pl.cksslavia.slavsztanga.data.db.OutboxDao
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {
    @Provides
    @Singleton
    fun gson(): Gson = Gson()

    @Provides
    @Singleton
    fun okHttp(session: SessionStore): OkHttpClient =
        OkHttpClient.Builder()
            .authenticator(TokenAuthenticator(session))
            .addInterceptor { chain ->
                val path = chain.request().url.encodedPath
                // Logowanie i odświeżanie nie mogą nieść starego tokenu
                // poprzedniej sesji — 401 z logowania hasłem tymczasowym
                // ma być błędem danych, a nie próbą odświeżenia sesji.
                val isAuthCall = path.endsWith("/auth/login") || path.endsWith("/auth/refresh")
                val token = if (isAuthCall) null else session.accessToken()
                val request = if (token.isNullOrBlank()) {
                    chain.request()
                } else {
                    chain.request().newBuilder().header("Authorization", "Bearer $token").build()
                }
                chain.proceed(request)
            }
            .build()

    @Provides
    @Singleton
    fun api(client: OkHttpClient, gson: Gson): SlavApi {
        val base = BuildConfig.API_BASE_URL.trimEnd('/') + "/"
        return Retrofit.Builder()
            .baseUrl(base)
            .client(client)
            .addConverterFactory(GsonConverterFactory.create(gson))
            .build()
            .create(SlavApi::class.java)
    }

    @Provides
    @Singleton
    fun db(@ApplicationContext context: Context): AppDb =
        Room.databaseBuilder(context, AppDb::class.java, "slavsztanga.db")
            .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
            .build()

    @Provides
    fun outbox(db: AppDb): OutboxDao = db.outbox()

    @Provides
    fun cache(db: AppDb): CacheDao = db.cache()
}
