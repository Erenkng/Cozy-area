package com.eren.muzik.player

/** Sesin çıktığı aygıt. [name] telefonun kendi hoparlöründe boştur. */
data class SoundDevice(val name: String, val kind: Kind) {
    enum class Kind { PHONE, BLUETOOTH, WIRED, OTHER }

    /** Aynı adlı kablolu ve Bluetooth aygıt ayrı sayılır. */
    val key: String get() = "${kind.name}|$name"

    companion object {
        /** Araba ekranından çalınıyor; hangi araba olduğu sorulmaz. */
        const val CAR = "CAR"
    }
}

/** Bir aygıtın hatırlanan sesi. [usedAt] duvar saati, milisaniye. */
data class DeviceSound(val device: SoundDevice, val sound: SoundTuning, val hearing: HearingProfile, val usedAt: Long)

/**
 * Her kulaklığın kendi sesi: ekolayzır ve kulak testi aygıta göre saklanır, aygıt değişince ötekininki gelir. Yeni aygıt
 * o anki ekolayzırla başlar; kulak testi taşınmaz, çünkü ölçüm kulaklığın kendisine de bağlıdır.
 */
data class DeviceBook(val current: String? = null, val sounds: List<DeviceSound> = emptyList()) {
    fun find(key: String?): DeviceSound? = sounds.find { it.device.key == key }

    /** Aygıt değişti. Şu ankiler eskisine yazılır; dönen kaydın sesleri uygulanmalıdır. */
    fun move(to: SoundDevice, sound: SoundTuning, hearing: HearingProfile, now: Long): Pair<DeviceBook, DeviceSound> {
        val before = find(current)
        // İlk kez: önceden yapılmış test hangi aygıttaysa onundur.
        val kept = if (before != null) listOf(before.copy(sound = sound, hearing = hearing)) else if (current == null && hearing.tested && hearing.device.isNotEmpty() && hearing.device != to.name) {
            listOf(DeviceSound(SoundDevice(hearing.device, SoundDevice.Kind.BLUETOOTH), sound, hearing, now - 1))
        } else emptyList()
        val rest = kept + sounds.filter { one -> kept.none { it.device.key == one.device.key } }
        val known = rest.find { it.device.key == to.key }
        val next = when {
            to.key == current -> DeviceSound(to, sound, hearing, now)
            known != null -> known.copy(usedAt = now)
            else -> DeviceSound(to, sound, if (current == null && (hearing.device.isEmpty() || hearing.device == to.name)) hearing else HearingProfile(), now)
        }
        val all = (listOf(next) + rest.filter { it.device.key != to.key }).sortedByDescending { it.usedAt }.take(MOST)
        return DeviceBook(to.key, all) to next
    }

    /** Şu an kullanılan unutulmaz. */
    fun forget(key: String): DeviceBook = if (key == current) this else copy(sounds = sounds.filter { it.device.key != key })

    /** Kulak testi sonucu silinir, ekolayzır kalır; [key] null ise bütün aygıtlardan. */
    fun clearHearing(key: String?): DeviceBook = copy(sounds = sounds.map { if (key == null || it.device.key == key) it.copy(hearing = HearingProfile()) else it })

    fun save(): String = (listOf(current.orEmpty()) + sounds.map { one ->
        listOf(one.device.kind.name, clean(one.device.name), one.usedAt.toString(), one.sound.save(), clean(one.hearing.save())).joinToString("\t")
    }).joinToString("\n")

    companion object {
        const val MOST = 20

        private fun clean(text: String) = text.replace('\t', ' ').replace('\n', ' ')

        fun restore(text: String?): DeviceBook {
            val lines = text?.split('\n') ?: return DeviceBook()
            val sounds = lines.drop(1).mapNotNull { line ->
                val parts = line.split('\t').takeIf { it.size == 5 } ?: return@mapNotNull null
                val kind = SoundDevice.Kind.entries.find { it.name == parts[0] } ?: return@mapNotNull null
                DeviceSound(SoundDevice(parts[1], kind), SoundTuning.restore(parts[3]), HearingProfile.restore(parts[4]), parts[2].toLongOrNull() ?: 0)
            }
            return DeviceBook(lines.first().takeIf { key -> sounds.any { it.device.key == key } }, sounds)
        }
    }
}
