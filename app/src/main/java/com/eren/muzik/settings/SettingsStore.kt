package com.eren.muzik.settings

import com.eren.muzik.mix.DjMixing
import com.eren.muzik.ui.theme.AppTheme
import com.eren.muzik.ui.player.PhoneLook
import com.eren.muzik.net.DataSaver
import com.eren.muzik.haptics.BassTuning
import com.eren.muzik.player.DeviceBook
import com.eren.muzik.player.HearingProfile
import com.eren.muzik.player.SoundDevice
import com.eren.muzik.player.RoomShelf
import com.eren.muzik.player.RoomTuning
import com.eren.muzik.player.SceneTuning
import com.eren.muzik.ui.tablet.LargeLook
import com.eren.muzik.ui.wallpaper.WallTuning
import com.eren.muzik.data.RecentFind
import com.eren.muzik.data.ShelfSort
import com.eren.muzik.data.ListOrder
import kotlinx.coroutines.flow.combine
import com.eren.muzik.ui.components.WinterItem
import com.eren.muzik.ui.components.WinterLook
import com.eren.muzik.dj.DjBlend
import com.eren.muzik.ui.components.SnowMode
import com.eren.muzik.radio.PastMixes
import com.eren.muzik.radio.PastMix
import com.eren.muzik.mix.MixMode
import com.eren.muzik.player.LevelTarget
import com.eren.muzik.dj.DjTaste
import com.eren.muzik.dj.DjGuess
import com.eren.muzik.dj.DjMemory
import com.eren.muzik.dj.DjPrefs
import com.eren.muzik.download.OwnSource
import com.eren.muzik.player.SoundTuning
import com.eren.muzik.translate.TranslationModel
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.eren.muzik.data.DownloadQuality
import com.eren.muzik.data.OnlineQuality
import com.eren.muzik.data.ShuffleMode
import com.eren.muzik.data.SongSort
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/** Çift dokununca atlanabilecek saniyeler; 0 kapalı. */
val SEEK_STEPS = listOf(0, 5, 10, 15, 30)

/** Kalıcı ayarlar. Gizli bilgi (API anahtarı) buraya düz metin olarak yazılmaz. */
class SettingsStore(private val store: DataStore<Preferences>) : DjPrefs {
    val songSort: Flow<SongSort> = read(SONG_SORT) { name -> SongSort.entries.find { it.name == name } ?: SongSort.TITLE }

    suspend fun setSongSort(sort: SongSort) {
        store.edit { it[SONG_SORT] = sort.name }
    }

    /** Karşılama ekranı görüldü mü? */
    val welcomed: Flow<Boolean> = read(WELCOMED) { it == true }

    suspend fun setWelcomed(value: Boolean) {
        store.edit { it[WELCOMED] = value }
    }

    /** Yeniliklerin son gösterildiği sürüm kodu; hiç gösterilmediyse 0. */
    val newsSeen: Flow<Int> = read(NEWS_SEEN) { it ?: 0 }

    suspend fun setNewsSeen(version: Int) {
        store.edit { it[NEWS_SEEN] = version }
    }

    val wifiQuality: Flow<OnlineQuality> = read(WIFI_QUALITY) { OnlineQuality.of(it) }
    val mobileQuality: Flow<OnlineQuality> = read(MOBILE_QUALITY) { OnlineQuality.of(it) }

    suspend fun setWifiQuality(quality: OnlineQuality) {
        store.edit { it[WIFI_QUALITY] = quality.name }
    }

    suspend fun setMobileQuality(quality: OnlineQuality) {
        store.edit { it[MOBILE_QUALITY] = quality.name }
    }

    val shuffleMode: Flow<ShuffleMode> = read(SHUFFLE_MODE) { ShuffleMode.of(it) }

    suspend fun setShuffleMode(mode: ShuffleMode) {
        store.edit { it[SHUFFLE_MODE] = mode.name }
    }

    /** Eksik sanatçı, albüm ve kapağı katalogdan tamamlama. */
    val completeTags: Flow<Boolean> = read(COMPLETE_TAGS) { it != false }

    suspend fun setCompleteTags(value: Boolean) {
        store.edit { it[COMPLETE_TAGS] = value }
    }

    /** Şarkı satırını sağa ya da sola çekince iş yapılsın mı? */
    /** Basın titreşime çevrilmesi ve telefona göre ayarı. */
    val bass: Flow<BassTuning> = read(BASS, BassTuning::restore)

    suspend fun setBass(value: BassTuning) {
        store.edit { it[BASS] = value.save() }
    }

    /** Plağı parmakla çevirme. */
    val deckTouch: Flow<Boolean> = read(DECK_TOUCH) { it != false }

    suspend fun setDeckTouch(value: Boolean) {
        store.edit { it[DECK_TOUCH] = value }
    }

