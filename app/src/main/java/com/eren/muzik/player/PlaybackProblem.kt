package com.eren.muzik.player


enum class ProblemKind {
    /** Dosya yerinde yok. */
    MISSING,

    /** Dosya var ama telefon bu ses biçimini çözemiyor. */
    UNSUPPORTED,

    /** Bozuk dosya ya da başka bir hata. */
    BROKEN,

    /** Çevrimiçi şarkı, internet yok. */
    OFFLINE,

    /** YouTube bir süre istek istemiyor. */
    ONLINE_BUSY,

    /** Video kaldırılmış, gizli ya da kısıtlı. */
    ONLINE_GONE,

    /** Katalog şarkısının YouTube'da güvenilir karşılığı yok. */
    ONLINE_NO_MATCH,

    /** Motor açılamadı ya da güncellenemedi. */
    ONLINE_ENGINE,

    /** Ses adresi alınamadı ya da geri çevrildi. */
    ONLINE_FAILED;

    companion object
}

/** Çalınamayan şarkı; ekranda bir kez söylenir. */
data class PlaybackProblem(val title: String, val kind: ProblemKind, /** YouTube ara istediyse kalan dakika. */ val minutes: Int? = null)
