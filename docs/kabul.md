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

Bilgisayarda, kalıcı olmayan bir denemede (Robolectric, Android 17 görüntüsü) uygulama, servis ve gerçek Room birlikte açıldı. Karıştır, ekle, çıkar, taşı, liste değiştir ve geri al işlemlerinin her birinden sonra ekrandaki sıra oynatıcıdakiyle aynıydı. **Ses hiç çalınmadı**: test ortamında gerçek müzik dosyası yok.

## Aşama 3: Arayüz (sürüyor)

Yapıldı: tema, `Motion`, şarkı satırı, kapak, ilerleme çizgisi, mini ve tam ekran oynatıcı (tek ilerleme değeri), geri jesti, sıra ekranı, Ana, Ara, Kütüphane > Şarkılar.

Kaldı: albüm, sanatçı, liste ve klasör görünümleri; liste oluşturma ve "listeye ekle"; kapak ve satır kaydırma jestleri ile yön kilidi testi [Q37]; sırada sürükleme; çoklu seçim; titreşim; ayarlar; açık tema; JankStats ölçümü.
