# Ölçümler: Aşama 0, motor denemesi

Durum, 24.12.2026: uygulama yazıldı ve derlendi, **telefonda henüz denenmedi**. Projenin asıl sorusu (yt-dlp bu telefonda hızlı ve kararlı mı?) hâlâ açık. Aşağıdaki telefon ölçümleri dolmadan Aşama 1'e geçme.

## Kabul ölçütleri

| Ölçüt | Sonuç | Not |
|---|---|---|
| Hızlı modda 10 linkin en az 9'u iniyor, ortanca 8 sn altı | denenemedi | Telefon gerekiyor. Uygulama oranı ve ortancayı kendisi hesaplıyor |
| Uyumlu mod en az 3 linkte çalışıyor | denenemedi | Telefon gerekiyor |
| İptalden 3 sn sonra python süreci yok [Q16] | bilgisayarda geçti, telefonda denenemedi | Linux'ta gerçek yt-dlp 2026.12.12 ve onun alt süreci 30 ms'de öldü. Uygulama telefonda 3 sn sonra kendisi sayıp yazıyor |
| Dosya m4a, kapak kare, etiketler dolu | denenemedi | Uygulama her indirmede ölçüp tabloya yazıyor. Kapak için aşağıdaki uyarıya bak |
| Python ve QuickJS sürümü ekranda | denenemedi | Ekran yazıldı; pakette Python 3.12 ve QuickJS 2025-04-26 var |

## Telefon ölçümleri

Uygulamadaki "CSV olarak paylaş" çıktısını Claude Code'a ver; bu tablo oradan doldurulacak.

| Mod | Ağ | Video | Çözümleme | Toplam | Biçim | Boyut | Çıkış | Hata | Kapak |
|---|---|---|---|---|---|---|---|---|---|
| | | | | | | | | | |

## Kütüphane neyi ekliyor, neyi bozuyor

youtubedl-android 0.18.1 kaynağından okundu.

| Davranış | Sonucu | Ne yaptık |
|---|---|---|
| Pakette yt-dlp 2025.11.12 var, `visionos` yok | Güncellemeden "Hızlı" mod sessizce varsayılan istemcilere döner ve ölçüm yanlış olur | İlk açılışta otomatik güncelleme. Uyarı görülürse deneme sayılmıyor (`ESKI_MOTOR`) |
| `--js-runtimes quickjs:…/libqjs.so` ekliyor | Zararsız; Uyumlu mod için gerekli | Aynısını biz veriyoruz |
| `--ffmpeg-location …/libffmpeg.so` ekliyor | Gerekli | Aynısını biz veriyoruz |
| `--cache-dir` göremezse `--no-cache-dir` ekliyor | `addCommands` ile verilen seçenekleri görmüyor | `execute()` kullanılmıyor, sorun yok |
| İptalde süreç numarası yerine iş kimliğini `pstree`'ye veriyor | Yalnız python ölür; QuickJS ve ffmpeg çalışmayı sürdürebilir | `ProcessTree`: ağaç `/proc` üzerinden bulunup öldürülüyor |
| Hatada çıkış kodunu vermiyor | Çıkış kodu ölçülemez | `ProcessHost` süreci kendisi başlatıyor |
| stderr'i canlı vermiyor | Uyarılar ancak iş bitince görünür | İki akış da canlı geliyor |

Mimari bölüm 5'teki komut değiştirilmedi; bir birim testi komutu belgeyle karşılaştırıyor.

## Bilgisayarda denenenler

yt-dlp 2026.12.12, uygulamanın süreç kodu ve yerel bir web sunucusu ile. YouTube'a bağlanılmadı.

- İndirme: `DL`, `PP`, `FILE` satırları canlı geliyor ve ayrıştırılıyor, dosya m4a.
- Yalnız video biçimi: `FORMAT_YOK`, dosya inmiyor.
- Olmayan sunucu adı: `AG_YOK`.

## Açık konular

1. **Kapak her zaman kare olmayabilir.** Küçük resim jpg gelirse yt-dlp "already is in target format" deyip dönüştürmeyi, dolayısıyla kırpmayı atlıyor; bilgisayarda kapak 1280×720 kaldı. webp gelirse sorun yok. Telefonda kare olmayan kapak çıkarsa komutta `--convert-thumbnails png` denenebilir ya da kırpma içe aktarmada yapılır.
2. **Canlı yayın linki hatasız ama dosyasız biter** (`!is_live` süzgeci). Şimdilik `BILINMEYEN` yazıyor; hata tablosuna ayrı satır gerekebilir.
3. **Python 3.12'nin payı az.** yt-dlp 2026.12.12 en az 3.11 istiyor. Alt sınır 3.13'e çıkarsa kütüphane güncellenmeden motor güncellenemez (mimari bölüm 10, ikinci risk).
