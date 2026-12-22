import java.util.Properties

plugins {
    id("com.android.library")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
    id("com.google.dagger.hilt.android")
}

fun readPlatformVersion(): Pair<String, Int> {
    val file = rootProject.file("../VERSION.toml")
    val text = file.readText()
    val version = Regex("""(?m)^\s*version\s*=\s*"([^"]+)"""").find(text)?.groupValues?.get(1)
        ?: error("Brak version w VERSION.toml")
    // Moduł wspólny nie ma własnego versionCode — kody mają aplikacje.
    return version to 0
}

val (platformVersion, _) = readPlatformVersion()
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
    namespace = "pl.cksslavia.slavsztanga.shared"
    compileSdk = 36

    defaultConfig {
        minSdk = 26
        buildConfigField("String", "VERSION_NAME", "\"$platformVersion\"")
        buildConfigField("boolean", "IS_PLAY_BUILD", "false")
    }

    buildTypes {
        debug {
            buildConfigField(
                "String",
                "API_BASE_URL",
                "\"${prop("API_BASE_URL", "http://10.0.2.2:8080")}\"",
            )
        }
        release {
            buildConfigField(
                "String",
                "API_BASE_URL",
                "\"${prop("API_BASE_URL", "https://slav-sztanga.duckdns.org")}\"",
            )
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

    defaultConfig {
        consumerProguardFiles("consumer-rules.pro")
    }

    flavorDimensions += "push"
    productFlavors {
        create("fcm") { dimension = "push" }
        // Wariant Google Play aplikacji korzysta z :shared w tym samym
        // flavorze play (kod FCM jak w fcm). Gdy play przez
        // matchingFallbacks brał :shared w wariancie fcm, AGP nie
        // deklarował zależności zadań mergePlay* od wyjść :shared
        // i Gradle przerywał build błędem implicit dependency.
        create("play") {
            dimension = "push"
            buildConfigField("boolean", "IS_PLAY_BUILD", "true")
        }
    }

}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    api(composeBom)
    api("androidx.compose.ui:ui")
    api("androidx.compose.material3:material3")
    api("androidx.compose.material:material-icons-extended")
    api("androidx.activity:activity-compose:1.9.3")
    api("androidx.navigation:navigation-compose:2.8.5")
    api("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    api("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    api("androidx.core:core-ktx:1.15.0")
    implementation("androidx.security:security-crypto:1.1.0-alpha06")
    api("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    api("com.squareup.retrofit2:retrofit:2.11.0")
    api("com.squareup.retrofit2:converter-gson:2.11.0")
    api("com.squareup.okhttp3:okhttp:4.12.0")
    api("androidx.room:room-runtime:2.8.5")
    ksp("androidx.room:room-compiler:2.8.5")
    api("androidx.work:work-runtime-ktx:2.10.0")
    api("androidx.hilt:hilt-work:1.2.0")
    ksp("androidx.hilt:hilt-compiler:1.2.0")
    api("com.google.dagger:hilt-android:2.61")
    ksp("com.google.dagger:hilt-compiler:2.61")
    api("androidx.hilt:hilt-navigation-compose:1.2.0")
    "fcmImplementation"(platform("com.google.firebase:firebase-bom:33.7.0"))
    "fcmImplementation"("com.google.firebase:firebase-messaging")
    "playImplementation"(platform("com.google.firebase:firebase-bom:33.7.0"))
    "playImplementation"("com.google.firebase:firebase-messaging")
    testImplementation("junit:junit:4.13.2")
}

configurations.configureEach {
    resolutionStrategy.force("org.jetbrains.kotlin:kotlin-metadata-jvm:2.5.0")
}
