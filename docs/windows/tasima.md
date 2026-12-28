# Moving "Müzik" to Windows: what the port needs
**[V]** = verified in the repo or its git history. **[J]** = my judgement, not tried. Nothing was built or run; "worked before" means the repo's own history and `docs/kabul.md` say so.

## The most important fact: a Windows app already existed
- [V] Versions 0.31 to 0.34 had one: Compose Desktop, module `desktop/` (7,804 lines of Kotlin), removed on 27.12.2026 at the owner's request in commit `374970a`. Read it with `git show 374970a^:desktop/...`. The reason for the removal is not written down.
- [V] It compiled about 177 app files unchanged (`sharedFiles` in its `build.gradle.kts`). Today all of them still exist except `link/*` (4 files) and `ui/dj/DjTurn.kt`. Since then 227 app files changed (+22,248 lines), so the list has to be compiled again, not trusted.
- [V] `docs/kabul.md` says its installer, ffmpeg, yt-dlp, key vault, scanning, playing and screens passed on GitHub's Windows machine. Never tried: sound by ear, media keys, tray, YouTube on a real PC, real GPU smoothness.
- [V] Missing there because they came later: room simulation, sound scenes, hearing test, per-device sound, list mixer, deck, today's map, cover designer, Together, sharing, profile, Spotify account, sleep melt.
- [J] Best start: restore the engine, importer, vault and packaging from history; draw the UI new. The old UI is what the owner removed.

## Size of the job
- [V] Outside `ui/`: 27,630 lines, of which 16,964 (61%) are in files with no direct Android, androidx or string-resource import. `ui/`: 37,556 lines, Compose for phone and foldables.
- [J] The logic is mostly reusable, the screens mostly are not (phone gestures, sheets, foldable layouts).

## Packages by reuse [V, by imports; a "pure" file may still call a bound one]
| State | Packages |
|---|---|
| Fully pure | `mix`, `map`, `deck`, `radio`, `tags`, `transfer`, `catalog`, `net`, `core`, `backup` |
| Mostly pure | `lyrics` (not `LyricsFolder`), `translate` (not `MlKitTranslator`), `artist` (not `Connectivity`), `youtube` (not the key store and cleanup worker), `download` (engine, rules and process host pure; runner, importer, worker bound), `stream` (not `OnlineDataSource`, `PlaybackSources`), `together` (not `GuestPlayer`, `PhoneTogetherShelf`), `friends` (not `NearRadio`), `share` (`ShareMeeting`, `ShareTalk`, `ShareCard` pure) |
| Pure except Room, DataStore, string annotations | `data`, `data/db`, `settings`, parts of `dj` |
| Half and half | `player` (16 of 33 files pure: queue, room, scene, equaliser, hearing maths), `library` (scanner pure; MediaStore, codecs, bitmaps bound), `haptics` |
| Android only | `car`, `widget`, `quick` tiles, `ui/wallpaper`, NFC and Wi-Fi Direct in `share` |

