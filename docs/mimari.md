# Mimari

Tarih: 24 Aralık 2026. "Denendi" yazan parçalar bu doküman hazırlanırken çalıştırıldı. Diğer sayılar başlangıç değeri; telefonda ölçüp düzelt.

## 1. Kararlar

### Kişisel kullanım neyi değiştiriyor

| Konu | Karar | Neden |
|---|---|---|
| Hedef cihaz | Yalnız Galaxy A55 5G | Tek telefon |
| İşlemci | Yalnız `arm64-v8a` | APK küçülür; emülatör gerekirse debug'a `x86_64` ekle |
| Android sürümü | `minSdk 36`, `targetSdk 37` (Android 16 ve üstü) | Eren'in kararı, 25.12.2026; önce yalnız Android 17'ydi. 17'ye özel yerler sürüme bakar: yerel ağ izni, 17.2'nin arka plan bulanıklığı. Daha eski sürüm için kod yazılmaz |
| Kurulum | `adb install -r` | Geliştirici doğrulamasından muaf |
| Dağıtım | Yok | youtubedl-android GPL-3.0. Uygulamayı kimseye vermediğin sürece kaynak kodunu paylaşman gerekmez |
| Dil | Yalnız Türkçe | Tek kullanıcı |
| Hata takibi | Telefonda günlük dosyası, elle dışa aktarma | Dış servis yok |
| Kurulum sihirbazı | Yok | İzin ekranı yeter; API anahtarı ayarlarda |

### Kişisel kullanım neyi değiştirmiyor

YouTube'un kuralları kişisel kullanımda da geçerli. Data API kullanan bir istemcinin izinsiz indirmesi, sesi videodan ayırması ve görünmeyen oynatıcıdan çalması yasak. Telif de aynı şekilde geçerli. Uygulamaya etkisi:

- İndirmeyi kendi yüklediğin, izinli ya da açık lisanslı içerik için kullan.
- API anahtarını yalnız bu uygulama için açılmış ayrı bir Google Cloud projesinden al. Kurallar zaten her istemciye ayrı proje istiyor. Proje kapatılırsa başka işin etkilenmez.
- API anahtarı olmadan da uygulama tam çalışır: yerel müzik ve link yapıştırma anahtara bağlı değil.
- YouTube sonuçları yerel sonuçlarla aynı listede karışmaz ve YouTube'dan geldiği yazar.
- API'den gelen veri en çok 30 gün saklanır.

### İmza anahtarı

Uygulamayı hem Windows PC'de hem MacBook'ta derleyeceksen iki makinede **aynı keystore** olmalı. Farklı imzayla `adb install -r` çalışmaz; uygulamayı silmen gerekir ve kütüphane veritabanın gider.

- Bir kez `muzik.jks` üret, git'e koyma, güvenli bir yerde yedekle.
- Debug ve release aynı anahtarı kullansın. Yolu ve parolayı `local.properties` ya da ortam değişkeninden oku.

## 2. Yapı

Tek Gradle modülü, paket sınırlarıyla:

```
com.eren.muzik
├─ core/       TextKey, TitleRules, Clock, Result, günlük
├─ data/       Room, DAO'lar, depolar (LibraryRepo, QueueRepo, DownloadRepo)
├─ library/    MediaStore tarama, içe aktarma, kapaklar
├─ player/     PlaybackService, QueueEngine, PlayerConnection
├─ artist/     ArtistInfoRepo, WebArtistSource, ArtistMatcher (internetten sanatçı bilgisi)
├─ lyrics/     LyricsRepo, LrcLib, LyricsMatcher, LyricsFile (şarkı sözü)
├─ tags/       SongTagger, NameCleaner, TagMatcher (eksik etiketleri tamamlama)
├─ translate/  MlKitTranslator, LyricsTranslation (sözün telefonda çevirisi)
├─ catalog/    DeezerCatalog, AppleCharts, CatalogRepo (hazır listeler ve arama)
├─ stream/     AudioResolver, OnlineDataSource, PlaybackSources, OnlineSongs, VideoLocator, VideoMatcher, YouTubeSearch (çevrimiçi çalma)
├─ radio/      Radio, RadioPick, RadioLibrary (YouTube ile bitmeyen mix)
├─ deck/       DeckEngine (elle çevrilen plak)
├─ haptics/    BassHaptics, MotorProbe, KickLoop (bası titreşimle hissettirme)
├─ map/        SongMap, MapRoute (müzik haritasının hesabı)
├─ car/        CarLibrary, CarArt, CarId (Android Auto ekranı)
├─ net/        Http (yalnız GET, günlüksüz), Json
├─ youtube/    ApiKeyStore, YouTubeApi, YouTubeRepo, QuotaTracker, LinkParser
├─ download/   YtDlpRunner, DownloadEngine, DownloadWorker, ErrorMap
├─ settings/   DataStore
└─ ui/         theme, motion, gesture, components, ekranlar
```

Bağımlılık yönü: `ui → stream → player, library, artist, lyrics, youtube, download → data → core`. `player` ve `library`, internete çıkan `artist`, `youtube`, `download`, `stream` ve `net` paketlerini hiç görmez; çevrimiçi ses ona `DataSource.Factory` olarak verilir. Böylece YouTube tarafı bozulunca müzik çalmaya devam eder.

```
MediaStore ──► library ──► Room ◄── download ◄── yt-dlp
                            │            ▲
                            ▼            │
          PlaybackService ◄─ player      youtube (API, link)
                 │            │            │
                 └──────► ui (Compose) ◄───┘
```

Ekran durumu: her ekranda bir `ViewModel`, bir `StateFlow<UiState>`. Oynatıcı durumu tek kaynaktan gelir: `PlayerConnection`, `MediaController`'ı sarar. Ekran kendi tahminini göstermez; oynatıcı ne diyorsa onu gösterir. Henüz bilinmiyorsa kısa yer tutucu koyar, yanlış şarkı göstermez.

## 3. Oynatma

- `PlaybackService : MediaLibraryService`, `foregroundServiceType="mediaPlayback"`. Android Auto ağacı `car/` paketinden gelir.
- Media3 en az 1.11.2. ExoPlayer ayarları:
  - Ses odağı otomatik (`handleAudioFocus = true`), kulaklık çıkınca durakla (`setHandleAudioBecomingNoisy(true)`).
  - `setPreloadConfiguration` ile sıradaki parçayı hazırla; varsayılanı kapalıdır.
  - İlerleme çubuğu sürüklenirken yalnız gösterge oynar, sarma parmak kalkınca bir kez yapılır. Bu yüzden `setScrubbingModeEnabled` gerekmez.
- Media3 duraklatmadan sonra servisi 10 dakika tutar, sonra bırakır. Bu yüzden `onPlaybackResumption` ve `MediaButtonReceiver` şart: 15 dakika sonra kulaklık düğmesine basınca kaldığı yerden sürmeli.
- Konumu kaydet: çalarken 5 saniyede bir, ayrıca duraklatma, şarkı değişimi ve `onTaskRemoved` anında.
- Android 17 kuralları (`targetSdk 37` olduğu için baştan geçerli): çalmayı kullanıcı dokunuşu başlatır, telefon açılışında çalma yok, uyku zamanlayıcı sistem sesini değil `player.volume` değerini kısar. Ses odağı reddedilirse "Çalmak için dokun" göster.

### Ses biçimleri

Media3 1.11.2 ile, üretilmiş dosyalarla bilgisayarda denendi. "Açılıyor" dosyanın okunduğu ve biçimin tanındığı anlamına gelir; ses telefonda dinlenmedi.