    /** Uyku zamanlayıcının sonunda ses erisin mi? */
    val sleepMelts: Flow<Boolean> = read(SLEEP_MELTS) { it != false }

    suspend fun setSleepMelts(value: Boolean) {
        store.edit { it[SLEEP_MELTS] = value }
    }

    /** Müzik haritasında sürükleme, iki parmakla yaklaşma ve yol çizme. */
    val mapTouch: Flow<Boolean> = read(MAP_TOUCH) { it != false }

    suspend fun setMapTouch(value: Boolean) {
        store.edit { it[MAP_TOUCH] = value }
    }

    /** Kapak düzenleyicide katmanı parmakla taşıma. */
    val coverTouch: Flow<Boolean> = read(COVER_TOUCH) { it != false }

    suspend fun setCoverTouch(value: Boolean) {
        store.edit { it[COVER_TOUCH] = value }
    }

    val swipeRows: Flow<Boolean> = read(SWIPE_ROWS) { it != false }

    suspend fun setSwipeRows(value: Boolean) {
        store.edit { it[SWIPE_ROWS] = value }
    }

    /** Tablette kadran sol köşede. */
    /** Büyük ekranın düzeni; daha seçilmediyse null. */
    val largeLook: Flow<LargeLook?> = read(LARGE_LOOK, LargeLook::of)
    /** Görünüş: kapak rengi ya da Material. */
    val theme: Flow<AppTheme> = read(THEME, AppTheme::of)
    /** Material teması rengini çalan kapaktan alsın mı? Kapalıysa duvar kâğıdından. */
    val coverTint: Flow<Boolean> = read(COVER_TINT) { it != false }
    suspend fun setCoverTint(value: Boolean) { store.edit { it[COVER_TINT] = value } }
    suspend fun setTheme(theme: AppTheme) { store.edit { it[THEME] = theme.name } }
    val phoneLook: Flow<PhoneLook> = read(PHONE_LOOK) { PhoneLook.of(it) ?: PhoneLook.USUAL }
    suspend fun setPhoneLook(value: PhoneLook) { store.edit { it[PHONE_LOOK] = value.name } }
    suspend fun setLargeLook(value: LargeLook) { store.edit { it[LARGE_LOOK] = value.name } }


    /** Kitaplık ızgara mı, liste mi; ada göre mi, son kullanılana göre mi? */
    val libraryGrid: Flow<Boolean> = read(LIBRARY_GRID) { it == true }
    val libraryByName: Flow<Boolean> = read(LIBRARY_BY_NAME) { it == true }

    suspend fun setLibraryGrid(value: Boolean) {
        store.edit { it[LIBRARY_GRID] = value }
    }

    suspend fun setLibraryByName(value: Boolean) {
        store.edit { it[LIBRARY_BY_NAME] = value }
    }

    /** Çeviri yöntemi değişince eski çeviriler bir kez silinir; [clear] yalnız o zaman çağrılır. */
    suspend fun onNewTranslationMethod(clear: suspend () -> Unit) {
        if (store.data.first()[TRANSLATION_METHOD] == TRANSLATION_VERSION) return
        clear()
        store.edit { it[TRANSLATION_METHOD] = TRANSLATION_VERSION }
    }

    /** Kulaklık çıkınca duran müzik, geri takılınca sürsün mü? */
    val plugResumes: Flow<Boolean> = read(PLUG_RESUMES) { it != false }

    suspend fun setPlugResumes(value: Boolean) {
        store.edit { it[PLUG_RESUMES] = value }
    }

    /** Oynatıcının sağındaki süre: kalan yerine şarkının tamamı. */
    val totalTime: Flow<Boolean> = read(TOTAL_TIME) { it == true }

    suspend fun setTotalTime(value: Boolean) {
        store.edit { it[TOTAL_TIME] = value }
    }

    /** Pil tasarrufu; [batterySaverCharging] değilse şarja takılınca durur. */
    val batterySaver: Flow<BatterySaver> = read(BATTERY_SAVER, BatterySaver::of)

    suspend fun setBatterySaver(value: BatterySaver) {
        store.edit { it[BATTERY_SAVER] = value.name }
    }

    val batterySaverCharging: Flow<Boolean> = read(BATTERY_SAVER_ALL) { it == true }

    suspend fun setBatterySaverCharging(value: Boolean) {
        store.edit { it[BATTERY_SAVER_ALL] = value }
    }

    /** Veri tasarrufu; [dataSaverEverywhere] değilse yalnız mobil veride. */
    val dataSaver: Flow<DataSaver> = read(DATA_SAVER, DataSaver::of)

    suspend fun setDataSaver(value: DataSaver) {
        store.edit { it[DATA_SAVER] = value.name }
    }