## Android dependencies that need a replacement
| In use today [V] | Where | Candidate on Windows |
|---|---|---|
| Media3 ExoPlayer, 6 AudioProcessors, cache | `player`, `stream` | Own mixing engine with ffmpeg as decoder (old `pc/audio/Engine` did this [V]); the maths in `RoomSound`, `SoundScene`, `Equalizer`, `SleepMelt` is separate already, `Treble`, `Leveler`, `MixProcessor` must be cut loose |
| MediaSession, notification, lock screen | `PlaybackService` | Windows SystemMediaTransportControls through WinRT/JNA [J]; the old app only used RegisterHotKey [V] |
| AudioTrack, AudioManager, MediaRouter2 | deck, tests, output card | WASAPI for device list, names and switching [J]; the old app wrote to the default device through Java Sound, 48 kHz stereo [V] |
| Room, schema 10, FTS4 | `data/db` | Room on the JVM with the bundled SQLite driver; worked in the old app with the same schema [V] |
| DataStore Preferences | `settings`, keys | `datastore-preferences-core`; worked before [V] |
| MediaStore, MediaExtractor, MediaCodec, MediaMetadataRetriever | `library`, `download`, `lyrics`, `share` | Folder scan plus ffprobe/ffmpeg; Java `WatchService` for changes [J] |
| WorkManager (downloads, sound scan, cache cleanup, update) | 4 workers | Coroutines while the app runs in the tray; saved queue resumes at start [J] |
| AGSL `RuntimeShader`, `RenderEffect` | 14 UI files | Skia `RuntimeEffect` in Compose Desktop; the old bridge `android.graphics.RuntimeShader` ran the shaders then present [V], newer ones untested |
| ML Kit translate, language-id | `MlKitTranslator` | No desktop build. DeepL with the owner's key works; a local model on ONNX Runtime is possible but unproven [J] |
| ONNX Runtime Android (DJ voice Supertonic) | `dj/Supertonic` | `onnxruntime` for the JVM, same model files [J]; the old app used the Windows voice [V] |
| Android TextToSpeech | `DjVoice` | Windows Turkish voice as fallback; done before [V] |
| youtubedl-android (Python, ffmpeg, QuickJS) | `download` | yt-dlp, embedded Python, ffmpeg, quickjs-ng packed in the installer; done before [V] |
| Android Keystore | `KeystoreApiKeyStore` | DPAPI through JNA; done before [V] |
| NFC, Wi-Fi Direct, BLE | `share`, `friends` | Local network plus the 8-character code; BLE through WinRT is optional [J] |
| PackageInstaller | `update` | Download the installer, check SHA-256, start it. `Release.parse` accepts only `.apk` today [V] |
| Coil, ViewModel, Compose Material 3 | `ui` | Coil 3 and Compose were used on the desktop before [V]; 24 `AndroidViewModel`s need another base class |

Two real alternatives for the shell [J]: (1) Compose Desktop, one language and most code reused; (2) native WinUI 3 with real Mica, but all logic would be rewritten or run as a side process. Recommended: (1). Mica, a custom title bar with working snap layouts, thumbnail buttons and jump lists then need native calls (DWM, `WM_NCHITTEST`, `ITaskbarList3`). Check this in a small trial before choosing a design that depends on it.

## The hardest five
1. **Audio engine.** One chain for gapless play, mixing, room, scene, equaliser, hearing correction, levelling and speed, with device switching and no clicks. High-resolution output above 48 kHz is an open decision: the label may say 96 kHz while the old engine resampled to 48.
2. **Together and sharing between phone and PC.** The protocol and clock sync are pure [V], but the link is Wi-Fi Direct. The phone app must also learn a local-network link; without a phone release the PC has nobody to talk to. The protocol is at version 3 [V]; the new link must keep talking to it.
3. **A window that feels native.** Snap layouts, title-bar content, focus state, multi-monitor DPI, tray, media overlay, keyboard focus and screen-reader names, all outside what Compose gives for free.
4. **Screens.** 30 page types plus 10 settings parts [V], rebuilt for mouse, columns and multi-select. 108 text entries say "telefon" and 76 speak of touching or fingers [V, line count], so a desktop text set is needed.
5. **Keeping two apps in step.** One change in shared code must not break the other. Decide early on a shared module or the old "compile the same files" way. `CLAUDE.md` says one Gradle module, so this needs the owner's yes and a change in `docs/mimari.md`.

## Rules that still bind [V: `CLAUDE.md`, `docs/mimari.md`]
- Local playback and library never call the network; every local screen opens offline.
- A clicked song plays; shuffle stays inside the list and does not repeat before the list ends.
- The app never deletes a music file by itself; only after the user says yes.
- No Google account, YouTube sign-in or cookies. No ads, analytics or third-party error service.
- API keys never in logs, error texts, URLs, backups or git (today sent only in a header).
- Hearing results and device records stay out of the backup.
- Every gesture has a button. Turkish text from resources, English code names. New libraries need a reason and the owner's approval (JNA and ffmpeg were approved for the removed app; ask again).

## Suggested order [J]
1. Trial window: title bar, snap, shaders, sound out. 2. Library, playback, queue, lyrics, search. 3. Backup import from the phone. 4. Sound page, DJ, mixing, map. 5. Downloads, online. 6. Cover designer, deck. 7. Together and sharing, with a phone release.
