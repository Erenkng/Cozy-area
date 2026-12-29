# Kabul durumu

Aşama 0 için `docs/olcumler.md`.

## Aşama 1: Veri ve tarama (24.12.2026)

| Ölçüt | Sonuç | Not |
|---|---|---|
| Üç TSV'deki tüm satırlar geçiyor [Q21] | geçti | Ayrıca 200.000 rastgele başlıkta `TextRules.java` ile aynı sonuç (tek seferlik deneme) |
| 5.000 şarkıda arama telefonda 50 ms altında | denenemedi | Bilgisayarda en çok 3 ms. Uygulamadaki "Arama hızını ölç" telefonda ölçer |
| Dosyası silinen şarkı "eksik" oluyor, satırı ve beğenisi duruyor [F29] | birim testte geçti, telefonda denenemedi | |
| İzin reddedilince çökmüyor, ne yapılacağını söylüyor | denenemedi | Ekran yazıldı |
| Room şeması `sema.sql` ile aynı | geçti | `SchemaTest`. Tek fark: `player_state` CHECK kuralı Room'da yazılamıyor, sınıfın kendisi denetliyor |

## Aşama 2: Oynatma motoru (24.12.2026)

| Ölçüt | Sonuç | Not |
|---|---|---|
| 500 şarkı karışıkta tekrar ve liste dışı şarkı yok [Q34] | birim testte geçti | |
| Başka listeye dokununca eskisinden şarkı gelmiyor [Q35] | birim testte geçti | "Geri al" 5 saniye görünür |
| Zorla kapatma sonrası en çok 5 saniye fark [Q36] | telefonda denenemedi | Konum 5 saniyede bir ve her duraklatmada yazılır; kaydın geri okunduğu bilgisayarda görüldü |
| Uçak modunda soğuk açılış ve çalma [Q33] | telefonda denenemedi | |
| `set-enable-hardening throw` açıkken ekran kapalı çalma [Q26] | telefonda denenemedi | |

Bilgisayarda, kalıcı olmayan bir denemede (Robolectric, Android 17 görüntüsü) uygulama, servis ve gerçek Room birlikte açıldı. Karıştır, ekle, çıkar, taşı, liste değiştir ve geri al işlemlerinin her birinden sonra ekrandaki sıra oynatıcıdakiyle aynıydı. Test ortamında gerçek müzik dosyası yok; sesin telefonda geldiğini Eren doğruladı (24.12.2026).

## Aşama 3: Arayüz (sürüyor)

| Ölçüt | Sonuç | Not |
|---|---|---|
| Yön testi, 20 derece sapma [Q37] | geçti | `AxisLockTest`; ayrıca bilgisayarda gerçek ekranda sahte parmakla |
| Kapak %20 çekilince yerine döner [Q09] | geçti | Aynı şekilde |
| Beyaz, siyah, neon kapakta 4,5:1 [Q23] | geçti | `ReadableColorTest` |
| Mini oynatıcıda kenardan geri jesti şarkı değiştirmez [Q08] | geçti sayılır | Mini oynatıcıda yatay jest yok |
| Jestler kapalıyken her iş düğmeyle yapılıyor [Q11] | düğmeler var, anahtarlar yok | Ayarlar ekranı gelince |
| En büyük yazıda düğmeler taşmıyor [Q24] | denenemedi | |
| 1.000 satırda kare kaybı %1 altında | denenemedi | Telefon gerekiyor |

Bilgisayardaki deneme gerçek bir hata buldu ve düzeltildi: sırada satır taşırken panel de kayıp kapanıyordu.

Yapıldı: tema, bileşenler, mini ve tam ekran oynatıcı, kapak kaydırma, çift dokunma, sıra ekranı ve sürükleme, titreşim, animasyonların tamamı (`docs/tasarim.md`), Ana, Ara, Kütüphane > Şarkılar.

