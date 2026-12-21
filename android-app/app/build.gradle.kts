import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
    id("com.google.dagger.hilt.android")
}

fun readPlatformVersion(): Pair<String, Int> {
    val file = rootProject.file("../VERSION.toml")
    require(file.exists()) { "Brak VERSION.toml w korzeniu repozytorium" }
    val text = file.readText()
    val version = Regex("""(?m)^\s*version\s*=\s*"([^"]+)"""").find(text)?.groupValues?.get(1)
        ?: error("Brak version w VERSION.toml")
    val code = Regex("""(?m)^\s*athlete_android_version_code\s*=\s*(\d+)""").find(text)?.groupValues?.get(1)?.toInt()
        ?: error("Brak athlete_android_version_code w VERSION.toml")
    return version to code
}

val (platformVersion, platformVersionCode) = readPlatformVersion()
val localProps = Properties().apply {
    val f = rootProject.file("local.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

fun prop(name: String, default: String = ""): String =
    (project.findProperty(name) as String?)
        ?: localProps.getProperty(name)
        ?: System.getenv(name)
        ?: default

android {
    namespace = "pl.cksslavia.slavsztanga"
    compileSdk = 36

    defaultConfig {
        applicationId = "pl.cksslavia.slavsztanga"
        minSdk = 26
        targetSdk = 36
        versionCode = platformVersionCode
        versionName = platformVersion
        // owner/repo dla GitHub Releases; puste = updater wyłączony
        buildConfigField("String", "UPDATE_REPO", "\"${prop("UPDATE_REPO", "s216213/SlavSztanga")}\"")
        // Opcjonalny token tylko do prywatnych release (Contents: Read). Nie commituj.
        buildConfigField("String", "GITHUB_UPDATE_TOKEN", "\"${prop("GITHUB_UPDATE_TOKEN")}\"")
        buildConfigField("boolean", "IS_PLAY_BUILD", "false")
        buildConfigField("String", "UPDATE_APK_NAME", "\"slavsztanga.apk\"")
    }

    signingConfigs {
        create("release") {
            val storeFilePath = prop("ANDROID_KEYSTORE_FILE")
            if (storeFilePath.isNotBlank()) {
                storeFile = file(storeFilePath)
                storePassword = prop("ANDROID_KEYSTORE_PASSWORD")
                keyAlias = prop("ANDROID_KEY_ALIAS")
                keyPassword = prop("ANDROID_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        debug {
            // Emulator → host; na telefonie ustaw API_BASE_URL w local.properties / -P.
            buildConfigField(
                "String",
                "API_BASE_URL",
                "\"${prop("API_BASE_URL", "http://10.0.2.2:8080")}\"",
            )
            // Ten sam applicationId i podpis co release tylko gdy jest keystore —
            // inaczej debug keystore (nie nadaje się do aktualizacji z release).
            val releaseCfg = signingConfigs.getByName("release")
            if (releaseCfg.storeFile != null) {
                signingConfig = releaseCfg
            }
        }
        release {
            // R8: minify + shrink resources; keep rules w proguard-rules.pro
            // i consumer-rules.pro modułu :shared (DTO Gson).
            isMinifyEnabled = false
            isShrinkResources = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            buildConfigField(
                "String",
                "API_BASE_URL",
                "\"${prop("API_BASE_URL", "https://slav-sztanga.duckdns.org")}\"",
            )
            // Release bez keystore ma padać czytelnie, a nie cicho podpisywać
            // kluczem debug (taki APK nie zaktualizuje aplikacji in-app).
            // Sprawdzenie dopiero przy zadaniach release, żeby debug/testy
            // działały bez keystore.
            signingConfig = signingConfigs.getByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    flavorDimensions += "push"
    productFlavors {
        create("fcm") {
            dimension = "push"
            matchingFallbacks += listOf("fcm")
        }
        // Wariant Google Play: FCM jak w fcm (:shared ma własny flavor play),
        // ale bez REQUEST_INSTALL_PACKAGES (manifest flavoru) i bez
        // mechanizmu aktualizacji spoza sklepu — pusty UPDATE_REPO wyłącza
        // sprawdzanie aktualizacji, aktualizacje tylko przez Google Play.
        // Wariant fcm (GitHub) zostaje bez zmian; nofcm usunięty 2026-12-21.
        create("play") {
            dimension = "push"
            matchingFallbacks += listOf("play")
            buildConfigField("String", "UPDATE_REPO", "\"\"")
            buildConfigField("String", "GITHUB_UPDATE_TOKEN", "\"\"")
            buildConfigField("boolean", "IS_PLAY_BUILD", "true")
        }
    }

    packaging {
        jniLibs {
            keepDebugSymbols += "**/*.so"
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(project(":shared"))
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.navigation:navigation-compose:2.8.5")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("com.squareup.retrofit2:retrofit:2.11.0")
    implementation("com.squareup.retrofit2:converter-gson:2.11.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("androidx.room:room-runtime:2.8.5")
    ksp("androidx.room:room-compiler:2.8.5")
    implementation("androidx.work:work-runtime-ktx:2.10.0")
    implementation("androidx.hilt:hilt-work:1.2.0")
    ksp("androidx.hilt:hilt-compiler:1.2.0")
    implementation("com.google.dagger:hilt-android:2.61")
    ksp("com.google.dagger:hilt-compiler:2.61")
    implementation("androidx.hilt:hilt-navigation-compose:1.2.0")
    "fcmImplementation"(platform("com.google.firebase:firebase-bom:33.7.0"))
    "fcmImplementation"("com.google.firebase:firebase-messaging")
    "playImplementation"(platform("com.google.firebase:firebase-bom:33.7.0"))
    "playImplementation"("com.google.firebase:firebase-messaging")
    testImplementation("junit:junit:4.13.2")
}

configurations.configureEach {
    resolutionStrategy.force("org.jetbrains.kotlin:kotlin-metadata-jvm:2.5.0")
}

// CI wywołuje tylko testy :app (np. :app:testFcmDebugUnitTest), więc
// testy aplikacji trenera i modułu :shared podpinamy jako zależności tego
// zadania — dzięki temu jedno wywołanie CI testuje wszystkie moduły Androida
// bez potrzeby dopisywania zadań w workflow.
listOf("Fcm").forEach { flavor ->
    listOf("Debug", "Release").forEach { buildType ->
        tasks.matching { it.name == "test$flavor${buildType}UnitTest" }.configureEach {
            dependsOn(
                ":trainer-app:test$flavor${buildType}UnitTest",
                ":shared:test$flavor${buildType}UnitTest",
            )
            if (flavor == "Fcm" && buildType == "Debug") {
                // Wariant Play też ma być testowany w CI (oba warianty równolegle).
                dependsOn(
                    ":app:testPlayDebugUnitTest",
                    ":trainer-app:testPlayDebugUnitTest",
                    ":shared:testPlayDebugUnitTest",
                )
            }
        }
    }
}

// Google Play: AAB buduje się z wariantu play (bez uprawnienia instalacji
// pakietów) razem z APK release wariantu GitHub (workflow Release wywołuje
// tylko assembleFcmRelease), a gotowy plik ląduje w korzeniu repo jako
// slavsztanga.aab — do wgrania w Play Console i dołączenia do release.
// W CI (assembleFcmDebug) buduje się też wariant play, więc oba warianty
// są budowane i testowane równolegle bez zmian w workflow.
// :shared ma własny flavor play, więc AGP deklaruje zależności zadań
// wariantu play (assets/jni/res) od :shared sam — bez matchingFallbacks
// na fcm Gradle zgłaszał implicit dependency i przerywał Release.
val verifyPlayManifest = tasks.register("verifyPlayManifest") {
    dependsOn("processPlayReleaseMainManifest")
    doLast {
        val manifests = fileTree(layout.buildDirectory.dir("intermediates")) {
            include("**/playRelease/AndroidManifest.xml", "**/playRelease/**/AndroidManifest.xml")
        }.files
        check(manifests.isNotEmpty()) { "Brak scalonego manifestu wariantu play" }
        manifests.forEach { manifest ->
            check(!manifest.readText().contains("REQUEST_INSTALL_PACKAGES")) {
                "Wariant play nie może mieć REQUEST_INSTALL_PACKAGES: $manifest"
            }
        }
    }
}
// Nie Copy: walidacja zadania Copy zgłaszała implicit dependency na
// wyjściu bundlePlayRelease mimo dependsOn i przerywała Release.
val copyPlayBundle = tasks.register("copyPlayReleaseBundleForPlay") {
    dependsOn("bundlePlayRelease", verifyPlayManifest)
    val bundleDir = layout.buildDirectory.dir("outputs/bundle/playRelease")
    val target = rootProject.file("../slavsztanga.aab")
    inputs.dir(bundleDir)
    outputs.file(target)
    doLast {
        val aab = bundleDir.get().asFile.listFiles { f -> f.extension == "aab" }
            ?.singleOrNull() ?: error("Brak pliku .aab w ${bundleDir.get().asFile}")
        aab.copyTo(target, overwrite = true)
    }
}
tasks.matching { it.name == "assembleFcmRelease" }.configureEach {
    finalizedBy(copyPlayBundle)
}
tasks.matching { it.name == "assembleFcmDebug" }.configureEach {
    finalizedBy("assemblePlayDebug")
}

if (file("google-services.json").exists()) {
    apply(plugin = "com.google.gms.google-services")
}

// Bramka keystore: assemble/bundle *Release bez ANDROID_KEYSTORE_FILE pada
// z czytelnym błędem zamiast produkować APK podpisany kluczem debug.
tasks.matching {
    (it.name.startsWith("assemble") || it.name.startsWith("bundle")) && it.name.endsWith("Release")
}.configureEach {
    doFirst {
        if (prop("ANDROID_KEYSTORE_FILE").isBlank()) {
            throw GradleException(
                "Brak ANDROID_KEYSTORE_FILE — release wymaga stałego keystore. " +
                    "Ustaw ANDROID_KEYSTORE_FILE/PASSWORD/ALIAS/KEY_PASSWORD albo buduj debug."
            )
        }
    }
}
