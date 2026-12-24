# Seçilen tasarım: Kapak Rengi (koyu)

Eren'in seçimi, 24.12.2026 (25 seçenekli sayfadan, 2 numara). `ui/theme` ve bileşenler buna uyar.

| Parça | Karar |
|---|---|
| Tema | Koyu. Zemin `#121214`, yüzey `#222226`, yazı `#F5F5F7`, vurgu `#8FB4FF` |
| Yazı | Outfit (400, 600, 700), SIL Open Font License 1.1, `res/font` |
| Köşe | 14 dp; kapak 10 dp; "Devam et" kartı 20 dp |
| Oynatıcı | Kapak kenardan kenara ve kırpılmadan; zeminin tamamı kapağın renginde, beyaz yazı okunana kadar koyultulur (`ReadableColor`) |
| Kapak ile zemin arası | Çizgi yok. Net kapak aşağı doğru saydamlaşır, altındaki bulanık kopyası zemine karışır (`MeltingCover`). Yazı bulanık bölgenin altında, düz zeminde durur |
| Çal düğmesi | Yuvarlak, beyaz, 80 dp |
| İlerleme | İnce çizgi, yuvarlak tutamak |
| Liste | Kapaklı satır, 64 dp; çalan şarkı vurgu renginde |
| Mini oynatıcı | Zemini şarkı ilerledikçe dolan şerit |
| Ana | Saate göre selam; zeminde çalan şarkının renginde ışık; kapağın bulanık haliyle büyük "Devam et" kartı; son döndürdüklerin iki sütun renkli kısa yol; ötekiler büyük kapak rafı. Hiç geçmiş yokken son eklenenler iki sütun büyük kapak |
| Gezinme | Yalnız simge, 4 sekme; adları ekran okuyucuya okunur |

Açık tema ve saf siyah (mimari bölüm 8) ayarlar ekranıyla birlikte gelecek. `docs/ekranlar` içindeki görüntüler örnek verilerle bilgisayarda alındı.
