package com.eren.muzik.ui.onboarding

import androidx.annotation.ArrayRes
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.eren.muzik.R

/** Güncellemeyle gelen özellik. [since] geldiği sürüm kodu; o sürümden önce son kez bakan görür. [icons] [points] ile aynı sırada. */
enum class News(
    val since: Int, val color: Long, @param:DrawableRes val icon: Int, @param:StringRes val title: Int, @param:StringRes val text: Int, @param:ArrayRes val points: Int, val icons: List<Int>,
) {
    RULES(85, 0xFFFFB37A, R.drawable.ic_settings, R.string.news_rules, R.string.news_rules_text, R.array.news_rules_points, listOf(R.drawable.ic_mic, R.drawable.ic_effect, R.drawable.ic_headphones)),
    FIND(84, 0xFF9CC4FF, R.drawable.ic_search, R.string.news_find, R.string.news_find_text, R.array.news_find_points, listOf(R.drawable.ic_heart, R.drawable.ic_lyrics, R.drawable.ic_history)),
    PAST(83, 0xFF9FD8C8, R.drawable.ic_history, R.string.news_past, R.string.news_past_text, R.array.news_past_points, listOf(R.drawable.ic_play, R.drawable.ic_queue_add)),
    THEME(82, 0xFFB9C6FF, R.drawable.ic_image, R.string.news_theme, R.string.news_theme_text, R.array.news_theme_points, listOf(R.drawable.ic_settings, R.drawable.ic_play, R.drawable.ic_grid)),
    DECKS(81, 0xFFFF8FA3, R.drawable.ic_shuffle, R.string.news_decks, R.string.news_decks_text, R.array.news_decks_points, listOf(R.drawable.ic_mic, R.drawable.ic_refresh, R.drawable.ic_settings)),
    HOOK(78, 0xFF9BE8B0, R.drawable.ic_mic, R.string.news_hook, R.string.news_hook_text, R.array.news_hook_points, listOf(R.drawable.ic_mic, R.drawable.ic_shuffle, R.drawable.ic_lyrics)),
    SET(77, 0xFFFF9B73, R.drawable.ic_target, R.string.news_set, R.string.news_set_text, R.array.news_set_points, listOf(R.drawable.ic_target, R.drawable.ic_search, R.drawable.ic_playlist_add)),
    BRAIN(76, 0xFFFFD58A, R.drawable.ic_smart, R.string.news_brain, R.string.news_brain_text, R.array.news_brain_points, listOf(R.drawable.ic_eye, R.drawable.ic_target, R.drawable.ic_refresh)),
    PLAYERS(74, 0xFFFF9F6B, R.drawable.ic_image, R.string.news_players, R.string.news_players_text, R.array.news_players_points, listOf(R.drawable.ic_grid, R.drawable.ic_target, R.drawable.ic_settings)),
    SEEK(73, 0xFF7FE3F0, R.drawable.ic_search, R.string.news_seek, R.string.news_seek_text, R.array.news_seek_points, listOf(R.drawable.ic_collapse, R.drawable.ic_search, R.drawable.ic_settings)),
    FREE(72, 0xFFC79BFF, R.drawable.ic_cloud, R.string.news_free, R.string.news_free_text, R.array.news_free_points, listOf(R.drawable.ic_refresh, R.drawable.ic_library, R.drawable.ic_sort)),
    PC(69, 0xFF7FB2FF, R.drawable.ic_computer, R.string.news_pc, R.string.news_pc_text, R.array.news_pc_points, listOf(R.drawable.ic_smart, R.drawable.ic_playlist_add, R.drawable.ic_eye_off)),
    LOOKS(67, 0xFFFFB36B, R.drawable.ic_grid, R.string.news_looks, R.string.news_looks_text, R.array.news_looks_points, listOf(R.drawable.ic_grid, R.drawable.ic_smart, R.drawable.ic_settings)),
    DEVICE(66, 0xFF8BE8C4, R.drawable.ic_headphones, R.string.news_device, R.string.news_device_text, R.array.news_device_points, listOf(R.drawable.ic_refresh, R.drawable.ic_quality, R.drawable.ic_settings)),
    WALL(65, 0xFFFF8FB8, R.drawable.ic_image, R.string.news_wall, R.string.news_wall_text, R.array.news_wall_points, listOf(R.drawable.ic_palette, R.drawable.ic_effect, R.drawable.ic_battery)),
    ROOM(70, 0xFF7FE3F0, R.drawable.ic_volume, R.string.news_room, R.string.news_room_text, R.array.news_room_points, listOf(R.drawable.ic_check, R.drawable.ic_headphones, R.drawable.ic_target)),
    HEARING(64, 0xFF8FC4FF, R.drawable.ic_headphones, R.string.news_hearing, R.string.news_hearing_text, R.array.news_hearing_points, listOf(R.drawable.ic_check, R.drawable.ic_quality, R.drawable.ic_eye_off)),
    COVERS(64, 0xFFFFC36B, R.drawable.ic_search, R.string.news_covers, R.string.news_covers_text, R.array.news_covers_points, listOf(R.drawable.ic_more, R.drawable.ic_lyrics, R.drawable.ic_sort)),
    JAM(63, 0xFFC9A0FF, R.drawable.ic_together, R.string.news_jam, R.string.news_jam_text, R.array.news_jam_points, listOf(R.drawable.ic_queue, R.drawable.ic_heart, R.drawable.ic_settings)),
    SPOTIFY(60, 0xFF7BE0A4, R.drawable.ic_library, R.string.news_spotify, R.string.news_spotify_text, R.array.news_spotify_points, listOf(R.drawable.ic_heart, R.drawable.ic_check, R.drawable.ic_library)),
    TOUCHES(59, 0xFF8BE8A4, R.drawable.ic_battery, R.string.news_touches, R.string.news_touches_text, R.array.news_touches_points, listOf(R.drawable.ic_battery, R.drawable.ic_headphones, R.drawable.ic_search)),
    LIST_MIX(58, 0xFF7FD6FF, R.drawable.ic_sort, R.string.news_list_mix, R.string.news_list_mix_text, R.array.news_list_mix_points, listOf(R.drawable.ic_effect, R.drawable.ic_smart, R.drawable.ic_target)),
    BASS(57, 0xFFFF9F6B, R.drawable.ic_effect, R.string.news_bass, R.string.news_bass_text, R.array.news_bass_points, listOf(R.drawable.ic_target, R.drawable.ic_volume, R.drawable.ic_moon)),
    MAP(55, 0xFFFFD58A, R.drawable.ic_map, R.string.news_map, R.string.news_map_text, R.array.news_map_points, listOf(R.drawable.ic_pen, R.drawable.ic_moon, R.drawable.ic_target)),
    READY(54, 0xFF8BE8C4, R.drawable.ic_palette, R.string.news_ready, R.string.news_ready_text, R.array.news_ready_points, listOf(R.drawable.ic_shuffle, R.drawable.ic_sticker, R.drawable.ic_settings)),
    COVER(53, 0xFFFF8FA6, R.drawable.ic_sticker, R.string.news_cover, R.string.news_cover_text, R.array.news_cover_points, listOf(R.drawable.ic_eye, R.drawable.ic_image, R.drawable.ic_undo)),
    TOGETHER(51, 0xFF6FD6FF, R.drawable.ic_together, R.string.news_together, R.string.news_together_text, R.array.news_together_points, listOf(R.drawable.ic_share_near, R.drawable.ic_play, R.drawable.ic_smart)),
    SCENE(51, 0xFFFFC36B, R.drawable.ic_effect, R.string.news_scene, R.string.news_scene_text, R.array.news_scene_points, listOf(R.drawable.ic_effect, R.drawable.ic_sort, R.drawable.ic_palette)),
    MIXER(48, 0xFFFF8A5C, R.drawable.ic_shuffle, R.string.news_mixer, R.string.news_mixer_text, R.array.news_mixer_points, listOf(R.drawable.ic_lyrics, R.drawable.ic_quality, R.drawable.ic_smart)),
    MOOD(48, 0xFF9A7BFF, R.drawable.ic_palette, R.string.news_mood, R.string.news_mood_text, R.array.news_mood_points, listOf(R.drawable.ic_heart, R.drawable.ic_smart, R.drawable.ic_queue)),
    SEARCH(48, 0xFF7FB2FF, R.drawable.ic_search, R.string.news_search, R.string.news_search_text, R.array.news_search_points, listOf(R.drawable.ic_check, R.drawable.ic_shuffle, R.drawable.ic_note)),
    LIBRARY(48, 0xFF7BE0A4, R.drawable.ic_library, R.string.news_library, R.string.news_library_text, R.array.news_library_points, listOf(R.drawable.ic_download, R.drawable.ic_search, R.drawable.ic_sort)),
    SMOOTH(48, 0xFFB79BFF, R.drawable.ic_smart, R.string.news_smooth, R.string.news_smooth_text, R.array.news_smooth_points, listOf(R.drawable.ic_refresh, R.drawable.ic_palette, R.drawable.ic_settings)),
    SMALL(48, 0xFF8BE8C4, R.drawable.ic_check, R.string.news_small, R.string.news_small_text, R.array.news_small_points, listOf(R.drawable.ic_headphones, R.drawable.ic_download, R.drawable.ic_shuffle)),
    WINTER(47, 0xFFFF9AA8, R.drawable.ic_home, R.string.news_winter, R.string.news_winter_text, R.array.news_winter_points, listOf(R.drawable.ic_smart, R.drawable.ic_add, R.drawable.ic_settings)),
    FOR_YOU(46, 0xFFFFC36B, R.drawable.ic_heart_filled, R.string.news_for_you, R.string.news_for_you_text, R.array.news_for_you_points, listOf(R.drawable.ic_home, R.drawable.ic_refresh, R.drawable.ic_palette)),
    TOUCH(42, 0xFFFFA0D0, R.drawable.ic_share_near, R.string.news_touch, R.string.news_touch_text, R.array.news_touch_points, listOf(R.drawable.ic_share_near, R.drawable.ic_note, R.drawable.ic_settings)),
    CAR(42, 0xFFA8E08A, R.drawable.ic_forward, R.string.news_car, R.string.news_car_text, R.array.news_car_points, listOf(R.drawable.ic_play, R.drawable.ic_volume, R.drawable.ic_settings)),
    RADIO(40, 0xFFFFB37A, R.drawable.ic_shuffle, R.string.news_radio, R.string.news_radio_text, R.array.news_radio_points, listOf(R.drawable.ic_note, R.drawable.ic_repeat, R.drawable.ic_search)),
    GLASS(38, 0xFFA9D8FF, R.drawable.ic_grid, R.string.news_glass, R.string.news_glass_text, R.array.news_glass_points, listOf(R.drawable.ic_grid, R.drawable.ic_more, R.drawable.ic_close)),
    DJ(37, 0xFFE7A0FF, R.drawable.ic_volume, R.string.news_dj, R.string.news_dj_text, R.array.news_dj_points, listOf(R.drawable.ic_heart, R.drawable.ic_refresh, R.drawable.ic_search)),
    LYRIC(37, 0xFFFFE08A, R.drawable.ic_lyrics, R.string.news_lyric, R.string.news_lyric_text, R.array.news_lyric_points, listOf(R.drawable.ic_lyrics, R.drawable.ic_play, R.drawable.ic_translate));

    /** Sahnesi ekranın üst yarısını doldurur; ötekiler küçüktür, ortaya indirilir. */
    val big: Boolean get() = since >= 63

    companion object {
        val latest = entries.maxOf { it.since }

        /** [seen] son gösterilen sürüm; hiç gösterilmediyse 0. Yeniler önce. */
        fun after(seen: Int): List<News> = entries.filter { it.since > seen }.sortedByDescending { it.since }
    }
}
