package com.eren.muzik.update

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentSender
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import androidx.core.content.IntentCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.eren.muzik.MuzikApp
import com.eren.muzik.net.Http
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

sealed interface UpdateState {
    data object Unknown : UpdateState
    data object Checking : UpdateState
    data object Latest : UpdateState
    /** Yeni sürüm var; mobil veride kendiliğinden inmez, kullanıcı ister. */
    data class Found(val release: Release) : UpdateState
    data class Loading(val version: String, val progress: Float) : UpdateState

    /** İndi, doğrulandı; kurulmayı bekliyor. */
    data class Ready(val release: Release) : UpdateState
    data class Installing(val release: Release) : UpdateState
    data object Offline : UpdateState
    data object Failed : UpdateState
}

/**
 * Uygulamanın yeni sürümü: GitHub'daki son yayından bulunur, indirilir, parmak izi ve imzası denetlenir. Hiçbir şey
 * gönderilmez. Kurulumu Android yapar; imzası telefondakiyle aynı olmayan dosyayı zaten kurmaz.
 */
class Updater(
    private val context: Context,
    private val http: Http,
    private val automatic: suspend () -> Boolean,
    private val lastCheck: suspend () -> Long,
    private val setLastCheck: suspend (Long) -> Unit,
    private val now: () -> Long,
) {
    private val _state = MutableStateFlow<UpdateState>(UpdateState.Unknown)
    val state: StateFlow<UpdateState> = _state
    private val turn = Mutex()
    private val packages: PackageManager = context.packageManager
    private val dir = File(context.filesDir, "guncelleme")
    val installed: String = packages.getPackageInfo(context.packageName, 0).versionName.orEmpty()

    /** Uygulama açılınca: üç saatte bir bakar. Mobil veride ([metered]) yalnız bakar, indirmez. */
    suspend fun checkQuietly(metered: Boolean) {
        if (!automatic() || _state.value is UpdateState.Ready || now() - lastCheck() in 0 until PAUSE_MS) return
        check(download = !metered, quiet = true)
    }

    /** [quiet]: kullanıcı istemedi; bağlantı yoksa bir şey gösterilmez. */
    suspend fun check(download: Boolean = true, quiet: Boolean = false) = turn.withLock {
        if (_state.value is UpdateState.Installing) return@withLock
        val before = _state.value
        if (!quiet) _state.value = UpdateState.Checking
        _state.value = try {
            val answer = http.get("https://api.github.com/repos/$REPOSITORY/releases/latest", mapOf("Accept" to "application/vnd.github+json"))
            // 404: daha hiç sürüm yayınlanmadı.
            if (answer.code != 200 && answer.code != 404) throw IOException("Cevap ${answer.code}")
            setLastCheck(now())
            val release = if (answer.code == 200) Release.parse(answer.text, REPOSITORY)?.takeIf { it.isNewerThan(installed) } else null
            when {
                release == null -> UpdateState.Latest.also { withContext(Dispatchers.IO) { dir.deleteRecursively() } }
                !download && !file(release).exists() -> UpdateState.Found(release)
                else -> {
                    fetch(release)
                    UpdateState.Ready(release)
                }
            }
        } catch (_: BadFileException) {
            UpdateState.Failed
        } catch (_: IOException) {
            if (quiet) before else UpdateState.Offline
        }
    }

    private fun file(release: Release) = File(dir, "muzik-${release.version}.apk")

    private suspend fun fetch(release: Release) {
        val file = file(release)
        if (!file.exists()) {
            withContext(Dispatchers.IO) {
                dir.deleteRecursively()
                dir.mkdirs()
            }
            if (release.size > MOST_BYTES) throw BadFileException()
            _state.value = UpdateState.Loading(release.version, 0f)
            val part = File(dir, "iniyor")
            val digest = http.download(release.url, part, release.size) { done -> _state.value = UpdateState.Loading(release.version, (done.toFloat() / release.size).coerceIn(0f, 1f)) }
            if (digest != release.sha256 || !withContext(Dispatchers.IO) { fits(part) && part.renameTo(file) }) {
                withContext(Dispatchers.IO) { part.delete() }
                throw BadFileException()
            }
        }
    }

    /** Aynı uygulama, aynı imza, daha yeni. */
    private fun fits(apk: File): Boolean {
        val flags = PackageManager.PackageInfoFlags.of(PackageManager.GET_SIGNING_CERTIFICATES.toLong())
        val new = packages.getPackageArchiveInfo(apk.path, flags) ?: return false
        val old = packages.getPackageInfo(context.packageName, flags)
        return new.packageName == old.packageName && new.longVersionCode > old.longVersionCode && new.signers() == old.signers()
    }

    private fun PackageInfo.signers() = signingInfo?.apkContentsSigners?.map { it.toCharsString() }?.toSet()

    /** Android bu uygulamanın kurulum yapmasına izin veriyor mu? Bir kez ayarlardan açılır. */
    val mayInstall: Boolean get() = packages.canRequestPackageInstalls()

    /** İlkini uygulama kendisi kurduysa sonrakiler sorulmadan kurulabilir. */
    private val silent: Boolean get() = mayInstall && packages.getInstallSourceInfo(context.packageName).installingPackageName == context.packageName

    /** "İndir ve kur" denildi: iner inmez kurulur. İzin yoksa ya da uygulamadan çıkıldıysa dönünce sürer. */
    private var wanted = false

    /** Kullanıcı istedi. İndirme sürüyorsa onu bekler. */
    suspend fun get(open: () -> Boolean) {
        wanted = true
        if (_state.value !is UpdateState.Ready) check()
        resume(open())
        // İnmediyse istek düşer; saatler sonra kendiliğinden inen sürüm habersiz kurulmasın.
        if (_state.value is UpdateState.Offline || _state.value is UpdateState.Failed || _state.value is UpdateState.Latest) wanted = false
    }

    /** Uygulama öne gelince: istenmiş, inmiş ve izni olan sürüm kurulur. */
    suspend fun resume(open: Boolean) {
        if (!wanted || !open || _state.value !is UpdateState.Ready || !mayInstall) return
        // Android'in sorusunda vazgeçilirse yeniden sorulmaz; düğme durur.
        wanted = false
        install()
    }

    /** Arka planda: telefonda çalan ve ekranda açık bir şey yoksa sormadan. */
    suspend fun installQuietly(free: () -> Boolean) {
        if (automatic() && silent && free()) install()
    }

    suspend fun install() = turn.withLock {
        val release = (_state.value as? UpdateState.Ready)?.release ?: return@withLock
        _state.value = UpdateState.Installing(release)
        try {
            withContext(Dispatchers.IO) {
                val apk = file(release)
                val installer = packages.packageInstaller
                // Yarıda kalmış eski kurulumlar yer tutmasın.
                installer.mySessions.forEach { installer.abandonSession(it.sessionId) }
                val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
                    setAppPackageName(context.packageName)
                    setSize(apk.length())
                    setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
                }
                installer.openSession(installer.createSession(params)).use { session ->
                    session.openWrite("muzik", 0, apk.length()).use { out ->
                        apk.inputStream().use { it.copyTo(out, 256 * 1024) }
                        session.fsync(out)
                    }
                    session.commit(answer())
                }
            }
        } catch (_: IOException) {
            _state.value = UpdateState.Ready(release)
        } catch (_: SecurityException) {
            _state.value = UpdateState.Ready(release)
        }
    }

    private fun answer(): IntentSender = PendingIntent.getBroadcast(
        context, 9, Intent(context, InstallAnswer::class.java), PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    ).intentSender

    /** Kurulmadı ya da vazgeçildi: dosya duruyor, yeniden denenebilir. */
    internal fun notInstalled() {
        (_state.value as? UpdateState.Installing)?.let { _state.value = UpdateState.Ready(it.release) }
    }

    private class BadFileException : IOException("Dosya beklenen değil")

    companion object {
        private const val REPOSITORY = "erenkng/cozy-area"
        private const val PAUSE_MS = 3 * 60 * 60 * 1000L
        private const val MOST_BYTES = 400_000_000L
    }
}

