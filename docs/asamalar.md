# Aşamalar

## Nasıl kullanılır

1. Bu klasörü boş bir proje klasörüne aç, içinde `git init` yap ve Claude Code'u orada başlat.
2. Aşama 0'dan başla. Her aşamanın kutusundaki metni olduğu gibi yapıştır.
3. Her aşamadan sonra "Telefonda sen bak" listesini yap. Bir madde kaldıysa sonraki aşamaya geçme; gördüğünü Claude Code'a yaz.
4. Aşama bitince commit at. Her aşamayı yeni bir oturumda başlat; bilgi dosyalarda duruyor.

Aşama 0 atlanmaz. Projenin tek büyük belirsizliği yt-dlp'nin senin telefonunda ne kadar hızlı ve kararlı çalıştığı. Kötü çıkarsa mimari değişir, bunu arayüzü yazmadan öğrenmek gerekir.

Köşeli parantezdeki kodlar (`[Q16]` gibi) `docs/arastirma/dataset.jsonl` içindeki kayıtlardır.

---

## Aşama 0: Motor denemesi

```
CLAUDE.md ve docs/mimari.md bölüm 1, 2, 5 ve 10'u oku.

Görev: yt-dlp'nin bu telefonda çalışıp çalışmadığını ölçen en küçük uygulamayı kur.

Yap:
- Android projesini mimarideki paket adı, minSdk, targetSdk ve arm64-v8a ayarıyla oluştur. Sürümleri resmi sayfalardan al, libs.versions.toml'a yaz.
- İmza: tek keystore. Yolu ve parolayı local.properties'ten oku. Keystore yoksa üretme komutunu bana ver, dosyayı git'e ekleme.
- youtubedl-android library ve ffmpeg'i ekle. YtDlpRunner arayüzünü ve gerçek uygulamasını yaz: init, update, run(args, id, onLine), cancel(id).
- Tek ekran "Motor denemesi": link kutusu, Hızlı / Uyumlu seçimi, Çöz, İndir, İptal, Motoru güncelle. Altında canlı satır günlüğü ve ölçüm tablosu.
- Her denemede kaydet: mod, çözümleme süresi (ilk DL satırına kadar), toplam süre, seçilen biçim, dosya boyutu, çıkış kodu, hata kodu. CSV olarak paylaşılabilsin.
- Komut satırını mimari bölüm 5'ten aynen al. Kütüphane bir seçeneği kendisi ekliyor ya da eziyorsa bunu bul ve bana söyle.
- ErrorMap'i yaz ve bölüm 5'teki metinlerle birim test et.

Yapma: Room, oynatıcı, tasarım, kütüphane ekranı.

Kabul ölçütü:
- Hızlı modda 10 linkin en az 9'u iniyor, çözümleme ortancası 8 saniyenin altında.
- Uyumlu mod en az 3 linkte çalışıyor.
- İptal süreci gerçekten öldürüyor [Q16]: iptalden 3 saniye sonra uygulamaya ait python süreci kalmıyor.
- İnen dosya m4a, kapağı kare, etiketleri dolu.
- Paketteki python ve QuickJS sürümü ekranda yazıyor.

Sonuçları docs/olcumler.md dosyasına tablo olarak yaz. Ölçüt tutmazsa kod yazmayı bırak, ne gördüğünü ve seçenekleri anlat.
```

**Telefonda sen bak**

- [ ] İndirme hakkın olan 10 farklı link dene: kendi videoların, açık lisanslı müzik, uzun kayıt, dikey video.
- [ ] Birini mobil veriyle, birini Wi-Fi ile dene.
- [ ] İnen dosyayı telefondaki başka bir müzik çalarda aç.

---

## Aşama 1: Veri ve tarama

