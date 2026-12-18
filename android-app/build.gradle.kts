plugins {
    id("com.android.application") version "9.5.3" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.5.0" apply false
    id("com.google.devtools.ksp") version "2.3.15" apply false
    id("com.google.dagger.hilt.android") version "2.61" apply false
    id("com.google.gms.google-services") version "4.6.0" apply false
}

// Diagnostyka CI: przyczyna błędu jako adnotacja GitHub Actions,
// bo logi jobów nie są dostępne przez API.
gradle.buildFinished {
    val failure = this.failure
    if (failure != null) {
        var cause: Throwable? = failure
        val messages = mutableListOf<String>()
        while (cause != null && messages.size < 14) {
            messages += (cause.javaClass.simpleName + ": " + (cause.message ?: "").replace("\n", " | "))
            cause = cause.cause
        }
        val sw = java.io.StringWriter()
        failure.printStackTrace(java.io.PrintWriter(sw))
        println("::error title=Gradle build failure::" + (messages.joinToString(" <- ") + " ||| " + sw.toString().replace("\n", " | ")).take(7000))
    }
}