Kütüphane bölümleri, çalma listeleri (oluştur, ad değiştir, sil, ekle, çıkar ve geri al, sırala), çoklu seçim ve uyku zamanlayıcı (F15, v1'den öne alındı) da yapıldı. Çalma listesi işlemleri ve zamanlayıcının sesi kısıp durdurması bilgisayarda gerçek Room ve oynatıcıyla denendi; telefonda denenmedi.

Kaldı: satırı kaydırarak sıraya ekleme; ayarlar ve jest anahtarları; açık tema; JankStats ölçümü.

## Sanatçı bilgisi (24.12.2026)

Birim testler: eşleştirme, çevrimdışı okuma, kopan bağlantı, "yanlış" deme, toplu yenileme sınırı. Bilgisayarda bir kez denendi: gerçek MusicBrainz, Wikidata ve Vikipedi cevaplarıyla ayrıştırma ve sürüm 1 veritabanının yükseltilmesi (şarkı, beğeni ve liste korundu). Uygulamanın kendisinin internete çıkması ve uçak modundan dönünce tazelemesi telefonda denenmedi.

## Aşama 4: YouTube araması (24.12.2026)

| Ölçüt | Sonuç | Not |
|---|---|---|
| Boş, hatalı, API'si kapalı, kotası dolmuş anahtar için dört ayrı mesaj [Q13, Q14] | geçti | `YouTubeTest`, sahte HTTP sunucusu. Hatalı anahtar cevabı Google'dan gerçek; öteki ikisi belgelerdeki biçimle yazıldı |
| Anahtar logda, hata metninde, URL'de yok; tarayan test var | geçti | Aynı test: istek adresleri, istisnalar, önbellek ve kaynak kod taranır |
| `link.tsv` geçiyor [Q15] | geçti | `LinkParserTest` |
| Uçak modunda yerel sonuçlar var, YouTube bölümü durumu söylüyor | bağlantısızlık birim testte geçti, telefonda denenemedi | |

Gerçek bir anahtarla **hiç arama yapılmadı**: anahtar Eren'de. Anahtarın Keystore ile şifrelenmesi de yalnız telefonda denenebilir. İndirme düğmesi yalnız kuyruğa ekler; indirme Aşama 5'te.

## Çevrimiçi çalma (24.12.2026)

Birim testler: Hızlı ve Uyumlu mod sırası, geri çevrilen adres, motor güncelleme, hız sınırında bekleme. Bilgisayarda bir kez, gerçek Media3 ve yerel sunucuyla denendi: parça parça okuma, ortadan başlama, 403'te yenileme, internetsiz önbellekten okuma, sıraya ve listeye girme, kütüphanede görünmeme. YouTube'dan çevrimiçi çalmanın telefonda çalıştığını Eren doğruladı (0.8.0); bu ortamdan YouTube'a ulaşılamıyor. Aşama 0'daki Hızlı mod 403'ü burada da görülebilir; o zaman Uyumlu moda geçilir ve başlama yaklaşık 25 saniye sürer.

## Şarkı sözü ve çevrimiçi kalite (24.12.2026)

Birim testler: LRC ve LRCLIB biçimleri, eşleştirme, süre denetimi, çevrimdışı okuma, izin kapalıyken istek gitmemesi, kelime dolumu, etiketteki söz. Bilgisayarda bir kez: 153 gerçek LRCLIB kaydının hepsi okundu, canlı aramada üç şarkının sözü bulundu, olmayan şarkıya söz yakıştırılmadı, sürüm 1 veritabanı sürüm 3'e yükseldi. Sözün sesle aynı anda aktığı ve kalite seçiminin gerçek YouTube'da çalıştığı **telefonda denenmedi**.

## Aşama 5: İndirme (24.12.2026)

| Ölçüt | Sonuç | Not |
|---|---|---|
| İptal, ağ kesilmesi, öldürülme, yer kalmaması sonrası doğru yerden sürüyor, geçici dosya kalmıyor [Q16-Q18] | birim testte geçti, telefonda denenemedi | `DownloadEngineTest`, sahte motorla |
| `fast` bozulunca `compat`'a geçiyor [Q30] | birim testte geçti | Olmazsa motoru güncelleyip yeniden dener |
| Yalnız video biçimi varsa inmiyor [Q31] | birim testte geçti | |
| İnen şarkı bittiği anda kütüphanede ve çalınabilir | veritabanı kısmı bilgisayarda geçti, MediaStore'a yazma denenemedi | Telefon gerekiyor |
| İndirme sürerken çalan müzik takılmıyor | denenemedi | Telefon gerekiyor |

Opus komutu bilgisayarda gerçek yt-dlp 2026.12.12 ile denendi: yeniden kodlamadan `.opus` çıktı. Aşama 0'daki ölçümler tamamlanmadan bu aşamaya Eren'in kararıyla geçildi.

## Katalog araması ve hazır listeler (24.12.2026)

Birim testler: gerçek Deezer ve Apple cevaplarından örnekler, 12 saatlik saklama, internetsiz açılma, video eşleştirme, harmanlama. Bilgisayarda gerçek servislerle bir kez: Ana ekranda 11 liste, Apple listesinde 50 şarkı, arama sonuçları geldi; katalog şarkısı indirilince aynı satır dosyaya döndü. Şarkının YouTube'daki karşılığını bulma ve motorla arama **telefonda denenmedi**.

## Çeviri, kapak geçişi, karıştırma biçimleri, etiketleme (24.12.2026)

Birim testler: çeviri akışı (sahte çevirmenle), istatistik parçalarının manifestte çıkarılması, beş karıştırma biçimi, ad temizleme, etiket eşleştirme. Bilgisayarda bir kez: gerçek Deezer ile dağınık adlı 6 dosyadan 5'i doğru etiketlendi, tanınmayan kayıt etiketsiz kaldı; sürüm 1 veritabanı sürüm 4'e yükseldi; gölgelendiriciler CanvasKit'te çizildi. **Telefonda denenmedi:** ML Kit'in dil indirmesi ve çevirisi, kapak efektlerinin akıcılığı ve pil etkisi.

## Büyüyen düğmeler ve kulaklık şarjı (24.12.2026)

Bilgisayarda ekran görüntüsüyle görüldü: üç düğmenin büyüyüp kapanması, geri tuşu, şarjlı ve şarjı okunamayan kulaklık kartı (değerler elle verildi). **Telefonda denenmedi:** izin sorusu, gerçek kulaklığın şarjının okunması, animasyonun akıcılığı.

## Takılma, sıra paneli, yüzen mini oynatıcı, sanatçı sayfası (24.12.2026)

Bilgisayarda: sıra panelinin önce tam ekran açılıp yarıya düştüğü görüldü, düzeltmeden sonra tek yönde açıldı. Kapak geçişi, hapın ekrana büyümesi ve dört ekran görüntüyle denetlendi; renk ağı CanvasKit'te çizildi. 1000 şarkılık sırada uzun karelerin %96'sı çizim çıktı, uygulama kodunda tıkanma yok. **Telefonda denenmedi:** gerçek kare hızı, release sürümün kurulması ve motorun onda çalışması, sanatçı bilgisinin gelmesi.

## Kitaplık rafı, liste sayfası, söz ekranı, çok dilli çeviri (24.12.2026)

Bilgisayarda ekran görüntüsüyle görüldü: raf (liste ve ızgara), süzgeç, liste sayfası, denetimlerin 5 saniyede çekilip dokununca dönmesi, sıra paneli. Birim testler: satır satır dil, söz yaylarının sıçramaması, çerçeveli kapak, sanatçı yedeği, sanatçının bütün şarkıları. Canlı Deezer'da bir sanatçının şarkı sayısı 50'den 206'ya çıktı. **Telefonda denenmedi:** açılış animasyonu, kapakların yenilenmesi, dillerin toplu inmesi, iki dilli sözün gerçek çevirisi, akıcılık.

## Şarkı paneli, satırı çekme, sanatçı rafları, sıvı zemin (24.12.2026)

Bilgisayarda görüldü: sağa ve sola çekme (sıra uzadı, beğeni değişti), basılı tutunca panel, liste indirme düğmesi, gerçek Deezer verisiyle sanatçı sayfası, çevirinin büyük yazılması. Spotify'ın davranışı arama sonuçlarından alındı; kaynak sayfalar buradan açılamadı. **Telefonda denenmedi:** jestlerin hissi ve titreşimi, liste ekrandayken inmesi, sözlerin akıcılığı.

## Dolu Ana ekran, yeni Ayarlar, vuruşa uyan zemin, çeviri düzeltme (24.12.2026)

Birim testler: haftanın özeti, karışımların gün boyu aynı kalması, vuruşun duyulduğu anda yükselmesi (yapay davul sesiyle), elle düzeltilen satırın korunması. Ekranlar bilgisayarda görüldü; sürüm 1 veritabanı sürüm 5'e yükseldi. **Telefonda denenmedi:** vuruşun gerçek şarkıda sesle eş zamanlı olması, Bluetooth kulaklıkta gecikme.

## Yeni logo ve renkler, karşılama, üçlü indirme, DeepL (24.12.2026)

Birim testler: üç şarkının birlikte inmesi, dördüncünün yer açılınca başlaması, birinin iptali, hız sınırından sonra tek tek düzene dönmesi; DeepL isteğinin biçimi, anahtarın gövdeye ve hata metnine girmemesi, hak bitince beklemesi, telefondaki çeviriye dönmesi; renklerin tek aileye toplanması. Açılış, karşılama, Ayarlar ve indirme ekranı bilgisayarda görüldü.

**Denenmedi:** gerçek YouTube ile üçlü indirme ve kazanılan süre, gerçek DeepL anahtarı, sistem açılış animasyonunun telefondaki akıcılığı, sürüm 5'ten 6'ya geçiş telefonda.

## Kapak renginde söz zemini, düz çizgi, çeviriyi yenileme (24.12.2026)

Birim testler: kapaktaki renklerin karışmadan gelmesi, zeminde beyaz yazının okunması, yenilemenin seçilen modelle yapılması, olmazsa eski çevirinin kalması. Zeminin rengi sekiz örnek kapakla, yenileme paneli bilgisayarda görüldü.

**Denenmedi:** gerçek kapaklarda ve telefonda zeminin rengi, vuruşun yüzde 25 hissi, DeepL'in iki modeli gerçek anahtarla.

## 0.19.0 (24.12.2026)

Birim testler: bağlantı tanıma, CSV ve metin okuma, Spotify ve Apple sayfası, sürüm seçimi. Bilgisayarda, gerçek veritabanı ve ağla: liste işlemleri, tasarlanan kapak, beğenme, arama, takip, karışımlar, Deezer listesi, radyo, keşif, metinden aktarma, sıra, karıştırma, tekrar, hızlı atlama, kaydırma. Spotify ve Apple Music sayfaları gerçek birer listeyle okundu. Şarkı geçişi kare kare ölçüldü: kareler arası en büyük değişim 10,1'den 2,9'a, son karedeki sıçrama 4,25'ten 0,05'e indi.

**Denenmedi:** telefonda widget düğmeleri (uygulama kapalıyken de), geçişin akıcılığı, tam çözünürlükte söz zemininin pil ve ısı etkisi, gerçek tablet, kısaltılmış paylaşım bağlantıları, sürüm 6'dan 7'ye geçiş telefonda.

## 0.20.0 (24.12.2026)

Birim testler: NFC iletileri, iki telefonun bütün konuşması gerçek bir soketle (al, gönder, reddet, zaten olan, aktarılamayan, yabancı telefon, kopma), sürüm okuma ve karşılaştırma. Bilgisayarda: paylaşma ekranının bütün adımları, gelen listelerin kurulması, GitHub'a sürüm sorma.

**Denenmedi, iki telefon gerekiyor:** NFC ile bulunma, Wi-Fi Direct bağlantısı ve hızı, dalganın akıcılığı. **Telefonda denenmedi:** güncellemenin inip kurulması; ancak 0.20.0'dan sonraki ilk sürümde görülür.

### Gece eklenenler (25.12.2026)

Birim testler: yedeğin yazılıp okunması ve eşleşmesi, eşitleyicinin her bandı ve taşmaması, kopya bulma, ay ve yıl özeti. Bilgisayarda gerçek veritabanıyla: yedekle, sil, geri yükle, iki kez yükle; düzenleme, birleştirme, silme, sözlerde arama, söz dosyası. Uygulamada rastgele 700'den çok dokunuş ve kaydırma, telefon ve tablet boyunda.

**Bulunup düzeltilen:** sıra paneli açıkken şarkı değişince çökme; şarkı taşınırken sıra ilerlerse yanlış şarkının taşınması; tablette sözlerin hiç görünmemesi.

Veritabanı: 1-6 arası bütün eski sürümler içinde şarkı, liste, geçmiş ve sözle kurulup 7'ye geçirildi, hepsi yerinde. Telefondaki gerçek dosyayla denenmedi.

**Denenmedi:** ekolayzırın kulaktaki sesi, dosya seçici, Android'in silme onayı, telefonda hız ayarı.

## 0.21.0 (25.12.2026)

Birim testler: kayıpsız seçimi (izin, sürüm, süre), motorun FLAC'ten YouTube'a dönmesi, dosya indirme ve parmak izi, söz dosyasının adı ve içeriği. Gerçek arşivle: netlabel şarkıları bulundu; Tarkan ve Daft Punk için beklendiği gibi bir şey bulunmadı.

**Denenmedi:** arşivden gerçek bir FLAC'in baştan sona inmesi (bu ortam dosya sunucularına kapalı), telefonda `.lrc` dosyasının `Music/Muzik` içine yazılması.

## 0.22.0 (25.12.2026)

Birim testler: sunucuda ve klasörde bulma, giriş, yanlış adres ve türler, parolanın açık gönderilmemesi, şifresiz bağlantının yalnız ev ağında olması. Sahte sunucuyla.

**Denenmedi:** gerçek bir Navidrome ya da NAS ile, telefonda yerel ağ izni.

## 0.23.0 (25.12.2026)

Birim testler: DJ'in bölümleri, dinlenme süreleri, tekrar etmemesi, tür öğrenmesi, istekleri anlaması, iki atlamada değişmesi, yavaş ve kesik internette yerelle sürmesi, başka liste açılınca bitmesi. Ses zenginleştirme: kesiğin bulunması, eğim, kayıpsız sesin hiç değişmemesi. Gerçek MP3 ve AAC (64 kb/s, üretilmiş ses): MP3'te 17-19 kHz aslından 68,8 dB eksikken 4,1 dB eksik; vuruşlarla uyumu 0,95. 8 saniyelik ses bilgisayarda 45 ms'de işlendi.

**Bulunup düzeltilen:** DJ'in açılamayan şarkıları "beğenilmedi" sayıp sürekli bölüm değiştirmesi; servis açılırken ilk sözün kaybolması.

**Denenmedi:** telefonun Türkçe sesi ve sözcüklerle uyumu, müziğin konuşurken kısılması, zenginleştirmenin gerçek şarkıda kulağa nasıl geldiği, animasyonun akıcılığı.

## 0.24.0 (25.12.2026)

Düzen seçimi birim testte: Galaxy Z Fold, Pixel Fold ölçüleri, yarı açık durumlar, tabletler. Bilgisayarda gerçek uygulamayla 750 x 832, 832 x 750 (masada) ve 411 x 960 (kapaklı, yarı açık) ekran görüntüleri; menüler iki yanda da kıvrımı kesmiyor.

**Denenmedi:** gerçek katlanabilir. Kıvrımın yarı açık olduğu bilgisayarda taklit edildi; açıp kaparken geçişin akıcılığı görülmedi.

## 0.25.0 (25.12.2026)

Birim testler: EBU Tech 3341'in işaretleri üç örnekleme hızında 0,1 içinde; kazanç sınırları, albüm, ortanca, kayma, sarılan şarkının ölçülmemesi. Ölçer dört dosyada `ffmpeg ebur128` ile 0,1 LUFS içinde aynı. Gerçek ExoPlayer ile (bilgisayarda) biri farklı örnekleme hızında üç şarkı boşluksuz çalındı: 294.000 örneğin hepsi doğru kazançla çıktı.

**Denenmedi:** telefonun çözücüsüyle dosya ölçümü ve süresi, şarjdayken arka planda ölçüm, kulakla karşılaştırma.

## 0.25.1 (25.12.2026)

Ekran görüntüsüyle: iki satırlık ad, açık ve masada katlanabilirde şarkı geçişinin ortası, Paylaş sayfası ve kod ekranı. Birim test: kodla buluşma gerçek soketle, aynı kodun iki telefonda aynı anahtarı vermesi.

**Denenmedi:** iki gerçek telefonla NFC ve Wi-Fi Direct (hatalar kod okunarak bulundu), son kullanılanlardan silince sesin kapanması.

## 0.26.0 (25.12.2026)

- **Vuruş bulma, gerçek müzik:** özgür lisanslı arşivden (FMA) sekiz türde 112 parça, 30'ar saniye. 85'inde ızgara güvenilir çıktı; bunların %62'sinin temposu tam sayı (rastgele olsa %24). Bağımsız bir yöntemle (Ellis 2007) uyum güvenle birlikte artıyor; ayrıldıkları elektronik parçalarda davullar bizim bulduğumuz yerde. Güven eşiği buna göre seçildi.
- **Oynatma, gerçek ExoPlayer ile bilgisayarda:** 48 ve 44,1 kHz şarkılar; iki dikişte sıçrama yok, gelen örneği örneğine sürüyor, bildirilen süre doğru. Çözücü 1.237 kare kaydırılınca yer tam bulundu. Yanlış karışım verilince karıştırılmadı. Karışımın ortasında geri sarınca yeniden kuruldu.
- **Servisle uçtan uca:** eski veritabanı (sürüm 1) 8'e geçti, şarkılar ölçüldü, geçiş kendiliğinden hazırlanıp çaldı.
- **Bulunup düzeltilen:** 44,1 kHz şarkının sonunda sonsuza dek ses verilmesi; geçişten sonra sürenin yanlış sayılması; tekrar eden şarkının susması.

**Denenmedi:** telefonda kulakla, telefonun çözücüsüyle hazırlama süresi, Bluetooth kulaklıkta geçiş anı.

## 0.27.0: katlanabilir geçişi (25.12.2026)

- Geçti (bilgisayarda, ekran 384×832 ile 750×832 arasında değiştirilip kare kare): mini oynatıcıdan açılış, tam ekrandan açılış, kapanış, kaydırma yerinin korunması, açıkken döndürünce geçişin oynamaması.
- Denenmedi: gerçek katlanabilir. Akıcılık ve ekran değişirken geçişin başından ne kadarının göründüğü yalnız telefonda anlaşılır.
- Geçti (birim test): yankılı geçişte iki uç örneği örneğine, kesim ölçü başında, yankı sönüyor; çeviri yalnız istenen şarkıda; kopyalanan bağlantılar ve birden çok liste. Karışımın yüksekliği üç türde de çukurlaşmıyor.
- Geçti (ekran görüntüsü): DJ sahnesi, kart, konuşurken oynatıcı, söz satırının gelişi ve gidişi, telefonda söz düğmeleri, katlanabilirde söz satırı.
- Geçti (gerçek ağ): Spotify şarkı sayfası 40 şarkıda 3 saniye.
- Denenmedi: geçişlerin kulağa nasıl geldiği, çevrimiçi şarkıda karışım (telefonda gerçek akışla), 1000 şarkılık taşımanın baştan sona süresi.

## 0.28.0: bulanık cam (25.12.2026)

- Geçti (ekran görüntüsü, ilk Android 17 yolu ve 17.2 yolu ayrı ayrı): on iki öğenin hepsi; yenilik ekranının dört sayfası; küçülen çubuktan oynatıcının açılışı; geri giderken bulanıktan nete; katlanabilir düzen değişmedi.
- Denenmedi: gerçek telefonda akıcılık, pil ve ısınma; Samsung'un "animasyonları azalt" ve "saydamlığı azalt" ayarlarıyla görünüm.

## 0.29.0: mix ve akıcılık (25.12.2026)

- Geçti (gerçek ExoPlayer ile bilgisayarda, çözücü altı kat hıza kısılarak): karışımdan sonra ses boşalmıyor; 48 ve 44,1 kHz, kaymış çözücü, karıştırılamayan şarkı ve karışırken geri sarma.
- Geçti (birim test): atarken yalnız duyulan kadar ses verilmesi, bildirilen konum, karışımın ilerlemesi; mix'in hemen başlaması, çalan şarkının kesilmemesi, sonda uzaması, tekrar etmemesi, internet yokken sıranın bozulmaması.
- Geçti (ekran görüntüsü): yazının oynatıcıda, mini oynatıcıda ve tablette görünüşü, Mix sayfası, ana ekran, yenilikler, sıra panelinin arkası, dokundurmanın adımları. Dokundurmanın ışıkları ayrıca çizilip bakıldı.
- Denenmedi: YouTube'un mix ve liste araması gerçek ağda (bu bilgisayardan YouTube kapalı; adreslerin yt-dlp'nin doğru okuyucusuna gittiği ve satırların okunduğu denendi). Telefonda akıcılık, pil, sesin kulağa gelişi ve iki telefonla dokundurma.
- Geçti (bilgisayarda, Android 16 görüntüsü): uygulama açılıyor; ana ekran, arama, oynatıcı, sıra paneli ve buluşma ekranı. Lint Android 16'da olmayan başka çağrı bulmadı. Denenmedi: Android 16'lı gerçek telefon.