```
CLAUDE.md, docs/mimari.md bölüm 2 ve 4, docs/sema.sql dosyalarını oku. docs/olcumler.md'ye göz at.

Görev: veritabanı, metin kuralları ve kütüphane taraması.

Yap:
- Room varlıklarını docs/sema.sql ile birebir kur. Room'un ürettiği şemayı dosyaya dışa aktar ve sema.sql ile karşılaştıran bir test yaz.
- TextKey, TitleRules ve LinkParser'ı docs/ornek/TextRules.java'dan Kotlin'e çevir. docs/testler altındaki üç TSV'yi parametreli birim test yap.
- LibraryScanner: mimari bölüm 4. Bulduğu şarkıyı hemen yazsın, bitmeyi beklemesin. İlerleme akışı versin.
- Kapak çıkarma ve küçültme, baskın renk hesabı. İş parçacığı sayısını sınırla.
- Geçici bir liste ekranı: şarkı sayısı, tarama ilerlemesi, arama kutusu.

Yapma: son tasarım, oynatma, YouTube.

Kabul ölçütü:
- Üç TSV'deki tüm satırlar geçiyor [Q21].
- 5.000 üretilmiş şarkıyla arama testi telefonda 50 ms altında.
- Dosyası silinen şarkı "eksik" oluyor, satırı ve beğenisi duruyor [F29].
- İzin reddedilince uygulama çökmüyor, ne yapılacağını söylüyor.
```

**Telefonda sen bak**

- [ ] Şarkı sayısı gerçekte olana yakın mı, WhatsApp sesleri dışarıda mı?
- [ ] "isik", "ışık" ve "IŞIK" aynı sonucu veriyor mu?

---

## Aşama 2: Oynatma motoru

```
CLAUDE.md ve docs/mimari.md bölüm 3'ü oku.

Görev: arka planda kesintisiz çalan oynatma ve kalıcı sıra. Arayüz çirkin olabilir, davranış kusursuz olmalı.

Yap:
- PlaybackService, PlayerConnection, QueueEngine.
- QueueEngine saf Kotlin olsun, Android'e bağlanmasın. Kuralların hepsini birim test et: dokunulan çalar, sıraya ekle sırası, karıştırma, karıştırmayı kapatma, liste değişimi ve "Geri al", never_play, yeniden numaralama.
- Konum kaydı, onPlaybackResumption, MediaButtonReceiver.
- Medya bildirimi: kapak, ilerleme, önceki, çal, sonraki, beğen [B01].
- play_events ve play_count.
- Aşama 1 ekranına basit çal, sonraki, sıraya ekle düğmeleri.

Yapma: jest, animasyon, yumuşak geçiş, ekolayzer.

Kabul ölçütü:
- 500 şarkı karıştırılıp sonuna kadar atlanınca tekrar ve liste dışı şarkı yok [Q34].
- Başka listeye dokununca eski listeden şarkı gelmiyor [Q35].
- `adb shell am force-stop` sonrası açılışta en çok 5 saniye farkla aynı yer [Q36].
- Uçak modunda soğuk açılış ve çalma [Q33].
- `adb shell cmd audio set-enable-hardening throw` açıkken ekran kapalı çalma sürüyor [Q26].
```

**Telefonda sen bak**

- [ ] Ekran kapalı 2 saat çalsın. Kesilirse saatini not et [Q01].
- [ ] Çalarken telefon gelsin, sonra navigasyon konuşsun [Q02, Q03].
- [ ] Bluetooth kulaklığı kapat: hoparlörden çalmamalı [Q04].
- [ ] Duraklat, 15 dakika bekle, kulaklık düğmesine bas [Q27].
- [ ] Saatinden ve kilit ekranından şarkı değiştir.

---

## Aşama 3: Arayüz

```
CLAUDE.md ve docs/mimari.md bölüm 7, 8 ve 9'u oku. dataset'ten J01-J23, H01-H12, M01-M08, M10, M15-M17 ve E04, E05, E10, E11, E14 kayıtlarına bak. Çelişkide mimari.md kazanır.

Görev: gerçek arayüz.

Sırayla yap, her adımda durup derle:
1. theme ve motion paketleri. Tüm yaylar Motion.kt'de, ekranlarda elle yazılmış spring() yok.
2. Bileşenler: şarkı satırı, kapak, çal düğmesi, ilerleme çubuğu, "Geri al" çubuğu.
3. Kütüphane, Ana ve Ara (yalnız yerel) ekranları, liste oluşturma ve düzenleme.
4. Mini ve tam ekran oynatıcı. Geçiş tek ilerleme değeriyle sürülsün: parmak, dokunma ve geri jesti aynı değeri kullansın.
5. Jestler. Yön kilidini tek bir modifier olarak yaz ve sentetik parmak yollarıyla test et.
6. Sıra ekranı ve sürükleme.
7. Titreşim ve jest ayar anahtarları [O05-O09].

Yapma: YouTube bölümü, şarkı sözü, dönen plak, widget.

Kabul ölçütü:
- Yön testi: yataydan 20 derece sapan kaydırma şarkı değiştirir, oynatıcıyı kapatmaz [Q37].
- Mini oynatıcı üzerinde sol ve sağ kenardan geri jesti şarkı değiştirmez [Q08].
- Kapak %20 kaydırılıp bırakılınca yerine döner [Q09].
- Tüm jestler kapalıyken her iş düğmeyle yapılıyor [Q11].
- Beyaz, siyah ve neon kapakta metin karşıtlığı 4,5:1 [Q23].
- En büyük yazı boyutunda düğmeler taşmıyor [Q24].
- 1.000 satırlık listede kaydırırken JankStats kare kaybı %1 altında.

Ekran görüntülerini açık ve koyu temada docs/ekranlar altına koy.
```

