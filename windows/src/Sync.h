#pragma once
#include <QHash>
#include <QList>
#include <QSet>
#include <QString>

/**
 * Telefon ile bilgisayarın listelerini birleştirir. Şarkı anahtarı eksi ise telefonun şarkısıdır (kimliğinin eksisi),
 * artı ise yalnız bilgisayarda olan. Son ortak hal bilinir; iki tarafın ona göre değişiklikleri toplanır.
 */
namespace Sync {
struct List {
    /** Bilgisayardaki ve telefondaki kimliği; yoksa 0. */
    qint64 pc = 0, phone = 0;
    QString name;
    QList<qint64> songs;
    bool operator==(const List &) const = default;
};
struct Side { QList<List> lists; QSet<qint64> likes; };

/** Telefonda yapılacak tek değişiklik. */
struct Op {
    enum Kind { New, Name, Songs, Drop, Like } kind;
    /** New: bilgisayardaki liste; Name, Songs, Drop: telefondaki; Like: şarkı. Şarkılar hep telefonunkiler. */
    qint64 id = 0;
    QString name;
    QList<qint64> songs;
    bool on = false;
};
struct Result {
    /** İki tarafın varacağı hal. [pc] sıfırsa bilgisayarda yeni açılır. */
    Side both;
    QList<Op> phone;
    /** Bilgisayardan kalkacak listeler. */
    QList<qint64> dropped;
};
Result merge(const Side &base, const Side &pc, const Side &phone);

/** İki dizilişin birleşimi; [base] ilk tanışmada boştur, o zaman hiçbir şarkı düşmez. */
QList<qint64> songs(const QList<qint64> &base, const QList<qint64> &pc, const QList<qint64> &phone);
}