/** Android'in kurulum cevabı. Başarılıysa uygulama zaten yeniden başlar. */
class InstallAnswer : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val container = (context.applicationContext as MuzikApp).container
        val asks = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE) == PackageInstaller.STATUS_PENDING_USER_ACTION
        val question = if (asks) IntentCompat.getParcelableExtra(intent, Intent.EXTRA_INTENT, Intent::class.java) else null
        // Ekran açık değilken soru gösterilemez; sonra elle kurulur.
        if (question != null && container.screenOpen) context.startActivity(question.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        container.updater.notInstalled()
    }
}

/** Günde bir kez, Wi-Fi'deyken ve pil azalmamışken. */
class UpdateWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val container = (applicationContext as MuzikApp).container
        if (!container.settings.autoUpdate.first()) return Result.success()
        container.updater.check(quiet = true)
        container.updater.installQuietly { !container.screenOpen && !container.playing.value }
        return Result.success()
    }

    companion object {
        fun schedule(context: Context) {
            val calm = Constraints.Builder().setRequiredNetworkType(NetworkType.UNMETERED).setRequiresBatteryNotLow(true).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                "guncelleme", ExistingPeriodicWorkPolicy.KEEP, PeriodicWorkRequestBuilder<UpdateWorker>(1, TimeUnit.DAYS).setConstraints(calm).build(),
            )
        }
    }
}
