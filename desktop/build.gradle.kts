import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    id("org.jetbrains.kotlin.jvm")
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.compose.desktop)
    alias(libs.plugins.ksp)
    alias(libs.plugins.androidx.room)
}

/**
 * Telefondaki kodun burada da derlenen dosyaları. Kopya değildir: aynı dosya iki uygulamada da çalışır, birinde düzelen
 * ötekinde de düzelir. Buradaki bir dosyaya Android'e bağlı bir şey girerse bilgisayar uygulaması derlenmez.
 */
val sharedFiles = listOf(
    "core/**", "catalog/**", "net/**", "tags/**", "transfer/**", "radio/**", "backup/Backup.kt", "backup/BackupRepo.kt", "settings/SettingsStore.kt", "settings/EffectsMode.kt", "share/ShareCard.kt", "share/ShareTalk.kt", "link/LinkWire.kt", "link/LinkMessage.kt", "link/LinkFinder.kt", "link/PcLink.kt", "update/Release.kt",
    "data/**",
    "mix/**",
    "dj/Dj.kt", "dj/DjBrain.kt", "dj/DjLibrary.kt", "dj/DjLines.kt", "dj/DjMind.kt",
    "lyrics/LyricsMatcher.kt", "lyrics/LyricsFile.kt", "lyrics/LrcLib.kt", "lyrics/LyricsRepo.kt",
    "stream/AudioResolver.kt", "stream/VideoMatcher.kt", "stream/VideoLocator.kt", "stream/SearchBlend.kt", "stream/YouTubeSearch.kt", "stream/OnlineSongs.kt", "stream/OnlineSearch.kt",
    "download/FastModeMemory.kt", "download/YtDlpCommand.kt", "download/ProcessHost.kt", "download/VideoInfo.kt", "download/DownloadEngine.kt", "download/YtDlpLine.kt",
    "download/YtDlpRunner.kt", "download/Measurement.kt", "download/Lossless.kt", "download/HotEngine.kt", "download/RunJournal.kt", "download/Motor.kt", "download/OwnSources.kt", "download/DownloadRules.kt", "download/ErrorMap.kt",
    "youtube/ApiKeyStore.kt", "youtube/YouTubeError.kt", "youtube/YouTubeRepo.kt", "youtube/QuotaTracker.kt", "youtube/LinkParser.kt", "youtube/YouTubeApi.kt", "youtube/Thumbnails.kt",
    "artist/ArtistSource.kt", "artist/WebArtistSource.kt", "artist/ArtistMatcher.kt", "artist/ArtistInfoRepo.kt",
    "player/AudioQuality.kt", "player/SleepTimer.kt", "player/PlayTracker.kt", "player/OnlineAudioException.kt", "player/QueueEngine.kt", "player/Loudness.kt", "player/Equalizer.kt", "player/PlaybackProblem.kt", "player/PlaybackQueue.kt", "player/BeatMeter.kt",
    "library/TrackNaming.kt", "library/SongSound.kt", "library/SoundScan.kt", "library/LibraryScanner.kt", "library/CoverFrame.kt", "library/AudioFile.kt", "library/DominantColor.kt",
    // Ekran parçaları: gölgelendiriciler, akan sözler, hareketler.
    "ui/motion/Motion.kt", "ui/motion/Effects.kt", "ui/theme/Theme.kt", "ui/theme/Harmony.kt", "ui/theme/ReadableColor.kt",
    "ui/components/Shade.kt", "ui/components/Depth.kt", "ui/components/EdgeHaze.kt", "ui/components/MeshColors.kt", "ui/components/CoverPalette.kt", "ui/components/Waiting.kt", "ui/components/MixArt.kt", "ui/components/LiveCover.kt", "ui/components/Snow.kt", "ui/components/Festive.kt", "ui/components/Hanging.kt", "ui/components/LogoMark.kt", "ui/components/ListHero.kt", "ui/components/CoverShade.kt", "ui/components/DownloadLook.kt", "ui/components/Animated.kt",
    "ui/player/LiquidGround.kt", "ui/player/LivingCover.kt", "ui/player/MiniMesh.kt", "ui/player/LyricsFlow.kt", "ui/player/LyricSprings.kt", "ui/player/Glide.kt", "ui/player/MixingLine.kt", "ui/player/TranslationNames.kt",
    "ui/dj/DjHorizon.kt", "ui/dj/DjTurn.kt",
    "translate/Translator.kt", "translate/DeepL.kt", "translate/LyricsTranslation.kt", "translate/LineLanguages.kt",
)

