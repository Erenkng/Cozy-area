<div align="center">

<img src="docs/readme/logo.webp" width="112" alt="Müzik logosu: yarısı oluklu bir plak">

# Müzik

Telefonundaki müziği çalan Android uygulaması.<br>
Reklam yok, hesap yok, izleme yok.

[**İndir**](https://github.com/erenkng/cozy-area/releases) · [Sorular](#sorular) · [Kendin derle](#nasıl-derlerim)

<img src="docs/readme/ana.webp" width="24%" alt="Ana ekran: kaldığın şarkı, DJ ve sana özel karışımlar"> <img src="docs/readme/oynatici.webp" width="24%" alt="Tam ekran oynatıcı: kapak ekranın kenarlarına kadar"> <img src="docs/readme/sozler.webp" width="24%" alt="Şarkıyla birlikte akan sözler"> <img src="docs/readme/dj.webp" width="24%" alt="DJ ekranı: kapağın renkleriyle aydınlanan zeminde DJ’in sözü">

</div>

## Sorular

**Başlarken:** [Bu ne?](#bu-ne) · [Telefonumda çalışır mı?](#telefonumda-çalışır-mı) · [Nasıl kurarım?](#nasıl-kurarım)<br>
**Dinlerken:** [Uçak modunda çalar mı?](#uçak-modunda-çalar-mı) · [DJ ne yapıyor?](#dj-ne-yapıyor) · [Sözler nereden geliyor?](#sözler-nereden-geliyor) · [Şarkılar neden aynı yükseklikte?](#şarkılar-neden-aynı-yükseklikte-çalıyor) · [Karıştırma nasıl?](#karıştırma-nasıl-çalışıyor)<br>
**Dosyalar:** [Şarkı indirebilir miyim?](#şarkı-indirebilir-miyim) · [Yanımdakine nasıl gönderirim?](#yanımdakine-nasıl-şarkı-gönderirim) · [Dosyalarımı siler mi?](#dosyalarımı-siler-mi)<br>
**Cihazlar:** [Tablet ve katlanabilir?](#tablette-ve-katlanabilirde-nasıl-görünür)<br>
**Gizlilik:** [Dışarı ne gidiyor?](#telefondan-dışarı-ne-gidiyor)<br>
**Meraklısına:** [Güncelleme](#nasıl-güncellenir) · [Derleme](#nasıl-derlerim) · [Ne denenmedi?](#neler-henüz-denenmedi)

---

### Bu ne?

<img align="right" src="docs/readme/kitaplik.webp" width="30%" alt="Kitaplık: beğendiklerin, sanatçılar ve albümler tek listede">

Tek kişinin tek telefonu için yapılmış bir müzik uygulaması. Mağazada yok, olmayacak. Kod burada açık duruyor; işine yararsa sen de kullanabilirsin.

Telefondaki MP3, AAC, Opus ve FLAC dosyalarını bulur, sanatçı ve albüme göre dizer, çalar. Renkleri kendi seçmez, çalan şarkının kapağından alır.

### Telefonumda çalışır mı?

**Android 16** ya da yenisi ve 64 bit ARM işlemci gerekir. Hedef telefon Samsung Galaxy A55. Daha eski Android sürümlerine kurulmaz.

### Nasıl kurarım?

1. [Sürümler](https://github.com/erenkng/cozy-area/releases) sayfasından `muzik-….apk` dosyasını indir.
2. Dosyayı aç. Android, bu kaynaktan uygulama kurmaya izin isteyecek.
3. Uygulamayı aç ve müzik iznini ver. Şarkıların kendiliğinden bulunur.

### Uçak modunda çalar mı?

Evet. Telefondaki müzik internet istemez, her yerel ekran açılır ve çalar. İnternet arama, çevrimiçi çalma, indirme, keşif listeleri, söz ve sanatçı bilgisi için kullanılır; hiçbiri çalmayı bekletmez.

<br clear="right">

### DJ ne yapıyor?

<img align="right" src="docs/readme/dj2.webp" width="30%" alt="DJ konuşurken oynatıcı: kapağın yerinde ışık ve büyük yazıyla söylediği söz">

Neyi ne zaman dinlediğine ve neyi atladığına bakar, dörder şarkılık bölümler hazırlar: son günlerde elinden düşmeyenler, aylardır açmadıkların, tek bir sanatçı, bir on yıl ya da hiç duymadığın şarkılar.

- Bölüm başında telefonun kendi Türkçe sesiyle kısa bir söz söyler. Sesi kapatabilirsin.
- İki şarkıyı üst üste atlarsan havayı kendisi değiştirir.
- "90'lar", "beğendiklerim" ya da bir sanatçı adı yazıp istekte bulunabilirsin.
- Dinlediğin şarkının kaç gün sonra yeniden gelebileceğini sen seçersin.

Şarkılar birbirine vuruşu vuruşuna karışarak geçer; tempoları uzaksa yumuşakça. İstersen bunu her listede açabilir ya da kapatabilirsin.

Söylediklerinde yapay zekâ yok: yalnız dinleme geçmişindeki gerçekleri söyler. O geçmiş telefondan çıkmaz.

### Sözler nereden geliyor?

Dosyanın içinde söz varsa oradan, yoksa [LRCLIB](https://lrclib.net)'den. Zamanı bilinen sözler şarkıyla birlikte akar; bir satıra dokununca şarkı oraya gider. Bir kez bulunan söz telefonda kalır, internetsiz okunur.

Başka dildeki sözler telefonda, internetsiz çevrilebilir. Kendi DeepL anahtarını girersen çeviri oradan gelir.

<br clear="right">

### Şarkılar neden aynı yükseklikte çalıyor?

<img align="right" src="docs/readme/ses.webp" width="30%" alt="Ses ayarları: eşit ses, ses zenginleştirme ve ekolayzır">

Eski kayıtlar kısık, yeniler yüksektir. Uygulama her şarkıyı bir kez ölçer ve hepsini aynı yüksekliğe getirir. Albümü sırayla dinlerken şarkıların arasındaki fark korunur.

**Ses zenginleştirme** ayrı bir şey: sıkıştırılmış dosyaların kaybettiği en tiz sesleri, şarkının kendi sesinden yeniden kurar. Kaybolanı geri getirmez, ona yakın bir benzerini üretir. Kayıpsız dosyaya dokunmaz.

İkisi de kapanabilir, dosyaların ikisinde de değişmez.

### Karıştırma nasıl çalışıyor?

- Dokunduğun şarkı çalar, karıştırma açık olsa bile.
- Listenin dışına çıkmaz ve liste bitmeden aynı şarkıyı tekrar çalmaz.
- Beş biçimi var: akıllı, tam rastgele, keşfet, sevdiklerin, yeniler.

<br clear="right">

### Şarkı indirebilir miyim?

Evet. Ses, açık kaynaklı [yt-dlp](https://github.com/yt-dlp/yt-dlp) ile telefona iner. Hesap, çerez ya da giriş istemez, kopya korumasını kırmaz. Kendi müzik sunucunu (Navidrome gibi Subsonic uyumlu) ya da web klasörünü de kaynak olarak ekleyebilirsin.

> [!IMPORTANT]
> Yalnız indirme hakkın olan şeyleri indir: kendi kayıtların, açık lisanslı ya da izin verilmiş müzikler. İndirdiklerinden ve kullandığın sitelerin kurallarına uymaktan sen sorumlusun.

### Yanımdakine nasıl şarkı gönderirim?

İki telefonda da uygulamayı açıp telefonların arkalarını birbirine değdir. NFC ile tanışırlar; olmuyorsa biri kod gösterir, öteki yazar. Dosyalar ikisinin kendi arasında kurduğu Wi-Fi ağından gider; modem ve internet kullanılmaz. Karşı taraf onaylamadan hiçbir şey kaydedilmez.

### Bilgisayarda da var mı?

<div align="center">
<img src="docs/readme/pc-ana.webp" width="49%" alt="Windows uygulaması: ana sayfa"> <img src="docs/readme/pc-masa.webp" width="49%" alt="Windows uygulaması: DJ masası">
</div>

Var, Windows 10 ve 11 için ayrı bir uygulama; tarayıcı değil. Kurulum dosyası (`.msi`) sürümler sayfasında. Müzik klasörünü gösterirsin, şarkıların sütunlarda dizilir. DJ, mix, sözler, YouTube ve indirme orada da çalışır.

Telefonda Ayarlar, Bilgisayar'dan eşleşince beğenilerin ve listelerin bilgisayara geçer, telefonun da kumanda olur. İkisi ev ağında şifreli konuşur, internete çıkmaz. Müzik dosyaları geçmez; bilgisayarda olmayan şarkı internetten çalar.

### Dosyalarımı siler mi?

Kendiliğinden asla. Silmeyi sen istersen Android'in kendi onay penceresi açılır. Düzelttiğin adlar ve kapaklar da dosyaya yazılmaz, uygulamada tutulur.

### Tablette ve katlanabilirde nasıl görünür?

<div align="center">
<img src="docs/readme/katli-ana.webp" width="49%" alt="Açık katlanabilir: solda ana ekran, sağda oynatıcı"> <img src="docs/readme/katli-soz.webp" width="49%" alt="Açık katlanabilir: solda sözler, sağda oynatıcı">
</div>

Dokunulan her şey başparmakların altında: bir köşede sekmeler, ötekinde çalma kadranı. Katlanabilirde hiçbir düğme kıvrımın üstüne gelmez. Yarı açık masaya koyunca üst yarı bakmak, alt yarı dokunmak içindir. Solaklar için kadran yer değiştirir.

### Telefondan dışarı ne gidiyor?

Reklam, analitik ve hata servisi yok. İstatistiklerin ve dinleme geçmişin telefonda kalır. Dışarı, o işe yetecek kadarı gider:

| Ne zaman | Nereye | Ne gider |
| --- | --- | --- |
| Arama, listeler, keşif | Deezer, Apple ve YouTube | Aranan ad ya da sevdiğin sanatçının adı |
| Söz bulma | LRCLIB | Şarkı ve sanatçı adı |
| Eksik kapak ve adları tamamlama | Deezer | Şarkı ve sanatçı adı |
| Sanatçı bilgisi | MusicBrainz, Wikidata, Vikipedi, Deezer | Sanatçı adı |
| Çevrimiçi çalma, indirme | YouTube, Internet Archive ya da eklediğin kaynak | Seçilen şarkı |
| Çeviri dilini telefona indirme | Google | Dilin adı |
| DeepL ile çeviri (istersen) | DeepL | Şarkının sözü |
| Güncelleme denetimi | GitHub | Kişisel hiçbir şey |

Sunucular, her internet bağlantısında olduğu gibi IP adresini görür.

### Nasıl güncellenir?

Uygulama yeni sürümü buradaki sürümler sayfasından kendisi bulur; dosyanın parmak izini ve imzasını denetler. İlk güncellemede senden onay ister. İstemezsen ayarlardan kapat, dosyayı elle kur.

### Nasıl derlerim?

Android Studio yeter; JDK ve SDK onunla gelir.

```
./gradlew assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Windows'ta `gradlew.bat` kullan. Kendi derlediğin sürüm başka bir anahtarla imzalanır: buradaki APK'nın üstüne kurulmaz, güncellemesini de almaz.

<details>
<summary>Kendi imza anahtarını kullanmak</summary>

Anahtarı **bir kez** üret, proje klasöründe çalıştır ve parolayı not et:

```
keytool -genkeypair -v -keystore muzik.jks -alias muzik -keyalg RSA -keysize 4096 -validity 20000
```

`local.properties` dosyasına ekle:

```
muzik.keystore.path=muzik.jks
muzik.keystore.password=PAROLAN
```

`muzik.jks` dosyasını yedekle. İkisi de git'e girmez.

</details>

Kararlar [docs/mimari.md](docs/mimari.md), görünüm [docs/tasarim.md](docs/tasarim.md), sıradaki işler [docs/buyuk-guncelleme.md](docs/buyuk-guncelleme.md) içinde.

### Neler henüz denenmedi?

Uygulama bilgisayarda otomatik testlerle deneniyor; telefonda denenmemiş bölümler var: yaklaştırıp paylaşma, otomatik güncelleme, DJ'in sesi ve gerçek bir katlanabilir bunların başında. Tam liste [docs/kabul.md](docs/kabul.md) içinde. Bir sorun görürsen [buradan yaz](https://github.com/erenkng/cozy-area/issues).

### Bu görüntüler gerçek mi?

Gerçek uygulamanın ekranları, bilgisayarda çekildi. Şarkılar, sanatçılar ve kapaklar örnek için uydurma. Arka plandaki renk geçişleri burada sade görünür, telefonda akar.

---

<sub>Başlıca parçalar: Kotlin, Jetpack Compose, Media3, Room, Coil, ML Kit, yt-dlp, FFmpeg ve [youtubedl-android](https://github.com/yausername/youtubedl-android) (GPL-3.0). Adı geçen markalar sahiplerinindir; uygulamanın onlarla bağı yoktur.</sub>
