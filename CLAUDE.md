# Müzik

Tek kişinin, tek telefonda (Samsung Galaxy A55 5G) kullanacağı Android müzik uygulaması. Telefondaki müziği çalar. İstenirse YouTube'da arar (kullanıcının kendi Data API anahtarıyla) ve yt-dlp ile sesi telefona indirir. Mağazada yayınlanmayacak, `adb` ile kurulacak.

Uygulama adı ve paket adı geçici: `Müzik`, `com.eren.muzik`.

## Önce oku

1. `docs/mimari.md`: kararlar ve kurallar. Bir şey çelişirse bu dosya kazanır.
2. `docs/sema.sql`: veritabanı şeması. Room varlıkları birebir uymalı.
3. `docs/asamalar.md`: iş sırası. Yalnız sana verilen aşamayı yap.
4. `docs/testler/`: hazır test verileri. Birim testlerde bunları kullan.
5. `docs/arastirma/dataset.jsonl`: araştırma kayıtları. Aşamalarda `J10` ya da `F24` gibi bir kimlik görürsen `grep '"id": "J10"' docs/arastirma/dataset.jsonl` ile bak. Dosyanın tamamını okuma.

## Değişmez kurallar

- **Yerel çalma ağa bağlı değildir.** Uçak modunda her yerel ekran açılır ve çalar. Oynatma ve kütüphane kodundan ağ çağrısı yapma.
- **Dokunulan şarkı çalar.** Karıştırma açık olsa bile.
- **Karıştırma listenin dışına çıkmaz** ve liste bitmeden aynı şarkıyı tekrar çalmaz.
- **Uygulama müzik dosyasını kendiliğinden silmez.** Yalnız kullanıcı onayıyla.
- **Her jestin bir düğme karşılığı var** ve her jest ayarlardan kapanabilir.
- **API anahtarı** loga, hata metnine, URL'ye, yedeğe ve git'e girmez.
- **Google hesabı, YouTube girişi ve çerez yok.** Ekleme, önerme.
- **Reklam, analitik ve üçüncü taraf hata servisi yok.**
- Ekrandaki metinler Türkçe ve `strings.xml` içinde. Kod, sınıf ve sütun adları İngilizce.

## Kod düzeni

- Kotlin, Jetpack Compose, Material 3, Media3, Room, WorkManager, Coil. Bağımlılık enjeksiyonu elle (`AppContainer`), Hilt yok.
- Tek Gradle modülü. Paket sınırları `docs/mimari.md` bölüm 2'de; bağımlılık yönüne uy.
- Kütüphane sürümlerini ezberden yazma. Projeyi kurarken resmi sürüm sayfasına bak, `libs.versions.toml` içine yaz.
- Dış süreçleri ve saati arayüz arkasına koy (`YtDlpRunner`, `Clock`) ki testte sahtesi kullanılabilsin.
- Yeni kütüphane eklemeden önce nedenini söyle ve onay iste.

## Bitti demeden önce

1. `./gradlew testDebugUnitTest lintDebug assembleDebug` temiz geçer.
2. Aşamanın kabul ölçütlerini tek tek yaz: geçti, kaldı ya da denenemedi. Denemediğin şeye "çalışıyor" deme.
3. Telefon bağlıysa `adb install -r` ile kur ve aşamadaki komutları çalıştır. Bağlı değilse kullanıcının yapacağı kontrolleri listele.
4. Telefonda yalnız kullanıcının görebileceği şeyler (his, akıcılık, ses) için kısa bir kontrol listesi bırak.
5. Mimariden saptıysan `docs/mimari.md` dosyasını aynı değişiklikte güncelle.