    val dataSaverEverywhere: Flow<Boolean> = read(DATA_SAVER_ALL) { it == true }

    suspend fun setDataSaverEverywhere(value: Boolean) {
        store.edit { it[DATA_SAVER_ALL] = value }
    }

    /** Şarkıları tanıma yöntemi değişince [again] bir kez çalışır: eski yöntemin tanıyamadıkları yeniden sorulur. */
    suspend fun onNewIdentity(again: suspend () -> Unit) {
        if (store.data.first()[IDENTITY] == IDENTITY_VERSION) return
        again()
        store.edit { it[IDENTITY] = IDENTITY_VERSION }
    }

    /** Yabancı sözlerin altında Türkçesi görünsün mü? */
    val translateLyrics: Flow<Boolean> = read(TRANSLATE) { it == true }

    suspend fun setTranslateLyrics(value: Boolean) {
        store.edit { it[TRANSLATE] = value }
    }

    /** Söz zemininin vuruşa ne kadar uyacağı, yüzde; 0 kapalı. */
    val beatPercent: Flow<Int> = read(BEAT) { it ?: 25 }

    suspend fun setBeatPercent(value: Int) {
        store.edit { it[BEAT] = value.coerceIn(0, 100) }
    }

    /** Sözler neyle çevrilsin? DeepL seçiliyken anahtar yoksa telefonda çevrilir. */
    val translationModel: Flow<TranslationModel> = read(TRANSLATION_MODEL) { name -> TranslationModel.entries.find { it.name == name } ?: TranslationModel.QUALITY }

    suspend fun setTranslationModel(value: TranslationModel) {
        store.edit { it[TRANSLATION_MODEL] = value.name }
    }

    /** Büyük yazılan söz çevirisi mi olsun? Değilse özgün söz büyük, çeviri altında. */
    val translationFirst: Flow<Boolean> = read(TRANSLATION_FIRST) { it == true }

    suspend fun setTranslationFirst(value: Boolean) {
        store.edit { it[TRANSLATION_FIRST] = value }
    }

    /** Yeniden eskiye son aramalar; yalnız telefonda durur. */
    val recentFinds: Flow<List<RecentFind>> = read(RECENT_SEARCHES, RecentFind::read)

    /** [query] bulunduğu arama; yazısı ayrıca durmasın. */
    suspend fun addRecentFind(find: RecentFind, query: String? = null) {
        store.edit { saved -> saved[RECENT_SEARCHES] = RecentFind.add(RecentFind.read(saved[RECENT_SEARCHES]), find, query).joinToString("\n") { it.toLine() } }
    }

    suspend fun clearRecentFinds() {
        store.edit { it.remove(RECENT_SEARCHES) }
    }

    val downloadQuality: Flow<DownloadQuality> = read(DOWNLOAD_QUALITY) { name -> DownloadQuality.entries.find { it.name == name } ?: DownloadQuality.COMPATIBLE }

    suspend fun setDownloadQuality(quality: DownloadQuality) {
        store.edit { it[DOWNLOAD_QUALITY] = quality.name }
    }

    val downloadWifiOnly: Flow<Boolean> = read(DOWNLOAD_WIFI) { it == true }

    suspend fun setDownloadWifiOnly(value: Boolean) {
        store.edit { it[DOWNLOAD_WIFI] = value }
    }

    val downloadsPaused: Flow<Boolean> = read(DOWNLOADS_PAUSED) { it == true }

    suspend fun setDownloadsPaused(value: Boolean) {
        store.edit { it[DOWNLOADS_PAUSED] = value }
    }

    /** "Yalnız indirme hakkın olan…" bir kez gösterilir. */
    val downloadNoticeSeen: Flow<Boolean> = read(DOWNLOAD_NOTICE) { it == true }

    suspend fun setDownloadNoticeSeen() {
        store.edit { it[DOWNLOAD_NOTICE] = true }
    }

    val motorUpdatedAt: Flow<Long?> = read(MOTOR_UPDATED) { it }

    suspend fun setMotorUpdatedAt(time: Long) {
        store.edit { it[MOTOR_UPDATED] = time }
    }

    /** YouTube sınır koyduysa bu ana dek indirme tek tek. */
    val slowUntil: Flow<Long> = read(SLOW_UNTIL) { it ?: 0 }
    suspend fun setSlowUntil(at: Long) {
        store.edit { it[SLOW_UNTIL] = at }
    }

    /** Hızlı mod: arka arkaya hata sayısı ve o gün Uyumlu ile başlanacaksa günü. */
    val fastFailures: Flow<Int> = read(FAST_FAILURES) { it ?: 0 }
    val compatDay: Flow<String?> = read(COMPAT_DAY) { it }