| Biçim | Durum |
|---|---|
| FLAC (16 bit, 24 bit / 96 kHz), MP3, AAC / M4A, OGG Vorbis, Opus | Açılıyor; çözücü Android'in kendisinde |
| WAV (stereo, 24 bit / 192 kHz'e kadar) | Açılıyor, çözücü gerekmiyor |
| ALAC (`.m4a`) | Dosya açılıyor, çalması telefonda çözücü olmasına bağlı |
| WMA, AIFF | Açılmıyor |
| Mono WAV, 24 bit ya da 48 kHz üstü | Açılmıyor (Media3, başlıktaki kanal bilgisini AudioTrack'in tanımadığı biçimde veriyor) |

- Çözücüsü olmayan biçimde ExoPlayer hata vermez: süre işler, ses çıkmaz. `PlaybackService.skipIfSilent` bunu yakalar.
- Çalınamayan şarkıda neden ekranda yazar (`PlaybackProblem`) ve sıradakine geçilir; üst üste 5'ten sonra durur.

### Sıra (QueueEngine)

Karıştırmayı ExoPlayer'a bırakma; `shuffleModeEnabled` hep kapalı. Sırayı uygulama kurar ve ExoPlayer'a düz liste verir. Böylece görünen sıra ile çalan sıra hep aynıdır.

- Sıranın bellekteki tek kopyası `PlaybackQueue`. Oynatıcıdaki `mediaId` şarkının değil sıradaki öğenin kimliğidir; aynı şarkı sırada iki kez olabilir.
- Dosyası açılamayan şarkı çalarken atlanır (üst üste en çok 5). Çalmıyorken atlanmaz ki açılışta ses kendiliğinden başlamasın.
- Listeden bir şarkıya dokunulunca: sıra o listeyle baştan kurulur (`origin = context`), dokunulan şarkı hemen çalar. Eski sıra tamamen gider, 5 saniyelik "Geri al" çıkar.
- "Sıraya ekle": çalan şarkıdan ve daha önce elle eklenenlerden sonra, listeden gelenlerden önce (`origin = user`).
- Karıştır: çalan şarkı yerinde kalır, kalan `context` şarkıları karılır. Kapatınca `source_index` sırasına döner.
- Karıştırma biçimi (`ShuffleMode`) sıra ekranından seçilir ve saklanır: Akıllı (sanatçılar listeye eşit yayılır, son 6 saatte dinlenen ikinci yarıya kalır), Tam rastgele, Keşfet (az dinlenen), Sevdiklerin (beğenilen ve çok dinlenen), Yeniler. Son üçü ağırlıklı rastgeledir: öne çıkarır ama her seferinde sıra değişir. Hepsinde her şarkı bir kez gelir. Tam rastgele dışındakilerde aynı sanatçı arka arkaya gelmesin diye bir düzeltme geçişi yapılır; olmuyorsa zorlanmaz.
- Bildirim denetleyicisine `COMMAND_GET_TIMELINE` verilmez. Verilirse Media3 her şarkı geçişinde bütün sırayı ana iş parçacığında yeniden kurar; uzun sırada takılma yapar.
- `never_play` ve `missing` şarkılar otomatik sıraya girmez. Doğrudan dokunulursa `never_play` yine çalar.
- Sürükleme `position` değerini iki komşunun ortası yapar. Aralık 0,0001'in altına inerse tüm sırayı yeniden numarala.
- Şarkı 30 saniyeden ya da süresinin yarısından fazla çaldıysa `play_count` artar. İlk 5 saniyede atlanırsa `play_events` içinde `skipped` olarak kalır.

## 4. Kütüphane

- İzinler: `READ_MEDIA_AUDIO`, `POST_NOTIFICATIONS`. Tüm dosya erişimi isteme.
- Tarama MediaStore'dan. 30 saniyeden kısa dosyaları, ses kayıtlarını ve WhatsApp seslerini varsayılan olarak dışla. Bulunan şarkı tarama bitmeden listede görünür ve çalınır.
- Yalnız `modified_at` ya da `size_bytes` değişen dosyayı yeniden oku. `user_edited = 1` satırın adını ezme.
- Dosya MediaStore'da yoksa hemen "eksik" deme: `openFileDescriptor` ile dene, açılamıyorsa `missing = 1`. Satır, listeler ve beğeni silinmez.
- Taşınan dosya MediaStore'dan yeni adresle gelir. Eski adresi açılmayan, boyutu ve süresi aynı olan satıra bağlanır; beğeni ve listeler kalır.
- Ad: sanatçı etiketi varsa yalnız `TitleRules.clean`, yoksa `TitleRules.split`. Etiketsiz dosyada MediaStore'un albüm diye verdiği klasör adı albüm sayılmaz.
- Kapak yoksa `cover_key` boş metin olur, dosya değişene dek yeniden aranmaz. Kapaklar en çok 2 iş parçacığında, şarkılar yazıldıktan sonra hazırlanır.
- Kapaklar `files/covers` altında 300 ve 1080 piksel. Baskın rengi bir kez hesapla, `cover_color` olarak sakla.

### Çevrimiçi çalma

Eren'in isteği, 24.12.2026.

- YouTube şarkısı `songs` içinde `media_uri = "youtube:KİMLİK"` olan bir satırdır. Böylece sıra, beğeni, liste ve sayaçlar aynen çalışır; indirilince satır aynı kalıp adresi dosyaya döner. Kütüphane, yerel arama, klasör ve sanatçı sorguları bu satırları dışarıda bırakır (`LOCAL`); tarama hiç görmez.
- Yerel dosya doğrudan açılır: motor, önbellek ve ağ kodu kurulmaz bile (`PlaybackSources`). Motor bozulursa yerel çalma etkilenmez.
- Ses adresini yt-dlp verir (`YtDlpCommand.address`): önce Hızlı, olmazsa Uyumlu, o da olmazsa motor bir kez güncellenir. Adres birkaç saat bellekte tutulur, saklanmaz ve günlüğe yazılmaz. Sunucu 403 derse bir kez yenisi alınır.
- Sıradaki şarkı ExoPlayer'ın ön yüklemesiyle önceden çözülür. Arama yapınca motor arkada açılır.
- Bot kontrolünde önce Uyumlu mod, sonra (altı saatte bir) motor güncellemesi denenir; olmazsa yalnız o şarkı 2 dakika bekler, ötekiler sorulmaya devam eder. Art arda üç ayrı şarkıda sorulursa ağın kendisine soruluyordur: hepsine 2 dakika, sonra 4, 8 ve en çok 10 dakika ara verilir (0.51.1; önceden tek şarkı hepsini kilitliyor, ara bir saate dek uzuyordu). Hız sınırında başka yol denenmez, ara 10 dakikadır, her geri çevrilişte ikiye katlanır, en çok bir saat. İlk başarıda hepsi sıfırlanır. Bu dönemde sıradaki şarkılar önden sorulmaz. Kalan dakika ekranda yazar. (0.35.0’a dek bot kontrolünde hemen 10 dakika susuluyordu.)
- Kalite Wi-Fi ve mobil veri için ayrı seçilir (`OnlineQuality`), varsayılan ikisinde de en yüksek: hesapsız YouTube en çok yaklaşık 160 kbps Opus verir.
- Dinlenen ses `cache/cevrimici` içinde en çok 400 MB tutulur; tamamı oradaysa internetsiz de çalar. Önbellek anahtarında biçim numarası vardır, 403 sonrası adres de aynı biçimde istenir; yoksa iki biçimin parçaları karışır.
- Beğenilmemiş, listede ve sırada olmayan çevrimiçi satır 30 gün sonra silinir. Bu bir müzik dosyası değildir.

### Katalog: arama ve hazır listeler

Eren'in isteği, 24.12.2026.

- Arama ve listeler API anahtarı istemez. Ad, sanatçı, albüm ve kapak Deezer'ın herkese açık servisinden; "Türkiye ilk 50" Apple'ın herkese açık liste yayınından gelir. İkisinden de ses alınmaz. Giden bilgi yalnız aranan metindir.
- Katalog şarkısının satırı `media_uri = "youtube:deezer/123"` biçimindedir. İlk çalınışta motorla YouTube'da aranır (`YouTubeSearch`), `VideoMatcher` ad, sanatçı ve süreye göre seçer, sonuç `video_id` içine yazılır ve bir daha aranmaz. Emin değilse hiçbir şey çalmaz: karaoke, cover ve başka sanatçının şarkısı elenir.
- Aynı ad, sanatçı ve süredeki şarkı telefonda varsa dosya çalınır.
- Arama ekranında katalog sonucu yazdıkça gelir; yazı durunca YouTube'a da bakılır ve katalogda olmayanlar aynı listeye katılır (`SearchBlend`).
- Sanatçı, albüm ve tür sayfaları da aynı liste ekranıdır (`deezer/artist-1`, `deezer/album-1`, `deezer/chart-132`). Son aramalar yalnız telefonda durur.
- Listeler 12 saatte bir yenilenir ve internetsiz de açılır; `search_cache` içinde durur.
- API anahtarı isteğe bağlı kaldı: motorla arama olmazsa yedek yoldur.
- Apple Music'in hareketli kapakları herkese açık bir servisten verilmiyor; alınmaz.

### Şarkı sözü

Eren'in isteği, 24.12.2026. Kaynak LRCLIB: hesapsız, anahtarsız; yalnız şarkının ve sanatçının adı gider, ayardan kapanır.

- Sıra: `lyrics` tablosu, dosyanın etiketine gömülü söz (USLT, ©lyr, LYRICS), sonra internet. Bulunan söz tabloda LRC olarak kalır ve internetsiz açılır. Müzik dosyasına yazılmaz: Android her dosya için ayrı onay ister, etiket yazmak yeni kütüphane gerektirir ve dosya bozma riski taşır.
- LRCLIB cevabındaki `lyricsfile` alanı bazı şarkılarda kelime zamanı taşır; varsa kelimeler söylendikçe dolar, yoksa satır satır akar. Kelime zamanı uydurulmaz.
- Zamanlı söz yalnız süre 3 saniyeden az farklıysa kullanılır; değilse düz metin. Aynı şarkının zamanı bozuk kopyaları olduğu için başlangıcı çoğunlukla uyuşan kayıt seçilir (`LyricsMatcher`).
- Uygulama öne gelince eksik sözler toplanır: girişte en çok 40, mobil veride 5, 1,2 saniyede bir.
- Panel konumu her karede oynatıcıdan sorar; saniyede dört kez yenilenen ilerleme değeri söze yetmez.

### Ses çıkışı ve kulaklık şarjı

- `BLUETOOTH_CONNECT` ("Yakındaki cihazlar", Eren istedi) yalnız bağlı kulaklığın şarjı içindir. Kulaklık bağlıyken ses çıkışı kartı ilk açıldığında istenir; reddedilince yalnız düğmeyle yeniden sorulur. İzin yoksa çalma ve çıkış adı aynen sürer.
- Android'in açık API'sinde kulaklık şarjı yok. `getBatteryLevel` yansımayla çağrılır, olmazsa sistemin `BATTERY_LEVEL_CHANGED` yayınının içindeki değer kullanılır. İkisi de belgelenmemiştir: sistem güncellemesiyle kesilebilir, o zaman "okunamadı" yazar.

### Söz çevirisi

Eren 24.12.2026'da ML Kit Translation'ı istatistik göndermemesi şartıyla onayladı.

- Dil tanıma ve çeviri telefonda yapılır; söz dışarı çıkmaz. Dil paketi (yaklaşık 30 MB) yalnız kullanıcı "İndir" deyince iner. Çeviriler İngilizce üzerinden geçer: İspanyolca söz için İspanyolca ve Türkçe paketi gerekir.
- Kütüphanenin Google'a istatistik gönderen üç parçası (`com.google.android.datatransport…`) manifestte `tools:node="remove"` ile çıkarılır. Baytkoduna bakıldı: gönderici bulunamayınca olay ne saklanır ne gönderilir. Geri konmaması `LyricsTranslationTest` ile denetlenir. Kütüphane yükseltilirse bu yol yeniden doğrulanmalı.
- ML Kit açılışta değil ilk çeviride kurulur.
- Dil satır satır tanınır (`LineLanguages`). Bir dil en az üç ayrı satırda ya da sözün altıda birinde geçmiyorsa sayılmaz; kısa satır öncekinin dilindedir. Türkçe satırın altı boş kalır.
- Ayarlardan bütün diller sırayla indirilebilir; önce boyut söylenir, boş yer denetlenir.
- Satıra basılı tutunca çeviri elle düzeltilir (`translation_edited`); böyle sözün çevirisi kendiliğinden silinmez.
- DeepL (Eren istedi, 24.12.2026): kullanıcı kendi ücretsiz anahtarını girerse çeviri oradan gelir (`DeepL`). Dışarı giden yalnız sözlerdir. Anahtar telefonda şifreli durur, yalnız istek başlığına konur. Anahtar yoksa, internet yoksa ya da hak bittiyse telefondaki çevirmen sürer; hak bitince altı saat sorulmaz. Elle düzeltilmiş çeviriye kendiliğinden dokunulmaz.
- Ana çeviri motoru Ayarlar'dan da seçilir.
- "Çeviriyi yenile": kullanıcı DeepL en iyi, DeepL hızlı ya da telefon arasından seçer (`TranslationModel`); seçtiği sonraki şarkılarda da kullanılır. Yenisi gelmezse eskisi kalır, gelirse elle düzeltilenler dahil yerini alır (ekranda yazar). Neyle çevrildiği `translation_source` içindedir. Çeviri sözle birlikte saklanır, internetsiz okunur.
- Çeviri `lyrics.translation` içinde satır satır saklanır; söz değişince silinir.

### Eksik etiketler

- Taramadan sonra adlar internetsiz temizlenir (`NameCleaner`): sıra numarası, addaki sanatçı, "Sanatçı - Şarkı" biçimi, kütüphanede bilinen sanatçı adı.
- Sanatçısı, albümü ya da kapağı eksik şarkı Deezer'da aranır (`TagMatcher`): sanatçı dosya adında geçiyor ve süre 4 saniyeden az farklıysa kesindir. Yalnız şarkı adı varsa ad birebir ve süre 2 saniye içinde tutmalı, o adda tek sanatçı olmalı. Yoksa etiketlenmez.
- Yalnız veritabanı değişir, müzik dosyası değişmez. `title_raw` durur, `user_edited = 1` satırlara dokunulmaz. Bulunamayan bir ay sonra yeniden denenir (`tagged_at`).

### Sanatçı rafları

- Yayınlar, benzer sanatçılar ve popüler şarkılar Deezer'dan (`artistShelf`), yalnız okunan alanlarıyla saklanır; 12 saatte bir yenilenir, internetsiz de açılır. Sıra: şarkıların, kitaplığındaki albümler, popüler, son çıkan, albümler, tekli ve EP, derleme ve canlı, benzerler, hakkında.

### Kapak yenileme

- Eksik, 700 pikselden küçük (0.41.0’dan önce 480), kare olmayan ya da çevresi düz çerçeveli (`CoverFrame`) kapaklar ile YouTube'dan gelenlerin kapağı, kesin eşleşme varsa Deezer'dakiyle değişir. Yalnız uygulamanın kapak deposu değişir, müzik dosyası değişmez.

### Sanatçı bilgisi (internet)

- Önce Deezer'dan fotoğraf ve albümler gelir (adı birebir tutan, en çok takipçili sanatçı), sonra MusicBrainz ve Vikipedi üstüne eklenir. Ansiklopediye ulaşılamazsa sayfa katalog bilgisiyle kalır, bir saat sonra yeniden denenir.
- `onlineFlow` ilk değer olarak gerçek durumu verir. Önceden hep `false` ile başlıyordu; `first()` ile soran liste sayfası bu yüzden hiç açılmıyordu (0.13.0).
- Bağlantı önceden sorulmaz, denenir; olmazsa nedeni yazar. Android'in `VALIDATED` işaretine güvenilmez: reklam engelleyen DNS'te internet çalışırken bile gelmez.

Eren'in isteği, 24.12.2026. Sayfa her zaman telefondaki `artist_info` tablosundan ve kendi şarkılarından açılır; internet yalnız tazeler. Gerçek cevaplarla ayrıştırma denendi.

- Kaynaklar hesapsız ve anahtarsız: MusicBrainz (kimlik, tür, albümler), Wikidata (doğru Vikipedi maddesi), Vikipedi (metin, fotoğraf; önce Türkçe). Dışarı giden tek bilgi sanatçının adıdır; sayfanın altında yazar.
- Madde adı tahmin edilmez: "Duman" maddesi grubu değil dumanı anlatıyor. Yol hep MusicBrainz → Wikidata → Vikipedi.
- Yalnız adı ya da takma adı birebir tutan aday kabul edilir (`ArtistMatcher`). Aynı adda birkaç sanatçı varsa Türkiye'den olan, o da ayırmıyorsa hiçbiri. Yanlışsa sayfadaki menüden kaldırılır ve kendiliğinden geri gelmez.
- Fotoğraf Vikipedi'nin özet servisinden alınır; öteki servis Barış Manço için imzasını veriyordu. Küçük, yassı ya da adında logo/imza geçen resim alınmaz.
- Yenileme: sayfa çevrimiçi açılınca bir günden eskiyse; uygulama çevrimiçi öne gelince bir haftadan eski ve hiç bakılmamış sanatçılar, çok şarkılı olandan başlayarak, girişte en çok 25 (mobil veride 5). MusicBrainz'e saniyede bir istek. 429 ya da kopan bağlantıda durulur, eldeki bilgi bozulmaz.

### Metin kuralları (denendi)

`TextKey.norm`: `İ → i`, `I → ı`, küçült, NFD, birleşen işaretleri at, `ı → i`, harf ve rakam dışını boşluk yap. Referans kod `docs/ornek/TextRules.java`; JVM'de tüm test verileriyle geçti. Kotlin'e çevir, `docs/testler/*.tsv` dosyalarını birim test yap. Android'in kural motoru büyük-küçük harf ayırmadan ararken `ı`, `İ` ve `i`'yi bir saymaz, masaüstü Java sayar; bu yüzden `TitleRules` aramayı `i`'ye çevrilmiş kopyada yapar.

SQLite'ın hazır tokenizer'ları "isik" ile "ışık"ı eşleştiremiyor. Bu yüzden arama her zaman `search_text` sütununda, sorgu da `norm` edilip her sözcüğe `*` eklenerek yapılır.

## 5. İndirme

Kütüphane: `io.github.junkfood02.youtubedl-android` (`library` ve `ffmpeg`), en az 0.18.1. Manifest'te `extractNativeLibs="true"`, Gradle'da `packaging.jniLibs.useLegacyPackaging = true`. İlk açılışta ve haftada bir `updateYoutubeDL(STABLE)`; güncelleme başarısızsa eldekiyle devam et.

- 0.18.1 paketinden çıkan yt-dlp 2025.11.12'dir ve `visionos` istemcisini **tanımaz**: uyarı yazıp varsayılan istemcilere döner. İlk güncelleme başarılı olmadan indirme ve çevrimiçi çalma başlamaz (`MOTOR_YOK`); eski sürüm YouTube'u okuyamıyor.
- Motoru çevrimiçi çalma ile indirme ortak kullanır. `Motor` ikisini sıraya koyar: biri çalışırken güncelleme yapılmaz. Güncelleme haftada bir, bir iş başarısız olunca en çok altı saatte bir denenir.
- yt-dlp zip'ten değil, `EngineUnpacker`'ın açtığı klasörden çalışır; yoksa python her indirmede baştan derler. Açılamazsa zip'ten sürer. Güncellemeden sonra yeniden açılır.
- Süreci kütüphanenin `execute()` çağrısı değil, `ProcessHost` başlatır. Kütüphaneden yalnız `init` ve `updateYoutubeDL` kullanılır. Nedenleri `docs/olcumler.md` içinde. Kütüphanenin eklediği `--js-runtimes quickjs:…/libqjs.so` ve `--ffmpeg-location …/libffmpeg.so` seçeneklerini `AndroidYtDlpRunner` aynen verir.

### Komut (yt-dlp 2026.12.12 ile, üretilmiş ses dosyası üzerinde denendi)

```
--no-playlist
--match-filters   !is_live
-f                ba[ext=m4a]/ba
-x --audio-format best
--embed-metadata --embed-thumbnail --write-thumbnail
--convert-thumbnails jpg
--ppa             ThumbnailsConvertor+ffmpeg_o:-vf 'crop=min(iw\,ih):min(iw\,ih)'
--write-info-json
--concurrent-fragments 4
--cache-dir       <cacheDir>/ytdlp
--extractor-args  youtube:player_client=visionos      ← yalnız "fast" modda
--newline
--progress-template  download:DL|%(progress.downloaded_bytes)s|%(progress.total_bytes)s|%(progress.eta)s
--progress-template  postprocess:PP|%(info.id)s|%(progress.postprocessor)s|%(progress.status)s
--print           after_move:FILE|%(filepath)s
--no-simulate --no-quiet
-o                <cacheDir>/dl/<downloadId>/%(id)s.%(ext)s
```

- Bu testte çıkan sonuç: yeniden kodlama yok, etiketler gömülü, kapak yatay ve dikey görselden 720×720 kare. Opus istenip yoksa AAC iniyor. Yalnız video biçimi varsa indirme "Requested format is not available" ile duruyor, yanlışlıkla video inmiyor.
- Denenmeyen: gerçek YouTube bağlantısı ve telefondaki davranış. Aşama 0 bunun için var.
- Seçenekleri dizi olarak ver, kabuk metni olarak birleştirme.
- Kütüphane ilerlemeyi kendi ayrıştırıyorsa ve şablon onu bozuyorsa satır geri çağrısını kendin ayrıştır (`DL|`, `PP|`, `FILE|`).

### İki yol

yt-dlp'nin kendi kaynağında JS motoru yokken kullandığı istemci `visionos`. Hızlı yol bunu doğrudan seçer.

| Mod | Ne yapar | Beklenen çözümleme | Zaman aşımı |
|---|---|---|---|
| `fast` | `player_client=visionos` | 1,4-6 sn (başkalarının ölçümü) | 25 sn |
| `compat` | Seçenek yok; varsayılan istemciler + QuickJS | 15-20 sn | 90 sn |

Kural: önce `fast`. `FORMAT_YOK`, `HTTP_403`, `BOT_KONTROLU` ya da zaman aşımı gelirse bir kez `compat`. O da olmazsa motoru güncelle ve bir kez daha dene. Sonra `FAILED`. Hangi modun çalıştığını sakla; `fast` arka arkaya 5 kez başarısızsa o gün `compat` ile başla.

### Durumlar

```
QUEUED → RESOLVING → DOWNLOADING → PROCESSING → IMPORTING → DONE
   │         │            │             │            │
   ├─ WAITING_WIFI ◄──────┤             └────────────┴──► FAILED
   └─ WAITING_RETRY ◄─────┘
```

- Veritabanında yalnız `QUEUED`, `ACTIVE`, `WAITING_NETWORK`, `WAITING_RETRY`, `DONE`, `FAILED` durur. Adım ve yüzde bellektedir (`DownloadEngine.active`): kesilen iş zaten sırasına döner, inen kısmı yt-dlp sürdürür.
- Kararlar `DownloadRules` içinde saf kuraldır; `DownloadEngine` sahte motor ve saatle test edilir.
- İnerken 120 saniye ses çıkmazsa ağ kopmuş sayılır. Ağ beklemesi 30 saniyeden başlar, her seferinde ikiye katlanır, en çok 30 dakika.
- Kullanıcı kuyruğu duraklatabilir; "Yalnız Wi-Fi" ayarı işin ağ koşulunu değiştirir.
- Aynı anda en çok üç indirme, başlangıçları 0,8-1,8 saniye aralı (Eren 24.12.2026'da hız istedi; önceden tek indirme ve 5-10 saniye beklemeydi). YouTube hız sınırı ya da bot kontrolü koyarsa kuyruk bir saat durur, sonraki 24 saat eski düzene döner: tek tek, 5-10 saniye arayla (`PaceMemory`). İçe aktarma hep tek tek.
- 6 saniyeden uzun `RESOLVING`: "Biraz uzun sürüyor" yaz.
- İptal `YtDlpRunner.cancel(downloadId)` çağırır: python'u ve alt süreçlerini (QuickJS, ffmpeg) `/proc` ağacından bulup öldürür. Sonra geçici klasörü siler, süreç gerçekten öldü mü diye bakar. Kütüphanenin `destroyProcessById` çağrısı alt süreçleri öldürmez.
- `IMPORTING`: MediaStore'a `IS_PENDING = 1` ile `Music/Muzik` altına yaz, kopyala, `IS_PENDING = 0`. Sonra dosyayı açıp süreyi doğrula, `songs` satırını ekle, geçici klasörü sil. Süre 2 saniyeden fazla sapıyorsa `FAILED`.
- Video daha önce çevrimiçi çalındıysa onun satırı dosyaya döner; beğeni, liste ve söz kalır (`SongDao.importDownload`).
- "En yüksek (Opus)" kalitede komut `ba[acodec=opus]/ba` ister ve `--embed-thumbnail` vermez: Opus'a kapak gömmek pakette olmayan `mutagen`i ister. Kapak uygulamada saklanır.
- MediaStore'a tür bildirilmez, uzantıdan bulur; yanlış tür ada ikinci uzantı ekletiyor.
- Kapak adımı hata verirse ses dosyası sağlamsa kapaksız içe aktar.
- Ad ve sanatçı: info.json içinde `track` ve `artist` doluysa onlar, değilse `TitleRules`. Ham ad hep `title_raw` içinde kalır.
- İş `WorkManager` ile, `dataSync` ön plan servisi olarak. Bildirimde aşama ve yüzde.

### Hatalar

Metinler yt-dlp 2026.12.12 kaynağından alındı; işaretli olanlar tahmin, ilk görüldüğünde düzelt. Büyük küçük harf önemsiz. Eşleştirme sırası `ErrorMap` içinde, dar olan önce: "Sign in to confirm your age" hem `YAS` hem `BOT_KONTROLU` metnini içerir; hız sınırı ve bölge hataları "Video unavailable" ile başlayabilir. Önce `ERROR:` satırlarına bakılır.

| Çıktıda geçen | Kod | Otomatik davranış | Kullanıcıya |
|---|---|---|---|
| `Requested format is not available` | `FORMAT_YOK` | `compat` dene | Bu videonun sesi alınamadı |
| `HTTP Error 403` | `HTTP_403` | `compat`, sonra güncelle | YouTube isteği reddetti |
| `No supported JavaScript runtime` | `JS_YOK` | Güncelle | İndirme motorunu güncelleyelim |
| `Sign in to confirm you` | `BOT_KONTROLU` | `compat`, sonra 1 saat bekle | YouTube şimdilik izin vermiyor |
| `rate-limited by YouTube` | `HIZ_SINIRI` | Tüm kuyruğu 60 dakika beklet | YouTube kısa süre beklememizi istiyor. {saat}'te sürecek |
| `confirm your age` | `YAS` | Deneme | Bu video giriş istiyor, indirilemez |
| `not made this video available in your country` | `BOLGE` | Deneme | Bu video Türkiye'de açık değil |
| `Private video`, `Video unavailable` | `YOK` | Deneme | Bu video kaldırılmış ya da gizli |
| `premieres in` | `HENUZ_YOK` | Deneme | Bu video henüz yayınlanmadı |
| `No space left on device` (tahmin) | `YER_YOK` | Kuyruğu durdur | Telefonda yer kalmadı |
| Ağ hatası (tahmin) | `AG_YOK` | Bağlantı gelince sürdür | İnternet yok, bağlanınca sürecek |
| (25 / 90 sn içinde çözülmedi) | `ZAMAN_ASIMI` | `compat`, sonra güncelle | YouTube zamanında cevap vermedi |
| (katalog şarkısının karşılığı bulunamadı) | `ESLESMEDI` | Deneme | YouTube'da güvenilir bir karşılığı yok |
| (ücretsiz müzikte sanatçı indirmeye izin vermiyor) | `IZIN_YOK` | Deneme | Sanatçı indirmeye izin vermiyor, çevrimiçi dinlenir |
| (inen dosyanın süresi tutmuyor) | `BOZUK` | Deneme | İnen dosya eksik çıktı |
| (motor açılmadı ya da ilk güncelleme inmedi) | `MOTOR_YOK` | Kuyruğu durdur | İndirme motoru hazırlanamadı |
| Diğer | `BILINMEYEN` | Bir kez `compat` | İndirilemedi. Günlüğü paylaş |

## 6. YouTube API

- Anahtar: Android Keystore'daki AES-GCM anahtarıyla şifrelenip DataStore'a yazılır. Ekranda maskeli. `X-Goog-Api-Key` başlığıyla gider, URL'ye yazılmaz. HTTP günlüğü kapalı. Otomatik yedek kapalı (`allowBackup="false"`).
- Kaydetmeden önce bilinen bir kimlikle `videos.list` çağırıp dene; bu 1 birim, arama hakkını harcamaz.

| İş | Çağrı | Kota |
|---|---|---|
| Arama | `search.list` `part=snippet&type=video&videoCategoryId=10&maxResults=25&regionCode=TR` | Günde 100 çağrı, ayrı kova |
| Süre ve durum | `videos.list` `part=snippet,contentDetails,status`, en çok 50 kimlik | 1 birim (günde 10.000) |
| Liste | `playlistItems.list` `part=snippet&maxResults=50` | 1 birim |

- Yazarken YouTube'a istek atma. Yerel sonuç anında gelir; YouTube için ayrı düğme ya da klavyedeki ara tuşu.
- Aynı sorgu 24 saat içinde önbellekten gelir. 30 günü geçen satır silinir.
- Sayaç `api_usage` içinde, gün Pasifik saatine göre döner: Türkiye'de kışın 11.00, yazın 10.00. Hatalı istek de sayılır.
- `quotaExceeded` gelirse sayacı 100'e çek ve yenilenme saatini göster. Link yapıştırma açık kalır.
- Hata nedeni iki yerde olabilir: `errors[].reason` ve `details[].reason`. Gerçek hatalı anahtar cevabında ilki yalnız `badRequest`, asıl neden (`API_KEY_INVALID`) ikincide. İkisine de bakılır.
- Sunucuya ulaşan her istek sayılır; bağlanamayan sayılmaz.
- Anahtarsız tek video: ad ve kanal YouTube'un `oembed` adresinden gelir. O da olmazsa yalnız kimlikle sıraya girer.
- Link ayrıştırma kuralları `docs/testler/link.tsv` içinde ve denendi. Paylaş menüsünden gelen metnin içinden de linki bulur.

## 7. Ekranlar ve jestler

Alt gezinme: **Ana**, **Ara**, **Kütüphane**, **İndirilenler**. Üstünde mini oynatıcı.

- **Ana:** DJ, Mix yap, Sana özel (karışımlar), Son döndürdüklerin, Sanatçılarından yeni, haftanın özeti, Hazır listeler, Bunları da sevebilirsin, Bir süredir çalmadın, Son eklenenler. Karışımlar ve özet telefondaki dinleme geçmişinden hesaplanır (`data/Listening.kt`), dışarı bir şey gitmez; aynı gün aynı kalır, ertesi gün değişir. Yeniler ve benzer sanatçılar Deezer'dan, yalnız sanatçı adıyla.
- **Kütüphane:** Şarkılar, Albümler, Sanatçılar, Listeler, Klasörler. En çok iki düzey derinlik. Her listenin başında adıyla yazan "Karışık çal".
- **Tam oynatıcı:** kare kapak (kırpılmaz), ad, ilerleme, önceki / çal / sonraki, altında en çok 4 ikincil eylem. Beğen ve listeye ekle kaydırmadan görünür.
- **Sıra:** Şimdi, Sıraya eklediklerin, {liste adı} listesinden. Üstte Sıra ve Geçmiş düğmeleri (0.60.0).

| Jest | Alan | Sonuç | Eşik | Varsayılan |
|---|---|---|---|---|
| Yön kilidi | Tüm kaydırmalar | 20 dp bekle, eksenden en çok 30° sapan harekete kilitle, çaprazda hiçbir şey yapma, bırakınca uygula | 20 dp | Hep |
| Yukarı kaydır ya da dokun | Mini oynatıcı | Tam ekran | %30 ya da hızlı fırlatma | Açık, kaydırma ayardan kapanır |
| Aşağı kaydır | Tam ekran | Mini oynatıcı | %25 ya da hızlı fırlatma | Açık, ayardan kapanır |
| Yatay kaydır | Tam ekran kapak | Önceki / sonraki, kapak parmakla gelir | %35 ya da hızlı fırlatma | Açık, ayardan kapanır |
| Yatay kaydır | Mini oynatıcı | Atla | %35 ya da hızlı fırlatma | Açık, ayardan kapanır (kapakla aynı ayar) |
| Sağa kaydır | Şarkı satırı | Sıraya ekle | %25, kenardan 32 dp ölü bölge | Açık, ayardan kapanır |
| Sola kaydır | Şarkı satırı | Beğen ya da geri al | %25, kenardan 32 dp ölü bölge | Açık, ayardan kapanır |
| Çift dokun sağ / sol | Tam ekran kapak | 5, 10, 15 ya da 30 sn ileri / geri | 320 ms | Açık, ayardan kapanır |
| Uzun bas | Şarkı satırı, Ana ekrandaki kapak | Şarkı paneli; çoklu seçim panelin içinde | 400 ms | Açık |

Dokunma alanı en az 48 dp, çal düğmesi 72 dp. Düğmeler arasında en az 8 dp tepkisiz boşluk. Titreşim yalnız sistem sabitleriyle; liste kaydırmada titreşim yok.

## 8. Görünüm

Seçilen görünüm `docs/tasarim.md` içinde: Kapak Rengi, koyu.

Yön: sade yüzey, tek ifadeli öğe. Rengi kapak verir; gürültüyü çal düğmesi dışında hiçbir şey yapmaz. Bu yönü değiştirmek istersen yalnız bu bölümü ve `ui/theme` paketini değiştir.

- Tema sistem ayarını izler; açık, koyu ve saf siyah seçenekleri var. Kapaktan gelen renkte metin karşıtlığı en az 4,5:1, tutmuyorsa tonu kaydır.
- Süre sayacı eş genişlikte rakamla yazılır, titremez.
- Oynatıcı stili seçimi kalıcıdır.

Hareket `ui/motion/Motion.kt` içinde tek yerde durur. Değerler Material 3 Expressive token'ları:

| Ad | Sönüm | Sertlik | Kullanım |
|---|---|---|---|
| fastSpatial | 0,6 | 800 | Çal düğmesi şekli, beğeni |
| defaultSpatial | 0,8 | 380 | Mini oynatıcı ↔ tam ekran |
| slowSpatial | 0,8 | 200 | Alt sayfa |
| pager (standart) | 0,9 | 700 | Kapak kaydırma |
| defaultEffects | 1,0 | 1600 | Solma, renk |

Geri: açık sayfa parmağı izler, küçülür, altında önceki sayfa belirir (`ui/PageStack.kt`). Bırakınca kayıp gider, vazgeçince yerine oturur. Sayfalar bir yığındır; zaten açık olan sayfa yeniden istenirse ona dönülür.

Açılış: sistemin açılış ekranındaki logo ile uygulamanınki aynı yerde ve boydadır (`ic_splash.xml`, `ui/onboarding/Intro.kt`). Kütüphane bu sırada altta okunur; hazır olsa da olmasa da en çok 2,5 saniye beklenir.

Akıcılık kuralları (24.12.2026, telefonda takılma görülünce):

- Telefona **release** APK kurulur (`assembleRelease`, aynı imza, küçültme kapalı). Debug sürümü Compose'u belirgin yavaşlatır.
- Geniş bulanıklık `lightBlur` ile dörtte bir boyda çizilir. Oynatıcı tam açıkken altındaki ekran çizilmez.
- Kapak geçişi resim yüklenmeden başlamaz ve geciken karede atlamaz.
- Açılış animasyonunun ilk yarısını sistem çizer (`ic_splash`, animasyonlu vektör); uygulama o sırada kurulur, en çok 1,8 saniye. İkinci yarı yalnız katman boyu ve saydamlığıdır.
- Uzaktaki söz satırlarının bulanıklığı basamaklıdır; her karede yeniden hesaplanmaz. Elle gezdikten sonra söylenen satıra kayarak dönülür (`glideStep`).
- Söz ekranının sıvı zemini sekizde bir boyda çizilir (`LiquidGround`). Vuruşlar `BeatSink` ile ses hoparlöre gitmeden okunur, ses değiştirilmez; yalnız söz ekranı açıkken ölçülür. Hassasiyet yüzde 25 ile başlar.
- Sözler satır başına bir yayla kayar (`LyricSprings`); hareket sürerken yeni satır gelirse yer ve hız korunur.
- Alttan açılan paneller `SongSheet` kullanır, çalan şarkının rengindedir; yarım açılma yoktur, boyları sonradan gelen veriye bağlı değildir.
- Mini oynatıcı ve gezinme içeriğin üstünde yüzer. Kaydırılan her ekran sonunda `LocalBottomSpace` kadar boşluk bırakır.

Kapak geçişi: şarkının son 5,5 saniyesinde sıradaki kapak konumla birlikte belirir (`CoverMix`); durdurunca durur, geri sarınca geri gider. Düğmeyle geçince aynı efekt kısa sürede tamamlanır, parmakla kaydırınca kapaklar yan yana kayar. Efektler AGSL gölgelendiricidir; CanvasKit ile bilgisayarda çizilerek denendi.

Mini oynatıcıdan tam ekrana geçiş parmağı izler, yarıda bırakılabilir ve geri jestiyle aynı ilerlemeyi kullanır. Sistem animasyonları kapalıysa hepsi 150 ms solmaya döner.

## 9. Hedefler

| Ölçü | Hedef |
|---|---|
| Soğuk açılıştan listeye | 1 sn altı |
| Dokunmadan sese (yerel) | 150 ms altı |
| Sonraki şarkıya geçiş | 100 ms altı |
| 5.000 şarkıda arama | 50 ms altı (şema masaüstünde 1 ms altında) |
| Ekran kapalı çalma | 2 saat kesintisiz |
| `fast` çözümleme | 6 sn altı |

## 10. Riskler

| Risk | İşaret | Plan |
|---|---|---|
| `visionos` yolu kapanır | `fast` başarı oranı düşer | `compat` zaten var; mod sırası ayardan değişir |
| Kütüphane güncellenmez | yt-dlp yeni Python ister | Chaquopy + yt-dlp + QuickJS; `YtDlpRunner` arayüzü bu yüzden ayrı |
| Samsung uygulamayı uyutur | Çalma ortasında kesinti | Kesinti algılanınca "Hiç uyumayan uygulamalar" ayarına götüren ipucu |
| Android 17 sesi susturur | `logcat` içinde `AudioHardening` | Bölüm 3 kuralları; `adb shell cmd audio set-enable-hardening throw` |
| API projesi kapatılır | 403 | Link yapıştırma ve yerel müzik etkilenmez |

## Eren'in 24.12.2026'da istedikleri (0.19.0)

- **Sekmeler:** Ana, Ara, Kitaplık. İndirilenler Kitaplık'ın bir bölümü; inerken orada şerit durur.
- **Karışımlar** (`DailyMixes`): "Sana özel" dinlediklerinden, "Kitaplığından" yıllar, zaman kapsülü, yarım saat, uzun yol gibi. "Keşfet" internetten: haftanın keşfi ve sanatçı radyoları Deezer'ın herkese açık radyo ucundan, yalnız sanatçı numarasıyla (`deezer/kesif-…`, `deezer/radio-…`).
- **Takip** (`followed_artists`): telefonda durur, bir yere gönderilmez; yeni yayınları Ana ekranda önde.
- **Liste aktarma** (`transfer/`): Deezer açık servisten; Spotify (gömülü oynatıcı sayfası, en çok 100 şarkı) ve Apple Music (liste sayfası) herkese açık sayfanın içindeki veriden. Resmî bir uç değildir, biçimi değişirse "metin ya da CSV" yolu kalır. Hesap, giriş ve çerez yok. Şarkılar önce telefonda, sonra Deezer'da aranır; emin olunmayan "bulunamadı" görünür.
- **Tasarlanan liste kapağı** (`ui/cover`): `playlists.cover_*`; çizim önizlemeyle aynı koddan 1080 piksel kaydedilir.
- **Tablet** (`ui/tablet`): kısa kenarı 600 dp ve üstü. Alt köşelerin birinde `ThumbTabs`, ötekinde `ThumbDial`; "Kadran solda" ayarı yer değiştirir. 
- **Widget'lar** (`widget/`): "Şimdi çalan" (dört biçim) ve "Hızlı çal". `RemoteViews` ile, yeni kütüphane yok. Çizimi `PlaybackService` tetikler; düğmeler `WidgetButtons`'a gelir.
- **Renk geçişleri** (`SHADE`): karışım algısal uzayda, bir tonun altında gürültüyle. Söz zemini ekranın kendi çözünürlüğünde çizilir; küçük çizilip büyütülünce kareler görünüyordu.
- **Şarkı geçişi** (`CoverMix`): iki kapak aynı sınırla ve toplanarak çizilir, 1,75 saniye. Bulanık zemin aynı değerden okur.

## Eren'in 24.12.2026'da istedikleri (0.20.0)

- **Yaklaştırıp paylaşma** (`share/`, `ui/share/`): uygulama ekrandayken yanına gelen telefon NFC ile bulunur. Okuyan telefon bir kez kullanılacak ağ adı, parola ve gizli değer verir (`ShareCard`); öteki kart gibi cevap verir (`ShareCardService`, yalnız uygulama ekrandayken). Dosyalar o telefonun kurduğu Wi-Fi Direct ağından gider (`WifiDirectLink`), modem ve internet kullanılmaz. Bağlanan iki taraf gizli değeri HMAC ile kanıtlar (`ShareTalk`).
  - Bir şey ancak bu telefonda "Al" denmişse ya da sorulup onaylanmışsa kaydedilir. Zaten olan şarkı yeniden gelmez. Çevrimiçi şarkının yalnız bilgisi gider.
  - Android'in kendi okuma düzeni kullanılır ki temassız ödeme bozulmasın; okuma ve kart olma yalnız Paylaş sayfası açıkken elle sıralanır.
  - Yön sezilmez: manyetik alandan yön denendi, Eren'in isteğiyle kaldırıldı. Animasyon ekranın ortasından açılır, sensör okunmaz.
  - İzin: `NEARBY_WIFI_DEVICES` ve `ACCESS_LOCAL_NETWORK` (Android 17'de yerel soket için), ilk buluşmada tek soru. Ayarlardan kapanır.
- **Otomatik güncelleme** (`update/`): GitHub'daki son yayın. Uygulama açılınca 12 saatte bir, arka planda günde bir ve yalnız Wi-Fi'de. Dosyanın SHA-256'sı, paket adı, sürüm kodu ve imzası denetlenir. İlk kurulumu kullanıcı onaylar; sonra uygulama ekranda değilken ve müzik çalmazken sorulmadan kurulur. Kapatılabilir. Kişisel hiçbir şey gönderilmez. Yayın etiketi `v0.20.0`, dosya `muzik-0.20.0.apk`; imza anahtarı değişirse güncelleme kurulmaz.
- **Mini oynatıcıyı kaydırma** (`MiniSwipe`): sola sonraki, sağa önceki şarkı. Çalıyorsa çalmaya, duruyorsa durmaya devam eder. Listenin ucunda esner, başa dönmez. Ayarlardan kapanır.

### Gece eklenenler (25.12.2026, yine 0.20.0)

- **Yedek** (`backup/`): Aşama 6'daki tanım. Tek JSON dosyası, sistemin dosya seçicisiyle. İçinde listeler, beğeniler, "bir daha çalma", geçmiş, elle düzenlenen adlar, takip ve `SettingsStore.PORTABLE`'daki ayarlar. Müzik, kapak ve anahtar yok. Geri yükleme yalnız ekler; iki kez yüklenince çoğalmaz.
- **Eşitleyici** (`EqualizerProcessor`): Android'in ekolayzırı telefondan telefona değiştiği için hesap uygulamada. Kapalıyken örnekler hiç değişmeden geçer. Yükseltilen bant taşmasın diye bütün ses o kadar kısılır.
- **Çalma hızı:** kalıcı değildir, servis kapanınca 1 olur.
- **Kopya şarkılar** (`Twins`): ad ve sanatçı aynı, süre 2,5 saniye yakın. Dosyayı Android'in kendi onay penceresi siler; sonra listeler ve geçmiş kalan şarkıya geçer (`CareDao.merge`).
- **Elle düzenleme:** `user_edited = 1`; tarama ve etiket tamamlama o şarkıya bir daha dokunmaz. Dosyaya yazılmaz.
- **Söz dosyası:** .lrc alma ve verme. Kaydırılmış zaman dosyaya işlenir.
- **Sözlerde arama:** en az 4 harf; sözcük başından eşleşir.
- **Akıllı listeler** (`CollectionType.SMART`): sorgudur, veritabanında satırı yoktur.
- **Ayarlar** sekiz bölüme ayrıldı, her biri kendi sayfasında.

## Eren'in 25.12.2026'da istedikleri (0.21.0)

- **Kayıpsız indirme** (`DownloadQuality.LOSSLESS`, `ArchiveLossless`): en üstteki seçenek. Önce Internet Archive'da gerçek FLAC aranır, yoksa Opus iner. YouTube sesi FLAC'e çevrilmez.
  - Yalnız arşivin denetlediği `netlabels` ve (canlı kayıt isteniyorsa) `etree` koleksiyonları. Herkesin yükleyebildiği yerde "Creative Commons" etiketi kanıt sayılmaz: denemede telifli bir albümün sahte lisanslı sürümü çıktı.
  - Ad ve sanatçı aynı, süre 2,5 saniye yakın olmalı; remix, canlı ve parantezli başka sürümler alınmaz. SHA-1 tutmazsa dosya kullanılmaz.
  - Dışarı giden: şarkı, sanatçı ve albüm adı.
- **Söz dosyaları** (`LyricsFolder`): bulunan söz şarkının klasörüne aynı adla `.lrc` olarak yazılır (indirilenlerde `Music/Muzik`). Android o klasöre koydurmazsa `Documents/Muzik`. Yalnız kendi yazdığı dosya güncellenir, hiçbir dosya silinmez. Ayarlardan kapanır.

## Kendi indirme kaynakların (0.22.0, 25.12.2026)

- `OwnSources`: Subsonic uyumlu müzik sunucusu ya da dosyalarını listeleyen web klasörü. Her indirmede sıra: kendi kaynakları, sonra (Kayıpsız seçiliyse) Internet Archive, sonra YouTube.
- Belirli hizmetlere özel ekleme yoktur; şifreli yayın çözen kaynak eklenmez.
- Kaynak çalıştığı görülmeden kaydedilmez. Parola Android Keystore ile şifreli durur, yedeğe girmez. Subsonic'te parola yerine tuzlu özeti gider (protokol gereği adreste); web klasöründe `Authorization` başlığı, yönlendirme izlenmez.
- Şifresiz `http` yalnız ev ağı ve özel ağ adreslerine (`Http.isHome`). Bunun için `network_security.xml` açık bırakıldı, denetim kodda.
- Ulaşılamayan kaynağa 5 dakika bakılmaz.

## DJ (0.23.0, 25.12.2026)

`dj/`: `DjBrain` neyin çalınacağını seçer (Android'i ve interneti bilmez), `Dj` oturumu yürütür, `DjLibrary` kitaplığı ve kataloğu bağlar, `DjVoice` konuşur, `DjLines` cümleleri kurar.

- **Bölümler** dörder şarkıdır: bu saatlerde dinlenenler, elden düşmeyenler, özlenenler, tek sanatçı, beğenilenler, hiç çalınmayanlar, bir on yıl, keşif, yeni çıkanlar, istek. Aynı tür art arda gelmez.
- **Tür seçimi** Thompson örneklemesidir: bitirilen şarkı türünün puanını artırır, yarım dakikadan önce geçilen düşürür. Tutan tür sık gelir, ötekiler yine de ara sıra denenir. Puanlar eskidikçe unutulur.
- **Şarkı seçimi:** 30 günde yarılanan puan, beğeni, sanatçının puanı ve biraz şans. Dinlenen şarkı 1, 3, 7 ya da 14 gün, atlanan 14 gün dinlenir. Aynı oturumda şarkı tekrar etmez.
- **Canlı uyum:** iki şarkı üst üste atlanırsa bölüm değişir. Hiç açılamayan şarkı ve duraklatılan süre sayılmaz.
- **Ağ:** yalnız keşif, yeni çıkanlar ve kitaplıkta olmayan istek internete çıkar. Bağlantı yoksa ya da 12 saniyede gelmezse yerel bölümle sürer; uçak modunda DJ çalışır.
- **Söz:** yalnız bilinen gerçekler söylenir, dil modeli yoktur. Ses telefonda üretilir: istenirse indirilen doğal ses (0.33.0), yoksa telefonun internetsiz Türkçe sesi. Konuşurken müzik kısılır; uyku zamanlayıcının kısması bozulmaz.
- Sıraya `QueueEngine.extend` ile eklenir: çalan ve elle eklenen şarkılar kalır. Dokunulan şarkı yine kendi listesini açar ve DJ biter.
- Başka uygulamadan alınmış hazır öneri verisi yoktur; geçmiş telefondan çıkmaz. Katalog yalnız sevilen sanatçıların adını görür (ana ekran rafları gibi).

## Ses zenginleştirme (0.23.0)

`Treble` ve `TrebleProcessor`: kayıplı sıkıştırmanın düz kestiği tizleri tamamlar. Kesik, dosyanın adından değil sesin tayfından bulunur; yoksa örnekler hiç değişmeden geçer. Kesiğin altındaki bant tek yan bant kaydırmayla yukarı taşınır, bu yüzden vuruşlarla birlikte yükselip alçalır ve yeni bozulma üretmez. Yüksekliği şarkının oktav başına eğiminden hesaplanır ve yapay durmasın diye 1,5 dB altında tutulur. Kaybolan bilgi geri gelmez, benzeri üretilir. Sony'nin DSEE'si değildir, aynı işi yapan kendi hesabımızdır.

## Katlanabilir ekran (0.24.0, 25.12.2026)

`TabletShape.of` ekranın ölçüsüne ve kıvrımın durumuna göre seçer. Kıvrım Compose'un kendi `mediaQuery` özelliğinden okunur, yeni kütüphane yok (deneysel; `MuzikApp` içinde açılır).

- **Kapalı:** telefon düzeni.
- **Açık (`BOOK`):** kareye yakın ve en az 660 dp geniş ekran. Kıvrımın iki yanında telefon genişliğinde iki sayfa: bir yanda sayfalar, ötekinde oynatıcı. Sekmeler ve kadran dış alt köşelerde. Alttan açılan paneller kıvrımı kesmez, parmağın son dokunduğu yanda açılır.
- **Masada yarı açık (`TABLETOP`):** üst yarı bakmak, alt yarı dokunmak için; şarkı çalıyorsa oynatıcı yayılır (0.44.0).
- **Kapaklı telefon yarı açık:** oynatıcıda kapak kıvrımın üstünde, ad ve düğmeler altında.
- Katlarken ekran baştan kurulmaz (`configChanges`); sözler açıkken kapatılırsa dış ekranda sürer.
- Onay pencereleri (`AlertDialog`) ekranın ortasındadır, kıvrımın üstüne gelebilir.

## Eşit ses (0.25.0, 25.12.2026)

- **Ölçüm** ITU-R BS.1770 ile (`LoudnessMeter`), sonuç `songs.lufs` ve `songs.peak_db` içinde; şema değişmedi. Dosya değişince silinir. Ölçülemeyen dosya -70 alır ve sesi değiştirilmez.
- **Ne zaman** (`SoundScan`): çalan ve sonraki iki şarkı hemen, kalanlar günde bir şarjdayken, ya da "Şimdi ölç" ile. Dosya telefonun kendi çözücüsüyle okunur; yazılmaz, internete çıkılmaz. Eski plandaki ffmpeg süreci yerine bu kullanıldı: `content://` adresini doğrudan okur.
- **Çevrimiçi şarkının** dosyası yoktur; baştan sona bir kez çalınca `LevelProcessor` ölçer. O zamana dek kitaplığın ortancası kadar alçaltılır, yükseltilmez.
- **Hedef** -14 LUFS (Kısık -19, Yüksek -11, Kapalı). Yükseltirken en yüksek örnek -1 dB'yi geçmez; sıkıştırma ve sınırlayıcı yoktur.
- **Albüm** karıştırmasız çalınıyorsa bütün şarkıları tek kazanç alır.
- **Tam sınırda:** ses hoparlöre gitmeden yarım saniye önce işlendiği için ekrandaki şarkı değişimi beklenmez. `SongRenderer` akışın hangi şarkıya ait olduğunu, `SongSink` ilk örneğinin geldiğini bildirir. Çalan şarkının kazancı sonradan öğrenilirse saniyede 4 dB ile kayar.
- Sesli zincir: eşit ses, zenginleştirme, ekolayzır.

## 0.25.1 düzeltmeleri (25.12.2026)

- **Son kullanılanlardan silinince** çalma durur ve servis kapanır (Eren istedi); kaldığı yer kaydedilir.
- **Oynatıcı düğmeleri** her şarkıda aynı yerdedir: ad hep tek satırdır, sığmayan kayarak okunur (`RunningTitle`). İkinci satır yukarı taşınca canlı söz satırına ve "Karıştırılıyor"a biniyordu.
- **Büyük ekranın oynatıcı paneli** telefondakiyle aynı kapağı kullanır (`MixingCovers`): kapak panele erir, şarkı değişince biri ötekine karışır.
- **Yaklaştırıp paylaşma** Eren'in denemesinde çalışmadı. Bulunan hatalar: Paylaş sayfasında okuma modu konuşmanın ortasında kapanabiliyordu; ağı kuran taraf adres gelmeden dinlemeye kalkıp vazgeçiyordu; katılan tarafın ilk başarısız denemesi Android'de iki dakika açık kalıp yenilerini engelliyordu. Karşıdaki telefon cevap vermezse artık sebebi yazılır.
- **Kodla paylaşma:** NFC'nin düğme karşılığı. Biri 8 harfli kodu gösterir, öteki yazar; ağ adı, parola ve gizli değer koddan yavaş bir hesapla (PBKDF2, 150.000 tur) çıkar, kod gönderilmez. Telefonlar adlarını bağlanınca söyler (`ShareMessage.Me`).

## DJ geçişi (0.26.0, 25.12.2026)

Biten şarkı sıradakine karışır (`mix/`, `player/MixProcessor`). Ayar: Kapalı, DJ'de (varsayılan), Her zaman.

- **Tek oynatıcı.** İkinci bir ExoPlayer yok; bildirim, sıra, sayaçlar ve kulaklık düğmeleri tek şarkı görür. Karışım önceden hazırlanır (`MixDirector`, `MixRender`), oynatıcının ses zincirinde gidenin örneklerinin yerine verilir. Hazır değilse ya da bir şey tutmazsa şarkılar her zamanki gibi art arda çalar.
- **Ölçüm** (`RhythmMeter`): eşit sesle aynı okumada, saniyede yüz tayf. Baştaki ve sondaki 50 saniyenin temposu ve vuruşları sabit aralıklı ızgarayla, ölçü başı bas vuruşlarından, ton Krumhansl profilleriyle bulunur. Şarkının ses başlangıcı, sonu ve dolu bölümü de. Sonuç `song_shapes` tablosunda (şema 8).
- **Plan ve karışımın sesi** 0.35.0’da baştan yazıldı; aşağıdaki "0.35.0" bölümüne bak.
- **Yer:** karışımı hazırlayan çözücü ile oynatıcınınki aynı örnekten başlamayabilir. İki tarafta da yer, karışımdan önceki 85 milisaniyelik ses karşılaştırılarak örneği örneğine bulunur; benzemiyorsa karıştırılmaz.
- **Süre:** gidenin atılan sonu ve gelenin karışımda çalınmış başı konuma eklenir (`MixChain`), ekrandaki süre ve sözler doğru kalır. Karışım sürerken "sonraki" denirse gelen başa dönmez.
- **Biçim:** geçiş açıkken bütün ses 48 kHz iki kanala getirilir (`Resampler`), yoksa Android şarkı arasında çıkışı yeniden kurar. 48 kHz üstü dosya düşürülmez, geçişe de girmez. Bu sırada ses kuyruğu bir saniyedir; ekolayzır bir saniye geç duyulur.
- **Karışmaz:** sırayla çalan albüm, tek şarkı tekrarı, çevrimiçi şarkı, 40 saniyeden kısa şarkı, "şarkı bitince uyu".

## Tablet (0.26.0)

Eren'in isteği: katlanabilirdeki gibi yan yana iki eşit sayfa, ama sekmeler yanda (`TabletShape.WIDE`, 780 dp ve üstü; yatay da dik de). Daha dar dik tablette iki sayfa sığmaz, oynatıcı altta bant kalır.

0.31.0: paneller saatin altında başlar (`topInset`), sekmelerle birlikte görev çubuğunun üstünde aynı çizgide biter (`bottomInset`). Panel 500 dp ve genişse ad, süre ve üç nokta kadranın yanına iner, kapak büyür. Kadranın uçtaki düğmeleri panelin iki kenarına, çal düğmesiyle aynı uzaklıktadır (`FIRST` 12 derece).

## Yayın (25.12.2026)

`.github/workflows/yayin.yml`: `main`e giren sürüm numarasının GitHub'da APK'sı yoksa testleri çalıştırır, derler, imzalar ve yayınlar. İmza anahtarı deponun `MUZIK_ANAHTAR` gizli değerindedir, git'e girmez. Anahtar yoksa ya da imza telefondakiyle aynı değilse yayın durur. Yeni sürümde `versionCode`, `versionName` ve `docs/surum-notlari.md` değişir.

## Katlanabilir geçişi (0.27.0, 25.12.2026)

Eren beş seçenekten "Plak"ı seçti. `ui/tablet/Unfold.kt`: düzen değişince (`TabletShape`) çalan kapak eski yerinden yenisine iki tam tur dönerek uçar, 1 saniye.

- Yerler `CoverSpot` olarak dp tutulur, çünkü iki ekranın yoğunluğu farklı olabilir. Telefonda mini oynatıcının ya da tam ekranın kapağı, büyük ekranda paneldeki kapak.
- Açılınca panel kapağın çevresinden daire olarak açılır, kapanınca kapak mini oynatıcıya iner; oradaki kapak o ana kadar gizlidir.
- Sayfa `movableContentOf` ile taşınır: kaydırma yeri korunur.
- Sözler açıkken kapanırsa ya da şarkı yoksa kapak uçmaz. Sistem animasyonları kapalıysa geçiş yoktur.
- `configChanges` içine `density`, `touchscreen` ve `colorMode` eklendi; iki ekran arasında etkinlik yeniden kurulmaz.

## 0.27.0'da değişenler (25.12.2026)

- **DJ geçişi varsayılan olarak her listede açık** (`MixMode.ALWAYS`); sırayla çalan albüm hariç.
- **Çevrimiçi şarkı da ölçülür ve karışır**, ancak tamamı dinlenirken önbelleğe indiyse (`SavedAudio`, `PlaybackSources`). Çözücü ağa çıkmaz. Çalan şarkıda 12 saniye kalınınca sıradaki baştan sona önden iner; bu, zaten çalacak şarkının verisidir, atlanırsa boşa gitmiş olur. Çalan şarkı ileri sarıldıysa önbelleği delik kalır ve o geçiş yapılmaz.
- **Çeviri yalnız istenen şarkıda** (`TranslationTurn`). Ayar yalnız eski çevirilerin görünmesini belirler; telefonun yaptığı çeviri de kendiliğinden DeepL ile yenilenmez.
- **Liste taşıma:** Spotify'ın herkese açık liste sayfası en çok 100 şarkı verir. Sayfanın içindeki geçici erişim anahtarıyla kalanını istemek bilerek yapılmadı. Bunun yerine masaüstü uygulamasından kopyalanan şarkı bağlantıları okunur: her biri için herkese açık 4 KB'lık gömme sayfası, dörder dörder; en çok 3000. Birden çok liste bağlantısı tek listede toplanır.
- **DJ'in görünümü** (Eren altı seçenekten "Renk ufku"nu seçti): `DjHorizon`, nesnesiz ışık. Kapağın renkleri üstten geceye karışır; her sözcük ufku dalgalandırır. Ana ekrandaki kartta aynı gölgelendirici bütün alanı kaplar (`edge = 2`). Ayarlar ve istek kendi panelinde.
- **DJ'in sözleri** `dj_*` dizilerinde, 21 grupta 160 söz. Yalnız bilinen gerçek söylenir. `DjLines` onları karılmış deste gibi çeker: hepsi söylenmeden hiçbiri yinelenmez.
- **Canlı söz satırı** (`LiveLyric`, ayar `lyric_line`): kapağın zemine eridiği yerde durur, düzeni itmez.

## Bulanık cam (0.28.0, 25.12.2026)

Eren yirmi seçenekten on ikisini seçti (1, 2, 3, 4, 5, 7, 12, 13, 15, 16, 17, 18). Kütüphane yok; `ui/components/Glass.kt`.

- **`Glass`:** altında çizilmiş olanı bulanıklaştırır. `RenderNode.setBackdropRenderEffect` yalnız **Android 17.2**'de var (`SDK_INT_FULL`); lint yakaladı. İlk Android 17'de sayfanın içeriği bir katmana da kaydedilir (`Backdrop`, `feeds`), cam o katmanın bulanık kopyasını çizer. `backdrop` verilmeyen cam ilk Android 17'de yalnız yarı saydamdır.
- **`Haze`:** bir kenara doğru artan bulanıklık, iki geçişli AGSL. Alt gezinme, ana ekran başlığı ve sanatçı üst çubuğu. Sözlerin iki kenarı aynı gölgelendiriciyi içerik etkisi olarak kullanır (`edgeHaze`).
- **`Depth` / `sinks`:** paneller ayrı penceredir ve arkadaki pencereyi okuyamaz; pencereler arası blur da her telefonda açık değildir. Bu yüzden panel açıkken uygulamanın kendi ekranı bulanıklaştırılır, panel yarı saydamdır.
- **`FloatingBars`:** 0.29.1'de sadeleşti (Eren istedi). Kaydırınca küçülme ve sekme adları kalktı: gezinme hep ortada yüzen, yalnız simgeli cam hap; mini oynatıcı üstünde hep ekran enince, 54 dp. Yalnız telefonda.
- **`HeldSong`:** şarkı satırına basılı tutunca satır net kalır, sık kullanılanlar altında açılır; "Bütün seçenekler" eski paneli açar. Aynı menüye üç noktadan da ulaşılır.
- **`QuickActions`:** gezinmenin sağında ayrık artı düğmesi, bütün sayfalarda: hepsini karıştır, DJ, mix ve paylaş.
- **Yenilikler (`News`, `NewsScreen`):** her yeniliğin geldiği sürüm kodu vardır; `news_seen` ayarından yenileri açılışta bir kez gösterilir. İlk kurulumda karşılamanın arkasından hepsi gelir. Yeni özellikte `News`'a bir satır ve canlı örneği eklenir. Ayarlar, Görünüm'den yeniden açılır.

## 0.28.1 (25.12.2026)

- **Açık motor (`HotEngine`):** yt-dlp her çağrıda baştan başlatılmaz. Tek python süreci açık kalır; arama ve Hızlı moddaki ses adresi ona satır satır (JSON) sorulur, işler kendi ipliğinde yan yana çalışır, kurulu `YoutubeDL` nesnesi sonraki işe kalır. Her işten önce bellekteki çerezler silinir. On dakika iş gelmezse kapanır. Açılamazsa ya da ölürse iş eski yolla, ayrı süreçte yapılır. İndirme, Uyumlu mod ve ölçüm hep ayrı süreçtedir, çünkü iptal edilince öldürülmeleri gerekir. Bilgisayarda ölçüm: çağrı başına 0,7 saniyeden 0,01 saniyeye.
- **Bekleme:** adres ve video arama artık yalnız aynı şarkı için sıraya girer. Sıradaki iki çevrimiçi şarkının adresi çalan açıldıktan 1,2 saniye sonra bulunur (`PlaybackSources.ahead`). Kitaplıkta çevrimiçi şarkı varsa motor uygulama açılınca hazırlanır. Oynatıcı yarım saniyelik ses gelince başlar.
- **Otomatik güncelleme:** GitHub dosya adresini hesabın yazıldığı gibi (`Erenkng/Cozy-area`) verir; karşılaştırma artık büyük küçük harf ayırmaz. 0.28.0 ve öncesi yeni sürümü hiç tanımaz. Bakma aralığı üç saat. Mobil veride bulunan sürüm ana ekranda "İndir" ile gösterilir (`UpdateState.Found`).
- **Mini oynatıcı:** zemini sözlerin sıvısıdır (`Liquid`).

## 0.29.0 (25.12.2026)

- **Karışımdan sonraki sessizlik:** karışım bitince gidenin kalanı ve gelenin çalınmış başı (yarım dakikaya varır) bir çırpıda atılıyordu; Media3 çıkış doluyken yarım saniyeyi aşan aralarla uyandığı için çözücü yetişemiyor, ses boşalıyordu. Artık atma karışımın ikinci yarısında, ses sürerken yapılır: `MixProcessor` çıkışa yalnız duyulan kadar kare verir, girişi çözücünün hızında tüketir; `SongRenderer` o sırada 10 ms'de bir uyanır. Çalan şarkı da karışımın ortasında gelene döner. Bilgisayarda altı kat hızlı çözücüyle ölçüm: 2,8 saniyelik boşluktan 0'a.
- **"Karıştırılıyor"** (`Mixing`, `MixingLine`): işlemci karışımın başladığını bildirir, ne kadarının geçtiği duyulan konumdan hesaplanır, çünkü ses çıkışta bir saniyeyi aşkın bekler. Oynatıcı, sözler, mini oynatıcı, DJ ve tablet aynı `LocalMixing`'i okur. DJ karışım bitmeden konuşmaz.
- **Mix** (`radio/`): `Radio` oturumu yürütür (dj gibi, Android'i bilmez), `RadioPick` şarkıları seçer, `RadioLibrary` YouTube'a bağlar. Şarkıdan mix YouTube'un kendi mix'idir (`list=RD<video>`), türden mix adı uyan dört listenin harmanıdır; ikisi de motorla, girişsiz okunur. Sıranın bağlamı `radio`; sonda üç şarkı kalınca uzar. Bu, `dj` gibi, oynatma servisinden ağa çıkan bir istisnadır ve yalnız bu bağlamda çalışır. İnternet yoksa mix uzamaz, eldekiler çalar.
- **YouTube listeleri** aramada ve Mix sayfasında; `results?...&sp=` listeler süzgeciyle, anahtarsız.
- **Akıcılık:** `FullPlayer` şarkı varsa uygulama açıldıktan 1,2 saniye sonra kurulur ama yerleştirilmez; kapalıyken saatleri durur. Panel açılınca arkası altıda bir boyda, sabit yarıçapla bulanıklaşır ve aslı çizilmez. Cam kopyaları dörtte bir boydadır. Mini oynatıcının sıvısı saniyede yaklaşık 30 kez çizilir. `src/main/baselineProfiles`: telefon uygulamanın kodunu önden derler (kurulumdan sonra, telefon boştayken).
- **Ana ekrandan "Devam et / Şimdi çalıyor" kartı kaldırıldı** (Eren istedi): mini oynatıcı aynı şeyi gösteriyor.
- **Dokundurma:** ışık üst kenarda birikir, ekran oraya çekilip bırakılınca dalga iner, zemin onun ardından açılır. Plaklar birbirinin çevresinde dönerek gelir, sıvıları birleşir.

## 0.29.1 (25.12.2026)

- **Alt çubuk:** bkz. `FloatingBars`. `nav_labels` ve `floating_bar` ayarları kalktı; eski yedekteki değerleri yok sayılır.
- **Dokundurma ışığı** iki kat yavaşladı (3,8 saniye). İzin verilmişse bağlantı animasyonu beklemeden kurulur; plaklar yan yana gelmeden kenetlenmez.

## 0.30.0 (25.12.2026)

- **Android Auto (`car/`):** araçta ekranı Android Auto çizer; uygulama ağaç, resim ve düğme verir. Dört sekme: Ana (DJ, hepsini karıştır, çalandan mix, karışımlar, son çalınanlar), Mix (türler), Listeler, Kitaplık. Yeni kütüphane yok, `MediaLibrarySession.Callback` yeter.
  - **Resimler (`CarArt`):** telefondaki kartların dili, 512 pikselde dosyaya çizilir (`cache/oto`). `FileProvider` ile yalnız araca, tek tek ve okumaya açılır; kapaklar da öyle.
  - **Çalma:** liste ya da şarkı `onSetMediaItems` içinde `PlayerConnection.arrange` ile kurulur, `onPlaybackResumption` gibi oynatıcıya doğrudan yüklenir. DJ ve mix kendi sırasını kurar, orada bilerek hata döner; Media3 bunu yok sayar.
  - **Kim okuyabilir:** servis dışa açık olduğu için kitaplığı yalnız Android Auto, araca gömülü medya ekranı, sesli yardımcı ve uygulamanın kendisi okur (`PlaybackService.reads`). Başka uygulama kökü bile alamaz.
  - **Düğmeler:** araç bağlıyken kalbin yanına mix (DJ'de "havayı değiştir") ve karıştırma gelir; bildirimde de görünür.
  - **Ses:** "… çal" sırayla kendi listelerinde, sanatçılarda, şarkılarda aranır; telefonda yoksa YouTube'dan mix. Boş söz kitaplığı karıştırır.
  - **Kısıt:** Android Auto mağazadan gelmeyen uygulamayı gizler; bir kez geliştirici ayarlarından "Bilinmeyen kaynaklar" açılmalı. Adımlar Ayarlar, Diğer'de. Araçta sıra ekranı yok: Media3 bin şarkılık sırayı resimleriyle taşırken ana iş parçacığını bekletiyor.
- **Buluşma ekranı** baştan: `AURA` iki rengin dönen bulutu (yarım boyda çizilir), `LIQUID_PAIR` yivli renkli plaklar ve onları saran cam sıvı; hepsi tek gölgelendiricide. Karşının plağı üstten damla gibi kopar, bir tur dönüp birleşirler (4,3 sn). Yazılar sırayla netleşir. Kapanış açılışın tersidir.

## 0.30.1 (25.12.2026)

- **Bildirimler** alt çubuklardan sonra çizilir: çubukların bulanıklığı 44 dp yukarı taşar ve sayfanın kopyasını çizer, altta kalan örtülür.
- **`sinks`:** panel açılınca arkadaki ekranın bulanık resmi bir kez alınır, panel açık kaldıkça yenilenmez. Arkada akan saatler (`rememberCoverClock`, `rememberBeatFlow`, sözlerin kare döngüsü) `Depth.clear()` ile bekler. Kapanırken altta canlı ekran belirir.
- **`WaitingRing`** belirsiz beklemenin tek görünümüdür; Material'ın halkası kullanılmaz. **`glass(shape, ink)`** köşeleri birbirinden farklı camlar içindir.
- Ayarlardaki dil adları ve sayımı arka planda hazırlanır.
- **Sayfalar sekme başına tutulur** (`PageStacks`); aynı sekmeye yeniden basmak yığını boşaltır.
- **Sayfa geçişi:** yeni sayfa kurulduktan iki kare sonra kayar; kayan sayfa `CompositingStrategy.Offscreen` ile tek resimdir, alttaki sayfanın bulanıklığı bir kez alınan küçük resimdir. Sayfa renkleri (`rememberListColors`) saklanır ve ilk gelişte akmadan yerine oturur. `rememberCoverShade` ve gezinmenin rengi çizerken okunur; şarkı değişince ekran yeniden kurulmaz.

## 0.49.0: büyük ekranın beş düzeni (28.12.2026)

Eren katlanabilirin (örnek telefon Honor Magic V6) ve tabletin baştan tasarlanmasını, şimdiki açılışın "oyuncak gibi" olduğunu söyledi. Dokuz taslak çizildi, ayrı bir göz beşini geçirdi; beşi de uygulamada, seçim kullanıcının (`LargeLook`). Güncellemeden sonra büyük ekranda ilk açılışta sorulur (`LookQuestion`), Yenilikler'de gösterilir, Ayarlar > Görünüm'den değişir. **Bu bölüm, aşağıdaki eski tablet ve katlanabilir anlatımlarının (kadran, dönen plak, kıvrım ışığı, yayılma) yerine geçer; o kod silindi.** "Kadran solda" ayarı kadranla birlikte kalktı.

- **Parçalar ve düzen ayrıdır** (`ui/tablet/looks`): `LookParts` sayfayı, kapağı, sözleri, sırayı ve düğmeleri taşır; düzen yalnız yer verir. Böylece hiçbir düzende özellik eksilmez: dışarıda kalan her şey `MoreKey` menüsündedir.
  - `PagesLook` (Yan yana sayfalar): tek şerit; geldiğin sayfa, açtığın sayfa, oynatıcı, sözler, sıra. `PageStack` iki sayfayı birden gösterir (`PagePair`); soldakine dokununca açılan, sağdakinin yerine gelir.
  - `SleeveLook` (Tam kapak): kapak ekranın tamamı, gezinirken alttan 200 dp. Kapak en çok pikselinin 2,2 katına büyür, az pikselli olan kenarından erir.
  - `RowLook` (Açılan satır): çalan şarkı listenin açık satırı, yeri hep aynı.
  - `EveningLook` (Akşam planı): sıra saatle, tepede bitiş saati; saatin eki `clockEnding`.
  - `RulerLook` (Cetvel): dalga `SongPeaks` ile dosyadan bir kez hesaplanır, önbellekte durur. Hesaplanmadıysa ya da şarkı çevrimiçiyse uydurulmaz, düz çentik çizilir.
  - Masada yarı katlıyken hepsi `Desk`: üstte kapak ve sözler, altta iri düğmeler.
- **Açılış** (`Opening`): her düzen 0-1 arası tek bir payın işlevidir. Menteşe açısı (`TYPE_HINGE_ANGLE`) varsa el izlenir: durunca durur, geri dönünce geri gelir, 300 ms beklenince yerine oturur (`HingePace`, `Follow`; hedefi geçmez). Açıyı vermeyen ya da 0-90-180 diye kaba veren telefonda 520 ms'lik saat oynatır. Dış ekranda kapanış animasyonu yoktur: sistem ekranı değiştirir, telefon düzeni ilk karede tamdır.
- **Yasaklar:** dönme, halka, kıvrım ışığı, zıplama, daireyle açılma, sırayla beliren parçalar.

## 0.48.0: her kulaklığın kendi sesi, tam ekran Yenilikler (28.12.2026)

**Her kulaklığın kendi sesi** (`DeviceBook`, `DeviceSounds`)

- Aygıt, Android'in verdiği ad ve türdür (`getAudioDevicesForAttributes`); adresi okunmaz. En çok 20 aygıt hatırlanır.
- Geçerli ekolayzır ve kulak testi yine `sound` ve `hearing` anahtarlarında durur. Aygıt değişince ikisi tek yazmada eskisinin kaydına konur, yenisininki yerine gelir (`moveDevice`).
- Yeni aygıt o anki ekolayzırla başlar; kulak testi taşınmaz, çünkü ölçüm kulaklığın kendisine de bağlıdır.
- DataStore her yazmada bütün ayarları yeniden verir. Taşıma bu yüzden `distinctUntilChanged` arkasındadır (`moves`): ilk hali kendi yazdığını duyup durmadan yazıyordu.
- Aygıt kayıtları yedeğe girmez (içinde kulak testi var); yalnız aç kapa girer.

**Yenilikler** (`NewsScreen`, `NewsStage`, `NewsLatest`)

- Gösteri sürerken sistem çubukları gizlenir (`HidesBars`), bitince geri gelir; boşlukları yine ayrılır ki bir şey sıçramasın.
- Bütün sayfaların arkasında tek bir akan zemin (`NewsGround`) kaydırdıkça renk değiştirir. Telefonda sahne ekranı doldurur, maddeler "Ayrıntılar"ın içindedir; yatay tablette ve masa modunda maddeler hep görünür.
**Oda taklidinin hesabı** (`RoomAcoustics`, `RoomSound`)

Eren "gerçeğe yakın, matematiksel, bilimsel" dedi; 0.46.0'ın elle ayarlı yankısı kalktı. Her yer bir ölçü ve malzeme listesidir (`RoomSpec`), ses bunlardan çıkar:

- **Malzeme:** yüzeylerin 125-8000 Hz arası ölçülmüş yutma katsayıları; Vorländer'in *Auralization* kitabındaki tablo, Pyroomacoustics'in açık veri dosyasından.
- **Hava:** ISO 9613-1, 20 °C ve %50 nem. Büyük yerde tizin önce sönmesi buradan gelir.
- **İlk yansımalar:** üç boyutlu görüntü kaynağı (Allen ve Berkley 1979). Her yansımanın gücü dokuz bantta, gecikmesi örneğin altında hesaplanır.
- **Yankı:** hoparlörden çıkan 3000 ses ışını izlenir (`RoomFading`); çarptığı yüzeyde yutulur, pürüzlüde Lambert yasasıyla saçılır. Çıkan eğriye göre dağınık yankı üretilir. Sabine ve Eyring bilerek kullanılmadı: dolu salon gibi yutması tek yanda toplanan yerde süreyi yanlış bulurlar.
- **Yansımadan yankıya geçiş:** yaklaşık √V ms (Polack). İki parçanın enerjisi toplamda ışın izlemenin verdiğine eşittir.
- **Rezonanslar:** Schroeder sınırının altında küçük oda, dalga denkleminin dikdörtgen odadaki çözümüyle çalar; bas bu yüzden köşede güçlü, ortada zayıftır.
- **Kafa:** iki kulağa varış farkı Woodworth, gölge Brown ve Duda (1998). Dağınık yankıda iki kulağın benzerliği sin(kd)/kd. Kulak kepçesi yoktur, bu yüzden yukarı ile aşağı ayırt edilmez.
- **Çalma:** cevap üç boyda parçayla çarpılır (256, 2048, 16384 örnek). Hazırlık arka plandadır, ses beklemez; taşınınca yalnız ilk yansımalar yenilenir.

Denetim: aynı odalar bağımsız Pyroomacoustics 0.11.1 ile (görüntü kaynağı ve ışın izleme) çözüldü. Sönme süresi 500-2000 Hz'de banyo, oturma odası, araba, kulüp ve kubbede genellikle %15 içinde; konser salonunda onunki %15-40 uzun çıktı, tek dinleme noktasında sonuç da oynuyor. Dolu Viyana Musikverein'de ölçülen 2,0 saniyeye (Beranek) göre salonun eşyası ayarlandı. Öteki yerlerin eşya miktarı ve pürüzü tahmindir, belirli bir gerçek mekânın ölçümü değildir.

**Oda değişirken ses** (0.49.1; `RoomSound`, `RoomChangeTest`)

Eren "geçişte ses çok patlıyor" dedi. Ölçüldü: yeni odanın ses ayarı eski odanın süren yankısıyla çarpılıyordu, geçişte 6,7 dB sıçrıyordu; küçük odanın bası da sesi tavana dayayıp kesiyordu (arabada, köşede örneklerin %70'i).

- Her oda kendi ses ayarıyla erir (`RoomKernel.level` çekirdekle gider). Doğrudan sesin gecikmesi kaydırılmaz, eskisinden yenisine erir.
- `SameLoudness`: çıkan ses girenle aynı yükseklikte tutulur; çabuk kısılır, ağır açılır.
- `PeakLimiter`: tepeyi 5 ms önceden görüp yumuşakça kısar, kesmez. Kulak düzeltmesi de bunu kullanır; kesen `limit` kalktı.
- Küçük odanın rezonansı en çok 0,45 saniyede söner; malzeme tabloları en derin basın yutulmasını eksik verir. Banyoda perdenin payı arttı.
- Sonuç: 90 geçişin en kötüsü iki odanın yükseğinden 1,6 dB fazla, tavanda kesilen örnek yok.

**Oda ve DJ geçişi:** oda açıkken şarkılar karışmaz (`PlaybackService.watchMix`), listenin kendi mix'i de. Ayar değişmez, oda kapanınca kendiliğinden geri gelir; Ses ve hız sayfası bunu yazar.

**Birlikte dinlemenin başlangıcı** (`ShareMeeting.ask`): iki taraf da isteyince her biri kendi isteğini göndermeden odayı açmaz. Açarsa ilk iletiler isteği geçer, karşıdaki onları atar. `TogetherTest` bunu işlemci doluyken 60 kez dener.

**Efektlerin yanındaki odalar** (`RoomShelf`): en çok üç oda, yeri ve etkisiyle. Hiç dokunulmadıysa banyo, kulüp, konser salonu. "Kapalı" odayı da kapatır.

- Oda taklidinin sesli denemesi artık sürekli çalar ve parmağı izler (`RoomDemo`, akış kipinde). Düğme karşılığı: "Başka yere geç"; dokunulmazsa kendi gezer.

## 0.47.0: canlı duvar kâğıdı (28.12.2026)

`ui/wallpaper`: `WallService` (sistemin bağlandığı servis), `WallScene` (anın durumu, Android'siz), `WallPainter` (çizim), `WallShaders`, `WallFeed` (şarkının renkleri ve kapağı), `WallScreen` (ayar sayfası; önizleme aynı `WallPainter` ile çizilir).

- **Pil:** yalnız görünürken çizilir, en çok saniyede 30 kare. Müzik durunca akış 2 saniyede yavaşlayıp biter ve yeni kare istenmez (`WallScene.still`). Pil tasarrufunda, telefonun kendi pil modunda ve animasyonlar kapalıyken akmaz; en güçlü tasarrufta simsiyahtır. Görsel efektler hafifse yarı boyda çizilip büyütülür. Vuruş ölçer (`BeatMeter.use`) yalnız görünürken ve çalarken açıktır.
- Çizim kendi iş parçacığındadır. Yüzey kapanırken süren çizimin bitmesi beklenir.
- Renkler telefondaki kapaktan okunur, ağa çıkılmaz. "Sıvı" sözlerin zemininin aynısıdır (`LIQUID_GROUND`).
- **Sisteme şarkının renkleri verilmez** (`onComputeColors` sabit): verilseydi her şarkıda bütün telefonun teması değişir, açık uygulamalar yeniden kurulurdu.
- Çift dokunuşla çalma kapalı gelir: Samsung'da çift dokunuş ekranı kapatabilir. Düğme karşılığı bildirimde ve widget'tadır.
- Sistemin duvar kâğıdı sayfasındaki "Ayarlar", `.WallpaperSettings` takma adıyla `MainActivity`'yi açar.
- **Yenilikler** (`NewsLatest`): 0.45-0.47'nin beş yeniliği. Oda taklidinin sesli örneği (`RoomDemo`) telefonda üretilen kısa bir ezgidir, gerçek `RoomFlow`'dan geçer; çalan müzik durur, sayfadan çıkınca ses biter. Kullanıcıya görünen her yeni özellik yayınla birlikte buraya eklenir.

## 0.46.0: oda taklidi, kulak testi, cover bulma (28.12.2026)

**Oda taklidi** (`RoomSound`, `SpaceProcessor`, `ui/sound/RoomScreen`, çizimler `RoomArt`)

- *(Hesap 0.48.0'da baştan yazıldı, yukarıya bak.)* Oda bir dikdörtgendir: önde iki hoparlör, içinde dinleyen. Doğrudan ses ve duvardan en çok iki kez dönen sesler görüntü kaynağı yöntemiyle bulunur; uzaklık gecikmeyi ve gücü, yön iki kulağın farkını verir. Arkadan gelen yankı sekiz gecikmeli bir ağdır (Householder), uzunluğu ve sönmesi yere göredir.
- Her yerde aynı yükseklikte duyulur. Yer değişince yankı kesilmez, yalnız yansımalar 70 ms'de kayar; oda değişince eskisi yenisine 200 ms'de erir.
- Ses efektlerinden ayrıdır ve onlardan sonra gelir: önce çalan alet, sonra oda. Sürüklemenin düğme karşılığı Önde, Ortada, Arkada, Solda, Sağda.

**Kulak testi** (`Hearing`, `TestTone`, `ui/sound/HearingScreen`)

Eren "sallamasyon olmasın" dedi; yöntem yayınlardan alındı.

- **Eşik:** değiştirilmiş Hughson-Westlake, ISO 8253-1'in yükselen yöntemi. Ses tanıtılır, duyulunca 10 dB inilir, duyulmayınca 5 dB çıkılır; eşik, çıkarken üç denemenin ikisinde duyulan en düşük düzeydir, tutmazsa beşte üç. İlk çıkıştan sonraki iniş 10 yerine 5 dB'dir: süre yüzde 22 kısalır, fark 0,55 dB (Tanoy 2026, doi:10.47895/amp.v60i20.13767). Kendi kendine yapılan bu tür testlerin klinikle farkı 0,4 dB, sapması 6,1 dB'dir (Mahomed 2013, doi:10.1097/01.aud.0000436255.53747.a4).
- **Ses:** 250, 500, 1000, 2000, 4000, 6000, 8000 Hz; 1000'den başlanır ve 1000 yeniden sorulur. 200 ms'lik üç vuruş, 1,2 saniye: kesikli ses sürekliyle aynı eşiği verir, daha kolay seçilir (Burk ve Wiley 2004, doi:10.1044/1059-0889(2004/008)).
- **Güven:** aralar rastgele, arada bir hiç ses yok. Yeniden sorulan 1000 Hz 5 dB'den çok oynarsa ya da boşa basış beşte biri geçerse "tutarlı çıkmadı" denir ve düzeltme kendiliğinden açılmaz.
- **Ayar:** telefonla kulaklığın gerçek ses düzeyi bilinmez. Sıfır noktası kişinin en iyi orta sesleridir (biyolojik ayar; Masalski 2016, doi:10.2196/jmir.4987), biçim HDA 200 eşiklerine göre okunur (ANSI S3.6-2010). Bu yüzden genel kayıp ölçülmez, sesler ve kulaklar arasındaki fark ölçülür; ekranda da böyle yazar.
- **Açma:** NAL-R: 0,05 × (K500 + K1000 + K2000) + 0,31 × K(f) + sabit(f) (Byrne ve Dillon 1986). 5 dB'ye kadar fark sayılmaz, 1000 Hz'in +1'i alınmaz. En çok 10 dB. Ön ayar %75: alışık olmayanlar biraz azını sever (Keidser 2012, doi:10.1177/1084713812468511; Moore 2012, doi:10.1177/1084713812465494). 60 Hz'e dokunulmaz, 14 kHz yarım açılır: orası için kanıt yok.
- Eksik kalan: işitme cihazları sesi yüksekliğine göre değişen oranda açar, burada açma sabittir; taşan yer yumuşak sınırlanır. İki kulak aynı kadar kısılır ki aradaki fark bozulmasın.
- Yalnız kulaklıkta uygulanır. Test sırasında ses yarıya alınır, bitince geri konur. Sonuç yalnız telefonda durur, yedeğe girmez. Doktor testi olmadığı ekranda yazar.

**Cover'larını bul** (`CoverFinder`, `ui/chart/CoversScreen`)

- Deezer'da aynı adlı şarkılar aranır, asıl söyleyen çıkarılır. LRCLIB'deki sözler karşılaştırılır: ayrı sözcüklerin yüzde 60'ı ortaksa aynı beste, yüzde 42'den azı ortaksa başka şarkıdır ve elenir. Gerçek örneklerde aynı beste 0,9 üstünde, başka şarkı 0,35 altında çıktı.
- Sözü bulunamayan "Emin olamadıklarım" başlığında durur; "kesin" denmez. Dışarı giden yalnız şarkının ve sanatçının adıdır. MusicBrainz denendi, sık sık meşgul döndüğü için kullanılmadı.
- Yalnız kullanıcı isteyince ağa çıkar.

## 0.45.0: birlikte dinle, ortak sıra (28.12.2026)

Eren "Spotify ve Apple karışımı" istedi. Apple'dan kapağın rengiyle dolan sayfa ve duraklayınca küçülen kapak; Spotify Jam'den ortak sıra, ekleyenin adı ve ev sahibinin izni.

- **Dil 3** (`ShareTalk.VERSION`): `Line` (sıradaki en çok 25 şarkı, küçük kapaklarıyla), `Add` ve `Added` (konuk ekletir, önder cevaplar), `React`, `Rules`. Yalnız iki taraf da 3 ise gönderilir (`TogetherState.rich`); 2 konuşan telefonla eskisi gibi dinlenir. Anlaşılmayan yeni ileti artık konuşmayı koparmaz (`Unknown`).
- **Konuğun eklediği** dosya olarak gitmez: önder adını kitaplığında, yoksa katalogda bulur (`TransferWork.one`), sırasına koyar. Karşıdan gelen çevrimiçi kimlik biçimi denetlenir, bekleyen istek en çok 10'dur.
- **İzin** önderde uygulanır; konuğun düğmesi yalnız kapalı görünmez, bastığı da sayılmaz.
- Sayfa `TogetherLive`, buluşma `TogetherScreen`, ekleme `TogetherAdd`. Bu sayfadayken mini oynatıcı gizlenir: aynı düğmeler iki kez dururdu.

## 0.44.0: yayılan oynatıcı (28.12.2026)

Eren üç örneği harmanlattı: Apple Music'in iki yarıya yayılan oynatıcısı, Samsung ve Apple'ın "ekran kıvrımdan bölünür" kuralı, Google'ın masada üstte görüntü altta düğme düzeni.

- **Kıvrım:** `TabletShape.of` artık `upright` alır: ortadan dikey kıvrım geçiyorsa, düz dursa da, düzen `BOOK`. Yoksa 4:3 açılan telefon tablet sanılıyor, sekmeler yana geçince sayfaların sınırı kıvrımdan kayıyordu. Sistem kıvrımı bildirmezse menteşe algılayıcısı olan geniş ekran da öyle sayılır.
- **Yayılma** (`ui/tablet/PlayerStage.kt`): `lyricsOpen` büyük ekranda "oynatıcı yayıldı" demektir, öteki yarıda ne olduğu `StageView`: Kapak (yalnız masada), Sözler, Sıra. İki yarının arkasından tek zemin geçer (`StageGround`); oynatıcı panelinin kendi zemini ve sayfa `spread` ile söner. Katlanabilirde sekmelerin yerini oynatıcının düğmeleri alır, tablette sekmeler kalır.
- **Sıra** büyük ekranda alttan panel değil, öteki yarıdadır; gövdesi ortaktır (`QueueBody`).
- **Masada** (`TABLETOP`) çalıyorsa kendiliğinden yayılır: üstte `StageCover`, altta `DeskPlayer`. Görünüm seçimi de alttadır, çünkü üst yarı bakmak içindir. Kaldırınca kapak görünümü kapanır, söz ya da sıra seçildiyse açık kalır.
- **Animasyonlar** (`ui/tablet/HingeShow.kt`): `swings` yarıyı menteşeden döndürür, `HingeLight` kıvrımdan ışık geçirir, `pours` zemini kapağın yerinden yayar, `underPour` sayfayı rengin geldiği yerde siler, `dropsIn` masadaki düğmeleri sırayla indirir. Hepsi yalnız çizerken okunur, yeniden ölçüm yok. Eski "plak uçar" geçişi (0.27.0) kalır; masada plak kapağa girer, sonra kapaktan çıkar ve çaldıkça döner. Sistem animasyonları kapalıysa hiçbiri yoktur.
- Katlayınca söz açıksa dış ekranda sürer; sıra ya da kapak açıksa oynatıcı kapağıyla açılır.

## 0.43.1: uzun söz satırı ve ses türü (28.12.2026)

- `LiveLyric`: satır kendine ayrılan yere göre 23, 19, 17, 15 boylarından sığana geçer; hiçbiri sığmazsa yazı bütünüyle ölçülür ve söylenen sıra en üstte kalacak biçimde kayar. Compose'un kısaltması (`Ellipsis`) kullanılmaz: kesilen harflerin yeri satır sonu sayılıyor, sözcük sözcük çizimde üst üste biniyordu.
- `FlowingLyrics.tallLift`: alttaki bulanığa taşacak uzun satır, üstteki bulanığa girmeden yukarıda durur.
- `QualityLabel`: ogg, mp4 ve webm kaptır; tür, oynatıcının açtığı sesten okunur. `codecOf`: MediaStore ".opus" dosyasına "ogg" dediği için uzantıya bakılır, eski satırlar taramada düzelir.

## 0.43.0: Spotify hesabı (27.12.2026)

- **`SpotifyAccount`** (`transfer/`): Spotify'ın resmi giriş yolu, PKCE. Şifre ve gizli anahtar yoktur; kullanıcı Spotify'ın geliştirici sayfasında kendi kaydını açıp Client ID'yi verir (kural: küçük uygulamalarda kaydı açanın Premium olması gerekir). İzinler yalnız okuma. Yenileme izni şifreli saklanır, yedeğe girmez, altı ayda bir biter. Client ID gizli değildir, izin adresinde görünür; giriş ve yenileme izinleri hiçbir adrese yazılmaz.
- Dönüş adresi `muzik-spotify://callback`. Başka uygulamanın gönderdiği adres `state` ile elenir.
- Liste içeriği `/v1/playlists/{id}/items` adresinden; şarkı `item` altında, eskisi `track`. İkisi de okunur.
- **`TransferWork`** eşleştirme ve kaydı iki aktarma yolunun da ortak parçası yaptı; **`SpotifyImport`** seçilen listeleri sırayla getirir, sayfa kapansa da sürer, aynı adlı listenin eksiklerini tamamlar.

## 0.43.0: klasör adından doğan albümler (27.12.2026)

- Albüm etiketi olmayan dosyada MediaStore albüm yerine klasörün adını verir; albüm sanatçıyla birlikte tutulduğundan karışık bir klasör her sanatçı için ayrı "albüm" oluyordu. **`FolderAlbums`**: klasörde en az iki sanatçı varsa, parça numarası ve albüm sanatçısı yoksa ve dosyanın kendi albüm etiketi boşsa albüm boş kalır. Dosya okunamazsa albüme dokunulmaz. Eski kayıtlar da her taramada denetlenir; elle düzenlenen şarkı hariç.
- **`AlbumTidyScreen`**: seçilen albümler birleşir, tek listeye toplanır ya da kalkar. Birleştirme kullanıcının seçimidir (`user_edited`), tarama ve etiket tamamlama geri almaz. Son iş geri alınabilir. Dosyalar taşınmaz, etiketleri değişmez.
- **YouTube listesi ekranı** (`PlaylistImportScreen`): dokunmak çalar, indirme ayrı düğmedir. Eskiden dokunmak indirme kutusunu işaretliyordu; kutular artık yalnız "Seçip indir" açıkken görünür.
- **`SongSort.OWN`**: bütün şarkıların elle dizilişi, ayarlarda kimlik listesi olarak durur. Dizildikten sonra gelen şarkı en başta görünür. Sürüklemenin düğme karşılığı "en üste".
- **`ShareMeeting.greeted`**: bağlantı kurulurken basılan "Gönder" hem bağlanan işten hem düğmeden gidiyordu.

## 0.42.0: pil tasarrufu (27.12.2026)

- **`BatterySaver`** (`settings/`): kapalı ve dört derece; neyin durduğu özelliklerinde yazar. `AppContainer.power` şu an geçerli olanı verir: şarjdayken, "Şarjdayken de uygula" seçilmediyse kapalıdır. Ekranlar `Power.saver`'dan okur.
- Kendi kendine akan her şey saatini `flowFrame`'den alır; tasarruf onu bekletince hepsi durur. `Effects.level` seçilenle tasarrufun istediğinden hafif olanıdır, kapanınca seçim geri gelir. `Motion.enabled` son iki derecede kapalıdır.
- **Ana sayfanın sırası**: Sana özel (ilk kartı `DjTile`), Senin için seçtiklerimiz, müzik haritası, sonra ötekiler. `DjCard` kalktı.
- **Alt çubuk tek parça** (`FloatingBars`): beş eş hücre, DJ, Ana, Ara, Kitaplık, artı. Artının görüntüsü çubukta, dokunuşu ve açılan seçenekleri `QuickActions` içindedir; açılınca bulanık ekranın üstünde kalması gerekir. DJ çalarken çubuğun sol ucundan mini oynatıcıdaki sıvı (`Liquid`) akar; ayarlarda hücresi sönüktür.
- **`Unplugged`**: kulaklık çıktığı için duran müzik, beş dakika içinde kulaklık takılınca sürer; kullanıcı araya girdiyse sürmez. `SleepPlan.AfterSongs` yalnız kendiliğinden biten şarkıyı sayar.
- `CoverStore.keepInGallery` kapağı `Resimler/Müzik` içine kopyalar; izin gerekmez, kullanıcı istemeden çalışmaz.
- Şarkı geçişlerinin hazırlanması ve bas titreşimi servis tarafında kesilir. Ses zinciri (eşit ses, ekolayzır, efektler) hiçbir derecede değişmez.

## 0.41.0: liste mikseri, plak (27.12.2026)

- **Şema 10**: `playlists.mix` ve `mix_choices` (liste, giden, gelen → efekt, uzunluk, iki yer). Satır yoksa geçişi `Scout` seçer; "NONE" geçiş yok demektir. Yedeğe girer.
- **`MixHand`** elle kurulanı plana çevirir. Kullanıcı iki şarkıda sahnenin el değiştirdiği anı seçer; anlar ölçü başına oturur ve okunan bölümün içinde kalır. Hızları yüzde on ikiden uzak şarkılarda üst üste binen efektler sunulmaz. `Scout` ile aynı `MixRender` kullanılır, ikinci bir karışım yolu yoktur.
- Mix'i açık liste çalarken `MixMode` ayarına bakılmaz; birlikte dinlerken yine karışmaz.
- **`MixSorter`** listeyi hıza ve tona göre dizer (en yakın komşu, sonra parça çevirme). `MixOrder` DJ'in en çok altı şarkılık sırası içindir.
- **`deck/DeckEngine`**: saf Kotlin, ses iş parçacığından çekilir. Şarkının 90 saniyelik bölümü bellektedir, ucuna yaklaşınca sonraki bölüme çapraz geçilir. Kekeleme, geri ve çizik bırakılınca şarkı hiç durmamış gibi sürer.
- Hazır kapaklar (`ReadyCover.kt`, `CoverRecipe`) kendiliğinden hiçbir yerde kullanılmaz, yalnız kapak düzenleyicisinin deseni ve yenilikler ekranıdır; `ready_covers` ayarı kalktı. Karışımların kapağı yine `LiveCover.kt` içindeki `CoverStyle`.
- **`DataSaver`** (`net/`): kapalı ve dört derece. `AppContainer.saving()` şu anki bağlantıda geçerli olanı verir: sınırsız bağlantıda, "Wi-Fi bağlantısında da uygula" seçilmediyse kapalıdır. Ses kalitesinin üst sınırı, kapak boyu (`coverSide`, `shelfSide`), eksik tamamlama, önden indirme, öneri yenileme ve indirmelerin Wi-Fi'yi beklemesi buradan okunur.
- **Kapak boyu** (`CoverSize`): Deezer ve Apple adresleri istenen boya çevrilir (çalan şarkıda 1400, raflarda 500 piksel); sunucu vermezse adresin kendisi denenir. `OnlineSongs.sharpen` hiç çalınmamış çevrimiçi şarkıların küçük kapaklarını sınırsız bağlantıda yeniler. "Kötü kapak" eşiği 480'den 700 piksele çıktı.
- **`SideSpeaker`** oynatıcının yanındaki ikinci ses yolu (plak ve geçiş denemesi). Oynatıcı duraklatılır, ses odağı alınır; başka ses başlarsa susar. Plakta ekolayzır ve ses efektleri yoktur, eşit ses kazancı vardır.

## 0.40.0: bası hisset, uyku erimesi (27.12.2026)

- **`haptics/`**: `BassHaptics` vuruşu `BeatMeter`'dan alır. Ses hoparlöre gitmeden ölçüldüğü için vuruşun duyulacağı an önceden bellidir; titreşim motorun gecikmesi kadar erken verilir. 45 ms'den çok gecikmiş vuruş hiç titretilmez.
- **Ayar** (`BassScreen`): `MotorProbe` telefonun kendi titremesini ivme ölçerle dinler (izin gerekmez), `FeelSearch` elin sınırını altı soruda bulur, `KickLoop` davulu müzikle aynı çıkış saatinden zamanlar ki burada bulunan kayma müzikte de geçerli olsun. Kayma çıkış türüne göre ayrı saklanır (`Outlet`).
- Yeni izin: `VIBRATE` (sorulmaz). Titreşim `USAGE_MEDIA` ile verilir.
- **`SleepMelt`** ses zincirinin sonunda, ses efektlerinden sonra. Süreyi değiştirmez; yalnız perde yüzde sekiz iner, tizler kapanır, yankı artar. Derinlik sıfırken örnekler aynen geçer. Yankıya bas girmez, tarak süzgeçlerde birikip gürlüyordu.

## 0.39.0: müzik haritası (27.12.2026)

- **`map/`** yalnız hesap: `SongMap` şarkıları yerleştirir, `MapRoute` yoldan liste çıkarır. Android'e ve veritabanına dokunmaz. Harita saklanmaz, sayfa açılınca arkada yeniden kurulur (4000 şarkı bilgisayarda 0,6 saniye); aynı kitaplık aynı haritayı verir.
- **Yer:** yatayda hareketlilik (yükseklik ve tempo, `Mood`), dikeyde ton (majör yukarı, minör aşağı) ve sanatçıya özgü küçük bir pay. Sanatçılar türleri ve art arda dinlenmeleri kadar birbirini çeker. Ölçülmemiş şarkı sanatçısının ortalamasını alır; harita bunu yazar.
- **Yol:** çizginin iki yanındaki yıldızlar geçiş sırasıyla; kendine kapanan çizgi içindekileri alır. En çok 100 şarkı.
- Dokunulan yıldız çalar, arkasına en yakınından 39 şarkı girer (`PlayContext("map")`). Karıştırma açıksa yalnız bunların içinde karışır.
- **Jestlerin karşılığı:** sürüklemenin boşluğa dokunmak, iki parmağın + ve − düğmeleri, çizmenin hazır yollar. `map_touch` ayarından kapanır.

## 0.38.0: hazır kapaklar (27.12.2026)

- **`CoverRecipe`** addan çıkar: katmanların numarası (0-249) ve renkler. 0.39.1’den beri addan çıkan kapakta öğe (ay, bulut, plak gibi biçimler) yoktur; Eren istemedi. Öğe yalnız düzenleyicide elle açılır. Aynı ad her yerde, her açılışta aynı kapaktır; saklanmaz, yeniden hesaplanır. Parçalar elle çizilmiş 250 resim değildir: her katmanda 10 aile (öğede 25), kalanı ailenin sekiz ölçüsünün değişik değerleri. Ölçüler rastgele çekilmez, birbirinden uzak düşen bir diziden gelir.
- **`LiveCover.kt`, `CoverShaders.kt`:** katmanlar üst üste, her biri yalnız kendi ailesini taşıyan küçük bir programla çizilir (55 program, bütün kapaklar paylaşır). Hepsi tek programdayken ekran kartının onu hazırlaması çok uzun sürüyordu. Saniyede 30 kare, 48 saniyelik döngü, bütün hızlar tam katı olduğundan eki görünmez. Satırdaki küçük kareler durur, çizgi ve parçacık çizmez.
- **Kötü birleşim elenmez, çizimde önlenir:** adın altında aydınlık sınırlıdır (beyaz yazı karşıtlığı en az 3,5), dokulu zeminde sık çizgi geri çekilir, yivli zemin camın içinde düz geçişe döner, koyu sarı ve zeytin yakın temiz renge kayar.
- Gerçek albüm ve şarkı kapaklarının yerine geçmez. Kullanıcının seçtiği kapak önceliklidir (`Playlist.own`); `ready_covers` ayarı kapalıysa listelerde yine şarkı kapakları durur.
- Düzenleyicide "Hazır" zemin (`CoverPattern.READY`) tarifi katmanın yazısında saklar. Gölgelendirici yalnız ekran kartında çalıştığından kaydedilen resim `GraphicsLayer` ile çizilip okunur; kaydedilen kapak durur, hareket etmez.

## 0.37.0: kapak düzenleyici (27.12.2026)

- **`ui/cover/`**: `Artwork` katmanların listesi ve kaydı, `ArtHistory` geri alma, `ArtworkDraw` çizim, `CoverStudio` ekran. Eski tek sayfalık tasarımın yerine geçti. `Page` değil, bütün ekranı kaplayan bir örtüdür: gezinme ve oynatıcı altında kalır.
- Kayıt yine `playlists.cover_design` sütununda, şema değişmedi. "2" ile başlayan kayıt satır satır katmandır; "1|" ile başlayan eski kayıt açılırken katmanlara çevrilir. Kaydedilen resim önizlemeyle aynı çizimden, 1080 pikselde çıkar.
- İlk katman hep zemindir; gizlenir ama silinmez, yeri değişmez. En çok 20 katman.
- **DJ’in beklemesi:** kullanıcı bekliyorsa internet aramasının tamamı 5, yazılan istekte 10, arkada hazırlanan bölümde 12 saniyeyle sınırlı (`Dj.within`). Süre dolunca yanıt vermeyen bağlantı beklenmez. İstek yarıda kesilince de `working` kapanır.
- **`djGlow`** `djTurn`’ün yerini aldı: sayfayı döndüren efekt kalktı, yalnız üstüne ışık eklenir (`BlendMode.Screen`).
- Parmakla taşıma, büyütme ve çevirmenin hepsi kaydırıcılarla da yapılır; ayarlardan kapanır (`cover_touch`).

## 0.36.1: DJ her sayfada (27.12.2026)

- Gezinmenin solunda DJ düğmesi (`QuickActions`), büyük ekranda köşe sekmelerinde; ayarlarda ve DJ'in kendi sayfasında yok. `DjSheet` bulunulan sayfanın üstünde açılır, denetimleri DJ sayfasınınkidir (`DjControls`). Telefonun oynatıcısındaki DJ hapı DJ çalmazken de durur ve paneli açar; büyük ekranda sekmelerde zaten vardır.
- Artı düğmesinden "DJ'i başlat" kalktı: yanındaki düğme aynı işi yapıyor.

- **İki ses efekti** (`SceneTuning.second`): art arda çalışır, önce çalan alet (plak, kaset…), sonra bulunulan yer (sahne, uzaktan…). Üçüncü seçilince ilki yerini verir.
- **Veda** (`ShareMeeting.leaving`): birlikte dinleme bitirilirken gelen iletiler okunup atılır; okuma bırakılınca bağlantı vedadan önce kapanıyordu.

## 0.36.0: birlikte dinle, hızlı düğmeler (27.12.2026)

**Birlikte dinle** (`together/`). Yan yana iki telefon aynı şarkıyı aynı anda çalar. Buluşma, ağ ve kimlik kanıtı paylaşmanınkidir (`ShareMeeting`, `WifiDirectLink`, `ShareTalk`); kabul edilince söz `ListenRoom`'a geçer.

- **Önder ve konuk.** İsteyen önderdir ve her zamanki oynatıcısıyla çalar; oynatma servisine yalnız o anki yerini söyleyen `playhead` eklendi. Konuğun ayrı, küçük bir çaları vardır (`GuestPlayer`, `GuestService`): kitaplığa, sıraya ve geçmişe dokunmaz, kendi bildirimi olur. Oynatma kodu ağı bilmez.
- **Dosya.** Önder çalanı ve sıradakini 128 kB'lık parçalarla gönderir; arada öteki iletiler beklemez. Aynı boyda aynı dosya konukta varsa gönderilmez. Gelenler `cacheDir/birlikte` içindedir, bitince silinir. Çevrimiçi şarkı önderin önbelleğinde tamsa dosya gibi gider, değilse konuk kendisi açar.
- **Saat.** `ClockMatch` iki telefonun saat farkını soru-cevabın en çabuk döneninden bulur. Önder 400 ms'de bir "şu anda şuradayım" der.
- **Eşlik.** `SyncBrain`: 12 ms'nin altında bir şey yapılmaz; 220 ms'ye kadar çalma hızı %2-4 değişir (ton değişmez); fazlasında atlanır ve atlamanın telefonda kaç ms sürdüğü öğrenilir.
- **Bluetooth** gecikmesini telefon her zaman bilmez; konukta elle verilen kayma var (±500 ms).
- Birlikte dinlerken önderde şarkı karışımı kapalıdır: konuk iki şarkıyı üst üste çalamaz.
- Konuğun düğmeleri önderi yönetir. Kulaklık çıkar ya da başka uygulama sesi alırsa konuk kendiliğinden yeniden başlamaz.
- Eski sürüm bu iletileri bilmez; telefonlar bağlanınca sürümünü söyler (`ShareMessage.Me.version`), eskiyse istek gönderilmez.
- Uzaktaki arkadaşla dinleme yok. Eklenirse eşlik kısmı aynı kalır, yalnız `Wire`'ın yerine başka bir yol gelir.

**Profil ve arkadaşlar** (`friends/`, `ui/friends/`). Hesap ya da sunucu yoktur.

- `Profile`: rastgele kimlik, ad, renk, fotoğraf ve bir gizli değer. `Friend`: birlikte dinlemeye başlayınca iki telefon kartlarını değişir (`ShareMessage.Card`), ortak anahtar ikisinin yarısından çıkar. İkisi de Keystore'la şifreli saklanır (`FriendBook`), yedeğe girmez. Paylaşma kart göndermez.
- **Yakınlık** Bluetooth LE yayınıyla (`NearFriends`), yalnız uygulama ekrandayken ve arkadaş varsa. Yayılan on bayt gizli değerden hesaplanır, on beş dakikada bir değişir (`NearCode`): arkadaş tanır, başkası izleyemez. Sinyal gücü yumuşatılır; açılma -62, kapanma -74 dBm (`NearSense`).
- **Çağrı** da aynı yayındadır: hangi arkadaşa olduğu ve sırası yazar. Kurulacak Wi-Fi Direct ağının adı ve parolası havada geçmez, iki telefon ortak anahtardan aynısını çıkarır. Çağıran önderdir.
- Unutulan arkadaş bu telefonda silinir; onun telefonunda kayıt kalır. Tamamen görünmemek için ayarı var.
- **Kameranın ışığı** (`CameraLight`): ön kameranın yeri `DisplayCutout`'tan alınır, delik yoksa durum çubuğunun ortası. Durum çubuğuna dokunulamadığı için kart onun altına açılır.
- İki yeni izin: `BLUETOOTH_SCAN` (`neverForLocation`) ve `BLUETOOTH_ADVERTISE`; "yakındaki cihazlar" grubunda, ilk arkadaştan sonra istenir.

**Listelerin dizilişi** (`ListOrder`, `ShelfSort`). Seçim ayarlarda durur, şema değişmedi. `CollectionRepo.songs` seçilmiş sırayla verir ki ekranda görünen, çalan ve araçta görünen aynı olsun; `own` elle dizilen sıradır. Düzenlerken hep özel sıra görünür, bir şarkı taşınınca o geçerli olur.

**Kapak seçme** (`ListCoverSheet`): galeriden, listedeki bir şarkıdan, kendiliğinden ya da tasarlayarak.

**Ses efektleri** (`SoundScene`, `SceneProcessor`). Oynatma zincirinin sonunda, 16 bit sesin üstünde: süzgeç, yankı, perde oynaması, ezilme, hışırtı ve çıtırtı. Kapalıyken örnekler aynen geçer. Değişince eskisi ile yenisi 180 ms birlikte hesaplanır. Efektler sesi en çok birkaç desibel değiştirir, tavana yumuşak yaklaşır. Birlikte dinlerken yalnız kendi telefonunda duyulur; konuğun çalarında efekt yoktur.

**Hızlı düğmeler** (`quick/`). Simgeye basılı tutunca dört kısayol (`xml/shortcuts.xml`), hızlı ayarlarda iki düğme (`DjTile`, `TogetherTile`). Android arka plandan ses başlatmaya izin vermediğinden düğme uygulamayı açar ve iş orada başlar; DJ zaten çalıyorsa ekran açılmadan duraklatır. Eylemler `QuickAsk`'tadır, dışarıdan veri almaz.

## 0.35.2: jest denetimi (27.12.2026)

- **Yarıda kesilen jest iş yapmaz.** Hareketi sistem alırsa (geri jesti, bildirim paneli) kalkma olayı tüketilmiş gelir; satır, kapak, sıralama ve oynatıcı o zaman başladığı yere döner.
- **`CoverPagerState.home`:** kapağın gitmekte olduğu sayfa. Yolda tutulan kapakta süren hareket durur, sayım çalan şarkıdan yapılır. Parmak kapaktayken şarkı sonu karışması bekler (`CoverMix.grabbed`).
- **Süre çizgisi** yönü `AxisLock` ile seçer; dikey hareket oynatıcınındır.
- **Kapanan menüler** (`HeldSong`, `GrowCard`, hızlı düğme) ikinci dokunuşu almaz.
- **Sözler** parmak kalkana dek bekler, dört saniye ondan sonra sayılır.
- Sistem animasyonları kapalıyken bekleme animasyonla sayılmaz: süresi sıfıra iner (`SkipTaps`).

## 0.35.1 (27.12.2026)

- **Karışımın ortasındaki sessizlik.** Yeni motor gideni sonundan çok önce bırakabiliyor, gelene çok ileriden girebiliyor. Üç ayrı engel vardı: (1) ExoPlayer, çalan şarkının bitmesine 10 saniyeden çok varken sıradakini okumaya geçmez; (2) en çok 50 saniye önden yükler; (3) atılacak ses çözülüp örnekleniyordu. Artık karışımın yarısında `SongRenderer` atılacak bölümü çözmeden geçer (`skipSource`), `SongBounds.smooth` çıkışa kesintisiz zaman söyler, atlanan süre konuma eklenir (`MixProcessor.leapt`); gidenin konumu sonuna alınır (`aheadMs`), ekranda duyulan yer kalır (`Mixing.heard`). Yükleme payı üç dakika. Sıradaki geçişin hazırlığı süren karışımı bekler. Gerçek oynatıcı ve gerçek zamanda boşalan sahte hoparlörle ölçüldü: 0,9 / 3,7 / 14 saniyelik boşluktan 0’a, duyulan içerik birebir.
- **İleriden giriş** (`Scout.entered`): gelenin geçilen başı ucuzdur; uyan yer ilerideyse dolu bölümden sonraki 55. saniyeye dek girilir.
- **Çevrimiçi şarkının sayfaları** (`CatalogRepo.places`): katalog numarasından ya da ad ve sanatçıdan, dokununca.
- **Sırayı liste yapma:** bütün sıra (çalınmış olanlar da) yeni listedir; adı DJ’in konusu ya da listenin adı ve gün.
- **Kış** (`WinterLook`): on parça ayrı ayrı, yoğunluk ve hız yüzde. Kar yağışının kendi saati vardır, hız değişince taneler sıçramaz. Ağaçtan dökülen kar yalnız ana sayfa öndeyken görünür.
- **Atlama** (`SkipTaps`): 5, 10, 15 ya da 30 saniye. Çift dokunuştan sonra aynı yana her dokunuş bir atlama daha ekler.
- **Büyük ekran** (`LocalTabletShape`): panelde ses biçimi, çıkış, uyku ve DJ hapları; dik tablette sıradakiler; DJ sayfasında çal düğmesi ve karışım hapı yinelenmez. Masada duran katlanabilirde DJ’in denetimleri alt yarıdadır (`DjDeck`), paneller alt yarıyı geçmez. Yenilik ekranı kıvrımın iki yanına ayrılır.

## 0.35.0: karıştırma motoru, arama, kitaplık, performans (27.12.2026)

### Karıştırma motoru (`mix/`)

- **Dinler, sonra seçer** (`Ear`, `Scout`): gidenin son 48 saniyesi ile gelenin başı açılıp dinlenir. Saniyede on kez: biri söylüyor mu, ne kadar yüksek, davul ne kadar baskın, yeni bölüm nerede başlıyor. Olabilecek bütün yerler denenir, her birine bedel yazılır: iki ses üst üste, söz ortasında kesme, bölüm başına denk gelmeme, şarkıdan atılan süre, gelendeki boşluk. En ucuzu yapılır. Efekti de bu bilgi seçer, zar değil; gösterişli olanlar yalnız iki şarkı da coşkuluyken ve seyrek.
- **Ses var mı** (`Singer`): insan sesi titrer ve kayar; uzun pencerede dağınık, kısa pencerede ezgi gibi görünür. Dört bantta bu iki pay ölçülür. 56 şarkıda, duymadığı şarkılarda AUC 0,82; "%87 var" dediğinde %94 var.
- **Ton değişmez** (`Stretch`): hız farkı (en çok %10) tonu kaydırmadan kapanır. Ezgi evre korunarak, davul kısa parçalarla gerilir. Hız bire eşitken çıkan örnekler girenin aynısıdır; giden baştan sona, gelen sondan başa işlenir ki iki uç da canlı sese dikişsiz bağlansın. Tayf farkı Rubber Band ile aynı düzeyde (3,84 ve 4,00 dB).
- **İki kat** (`Layers`): davul ve ezgi ortanca süzgeciyle ayrılır, toplamları şarkının kendisidir. `Blend` önce gelenin davulunu, sonra ezgisini sokar; bas ölçü başında bir anda el değiştirir. Ton çatışıyorsa ya da ikisi de söylüyorsa ezgiler takas edilir, hiç üst üste binmez.
- **Davullar ses üstünde oturur** (`Align`): iki şarkının yükselişleri tek vuruşa katlanıp birkaç milisaniyelik kayma düzeltilir. Karışım boyunca 24 milisaniyeden çok oynayan (insan çalan) davul üst üste bindirilmez.
- **Hızlar uymuyorsa** (`Blend.bridge`): iki ritim çakışmaz; gidenin davulu çekilir, ezgiler davulsuz köprüde yer değiştirir, gelenin davulu sonra girer. Ölçüsü belli şarkı ölçü başında yankıyla kesilir.
- **Yükseklik** karışım boyunca gidenden gelene düz geçer; en çok 6 dB kısılır, 2,5 dB (köprüde 5) yükseltilir.
- **DJ'in sırası** (`MixOrder`): dört şarkılık bölümün ilk şarkısı yerinde kalır, ötekiler tempo ve tona göre dizilir.
- Tam ayrıştırma modeli kullanılmadı: otuz saniyelik parça bilgisayarda bile on üç saniye sürüyor.

### Arama

- `SearchRank` kataloğun sırasına bağlı değildir: sözcüklerin ada ve sanatçıya tutması (harf farkı hoş görülür), Deezer'ın dinlenme puanı, asıl kayıt olması. Karaoke, taklit, canlı ve remiks istenmedikçe aşağıda. Kitaplığın ve Ara sayfasının telefondaki araması aynı ölçüyü kullanır (`LibraryIndex`, 0.61.0).
- `CatalogRepo.closer`: aranan bir sanatçıysa en çok dinlenenleri, "sezen firuze" gibi kısaltılmışsa o sanatçının o adlı şarkısı ayrıca sorulur.

### Kitaplık

- Süzgeçsiz sayfa (`LibraryHome`): arama, dört sabit kutu, son dinlenen beş liste, albümler, kendini güncelleyen listeler. Süzgeç seçilince eski raf.
- **İndirilenler** akıllı listedir (`SmartList.DOWNLOADED`): uygulamanın klasöründeki ya da indirme kaydı olan yerel şarkılar, yenisi üstte. İndirme sırası ayrı süzgeçtir.

### Performans

- `Effects`: Tam, Dengeli, Hafif. Kaydırma ve geçişler hep ekranın hızında; değişen yalnız kendi kendine akan zeminlerin kare aralığı (16, 25, 40 ms), çözünürlüğü ve tane sayısı. Bütün akışlar `flowFrame` ile aynı anda uyanır. Önceden her zemin ekranın her karesinde (120) çiziliyordu.
- "Otomatik"te `FrameWatch` geciken kareleri sayar, `EffectsJudge` karar verir: iki kötü pencerede bir basamak hafifler, ısınmada ve pil tasarrufunda hemen Hafif; geri çıkmayı en çok iki kez dener.

### DJ duyguları (`dj/DjMood`)

- `DjBlend`: en çok üç duygu ve yüzde payları. Şarkının uyumu, her duyguya uyumunun paylarıyla ağırlıklı geometrik ortalamasıdır: harmanda şarkı hepsine birden uymalı.
- Ölçü telefonda: yükseklik ve tempodan hareketlilik (`Mood`), ton majör mü minör mü (`song_shapes.music_key`), yıl. Uyan şarkı 12’den azsa en yakınları alınır.
- Çevrimiçi bölümler duygunun adıyla aranan herkese açık listelerden gelir. Yazıyla istek duygudan önce gelir.
- Sıradaki başlıkta o bölümün konusu yazar (`queue_topic`).

### Oynatıcı ve sözler

- **"Karıştırılıyor"** (`MixingPill`) süre çizgisinin altında, DJ ve biçim haplarının yerindedir; büyük yazı kalktı, sözler karışım boyunca görünür.
- **Çevirinin zamanı** (`follow`): kelime zamanı yoktur; harflerinin yüzde kaçı asıl sözün aynı yüzdesine denk geliyorsa o an parlar. Asıl sözün de kelime zamanı yoksa ikisi de bütün olarak parlar.
- **Arka ses** (`splitBack`): parantez içi, kendi kelime zamanlarıyla altta küçük yazılır. Bütünü parantezdeyse satır olduğu gibi kalır. Çevirinin parantezi de ayrılır; her dilin arka sesi kendi satırının altındadır.
- **Söz zemini** (`LiquidGround`): renk patlaması yalnız şarkı kimliği değişince olur. Önceden kapağın renkleri sonradan okununca her açılışta oynuyordu.
- **Kapak** (`FollowSongEnd`): karışımın ortasında şarkı değişir; kalan yarısı yeni şarkının sıradakine geçişi sayılmaz. Önceden o sırada üçüncü şarkının kapağı görünüyordu.
- **Ses çıkışının adı**: `AudioDeviceCallback` ile anında; `MediaRouter2` yalnız dinlediği yollar varken haber veriyordu.
- **Canlı kapak** kaldırıldı; akan zemin kaldı.

### Güncelleme

"İndir ve kur" (`Updater.get`) iner inmez kurar. İzin yoksa ya da uygulamadan çıkıldıysa dönünce sürer (`resume`). Kendiliğinden inen sürüm habersiz kurulmaz; Android’in sorusunda vazgeçilirse yeniden sorulmaz.

## 0.34.0: yılbaşı (26.12.2026)

- **Kar neden durdu** (`ui/components/SnowStop`): pil tasarrufu ya da kapalı animasyonlar karı durdurur; nedeni ayarda ve geri sayımın altında yazar. İkisi de dinlenir, engel kalkınca kar kendiliğinden başlar. Kar durmuşken ağaç ve ışıklar kıpırdamadan görünür.
- **Yılbaşı zamanı** tek yerden gelir: `SnowMode.festive`, `Snow.festive`. Aşağıdakilerin hepsi buna bağlıdır; kar ayarı "Hiç" ise hiçbiri yoktur.
- **Geri sayım ve gösteri** (`data/NewYear`, `ui/home/FestiveHeader`): gösteri gece yarısı uygulama açıksa o an, değilse yılın ilk üç günündeki ilk açılışta, yılda bir kez. Müziği durdurmaz. Ayarlar, Görünüm'den elle de oynatılır.
- **Havai fişek** (`ui/components/Fireworks`): roket, kıvılcım, hava direnci, yerçekimi; en çok 620 kıvılcım. Gökyüzü boşken saat işlemez.
- **Günün hediyesi** (`data/DailyGift`): telefondaki bir şarkı, internetsiz. Eskiden dinlenip bırakılan ya da hiç açılmamış olan önce gelir. Zar günden gelir; açılınca şarkı yazılır ki kitaplık değişse de o gün değişmesin.
- **Işıklar müzikle parlar:** `Snow.pulse` mini oynatıcının ölçtüğü vuruştur; çizerken okunur, ayrıca çizim istemez.
- **İlerleme çizgisi** yılbaşında şeker bastonu gibi çizgili; mix rafının başında iki yılbaşı kartı; DJ'in yılın son haftası ile ilk üç günü için günde bir kez söylediği iki söz kümesi.

## 0.33.0: öneriler, hareketli kapaklar, karşılama (25.12.2026)

- **Öneriler** (`catalog/Suggester`, `TasteRank`): dinleme geçmişinden sanatçı başına puan çıkar (30 günde yarılanır; bitirilen artırır, yarım dakikadan önce geçilen düşürür, beğeni ve takip kalıcı). En sevilen yedi sanatçının ve her gün değişen bir başkasının çevresi Deezer'ın sanatçı radyosundan alınır. Birden çok sevilenin çevresinde çıkan şarkı öne geçer; kitaplıktakiler, dinlenmişler ve sevilmeyen sanatçılar elenir; bir sanatçıdan en çok iki şarkı. Zar günden gelir: aynı gün aynı liste. Hesap telefondadır, dışarı yalnız sanatçı adı gider. İnternet yoksa raf görünmez, ana sayfanın geri kalanı beklemez.
- **Sakin ve hareketli karışım** (`Mood`): ölçülmüş yükseklik ve güvenilen tempo, kitaplığın kendi ortalamasına göre. En az 24 ölçülmüş şarkı gerekir.
- **Yeni çıkanlar karışımı:** katalog listesi `yeni-<albümler>`; sevilen sanatçıların son dört aydaki albümlerinden üçer şarkı.
- **Hareketli kapak** (`ui/components/LiveCover`): desenler tek gölgelendiricide (0.38.0’dan beri addan çıkar, `CoverRecipe`), 48 saniyelik döngüde; bütün hızlar döngünün tam katıdır, ek yeri görünmez. Bilgisayarda da aynı dosya.
- **Karşılama** (`ui/onboarding/WelcomeShow`): plak gerçek bir disk gibi hesaplanır (ışın ile yatık diskin kesişimi, oluklara dik yansıma). Saat yalnız çizimde okunur. Animasyonlar kapalıysa her sahne tek karedir ve bekleme yoktur.
- **İndirme satırının kapağı** kitaplıktan gelir (`DownloadRow`): katalogdan listeye girmiş şarkının resim adresi yoktur.
- **Türlerin sırası** (`radio/GenreTaste`): her sanatçının ağırlığı telefondaki şarkı sayısı ile dinlenme puanından; dili yerinden, türünden ya da şarkı adlarından; türü kayıtlı sanatçı bilgisinden anlaşılır. Tür bilinmiyorsa yalnız dilin payı kullanılır. Ana sayfa, arama, mix sayfası ve araba aynı sırayı kullanır. Şarkıların beşte ikisinden azı Türkçeyse dünya listeleri Türkiye listelerinin önüne geçer. Hesap internetsizdir.
- **DJ'in doğal sesi** (`dj/Supertonic`, `NaturalVoice`): Supertonic 3, "Jessica" (F3). Telefonda ONNX Runtime ile üretilir; yeni kütüphane sesi seçen Eren'in isteğiyle eklendi, istatistik göndermez. Model (OpenRAIL-M lisanslı, yaklaşık 178 MB) uygulamanın içinde değildir: ayardan istenince ve yalnız ölçüsüz ağda, sabit sürümden iner, her dosyanın SHA-256'sı denetlenir. İnmemişse ya da açılamazsa telefonun kendi sesi konuşur.
  - Ses üreten son parça (vocoder) resmi, tam duyarlıklı dosyadır. Sekiz bitlik kopyası anlaşılmaz ses çıkarıyor (yazıya geri çevirerek ölçüldü); ötekilerin sekiz bitliği sorunsuz.
  - Model "s" seslerini ünlülerden 6 dB yüksek üretir. `soften` sesi 4,2 kHz'ten ikiye ayırıp üst yarıyı yalnız taştığı anda kısar; ölçümde -8 dB'ye indi, ünlülerin parlaklığı değişmedi.
- **DJ'in huyu** (`dj/DjMind`): günün saatini, araya giren günleri, art arda geçilenleri ve havayı kaç kez değiştirdiğini bilir; söz kümesini buna göre seçer. Söylediği her şey yine bilinen bir gerçektir.
- **DJ'in ekran oyunu** (`ui/dj/DjGlow`): hava değişirken ve söze girerken kenarlarda ışık dolaşır, yenisi bulununca ortadan dalga yayılır. Yalnız ışık ekler; oyun yokken çizilmez.
- **Kar** (`ui/components/Snow`): bütün uygulamada, DJ'den bağımsız. Taneler `snowy` verilen sabit çubukların ve `snowyCard` verilen kartların, kapakların, ayar kutularının üstünde birikir, dokununca silkelenir. Duran örtü saniyede altı kez çizilir; ekranda görünmeyen ya da oynatıcının altında kalan öğe sayılmaz. Mini oynatıcı yukarı çekilince üstündeki kar çekiş hızıyla savrulur, hava direnciyle yavaşlayıp oynatıcının içine düşer. Ayar: Kışın, Hep, Hiç. Pil tasarrufunda ve animasyonlar kapalıyken yağmaz, sözler açıkken durur.
- **Yılbaşı** (`ui/components/Festive`): ana sayfada az çokgenli ağaç, Ara ve Kitaplık'ta ışık dizisi; aralık başından 7 ocağa kadar. Ağaç kare başına tek çağrıda çizilen birkaç yüz üçgendir, listede yukarı kayınca çizilmez. Fiziği `Hanging` hesaplar: toplar ve ampuller sarkaç, ışık dizisi aralıkları sabit noktalardan bir ip, gövde kökünden esneyen tek sarkaç. Onları kaymanın hızındaki değişim ve parmak savurur (`Modifier.stirs`, dokunuşu almaz). Adım 1/120 saniyedir; dururken saniyede yirmi kare çizilir.
- **Sözlerin zemininde şarkı geçişi** (`LiquidShift`): yeni renkler bir noktadan patlar, girdapla eskisini yutar. 2,9 saniye; şarkılar karışıyorsa 5,6 saniye. Gölgelendiricide eksi sayının `pow`'u alınmaz: sonuç tanımsızdır, ekran beyazlar.
- **Ayarlarda arama** (`ui/settings/SettingsFind`): dizin elle tutulur; yeni ayar eklenince buraya da satır eklenir. Sonuç, ayarın bölümünü açar, oraya kayar ve satırı parlatır.
- **Kitaplığın karışık rafında sanatçı yoktur;** yalnız "Sanatçılar" süzgecinde görünür.

## 0.31.0: tanıma, DJ, geçiş, mix (25.12.2026)

- **Şarkı kimliği** (`tags/SongIdentity`): etiketteki sanatçıya körü körüne inanılmaz; videodan inen dosyada orada kanal yazar. Ad bütün olası biçimlerde okunur (tire, ters sıra, tırnak, "by", alt çizgi, albüm araya girmiş), her okuma Deezer araması ile sınanır. Kazanan, yazının en çoğunu açıklayan ve süresi 35 saniye içinde tutan şarkıdır; emin olunamazsa dokunulmaz. Cover, karaoke ve benzeri adlar değiştirilmez. Albüm ve kapak ancak süre 5 saniye içinde tutuyorsa alınır. Elle düzenlenen şarkıya dokunulmaz, dosya değişmez.
- `identity_version` ayarı değişince herkes bir kez daha sorulur. İnternetsizken kütüphanede en az iki şarkısı olan sanatçı adı adın içinde aranır (`NameCleaner`).
- **Çeviri kaybolmaz:** söz yenilenirken (`LyricsTranslation.carry`) aynı kalan satırlar çevirisini korur; kalan satır varsa kaynak `yarim` olur ve yalnız onlar çevrilir. Aynı söz başka kayıtta çevrilmişse oradan alınır.
- **DJ'in sözleri** 1000'i aşkındır (`dj_*`). `SaidLines` söylenenlerin yerini `dj-soylenen.txt` içinde tutar; küme bitmeden hiçbiri yinelenmez.
- **Vuruş ve ölçü** (`mix/BeatFinder`): tempo 50 saniyeden, vuruşların yeri karışımın geçeceği 16 saniyeden okunur; vuruşlar tek tek izlenir, "bir"in yeri 16 özellikle (davul, bas, akor ve tını değişimi) bulunur. `trust` ve `bar` artık 0-1 arası ihtimaldir, ağırlıklar elle işaretli 500 parçadan (GTZAN-Rhythm). Eski ölçümler (`method` 0) kullanılmaz, yeniden ölçülür; veritabanı 9.
- **Efektler** (`MixStyle`, 0.32.0'da genişledi):
  - Tempolar yakın, iki taraf da kesinse üst üste: `BLEND`, `WASH` (reverb), `LOOP` (gidenin son ölçüsü döngüde), `SINK` (su altı), `JET` (flanger).
  - Ölçü başı kesin değilse `SOFT`: kısa, gelenin davulu geç.
  - Tempolar uymuyorsa ya da tonlar çatışıyorsa kesimli: `ROLL`, `RISE` (yükselen rüzgâr), `GATE` (kesik kesik), `REVERB`, `SPIN` (geri sarma), `ECHO`, `BRAKE`. Ölçü başı kesin değilse yalnız `REVERB`, `ECHO`, `SPIN`, `BRAKE`.
  - Hiçbiri olmuyorsa `FADE`.
  - Hangisinin geleceği ikilinin kimliğinden çıkar: aynı ikili hep aynı geçişi yapar. Reverb ve flanger `mix/Room.kt` içinde kendi kodumuz, kütüphane yok. Her efekt gidenin kendisiyle başlar, gelenin örneği örneğine aynısıyla biter.
- **Mix kapağı** (`components/MixArt`) iki uygulamada ortaktır. Son mixler ayarlarda durur (`PastMixes`). Mix hazırlanırken `LocalMaking` doludur; oynatıcıdaki ses biçimi hapının yerine `GlowPill` gelir.

## Bilgisayar uygulaması

Yenisi `windows/` içinde, C++ ve Qt ile yazılıyor: 28.12.2026’da Eren beş tasarımdan **Omurga**’yı seçti, `docs/windows/README.md`. Eskisi (Compose Desktop) ve telefondaki eşleşme 27.12.2026’da Eren’in isteğiyle kaldırıldı. Kodu git geçmişindedir (`desktop/`, `link/`); son yayını 0.34.0.

**Bilgisayarla bağ** (0.50.0; `link/`, `ui/pc/`, `docs/windows/bag.md`): Eren’in 28.12.2026 isteğiyle, yeni biçimde geri geldi. Bilgisayarda profil seçilir, telefonda `CameraLight` ışığıyla ya da bildirimle onaylanır. Kapı yalnız Müzik ekrandayken ya da çalarken açıktır; çalma ve kitaplık bağdan habersizdir (`LinkShelf` yalnız DAO’ları kullanır). Sır `KeystoreApiKeyStore("bilgisayar")` içindedir, yedeğe girmez.

## 0.51.0: odalar gerçek kayıtlara göre (29.12.2026)

Eren "oda sesini her biri için daha gerçekçi yap" dedi. Hesap ölçümlerle karşılaştırıldı, sapan yerler düzeltildi (`RoomAcoustics`, `RoomSound`).

- **Karşılaştırma:** Traer ve McDermott'un (2016, PNAS) 271 gerçek yerde kaydettiği yankılar indirildi, bant bant sönme süresi (5-25 dB) ve doğrudan sesin geri kalana oranı kendimiz hesapladık. Kayıtlar uygulamada yoktur, yalnız sayılar koddadır.
- **Sönme süresi:** araba, banyo, oturma odası, merdiven ve metroda süre verilir (`measured`), eşyanın yutması bundan bulunur. Önce duvarlar ışın izlemeyle çözülür, kalan fark eşyaya yazılır.

| 1 kHz'de | Kayıt | 0.50.0 | 0.51.0 |
|---|---|---|---|
| Araba | 0,06 s | 0,09 | 0,06 |
| Banyo | 0,63 s | 0,76 | 0,63 |
| Oturma odası | 0,35 s | 0,40 | 0,35 |
| Merdiven (boş beton) | 1,56 s | 2,67 | 1,56 |

- Doğrudan sesin oranı ayarlanmadı, kendiliğinden tuttu: arabada kayıt 5,7 dB, hesap 5,6; banyoda -2,8 ve -2,5.
- **Kulak** (`Head`, `app/src/main/resources/bas.bin`): küresel kafa formülü yerine York Üniversitesi'nin SADIE ölçümü (KEMAR manken, Apache 2.0; Resonance Audio deposundaki dağınık alanda düzleştirilmiş kopya). 400 yön, 96 örnek, en az fazlı; hazırlayan betik `docs/arastirma/bas.py`. Her yansıma kendi yönünden gelir, tavan ve zemin de ayrılır. İki kulağın dağınık seste benzerliği aynı ölçümden. Kişiye özel değildir: önle arkayı herkes aynı kolaylıkla ayırmaz.
- **Hoparlörler** (`Speaker`): her yerin kendi düzeni, yönü ve gecikmesi vardır. Kulüp ve stadyumda sistemin bası 5-6 dB açıktır.
- **Tünel hatası:** tek tek yansımaların süresi sesin çıkışından sayılıyordu; 34 metre uzaktaki dinleyene doğrudan ses hiç gitmiyordu. Artık son sıradakine ses vardıktan sonra biter (`shown`). Aynı değişiklikle stadyumun karşı tribün yankısı da tek tek duyulur.
- **Ön yankı yok:** dağınık yankı, dinleyene ilk ses varmadan başlamaz.
- **Metal tını yok:** ikinci ve sonraki yansımaların yeri 12 santime kadar oynatılır (De Sena ve ötekiler 2015).
- **Etki** artık %100 gelir: %80, kulaklığın içindeki kuru sesi karıştırıp mekânı bozuyordu. Eski kayıttaki dokunulmamış %80 bir kez %100 olur.
- **Çıtlama:** oda değişince ses ayarı bir anda 1'e çekiliyordu, artık kayar.
- **Yürüyüş** (`RoomWalk`): dokunulan yere hızı sınırlı, hedefi geçmeyen bir yayla gidilir; tutulunca parmağa yapışır. Ses 60 ms'de bir aynı yerden yeniden hesaplanır; önceden işaret kayarken ses bir anda atlıyordu. Kımıldayan yokken kare istenmez, animasyon kapalıysa doğrudan geçilir.
- **Yeni yerler:** Metro (Boston Park Street), Sinema ve Spor salonu kayda göre; Kayıt stüdyosu dinleme odalarında hedeflenen 0,25 saniyeye, Amfitiyatro antik tiyatrolarda ölçülen yaklaşık 1 saniyeye göre. Yüzme havuzu malzemeden. Havuzun elimizdeki tek kaydı 0,7 saniyelik olduğundan havuz kayda göre ayarlanmadı, malzemeden hesaplandı.
- **Çıkan ses de ölçüldü:** bütün zincirden geçen tık, gerçek kayıtlarla aynı betikle ölçüldü. Örneğin spor salonu 1 kHz: kayıt 1,67, çıkan ses 1,63 s; metro 250 Hz: 1,99 ve 1,86 s.
- **Dayanağı zayıf olanlar:** kulüp, konser salonu, kubbe, tünel, stadyum malzemeden hesaplanır. Konser salonu, dolu Musikverein'in 2,0 saniyesine yakındır; kubbenin uzun bası Süleymaniye'de 100 Hz altında ölçülen 20 saniyeye kadar süren yankıyla uyumludur. Bu yerlerin bant bant ölçümlerine ulaşılamadı.


## 0.52.0: Audius, Jamendo ve sarınca mix (29.12.2026)

- `catalog/FreeMusic`: iki servis, hesapsız. Şarkı anahtarı `audius/ID` ve `jamendo/ID`; satırı öteki çevrimiçi şarkılar gibi saklanır ama videosu aranmaz (`FreeSource.of`).
- Audius'a herkes yüklediği için başkasının şarkısını koyan çok. Yalnız doğrulanmış sanatçılar alınır; ücretli, gizli ve kaldırılmış şarkılar elenir.
- Jamendo `client_id`'yi yalnız adresin içinde kabul eder. "Anahtar URL'ye girmez" kuralının bilinçli istisnası budur: gizli bir anahtar değil, uygulama kimliğidir. Yine de şifreli saklanır, günlüğe, hata iletisine ve yedeğe girmez. `client_secret` istenmez.
- İndirme izni sanatçınındır; izin yoksa `IZIN_YOK` ile durur, başka yerden aranmaz.
- YouTube vermezse `PlaybackSources` ve `DownloadEngine` aynı şarkıyı burada arar: ad ve sanatçı aynı, süre beş saniyeden yakın olmalı. Yanlış şarkı çalmaktansa hata verilir. İnternet yoksa denenmez.
- Çevrimiçi hiçbir şey açılmayacaksa (bağlantı yok ya da YouTube ara istedi) `skipBroken` sıradaki telefonda duran şarkıya geçer.
- Mix: `watchMix` hazır geçişi `offer` ile verir. Konum geçişin yerini geçtiyse `MixSides.late` kalan bölümde arar; yetişemezse dinlemeden sade geçer. Üç saniyeden az yer kaldıysa karışmaz.
- Ses hattının biçimi şarkı başlarken kurulur. Mix şarkı çalarken açılırsa 48 kHz olmayan şarkı karışamazdı; `RateProcessor.missed` bunu bilir, hat bir kez yeniden kurulur.
- Çevrimiçi şarkı karışmak için tam inmiş olmalı. İleri sarınca arada boşluk kalıyordu; `PlaybackSources.fetch` boşlukları doldurur, oynatıcıyla aynı yeri iki kez indirmez.
- `mixStatus` sıradaki geçişin halini taşır; liste sayfasındaki Mix satırı onu yazar.
- Akıllı listelerin kapağı saklanmaz: `CollectionViewModel.smart` her listenin sayısını ve ilk dört farklı kapağını verir, `SmartArt` çizer.

## 0.53.0: listede çekince arama (29.12.2026)

- `ui/collection/ListSeek`: `SeekPull` liste tepedeyken artan aşağı kaydırmayı alır, başlığın tepesinde o kadar yer açılır (kapak ve renkler uzar). `SeekField` geri ve menü düğmelerinin altından iner; düğmeler (`HeroBar`) kıpırdamaz, yazarken arama onların yerine çıkar. Yarıyı geçmeden bırakılırsa kapanır; liste yukarı kayarken önce arama kapanır. Yalnız parmak açar, savrulan liste açmaz.
- Yazarken başlık, Mix satırı ve sıralama listeden çekilir; yalnız bulunanlar kalır. Geri ve İptal sayfayı geri getirir.
- Düğme karşılığı sıralama satırındaki büyüteç; jest `pull_search` ayarıyla kapanır. Beş şarkıdan kısa listede arama yok.

## 0.54.0: telefonda altı oynatıcı (29.12.2026)

- `PhoneLook`: ilk oynatıcı (`FullPlayer`) ve `ui/tablet/looks/PhoneLooks` içindeki beş tasarım. Beşi açık katlanabilirin düzenlerinin telefona uyarlanmışıdır; düğmeler, söz ve sıra panelleri, cetvel ve saatli sıra aynı parçalardır (`LookParts`).
- Hepsi `PlayerSheetState`'in tek değerinden çizilir: mini oynatıcıdan büyür, çekince iner. Kapak mini kapağın yerinden gelir (`RisingCover`); tepedekiler sayfayla birlikte yükselir, yoksa sayfanın üst kenarından taşarlar.
- Akşam planı ve Açılan satır'da kapak ekranın tepesinde değildir; `playerGestures` yana kaydırmayı yalnız kapağın durduğu aralıkta alır (`coverTopPx`).
- Sıra bu beşinde ayrı pencere açmaz, oynatıcının içinde gelir. Geri önce sözleri ya da sırayı, sonra oynatıcıyı kapatır.
- Oynatıcı kapalıyken kurulu ama uykudadır (`isPlaying` false verilir). 600 dp'den kısa ekranda ilk oynatıcı kullanılır.
- Ayar `phone_look`, yedeğe girer; varsayılan ilk oynatıcı.

## 0.54.1: saatte sıra ve kapak (29.12.2026)

- Saat, araba ve kulaklık çalanı sistemin oturumundan okur; Media3 o oturuma bildirimin yetkilerini verir. Bildirimden `COMMAND_GET_TIMELINE` alınınca (24.12.2026, takılma için) hepsinde sıra boşalmıştı. Artık yalnız `SHOWN_QUEUE`'dan (1.000) uzun sırada kapanır, sıra kısalınca geri açılır.
- Kapağın adresi uygulamanın kendi klasörüydü, dışarıdan açılamazdı. `CoverProvider` yalnız kapak resmini, yalnız okumaya verir. Dışa açıktır ama adresinde kuruluma özgü rastgele bir giz vardır: çalanı göremeyen uygulama hangi kapakların olduğunu deneyerek öğrenemez.

## 0.55.0: DJ'in beyni (29.12.2026)

İş listesi `docs/dj.md`. Hepsi telefonda hesaplanır; dışarı hiçbir şey gitmez, dil modeli yoktur.

- **Dinlemenin anlamı** (`DjPlay.value`): bitirme, geçilen yer, başa sarma (`REPLAYED`), sesi açma (`LOUDER`), sözleri beş saniye açık tutma (`LYRICS`). Yalnız "sonraki"ye basılınca (`NEXT`) şarkıdan bir şey anlaşılır; başka liste açılması şarkının suçu değildir. `play_events.signals` 0 olan eski satırlar eskisi gibi okunur.
- **`DjKnow`**: geçmişten çıkan ilişkiler, hepsi -1 ile 1 arası. Yan yana dinlenenler (`together`), hangi şarkıdan sonra hangisi (`follows`), haftanın bu saati (`time`), aygıt (`place`), son üç haftanın eğilimi (`period`), bu oturum (`tonight`), sevilenlere benzerlik (`kin`), bıkkınlık (`tired`, `worn`). Oturum: arada otuz dakikadan az.
- **Tını** (`Timbre`, `song_shapes.sound`): ölçerken zaten hesaplanan bantlardan on altı sayı. Eski sürümde ölçülmüş şarkılar yalnız şarjdayken yeniden okunur (`measureSounds`). `METHOD` artırılmadı: vuruşlar değişmedi.
- **Konu** (`DjTopics`): sözlerdeki sözcükler sayılır, anlam çıkarılmaz; nakarat bir kez sayılır, belirsizse boş.
- **Tahmin** (`DjGuess`): on iki bilgiden şarkının bitirilme olasılığı. Her şarkıda gerçekle karşılaştırılıp ağırlıklar düzelir. Öğrenilen ağırlıklar baştakilerden kötü tahmin ederse baştakiler kullanılır. `dj_guess` ayarında, yedeğe girer.
- **Oturum** (`Dj`): bir şarkı geçilince bölümün kalanı yeniden tartılır (`adjust`), belirgin daha iyisi varsa çalan kesilmeden değişir (`DjDeck.swap`). Hiç duyulmamış bölümde ilk geçişte tanıdığa dönülür.
- **Nedenler** (`DjWhy`): yalnız ölçülmüş gerçekler; belirgin bir şey yoksa öyle yazar.
- Uydurma dinleyiciyle deneme `DjLearnTest`: kırk akşamda bitirilen şarkı payı artmalı ve öğrenmeyenden iyi olmalı.

## 0.56.0: set kurma (29.12.2026)

- **`DjPath`**: şarkılar tek tek değil birlikte seçilir. Her durakta en umutlu 24 yol tutulur; puan şarkının çekiciliği, öncekine uyması, hız ve ton yakınlığı, aranan hareketlilik ve süreden oluşur. Sıradan DJ bölümü de aynı yoldan geçer: aday sayısı üç katıdır, dördü ve sırası birlikte belirlenir.
- **`DjSet`**: gidiş (çizgi), süreli, yolculuk, uyku, koşu. Dörder dörder kurulur; son on beş dakika tek parçada kurulur ki süre tutsun. Şarkı yarıda geçilince kalanı yeniden planlanır, çalan kesilmez. Setin sonunda DJ yeni bölüm eklemez, müzik biter.
- **`DjOrder`**: yazılı isteğin şartları. "Bu gece", "yok", "olmasın" geçerse kural sayılır ve oturum boyunca bütün bölümlere uygulanır; sekizden az şarkı kalıyorsa kural konmaz ve söylenir. Yılı ya da havası bilinmeyen şarkı şarta uymuyor sayılır. Kural varken internetten bölüm eklenmez. Tanınmayan yazı eskisi gibi aranır.
- **Koşu**: `StepMeter` adım algılayıcısını yalnız koşu seti çalarken ve izin varsa dinler; adımlar saklanmaz. Hız yüzde 6'dan çok değişip 15 saniye öyle kalınca sıradakiler değişir. İzin yoksa elle seçilen adım kullanılır.
- **Uyku**: var olan uyku zamanlayıcısı eriyerek kısılacak biçimde başlar, DJ konuşmaz.
- **Saklanan set**: mix'i açık bir çalma listesidir. Geçişler ikiliye göre hep aynı çıktığı için ayrıca saklanmaz.
- Set ve kurallar bellektedir: uygulama tamamen kapanırsa sıradaki şarkılar kalır, set biter.

## 0.57.0: nakarat, birlikte çalma, ses, hikâye, ortak DJ (29.12.2026)

- **Şema 12**: `song_shapes.hook` (nakaratın yeri ve iki ucundaki vuruşlar) ve `song_stories`. Var olan satırlara dokunulmaz; eski şarkıların nakaratı nakarat seti isteyince aranır.
- **`HookFinder`**: ölçerken zaten çıkan on iki ses ve on iki bas sesi zaman içinde kendisiyle karşılaştırılır; başka yerde aynısı en çok geçen 20 saniye, daha yüksek ve girişi belirgin olan öne geçerek seçilir (Bartsch ve Wakefield 2005, Goto 2006'nın fikri). Çalınan bölüm nakarattan 8 saniye önce başlar, 56 saniyedir.
- **Nakarat seti**: `MixDirector` iki şarkıyı yalnız o bölümden ibaretmiş gibi görür (`onlyHook`), geçişi `Scout` her zamanki gibi arar. Mix ayarı kapalı olsa da bu sette açıktır. Karışım yetişmezse ya da oda açıksa `PlaybackService.watchHooks` bölüm sonunda sıradakinin nakaratına atlar. Kullanıcı bölümün dışına sararsa karışılmaz. Bu dinlemeler `HOOK` işaretlidir; DJ şarkının bitirildiğini ya da yarıda bırakıldığını sanmaz.
- **Bir arada çalma** (`MixStyle.MASH`): 32 ya da 48 vuruş. Önce gidenin davulu üstünde gelenin ezgisi, sonra gelenin davulu üstünde gidenin ezgisi. Yalnız vuruş ve ölçü başları kesin, hız farkı yüzde 5'ten az, tonlar komşu ve sesler sırayla söylüyorsa; uyan ikililerin yarısında yapılır.
- **`DjEars`**: `RECORD_AUDIO` yalnız mikrofona basınca istenir. Yalnız telefonun internetsiz tanıması (`createOnDeviceSpeechRecognizer`) kullanılır; internetli tanımaya kendiliğinden düşülmez. Dinlerken müzik durur. Duyulan, yazılmış istek gibi işlenir.
- **`SongStories`**: yalnız DJ'in şarkıları için, internet varken Türkçe Vikipedi'ye şarkının ve sanatçının adı gider. Madde adı birebir tutmalı, ilk paragraf sanatçıyı ve şarkı olduğunu söylemelidir; yoksa hiçbir şey gösterilmez. Metin maddenin kendi cümlesidir, kaynağıyla yazılır (CC BY-SA). Bulunamayana üç ay bakılmaz.
- **Ortak DJ**: paylaşım dili 4. Konuk kendi açarsa en sevdiği en çok 60 sanatçının adı ve 1-100 arası payı gider; dinleme geçmişi gitmez. Ev sahibinde yalnız bellektedir, birlikte dinleme bitince silinir. Seçimde payı ev sahibinin kendi olasılığıyla çarpılır: konuk DJ'i ele geçirmez.

## 0.58.0: Material teması (29.12.2026)

- **`Skin`** (`ui/theme`): görünüş `COVER` ya da `MATERIAL`; `theme` ayarı, yedeğe girer. `MainActivity` ayarı ve `dynamicDarkColorScheme`'i açılış ekranı kalkmadan yazar. Yalnız koyu: açık renkli zemin yoktur.
- Bileşenler iki görünüşte ortaktır, rengini `Ink` (yazı, simge), `Solid`/`OnSolid` (dolu düğme) ve `plate` (kart) üstünden alır. Yeni bileşende `Color.White` yerine bunlar kullanılır; kapağın üstündeki yazı ve çizilmiş sahneler dışında.
- Düz görünüşte çizilmeyenler: cam (`Glass`), kenar bulanıklığı (`Haze`, `edgeHaze`), akan zemin (`LiquidGround`), kapak ışığı (`coverGlow`), oynatıcının bulanık zemini (`Ambient`), DJ ufku, kar ve yılbaşı, panel arkası bulanıklığı. Tek bulanıklık oynatıcıda kapağın kenarıdır (`MeltingCover`, 20 dp).
- Bileşen ağacı görünüşe göre değişmez, yalnız renk ve çizim değişir: `return content()` ile başka yerden kurmak açık sayfayı çökertti (`SaveableStateProvider` anahtarı iki kez).
- **Expressive**: `GroupKey` (basınca genişleyen, köşesi değişen takım), `WorkLine`/`WorkSpin` (dalgalı çizgi, biçim değiştiren gösterge), `ProgressLine.wavy`, `flatArt` (`MaterialShapes` ve `Morph`). `flatArt` yalnız "Sana özel" rafında ve DJ kartında hareket eder.
- Yeni kütüphane yok; Material 3 1.5.0 içindekiler kullanıldı. Yazı tipi dört dosya, 540 KB.

## 0.59.0: usta DJ (29.12.2026)

- **`Hands`**: DJ çalarken `pro`. Geçişin niyeti iki şarkının hareketliliğinin farkıdır (`LibraryRepo.moods`); artıysa tırmanan kesimler, eksiyse eriyen biçimler öne geçer. Son iki geçişte duyulan biçim yapılmaz. Listelerin mix'inde `pro` yoktur: aynı ikili hep aynı geçişi alır.
- **Cümle** (`Heard.phrases`): bölüm yenilikleri dörtlü ve sekizli ölçü dizilişlerine katlanır; gelen şarkıda dolu bölümün başı da sayılır. Basın el değiştirdiği yer cümle başına gelsin diye bedele girer; kesin bir kural değildir, söz ortasında cümle başına zorlanmaz.
- **`Ride`**: iki şarkıda da söyleyen varken birinin ezgi katının ortası (180 Hz üstü) en çok 14 dB kısılır; bas el değiştirene dek söz gidenin, sonra gelenindir. Davul katı, yanlar ve bas kalır. Son iki vuruşta sıfırlanır ki canlı sese iz bırakmadan bağlansın.
- **Uzunluk**: 64 vuruş yalnız tonlar uyuyorsa, vuruşlar kesinse ve enerji yükselmiyorsa, en çok 33 saniye. Yüzde beşten çok tempo ayarı bedele girer: profesyonel setlerde tempo ayarlarının yüzde 86,1'i yüzde beşin altında (Kim ve ötekiler, ISMIR 2020; makalenin kendisi buradan açılmadı, rakam arama özetinden). Ton kaydırılmaz.
- **Bırakma** (`SongShape.leaves`): `Hook.last` son nakaratın bitişidir. Şarkının yüzde 62'si ve 100 saniyesi geçmediyse ya da 20 saniyeden az kazandıracaksa sonuna dek beklenir. Orada ölçülmüş ızgara olmadığı için vuruşlar okunan parçadan çıkarılır (`beatsIn`). Kullanıcı o yeri geçtiyse kapanış beklenir.
- **Set süresi**: `DjSong.heardMs` bırakılacak yeri sayar; setin son şarkısı tam çalar. Karışarak geçilen şarkı geçilmiş sayılmaz (`Dj.flowed`).
- **Yankı** (`MixProcessor.spills`): DJ'de şarkı elle geçilince son 375 ms, yeni şarkının başına beş kez azalarak biner. Aynı şarkıda sarınca olmaz.
- **Saklanan set** duyulan geçişlerle saklanır (`mix_choices`); erken bırakılan şarkıda geçişin biçimi aynı kalır, yeri şarkının sonuna çekilir.

## 0.59.1: Material teması kapaktan renk alır (29.12.2026)

- **`coverScheme`**: `coverColor`'dan koyu renk takımı. Ton ve doygunluk HCT'de, `androidx.core`'un `ColorUtils.M3HCTToColor` işleviyle; yeni kütüphane yok. Rollerin tonları Material'ın koyu düzenindekiler, karşıtlık bu yüzden kapaktan bağımsız. Doygunluğu 10'dan az kapak gri kalır.
- **`Skin.tint`**: `AppScreen` çalan şarkının rengi değişince çağırır; yedi adımda, 0,3 saniyede geçer. `Skin.wall` duvar kâğıdının renkleridir: şarkı yokken ya da `cover_tint` kapalıyken giyilir.
- Birim testte `android.graphics.Color` boş iskelet olduğu için `app/src/test/java/android/graphics/Color.java` aynı bit işlemlerini yapar; HCT hesabı gerçektir.

## 0.60.0: sıra sayfasında geçmiş (29.12.2026)

- Kaynak `play_events` (`PlaybackDao.recent`): son 300 dinleme, 5 saniyeden kısa olanlar ve dosyası kaybolanlar hariç. Şema değişmedi. Üst üste çalınan aynı şarkı bir satırdır (`pastDays`).
- Dokunulan şarkı `QueueEngine.insertNext` ile çalanın ardına konur ve oraya atlanır: "dokunulan çalar" kuralı bozulmaz, sıra da kaybolmaz. Çalan şarkıya dokununca başa sarar.
- Çalan şarkı bitene ya da geçilene dek geçmişe girmez; kaydı o an yazılır.

## 0.61.0: arama (29.12.2026)

- **`core/WordBook`**: metinlerin sözcükleri numaralanır; yazılan sözcük her şarkıyla değil bir kez dağarcıkla karşılaştırılır (`Likeness`). Yazım hatasını binlerce şarkıda ve bütün sözlerde hoş görmek böyle çabuk olur. Ölçüm (geliştirme makinesi): 5.000 şarkıda 42 ms, 3.000 şarkının sözünde 66 ms.
- **`LibraryIndex`**: telefondaki şarkılar; kitaplık değişince kurulur. Ara sayfası artık FTS'e değil buna sorar. FTS arabada ve ölçüm sayfasında durur.
- **`LyricsBook`**: üç ve daha çok sözcükte ağırlıklı pay en az 0,72, sıra payı en az 0,5; iki satır birlikte okunur. Bir iki sözcükte yan yana geçmesi istenir.
- **İnternette sözle bulma** (`OnlineSearch.heard`): hiçbir ad tutmuyorsa (`SearchBlend.spoken`) YouTube'un ilk dört sonucunun sözü lrclib'den istenir; yazılan gerçekten geçiyorsa satırıyla gösterilir. lrclib'e yalnız sanatçı ve şarkı adı gider, yazılan söz gitmez; o yalnız her aramada olduğu gibi YouTube'a ve kataloğa gider. "Sözleri internette bul" kapalıysa sorulmaz.
- **`SearchTaste`**: sevilen sanatçıya en çok 22, bilinen şarkıya 8 puan; yalnız adı tutan sonuca eklenir. Hesap ve veri telefonda kalır.
- **`SearchPlan.best`**: üstteki kart. Sıra: adı yazılan sanatçı, adı tam tutan telefondaki şarkı, internetteki, sözünden bulunan.
- **`RecentFind`**: son açılanlar, `recent_searches` ayarında satır satır; eski yazılı aramalar okunur. Yedeğe girmez.

## 0.62.0: DJ'in geçiş ayarları (29.12.2026)

- **`mix/DjMixing`**: çıkış (nakarat, son nakarat, son), giriş (baş, nakarat), uzunluk, kapatılan efektler, söze yer açma, yankı. `dj_mixing` ayarında tek satır; yedeğe girer. Yalnız DJ çalarken ve `dj_pro` açıkken geçer; listelerin mix'i etkilenmez.
- **Nakaratından girme**: `SongShape.entering`, `onlyHook` gibi başlangıcı `Hook.from` yapar ama şarkının sonu aynı kalır. Nakaratı ölçülmemiş ya da başta olan şarkı başından girer.
- **Nakaratta çıkma**: `Hook.to`. Girildikten sonra en az 40 saniye çalmayacaksa ya da sona 20 saniyeden az kaldıysa son nakarat kuralına düşer.
- **Kapatılan efekt**: `Hands.pick` önce uygunlardan açık olanı, yoksa aynı türden açık olanı seçer. Üst üste binenlerin ya da kesenlerin hepsi kapalıysa o tür geçiş hiç aranmaz; hepsi kapalıysa sade geçiş yapılır.
- Ayar değişince hazırlanan geçiş de yenilenir (`Wanted.mixing`). `SongShape.played` set süresine duyulacak kısmı verir.

## 0.63.0: hız ve bellek (29.12.2026)

Ölçümler geliştirme makinesinde, 5.000 şarkı ve 10.000 dinlemeyle; telefonda süreler daha uzundur, oranlar benzer beklenir.

- **`Median.slide` satır içi (`inline`)**: işleve verilen her sayı nesneye sarılıyordu. Bir geçişin dinlenmesi ve karıştırılması 1.238 MB geçici bellek harcarken 119 MB harcıyor. Aynı şarkılarda bulunan geçişler birebir aynı.
- **`Fft`**: çarpanlar basamak basamak art arda; ilk basamak çarpmasız. Sıcak döngülerde kare almak `pow(2)` değil çarpma.
- **`CalmWork`**: ses çözme, dinleme ve karıştırma iki iplikte, sıradanın biraz altında öncelikle. "Arka plan" düzeyine inmez, yoksa yavaş çekirdeklere kapanır.
- **`LibraryRepo.all`**: ekranların ortak şarkı listesi; bir sorgu, bir kopya. Yazdıktan hemen sonra okuyan `songs("")` kullanır.
- **`KeptOrder`, `LibraryIndex.renewed`**: adlar değişmediyse sıra ve arama dizini yeniden kurulmaz. Raftaki akıllı listeler yalnız sayısını ve kapaklarını okur (`CollectionRepo.shelfOf`). Şarkı bitince harcanan bellek 134 MB'tan 19 MB'a, işlemci 495 ms'den 297 ms'ye indi.
- **`AppContainer.rest`**: gözden kaybolduktan bir dakika sonra kapak belleği dörtte bire iner, `HotEngine` işi yoksa kapanır. Çalan sırada çevrimiçi şarkı varsa motor kalır.
- **Sözler**: satırların katmanı yalnız kayarken yenilenir (`slide`), her karede değil.
- **Düzeltilen iki hata**: `keepEngineWarm` ve `OnlineSongs.sharpen` çevrimiçi şarkıları yalnız telefondakileri veren listede arıyordu, hiç bulamıyordu.
- **Yapılmayan**: R8 (kod küçültme ve iyileştirme). Kazancı olur ama yanlış ayarlanırsa uygulama açılmaz; bu ortamda Android çalıştırılamadığı için denenmeden açılmadı.
