package com.eren.muzik.ui.settings

import com.eren.muzik.ui.components.WinterItem
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.eren.muzik.R
import com.eren.muzik.core.TextKey

/** Aranabilen bir ayar: adı, açıklaması, bulunduğu bölüm. [part] null ise DJ'in ya da sesin kendi sayfasındadır. */
internal data class SettingEntry(val title: Int, val note: Int, val part: SettingsPart?, val page: Extra? = null) {
    enum class Extra { DJ, SOUND, PROFILE }
}

/** Metne çevrilmiş ayar; arama bununla yapılır. */
internal data class SettingText(val entry: SettingEntry, val title: String, val note: String, val place: String)

internal object SettingsFind {
    /** Açılan sayfada parlayıp görünür yere kayacak ayarın adı. */
    var wanted by mutableStateOf<String?>(null)

    val all: List<SettingEntry> = listOf(
        SettingEntry(R.string.wall_title, R.string.wall_about, SettingsPart.LOOK),
        SettingEntry(R.string.theme_title, R.string.theme_about, SettingsPart.LOOK), SettingEntry(R.string.cover_tint, R.string.cover_tint_note, SettingsPart.LOOK), SettingEntry(R.string.phone_look_title, R.string.phone_look_about, SettingsPart.LOOK), SettingEntry(R.string.pull_search, R.string.pull_search_note, SettingsPart.LOOK), SettingEntry(R.string.map_touch, R.string.map_touch_note, SettingsPart.LOOK), SettingEntry(R.string.deck_touch, R.string.deck_touch_note, SettingsPart.LOOK), SettingEntry(R.string.cover_touch, R.string.cover_touch_note, SettingsPart.LOOK), SettingEntry(R.string.swipe_rows, R.string.swipe_rows_note, SettingsPart.LOOK), SettingEntry(R.string.swipe_mini, R.string.swipe_mini_note, SettingsPart.LOOK), SettingEntry(R.string.pull_player, R.string.pull_player_note, SettingsPart.LOOK),
        SettingEntry(R.string.snow, R.string.snow_note, SettingsPart.WINTER), SettingEntry(R.string.show_new_year, R.string.show_new_year_note, SettingsPart.WINTER), SettingEntry(R.string.show_news, R.string.part_look, SettingsPart.LOOK), SettingEntry(R.string.show_welcome, R.string.part_look, SettingsPart.LOOK),
        SettingEntry(R.string.plug_resumes, R.string.plug_resumes_note, SettingsPart.PLAYER), SettingEntry(R.string.battery_title, R.string.battery_note, SettingsPart.PERFORMANCE), SettingEntry(R.string.effects, R.string.effects_note, SettingsPart.PERFORMANCE), SettingEntry(R.string.sound_title, R.string.sound_note, SettingsPart.PLAYER), SettingEntry(R.string.seek_step, R.string.seek_step_note, SettingsPart.PLAYER),
        SettingEntry(R.string.lyric_line, R.string.lyric_line_note, SettingsPart.LYRICS), SettingEntry(R.string.find_lyrics, R.string.find_lyrics_note, SettingsPart.LYRICS),
        SettingEntry(R.string.lyrics_files, R.string.lyrics_files_note, SettingsPart.LYRICS), SettingEntry(R.string.main_translator, R.string.part_lyrics, SettingsPart.LYRICS),
        SettingEntry(R.string.deepl_title, R.string.deepl_off, SettingsPart.LYRICS), SettingEntry(R.string.languages_installed, R.string.part_lyrics, SettingsPart.LYRICS),
        SettingEntry(R.string.saver_title, R.string.saver_note, SettingsPart.ONLINE), SettingEntry(R.string.quality_wifi, R.string.quality_note, SettingsPart.ONLINE), SettingEntry(R.string.quality_mobile, R.string.quality_note, SettingsPart.ONLINE),
        SettingEntry(R.string.download_quality, R.string.settings_download, SettingsPart.ONLINE), SettingEntry(R.string.download_wifi, R.string.download_wifi_detail, SettingsPart.ONLINE),
        SettingEntry(R.string.sources_title, R.string.sources_note, SettingsPart.ONLINE), SettingEntry(R.string.complete_tags, R.string.complete_tags_note, SettingsPart.LIBRARY),
        SettingEntry(R.string.covers_refresh, R.string.covers_note, SettingsPart.LIBRARY), SettingEntry(R.string.backup_save, R.string.care_title, SettingsPart.LIBRARY),
        SettingEntry(R.string.albums_tidy, R.string.albums_tidy_note, SettingsPart.LIBRARY),
        SettingEntry(R.string.tile_dj, R.string.tile_add, SettingsPart.OTHER),
        SettingEntry(R.string.pc_visible, R.string.pc_visible_note, SettingsPart.PC),
        SettingEntry(R.string.share_setting, R.string.share_setting_note, SettingsPart.SHARE),
        SettingEntry(R.string.settings_update, R.string.part_update, SettingsPart.UPDATE), SettingEntry(R.string.car_title, R.string.car_note, SettingsPart.OTHER),
        SettingEntry(R.string.engine_test_title, R.string.engine_test_about, SettingsPart.OTHER), SettingEntry(R.string.key_title, R.string.part_other, SettingsPart.OTHER),
        SettingEntry(R.string.dj_volume, R.string.dj_volume_note, null, SettingEntry.Extra.DJ), SettingEntry(R.string.dj_jessica, R.string.dj_jessica_ready, null, SettingEntry.Extra.DJ),
        SettingEntry(R.string.dj_voice, R.string.dj_voice_note, null, SettingEntry.Extra.DJ), SettingEntry(R.string.dj_taste, R.string.dj_settings, null, SettingEntry.Extra.DJ),
        SettingEntry(R.string.profile_title, R.string.profile_detail, null, SettingEntry.Extra.PROFILE),
        SettingEntry(R.string.device_sounds, R.string.device_own, null, SettingEntry.Extra.SOUND),
        SettingEntry(R.string.room_title, R.string.room_item, null, SettingEntry.Extra.SOUND), SettingEntry(R.string.hearing_title, R.string.hearing_item, null, SettingEntry.Extra.SOUND),
        SettingEntry(R.string.scene_title, R.string.scene_about, null, SettingEntry.Extra.SOUND),
        SettingEntry(R.string.mix_title, R.string.mix_note, null, SettingEntry.Extra.SOUND), SettingEntry(R.string.speed_title, R.string.speed_note, null, SettingEntry.Extra.SOUND),
        SettingEntry(R.string.level_now, R.string.sound_note, null, SettingEntry.Extra.SOUND), SettingEntry(R.string.bass_title, R.string.bass_note, null, SettingEntry.Extra.SOUND),
    ) + WinterItem.entries.map { SettingEntry(it.label, it.note, SettingsPart.WINTER) }

    /** Yazılan her sözcük geçmeli; adında geçen, yalnız açıklamasında geçenden önce gelir. */
    fun search(query: String, texts: List<SettingText>): List<SettingText> {
        val words = TextKey.norm(query).split(' ').filter { it.isNotBlank() }
        if (words.isEmpty()) return emptyList()
        return texts.mapNotNull { one ->
            val title = TextKey.norm(one.title)
            val whole = title + " " + TextKey.norm(one.note) + " " + TextKey.norm(one.place)
            if (!words.all { it in whole }) return@mapNotNull null
            one to when {
                title.startsWith(words.first()) -> 0
                words.all { it in title } -> 1
                words.any { it in title } -> 2
                else -> 3
            }
        }.sortedBy { it.second }.map { it.first }
    }
}