    suspend fun setFastState(failures: Int, compatDay: String?) {
        store.edit {
            it[FAST_FAILURES] = failures
            if (compatDay == null) it.remove(COMPAT_DAY) else it[COMPAT_DAY] = compatDay
        }
    }

    /** Sözleri internetten bulma; kapalıyken yalnız kayıtlı ve dosyaya gömülü sözler. */
    /** Oynatıcıda söylenen satır görünsün mü? */
    val lyricLine: Flow<Boolean> = read(LYRIC_LINE) { it != false }

    suspend fun setLyricLine(value: Boolean) {
        store.edit { it[LYRIC_LINE] = value }
    }

    val findLyrics: Flow<Boolean> = read(FIND_LYRICS) { it != false }

    suspend fun setFindLyrics(value: Boolean) {
        store.edit { it[FIND_LYRICS] = value }
    }

    /** Bulunan sözleri şarkının yanına .lrc olarak yazma. */
    val lyricsFiles: Flow<Boolean> = read(LYRICS_FILES) { it != false }
    suspend fun setLyricsFiles(value: Boolean) {
        store.edit { it[LYRICS_FILES] = value }
    }

    /** Kullanıcının indirme kaynakları; parolaları burada değil, şifreli depodadır. */
    /** Aramada Audius'taki doğrulanmış sanatçılar da çıksın mı. */
    val audius: Flow<Boolean> = read(AUDIUS) { it != false }
    suspend fun setAudius(value: Boolean) { store.edit { it[AUDIUS] = value } }

    val ownSources: Flow<List<OwnSource>> = read(OWN_SOURCES, OwnSource::restore)
    suspend fun setOwnSources(sources: List<OwnSource>) {
        store.edit { it[OWN_SOURCES] = OwnSource.save(sources) }
    }

    /** Şarkılar vuruşu vuruşuna karışarak geçsin mi? */
    val mixMode: Flow<MixMode> = read(MIX) { name -> MixMode.entries.find { it.name == name } ?: MixMode.ALWAYS }
    suspend fun setMixMode(value: MixMode) {
        store.edit { it[MIX] = value.name }
    }

    /** Bütün şarkılar aynı yükseklikte çalsın mı? */
    val levelTarget: Flow<LevelTarget> = read(LEVEL) { name -> LevelTarget.entries.find { it.name == name } ?: LevelTarget.NORMAL }
    suspend fun setLevelTarget(value: LevelTarget) {
        store.edit { it[LEVEL] = value.name }
    }

    /** Sıkıştırmanın kestiği tizler tamamlansın mı? */
    val treble: Flow<Boolean> = read(TREBLE) { it != false }
    suspend fun setTreble(value: Boolean) {
        store.edit { it[TREBLE] = value }
    }

    /** DJ: sesli konuşsun mu, ne kadar yeni şey çalsın, dinlenen şarkı kaç gün dinlensin. */
    override val djVoice: Flow<Boolean> = read(DJ_VOICE) { it != false }
    override val djTaste: Flow<DjTaste> = read(DJ_TASTE) { name -> DjTaste.entries.find { it.name == name } ?: DjTaste.BALANCED }
    override val djRest: Flow<Int> = read(DJ_REST) { (it ?: 3).coerceIn(1, 30) }
    override val djMemory: Flow<DjMemory> = read(DJ_MEMORY, DjMemory::restore)
    override val djBlend: Flow<DjBlend> = read(DJ_BLEND, DjBlend::restore)
    override suspend fun setDjBlend(blend: DjBlend) {
        store.edit { it[DJ_BLEND] = blend.save() }
    }
    override val djSeen: Flow<Long> = read(DJ_SEEN) { it ?: 0L }
    override suspend fun setDjSeen(at: Long) {
        store.edit { it[DJ_SEEN] = at }
    }

    /** Kapağa çift dokununca kaç saniye atlanır. */
    val seekStep: Flow<Int> = read(SEEK_STEP) { step -> step?.takeIf { it in SEEK_STEPS } ?: 10 }
    suspend fun setSeekStep(seconds: Int) { store.edit { it[SEEK_STEP] = seconds } }

    val snow: Flow<SnowMode> = read(SNOW) { name -> SnowMode.entries.find { it.name == name } ?: SnowMode.WINTER }
    val winter: Flow<WinterLook> = read(WINTER, WinterLook::restore)
    suspend fun setWinter(look: WinterLook) { store.edit { it[WINTER] = look.save() } }
    override val djFestive: Flow<Boolean> = combine(snow, winter) { mode, look -> mode.festive(java.time.LocalDate.now()) && look.has(WinterItem.WORDS) }

    /** Görsel efektlerin ağırlığı. */
    val effects: Flow<EffectsMode> = read(EFFECTS) { name -> EffectsMode.entries.find { it.name == name } ?: EffectsMode.AUTO }
    suspend fun setEffects(mode: EffectsMode) { store.edit { it[EFFECTS] = mode.name } }

