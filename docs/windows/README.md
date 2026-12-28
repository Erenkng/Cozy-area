# Windows uygulaması: Omurga

Eren'in seçimi, 28.12.2026: beş tıklanabilir tasarımın içinden **Omurga** ("çok güzel"). Henüz yapılmadı; burada seçilen tasarım ve hazırlık durur.

**Fikir:** pencereyi dikey bir omurga ikiye böler. Solda kitaplık, sağda şarkı. Omurga hem sürüklenen ayraç, hem kumanda, hem de süre çizgisidir; söylenen satır çalma çizgisinin karşısında durur, çevirisi yanındaki sütundadır.

| Dosya | İçinde |
|---|---|
| `prototip/proto/omurga/index.html` | 60 sayfanın tıklanabilir hali; tarayıcıda açılır. Görünüşte bu kazanır |
| `ozellikler.md` | Telefondaki 119 özellik ve bilgisayardaki karşılığı |
| `tasima.md` | Hangi kod aynen kullanılır, ne değişir, en zor beş iş |

## Kararlar

- Bütün özellikler gelir; gelemeyen dokuzu `ozellikler.md` içinde (titreşim, NFC, menteşe gibi).
- Eski Windows uygulaması (0.31-0.34) 27.12.2026'da kaldırılmıştı. Görünüşü geri gelmez; ses motoru, klasör tarama, anahtar kasası, indirme ve kurulum kodu `git show 374970a^:desktop/...` ile alınıp güncellenir.
- Telefonla ortak kod kopyalanmaz, aynı dosyadan derlenir.
- `CLAUDE.md` kuralları burada da geçerli: yerel çalma ağa bağlı değildir, müzik dosyası kendiliğinden silinmez, anahtar kaydedilmez, Google hesabı ve reklam yoktur.

## Sıra

1. **Deneme sürümü:** Omurga penceresi (kendi başlık çubuğu, yan yana yerleşme, sürüklenen ayraç), klasör seçme ve tarama, çalma, dalga, sözler, Şarkılar tablosu, kurulum dosyası.
2. Kitaplığın kalanı, sıra, arama, sağ tık, küçük pencere, tepsi, medya tuşları; telefondaki yedeği yükleme.
3. Ses ve hız, oda taklidi, DJ geçişi, geçiş düzenleyici.
4. Çevrimiçi çalma, indirme, sözlerin çevirisi.
5. DJ, müzik haritası, plak, kapak tasarlama, liste getirme.
6. Birlikte dinle ve paylaşma; telefon uygulamasına da ev ağı bağlantısı gerekir.

## Eren'in onayını bekleyen

- `CLAUDE.md` tek Gradle modülü der; bilgisayar için ikinci modül (`:desktop`).
- Kütüphane ve araçlar: Compose Desktop (pencere), gömülü SQLite (kitaplık), kotlinx-coroutines-swing, JNA (Windows'un başlık çubuğu, medya tuşları, anahtar kasası), ffmpeg (ses açma). Hepsi eski uygulamada kullanılmıştı.
