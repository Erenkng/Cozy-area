package com.eren.muzik.download

/** Motorla tek temas noktası. Kütüphane değişirse yalnız bunun uygulaması değişir (mimari bölüm 10). */
interface YtDlpRunner {
    /** Motoru diske açar ve sürümlerini okur. Birden çok kez çağrılabilir. */
    suspend fun init(): EngineInfo

    /** yt-dlp'yi kararlı sürüme günceller. Çalışan iş varken çağrılmaz. */
    suspend fun update(): EngineInfo

    /**
     * yt-dlp'yi [args] ile çalıştırır ve bitene kadar bekler. Çıktının her satırı sırayla [onLine]'a gider.
     * Hata çıkış kodu istisna değildir; [RunResult] içinde döner.
     */
    suspend fun run(args: List<String>, id: String, onLine: (String) -> Unit): RunResult

    /** Açık duran motoru, işi yoksa, bellekten çıkarır. Sonraki iş yeniden açar. */
    suspend fun rest() {}

    /** [run] gibi, ama kısa işler için: açık duran motora sorar, varsa saniyeler kazandırır. İptali işi değil, beklemeyi keser. */
    suspend fun quick(args: List<String>, id: String, onLine: (String) -> Unit): RunResult = run(args, id, onLine)

    /** Açık motoru ve bu komutları önden hazırlar. */
    suspend fun warm(commands: List<List<String>>) = Unit

    /** İşi ve başlattığı alt süreçleri (QuickJS, ffmpeg) öldürür. */
    suspend fun cancel(id: String)

    /** Uygulamaya ait, hâlâ yaşayan motor süreçleri. */
    suspend fun liveProcesses(): List<String>
}

data class RunResult(val exitCode: Int, val cancelled: Boolean)

/** Bilinmeyen sürüm null. */
data class EngineInfo(
    val ytDlp: String?,
    val python: String?,
    val quickJs: String?,
    /** Güncelleme en az bir kez başarıyla yapıldı mı? Pakette gelen yt-dlp eski. */
    val everUpdated: Boolean,
)