    /** Açılmış son hediye ([com.eren.muzik.data.DailyGift.note]). */
    val gift: Flow<String?> = read(GIFT) { it }
    suspend fun setGift(note: String) { store.edit { it[GIFT] = note } }

    /** Gece yarısı gösterisi en son hangi yıl için açıldı. */
    val newYearSeen: Flow<Int> = read(NEW_YEAR_SEEN) { it ?: 0 }
    suspend fun setNewYearSeen(year: Int) { store.edit { it[NEW_YEAR_SEEN] = year } }
    suspend fun setSnow(mode: SnowMode) {
        store.edit { it[SNOW] = mode.name }
    }

    /** DJ'in sesi, yüzde; müziğinkinden ayrı. */
    val djVolume: Flow<Int> = read(DJ_VOLUME) { (it ?: 100).coerceIn(5, 100) }
    suspend fun setDjVolume(percent: Int) {
        store.edit { it[DJ_VOLUME] = percent.coerceIn(5, 100) }
    }

    /** DJ çalarken şarkının ansiklopedideki hikâyesine bakılsın mı? */
    val story: Flow<Boolean> = read(STORY) { it != false }
    suspend fun setStory(value: Boolean) { store.edit { it[STORY] = value } }

    /** DJ usta gibi çalsın mı: şarkıyı son nakaratından sonra bırakır, geçişi enerjiye göre seçer. Kapalıysa şarkılar sonuna dek çalar. */
    val djPro: Flow<Boolean> = read(DJ_PRO) { it != false }
    /** Geçişlerin nasıl olacağı: nakaratta çıkma, giriş yeri, uzunluk, efektler. */
    val djMixing: Flow<DjMixing> = read(DJ_MIXING, DjMixing::of)
    suspend fun setDjMixing(value: DjMixing) { store.edit { it[DJ_MIXING] = value.toText() } }
    suspend fun setDjPro(value: Boolean) { store.edit { it[DJ_PRO] = value } }

    /** Çok iyi uyan iki şarkı uzun süre bir arada çalsın mı? */
    val mash: Flow<Boolean> = read(MASH) { it != false }
    suspend fun setMash(value: Boolean) { store.edit { it[MASH] = value } }

    suspend fun setDjVoice(value: Boolean) {
        store.edit { it[DJ_VOICE] = value }
    }

    suspend fun setDjTaste(value: DjTaste) {
        store.edit { it[DJ_TASTE] = value.name }
    }

    suspend fun setDjRest(days: Int) {
        store.edit { it[DJ_REST] = days }
    }

    override suspend fun setDjMemory(memory: DjMemory) {
        store.edit { it[DJ_MEMORY] = memory.save() }
    }

    override val djGuess: Flow<DjGuess> = read(DJ_GUESS, DjGuess::restore)
    override suspend fun setDjGuess(guess: DjGuess) { store.edit { it[DJ_GUESS] = guess.save() } }

    /** Yapılmış son mixler, yenisi başta. */
    val pastMixes: Flow<List<PastMix>> = read(PAST_MIXES) { PastMixes.parse(it.orEmpty()) }
    suspend fun addPastMix(mix: PastMix) {
        store.edit { it[PAST_MIXES] = PastMixes.add(it[PAST_MIXES].orEmpty(), mix) }
    }

    /** Yeni sürümü kendisi bulup indirir. */
    val autoUpdate: Flow<Boolean> = read(AUTO_UPDATE) { it != false }
    suspend fun setAutoUpdate(value: Boolean) {
        store.edit { it[AUTO_UPDATE] = value }
    }

    val updateCheckedAt: Flow<Long> = read(UPDATE_CHECKED) { it ?: 0 }
    suspend fun setUpdateCheckedAt(at: Long) {
        store.edit { it[UPDATE_CHECKED] = at }
    }

    /** Mini oynatıcıyı sağa sola kaydırınca şarkı değişir. */
    /** Liste sayfasını tepedeyken aşağı çekince arama gelsin mi. */
    val pullSearch: Flow<Boolean> = read(PULL_SEARCH) { it != false }
    suspend fun setPullSearch(value: Boolean) { store.edit { it[PULL_SEARCH] = value } }

    val swipeMini: Flow<Boolean> = read(SWIPE_MINI) { it != false }
    suspend fun setSwipeMini(value: Boolean) {
        store.edit { it[SWIPE_MINI] = value }
    }

    /** Çalan sesin efekti. */
    val scene: Flow<SceneTuning> = read(SCENE, SceneTuning::restore)
    suspend fun setScene(value: SceneTuning) { store.edit { it[SCENE] = value.save() } }

