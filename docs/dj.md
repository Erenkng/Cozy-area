# DJ'i zeki yapan otuz iş

Eren'in isteği (29.12.2026): iki listedeki otuz fikrin hepsi. Üç sürümde çıkar. Biten satır işaretlenir.

Kurallar: her şey telefonda hesaplanır, dinleme geçmişi dışarı çıkmaz, dil modeli yok, uçak modunda DJ çalışır, uydurma söz söylenmez.

## 0.55.0: seni ve şarkıları tanıma

- [x] Neden geçtin: dinlenen pay ve "sonraki"ye basılıp basılmadığı (`DjPlay.value`)
- [x] Diğer işaretler: başa sarma, sesi açma, sözleri açma (`play_events.signals`), listelere ekleme
- [x] Bıkkınlık: sevilen şarkı erken geçilmeye başlayınca dinlenir (`DjKnow.tired`)
- [x] O anki hal: bu oturumda tutanlara benzeyen öne geçer (`DjKnow.tonight`)
- [x] Yan yana dinlenenler (`DjKnow.together`)
- [x] Sesten benzerlik (`song_shapes.sound`)
- [x] Sözlerden konu (`DjTopics`)
- [x] Hangi şarkıdan sonra hangisi (`DjKnow.follows`)
- [x] Haftanın ritmi ve günün alışkanlıkları (`DjKnow.time`)
- [x] Kulaklık, araba, hoparlör (`play_events.device`)
- [x] Dönemler (`DjKnow.period`)
- [x] Akıllı deneme: yeni şarkı güven varken, tutmazsa hemen tanıdık
- [x] Kendini sınama (`DjGuess`)
- [x] Neden bu şarkı (`DjWhy`)

## 0.56.0: set kurma

- [x] Bu gece böyle olsun: yalnız o oturumun kuralları (`Dj.rule`, `DjOrder`)
- [x] Karmaşık istek: sanatçı, hava, yıl, konu bir arada (`DjOrder.of`)
- [x] Beş şarkı sonrası: planı ileri doğru kurma (`DjPath`; dört ile beş şarkılık parçalar)
- [x] Enerji çizgisi (`DjSet.curve`)
- [x] Süreli set
- [x] Kaç dakikan var: oturumun genelde ne kadar sürdüğü (`DjKnow.usualMinutes`, `DjBrain.contour`)
- [x] Şuraya götür: seçilen şarkıya adım adım
- [x] Uykuya indir
- [x] Koşu temposu (`StepMeter`, `DjSet.stride`)
- [x] Seti sakla (`Dj.setlist`)

## 0.57.0: çalma ve konuşma

- [x] Nakarat seti (`HookFinder`, `DjSet.Kind.HOOKS`)
- [x] İki şarkı bir arada (`Scout.mash`, `MixStyle.MASH`)
- [x] Sesle iste (`DjEars`)
- [x] Şarkının hikâyesi (`SongStories`)
- [x] Ortak DJ (`ShareMessage.Taste`, `Dj.welcome`)

## 0.59.0: usta DJ

- [x] Son nakaratın ardından bırakma (`Hook.last`, `SongShape.leaves`)
- [x] Cümle başı (`Heard.phrases`)
- [x] Söze yer açma (`Ride`)
- [x] Niyet ve yinelememe (`Hands`)
- [x] On altı ölçülük geçiş
- [x] Geçince yankı (`MixProcessor.spills`)

## 0.62.0: geçiş ayarları

- [x] Çıkış, giriş, uzunluk, efektler (`DjMixing`), beş hazır biçim
- [x] Geçişe atla (`DjViewModel.hearMix`)