## 0.29.1: alt çubuk (25.12.2026)

- Geçti (ekran görüntüsü): ana ekran, kaydırılmış hali, arama, kitaplık, artı menüsü, mini oynatıcıdan tam ekrana açılış.
- Denenmedi: dokundurma ışığının yeni hızı, iki gerçek telefonla.

## 0.30.0: araba ve buluşma (25.12.2026)

- Geçti (bilgisayarda, gerçek Media3 bağlantısıyla): dört sekme ve altları açılıyor, bütün resimler okunuyor; listeden şarkı, karışık çal, karışım; "kum saati çal" sanatçıyı buluyor; arama. Oynatıcıdaki öğe ile sıradaki öğe aynı.
- Geçti (birim test): araç kimlikleri.
- Geçti (çizim): buluşmanın bütün akışı kare kare, uygulamadaki gölgelendiricilerle; ekran görüntüsünde yazıların sırayla gelişi ve yenilik sayfaları.
- Denenmedi: gerçek araba ya da Android Auto uygulaması, araçta DJ ve mix, sesli yardımcı; iki telefonla buluşma, animasyonun telefonda akıcılığı.

## 0.30.1: düzeltmeler (25.12.2026)

| Ölçüt | Durum |
|---|---|
| Bildirim (sıraya eklendi, mix hazırlanıyor) alt çubuğun bulanıklığının üstünde, tamamı görünür | Geçti (ekran görüntüsü) |
| Mini oynatıcıda ve çalma düğmesinde bekleme halkası tam çember, kuyruğu eriyen ışık | Geçti (ekran görüntüsü) |
| "Havayı değiştir" ve "Bundan az çal" çalma düğmesiyle aynı hizada, simge düzgün, DJ çalışırken döner | Görüntü geçti; dönüş telefonda görülecek |
| Oynatıcıdaki DJ yazısı canlı zeminli, "Kayıpsız" ile yan yana | Geçti (ekran görüntüsü) |
| Sanatçı sayfasındaki bitişik düğmelerin kenarı köşelerde sürekli, indirme hücresini doldurur | Geçti (ekran görüntüsü) |
| Söz ve çeviri ayarları açıkken takılma yok | Arkadaki çizim durduruldu; akıcılık telefonda görülecek |
| Sekmeye dönünce açık sayfa yerinde; aynı sekmeye yeniden basınca başa döner | Test ve ekran görüntüsüyle |
| Sayfa geçişi takılmaz | Kayarken yeniden çizim kaldırıldı; akıcılık telefonda görülecek |

## 0.31.0: bilgisayar uygulaması (25.12.2026)

