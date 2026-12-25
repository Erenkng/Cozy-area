package com.eren.muzik.settings

import com.eren.muzik.mix.MixMode
import com.eren.muzik.player.LevelTarget
import com.eren.muzik.dj.DjTaste
import com.eren.muzik.dj.DjMemory
import com.eren.muzik.dj.DjPrefs
import com.eren.muzik.download.OwnSource
import com.eren.muzik.player.SoundTuning
import com.eren.muzik.translate.TranslationModel
import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.eren.muzik.data.DownloadQuality
import com.eren.muzik.data.OnlineQuality
import com.eren.muzik.data.NavLabels
import com.eren.muzik.data.ShuffleMode
import com.eren.muzik.data.SongSort
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.settings by preferencesDataStore("ayarlar")

/** Kalıcı ayarlar. Gizli bilgi (API anahtarı) buraya düz metin olarak yazılmaz. */
class SettingsStore(private val context: Context) : DjPrefs {
    val songSort: Flow<SongSort> = read(SONG_SORT) { name -> SongSort.entries.find { it.name == name } ?: SongSort.TITLE }

    suspend fun setSongSort(sort: SongSort) {
        context.settings.edit { it[SONG_SORT] = sort.name }
    }

    /** Karşılama ekranı görüldü mü? */
    val welcomed: Flow<Boolean> = read(WELCOMED) { it == true }

    suspend fun setWelcomed(value: Boolean) {
        context.settings.edit { it[WELCOMED] = value }
    }

    /** Yeniliklerin son gösterildiği sürüm kodu; hiç gösterilmediyse 0. */
    val newsSeen: Flow<Int> = read(NEWS_SEEN) { it ?: 0 }

    suspend fun setNewsSeen(version: Int) {
        context.settings.edit { it[NEWS_SEEN] = version }
    }

    val wifiQuality: Flow<OnlineQuality> = read(WIFI_QUALITY) { OnlineQuality.of(it) }
    val mobileQuality: Flow<OnlineQuality> = read(MOBILE_QUALITY) { OnlineQuality.of(it) }

    suspend fun setWifiQuality(quality: OnlineQuality) {
        context.settings.edit { it[WIFI_QUALITY] = quality.name }
    }

    suspend fun setMobileQuality(quality: OnlineQuality) {
        context.settings.edit { it[MOBILE_QUALITY] = quality.name }
    }

    val shuffleMode: Flow<ShuffleMode> = read(SHUFFLE_MODE) { ShuffleMode.of(it) }

    suspend fun setShuffleMode(mode: ShuffleMode) {
        context.settings.edit { it[SHUFFLE_MODE] = mode.name }
    }

    /** Eksik sanatçı, albüm ve kapağı katalogdan tamamlama. */
    val completeTags: Flow<Boolean> = read(COMPLETE_TAGS) { it != false }

    suspend fun setCompleteTags(value: Boolean) {
        context.settings.edit { it[COMPLETE_TAGS] = value }
    }

    /** Şarkı satırını sağa ya da sola çekince iş yapılsın mı? */
    val swipeRows: Flow<Boolean> = read(SWIPE_ROWS) { it != false }

    suspend fun setSwipeRows(value: Boolean) {
        context.settings.edit { it[SWIPE_ROWS] = value }
    }

    /** Alt çubukta sekme adları. */
    val navLabels: Flow<NavLabels> = read(NAV_LABELS) { name -> NavLabels.entries.find { it.name == name } ?: NavLabels.ALWAYS }

    suspend fun setNavLabels(value: NavLabels) {
        context.settings.edit { it[NAV_LABELS] = value.name }
    }

    /** Tablette kadran sol köşede. */
    val leftHanded: Flow<Boolean> = read(LEFT_HANDED) { it == true }

    suspend fun setLeftHanded(value: Boolean) {
        context.settings.edit { it[LEFT_HANDED] = value }
    }

    /** Kitaplık ızgara mı, liste mi; ada göre mi, son kullanılana göre mi? */
    val libraryGrid: Flow<Boolean> = read(LIBRARY_GRID) { it == true }
    val libraryByName: Flow<Boolean> = read(LIBRARY_BY_NAME) { it == true }

