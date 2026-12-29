package com.eren.muzik.download

/** Başarısız denemeden sonra ne yapılacağı (mimari bölüm 5, "İki yol" ve "Hatalar"). Saf kural, yan etkisi yok. */
object DownloadRules {
    sealed interface Next {
        /** Hemen bu modla yeniden. */
        data class Try(val mode: ResolveMode) : Next

        /** Motoru güncelle; güncellendiyse Hızlı ile yeniden, yoksa [Fail]. */
        data object Update : Next

        /** Bütün kuyruk bekler. */
        data class WaitAll(val ms: Long) : Next

        /** Bağlantı gelince sürer; inen kısım durur. */
        data class WaitNetwork(val ms: Long) : Next
        data object Fail : Next

        /** Bu iş durur, kuyruk da: sonrakiler de aynı şeye takılır. */
        data object FailAndStop : Next
    }

    /** [updated]: motor bu iş için zaten güncellendi. [networkFailures]: bu iş ağ yüzünden kaç kez kesildi. */
    fun next(error: DownloadError, mode: ResolveMode, updated: Boolean, networkFailures: Int): Next = when (error) {
        DownloadError.HIZ_SINIRI -> Next.WaitAll(HOUR_MS)
        DownloadError.BOT_KONTROLU -> if (mode == ResolveMode.FAST && !updated) Next.Try(ResolveMode.COMPAT) else Next.WaitAll(HOUR_MS)
        DownloadError.YAS, DownloadError.BOLGE, DownloadError.YOK, DownloadError.HENUZ_YOK, DownloadError.BOZUK,
        DownloadError.ESLESMEDI, DownloadError.IZIN_YOK,
        -> Next.Fail
        DownloadError.YER_YOK, DownloadError.MOTOR_YOK -> Next.FailAndStop
        DownloadError.AG_YOK -> Next.WaitNetwork(minOf(30_000L shl networkFailures.coerceIn(0, 6), 30 * 60_000L))
        DownloadError.JS_YOK -> if (updated) Next.Fail else Next.Update
        DownloadError.FORMAT_YOK, DownloadError.HTTP_403, DownloadError.ZAMAN_ASIMI -> when {
            updated -> Next.Fail
            mode == ResolveMode.FAST -> Next.Try(ResolveMode.COMPAT)
            else -> Next.Update
        }
        DownloadError.BILINMEYEN -> if (mode == ResolveMode.FAST && !updated) Next.Try(ResolveMode.COMPAT) else Next.Fail
    }

    /** Hızlı modun kendisinden kaynaklanan hatalar; arka arkaya beşi, o gün Uyumlu ile başlatır. */
    fun blamesMode(error: DownloadError): Boolean =
        error in setOf(DownloadError.FORMAT_YOK, DownloadError.HTTP_403, DownloadError.ZAMAN_ASIMI, DownloadError.BOT_KONTROLU, DownloadError.BILINMEYEN)

    private const val HOUR_MS = 60 * 60_000L
}
