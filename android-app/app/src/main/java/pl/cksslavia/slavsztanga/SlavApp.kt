package pl.cksslavia.slavsztanga

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import dagger.hilt.android.HiltAndroidApp
import pl.cksslavia.slavsztanga.data.SyncWorker
import pl.cksslavia.slavsztanga.platform.CrashReporter
import pl.cksslavia.slavsztanga.update.AppUpdater
import javax.inject.Inject

@HiltAndroidApp
class SlavApp : Application(), Configuration.Provider {
    @Inject lateinit var workerFactory: HiltWorkerFactory
    @Inject lateinit var updater: AppUpdater

    override fun onCreate() {
        super.onCreate()
        CrashReporter.install(this, "athlete")
        // Po restarcie po instalacji skasuj pobrany APK, żeby nie zajmował miejsca
        // i nie kolidował z kolejną aktualizacją.
        updater.cleanupDownloadedApk()
        // Dokończ wysyłkę wpisów offline z poprzedniego uruchomienia.
        SyncWorker.enqueue(this)
    }

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().setWorkerFactory(workerFactory).build()
}