    suspend fun setLibraryGrid(value: Boolean) {
        context.settings.edit { it[LIBRARY_GRID] = value }
    }

    suspend fun setLibraryByName(value: Boolean) {
        context.settings.edit { it[LIBRARY_BY_NAME] = value }
    }

    /** Çeviri yöntemi değişince eski çeviriler bir kez silinir; [clear] yalnız o zaman çağrılır. */
    suspend fun onNewTranslationMethod(clear: suspend () -> Unit) {
        if (context.settings.data.first()[TRANSLATION_METHOD] == TRANSLATION_VERSION) return
        clear()
        context.settings.edit { it[TRANSLATION_METHOD] = TRANSLATION_VERSION }
    }

    /** Kapağın kendiliğinden hafifçe hareket etmesi. */
    val livingCover: Flow<Boolean> = read(LIVING_COVER) { it != false }

    suspend fun setLivingCover(value: Boolean) {
        context.settings.edit { it[LIVING_COVER] = value }
    }

    /** Yabancı sözlerin altında Türkçesi görünsün mü? */
    val translateLyrics: Flow<Boolean> = read(TRANSLATE) { it == true }

    suspend fun setTranslateLyrics(value: Boolean) {
        context.settings.edit { it[TRANSLATE] = value }
    }

    /** Söz zemininin vuruşa ne kadar uyacağı, yüzde; 0 kapalı. */
    val beatPercent: Flow<Int> = read(BEAT) { it ?: 25 }

    suspend fun setBeatPercent(value: Int) {
        context.settings.edit { it[BEAT] = value.coerceIn(0, 100) }
    }

    /** Sözler neyle çevrilsin? DeepL seçiliyken anahtar yoksa telefonda çevrilir. */
    val translationModel: Flow<TranslationModel> = read(TRANSLATION_MODEL) { name -> TranslationModel.entries.find { it.name == name } ?: TranslationModel.QUALITY }

    suspend fun setTranslationModel(value: TranslationModel) {
        context.settings.edit { it[TRANSLATION_MODEL] = value.name }
    }

    /** Büyük yazılan söz çevirisi mi olsun? Değilse özgün söz büyük, çeviri altında. */
    val translationFirst: Flow<Boolean> = read(TRANSLATION_FIRST) { it == true }

    suspend fun setTranslationFirst(value: Boolean) {
        context.settings.edit { it[TRANSLATION_FIRST] = value }
    }

    /** Yeniden eskiye son aramalar; yalnız telefonda durur. */
    val recentSearches: Flow<List<String>> = read(RECENT_SEARCHES) { it?.split('\n').orEmpty() }

    suspend fun addRecentSearch(text: String) {
        context.settings.edit { saved ->
            val before = saved[RECENT_SEARCHES]?.split('\n').orEmpty()
            saved[RECENT_SEARCHES] = (listOf(text.replace('\n', ' ')) + before).distinctBy { it.lowercase() }.take(12).joinToString("\n")
        }
    }

    suspend fun clearRecentSearches() {
        context.settings.edit { it.remove(RECENT_SEARCHES) }
    }

    val downloadQuality: Flow<DownloadQuality> = read(DOWNLOAD_QUALITY) { name -> DownloadQuality.entries.find { it.name == name } ?: DownloadQuality.COMPATIBLE }

    suspend fun setDownloadQuality(quality: DownloadQuality) {
        context.settings.edit { it[DOWNLOAD_QUALITY] = quality.name }
    }

    val downloadWifiOnly: Flow<Boolean> = read(DOWNLOAD_WIFI) { it == true }

    suspend fun setDownloadWifiOnly(value: Boolean) {
        context.settings.edit { it[DOWNLOAD_WIFI] = value }
    }

    val downloadsPaused: Flow<Boolean> = read(DOWNLOADS_PAUSED) { it == true }

    suspend fun setDownloadsPaused(value: Boolean) {
        context.settings.edit { it[DOWNLOADS_PAUSED] = value }
    }