    val room: Flow<RoomTuning> = read(ROOM, RoomTuning::restore)
    suspend fun setRoom(value: RoomTuning) {
        store.edit {
            it[ROOM] = value.save()
            val shelf = RoomShelf.restore(it[ROOM_SHELF])
            val kept = shelf.keep(value)
            if (kept != shelf) it[ROOM_SHELF] = kept.save()
        }
    }

    /** Ses efektlerinin yanındaki odalar. */
    val roomShelf: Flow<RoomShelf> = read(ROOM_SHELF, RoomShelf::restore)
    suspend fun toggleShelf(room: RoomTuning) { store.edit { it[ROOM_SHELF] = RoomShelf.restore(it[ROOM_SHELF]).toggle(room).save() } }

    /** Her kulaklığın kendi sesi olsun mu? */
    val deviceSounds: Flow<Boolean> = read(DEVICE_SOUNDS) { it != false }
    suspend fun setDeviceSounds(on: Boolean) { store.edit { it[DEVICE_SOUNDS] = on } }

    val deviceBook: Flow<DeviceBook> = read(DEVICE_BOOK, DeviceBook::restore)
    suspend fun forgetDevice(key: String) { store.edit { it[DEVICE_BOOK] = DeviceBook.restore(it[DEVICE_BOOK]).forget(key).save() } }

    /** Kulak testi sonucunu siler; [key] null ise bütün aygıtlarınkini. Şu ankinin sonucu ayrı da durur, o da gider. */
    suspend fun clearHearing(key: String?) {
        store.edit {
            val book = DeviceBook.restore(it[DEVICE_BOOK])
            it[DEVICE_BOOK] = book.clearHearing(key).save()
            if (key == null || key == book.current) it.remove(HEARING)
        }
    }

    /** Ses başka aygıta geçti: eskisinin ayarları saklanır, yenisininki gelir; ikisi tek yazmada. */
    suspend fun moveDevice(device: SoundDevice, now: Long) {
        store.edit {
            val (book, next) = DeviceBook.restore(it[DEVICE_BOOK]).move(device, SoundTuning.restore(it[SOUND]), HearingProfile.restore(it[HEARING]), now)
            it[DEVICE_BOOK] = book.save()
            it[SOUND] = next.sound.save()
            if (next.hearing.tested) it[HEARING] = next.hearing.save() else it.remove(HEARING)
        }
    }

    val wall: Flow<WallTuning> = read(WALL, WallTuning::restore)
    suspend fun setWall(value: WallTuning) { store.edit { it[WALL] = value.save() } }

    /** Kulak testinin sonucu; yedeğe girmez. */
    val hearing: Flow<HearingProfile> = read(HEARING, HearingProfile::restore)
    suspend fun setHearing(value: HearingProfile) { store.edit { if (value.tested) it[HEARING] = value.save() else it.remove(HEARING) } }

    /** Kümelerin dizilişi; her satır "anahtar=diziliş". */
    val listOrders: Flow<Map<String, ListOrder>> = read(LIST_ORDERS) { text ->
        text.orEmpty().lines().mapNotNull { line -> ListOrder.restore(line.substringAfterLast('='))?.let { line.substringBeforeLast('=') to it } }.toMap()
    }
    suspend fun setListOrder(key: String, order: ListOrder) {
        store.edit { all ->
            val kept = all[LIST_ORDERS].orEmpty().lines().filter { it.isNotBlank() && it.substringBeforeLast('=') != key }
            all[LIST_ORDERS] = (kept + "$key=${order.save()}").joinToString("\n")
        }
    }

    /** Kitaplıktaki çalma listelerinin dizilişi ve elle dizilen kimlikler. */
    val shelfSort: Flow<ShelfSort> = read(SHELF_SORT) { name -> ShelfSort.entries.find { it.name == name } ?: ShelfSort.RECENT }
    suspend fun setShelfSort(sort: ShelfSort) { store.edit { it[SHELF_SORT] = sort.name } }
    /** Bütün şarkıların elle dizilmiş sırası; dizilmediyse boş. */
    val songOwn: Flow<List<Long>> = read(SONG_OWN) { it?.split(',')?.mapNotNull(String::toLongOrNull).orEmpty() }

    suspend fun setSongOwn(ids: List<Long>) {
        store.edit { it[SONG_OWN] = ids.joinToString(",") }
    }

    val shelfOwn: Flow<List<String>> = read(SHELF_OWN) { it?.split(',').orEmpty() }
    suspend fun setShelfOwn(ids: List<String>) { store.edit { it[SHELF_OWN] = ids.joinToString(",") } }

