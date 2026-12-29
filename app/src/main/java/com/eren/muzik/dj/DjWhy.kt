package com.eren.muzik.dj

/** Bir şarkının neden seçildiği. Her biri ölçülmüş bir gerçektir; söylenecek belirgin bir şey yoksa liste boş kalır. */
data class DjWhy(val kind: Kind, val name: String? = null, val number: Int = 0) {
    enum class Kind {
        /** Az önce sonuna dek dinlenen [name] ile aynı hava. */
        TONIGHT,

        /** [name] şarkısından sonra bunu dinlemeyi seviyor. */
        AFTER,

        /** [name] ile aynı oturumlarda dinleniyor. */
        TOGETHER,

        /** Sesi [name] şarkısına benziyor. */
        SOUNDS,

        /** Haftanın bu saatinde [name] dinliyor; ad yoksa bu hareketlilikte. */
        TIME,

        /** Bu kulaklıkta ya da hoparlörde böyle dinliyor. */
        PLACE,

        /** Son haftalarda [name] ağır basıyor; ad yoksa [number] ile başlayan on yıl. */
        PERIOD,

        /** Eskiden çok dinlenip [number] aydır açılmamış. */
        MISSED,

        /** Son iki haftada [number] kez. */
        OFTEN,

        /** [number] kez sonuna dek dinlenmiş. */
        FINISHED,

        /** Beğenilenlerden. */
        LIKED,

        /** [name] en çok dinlenenlerden. */
        ARTIST,

        /** Telefonda duruyor, hiç dinlenmemiş. */
        UNHEARD,

        /** İnternetten: [name] dinleyenlerin sevdiği. */
        FOUND,

        /** Birlikte dinlenen de [name] seviyor. */
        GUEST,

        /** Kullanıcı istedi. */
        ASKED,
    }
}