**Telefonda sen bak**

- [ ] Oynatıcıyı yarıya kadar çekip geri bırak, birkaç kez hızlıca. Takılıyor mu?
- [ ] Kılıf takılıyken kenar kaydırmaları dene.
- [ ] Tek elle, ayakta, yürürken kullan. Hangi düğmeye uzanmak zor?
- [ ] Yanlışlıkla şarkı atladığın her durumu not et.

---

## Aşama 4: YouTube araması

```
CLAUDE.md ve docs/mimari.md bölüm 1 ve 6'yı oku. dataset'ten W02-W07, W14, E03, E06, E07 kayıtlarına bak.

Görev: API anahtarı, arama ve link alma. İndirme düğmesi şimdilik kuyruğa satır ekler, o kadar.

Yap:
- ApiKeyStore (Keystore AES-GCM), ayarlarda 4 adımlı anlatım, yapıştır, dene, kaydet, sil. Yapıştırırken boşlukları kırp.
- YouTubeApi: search, videos, playlistItems. Hata gövdesindeki reason alanını oku.
- QuotaTracker: Pasifik saatiyle gün, 100 arama sınırı, yenilenme saatini telefon saatinde göster.
- Ara ekranına ayrı "YouTube" bölümü. Yazarken istek yok. "Daha fazla" düğmesi kalan hakkı yazar.
- Paylaş menüsü hedefi ve link yapıştırma: tek video için alt sayfa, liste için seçim kutulu ekran. Anahtar yoksa tek video yine çalışır.
- 30 günü geçen arama önbelleğini silen günlük iş.

Yapma: hesapla giriş, çerez, öneri akışı.

Kabul ölçütü:
- Boş, hatalı, API'si kapalı ve kotası dolmuş anahtar için dört ayrı mesaj, sahte sunucuyla test edilmiş [Q13, Q14].
- Anahtar hiçbir log, hata metni ya da URL'de geçmiyor; bunu tarayan bir test var.
- link.tsv geçiyor [Q15].
- Uçak modunda Ara ekranı yerel sonuçları gösteriyor, YouTube bölümü sakin bir satırla durumu söylüyor.
```

**Telefonda sen bak**

- [ ] Yalnız bu uygulama için yeni bir Google Cloud projesi aç, YouTube Data API v3'ü etkinleştir, anahtarı yalnız bu API ile sınırla.
- [ ] Türkçe karakterli üç arama yap, ilk sonuçlar mantıklı mı?
- [ ] YouTube uygulamasından bir videoyu paylaş, "Müzik" listede çıkıyor mu?

---

## Aşama 5: İndirme

> Not (24.12.2026): İndirilen video çevrimiçi çalınmışsa `songs` içinde satırı vardır (`video_id`). Yeni satır açma, onun `media_uri` değerini dosyaya çevir.