    /** Oynatıcıyı çekerek açıp kapatma. */
    val pullPlayer: Flow<Boolean> = read(PULL_PLAYER) { it != false }
    suspend fun setPullPlayer(value: Boolean) { store.edit { it[PULL_PLAYER] = value } }

    /** Yakındaki arkadaşı bulma ve ona görünme. */
    val nearFriends: Flow<Boolean> = read(NEAR_FRIENDS) { it != false }
    suspend fun setNearFriends(value: Boolean) { store.edit { it[NEAR_FRIENDS] = value } }

    /** Ev ağındaki bilgisayar bu telefonu bulabilsin mi. */
    val pcLink: Flow<Boolean> = read(PC_LINK) { it != false }
    suspend fun setPcLink(value: Boolean) { store.edit { it[PC_LINK] = value } }

    /** Bu telefonun bilgisayara söylediği kimlik: rastgele, bir kez üretilir. */
    suspend fun linkId(): String = store.edit { if (it[LINK_ID] == null) it[LINK_ID] = java.util.UUID.randomUUID().toString() }[LINK_ID]!!

    /** Yanına gelen telefonu NFC ile bulma. */
    val nearShare: Flow<Boolean> = read(NEAR_SHARE) { it != false }
    suspend fun setNearShare(value: Boolean) {
        store.edit { it[NEAR_SHARE] = value }
    }

    /** Yedek için; telefona özgü sayaçlar girmez. Gizli anahtarlar zaten burada durmaz. */
    suspend fun export(): Map<String, Any> = store.data.first().asMap().entries.filter { it.key.name in PORTABLE.keys }
        .associate { (key, value) -> key.name to if (value is Int) value.toLong() else value }