    /** "Yalnız indirme hakkın olan…" bir kez gösterilir. */
    val downloadNoticeSeen: Flow<Boolean> = read(DOWNLOAD_NOTICE) { it == true }

    suspend fun setDownloadNoticeSeen() {
        context.settings.edit { it[DOWNLOAD_NOTICE] = true }
    }

    val motorUpdatedAt: Flow<Long?> = read(MOTOR_UPDATED) { it }

    suspend fun setMotorUpdatedAt(time: Long) {
        context.settings.edit { it[MOTOR_UPDATED] = time }
    }

    /** YouTube sınır koyduysa bu ana dek indirme tek tek. */
    val slowUntil: Flow<Long> = read(SLOW_UNTIL) { it ?: 0 }
    suspend fun setSlowUntil(at: Long) {
        context.settings.edit { it[SLOW_UNTIL] = at }
    }

    /** Hızlı mod: arka arkaya hata sayısı ve o gün Uyumlu ile başlanacaksa günü. */
    val fastFailures: Flow<Int> = read(FAST_FAILURES) { it ?: 0 }
    val compatDay: Flow<String?> = read(COMPAT_DAY) { it }

    suspend fun setFastState(failures: Int, compatDay: String?) {
        context.settings.edit {
            it[FAST_FAILURES] = failures
            if (compatDay == null) it.remove(COMPAT_DAY) else it[COMPAT_DAY] = compatDay
        }
    }

    /** Sözleri internetten bulma; kapalıyken yalnız kayıtlı ve dosyaya gömülü sözler. */
    /** Sayfa kaydırılınca alt çubuk küçülsün mü? */
    val floatingBar: Flow<Boolean> = read(FLOATING_BAR) { it != false }

    suspend fun setFloatingBar(value: Boolean) {
        context.settings.edit { it[FLOATING_BAR] = value }
    }

    /** Oynatıcıda söylenen satır görünsün mü? */
    val lyricLine: Flow<Boolean> = read(LYRIC_LINE) { it != false }

    suspend fun setLyricLine(value: Boolean) {
        context.settings.edit { it[LYRIC_LINE] = value }
    }

    val findLyrics: Flow<Boolean> = read(FIND_LYRICS) { it != false }

    suspend fun setFindLyrics(value: Boolean) {
        context.settings.edit { it[FIND_LYRICS] = value }
    }

    /** Bulunan sözleri şarkının yanına .lrc olarak yazma. */
    val lyricsFiles: Flow<Boolean> = read(LYRICS_FILES) { it != false }
    suspend fun setLyricsFiles(value: Boolean) {
        context.settings.edit { it[LYRICS_FILES] = value }
    }

    /** Kullanıcının indirme kaynakları; parolaları burada değil, şifreli depodadır. */
    val ownSources: Flow<List<OwnSource>> = read(OWN_SOURCES, OwnSource::restore)
    suspend fun setOwnSources(sources: List<OwnSource>) {
        context.settings.edit { it[OWN_SOURCES] = OwnSource.save(sources) }
    }

    /** Şarkılar vuruşu vuruşuna karışarak geçsin mi? */
    val mixMode: Flow<MixMode> = read(MIX) { name -> MixMode.entries.find { it.name == name } ?: MixMode.ALWAYS }
    suspend fun setMixMode(value: MixMode) {
        context.settings.edit { it[MIX] = value.name }
    }

    /** Bütün şarkılar aynı yükseklikte çalsın mı? */
    val levelTarget: Flow<LevelTarget> = read(LEVEL) { name -> LevelTarget.entries.find { it.name == name } ?: LevelTarget.NORMAL }
    suspend fun setLevelTarget(value: LevelTarget) {
        context.settings.edit { it[LEVEL] = value.name }
    }

    /** Sıkıştırmanın kestiği tizler tamamlansın mı? */
    val treble: Flow<Boolean> = read(TREBLE) { it != false }
    suspend fun setTreble(value: Boolean) {
        context.settings.edit { it[TREBLE] = value }
    }