| Ölçüt | Durum |
|---|---|
| Seçilen yerleşimin on parçası da var ve çiziliyor | Geçti (paketlenmiş uygulama, 29 şarkılık örnek kitaplıkla) |
| Kitaplık tarama, kapak, çalma, sıra, kaldığı yerden sürme | Geçti (birim test ve gerçek pencere) |
| Karışım kare kare oturur, kol elle itilince iki şarkı duyulur | Geçti (birim test, üretilmiş ses) |
| Kodla eşleşme, yanlış kod, kopunca kendiliğinden bağlanma, eşleşmeyi kaldırma, eşitleme, kumanda | Geçti (iki tarafın gerçek kodu, aynı makinede gerçek ağ üstünden) |
| Kurulum dosyası Windows'ta kurulur, araçları ve kasası çalışır | Kurulum, ffmpeg, yt-dlp, kasa, tarama, çalma ve ekranlar geçti; pencere açılıp kapanıyor, kaldırınca kitaplık duruyor (GitHub'ın Windows makinesi, her değişiklikte yeniden) |
| Bilgisayarda oynatıcı ortada toplu, altındaki içerik aşama aşama bulanık | Geçti (ekran görüntüsü, 980 ile 1920 arası) |
| Telefonda "Bilgisayar" sayfası | Geçti (ekran görüntüsü) |
| Uygulama telefonda ve tablette Ana sayfada açılır | Geçti (ekran görüntüsü) |
| Uzun şarkı adı söz satırına binmez, kayar | Geçti (ekran görüntüsü) |
| Gerçek sanatçı ve ad bulunur | Geçti: gerçek katalogdan 512 şarkının 22 biçimde bozulmuş adlarıyla, hiç görülmemiş 480 örnekte %98,8 doğru, %0 yanlış, %1,2 emin değil. 430 tuzakta (olmayan şarkı, cover, iki parçalı ad) %0 yanlış. Örnekler aynı katalogdan üretildi; gerçek dosyalarda oran daha düşük olabilir |
| DJ'in en az 1000 sözü var, kümesi bitmeden yinelenmez | Geçti (birim test) |
| Bir kez çevrilen satır yeniden çevrilmez | Geçti (birim test) |
| Vuruş bulma | Elle işaretli 500 parçada (çapraz doğrulama): dans, pop, rock, rap, reggae, country, metal türlerinde parçaların %79'unda %95,8 doğrulukla karar verir. Klasik, caz ve blues çoğunlukla güvensiz sayılır |
| Ölçü başı | Aynı parçalarda, motorun emin olduğu yerlerde %89 (önceki motor %36). Ağırlıklar da bu parçalardan bulundu; ayrı tutulan dört dörtlük parçalarda %96 |
| Ton | Uzmanların işaretlediği 93 parçada emin olduğu %79'da uyumlu olma %81 (önceki motor %69) |
| On iki geçiş efekti: başı giden, sonu gelen, çıt ve taşma yok, kesimlilerde gelen tam ölçü başında | Geçti (birim test, üretilmiş ses; her birinin tayfına bakıldı) |
| Mixler aramada, ana sayfada, kitaplıkta, sanatçı sayfasında; hazırlanırken ışıyan yazı | Geçti (derleme ve bilgisayarda ekran görüntüsü) |
| Tablette sekmeler, söz ve oynatıcı görev çubuğunun üstünde aynı çizgide, saatin altında; düğmeler kenardan eşit uzak | Geçti (ekran görüntüsü: 1280 x 800, 800 x 1280, 816 x 616) |