    /** Tanınmayan ya da türü tutmayan ayar atlanır. */
    suspend fun import(values: Map<String, Any>) {
        store.edit { all ->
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
        store.edit { it[SOUND] = tuning.save() }
    }

    private fun <T, R> read(key: Preferences.Key<T>, convert: (T?) -> R): Flow<R> = store.data.map { convert(it[key]) }

    private companion object {
        val IDENTITY = intPreferencesKey("identity_version")
        // 2: 700 pikselden küçük kapaklar da yenilenir.
        const val IDENTITY_VERSION = 2
        val SONG_SORT = stringPreferencesKey("song_sort")
        val WIFI_QUALITY = stringPreferencesKey("wifi_quality")
        val MOBILE_QUALITY = stringPreferencesKey("mobile_quality")
        val SHUFFLE_MODE = stringPreferencesKey("shuffle_mode")
        val SWIPE_ROWS = booleanPreferencesKey("swipe_rows")
        val COVER_TOUCH = booleanPreferencesKey("cover_touch")
        val MAP_TOUCH = booleanPreferencesKey("map_touch")
        val BASS = stringPreferencesKey("bass")
        val PLUG_RESUMES = booleanPreferencesKey("plug_resumes")
        val TOTAL_TIME = booleanPreferencesKey("total_time")
        val BATTERY_SAVER = stringPreferencesKey("battery_saver")
        val BATTERY_SAVER_ALL = booleanPreferencesKey("battery_saver_all")
        val DATA_SAVER = stringPreferencesKey("data_saver")
        val DATA_SAVER_ALL = booleanPreferencesKey("data_saver_all")
        val DECK_TOUCH = booleanPreferencesKey("deck_touch")
        val SLEEP_MELTS = booleanPreferencesKey("sleep_melts")
        val LIBRARY_GRID = booleanPreferencesKey("library_grid")
        val LIBRARY_BY_NAME = booleanPreferencesKey("library_by_name")
        val TRANSLATION_METHOD = intPreferencesKey("translation_method")

        /** 2: satır satır dil tanıma. */
        const val TRANSLATION_VERSION = 2
        val COMPLETE_TAGS = booleanPreferencesKey("complete_tags")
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
        val PHONE_LOOK = stringPreferencesKey("phone_look")
        val LARGE_LOOK = stringPreferencesKey("large_look")
        val COMPAT_DAY = stringPreferencesKey("compat_day")
        val FIND_LYRICS = booleanPreferencesKey("find_lyrics")
        val LYRIC_LINE = booleanPreferencesKey("lyric_line")
        val SOUND = stringPreferencesKey("sound")

        /** Yedeklenen ayarlar ve türleri. */
        val PORTABLE = mapOf(
            "song_sort" to String::class, "wifi_quality" to String::class, "mobile_quality" to String::class, "shuffle_mode" to String::class, "swipe_rows" to Boolean::class, "cover_touch" to Boolean::class, "map_touch" to Boolean::class, "bass" to String::class, "sleep_melts" to Boolean::class, "deck_touch" to Boolean::class, "plug_resumes" to Boolean::class, "total_time" to Boolean::class, "battery_saver" to String::class, "battery_saver_all" to Boolean::class, "data_saver" to String::class, "data_saver_all" to Boolean::class,
            "library_grid" to Boolean::class, "library_by_name" to Boolean::class, "complete_tags" to Boolean::class,
            "beat_percent_2" to Int::class, "translation_first" to Boolean::class, "translate_lyrics" to Boolean::class, "download_quality" to String::class, "download_wifi_only" to Boolean::class,
            "translation_model" to String::class, "large_look" to String::class, "find_lyrics" to Boolean::class, "lyric_line" to Boolean::class, "auto_update" to Boolean::class, "near_share" to Boolean::class,
            "audius" to Boolean::class, "theme" to String::class, "cover_tint" to Boolean::class, "mash" to Boolean::class, "dj_pro" to Boolean::class, "dj_mixing" to String::class, "story" to Boolean::class, "dj_guess" to String::class, "phone_look" to String::class, "swipe_mini" to Boolean::class, "pull_search" to Boolean::class, "pull_player" to Boolean::class, "scene" to String::class, "room" to String::class, "wall" to String::class, "device_sounds" to Boolean::class, "shelf_sort" to String::class, "lyrics_files" to Boolean::class, "mix" to String::class, "level" to String::class, "treble" to Boolean::class, "dj_voice" to Boolean::class, "dj_taste" to String::class, "dj_rest" to Int::class, "dj_volume" to Int::class, "snow" to String::class, "seek_step" to Int::class, "winter" to String::class, "effects" to String::class, "dj_memory" to String::class, "sound" to String::class,
        )
        val LYRICS_FILES = booleanPreferencesKey("lyrics_files")
        val AUDIUS = booleanPreferencesKey("audius")
        val OWN_SOURCES = stringPreferencesKey("own_sources")
        val MIX = stringPreferencesKey("mix")
        val LEVEL = stringPreferencesKey("level")
        val TREBLE = booleanPreferencesKey("treble")
        val DJ_VOICE = booleanPreferencesKey("dj_voice")
        val STORY = booleanPreferencesKey("story")
        val COVER_TINT = booleanPreferencesKey("cover_tint")
        val THEME = stringPreferencesKey("theme")
        val DJ_MIXING = stringPreferencesKey("dj_mixing")
        val DJ_PRO = booleanPreferencesKey("dj_pro")
        val MASH = booleanPreferencesKey("mash")
        val SNOW = stringPreferencesKey("snow")
        val SEEK_STEP = intPreferencesKey("seek_step")
        val WINTER = stringPreferencesKey("winter")
        val GIFT = stringPreferencesKey("gift")
        val EFFECTS = stringPreferencesKey("effects")
        val NEW_YEAR_SEEN = intPreferencesKey("new_year_seen")
        val DJ_VOLUME = intPreferencesKey("dj_volume")
        val DJ_SEEN = longPreferencesKey("dj_seen")
        val DJ_TASTE = stringPreferencesKey("dj_taste")
        val DJ_BLEND = stringPreferencesKey("dj_blend")
        val DJ_REST = intPreferencesKey("dj_rest")
        val PAST_MIXES = stringPreferencesKey("past_mixes")
        val DJ_GUESS = stringPreferencesKey("dj_guess")
        val DJ_MEMORY = stringPreferencesKey("dj_memory")
        val AUTO_UPDATE = booleanPreferencesKey("auto_update")
        val UPDATE_CHECKED = longPreferencesKey("update_checked_at")
        val PULL_SEARCH = booleanPreferencesKey("pull_search")
        val SWIPE_MINI = booleanPreferencesKey("swipe_mini")
        val NEAR_FRIENDS = booleanPreferencesKey("near_friends")
        val PC_LINK = booleanPreferencesKey("pc_link")
        val LINK_ID = stringPreferencesKey("link_id")
        val PULL_PLAYER = booleanPreferencesKey("pull_player")
        val SCENE = stringPreferencesKey("scene")
        val ROOM = stringPreferencesKey("room")
        val ROOM_SHELF = stringPreferencesKey("room_shelf")
        val DEVICE_SOUNDS = booleanPreferencesKey("device_sounds")
        val DEVICE_BOOK = stringPreferencesKey("device_book")
        val WALL = stringPreferencesKey("wall")
        val HEARING = stringPreferencesKey("hearing")
        val LIST_ORDERS = stringPreferencesKey("list_orders")
        val SHELF_SORT = stringPreferencesKey("shelf_sort")
        val SHELF_OWN = stringPreferencesKey("shelf_own")
        val SONG_OWN = stringPreferencesKey("song_own")
        val NEAR_SHARE = booleanPreferencesKey("near_share")
        val WELCOMED = booleanPreferencesKey("welcomed")
        val NEWS_SEEN = intPreferencesKey("news_seen")
    }
}