    /** DJ: sesli konuşsun mu, ne kadar yeni şey çalsın, dinlenen şarkı kaç gün dinlensin. */
    override val djVoice: Flow<Boolean> = read(DJ_VOICE) { it != false }
    override val djTaste: Flow<DjTaste> = read(DJ_TASTE) { name -> DjTaste.entries.find { it.name == name } ?: DjTaste.BALANCED }
    override val djRest: Flow<Int> = read(DJ_REST) { (it ?: 3).coerceIn(1, 30) }
    override val djMemory: Flow<DjMemory> = read(DJ_MEMORY, DjMemory::restore)
    suspend fun setDjVoice(value: Boolean) {
        context.settings.edit { it[DJ_VOICE] = value }
    }

    suspend fun setDjTaste(value: DjTaste) {
        context.settings.edit { it[DJ_TASTE] = value.name }
    }

    suspend fun setDjRest(days: Int) {
        context.settings.edit { it[DJ_REST] = days }
    }

    override suspend fun setDjMemory(memory: DjMemory) {
        context.settings.edit { it[DJ_MEMORY] = memory.save() }
    }

    /** Yeni sürümü kendisi bulup indirir. */
    val autoUpdate: Flow<Boolean> = read(AUTO_UPDATE) { it != false }
    suspend fun setAutoUpdate(value: Boolean) {
        context.settings.edit { it[AUTO_UPDATE] = value }
    }

    val updateCheckedAt: Flow<Long> = read(UPDATE_CHECKED) { it ?: 0 }
    suspend fun setUpdateCheckedAt(at: Long) {
        context.settings.edit { it[UPDATE_CHECKED] = at }
    }

    /** Mini oynatıcıyı sağa sola kaydırınca şarkı değişir. */
    val swipeMini: Flow<Boolean> = read(SWIPE_MINI) { it != false }
    suspend fun setSwipeMini(value: Boolean) {
        context.settings.edit { it[SWIPE_MINI] = value }
    }

    /** Yanına gelen telefonu NFC ile bulma. */
    val nearShare: Flow<Boolean> = read(NEAR_SHARE) { it != false }
    suspend fun setNearShare(value: Boolean) {
        context.settings.edit { it[NEAR_SHARE] = value }
    }

    /** Yedek için; telefona özgü sayaçlar girmez. Gizli anahtarlar zaten burada durmaz. */
    suspend fun export(): Map<String, Any> = context.settings.data.first().asMap().entries.filter { it.key.name in PORTABLE.keys }
        .associate { (key, value) -> key.name to if (value is Int) value.toLong() else value }

    /** Tanınmayan ya da türü tutmayan ayar atlanır. */
    suspend fun import(values: Map<String, Any>) {
        context.settings.edit { all ->
            values.forEach { (name, value) ->
                when (PORTABLE[name]) {
                    Boolean::class -> if (value is Boolean) all[booleanPreferencesKey(name)] = value
                    Int::class -> if (value is Long) all[intPreferencesKey(name)] = value.toInt()
                    String::class -> if (value is String) all[stringPreferencesKey(name)] = value
                }
            }
        }
    }

    /** Eşitleyici. */
    val sound: Flow<SoundTuning> = read(SOUND) { SoundTuning.restore(it) }
    suspend fun setSound(tuning: SoundTuning) {
        context.settings.edit { it[SOUND] = tuning.save() }
    }

    private fun <T, R> read(key: Preferences.Key<T>, convert: (T?) -> R): Flow<R> = context.settings.data.map { convert(it[key]) }

