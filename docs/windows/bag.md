# Telefon ile bilgisayarın bağı

Eren, 28.12.2026: "Telefonla kendileri arasında bağlantı olsun, aynı listeler aynı ağdan eşitlensin; profil seçip uygulamada çıkan üstten ışıkla yayınlansın, bildirim ile onayla ya da reddet gelsin, onaylarsa artık bu PC ile bağlanmış olsun."

## Akış

1. Bilgisayarda "Telefonunu bağla" açılır; ev ağındaki telefonlar profilleriyle (ad, renk, fotoğraf) görünür.
2. Profile tıklanır. Telefonda ekranın üstünden ışık iner: "Ev bilgisayarı bağlanmak istiyor", Onayla ve Reddet. Uygulama arkadaysa bildirim gelir.
3. İki ekranda aynı dört rakam yazar; tutuyorsa araya giren yoktur.
4. Onaylanınca iki taraf ortak bir sır saklar (telefonda Keystore, bilgisayarda DPAPI). Sonra sormadan bağlanırlar.
5. Listeler ve beğeniler iki yönde eşitlenir.

## Hat (sürüm 2)

Bağlantıyı hep bilgisayar açar: gelen bağlantı olsaydı Windows güvenlik duvarı izin sorardı.

- **Bulma:** telefon, Müzik ekrandayken ya da çalarken ve ayarı açıkken 47831 numaralı UDP kapısını dinler. Bilgisayar `MUZIK-NEREDE/3` diye sorar: ev ağına yayınla, son bilinen adrese ve arada /24 içindeki adreslere tek tek. Telefon `{"app":"muzik","id","port"}` der; `id` bu iş için üretilmiş rastgele bir kimliktir, ad ve fotoğraf açıkta gitmez. İnternetten gelen bağlantı kabul edilmez.
- **Çerçeve:** 4 bayt uzunluk (büyük uçlu) ve içerik.
- **El sıkışma:** telefon selamının SHA-256'sı, bilgisayarın selamı, telefonun selamı. Önce özet verildiği için araya giren, dört rakamı deneyerek tutturamaz. Selam: `{"v":2,"id","key","n"}`, bilgisayarınkinde `known` da vardır; `key` P-256 açık anahtarı (65 bayt), `n` 32 rastgele bayt, ikisi base64.
- **Anahtar:** `ana = HMAC-SHA256(ECDH ‖ sır, SHA-256(telefonun selamı ‖ bilgisayarın selamı))`; `sır` ilk tanışmada boştur. Yön anahtarları `HMAC(ana, "telefondan")` ve `HMAC(ana, "bilgisayardan")`, rakamlar `HMAC(ana, "kod")`, kalıcı sır `HMAC(ana, "sır")`.
- **İletiler:** AES-256-GCM, 12 baytlık sayaç, JSON. Sır tutmuyorsa ilk ileti açılmaz, hat kapanır.

| İleti | Kimden | Anlamı |
|---|---|---|
| `me` | telefon | ad, renk, fotoğraf |
| `ask`, `never` | bilgisayar | bu profil seçildi, vazgeçildi |
| `yes`, `no` | telefon | onay, ret |
| `paired` | bilgisayar | hat açık |
| `state` | telefon | listeler, beğeniler ve özetleri (`rev`); gerekirse bütün şarkıların adı ve süresi |
| `want` | bilgisayar | halini yeniden söyle |
| `do` | bilgisayar | `rev` haline göre yapılacak değişiklikler |
| `did` | telefon | yapıldı mı, açılan listelerin kimliği. Bu arada telefonda bir şey değiştiyse uygulanmaz, yeni hal gider |
| `synced` | bilgisayar | eşitlendi |
| `forget`, `ping` | ikisi | bağı kaldır, buradayım |

**Bilinen sınır:** açık Wi-Fi'de aynı ağdaki biri de telefona bağlanıp profil adını ve fotoğrafını görebilir (Müzik açıkken). Listeleri göremez; onun için onay gerekir. Ayarlar, Bilgisayar'dan kapatılır.

## Eşitleme

Son ortak hal bilgisayarda saklanır; iki tarafın ona göre değişiklikleri birleştirilir. Bir tarafta silinen liste öteki tarafta değişmediyse silinir, değiştiyse geri gelir. Şarkı eklemeleri toplanır. Müzik dosyası hiçbir zaman silinmez. Şarkılar ad, sanatçı ve süreden (3 saniye) eşlenir. Bilgisayarda dosyası olmayan şarkı listede "telefonunda" diye durur; yalnız bilgisayarda olan şarkı telefona yazılmaz ama bilgisayardaki listeden de düşmez.

Kod: telefonda `link/` ve `ui/pc/`, bilgisayarda `Link`, `Secure`, `Sync`, `Shelf`; denemenin telefonu `Pretend`.
