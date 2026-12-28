#pragma once
#include <QString>

/** Ad kuralları ve arama; telefondaki TrackNaming ile aynı davranır. */
namespace Text {
struct Naming { QString title, artist, album; };

/** Etiketlerden ya da etiket yoksa dosya adından ("Sanatçı - Ad"). */
Naming naming(const QString &title, const QString &artist, const QString &album, const QString &fileName, const QString &folderName);

/** Aramada büyük küçük harf, Türkçe harf ve şapka ayrımı kalkar: "Işık" ile "isik" aynıdır. */
QString fold(const QString &text);

/** Bütün sözcükler geçiyor mu? [folded] önceden [fold] edilmiştir. */
bool matches(const QString &folded, const QString &query);

/** 4:05, 1:02:09. */
QString clock(qint64 ms);
}
