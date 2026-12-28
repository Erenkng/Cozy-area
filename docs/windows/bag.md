# Telefon ile bilgisayarın bağı

Eren, 28.12.2026: "Telefonla kendileri arasında bağlantı olsun, aynı listeler aynı ağdan eşitlensin; profil seçip uygulamada çıkan üstten ışıkla yayınlansın, bildirim ile onayla ya da reddet gelsin, onaylarsa artık bu PC ile bağlanmış olsun."

## Akış

1. Bilgisayarda "Telefonunu bağla" açılır; ev ağındaki telefonlar profilleriyle (ad, renk, fotoğraf) görünür.
2. Profile tıklanır. Telefonda ekranın üstünden ışık iner: "Ev bilgisayarı bağlanmak istiyor", Onayla ve Reddet. Uygulama arkadaysa bildirim gelir.
3. İki ekranda aynı dört rakam yazar; tutuyorsa araya giren yoktur.
4. Onaylanınca iki taraf ortak bir sır saklar (telefonda Keystore, bilgisayarda DPAPI). Sonra sormadan bağlanırlar.
5. Listeler ve beğeniler iki yönde eşitlenir.

## Hat (sürüm 2)

- **Bulma:** telefon, uygulama ekrandayken ve izin verildiyse 47831'e `MUZIK-NEREDE/2` yayar; bilgisayar `{"app":"muzik-pc","name","id","port","open"}` der. `open`: şu an yeni telefon arıyor. Bilgisayar yalnız eşleşmişse ya da ekranı açıksa dinler. İnternetten gelen bağlantı kabul edilmez.
- **Çerçeve:** 4 bayt uzunluk (büyük uçlu) ve içerik.
- **El sıkışma:** telefon önce selamının SHA-256'sını, bilgisayar kendi selamını, sonra telefon selamını gönderir (önce özet verildiği için dört rakam denenerek tutturulamaz). Selam: `{"v":2,"id","key","n","known"}`; `key` P-256 açık anahtarı (65 bayt), `n` 32 rastgele bayt, ikisi base64.
- **Anahtar:** `ana = HMAC-SHA256(ECDH ‖ sır, SHA-256(telefon selamı ‖ bilgisayar selamı))`; `sır` ilk tanışmada boş. Yön anahtarları `HMAC(ana, "telefondan")` ve `HMAC(ana, "bilgisayardan")`, rakamlar `HMAC(ana, "kod")`, kalıcı sır `HMAC(ana, "sır")`.
- **İletiler:** AES-256-GCM, 12 baytlık sayaç, JSON. Sır tutmuyorsa ilk ileti açılmaz, hat kapanır.

| İleti | Kimden | Anlamı |
|---|---|---|
| `me` | telefon | ad, renk, fotoğraf |
| `ask` | bilgisayar | bu profil seçildi; telefonda ışık yanar |
| `yes`, `no` | telefon | onay, ret |
| `paired` | bilgisayar | hat açık |
| `state` | telefon | listeler, beğeniler ve içlerindeki şarkılar |
| `do` | bilgisayar | telefonda yapılacak değişiklikler |
| `did` | telefon | yeni listelerin kimliği, bulunamayan şarkılar |
| `forget`, `ping` | ikisi | eşleşmeyi kaldır, buradayım |

## Eşitleme

Son ortak hal bilgisayarda saklanır; iki tarafın ona göre değişiklikleri birleştirilir. Bir tarafta silinen liste öteki tarafta değişmediyse silinir, değiştiyse kalır. Şarkı eklemeleri toplanır. Müzik dosyası hiçbir zaman silinmez. Bilgisayarda dosyası olmayan şarkı listede "telefonunda" diye durur.
