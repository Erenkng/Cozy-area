package com.eren.muzik.player

import java.io.IOException

/** Çevrimiçi şarkının sesi getirilemedi. İletisinde adres yok. Oynatıcı yeniden denemez; kaynak kendi yollarını denemiştir. */
class OnlineAudioException(val kind: ProblemKind) : IOException("Çevrimiçi ses: $kind")
