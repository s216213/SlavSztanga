package pl.cksslavia.slavsztanga.trener

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import dagger.hilt.android.HiltAndroidApp
import pl.cksslavia.slavsztanga.platform.CrashReporter
import pl.cksslavia.slavsztanga.update.AppUpdater
import javax.inject.Inject

@HiltAndroidApp
class TrainerApp : Application(), Configuration.Provider {
    @Inject lateinit var workerFactory: HiltWorkerFactory
    @Inject lateinit var updater: AppUpdater

    override fun onCreate() {
        super.onCreate()
        CrashReporter.install(this, "trainer")
        updater.cleanupDownloadedApk()
    }

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().setWorkerFactory(workerFactory).build()
}