    private companion object {
        val SONG_SORT = stringPreferencesKey("song_sort")
        val WIFI_QUALITY = stringPreferencesKey("wifi_quality")
        val MOBILE_QUALITY = stringPreferencesKey("mobile_quality")
        val SHUFFLE_MODE = stringPreferencesKey("shuffle_mode")
        val SWIPE_ROWS = booleanPreferencesKey("swipe_rows")
        val NAV_LABELS = stringPreferencesKey("nav_labels")
        val LIBRARY_GRID = booleanPreferencesKey("library_grid")
        val LIBRARY_BY_NAME = booleanPreferencesKey("library_by_name")
        val TRANSLATION_METHOD = intPreferencesKey("translation_method")

        /** 2: satır satır dil tanıma. */
        const val TRANSLATION_VERSION = 2
        val COMPLETE_TAGS = booleanPreferencesKey("complete_tags")
        val LIVING_COVER = booleanPreferencesKey("living_cover")
        val BEAT = intPreferencesKey("beat_percent_2")
        val TRANSLATION_FIRST = booleanPreferencesKey("translation_first")
        val TRANSLATE = booleanPreferencesKey("translate_lyrics")
        val RECENT_SEARCHES = stringPreferencesKey("recent_searches")
        val DOWNLOAD_QUALITY = stringPreferencesKey("download_quality")
        val DOWNLOAD_WIFI = booleanPreferencesKey("download_wifi_only")
        val DOWNLOADS_PAUSED = booleanPreferencesKey("downloads_paused")
        val DOWNLOAD_NOTICE = booleanPreferencesKey("download_notice")
        val MOTOR_UPDATED = longPreferencesKey("motor_updated_at")
        val FAST_FAILURES = intPreferencesKey("fast_failures")
        val SLOW_UNTIL = longPreferencesKey("slow_until")
        val TRANSLATION_MODEL = stringPreferencesKey("translation_model")
        val LEFT_HANDED = booleanPreferencesKey("left_handed")
        val COMPAT_DAY = stringPreferencesKey("compat_day")
        val FIND_LYRICS = booleanPreferencesKey("find_lyrics")
        val LYRIC_LINE = booleanPreferencesKey("lyric_line")
        val FLOATING_BAR = booleanPreferencesKey("floating_bar")
        val SOUND = stringPreferencesKey("sound")

        /** Yedeklenen ayarlar ve türleri. */
        val PORTABLE = mapOf(
            "song_sort" to String::class, "wifi_quality" to String::class, "mobile_quality" to String::class, "shuffle_mode" to String::class, "swipe_rows" to Boolean::class,
            "nav_labels" to String::class, "library_grid" to Boolean::class, "library_by_name" to Boolean::class, "complete_tags" to Boolean::class, "living_cover" to Boolean::class,
            "beat_percent_2" to Int::class, "translation_first" to Boolean::class, "translate_lyrics" to Boolean::class, "download_quality" to String::class, "download_wifi_only" to Boolean::class,
            "translation_model" to String::class, "left_handed" to Boolean::class, "find_lyrics" to Boolean::class, "lyric_line" to Boolean::class, "floating_bar" to Boolean::class, "auto_update" to Boolean::class, "near_share" to Boolean::class,
            "swipe_mini" to Boolean::class, "lyrics_files" to Boolean::class, "mix" to String::class, "level" to String::class, "treble" to Boolean::class, "dj_voice" to Boolean::class, "dj_taste" to String::class, "dj_rest" to Int::class, "dj_memory" to String::class, "sound" to String::class,
        )
        val LYRICS_FILES = booleanPreferencesKey("lyrics_files")
        val OWN_SOURCES = stringPreferencesKey("own_sources")
        val MIX = stringPreferencesKey("mix")
        val LEVEL = stringPreferencesKey("level")
        val TREBLE = booleanPreferencesKey("treble")
        val DJ_VOICE = booleanPreferencesKey("dj_voice")
        val DJ_TASTE = stringPreferencesKey("dj_taste")
        val DJ_REST = intPreferencesKey("dj_rest")
        val DJ_MEMORY = stringPreferencesKey("dj_memory")
        val AUTO_UPDATE = booleanPreferencesKey("auto_update")
        val UPDATE_CHECKED = longPreferencesKey("update_checked_at")
        val SWIPE_MINI = booleanPreferencesKey("swipe_mini")
        val NEAR_SHARE = booleanPreferencesKey("near_share")
        val WELCOMED = booleanPreferencesKey("welcomed")
        val NEWS_SEEN = intPreferencesKey("news_seen")
    }
}