- Denenmedi: yeni geçişlerin kulağa gelişi, telefonda; YouTube'dan gerçek mix.
- Denenmedi: gerçek telefon ile gerçek bilgisayar aynı modemde; Windows'ta sesin kulağa gelişi, medya tuşları, saat yanı simgesi; YouTube'dan çalma ve indirme (bu makinelerden YouTube'a ulaşılamıyor); ekran kartıyla akıcılık.

## 0.33.0 (25.12.2026)

| Ölçüt | Sonuç |
| --- | --- |
| Öneri bilinen, dinlenmiş ya da sevilmeyen sanatçının şarkısını vermez; aynı gün değişmez; sanatçı başına en çok iki şarkı | Geçti (birim test) |
| Sakin ve hareketli karışım ayrılır, yarım tempo aldatmaz | Geçti (birim test) |
| On beş kapağın her biri ayrı desende hareket eder | Geçti (gerçek gölgelendiriciyle, bilgisayarda video) |
| Karşılamanın altı sahnesi, dokunma, son çekim | Geçti (gerçek gölgelendiriciyle, bilgisayarda video) |
| Öneri rafları ana sayfada | Geçti (ekran görüntüsü, örnek verilerle) |
| Jessica'nın Türkçesi anlaşılır | Geçti (bilgisayarda: üretilen beş cümle sesten yazıya geri çevrildi, neredeyse sözcüğü sözcüğüne aynı) |
| "S" sesleri patlamaz | Geçti (ölçüm: ünlülere göre +6,2 dB'den -8,0 dB'ye) |
| DJ günün saatine, araya ve geçilen şarkılara göre konuşur | Geçti (birim test) |
| Yabancı dinleyene yabancı türler, Türkçe dinleyene Türkçeler önce gelir | Geçti (birim test) |
| Ayarlarda arama Türkçe harf ayırmaz, adında geçeni öne alır | Geçti (birim test) |
| Kar "Hiç" iken ağaç ve ışıklar da yok; ağaç 7 ocaktan sonra gider | Geçti (birim test) |
| Kar ayarlarda, kitaplıkta, aramada ve ana sayfadaki kartlarda birikir | Geçti (ekran görüntüsü) |
| Süsler kaydırınca ve dokununca savrulur, sonra durur; ip uzamaz, sert sarsıntıda dağılmaz | Geçti (birim test ve gerçek çizimle, bilgisayarda) |
| Kar, ağaç, savrulan kar, söz zemininde renk geçişi, mini oynatıcının yarısı cam | Geçti (gerçek çizimle, bilgisayarda video) |

- Denenmedi: Jessica'nın telefonda indirilmesi, üretim hızı ve sesi; karın ve söz geçişinin telefondaki akıcılığı; gerçek kitaplıkla tür sırası.
- Denenmedi: gerçek dinleme geçmişiyle önerilerin isabeti; kapakların ve karşılamanın telefondaki akıcılığı; indirme sayfasında kapak, telefonda.

## 0.34.0: yılbaşı (26.12.2026)

| Ölçüt | Sonuç |
| --- | --- |
| Kalan süre gece yarısında biter; gösteri yılda bir kez, ilk üç günde açılır | Geçti (birim test) |
| Hediye gün içinde değişmez, telefondaki bir şarkıdır, yeni çalan seçilmez | Geçti (birim test) |
| DJ yılbaşı sözünü günde bir kez, yalnız ayar açıkken söyler | Geçti (birim test) |
| Geri sayım, hediye kutusu ve içinden çıkan şarkı, havai fişek, gösteri, oynatıcıdaki ışıklar ve çizgi | Geçti (ekran görüntüsü) |
| Pil tasarrufu açılınca nedeni ana sayfada ve ayarda yazar, kapanınca kar kendiliğinden başlar | Geçti (ekran görüntüsü) |

- Denenmedi: havai fişeğin ve müzikle parlayan ışıkların telefondaki akıcılığı; gerçek gece yarısı geçişi.

## 0.35.0: karıştırma motoru, arama, kitaplık, performans (27.12.2026)

| Ölçüt | Sonuç |
| --- | --- |
| İki ses birlikte duyulmaz | Gerçek 32 şarkının 45 geçişinde birlikte duyulan süre ortalaması 0,24 saniyeden 0,05 saniyeye indi (sesi motorun kendi kulağı ölçtü) |
| Hız değişince ton değişmez | Geçti (birim test); önceki motorda en kötü onda birlik dilimde 130 sent kayıyordu |
| Yükseklik oynamaz | 127 geçişte bir saniyedeki en büyük sıçrama 7,7'den 6,3 dB'ye, en kötü onda bir 14,1'den 11,5'e |
| Oynayan davul üst üste binmez | Hızı uyan 67 ikiliden 9'unda davul 43-77 ms oynuyor; hepsi başka geçişe döndü |
| Karışımın iki ucu şarkının kendisi, çıtırtı yok | Geçti (birim test ve 127 gerçek geçişin taranması) |
| "lana del rey dealer" ve yanlış, ters, kısa yazımları aslını verir | Geçti (birim test) |
| Yalnız sanatçı adı en çok dinlenenleri, kısaltılmış ad şarkıyı verir | Geçti (gerçek katalogda 20'şer arama: 18'den 20'ye) |
| Performans seçimi takılınca hafifler, gidip gelmez | Geçti (birim test) |

- Sonradan eklenenler: çevirinin asıl sözle ilerlemesi, parantezin ayrılması, DJ duygusunun seçimi ve saklanması birim testten geçti. Yenilik ekranı, hap, cam düğme, DJ duyguları ve sıra başlığı ekran görüntüsünde denetlendi. Spotlar ve söz satırları gerçek gölgelendiriciyle bilgisayarda çizildi.
- Denenmedi: kulaklık adının telefonda anında gelmesi; indirdikten sonra kendiliğinden kurulum; kapağın ve söz zemininin gerçek karışımda artık sıçramadığı (nedenleri kodda bulundu ve düzeltildi); duyguya göre internetten gelen listeler.
- Denenmedi: geçişlerin kulağa gelişi telefonda ve kendi şarkılarınla; hazırlık süresi telefonda (bilgisayarda 1-3 saniye); performans ayarının telefondaki etkisi; Türkiye'den katalog araması.

## 0.35.1: YouTube arası (27.12.2026)

| Ölçüt | Sonuç |
| --- | --- |
| Robot sorusunda öteki yol, sonra yeni motor denenir | Geçti (birim test) |
| Ara 2 dakikadan başlar, uzar, başarıda sıfırlanır; arada istek gitmez | Geçti (birim test) |
| Karışımın ortasında ses susmaz, doğru yerden sürer | Geçti (gerçek oynatıcı, üç geçiş, boşluk 0 ms; telefonda denenmedi) |
| Çift dokunuş, kış ayarları, sıra adı, çevirideki parantez | Birim test ve ekran görüntüsü |

- Denenmedi: gerçek YouTube’un telefonda verdiği ret; sıkıştırılmış dosyalarla (MP3, AAC, Opus) karışımın telefondaki sesi; gerçek tablet ve katlanabilir; çevrimiçi sanatçı ve albüm sayfasının Türkiye’den açılması.

## 0.35.2: jest denetimi (27.12.2026)

Gerçek parmak olaylarıyla, önce eski sonra yeni kodda denendi.

| Ölçüt | Önce | Sonra |
| --- | --- | --- |
| Düğmeyle geçişin ortasında kapağı sola çekince sıradaki çalar | Kaldı (bir şarkı atlıyordu) | Geçti |
| Yolda tutulan kapak elde durur, bırakınca çalan şarkının kapağı kalır | Geçti | Geçti |
| Sistem hareketi alınca satır sıraya eklemez, sıralama taşımaz, şarkı değişmez | Kaldı | Geçti |
| Menü kartında çift dokunuş işi bir kez yapar | Kaldı | Geçti |
| Süre çizgisinin üstünden aşağı çekince oynatıcı kapanır, şarkı sarılmaz | Kaldı | Geçti |
| Parmak sözlerin üstünde 7 saniye dururken liste kaçmaz | Kaldı | Geçti |
| Menüden seçip hemen dışarı dokununca seçilen iş yapılır | Kaldı | Geçti |
| Sistem animasyonları kapalıyken atlama süresi görünür | Kaldı | Geçti (birim test) |
| Satır çekme, kenar, çapraz, sıralama, çizgiye dokunma ve sürükleme | Geçti | Geçti |

- Denenmedi: telefondaki his ve akıcılık; geri jestinin gerçek telefonda araya girmesi.

## 0.36.0: birlikte dinle, hızlı düğmeler (27.12.2026)

| Ölçüt | Sonuç |
| --- | --- |
| İki telefon aynı anda çalar; duraklatma, sürdürme ve şarkı geçme konuktan da çalışır | Geçti (gerçek soket, sahte çalar; fark 35 ms'nin altında) |
| Saatleri farklı, geç başlayan, yerini oynak söyleyen telefon yakın kalır | Geçti (benzetim, 40-900 ms gecikme; fark 25 ms'nin altında) |
| Gelen dosya baytı baytına aynı, bitince silinir | Geçti (birim test) |
| Kulaklık çıkınca konuk kendiliğinden yeniden başlamaz | Geçti (birim test) |
| Eski sürüme istek gönderilmez, bağlantı bozulmaz | Geçti (birim test) |
| Paylaşma eskisi gibi çalışır | Geçti (birim test) |
| Arkadaş tanır, yabancı tanıyamaz; yayılan işaret değişir; çağrı yalnız çağrılana gider | Geçti (birim test) |
| Listeler yedi biçimde dizilir, Türkçe alfabeyle; yeni liste özel sırada üste gelir | Geçti (birim test) |
| Efekt kapalıyken ses aynı; açıkken taşmaz, geçişte çıtlamaz, hesap çalmadan hızlı | Geçti (birim test) |

- Denenmedi: Bluetooth ile yakınlık ve çağrı iki gerçek telefonda; kameranın ışığının A55’te deliğe oturması; efektlerin kulağa gelişi.
- Denenmedi: iki gerçek telefonda Wi-Fi Direct, kulağa gelen eşlik, Bluetooth kulaklık, ekran kapalıyken konuğun sürmesi, çevrimiçi şarkı; hızlı ayarlar düğmeleri ve kısayollar telefonda.

## 0.36.1: DJ her sayfada (27.12.2026)

| Ölçüt | Sonuç |
| --- | --- |
| DJ düğmesi ana, arama, kitaplık ve liste sayfalarında, oynatıcıda ve büyük ekranda var; ayarlarda yok | Ekran görüntüsü |

## 0.37.0: kapak düzenleyici (27.12.2026)

| Ölçüt | Sonuç |
| --- | --- |
| Metin, etiket, görüntü, çıkartma ve arka plan eklenir; katman gizlenir, silinir, kopyalanır, sıralanır | Geçti (birim test, ekran görüntüsü) |
| Sürükleme ve iki parmakla büyütme çalışır; bir sürükleme tek adımda geri alınır | Geçti (birim test, benzetilmiş dokunuş) |
| Kaydedilen kapak listede görünür ve yeniden açılınca aynı katmanlarla gelir; eski tasarım katmanlara çevrilir | Geçti (birim test, ekran görüntüsü) |

- Denenmedi: gerçek telefonda parmak hissi, galeriden fotoğraf seçme.
- DJ’in internet araması beş saniyeyi aşmaz, kesilen istek “hazırlanıyor” halinde kalmaz: geçti (birim test). Yeni ışık ekran görüntüsünde görüldü; akıcılığı telefonda denenmedi.

## 0.38.0: hazır kapaklar (27.12.2026)

| Ölçüt | Sonuç |
| --- | --- |
| Aynı ad hep aynı kapağı alır; 250’şer parçanın hepsi kullanılır, hiçbiri ötekinin aynısı değildir | Geçti (birim test) |
| Beyaz ad her birleşimde okunur | Geçti (rastgele birleşimlerde 12.316 kapakta ölçülen en düşük karşıtlık 3,67) |
| Döngünün eki görünmez | Geçti (250 kapakta ilk ve son kare karşılaştırıldı) |
| Hazır zemin düzenleyicide değişir, katmanları kapanır, kaydedilir | Ekran görüntüsü |

- Denenmedi: gerçek telefonda akıcılık ve pil.

## 0.39.0: müzik haritası (27.12.2026)

| Ölçüt | Sonuç |
| --- | --- |
| Yıldızlar üst üste binmez; sağda hareketli, yukarıda neşeli; aynı sanatçı yan yana; aynı kitaplık aynı harita | Geçti (birim test) |
| Çizilen yol geçtiği yıldızları sırayla, daire içindekileri alır; hazır yollar söylediği sırada | Geçti (birim test, benzetilmiş dokunuş) |
| Dokunulan yıldız çalar | Geçti (benzetilmiş dokunuş) |
| İnternet gerekmez | Geçti (paket ağa bağlı değil) |

- Denenmedi: gerçek telefonda akıcılık ve parmak hissi, kullanıcının kendi kitaplığında bölgelerin kulağa uyması.

## 0.40.0: bası hisset, uyku erimesi (27.12.2026)

| Ölçüt | Sonuç |
| --- | --- |
| Titreşim, vuruşun duyulduğu ana motorun gecikmesi kadar önce verilir; sarınca susup kalmaz; çıkışların ayarı karışmaz | Geçti (birim test) |
| Motorun gecikmesi gürültülü ölçümden 14 ms içinde bulunur; ölçülemeyince uydurmaz | Geçti (birim test, yapay veri) |
| Erime kapalıyken ses aynen geçer; açıkken taşmaz, çıtlamaz; iptal edince geri gelir | Geçti (birim test) |

- Denenmedi, yalnız telefonda anlaşılır: titreşimin eldeki hissi ve sesle eşliği, ivme ölçerle ölçüm, ekran kapalıyken titreşim, pil, erimenin kulağa gelişi.

## 0.41.0: liste mikseri, plak (27.12.2026)

| Ölçüt | Sonuç |
| --- | --- |
| Elle seçilen geçiş ölçü başına oturur, şarkının okunan bölümünden taşmaz (3000 rastgele seçim) | Geçti (birim test) |
| On dört efektin hepsi elle kurulunca karışım üretir, taşmaz | Geçti (birim test) |
| Uyumlu sıralama hiçbir şarkıyı yitirmez, komşuların uzaklığını yüzde altmıştan çok azaltır | Geçti (birim test) |
| Plak dokunulmazsa şarkıyı aynen çalar; döngü, kekeleme ve bırakma çıtlamaz; kekeleme, geri ve çizikten sonra şarkı yerini yitirmez | Geçti (birim test) |
| Mix ve geçişler yedeğe girer, eski yedek açılır; şema belgeyle aynı | Geçti (birim test) |
| Veri tasarrufunun her derecesi öncekinden az harcar, seçilen kaliteyi yükseltmez | Geçti (birim test) |
| Kapak adresi istenen boya çevrilir, tanınmayan adrese dokunulmaz | Geçti (birim test) |

- Denenemedi: Deezer ve Apple’ın 1400 piksellik kapağı gerçekten verip vermediği (bu makineden sunucularına çıkılmıyor). Vermezlerse eski boy iner.
- Denenmedi, yalnız telefonda anlaşılır: plağın parmağı izlemesi ve gecikmesi, geçişlerin kulağa gelişi, sayfadan çıkınca şarkının kesintisiz sürmesi.

## 0.42.0: pil tasarrufu (27.12.2026)

| Ölçüt | Sonuç |
| --- | --- |
| Her derece öncekinden az şeyi açık bırakır, kapalı hiçbir şeye dokunmaz | Geçti (birim test) |
| Tasarruf efektleri ağırlaştırmaz, kapanınca kullanıcının seçimi geri gelir | Geçti (birim test) |
| Kulaklık geri takılınca müzik yalnız o yüzden durduysa ve beş dakika geçmediyse sürer | Geçti (birim test) |
| Uyku sayacı kendiliğinden biten şarkıları sayar, süre sayacına karışmaz | Geçti (birim test) |

- Denenmedi, yalnız telefonda anlaşılır: derecelerin pile gerçek etkisi, ekranın 60 kareye inmesi, şarja takınca hareketlerin geri gelmesi, gerçek kulaklıkla çıkarıp takma, sesin yumuşak açılması, kapağın galeride görünmesi.

## 0.43.0: Spotify hesabı (27.12.2026)

| Ölçüt | Sonuç |
| --- | --- |
| İzin isteği ve dönen kod doğru biçimde; başkasının gönderdiği adres sayılmaz | Geçti (birim test, sahte sunucu) |
| Listeler ve şarkılar sayfa sayfa, yeni ve eski biçimde okunur; izin başka siteye gitmez | Geçti (birim test, sahte sunucu) |
| Süresi dolan giriş yenilenir, biten izin unutulur, hata metninde anahtar görünmez | Geçti (birim test) |

- Denenemedi: gerçek Spotify. Bu makineden sunucularına ve belgelerine çıkılmıyor; biçimler arama sonuçlarındaki resmi sayfalardan alındı. En olası sorun, Spotify'ın kayıt formunun `muzik-spotify://callback` adresini kabul etmemesi.

## 0.43.0: dağınık albümler ve paylaşma düzeltmesi (27.12.2026)

| Ölçüt | Sonuç |
| --- | --- |
| Karışık klasörün adı albüm olmaz; etiketli dosya ve tek sanatçılı klasör albümünü korur | Geçti (birim test) |
| Eskiden öyle girmiş albümler sonraki taramada kalkar | Geçti (birim test) |
| Birleştirme, listeye toplama ve geri alma | Geçti (ekran denemesi, gerçek veritabanı) |
| YouTube listesinde dokunulan şarkı indirmeden sıraya girip çalmaya geçer, liste ardından gelir | Geçti (ekran denemesi; ses ve ağ denenemedi) |
| Bütün şarkılarda özel sıra: dizilen yerinde durur, yeni gelen başta | Geçti (birim test, ekran denemesi) |
| Bağlanırken basılan "Gönder" bir kez gider | Geçti (birim test; düzeltmeden önce kalıyordu) |

- Denenemedi: telefondaki gerçek dosyaların etiketini okuma.

## 0.43.1: uzun söz satırı ve ses türü (28.12.2026)

| Ölçüt | Sonuç |
| --- | --- |
| Kapaktaki uzun satır kesilmez, sözcükler üst üste binmez | Geçti (birim test, ekran denemesi) |
| Tam ekranda uzun satır alttaki bulanığa taşmaz | Geçti (birim test, ekran denemesi) |
| Opus dosya OPUS yazar, eski indirmeler taramada düzelir | Geçti (birim test) |

- Denenemedi: telefondaki gerçek dosyada etiketin değişmesi.

## 0.44.0: yayılan oynatıcı (28.12.2026)

| Ölçüt | Sonuç |
| --- | --- |
| 4:3 açılan katlanabilir kıvrımdan bölünür, aynı ölçüdeki tablet bölünmez | Geçti (birim test, ekran görüntüsü 816 x 616) |
| Söz ve sıra öteki yarıda, tek zeminde; kapatınca sayfa geri gelir | Geçti (ekran görüntüsü: 816 x 616, 750 x 832, 1280 x 800, 800 x 1280) |
| Açılış, yayılma ve masa animasyonları; çalarken masaya konunca kendiliğinden yayılır | Geçti (kare kare ekran görüntüsü; akıcılığı telefonda denenmedi) |
| Masada üstte kapak, söz ya da sıra; altta iri düğmeler | Geçti (ekran görüntüsü: 832 x 750, 616 x 816) |

- Denenemedi: gerçek katlanabilir. Kıvrım ve yarı açık duruş bilgisayarda taklit edildi; kıvrım düzken sistemin onu bildirdiği ve geçişin akıcılığı yalnız telefonda anlaşılır.

## 0.45.0: birlikte dinle, ortak sıra (28.12.2026)

| Ölçüt | Sonuç |
| --- | --- |
| Ortak sıra iki telefonda aynı; konuk ekler, bulunamayan söylenir | Geçti (birim test, gerçek soketle iki taraf) |
| Tepki iki tarafta görünür; izin kapanınca konuğun düğmesi sayılmaz | Geçti (birim test, gerçek soketle iki taraf) |
| Bozuk ileti geçmez, yeni sürümün iletisi konuşmayı koparmaz | Geçti (birim test) |
| Buluşma, önder, konuk, ekleme, ayarlar ve küçük hap | Geçti (ekran görüntüsü: 384 x 832 ve 1280 x 800) |

- Denenemedi: gerçek iki telefon, eski sürümlü telefonla bağlanma.

## 0.46.0: oda taklidi, kulak testi, cover bulma (28.12.2026)

| Ölçüt | Sonuç |
| --- | --- |
| Dokuz odada ve her köşede ses aynı yükseklikte kalır, taşmaz; kapalıyken ses birebir geçer | Geçti (birim test) |
| Kubbe uzun (4,4 sn), banyo kısa (0,8 sn), araba yankısız (0,1 sn) | Geçti (birim test, ölçüldü) |
| Gezerken ve oda değişirken ses çıtlamaz; bir saniyelik ses 9 ms'de hesaplanır | Geçti (birim test, bilgisayarda) |
| Kulak testi klinik adımlarla (ISO 8253-1) eşik bulur; gerçekçi 200 sanal dinleyicide sapma 2,2 dB | Geçti (birim test) |
| Rastgele basan "güvenilir değil" sayılır; iyi duyan kulakta bir şey değişmez; açma NAL-R ile elle hesaplananla aynı | Geçti (birim test) |
| Cover aramada aynı adlı başka şarkı elenir, söz servisi yoksa liste yine gelir | Geçti (birim test ve gerçek servislerle 4 şarkı) |
| Sayfalar | Geçti (ekran görüntüsü: 384 x 832 ve 1280 x 800) |

- Denenemedi: gerçek kulaklıkta oda sesi, gerçek kulakla test, telefonda pil etkisi.

## 0.47.0: canlı duvar kâğıdı (28.12.2026)

| Ölçüt | Sonuç |
| --- | --- |
| Müzik durunca akış yavaşlar ve kare çizimi biter; uzun aradan sonra sıçramaz | Geçti (birim test) |
| Şarkı değişince renk geçer, vuruş kabartır, dokunuş halkası biter | Geçti (birim test) |
| Pil tasarrufunda akmaz | Geçti (birim test) |
| Beş görünüm, dururken ve vuruşta, dört ayrı renkle | Geçti (gölgelendiriciler bilgisayarda çizilip bakıldı) |
| Ayar sayfası | Geçti (ekran görüntüsü) |
| Güncellemeden sonra beş yenilik kendi örneğiyle gösterilir, oda taklidi sesli denenir | Geçti (ekran görüntüsü; ses üretimi birim test) |

- Denenemedi: gerçek telefonda duvar kâğıdı olarak seçilmesi, kilit ekranı, sayfalar arası kayma, pil etkisi, Samsung'un çift dokunuşu.

## 0.48.0: her kulaklığın kendi sesi, tam ekran Yenilikler (28.12.2026)

| Ölçüt | Sonuç |
| --- | --- |
| Aygıt değişince ekolayzır ve kulak testi onunkine döner; test başka kulaklığa taşınmaz | Geçti (birim test) |
| Ayar yazmak yeni bir taşıma başlatmaz | Geçti (birim test; önce bozuktu, düzeltildi) |
| Kulak testi sonucu tek tek ve topluca silinir, ekolayzır kalır | Geçti (birim test) |
| Sesli oda örneği her yerde duyulur, gezerken çıtlamaz | Geçti (birim test) |
| Yenilikler, ses sayfası | Geçti (ekran görüntüsü: 384 x 832 ve 1280 x 800) |

- Denenemedi: gerçek kulaklık değiştirme, çubukların gerçek telefonda gizlenmesi, parmakla gezerken sesin gecikmesi.

Oda taklidinin yeni hesabı ve efektlerin yanındaki odalar:

- **Geçti (birim test):** hava yutması tabloyla, kafanın gecikmesi formülle, rezonanslar denklemle aynı; gerçek zamanda çarpma doğrudan hesapla aynı; üretilen yankı istenen sürede söner; gezerken ve oda değişirken çıtlamaz; ses taşmaz; rafta en çok üç oda durur.
- **Geçti (karşılaştırma):** sönme süreleri bağımsız oda programıyla karşılaştırıldı, ayrıntısı `docs/mimari.md`.
- **Denenemedi:** gerçek kulaklıkla dinleme, telefonda hız ve pil.

Telefonda bak:

1. Kulaklıkla Oda taklidi’nde banyo, konser salonu ve kubbeyi sırayla dinle; takılma var mı?
2. Küçük odada köşeye git, bas artmalı.
3. Mini oynatıcıdaki dalgaya dokun; üç odan efektlerin altında durmalı.

## 0.49.0: büyük ekranın beş düzeni (28.12.2026)

- **Geçti (birim test):** açılış eli izler, durur, geri gelir, hedefi geçmez; kaba menteşede saat oynatır; şerit tam sayfa kayar; saatin eki okunuşuna uyar; dalga dosyadan bir kez hesaplanır, uydurulmaz.
- **Geçti (ekran görüntüsü):** beş düzen; açık katlanabilir (724 x 784), masada yarı katlı, yatay ve dik tablet; mini oynatıcıdan ve tam oynatıcıdan açılışın kareleri; seçim ekranı ve Yenilikler.
- **Denenemedi:** gerçek katlanabilir telefon ve tablet; menteşe açısının Honor Magic V6'da uygulamalara verilip verilmediği; akıcılık.

Katlanabilirde bak:

1. Şarkı çalarken telefonu yavaşça aç, yarıda dur, geri kapat. Ekran eli izliyor mu?
2. Oynatıcı tam açıkken aç; kapak yerini kaybetmeden büyümeli.
3. Yarı katlayıp masaya koy: üstte sözler, altta iri düğmeler.
4. Ayarlar, Görünüm, Büyük ekran düzeni'nden beşini de dene.

## 0.49.1: oda geçişi (28.12.2026)

- **Geçti (birim test):** bütün oda geçişlerinde ses iki odanın yükseğini 2,5 dB'den fazla aşmaz (ölçülen en kötüsü 1,6 dB); hızlı hızlı gezerken de; oda açıkken tepe tavanı aşmaz; sınırlayıcı kısık sese dokunmaz.
- **Denenemedi:** gerçek kulaklıkla dinleme; oda açılınca DJ geçişinin durması ve kapanınca dönmesi telefonda.

Telefonda bak:

1. Kulaklıkla, basları güçlü bir şarkıda odaları hızlı hızlı gez. Patlama ya da cızırtı var mı?
2. Oda açıkken bir şarkının bitmesini bekle: karışmadan sıradakine geçmeli. Odayı kapat, sonraki geçiş karışmalı.

## Telefon 0.50.0 ve Windows 0.51.0: bağ ve ortak listeler (28.12.2026)

- **Geçti (birim test, telefon):** onaylamadan hiçbir şey saklanmaz; iki tarafta aynı rakam ve aynı sır; sonra sormadan bağlanır; ret, yanlış sır, bozuk anahtar içeri giremez; eski hale göre istenen değişiklik uygulanmaz; ekranda değilken bildirimle sorar; ayar kapalıyken görünmez.
- **Geçti (birim test, bilgisayar):** birleştirme kuralları, eşleme, sonradan gelen dosyada beğeninin korunması, onay ve yeniden bağlanma.
- **Geçti (iki gerçek uygulamanın kodu birbiriyle):** tanışma, 5.900 şarkılık kitaplık, listelerin iki yönde gidişi, kopunca yeniden bağlanma; aynı makinede.
- **Denenemedi:** gerçek telefon ile gerçek bilgisayar, gerçek Wi-Fi; bazı modemlerin cihazları birbirinden ayırması; ışığın telefondaki akıcılığı.

Dene:

1. Telefonu 0.50.0, bilgisayarı 0.51.0 yap; ikisi aynı Wi-Fi’de olsun. Bilgisayarda telefon simgesine tıkla, telefonda Müzik’i aç.
2. Profilini seç; telefonda ışık inmeli, iki ekranda aynı dört rakam yazmalı. Onayla.
3. Telefonda bir listeye şarkı ekle; bilgisayarda birkaç saniyede görünmeli. Tersini de dene.
4. Müzik arkada çalarken yeniden bağlanmayı dene: bildirim gelmeli.

## 0.51.0: gerçekçi odalar, altı yeni yer ve yürüyüş (29.12.2026)

- **Geçti (birim test):** yürüyüş hedefe varır, geçmez, iz bırakır ve durur; yolda yön değişince hız kesilmez.
- **Geçti (birim test):** beş yer kaydedilen sürede söner; her yerde ve her uzaklıkta önce hoparlörün kendisi, sonra yankı duyulur; ölçülen kulakta uzak kulak geç ve boğuk; ses her odada yaklaşık aynı yükseklikte; gezerken ve oda değişince çıtlama yok; geçişte patlama yok; telefonun hesap yükü eskisi gibi.
- **Geçti (ekran görüntüsü):** bütün yeni yerlerin planı, yürüyüşün ve oda değişiminin kareleri, Yenilikler.
- **Denenemedi:** kulaklıkla kulakla dinleme. Ölçümler tutuyor ama hangisinin inandırıcı olduğunu yalnız sen duyarsın.

Kulaklıkla bak:

1. Plana dokun, yürürken sesin kesintisiz değiştiğini dinle.
1. Araba, Banyo, Metro, Sinema ve Spor salonunu sırayla dinle. Hangisi hâlâ yapay geliyor?
2. Tünelde arkaya geç; şarkının kendisi de duyulmalı.
3. Kulüpte sola, sağa, arkaya gez; bas ve kulelerin yeri değişmeli.

## 0.51.1: YouTube bir şarkıda durunca (29.12.2026)

- **Geçti (birim test):** robot sorusu yalnız o şarkıyı bekletir; art arda üç şarkıda gelirse ara 2, 4, 8, en çok 10 dakika; başarıda sıfırlanır; hız sınırı kuralı değişmedi.
- **Denenemedi:** gerçek YouTube engeli. Ağın kendisi işaretliyse bu sürümde de şarkı açılmayabilir.

## 0.52.0: Audius, Jamendo ve sarınca mix (29.12.2026)

- **Geçti (birim test):** yalnız doğrulanmış ve açık şarkılar gelir; kapalıyken istek gitmez; biri bozulunca öteki gelir; yedek şarkı ad, sanatçı ve süre tutunca bulunur; kimlik hata iletisinde görünmez; izin yoksa indirme durur; YouTube vermeyince indirme öteki servisten olur.
- **Geçti (gerçek oynatıcı servisi, bilgisayarda):** mix şarkı çalarken açılınca geçiş hazırlanır; şarkının sonuna, daha sonuna ve geriye sarınca yer yeniden bulunur; o yere gelince geçiş başlar.
- **Geçti (ekran görüntüsü):** kaynaklar sayfası, Mix satırının halleri, akıllı liste kapakları dolu ve boşken, listede ve ızgarada; Yenilikler.
- **Denenemedi:** Audius'un sesi (sunucuları bu ortamdan açılmıyor; arama ve izin bilgileri gerçek cevapla denendi), Jamendo (kimlik gerekiyor), telefonda geçişin sesi, gerçek YouTube engeli.

Telefonda bak:

1. Mix'i açık bir listede çal, son bir dakikaya sar, listeyi aç: "Sıradaki geçiş hazır" yazmalı, geçiş o dakikada olmalı.
2. Hâlâ karışmıyorsa Mix satırında ne yazdığını söyle.
3. Aramada altında "Audius" yazan bir şarkıya dokun.
4. İstersen Ayarlar, Müzik kaynakları'ndan Jamendo'yu aç.

## 0.53.0: listede çekince arama (29.12.2026)

- **Geçti (birim test):** yarıdan az çekince kapanır, çok çekince açık kalır; savrulma açmaz; yazarken çekmekle kapanmaz; ayar kapalıyken açılmaz.
- **Geçti (ekran görüntüsü, gerçek dokunuşla):** çekme, yazma, sonuç, bulunamadı, kapanış.
- **Denenemedi:** telefonda çekmenin hissi ve klavyenin açılışı.

## 0.54.0: telefonda altı oynatıcı (29.12.2026)

- **Geçti (ekran görüntüsü, gerçek dokunuşla):** beş tasarımın kendisi, sözler, sıra, geri, mini oynatıcıdan açılışın ara kareleri; ayar sayfası ve tanıtım.
- **Geçti (birim test):** ayar araması yeni sayfayı bulur, eski testler.
- **Denenemedi:** telefonda açılışın akıcılığı, büyük yazı boyu, gerçek kapaklarla Tam kapak'ın netliği (düşük çözünürlüklü kapak büyüyünce bulanıklaşabilir).

Telefonda bak:

1. Ayarlar, Görünüm, Oynatıcı tasarımı'ndan her birini seç; mini oynatıcıyı yukarı çek, aşağı çek.
2. Kapağı yana kaydır: şarkı değişmeli. Akşam planı'nda kapak altta.
3. Sözleri ve sırayı aç, geri jestiyle kapat.

## 0.54.1: saatte sıra ve kapak (29.12.2026)

- **Geçti (gerçek oynatıcı servisi, bilgisayarda):** sistemin oturumunda 40 şarkılık sıra ve 320 piksellik kapak var; kapağın adresi okunuyor; yanlış ya da uydurma adres reddediliyor; 1.500 şarkılık sırada sıra gönderilmiyor, şarkı ve kapak duruyor.
- **Denenemedi:** gerçek saat. Kapağın saatte neden görünmediği kesin değil; adres en olası neden.

Saatte bak:

1. Telefonda bir liste çal, saatte oynatıcıyı aç: kapak ve sıra görünmeli.
2. Sıradan bir şarkıya dokun, telefonda o çalmalı.

## 0.55.0: DJ'in beyni (29.12.2026)

- **Geçti (birim test):** geçmenin anlamı, bıkkınlık, yan yana dinlenenler ve sıra, salı ile cumartesi sabahı, araba ile kulaklık, dönem, bu gece, tını, oturum süresi, nedenler, konular, tahminin öğrenmesi ve kötüleşince geri dönmesi; geçilince kalan şarkıların değişmesi, tutmayan denemeden dönüş.
- **Geçti (uydurma dinleyici, kırk akşam):** bitirilen şarkı payı ilk günler yüzde 54, son günler yüzde 73; öğrenmeyen yüzde 38.
- **Geçti (hız):** 4.000 şarkı ve 9.000 dinlemede karar bilgisayarda 0,1 saniyenin altında.
- **Denenemedi:** gerçek dinleyici. Uydurma dinleyicinin kuralları gerçek zevkten basittir; asıl sonuç "Son şarkıların kaçını bildim" satırında görülecek. Eski kitaplığın tınısı telefon şarjdayken ölçülür, ilk günler benzerlik daha az şey bilir.

Telefonda bak:

1. DJ'i başlat, çalan şarkının altında "Neden bu şarkı?" yazmalı; dokununca açılmalı.
2. İki hareketli şarkıyı art arda geç: sıradakiler sakinleşmeli.
3. DJ ayarları, Seni böyle tanıyorum: yazanlar doğru mu?

## 0.56.0: DJ set kuruyor (29.12.2026)

- **Geçti (birim test):** karışık istekleri anlama, kuralın her bölüme uygulanması ve dar kuralın geri çevrilmesi, çizgiye uyma, süreyi yarım dakika içinde tutturma, 45 dakikalık setin 43-47 dakikada bitmesi, şarkı geçilince sürenin yeniden hesaplanması, yolculuğun istenen şarkıyla bitmesi, uykuda konuşmama ve zamanlayıcı, adım hızının bulunması ve hız değişince sıradakilerin değişmesi, set saklanırken geçilenlerin alınmaması.
- **Geçti (ekran görüntüsü):** Set kur sayfası, sürerken görünen gidiş, kurallar, Yenilikler sahnesi.
- **Denenemedi:** gerçek koşu ve adım algılayıcısı, gerçek uyku, gerçek kitaplıkta çizginin kulakla duyulması.

Telefonda bak:

1. DJ sayfası, Set kur, Süreli, 15 dakika: kalan süre azalmalı, sonunda müzik bitmeli.
2. "Bu gece yavaş şarkı yok" yaz: altta kural görünmeli, dokununca kalkmalı.
3. Koşu setinde "Adımımdan ölç"ü aç, biraz koş: adım hızı yazmalı.
4. İki üç şarkı dinleyip Seti sakla: Kitaplık'ta liste olmalı ve karışarak çalmalı.

## 0.57.0: nakarat, ses, hikâye, ortak DJ (29.12.2026)

- **Geçti (birim test):** nakaratın uydurma şarkılarda bulunması, bölümün şarkı içinde kalması ve saklanıp okunması, bir arada çalmanın yalnız uyan şarkılarda seçilmesi ve iki ezginin de duyulması, on dakikalık nakarat setinin süresi, hikâyede yanlış maddenin elenmesi ve cümlenin bölünmemesi, zevkin yalnız konuk isteyince gitmesi ve geri alınması, iki telefonun konuşması.
- **Geçti (gerçek oynatıcı servisi, bilgisayarda):** ilk şarkı nakaratına sarıldı, bölüm sonunda karışıp ikincinin nakaratından sürdü; oda açıkken atlayarak geçti; dışarı sarınca karışılmadı.
- **Denenemedi:** gerçek şarkılarda nakaratın doğru yer olup olmadığı ve bir arada çalmanın kulağa nasıl geldiği; telefonda internetsiz Türkçe tanımanın bulunup bulunmadığı; Vikipedi'den canlı yanıt (buradaki bağlantı sınıra takıldı); iki gerçek telefonla ortak DJ.

Telefonda bak:

1. DJ, Set kur, Nakaratlar, 5 dakika: şarkılar bilinen yerlerinden girmeli.
2. "Ne çalsın?" kutusunda mikrofona bas, "sakin bir şeyler çal" de.
3. Bilinen bir şarkı DJ'de çalarken altında hikâyesi çıkmalı; dokununca Vikipedi açılmalı.
4. Birlikte dinlerken konuğun ayarlarında "DJ beni de bilsin".

## 0.58.0: Material teması (29.12.2026)

- **Geçti (ekran görüntüsü):** ana sayfa, arama, kitaplık, liste, sanatçı, oynatıcı, sözler, sıra, menü, DJ, ayarlar; temayı uygulama açıkken değiştirme (önce çöküyordu, düzeltildi).
- **Denenemedi:** telefonun kendi duvar kâğıdı renkleri, düğmelerin ve biçimlerin hareketi, tablet ve katlanabilir düzenleri bu temayla.

Telefonda bak:

1. Ayarlar, Görünüm, Tema, Material: ekran hemen değişmeli. Kapak rengi'ne dönünce eskisi gelmeli.
2. Duvar kâğıdını değiştir: uygulamanın rengi de değişmeli.
3. Oynatıcıda düğmelere bas, çalarken ilerleme çizgisine bak.

## 0.58.1: iki bin söz (29.12.2026)

- **Geçti (birim test):** 2.029 cümle, hiçbiri yinelenmiyor; hepsi ad ve sayı yerine konunca 130 karakterin altında kalıyor.
- **Denenemedi:** yeni cümlelerin DJ'in sesiyle okunuşu.

## 0.59.0: usta DJ (29.12.2026)

- **Geçti (gerçek müzik, 18 sözlü şarkı, JamendoLyrics):** nakaratın bulunduğu yerde yinelenen sözlerin payı 14 şarkıda yüzde 80 ve üstü; son nakaratın bitişi 14 şarkıda sözlerdekiyle 20 saniyeden az farklı, iki şarkıda çok erken (yüzde 62 kuralı onları eliyor).
- **Geçti (aynı şarkılardan 16 ikili):** iki sesin birlikte duyulma payı 0,35'ten 0,24'e indi; on altı geçişte 5 ayrı biçim (önce 11'i aynıydı); davul kayması en çok 8 ms; saniyeler arası en büyük ses sıçraması ortalama 2,4'ten 2,1 dB'e.
- **Geçti (birim test, gerçek oynatıcı servisi):** cümle başı, yinelememe, söze yer açma, erken bırakma, set süresi, yankının sönmesi; 200 saniyelik şarkı 148. saniyede bırakıldı.
- **Denenemedi:** kulakla dinleme. Ölçümler iyi olsa da geçişlerin güzel duyulup duyulmadığına ancak kulak karar verir. Telefonda hazırlık süresi de ölçülmedi.

Telefonda bak:

1. DJ'i başlat, DJ sayfasında "Sıradaki geçiş" yazmalı. Bir iki geçişi dinle.
2. "Sonraki"ye bas: şarkı yankıyla sönmeli.
3. DJ ayarlarında "Usta gibi çalsın"ı kapat: şarkılar sonuna dek çalmalı.

## 0.59.1: Material kapaktan renk alır (29.12.2026)

- **Geçti (birim test):** on iki tonda ve gri kapakta yazı karşıtlıkları (en az 4,5), renk tonunun kapağınkiyle aynı kalması, şarkı yokken duvar kâğıdına dönüş.
- **Geçti (ekran görüntüsü):** üç ayrı kapakla ana sayfa (şarkı düğmeden değiştirildi), birinde oynatıcı; ayar kapanınca duvar kâğıdının renkleri; Yenilikler.
- **Denenemedi:** telefonda şarkı değişirken geçişin akıcılığı.

## 0.60.0: sıra sayfasında geçmiş (29.12.2026)

- **Geçti (birim test):** günlere bölme, yinelenenin tek satır olması, geçmişten çalınca sıranın korunması.
- **Geçti (gerçek oynatıcı servisi, ses dosyalarıyla):** geçmişten açılan şarkı çalanın ardına bir kez girip baştan başladı, oynatıcı ile sıra aynı kaldı; çalana yeniden dokununca kopya eklenmedi.
- **Geçti (ekran görüntüsü):** iki temada panel, “Akşam planı” düzeninde telefon; büyük ekranda sıraya ekleme.
- **Denenemedi:** telefonda dokunma hissi.

## 0.61.0: arama (29.12.2026)

- **Geçti (birim test):** yanlış ve bitişik yazım, tutmasına göre sıra, albüm adının altta kalması, sevilen sanatçının öne geçmesi, sözle bulma (eksik, yanlış, iki satıra bölünmüş), alakasız sözün çıkmaması, en iyi sonuç kuralları, son açılanların saklanması ve eski kaydın okunması.
- **Geçti (ekran görüntüsü):** göz atma, sonuçlar, beklerken, sanatçı, sözle bulma, boş sonuç; iki temada.
- **Denenemedi:** gerçek YouTube sonucuyla sözle bulma (bu ortamdan YouTube'a çıkılamıyor); telefondaki hız.

Telefonda bak:

1. Bildiğin bir şarkının sözünden dört beş sözcük yaz, adını yazma. "Sözünden bulundu" kartı gelmeli.
2. Kitaplığındaki bir şarkıyı bir harf yanlış yaz.

## 0.62.0: DJ'in geçiş ayarları (29.12.2026)

- **Geçti (birim test):** çıkış ve giriş yerleri, süre hesabı, kapatılan efektin yapılmaması, uzunluğun geçişe yansıması, ayarın saklanması ve bozuk kaydın okunması.
- **Geçti (gerçek oynatıcı servisi):** ayar değişince hazır geçişin yeri değişti; nakaratta çıkıp sıradakine nakaratından girdi.
- **Geçti (ekran görüntüsü):** ayar sayfası, DJ sayfasındaki satır, Yenilikler.
- **Denenemedi:** kulakla dinleme.

Telefonda bak:

1. DJ ayarları, Geçişler, "Nakarattan nakarata". DJ sayfasında "Geçişe atla"ya bas.
2. Bir efekti kapat; birkaç geçiş dinle.

## 0.63.0: hız ve bellek (29.12.2026)

- **Geçti (ölçüm, 18 gerçek şarkı):** geçişin geçici belleği 1.238 MB'tan 119 MB'a; iki sürümde de ölçülen geçişlerin hepsi aynı.
- **Geçti (ölçüm, 5.000 şarkı):** şarkı bitince 134 MB ve 495 ms yerine 19 MB ve 297 ms.
- **Geçti (birim test):** sıra ve dizin yeniden kullanılınca sonuç aynı; motor işi varken kapanmıyor, yokken kapanıyor.
- **Geçti (ekran görüntüsü):** sözler.
- **Denenemedi:** telefondaki hız, ısınma, pil ve bellek.

Telefonda bak:

1. DJ çalarken ekranda gezin; geçişe yakın takılma kalmış mı?
2. Çevrimiçi bir şarkıyı uygulamayı açtıktan beş on saniye sonra başlat.
