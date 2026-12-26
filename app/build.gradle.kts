import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.androidx.room)
}

// İmza bilgisi: önce local.properties, yoksa ortam değişkeni. İkisi de git'e girmez.
val localProperties = Properties().apply {
    val text = providers.fileContents(rootProject.layout.projectDirectory.file("local.properties")).asText.orNull
    if (text != null) load(text.reader())
}

fun signingValue(property: String, env: String): String? =
    localProperties.getProperty(property) ?: providers.environmentVariable(env).orNull

val keystorePath = signingValue("muzik.keystore.path", "MUZIK_KEYSTORE_PATH")
val keystorePassword = signingValue("muzik.keystore.password", "MUZIK_KEYSTORE_PASSWORD")

android {
    namespace = "com.eren.muzik"
    // Compose 1.13 en az 37.1 ile derlenmek istiyor; telefonda gereken sürümü minSdk belirler.
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        applicationId = "com.eren.muzik"
        minSdk = 36
        targetSdk = 37
        versionCode = 47
        versionName = "0.34.0"
        ndk { abiFilters += "arm64-v8a" }
    }

    signingConfigs {
        if (keystorePath != null) {
            create("muzik") {
                storeFile = rootProject.file(keystorePath)
                storePassword = keystorePassword
                keyAlias = "muzik"
                keyPassword = keystorePassword
            }
        }
    }

    buildTypes {
        val shared = signingConfigs.findByName("muzik")
        debug { if (shared != null) signingConfig = shared }
        // Telefona bu kurulur: debug sürümde Android kodu en hızlı haliyle çalıştırmaz, animasyonlar takılır.
        // Anahtar tanımlı değilse debug ile aynı imza; böylece telefondakinin üstüne kurulur.
        release { signingConfig = shared ?: signingConfigs.getByName("debug") }
    }

    if (keystorePath == null) {
        logger.warn(
            """
            |UYARI: imza anahtarı tanımlı değil. Debug APK bu bilgisayarın geçici anahtarıyla imzalanacak;
            |başka bilgisayarda derlenen APK bunun üstüne KURULAMAZ. Bir kez şunu çalıştır:
            |  keytool -genkeypair -v -keystore muzik.jks -alias muzik -keyalg RSA -keysize 4096 -validity 20000
            |sonra local.properties dosyasına muzik.keystore.path ve muzik.keystore.password satırlarını ekle.
            """.trimMargin(),
        )
    }

    buildFeatures { compose = true }

    // yt-dlp, ffmpeg ve QuickJS birer program: APK içinden değil, diske açılmış halden çalışırlar.
    packaging { jniLibs.useLegacyPackaging = true }

    androidResources { localeFilters += "tr" }

    // Tek hedef Galaxy A55; ChromeOS için x86_64 gerekmiyor.
    lint {
        disable += "ChromeOsAbiSupport"
        // Türkçede sayıdan sonra ad çoğul olmaz: "1 liste", "5 liste".
        disable += "PluralsCandidate"
    }

}

// Room'un ürettiği şema; SchemaTest bunu docs/sema.sql ile karşılaştırır.
room { schemaDirectory("$projectDir/schemas") }

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.media3.exoplayer)
    implementation(libs.androidx.media3.session)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.work.runtime)
    ksp(libs.androidx.room.compiler)
    implementation(libs.coil.compose)
    // Söz çevirisi; Eren onayladı (24.12.2026). İstatistik gönderen parçaları manifestte çıkarılır.
    implementation(libs.mlkit.language.id)
    implementation(libs.mlkit.translate)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.youtubedl.library)
    implementation(libs.youtubedl.ffmpeg)

    // DJ'in telefonda üretilen sesi; istatistik göndermez, ağa çıkmaz.
    implementation(libs.onnxruntime.android)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}
