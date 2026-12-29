# Seçilen tasarım: Kapak Rengi (koyu)

Eren'in seçimi, 24.12.2026 (25 seçenekli sayfadan, 2 numara). `ui/theme` ve bileşenler buna uyar.

| Parça | Karar |
|---|---|
| Tema | Koyu. Zemin `#121214`, yüzey `#222226`, yazı `#F5F5F7`, vurgu çalan kapağın rengi (`SongAccent`), çalan yokken beyaz |
| Yazı | Outfit (400, 600, 700), SIL Open Font License 1.1, `res/font`. Material temada Google Sans Flex, yuvarlak uçlu (400, 600, 700, 800), SIL Open Font License 1.1 |
| Köşe | 14 dp; kapak 10 dp |
| Oynatıcı | Eren'in 24.12.2026'da gönderdiği örneğe göre: kapak kenardan kenara; zemin kapağın çok koyu rengi, üstünde kapağın bulanık hali (`ReadableColor.ambient`, yazı her kapakta okunur). Üstte "Şimdi çalıyor" ve liste adı, solda küçült, sağda üç nokta. Ad ve sanatçı solda, kalp sağda |
| Kapak ile zemin arası | Çizgi yok. Kapak ekranın 64 dp altından başlar; üst ve alt kenarına doğru saydamlaşır. Arkasında bulanık kopyası, onun da üstünde ve altında ayna görüntüsü var: üstte ekranın tepesine kadar uzanır, altta zemine karışır (`MeltingCover`) |
| Çal düğmesi | Yuvarlak, beyaz, 76 dp. Aynı sırada karıştır, önceki, sonraki (çift ok), tekrar |
| İlerleme | İnce çizgi, yuvarlak tutamak |
| Süre satırı | Solda geçen, sağda kalan süre; ortada dosyanın gerçek biçimi: "FLAC Hi-Res", "FLAC Kayıpsız", "MP3 320 kbps" (`QualityLabel`) |
| Alt haplar | Ses çıkışı (Android'in kendi penceresini açar); uyku zamanlayıcı ve sıra. Örnekteki söz ve mikrofon düğmeleri özellikleri gelince eklenecek; iş yapmayan düğme konmaz |
| Liste | Kapaklı satır, 64 dp; çalan şarkı vurgu renginde |
| Mini oynatıcı | Gezinmenin üstünde yüzen hap (aşağıda). Solda kapağın akan renkleri, ortada eriyip sağda bulanık cama döner |
| Kar ve yılbaşı | Seyrek, küçük taneler; öğelerin üstünde ince, dalgalı birikinti. Ana sayfada selamın sağında, kartların arkasında ağaç. Kardan adam yok (Eren’in kararı) |
| Ana | Saate göre selam; zeminde çalan şarkının renginde ışık; son döndürdüklerin iki sütun renkli kısa yol; ötekiler büyük kapak rafı. Hiç geçmiş yokken son eklenenler iki sütun büyük kapak |
| Kütüphane | Tepede çalan kapağın renginde ışık. Başlık, altında sayı ve süre, sağda yeniden tara; aşağı kaydırınca başlık kapanır, bölümler kalır. Şarkılar: tek satırda sıralama, karıştır, çal; 40 şarkıdan sonra sağda Türkçe harf çubuğu. Listeler: "Beğendiklerim" bandı ve iki sütun kapak. Albümler iki sütun, sanatçılar üç sütun yuvarlak, klasörler satır |
| Küme sayfası | Liste, albüm, sanatçı, klasör: ortada kapak (dört farklı kapak varsa ikişerli), ad, şarkı sayısı ve süre, Çal ve Karışık çal. Çalma listesinde Düzenle: sürükle ya da çıkar |
| Ana ekran karışımları | Kapakların renginde 212 x 236 kart, üst üste üç kapak; köşe 28, kapak 14, boşluk 14 |
| Haftanın özeti | Dakika, yedi günün alttan büyüyen çubukları, üst üste gün sayısı; dokununca ayrıntı |
| Ayarlar | Üstte kitaplığın büyüklüğü; her bölüm gri simge ve tek kart, satırlar arası 2 dp; seçimler alttan panelde |
| Sanatçı sayfası | Tepeden başlayıp zemine eriyen fotoğraf, büyük ad, yer ve yıllar, türler. Çal ve Karışık çal; en çok dinlediklerin; Hakkında (5 satır, açılır); kütüphanendeki albümler; şarkılar; diskografi (sende olan albümde tik) |
| Logo | Yarım plak: gece zemin `#1D1D1F`, tek parça krem daire `#F6F1E7`, olukları yalnız sağ yarıda. Düz renk; geçiş, parlama, gölge yok. Eren 17 çizim ve 6 renk arasından seçti |
| Karşılama | Altı adım, tek çekim: karanlıkta duran plağın çevresinde dolaşan kamera (`WelcomeShow`). İlk üç saniye yalnız plak, sonra yazılar. Çocuksu öğe yok: yüz, konfeti, zıplama kullanılmaz (Eren’in kararı, 25.12.2026); his ışıktan, derinlikten ve ağır kamera hareketinden gelir. |
| Hareketli kapak | Karışımların, listelerin ve kapağı olmayanların adından çıkan dört katmanlı kapağı (`CoverRecipe`). Ad kapağın içinde sol üstte, 25 sp; logo yok. Listenin sayfasında aynı desen başlığın arkasını doldurur. |
| Ara | Kutu boşken: son aramalar, iri sıra numaralı "Şu an Türkiye bunu dinliyor", kendi renginde tür kartları. Yazınca: kapağının ışığında "En iyi sonuç" kartı, yuvarlak sanatçılar, telefondaki şarkılar, çevrimiçi şarkılar (katalog ve YouTube tek listede), albümler. Kutuda sanatçı adları sırayla önerilir. Bağlantı yapıştırınca video alt sayfası ya da liste ekranı |
| Sözler | Oynatıcının altındaki söz düğmesi kapağı sözlere çevirir; kapak bulanık zeminde kalır. Outfit ExtraBold, 33 sp; söylenen beyaz, ötekiler uzaklaştıkça solar ve bulanıklaşır. Satıra dokununca oradan çalar. Sağ altta zaman ayarı ve başka sürüm |
| Söz çevirisi | Sözlerin sağ altında çeviri düğmesi; Türkçesi her satırın altında küçük. Dil inmemişse düğmede nokta |
| Karıştırma | Sıra ekranının üstünde haplar: Sırayla, Akıllı, Tam rastgele, Keşfet, Sevdiklerin, Yeniler; altında tek cümle açıklama |
| Çevrimiçi şarkı | Satırda ve oynatıcıda küçük bulut. Ses beklenirken adın altında "Bağlanıyor…", çal düğmesinde dönen halka |
| İndirilenler | İnen şarkı üstte kartta, adımı ve yüzdesiyle; altında sırada, inemeyen, biten. Hatalı satırda neden ve tek düğme. Sağ üstte Duraklat |
| Hazır listeler | Ana ekranda yana kayan kapaklar; sayfasında sıra numarası, Çal, Karışık çal, Tümünü indir |
| Ayarlar | Ana ve Kütüphane'de sağ üstte. Şimdilik YouTube anahtarı ve denemeler |
| Seçim | Uzun bas: satır vurgulanır, altta işlem çubuğu (sıraya ekle, listeye ekle, listeden çıkar) |
| Gezinme | Simge ve ad, 4 sekme; yazılar ayardan hep, yalnız seçili ya da gizli |
| Köşeler | İç içe köşeler eş merkezlidir: iç yarıçap = dış yarıçap - boşluk. Hap 52 içinde düğme 44, boşluk 4; kart 40 = düğme 24 + boşluk 16; kart 20 = kapak 10 + boşluk 10 |
| Kitaplık | Tek raf: listeler, albümler, sanatçılar son dinlenene göre; üstte süzgeç hapları, liste ya da ızgara. "Beğendiklerim" ve "Bütün şarkılar" sabit |
| Liste sayfası | Listenin kapaklarından geniş renk ağı, sol üstte büyük ad, altta bilgi, yuvarlak karıştır, beyaz Çal hapı, sıraya ekle; sayfa zemini aynı tonda |
| Sanatçı sayfası | Ekranı enine kaplayan fotoğraf zemine erir; ortada büyük harfli, geniş aralıklı ad ve fotoğrafın zemine zıt en canlı renginde 80 dp çal dairesi; hemen altında son çıkan yayının kartı |
| Söz ekranı | Çeviri ve söz ayarı şarkı adının sağında, liste ve kalbin yerinde. Denetimler 5 saniye dokunulmazsa çekilir, ad ve iki düğme altta kalır; o alana dokununca ya da yukarı çekince döner, çekerken parmağı izler |

Açık tema ve saf siyah (mimari bölüm 8) ayarlar ekranıyla birlikte gelecek. `docs/ekranlar` içindeki görüntüler örnek verilerle bilgisayarda alındı.

## Hareket

Yaylar ve süreler `ui/motion/Motion.kt` içinde. Sistem animasyonları kapalıysa geçişler 150 ms'lik solmaya döner; dalga, çubuk ve uçan kapak durur.

| Nerede | Ne olur | Kayıt |
|---|---|---|
| Uygulamaya giriş | Plak dönerek gelir, olukları çizilir, durur. Sonra göbeğindeki delik büyür ve uygulama içinden görünür; krem yüzey ekranı kaplamadan söner | |
| Sözler | Satırlar yaylanarak, alttakiler biraz geç, dalga gibi yükselir. Kelime zamanı varsa kelime yumuşak kenarla dolar, hafifçe kalkar, uzun kelime ışıldar. Sözsüz arada nefes alan üç nokta. Elle gezince netleşir ve 4 saniye bekler | M09 |
| Şarkı geçişi | Sıradaki kapak sağ alttan sıvı gibi açılır, sınırı kırılarak akar; zemin rengi birlikte değişir | |
| Söylenen kelime | Soldan sağa dolar, 2 dp yükselir; 0,7 saniyeden uzun söyleniyorsa ışıldar. Her kelime ayrı ölçülüp kırpmadan çizilir, ışıltı yalnız o kelimede olur | |
| Mini oynatıcı | Gezinmenin üstünde yüzen hap. İçinde kapağın dört renginden ağ alttan yükselir, tepeye varmadan erir; çalarken yavaşça akar. İlerleme, çalma düğmesinin halkasında. Açılınca hap ekrana büyür | |
| Gezinme | Zemini ortasından yukarı doğru eriyip listeye karışır; seçili sekmenin arkasındaki hap kayar ve şarkının rengini alır | |
| Satırı çekme | Altından alan açılır: eşiğe kadar gri, eşikte yeşil (sıra) ya da pembe (beğeni); simge ortasında büyür, eşikte zıplar ve titreşim gelir; bırakınca tik olur, satır yaylanıp oturur | |
| Şarkı paneli | Alttan yaylanarak çıkar, o şarkının kapağının renginde; satırlar sırayla kabarıp oturur. Üç nokta menülerinin hepsi bu biçimde | |
| Liste indirme | Ok, inerken dolan halka, bitince beyaz dairede tik | |
| Söz zemini | Kapakta gerçekten görünen baskın renkler (`CoverPalette`) birbirinin içine ağır ağır akar. Renk olduğu gibi kalır, yalnız beyaz yazı okunmayacak kadar açıksa koyulur | |
| Beğenme | Kalbin içi alttan dolar, 200 ms; başka hareket yok | |
| Büyüyen düğmeler | Ses çıkışı, ses biçimi ve üç nokta kendi yerinden, kendi biçiminde yaylanarak karta büyür; içeriği kadar yer kaplar, dışarı dokununca düğmeye geri çekilir (`GrowCard`) | |
| Dil sorusu | Yerden tümsek gibi kabarır, yayılır, yerden kopup karta dönüşür | |
| Geri | Sayfa parmakla küçülür, köşeleri yuvarlanır, altından önceki sayfa kayarak aydınlanır; vazgeçince yaylanıp oturur. Geri düğmesinde aynı kayma | |
| Sayfa açma | Sağdan kayar, alttaki geriye çekilip kararır | |
| Mini ↔ tam ekran | Kapak mini yerinden çıkar, ortaya gelir, büyür; zemin alttan yükselir, yazılar sonra belirir. Parmak, dokunma ve geri jesti aynı değeri sürer | M01, M02 |
| Kapağı yana kaydırma | Sonraki kapak kenardan gelir, zemin iki kapağın renginin arasında akar; eşikte hafif titreşim | M03, M07, H03 |
| Çal düğmesi | Üçgen iki çubuğa dönüşür; basılıyken daire yumuşak kareye döner | M04, M05 |
| Beğeni | Kalp büyür, sekiz nokta saçılır | M06 |
| İlerleme | Düz çizgi (dalgalısını Eren istemedi); tutunca tutamak büyür | |
| Şarkı adı | Gidilen yöne göre kayarak değişir | |
| Sıraya ekle | Kapak eğri yoldan mini oynatıcıya uçar, mini kapak zıplar | M11 |
| Sırada sürükleme | Satır kalkar, ötekiler kayar; her geçişte tık | M10, H08 |
| Çalan satır | Kapağın üstünde oynayan üç çubuk | |
| Sekmeler | 150 ms solma, seçili simge büyür; liste kaldığı yerde | M15 |
| Kartlar | Basınca hafif çöker | |
| Kapağa çift dokunma | Sağda +10 sn, solda −10 sn | J11 |

## Renk kuralı

- Uygulamanın kendi rengi yoktur; renk kapaktan gelir. Elle seçilmiş mavi, mor, pembe geçiş kullanılmaz.
- Söz zemini dışında bir ağdaki renkler tek aileden olur: en baskın kapak rengi kalır, ötekiler ona 38 dereceye kadar yaklaştırılır (`Harmony`).
- Kapağı olmayan yerde zemin gridir. Krem yalnız logoda ve "Beğendiklerim" kapağındadır.
- Yeşil, kırmızı ve sarı yalnız anlam taşıdığında: sıraya ekle, beğen, pil.

## Tablet

İki elle, alt köşelerinden tutarken: bir köşede sekmeler, Ayarlar ve geri (76 x 68 dp), ötekinde kadran. Kadranda çal 100 dp, çevresinde sürüklenen ilerleme yayı, dışında sıra, önceki, beğen, sonraki, söz; hepsi köşeden ölçülür. Yukarısı yalnız bakmak içindir. Ekran iki eşit sayfadır: sekmelerin yanında sayfa, öteki yanda oynatıcı; kapak panele erir ve şarkılar arasında karışır. Sözler ve sıra sayfanın yerinde açılır, o zaman oynatıcı bütün ekrana tek zeminle yayılır. Dar tablette oynatıcı altta banttır.

**0.49.0:** Yukarıdaki kadranlı düzenin yerini beş düzen aldı (`LargeLook`); kuralları `docs/mimari.md` 0.49.0 bölümünde.

## Albüm sayfası

Kapak kenardan kenara, alt yarısı kapağın kendi renklerinden geçişe erir; ad ve düğmeler onun üstünde.

## Yaklaştırıp paylaşma

Telefonlar değince ekranın tam ortasında bembeyaz bir ışık açılır, ekran oradan içeri çekilir ve iki dalga geçer (2,1 saniye); sırtları iki telefonun kapak renklerinde, artlarında yanıp sönen taneler. Buluşma sürdükçe ışık plakların arkasında nefes alır, bağlanınca ve bitince bir kez parlar. Sonra ortada beliren plak ikiye ayrılır; bağlanınca iç içe geçer. Şarkılar giderken noktalar akar, alan plağın çevresi dolar. Al ve Gönder altta, 64 dp.

## DJ küresi

DJ'in yüzü kapağın renkleriyle dolu, akan bir küre ve üç yumuşak halkadır (`DjOrb`). Dururken nefes alır, vuruşta kabarır. Konuşurken her sözcük küreyi iter, itki halkalara sırayla geçer. Hava değişince küre büzülüp dışarı bir dalga salar. Tam ekran oynatıcıda DJ konuştuğu sürece kapağın yerini küre ve söylediği söz alır, susunca kapak döner. Ana ekrandaki kartta küçüğü durur. Oynatıcıda beyaz DJ hapı havayı değiştirir. Animasyonlar kapalıysa küre durgundur.

## 0.35.0

- **Çal düğmesi** oynatıcıda ve DJ’de cam: iki yanındaki simgelerle bir durur. Küçük kartlarda beyaz kalır. Simgenin köşeleri yuvarlak, çubukları kalın.
- **DJ zemini** kapağın renginden ama doygunluğu ve ışığı kısılmış; bütün ekranı kapladığı için tam canlısı göz yoruyordu.
- **DJ konuşurken** salon kararır, dört spot iner; ses dalgası yok.
- **Yenilik ekranı:** önce hepsinin listesi, sonra her biri canlı görsel, bir cümle ve üç ayrıntı. Kaydırarak ya da düğmeyle.
- **DJ duyguları** renkli haplardır; seçerken müzik değişmez, “Bu duyguyla çal” deyince geçer.
