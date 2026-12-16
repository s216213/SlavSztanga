package pl.cksslavia.slavsztanga.trener

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import pl.cksslavia.slavsztanga.BuildConfig
import pl.cksslavia.slavsztanga.update.UpdateConfig
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object UpdateModule {
    @Provides
    @Singleton
    fun updateConfig(): UpdateConfig = UpdateConfig(
        repo = BuildConfig.UPDATE_REPO,
        token = BuildConfig.GITHUB_UPDATE_TOKEN,
        apkName = BuildConfig.UPDATE_APK_NAME,
        versionName = BuildConfig.VERSION_NAME,
    )
}
