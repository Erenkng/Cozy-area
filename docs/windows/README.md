# Windows uygulaması: Omurga

Eren'in seçimi, 28.12.2026: beş tıklanabilir tasarımın içinden **Omurga** ("çok güzel"). Henüz yapılmadı; burada seçilen tasarım ve hazırlık durur.

**Fikir:** pencereyi dikey bir omurga ikiye böler. Solda kitaplık, sağda şarkı. Omurga hem sürüklenen ayraç, hem kumanda, hem de süre çizgisidir; söylenen satır çalma çizgisinin karşısında durur, çevirisi yanındaki sütundadır.

| Dosya | İçinde |
|---|---|
| `prototip/proto/omurga/index.html` | 60 sayfanın tıklanabilir hali; tarayıcıda açılır. Görünüşte bu kazanır |
| `ozellikler.md` | Telefondaki 119 özellik ve bilgisayardaki karşılığı |
| `tasima.md` | Hangi kod aynen kullanılır, ne değişir, en zor beş iş |

## Kararlar

- **C++ ile yazılır** (Eren'in kararı, 28.12.2026). Kod `windows/` içinde, telefon uygulamasından ayrı derlenir; Gradle'a girmez.
- Araçlar: **Qt 6** (pencere, çizim, SQLite, ses çıkışı; LGPL, paylaşımlı kitaplık) ve **FFmpeg** (ses dosyasını açma, etiket ve kapak; LGPL derlemesi). Arayüzün düzeni Qt'nin QML dosyalarında, geri kalan her şey C++.
- Telefonun kuralları C++'ta yeniden yazılır ve aynı denemelerden geçer (`windows/tests`): sıra, karıştırma, adlar, sözler.
- Bütün özellikler gelir; gelemeyen dokuzu `ozellikler.md` içinde (titreşim, NFC, menteşe gibi). `tasima.md` Kotlin varsayımıyla yazıldı; paketlerin işi ve en zor beş yer hâlâ geçerli.
- `CLAUDE.md` kuralları burada da geçerli: yerel çalma ağa bağlı değildir, müzik dosyası kendiliğinden silinmez, anahtar kaydedilmez, Google hesabı ve reklam yoktur.
- Sürümü `windows/SURUM`; ön sürüm olarak `windows-x.y.z` etiketiyle yayınlanır, telefonun güncellemesi görmez.

## Kod

| Dosya | İşi |
|---|---|
| `Media` | FFmpeg: etiket, kapak, biçim, örnek açma |
| `Engine` | Halka, boşluksuz geçiş, erime, ses kartı kendi iş parçacığında |
| `Library` | SQLite ve tarama; kaybolan dosyanın kaydı silinmez |
| `Queue`, `Lyrics`, `Text`, `Peaks`, `Tone` | Sıra kuralları, sözler, ad ve arama, dalga, kapaktan renk |
| `App`, `Models` | Arayüzün gördüğü her şey |
| `Frame` | Kendi başlık çubuğu; yerleştirme, boyutlama ve gölge Windows'unki |
| `Check` | `--kontrol klasör`: kurulu uygulamanın kendini denemesi |

Burada (Linux) derlemek: Qt 6.8+ ve FFmpeg ile `cmake -S windows -B yapi`, sonra `cmake --build yapi`. Windows'ta kurulum dosyasını `.github/workflows/windows.yml` yapar ve dener.

## Sıra

1. **Deneme sürümü:** Omurga penceresi (kendi başlık çubuğu, yan yana yerleşme, sürüklenen ayraç), klasör seçme ve tarama, çalma, dalga, sözler, Şarkılar tablosu, kurulum dosyası.
2. Listeler ve telefonla eşitleme (0.51.0, `bag.md`); kitaplığın kalanı, küçük pencere, tepsi, medya tuşları.
3. Ses ve hız, oda taklidi, DJ geçişi, geçiş düzenleyici.
4. Çevrimiçi çalma, indirme, sözlerin çevirisi.
5. DJ, müzik haritası, plak, kapak tasarlama, liste getirme.
6. Birlikte dinle ve paylaşma; telefon uygulamasına da ev ağı bağlantısı gerekir.
