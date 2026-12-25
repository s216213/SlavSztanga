import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.InputDirectory
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction

abstract class VerifyPlayManifestTask : DefaultTask() {
    // @Internal, nie @InputDirectory: intermediates zapisuje wiele zadań
    // AGP, a deklaracja całego katalogu jako wejścia zgłasza implicit
    // dependency i przerywa Release. Zadanie bez wejść/wyjść wykonuje
    // się przy każdym wywołaniu, co tu jest zamierzone.
    @get:Internal
    abstract val intermediatesDir: DirectoryProperty

    @TaskAction
    fun verify() {
        val root = intermediatesDir.get().asFile
        val manifests = root.walkTopDown()
            .filter { file ->
                file.isFile &&
                    file.name == "AndroidManifest.xml" &&
                    file.invariantSeparatorsPath.contains("/playRelease/")
            }
            .toList()
        check(manifests.isNotEmpty()) { "Brak scalonego manifestu wariantu play" }
        manifests.forEach { manifest ->
            check(!manifest.readText().contains("REQUEST_INSTALL_PACKAGES")) {
                "Wariant play nie może mieć REQUEST_INSTALL_PACKAGES: $manifest"
            }
        }
    }
}

abstract class CopyPlayBundleTask : DefaultTask() {
    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val bundleDir: DirectoryProperty

    @get:OutputFile
    abstract val targetFile: RegularFileProperty

    @TaskAction
    fun copyBundle() {
        val dir = bundleDir.get().asFile
        val aab = dir.listFiles { file -> file.extension == "aab" }
            ?.singleOrNull() ?: error("Brak pliku .aab w $dir")
        aab.copyTo(targetFile.get().asFile, overwrite = true)
    }
}

abstract class RequireReleaseKeystoreTask : DefaultTask() {
    @get:Internal
    abstract val keystoreReady: Property<Boolean>

    @TaskAction
    fun check() {
        if (keystoreReady.get() != true) {
            throw GradleException(
                "Brak ANDROID_KEYSTORE_FILE — release wymaga stałego keystore. " +
                    "Ustaw ANDROID_KEYSTORE_FILE/PASSWORD/ALIAS/KEY_PASSWORD albo buduj debug.",
            )
        }
    }
}
