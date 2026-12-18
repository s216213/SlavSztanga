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
        // Szczegóły walidacji zadań (WorkValidationException.getProblems)
        var c: Throwable? = failure
        val details = mutableListOf<String>()
        while (c != null) {
            try {
                val m = c.javaClass.methods.firstOrNull { it.name == "getProblems" }
                if (m != null) details += m.invoke(c).toString()
            } catch (e: Exception) { details += "reflection: " + e.message }
            c = c.cause
        }
        println("::error title=Gradle build failure::" + (messages.joinToString(" <- ") + " ||| " + details.joinToString(" ||| ").replace("\n", " | ")).take(7000))
    }
}

gradle.taskGraph.whenReady {
    val t = allTasks.firstOrNull { it.path == ":trainer-app:mergePlayReleaseAssets" }
    if (t != null) {
        val info = t.inputs.files.files.joinToString(";") { it.path }
        println("::warning title=mergePlayReleaseAssets inputs::" + info.take(6000))
    }
}
