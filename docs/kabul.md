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
