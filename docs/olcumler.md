# Ölçümler: Aşama 0, motor denemesi

Durum, 24.12.2026: motor telefonda çalıştı, ama elde beş ölçüm var, beşi de aynı linkte ve mobil veriyle. Projenin asıl sorusu hâlâ açık. Eren 24.12.2026'da kalan ölçümleri ertelemeye ve Aşama 1'e geçmeye karar verdi. Aynı motorla çevrimiçi çalma 0.8.0'da telefonda çalıştı ve indirme aşamasına geçildi; 403'ün nedeni ve başarı oranı hâlâ ölçülmedi.

## Kabul ölçütleri

| Ölçüt | Sonuç | Not |
|---|---|---|
| Hızlı modda 10 linkin en az 9'u iniyor, ortanca 8 sn altı | sürüyor (2 denemede 1 indi) | Biri 8,4 sn, sınırın hemen üstünde; diğeri `HTTP_403`. Sonraki denemeler hızlandırılmış 0.0.2 sürümüyle |
| Uyumlu mod en az 3 linkte çalışıyor | sürüyor (1 / 3 link, 2 indirme) | Çözümleme 24,8 ve 24,6 sn; beklenen 15-20 sn, zaman aşımı 90 sn |
| İptalden 3 sn sonra python süreci yok [Q16] | bilgisayarda geçti, telefonda denenemedi | Linux'ta gerçek yt-dlp 2026.12.12 ve onun alt süreci 30 ms'de öldü. Uygulama telefonda 3 sn sonra kendisi sayıp yazıyor |
| Dosya m4a, kapak kare, etiketler dolu | 3 indirmede geçti, hepsi aynı link | m4a, 720x720, ad ve sanatçı dolu. Kapak için aşağıdaki uyarıya bak |
| Python ve QuickJS sürümü ekranda | onay bekliyor | Kullanıcı ekrana bakıp söyleyecek; pakette Python 3.12 ve QuickJS 2025-04-26 var |

## Telefon ölçümleri

Uygulamadaki "CSV olarak paylaş" çıktısını Claude Code'a ver; bu tablo oradan doldurulacak. Depo herkese açık olduğu için video kimliği ve adı buraya yazılmaz.

| Mod | Ağ | Video | Çözümleme | Toplam | Biçim | Boyut | Çıkış | Hata | Kapak |
|---|---|---|---|---|---|---|---|---|---|
| Uyumlu | mobil | V1 | 24,8 sn | 27,8 sn | 140 m4a | 5,3 MB | 0 | – | 720x720 |
| Hızlı | mobil | V1 | 8,4 sn | 11,6 sn | 140 m4a | 5,3 MB | 0 | – | 720x720 |
| Hızlı | mobil | V1 | – | 6,3 sn | 140 | – | 1 | HTTP_403 | – |
| Uyumlu | mobil | V1 | 24,6 sn | 26,2 sn | 140 m4a | 5,3 MB | 0 | – | 720x720 |
| Uyumlu, yalnız çöz | mobil | V1 | 20,8 sn | 20,9 sn | 140 | – | 0 | – | – |

İlk iki satır 0.0.1 sürümüyle ölçüldü. Sonraki üçünün sürümü kesin değil, saatine göre 0.0.2 olabilir. 0.0.2'den beri motor klasöre açılıyor, sürelerini öncekilerle karıştırma.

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

## Açılış süresi

yt-dlp tek dosyalık zip olarak geliyor ve içinde derlenmiş dosya yok; python her çalıştırmada baştan derliyor. 0.0.2'den beri zip bir kez klasöre açılıyor (`EngineUnpacker`), derlenmiş hali saklanıyor. Bilgisayarda, ağsız, 5 tekrar:

| | Zip | Klasör |
|---|---|---|
| `--version` | 0,5 sn | 0,2 sn |
| YouTube bağlantısı (ilk ağ isteğine takılana kadar) | 1,1 sn | 0,5 sn |

Telefondaki kazanç henüz ölçülmedi. Günlükte her satırın başında geçen saniye yazıyor; sürenin hangi adımda gittiği oradan görülür.

Yalnız çözmek 20,8 sn, indirmenin ilk satırına varmak 24,6 sn sürdü. Aradaki yaklaşık 4 saniyede kapak indiriliyor ve bilgi dosyası yazılıyor; bu tek karşılaştırmadır. Aynı pay Hızlı modda da varsa 8,4 saniyenin bir bölümü çözümleme değildir.

## Bilgisayarda denenenler

yt-dlp 2026.12.12, uygulamanın süreç kodu ve yerel bir web sunucusu ile. YouTube'a bağlanılmadı.

- İndirme: `DL`, `PP`, `FILE` satırları canlı geliyor ve ayrıştırılıyor, dosya m4a.
- Yalnız video biçimi: `FORMAT_YOK`, dosya inmiyor.
- Olmayan sunucu adı: `AG_YOK`.

## Açık konular

0. **Hızlı modda ara ara 403 (nedeni bilinmiyor).** Çözümleme bitti, biçim seçildi, ses dosyası istenince YouTube reddetti. Aynı link 7 dakika önce aynı modda inmişti, motor günceldi. Olasılıklar: mobil ağda çözümleme ile indirmenin farklı IP'den çıkması, ya da YouTube'un bu istemciyi ara sıra reddetmesi. Hemen ardından (45 sn sonra) aynı ağda `compat` indirdi: mimarideki `fast` → `compat` geçişi bu durumu kurtarıyor. Nedeni ayırmak için aynı link Wi-Fi ve mobilde art arda denenecek. 0.0.3'ten beri her denemenin günlüğü raporla geliyor.
1. **Kapak her zaman kare olmayabilir.** Küçük resim jpg gelirse yt-dlp "already is in target format" deyip dönüştürmeyi, dolayısıyla kırpmayı atlıyor; bilgisayarda kapak 1280×720 kaldı. webp gelirse sorun yok. Telefonda kare olmayan kapak çıkarsa komutta `--convert-thumbnails png` denenebilir ya da kırpma içe aktarmada yapılır.
2. **Canlı yayın linki hatasız ama dosyasız biter** (`!is_live` süzgeci). Şimdilik `BILINMEYEN` yazıyor; hata tablosuna ayrı satır gerekebilir.
3. **Python 3.12'nin payı az.** yt-dlp 2026.12.12 en az 3.11 istiyor. Alt sınır 3.13'e çıkarsa kütüphane güncellenmeden motor güncellenemez (mimari bölüm 10, ikinci risk).
4. **Sanatçı alanı kirli gelebiliyor.** V1'de sanatçının yanına kanal adı da eklenmiş, başlıkta "Official Music Video" kalmış. Beklenen durum; Aşama 5'te `track` / `artist` ve `TitleRules` kararı verilirken bu örnek hatırlanmalı.
