# Müzik on Windows: feature inventory (from the code, version 0.49.1)

## MUST BE VISIBLE
Every concept needs an obvious home for each line. Quoted words are the real Turkish on-screen names; use them.

**Main window**
1. Navigation: "Ana", "Ara", "Kitaplık", "Ayarlar"; "İndirilenler" (on the phone a fixed tile inside Kitaplık) with visible progress while downloading.
2. Library: "Şarkılar", "Albümler", "Sanatçılar", "Listeler", "Klasörler", "Beğendiklerim", "Kendini güncelleyen listeler"; sort incl. "Özel sıra"; find in library; multi-select.
3. Home: "Sana özel" (first card "DJ", then personal mixes), "Senin için seçtiklerimiz", "Müzik haritası", "Haftanın keşfi", "Mix yap", weekly "Bu hafta dinledin".
4. One search box: own library first ("Kitaplığında"), then online; online songs play without download and have a download button per row. Accepts a pasted link.
5. Quick actions (phone's "+"): "Hepsini karıştır", "Mix yap", "Müzik haritası", "Listeni getir", "Birlikte dinle", "Yaklaştırıp paylaş". Plus "Yeni liste".
6. Playlist page: "Çal", "Karışık çal", "Mix" on/off, "Uyumlu sırala", a transition link between two rows ("Geçiş"), "Kapak seç" / "Kapağını tasarla".
**Now playing (and the always-visible player bar)**
7. Play/pause, previous, next, seek, shuffle (5 kinds), repeat (3 states), volume, "Beğen", elapsed and remaining time, real format label.
8. "Sözler" (synced, click a line to seek) + "Türkçeye çevir" + "Söz seçenekleri"; "Sıra" with drag, songs left and end time, "Bu sırayı liste yap".
9. "Ses çıkışı", "Uyku zamanlayıcı", "DJ", "Ses ve hız" (line 12), "Ses efekti", and a quiet "Karıştırılıyor" state while two songs blend. "Plak" may sit in the overflow menu.
10. Compact player as its own small window.
**Right-click on a song** (and on a selection)
11. "Sıraya ekle", "Bu şarkıdan mix yap", "Listeye ekle", "Listeden çıkar", "Cover’larını bul", "İndir" (online only), "Sanatçıya git", "Albüme git", "Birden çok seç", "Bir daha kendiliğinden çalma", "Bilgileri düzenle" (title, artist, album only), "Şarkı bilgileri", "Adını kopyala", save cover, delete (always asks).
**Sound page ("Ses ve hız")**
12. "Ekolayzır", "Ses efekti" (max two), "Oda taklidi" (plan you drag yourself in), "Kulak testi", "DJ geçişi", "Eşit ses", "Ses zenginleştirme", "Çalma hızı" (no pitch control exists), "Her kulaklığın kendi sesi". While a room is on, say that DJ transitions wait.
**Settings and tray**
13. Searchable settings: Görünüm, Kış ve yılbaşı, Pil ve performans, Oynatıcı, Şarkı sözleri, Çevrimiçi ve indirme, Kitaplık ve yedek (music folders, "Yedek al"), sharing, Güncelleme, Diğer; plus "Profil" with friends.
14. Tray menu: song name, play/pause, previous, next, DJ, compact player, sleep timer, quit. Taskbar: 3 preview buttons, download progress.

## Corrections to the first design brief (checked in code)
- "Tag and cover editing" is smaller than it sounds. "Bilgileri düzenle" changes title, artist and album **inside the app only** ("dosyaya dokunulmaz"). A single song's cover cannot be picked by hand; missing or small covers are replaced from Deezer. Hand-made covers exist only for playlists.
- The earlier Windows app (0.31 to 0.34, removed 27.12.2026) was **not** a stretched phone. It had: a left icon rail, a three-column library, a "cinema" home, an album cover-flow, a lyrics wall, a DJ desk with a crossfader, a command search box, a map and a phone-height side window. The docs record only that the owner asked to remove it, not why. Do not redraw that set as if new.
- "Plak" is a real tool (scratch, loop, filter by hand), not decoration. The ban on spinning records is about ornament: draw it with the song's waveform as the hero and the disc as a working control.
- Phone texts say "telefon" or "dokun" in many places. On Windows write "bilgisayar" and "tıkla"; e.g. "Telefondan sil" becomes "Bilgisayardan sil".

## Inventory
Status: **SAME** = same function, only drawn for the desktop. **BETTER** = the desktop really adds something. **CHANGED** = same purpose, different mechanism. **NOT POSSIBLE** = drop, or take the equivalent named.
Code: **P** = no direct Android import today. **P+R** = pure except Room, DataStore or string-resource annotations (these have desktop versions). **A** = Android-bound, the API to replace is named. Sentences about Windows are proposals; nothing is built.
Counts: 119 features. SAME 60, BETTER 25, CHANGED 25, NOT POSSIBLE 9.

### Library
| Feature | Phone | Windows | How it appears | Code |
|---|---|---|---|---|
| Songs, albums, artists, playlists, folders ("Şarkılar", "Albümler", "Sanatçılar", "Listeler", "Klasörler") | Kitaplık | BETTER | Dense table with sortable columns (Ad, Sanatçı, Albüm, Süre), 20+ rows, sub-lists beside it. | P+R, `data/` |
| Finding the music on disk, "Yeniden tara" | Kitaplık, automatic | CHANGED | The user picks one or more music folders; changes on disk appear by themselves. | A: MediaStore, MediaMetadataRetriever; `LibraryScanner` is P |
| Fixed tiles "Beğendiklerim", "İndirilenler", "Bütün şarkılar", "Son eklenenler" | Top of Kitaplık | SAME | Permanent entries in the library navigation. | P+R |
| Smart lists "Kendini güncelleyen listeler": most played, last 30 days, never played, liked but forgotten, lossless | Kitaplık, below | SAME | Own group in the list navigation. | P+R, `SmartList` |
| Playlists: create, rename, delete, copy, "Şarkı adlarını paylaş" | List page menu | BETTER | Drag songs from any table onto a list; "Kopyasını oluştur" in right-click; sharing names copies text. | P+R |
| Sorting incl. "Özel sıra", reverse, also for shelves | List and library menus | BETTER | Click a column header; own order by dragging rows, with a move-to-top command as the non-drag way. | P |
| Find in library, "Listede ara", "Çalan şarkıya git" | Kitaplık, list menu | SAME | Filter field above the table; a key jumps to the playing row. | P+R (FTS4 search) |
| Multi-select: play later, add to list | Long press, "Birden çok seç" | BETTER | Ctrl/Shift click, Ctrl+A, one right-click menu for all. | P |
| Row swipe: right queues, left likes | Every song row | CHANGED | Hover shows like and queue buttons on the row; swipe itself is dropped. | A: Compose gestures; actions are P |
| Artist page: photo, "Hakkında", "Diskografi", "Popüler", follow ("Takiptesin") | Artist screen | BETTER | Biography, own songs and discography side by side. | P, `artist/`, `catalog/` |
| "Bir daha kendiliğinden çalma" | Song menu | SAME | Right-click item; the row carries a quiet mark. | P+R |
| Letter bar for fast scrolling | Song list edge | CHANGED | Type a letter to jump in the focused table. | A: touch strip; drop it |
| "Telefondan sil" | Song menu, always asks | CHANGED | "Bilgisayardan sil" asks, then moves the file to the Recycle Bin. | A: MediaStore delete request |
### Playback
| Feature | Phone | Windows | How it appears | Code |
|---|---|---|---|---|
| Play, pause, previous, next, seek | Mini and full player | SAME | Fixed player bar, Space and Ctrl+arrows. | A: Media3 ExoPlayer and session |
| Shuffle kinds: Akıllı, Tam rastgele, Keşfet, Sevdiklerin, Yeniler | Queue sheet | SAME | Shuffle button with a small menu for the kind. | P, `QueueEngine`, `ShuffleMode` |
| Repeat: off, list, one | Player | SAME | One button, three states. | P |
| Gapless playback, resume where it stopped | Automatic | SAME | App reopens on the last song and second, paused. | A: Media3; position store is P+R |
| Format label and "Dosya bilgileri" | Pill in the player | SAME | Label in the bar; click opens bit rate, sample rate, depth, size, folder. | P, `AudioQuality` |
| "Ses çıkışı" with device name | Pill in the player | BETTER | The app's own device list; the phone could only open the system dialog. | A: MediaRouter2, AudioManager |
| Headphone battery | Output card | CHANGED | Shown only if Windows reports it; otherwise the line is absent. Do not make it prominent. | A: BluetoothDevice (reflection) |
| Volume | Output card, phone keys | BETTER | Own volume slider in the bar, wheel over it, Ctrl+Up/Down. | A: AudioManager |
| Jump 5, 10, 15 or 30 s ("İleri ve geri atlama") | Double tap on cover | CHANGED | Left/Right keys jump by the chosen step. | P setting; gesture dropped |
| Remaining or total time | Tap on the time | SAME | Click the time. | P |
| "Uyku zamanlayıcı": minutes, own time, end of song, after 2/3/5/10 songs, stop time, "Uykuya dalar gibi erisin" | Moon button | SAME | Flyout from the bar, also in the tray menu. | P, `SleepTimer`, `SleepMelt` |
| "Kulaklık takılınca sürsün" (pause on unplug, resume within 5 min) | Settings, Oynatıcı | SAME | Reacts when the output device disappears and returns. | P, `Unplugged`; A: device callback |
| Lock screen, notification and headset buttons | System | CHANGED | Windows media overlay and lock screen card with cover, media keys, taskbar buttons. | A: MediaSession |
| Reason shown when a song cannot play, then skip | Notice | SAME | Quiet notice above the bar. | P, `PlaybackProblem` |
| Mini player swipe and pull gestures | Bottom bar | CHANGED | Buttons and keys; the gestures are dropped. | A: gestures |
### Queue
| Feature | Phone | Windows | How it appears | Code |
|---|---|---|---|---|
| "Sıra": now, "Sıraya eklediklerin", rest of the list | Bottom sheet | BETTER | Can stay open as a side column and accept dropped songs. | P, `QueueEngine`, `PlaybackQueue` |
| Drag to reorder, remove, undo ("Geri al") | Queue | SAME | Mouse drag, Delete key, undo notice. | P |
| Songs left, total time, "bitiş 23.40" | Queue head | SAME | Always visible in the queue head. | P |
| "Bu sırayı liste yap" | Queue head | SAME | Button in the queue head. | P+R |
### Lyrics
| Feature | Phone | Windows | How it appears | Code |
|---|---|---|---|---|
| Synced lyrics, word by word; background voices small | Lyrics panel | BETTER | Large lyrics beside cover and queue; click a line to play from there ("Buradan çal"). | P (`lyrics/`); drawing is Compose |
| Live line under the cover ("Oynatıcıda söz satırı") | Player | SAME | One flowing line in the bar or compact player. | Compose |
| Find lyrics on lrclib.net, other version, "Bu sözler yanlış" | "Söz seçenekleri" | SAME | Same menu as a flyout. | P, `LrcLib` |
| Timing shift, load from and save to file, .lrc next to the song | "Söz seçenekleri", settings | BETTER | Drop an .lrc file on the lyrics; file dialogs for the rest. | P; A: `LyricsFolder` (MediaStore) |
| "Türkçeye çevir", translation under each line or as the big text, fix one line | Lyrics panel | SAME | Same toggle; a right-click on a line opens "Bu satırın çevirisini düzelt". | P, `LyricsTranslation` |
| DeepL translation with own key | Settings | SAME | Same key page. | P, `DeepL`; A: key store |
| Offline translation, language packs ("Çeviri dilleri") | Settings | CHANGED | Needs a different local translator, or DeepL only. Do not promise offline translation in a design. | A: ML Kit translate and language-id |
| Search inside lyrics ("Sözlerinde geçiyor") | Search | SAME | Own group in results. | P+R |
### Sound
| Feature | Phone | Windows | How it appears | Code |
|---|---|---|---|---|
| "Ekolayzır" with 8 presets | "Ses ve hız" | BETTER | Full-width curve, wheel and arrow keys on a point. | P, `Equalizer`; A: Media3 AudioProcessor wrapper |
| "Ses efekti": 8 scenes (old MP3 player, vinyl, cassette, radio, stage, far, underwater, around you), max two | Wave icon, sound page | SAME | Tiles that switch on click; also from the player. | P, `SoundScene`; A: wrapper |
| "Oda taklidi": 9 rooms, drag yourself in the plan, amount | Sound page | BETTER | Bigger plan, exact mouse drag, arrow keys as the button way. | P, `RoomAcoustics`, `RoomSound`; A: wrapper |
| Up to three rooms beside the effects | Room page switch | SAME | Same shelf beside the effects. | P |
| "Kulak testi" for headphones, 5 to 6 minutes | Sound page | CHANGED | Space bar answers. Windows often cannot tell headphones from speakers, so the app has to ask. | P, `Hearing`; A: `TestTone` (AudioTrack) |
| "Her kulaklığın kendi sesi" | Sound page | SAME | Settings follow the Windows output device. | P, `DeviceBook`; A: AudioDeviceInfo |
| "Eşit ses": Kısık, Normal, Yüksek; "Şimdi ölç" | Sound page | BETTER | Measuring a big library is far faster on a PC. | P, `Loudness`; A: MediaCodec, WorkManager |
| "Ses zenginleştirme" (treble repair) | Sound page | SAME | One switch with the current cut-off frequency. | A: `Treble` extends a Media3 processor; the maths moves over |
| "Çalma hızı" (pitch stays, resets on close) | Sound page | SAME | One slider. | A: Media3 speed; `mix/Stretch` is P |
| "Bası hisset" (vibration on the bass) | Sound page | NOT POSSIBLE | PC speakers and mice have no phone motor. Drop it; no equivalent. | A: VibratorManager, SensorManager |
### DJ and mixing
| Feature | Phone | Windows | How it appears | Code |
|---|---|---|---|---|
| DJ: plays blocks of songs, learns from skips, "Havayı değiştir", "Bundan az çal" | Bar button on every page, DJ page | SAME | One DJ button reachable everywhere; its panel opens beside the page. | P, `dj/Dj`, `DjBrain` |
| 12 moods, up to three blended, share slider | DJ page | SAME | Mood picker with share slider. | P+R, `DjMood` |
| "Ne çalsın?" typed wish | DJ page | BETTER | Text field with a real keyboard; can also be reached from search. | P |
| DJ's spoken voice "Jessica", volume, sample | DJ settings, one download (about 178 MB) | SAME | Same voice, made on the PC. | A: AudioTrack; ONNX Runtime has a desktop build |
| System voice as a fallback | DJ settings | CHANGED | Windows' own Turkish voice if installed, otherwise only text. | A: TextToSpeech |
| DJ settings: "Ne kadar yeni?", rest days, reset | DJ page | SAME | Same controls. | P+R |
| "DJ geçişi" (off, only in DJ, always), 14 transition styles, "Karıştırılıyor" sign | Sound page, player | SAME | Same choice; the sign sits by the progress line. | P, all of `mix/`; A: `MixProcessor` (Media3) |
| Transitions wait while a room is on | Sound page note | SAME | Same note. | P rule |
| List mixer: "Mix", speed and key per row, "Uyumlu sırala" | Playlist page | BETTER | BPM and key as real columns. | P, `mix/MixOrder`, `MixChoice` |
| Transition editor "Geçiş": shift waves, style, length, listen | Between two rows | BETTER | Both waveforms wide on screen, one bar per arrow key. | P; A: `SideSpeaker` (AudioTrack) |
| "Plak": scratch, reverse, stutter, echo, brake, loop, filter | Player menu | SAME | Mouse turns it, keys hold the effects. | P, `DeckEngine`; A: AudioTrack |
### Discovery and home
| Feature | Phone | Windows | How it appears | Code |
|---|---|---|---|---|
| Greeting, "Son döndürdüklerin", "Son eklenenler", "Bir süredir çalmadın" | Ana | SAME | Rows that fit the width; no phone-sized cards. | P+R |
| "Sana özel" mixes: Günün karışımı, Sakin karışım, Haydi, kalk!, artist mixes | Ana | SAME | Shelf with DJ as the first item. | P+R, `Mix`, `Mood` |
| Library mixes (decade, never played, short, long...) | Ana | SAME | Second shelf. | P+R |
| "Senin için seçtiklerimiz", daily, with reason | Ana | SAME | List with "X dinlediğin için" next to each song. | P, `Suggester` |
| "Haftanın keşfi", "Yeni çıkanlar karışımı", new releases, followed artists | Ana | SAME | Shelves; hidden when offline and never loaded. | P, `FreshShelves` |
| "Mix yap": endless mix from song, genre or words; "Son mixlerin" | Ana, song menu | SAME | Field plus genre choices; right-click starts it from a song. | P, `radio/` |
| Listening summary "Bu hafta dinledin": week, month, year, streak | Card on Ana | BETTER | Charts and top lists on one page. | P+R, `Listening` |
| Charts "Hazır listeler": Türkiye ilk 50 and others | Ana | SAME | Table view. | P, `CatalogRepo` |
### Search and catalogue
| Feature | Phone | Windows | How it appears | Code |
|---|---|---|---|---|
| One search, best result first, tolerant of typos | Ara | BETTER | Ctrl+F from anywhere, results while typing, arrows and Enter. | P, `SearchBlend`, `OnlineSearch` |
| Recent searches, "Göz at" genres, "Şu an Türkiye bunu dinliyor" | Ara, empty state | SAME | Shown when the field is empty. | P |
| Online playback without download, "Çevrimiçi" mark | Everywhere | SAME | Same mark in the format label. | P, `AudioResolver`; A: Media3 cache and data source |
| YouTube lists: play, "Seçip indir" | Ara, pasted link | SAME | Table with check boxes only in select mode. | P |
| Link from the YouTube share menu | Android share sheet | CHANGED | Paste (Ctrl+V) or drop a link on the window. | A: SEND intent |
| Optional YouTube key, daily quota | Settings, Diğer | SAME | Same page; key stored encrypted. | P, `YouTubeApi`; A: Android Keystore |
| "Cover’larını bul": Söylenmiş, Akustik, Canlı, Enstrümantal, Remix; "Emin olamadıklarım" | Song menu | SAME | Result page with filter tabs and the unsure group apart. | P, `CoverFinder` |
### Downloads
| Feature | Phone | Windows | How it appears | Code |
|---|---|---|---|---|
| Download queue with steps, pause, retry, cancel, clear | İndirme sırası | SAME | Panel or page plus progress on the taskbar button. | P, `DownloadEngine`; A: WorkManager, notifications |
| Quality: AAC, Opus, lossless FLAC if found | Settings | SAME | Same three choices. | P, `YtDlpCommand`, `Lossless` |
| yt-dlp engine, self-update, "Motor denemesi" | Settings, Diğer | SAME | Same tool, desktop build. | A: youtubedl-android; `ProcessHost`, `HotEngine` are P |
| "Kendi kaynakların": Subsonic server or web folder | Settings | SAME | Same form. | P, `OwnSources` |
| Files go into the library with tag and cover | Automatic | CHANGED | Saved under the chosen music folder, visible in Explorer. | A: MediaStoreImporter |
| "Yalnız Wi-Fi’de indir" | Settings | CHANGED | Becomes "not on a metered connection". | P rule; A: NetworkType |
### Together and friends
| Feature | Phone | Windows | How it appears | Code |
|---|---|---|---|---|
| "Birlikte dinle": two devices play the same song in step | Page, quick action | CHANGED | PC and phone meet over the home network with the code. The phone app needs a change too. | P, `Together`, `ClockMatch`, `SyncBrain`; A: `WifiDirectLink`, `GuestPlayer` |
| "Ortak sıra", who added it, reactions, permission for the buttons | Together page | SAME | Shared queue as a column; reactions stay small. | P |
| Meeting by touching phones (NFC) | Meeting page | NOT POSSIBLE | A PC does not act as an NFC card. Equivalent: "Kod göster" / "Karşıdaki kodu yaz". | A: NfcAdapter, HostApduService |
| "Profil": name, photo, colour | Settings top | SAME | Same page. | P, `Friend` |
| Friends seen when near ("Yakındaki arkadaşlarımı bul") | Profile | CHANGED | Seen on the same network, or by Bluetooth if the PC has it. | P, `NearCode`; A: BluetoothLeScanner and Advertiser |
| Light around the camera on a call | Phone top edge | NOT POSSIBLE | No camera hole. Equivalent: a calm notification with Katıl / Şimdi değil. | A: display cutout drawing |
### Sharing and moving lists
| Feature | Phone | Windows | How it appears | Code |
|---|---|---|---|---|
| "Yaklaştırıp paylaş": send or get songs and lists | Page, quick action | CHANGED | Send to a phone running Müzik over the local network, or drag files to Explorer. | P, `ShareMeeting`, `ShareTalk`; A: Wi-Fi Direct |
| "Listeni getir": Spotify, Apple Music, Deezer, YouTube link, CSV or text | Quick action | BETTER | Paste a long list or drop a CSV file. | P, `transfer/` |
| "Spotify’dan getir" with own Client ID | Same page | CHANGED | Sign-in opens in the browser and returns to a local address. | P, `SpotifyAccount`; A: custom URL intent |
### Covers and tags
| Feature | Phone | Windows | How it appears | Code |
|---|---|---|---|---|
| Completing artist, album and cover from Deezer ("Eksik bilgileri tamamla") | Settings, automatic | SAME | Same switch and "Şimdi tamamla". | P, `tags/` |
| "Kapakları güncelle" | Settings | SAME | Same button with progress. | P |
| "Bilgileri düzenle" | Song menu | SAME | Small dialog with three fields; the file itself is not touched. | P+R |
| "Albümleri düzenle": merge, collect, remove | Albümler | BETTER | Shift-select many albums at once. | P+R |
| "Kopya şarkılar" | Kitaplık ve yedek | SAME | Table: Kalır / Silinir; asks before deleting. | P+R; A: delete request |
| Playlist cover: "Galeriden seç", from a song, automatic | List menu | SAME | File dialog or drop an image on the cover. | A: PickVisualMedia |
| Cover designer ("Kapağını tasarla"): layers, text, 22 stickers, patterns, undo | List menu | BETTER | Layers, canvas and values side by side; drag, wheel, Ctrl+Z. | A: RuntimeShader, android.graphics |
| "Kapağı galeriye kaydet", "Adını kopyala" | Song menu | SAME | Save to Pictures; copy to clipboard. | A: MediaStore, ClipboardManager |
| Moving covers on mixes, flowing colour ground | Ana, lyrics | SAME | Same shaders, stopped when the window is hidden or loses focus. | A: RuntimeShader (AGSL) in 14 files |
### Music map
| Feature | Phone | Windows | How it appears | Code |
|---|---|---|---|---|
| "Müzik haritası": songs as stars, calm left, lively right, bright up, dark down | Ana, quick action | BETTER | Large canvas, wheel zoom, hover shows the song. | P, `SongMap`; drawing is Compose |
| "Yol çiz" and ready routes, "Listeye kaydet" | Map | BETTER | Draw with the mouse; the route's list appears beside it. | P, `MapRoute` |
### Backup and update
| Feature | Phone | Windows | How it appears | Code |
|---|---|---|---|---|
| "Yedek al", "Yedeği geri yükle" | Settings | BETTER | Same file moves the phone's lists, likes and history to the PC. Music files and keys are not inside. | P, `Backup`, `BackupRepo` |
| Self-update from GitHub, SHA-256 checked | Settings, card on Ana | CHANGED | Downloads an installer; Windows warns while it is unsigned. | P, `Release` (looks for .apk); A: PackageInstaller |
### Settings
| Feature | Phone | Windows | How it appears | Code |
|---|---|---|---|---|
| Search in settings, 10 parts | Ayarlar | BETTER | Parts on the left, content on the right, one search field. | P, `SettingsFind` logic |
| Gesture switches (swipe, pull, map, deck, cover) | Görünüm | CHANGED | Most vanish with their gestures; map, deck and cover drag keep theirs. | P |
| Five large-screen layouts ("Büyük ekran düzeni") | Görünüm | NOT POSSIBLE | Made for foldables and tablets; the chosen Windows design replaces them. Drop. | A: hinge sensor, window layout |
| Hinge, half-open "table" mode, opening animation | Foldables | NOT POSSIBLE | A PC window has no hinge. Equivalent: snap widths and the compact player. | A: hinge sensor |
| "Pil tasarrufu", 4 steps | Pil ve performans | CHANGED | Follows Windows battery saver on laptops; hidden on a desktop PC. | P, `BatterySaver`; A: PowerManager |
| "Görsel efektler" | Pil ve performans | SAME | Same four choices. | P; A: FrameMetrics |
| "Veri tasarrufu", separate Wi-Fi and mobile quality | Çevrimiçi | CHANGED | Applies on metered connections; one quality is enough otherwise. | P, `DataSaver`; A: ConnectivityManager |
| "Kış ve yılbaşı": snow, tree, countdown, daily gift, show | Own part, seasonal | SAME | Same switches; keep it out of the concepts (season only). | A: RuntimeShader, animation classes |
| Touch feedback (small vibrations) | Everywhere | NOT POSSIBLE | No motor. Hover, press and focus states do this job. | A: HapticFeedbackConstants |
### System surfaces and welcome
| Feature | Phone | Windows | How it appears | Code |
|---|---|---|---|---|
| "Canlı duvar kâğıdı", 5 looks | Görünüm | NOT POSSIBLE | Windows has no supported API for a moving wallpaper; tricks break with updates. Equivalent: full-screen now playing (F11) with the same flowing ground. | A: WallpaperService |
| Home-screen widgets "Şimdi çalan", "Hızlı çal" | Launcher | CHANGED | Compact player that can stay on top, plus the tray menu. | A: AppWidgetProvider |
| Quick settings tiles, long press on the icon | System panel, launcher | CHANGED | Tray menu and the taskbar jump list: DJ, Karışık çal, Ara, Birlikte dinle. | A: TileService, shortcuts |
| Android Auto | Car screen | NOT POSSIBLE | No car side on a PC. Drop; the phone keeps it. | A: MediaLibraryService |
| Assistant: "Müzik'te ... çal" | Voice assistant | NOT POSSIBLE | No matching open voice route on Windows. Equivalent: type it in search. | A: MEDIA_PLAY_FROM_SEARCH |
| Welcome and "Yenilikler" | First start, after updates | CHANGED | Short: choose folders, load a phone backup, start. News as one quiet page. | A: RuntimeShader, permissions |

## Removed from the app (do not bring back)
- The first Windows app, phone pairing ("Bilgisayar" page) and one-way phone sync (removed 27.12.2026).
- "Canlı kapak" setting; automatic ready-made covers (patterns live only in the cover designer).
- Tablet dial ("kadran") and its left-corner setting, spinning record on opening, light from the hinge (0.49.0).
- "DJ konuşurken bütün ekran döner" (since 0.37.0 only a light), the DJ card on Ana, the Downloads tab.
- No Google sign-in, no accounts, no pitch control, no podcast, no video. None of these exists in the code.

## Rules every concept must keep
- A clicked song plays, even with shuffle on. Shuffle never leaves the list.
- Every drag has a button or key that does the same (project rule: each gesture has a button).
- Everything local works offline; online shelves disappear quietly instead of showing errors.
- The app never deletes a music file by itself.
- Real numbers only: no invented waveforms. If a wave is not computed or the song is online, draw plain ticks.
