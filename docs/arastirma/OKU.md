# Müzik uygulaması dataset

Yerel çalan, kullanıcının kendi YouTube API anahtarını girdiği ve yt-dlp'nin gömülü olduğu bir Android müzik uygulaması için araştırma. Tarih: 24 Aralık 2026.

## Nereden başlamalı

- **Okumak için:** `gezgin.html`. Tarayıcıda açılır, internet istemez, tüm tablolarda arar.
- **Claude Code için:** `dataset.jsonl` ya da `dataset.json`. Her satırda `tablo` ve kayıt kimliği var (kaynaklarda `kod`, diğerlerinde `id`).
- **Tablo programı için:** `csv/` klasörü.

## Önce bilmen gerekenler

1. **API ile indirme aynı uygulamada YouTube kurallarına aykırı.** Kurallar izinsiz indirmeyi, sesi videodan ayırmayı ve görünmeyen oynatıcıdan çalmayı yasaklıyor. Play Store'a girmez; anahtarın bağlı olduğu proje kapatılabilir. Tablo: `politika_risk`.
2. **İndirmede önce `visionos` istemcisini dene.** Birden çok projede aynı ses biçimlerini JavaScript çözmeden 1,4-6 saniyede verdi. Varsayılan yol telefonda 15-20 saniye sürebiliyor, onu yedek tut. Tablo: `indirme_stratejileri`.
3. **Günde 100 arama hakkı var** (Google'ın resmi sayfası). Hatalı istek de kotadan düşer. Yazarken arama yapma, link yapıştırmayı öne çıkar.
4. **yt-dlp sık güncelleniyor.** Son bir yılda 15 kararlı sürüm çıktı, aradaki medyan süre 13 gün. Uygulama içi güncelleme şart.
5. **Android 17'de arka plan sesi hata vermeden susabiliyor.** Tablo: `android17_ses`, test komutu içinde.
6. **Hazır arama Türkçede çalışmıyor.** SQLite'ın üç hazır yöntemi de "isik" ile "ışık"ı eşleştiremedi. Çözüm ve test: `turkce_arama_testi`.
7. **Kendi telefonuna `adb` ile kurmak geliştirici doğrulamasından muaf.** Tablo: `kurulum_yollari`.

## Kullanıcılar ne diyor

107 yorum kaydı kodlandı: 31 tanesi açılan yorum sayfalarından, 76 tanesi arama sonucunda görünen yorum parçalarından. Uzun yorumlar konuya göre bölündü, yani bir kişi birden çok kayıtta olabilir. Kullanıcı adları alınmadı, yorumlar kendi cümlelerimle özetlendi.

| Ana konu | Kayıt | Olumsuz | Ne yapmalı |
|---|---|---|---|
| Çevrimdışı ve indirme | 20 | 17 | İnen dosya ortak klasörde kalır, uygulama kendiliğinden silmez; yerel çalma hiçbir ağ isteği beklemez |
| Dokunuş ve jest | 14 | 9 | Yön kilidi, kenarda ölü bölge, her jeste anahtar, düğmeler arası nötr boşluk |
| Arka planda çalma | 12 | 10 | Ekran kapalı 2 saatlik test, konumu sürekli kaydetme, medya tuşuyla geri dönme |
| Kütüphane ve arama | 12 | 5 | En çok iki düzey, klasör görünümü, .lrc desteği, eksiksiz uzun liste |
| Performans ve ekran düzeni | 12 | 8 | Bilinen yerleşim, hızlı tepki, sık eylemler kaydırma arkasına saklanmaz |
| Karıştırma ve sıra | 11 | 9 | Karıştırma listenin dışına çıkmaz ve bitmeden tekrar etmez; yeni liste eski sırayı kapatır |
| Reklam | 7 | 5 | Hiç reklam yok; bu tek başına geçiş sebebi |
| Sahiplik ve gizlilik | 6 | 2 | Arşiv telefonda, hesap yok, ağ kullanan özellikler açıkça yazılı |
| Ses | 6 | 3 | Yumuşak geçiş v1, eşitleme kapatılabilir, ekolayzer sesi kısmaz |
| Öneri ve beğeni | 5 | 4 | Uzun süredir çalınmayanları getir; "bir daha çalma" kesin işlesin |
| Kullanım anları | 2 | 1 | Uyku zamanlayıcı v1, araç için doğrudan karışık çal |

Sayılar yaygınlık göstermez. Yorumlar rastgele seçilmedi; sorun arayan aramalardan ve şikayet sitelerinden geldiği için olumsuzlar fazla.

## Kanıt sütunu nasıl okunur

| Değer | Anlamı | Kayıt |
|---|---|---|
| resmi | Resmi belge, politika ya da projenin kendi sayfası | 108 |
| araştırma | Ölçüme ya da gözleme dayanan çalışma | 22 |
| test | Bu araştırmada çalıştırılan test ya da onun kuralı | 29 |
| ikincil | Başka kaynağı aktaran yazı | 38 |
| haber | Haber sitesi | 35 |
| topluluk | Yorum, forum, hata kaydı, tek geliştirici ölçümü | 184 |
| öneri | Claude'un tasarım kararı ya da ayrıca doğrulanmamış genel Android bilgisi | 274 |

Kanıt, satırdaki gerçeği destekler. Ondan çıkarılan tasarım kararı her zaman öneridir.

## Sınırlar

- Jest eşikleri, animasyon süreleri ve performans hedefleri **başlangıç değeri**. Yay değerleri Material 3 Expressive'den, ama ikincil kaynaktan alındı.
- Kaynakların çoğu arama özetinden okundu. Hangisinin nasıl okunduğu `kaynaklar` tablosunun `okuma` sütununda.
- Google Play sayfaları uygulama başına yalnız birkaç yorum gösteriyor.
- Okunamayanlar: Hacker News'teki uzun başlıklar (ziyaret sınırı, iki deneme), GitHub istek sıralamaları (site izin vermiyor), Poweramp'in Türkçe Play sayfası. Reddit başlıkları doğrudan okunmadı.
- `visionos` süreleri ayrı geliştiricilerin ölçümü; telefon ve bilgisayar karışık. YouTube bu yolu kapatabilir.
- Türkçe arama testi masaüstü SQLite 3.55 ile yapıldı, telefonda tekrarlanmalı.
- Atlama oranları 2014, tutuş oranları 2013, arşiv alışkanlıkları 2004 verisi.
- Hukuki görüş değildir.

## İlk sürüme göre ne değişti

Düzeltmeler `degisiklikler` tablosunda, eski ve yeni haliyle.

## Tablolar

Toplam 986 kayıt: 690 araştırma ve tasarım kaydı, 142 yt-dlp sürümü, 141 kaynak, 13 değişiklik.

| Dosya | Konu | Kayıt |
|---|---|---|
| `csv/01_kullanici_yorumlari.csv` | Kullanıcı yorumları | 107 |
| `csv/02_yorum_temalari.csv` | Yorumların özeti | 11 |
| `csv/03_kullanici_sikayetleri.csv` | Kullanıcı şikayetleri | 23 |
| `csv/04_teknik_altyapi.csv` | Teknik altyapı | 31 |
| `csv/05_indirme_stratejileri.csv` | İndirme yolları ve süreleri | 10 |
| `csv/06_ytdlp_secenekleri.csv` | yt-dlp seçenekleri | 26 |
| `csv/07_ytdlp_surumleri.csv` | yt-dlp sürümleri | 142 |
| `csv/08_youtube_api.csv` | YouTube API | 17 |
| `csv/09_politika_risk.csv` | Kurallar ve riskler | 15 |
| `csv/10_kurulum_yollari.csv` | Telefona kurma yolları | 6 |
| `csv/11_oynatma_ses.csv` | Oynatma ve ses | 18 |
| `csv/12_android17_ses.csv` | Android 17 ses kuralları | 10 |
| `csv/13_veri_modeli.csv` | Veri modeli | 30 |
| `csv/14_turkce_arama_testi.csv` | Türkçe arama testi | 7 |
| `csv/15_baslik_temizleme_kurallari.csv` | Başlık temizleme kuralları | 7 |
| `csv/16_baslik_temizleme_testi.csv` | Başlık temizleme testi | 14 |
| `csv/17_kapak_etiket_kaynaklari.csv` | Kapak ve etiket kaynakları | 7 |
| `csv/18_indirme_durumlari.csv` | İndirme durumları | 16 |
| `csv/19_dokunus_jestleri.csv` | Dokunuş ve jestler | 23 |
| `csv/20_haptik.csv` | Titreşim | 12 |
| `csv/21_animasyonlar.csv` | Animasyonlar | 20 |
| `csv/22_hareket_tokenlari.csv` | Resmi yay değerleri | 10 |
| `csv/23_ui_ekranlari.csv` | Ekranlar | 16 |
| `csv/24_ui_tercihleri.csv` | UI tercihleri | 18 |
| `csv/25_oynatici_trendleri.csv` | 2026 oynatıcı tasarımları | 8 |
| `csv/26_dinleme_aliskanliklari.csv` | Dinleme alışkanlıkları | 31 |
| `csv/27_kutuphane_davranisi.csv` | Arşiv alışkanlıkları | 9 |
| `csv/28_kullanim_senaryolari.csv` | Kullanım senaryoları | 12 |
| `csv/29_rakip_matrisi.csv` | Rakip matrisi | 9 |
| `csv/30_ozellik_onceligi.csv` | Özellik önceliği | 32 |
| `csv/31_erisilebilirlik.csv` | Erişilebilirlik | 11 |
| `csv/32_sistem_entegrasyonu.csv` | Sistem entegrasyonu | 13 |
| `csv/33_ayarlar.csv` | Ayarlar | 30 |
| `csv/34_performans_hedefleri.csv` | Performans hedefleri | 10 |
| `csv/35_mikrokopi.csv` | Uygulama metinleri | 23 |
| `csv/36_test_senaryolari.csv` | Test senaryoları | 38 |
| `csv/37_gizlilik_guvenlik.csv` | Gizlilik ve güvenlik | 10 |
| `csv/38_degisiklikler.csv` | Bu sürümde değişenler | 13 |
| `csv/39_kaynaklar.csv` | Kaynaklar | 141 |
