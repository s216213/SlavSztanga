package pl.cksslavia.slavsztanga.update

/** Skąd aplikacja bierze APK z GitHub Releases. Każda aplikacja podaje własny asset. */
data class UpdateConfig(
    val repo: String,
    val token: String,
    val apkName: String,
    val versionName: String,
)