```
CLAUDE.md, docs/mimari.md bölüm 5 ve docs/olcumler.md'yi oku. Aşama 0'daki YtDlpRunner'ı kullan.

Görev: kuyruklu, kesintiye dayanıklı indirme.

Yap:
- DownloadEngine'i saf durum makinesi olarak yaz; YtDlpRunner ve Clock sahteleriyle her geçişi test et.
- fast → compat → güncelle zinciri, zaman aşımları ve bekleme süreleri mimarideki gibi.
- DownloadWorker (dataSync), bildirimde aşama ve yüzde [B04].
- İçe aktarma: MediaStore IS_PENDING, süre doğrulama, etiket ve ad kararı, kapak, songs satırı.
- İndirilenler ekranı [E09]: etkin, sırada, biten, hatalı. Hatalı satırda tek düğmeyle çözüm ve "Günlüğü paylaş".
- Aynı video ikinci kez istenirse indirmek yerine şarkıyı göster.
- İlk indirmede bir kez W20 metni.
- "Motor denemesi" ekranını ayarların en altına taşı.

Yapma: ses seviyesi eşitleme, SponsorBlock, eşzamanlı indirme.

Kabul ölçütü:
- İptal, ağ kesilmesi, uygulamanın öldürülmesi ve yer kalmaması sonrası kuyruk doğru yerden sürüyor, geçici dosya kalmıyor [Q16, Q17, Q18].
- fast bozulunca compat'a kendiliğinden geçiyor [Q30].
- Yalnız video biçimi olan durumda dosya inmiyor [Q31].
- İnen şarkı bittiği anda kütüphanede ve çalınabilir.
- İndirme sürerken çalan müzik takılmıyor.
```

**Telefonda sen bak**

- [ ] 10 şarkılık bir liste indir, bu sırada müzik dinle.
- [ ] Yarıda interneti kapat, aç. Yarıda uygulamayı kapat, aç.
- [ ] İnen şarkıların ad ve sanatçısı ne kadar doğru? Yanlışları not et; `docs/testler/baslik.tsv` dosyasına satır olarak eklet.

---

## Aşama 6: Kapanış

```
CLAUDE.md ve docs/mimari.md'nin tamamını oku. dataset'ten O01-O30 ve W01-W23 kayıtlarına bak.

Görev: ayarlar, yedek ve tam kabul turu. Yeni özellik ekleme.

Yap:
- Ayarlar ekranı: yalnız şu ana kadar var olan davranışların ayarları.
- Yedek: listeler, beğeniler, never_play, geçmiş, düzenlenmiş adlar ve ayarlar tek JSON dosyasına. API anahtarı yok. Geri yüklerken şarkıyı önce video_id, sonra ad + süre ile eşle.
- Samsung pil ipucu: çalma beklenmedik biçimde kesildiyse bir kez göster [B13, W22].
- Günlük dosyası, 7 gün, dışa aktarma. İçinde anahtar, arama metni ve URL yok.
- R8 ile release derlemesi. youtubedl-android ve ffmpeg için gerekli kuralları doğrula.

Kabul turu: docs/arastirma/dataset.jsonl içindeki Q01-Q37 kayıtlarından bu sürümde karşılığı olanları tek tek çalıştır ya da bana bırak. Sonucu docs/kabul.md içine geçti / kaldı / denenemedi diye yaz.
```

**Telefonda sen bak**

- [ ] Release sürümünü kur ve bir hafta tek müzik uygulaman olarak kullan.
- [ ] Seni rahatsız eden her şeyi yaz. Sıradaki aşamayı o liste belirlesin.

---

## Sonra (v1)

Bir haftalık kullanımdan sonra seç. Her biri ayrı oturum:

| İş | Kapsam | Kayıt |
|---|---|---|
| Uyku zamanlayıcı | Süre ya da şarkı sonu, son 30 saniyede `player.volume` ile kıs | F15 |
| Senkron şarkı sözü | Yapıldı (0.8.0). Kalan: .lrc dosyası içe ve dışa aktarma | F12 |
| Etiket düzenleme | Ad, sanatçı, albüm, kapak; dosyaya yaz | F11 |
| Yumuşak geçiş | İkinci ExoPlayer; albüm çalarken kapalı. En riskli iş, önce kısa deneme yap | F24 |
| Ses eşitleme (0.25.0'da yapıldı, `docs/mimari.md`) | ffmpeg `ebur128=peak=true`, hedef -14 LUFS, tepe -1 dB'yi geçmesin | F13 |
| Widget | Kapak rengine uyan 3 boy | F19 |
| Wear OS | Önce sistem medya kontrolü yetiyor mu bak; ayrı proje büyüklüğünde | F23 |

Yapma listesi: YouTube hesabıyla giriş [F28], birlikte dinleme [F27], reklam, sunucu.