val shared = tasks.register<Sync>("shared") {
    from("../app/src/main/java") { include(sharedFiles.map { "com/eren/muzik/$it" }) }
    into(layout.buildDirectory.dir("shared"))
}

/** strings.xml'deki adlar için `R`: telefondaki kod metinleri aynı adla bulur. */
val names = tasks.register("names") {
    val res = layout.projectDirectory.dir("../app/src/main/res")
    val out = layout.buildDirectory.dir("names")
    // Yalnız bilgisayarda geçen metinler.
    val own = layout.projectDirectory.file("src/main/resources/pc/strings.xml")
    inputs.dir(res)
    inputs.file(own)
    outputs.dir(out)
    doLast {
        val groups = linkedMapOf<String, MutableList<String>>()
        val entry = Regex("""<(string|plurals|string-array) name="(\w+)"""")
        entry.findAll(res.file("values/strings.xml").asFile.readText() + own.asFile.readText()).forEach { groups.getOrPut(if (it.groupValues[1] == "string-array") "array" else it.groupValues[1]) { mutableListOf() } += it.groupValues[2] }
        listOf("drawable", "font").forEach { kind -> groups[kind] = res.dir(kind).asFile.listFiles()!!.map { it.nameWithoutExtension }.distinct().sorted().toMutableList() }
        val text = groups.entries.withIndex().joinToString("\n", "package com.eren.muzik\n\nobject R {\n", "}\n") { (g, group) ->
            group.value.withIndex().joinToString("\n", "    object ${group.key} {\n", "\n    }\n") { (i, name) -> "        const val $name = ${(g + 1) * 0x10000 + i}" }
        }
        out.get().file("com/eren/muzik/R.kt").asFile.apply { parentFile.mkdirs() }.writeText(text)
    }
}

kotlin {
    jvmToolchain(21)
    sourceSets.main {
        kotlin.srcDir(shared)
        kotlin.srcDir(names)
    }
}

sourceSets.main {
    resources.srcDir("../app/src/main/res")
}

// Şema tektir: telefondaki veritabanıyla birebir aynı.
room { schemaDirectory("$projectDir/../app/schemas") }

dependencies {
    implementation(compose.desktop.currentOs)
    implementation(libs.compose.material3.desktop)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.sqlite.bundled)
    implementation(libs.androidx.datastore.preferences.core)
    ksp(libs.androidx.room.compiler)
    implementation(libs.kotlinx.coroutines.swing)
    implementation(libs.jna.platform)
    implementation(libs.coil.compose)
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}

/** Telefonla aynı numara; ikisi birlikte yayınlanır. */
val appVersion = Regex("""versionName = "([\d.]+)"""").find(file("../app/build.gradle.kts").readText())!!.groupValues[1]

compose.desktop {
    application {
        mainClass = "com.eren.muzik.pc.MainKt"
        jvmArgs("-Dmuzik.version=$appVersion", "-Xmx768m", "--enable-native-access=ALL-UNNAMED")
        nativeDistributions {
            targetFormats(TargetFormat.Msi)
            packageName = "Muzik"
            packageVersion = appVersion
            vendor = "Muzik"
            // jdk.localedata: Türkçe tarih ve sıralama. jdk.crypto.ec: https.
            modules("java.instrument", "java.management", "java.naming", "java.net.http", "java.sql", "jdk.crypto.ec", "jdk.localedata", "jdk.unsupported", "jdk.zipfs")
            // ffmpeg, python, yt-dlp ve qjs; .github/workflows/pc.yml koyar, git'e girmez.
            appResourcesRootDir.set(layout.projectDirectory.dir("araclar"))
            windows {
                iconFile.set(layout.projectDirectory.file("muzik.ico"))
                menu = true
                shortcut = true
                perUserInstall = true
                dirChooser = true
                // Yeni sürüm eskisinin üstüne kurulur; değişmez.
                upgradeUuid = "6f0a7b7e-5f0c-4c43-9d0e-5e1c9b7a2f31"
            }
        }
        buildTypes.release.proguard.isEnabled.set(false)
    }
}

// Türkçe harfli klasör adları Linux'ta da açılsın; Windows'ta zaten açılır.
tasks.withType<Test>().configureEach { environment("LC_ALL", "C.UTF-8") }
