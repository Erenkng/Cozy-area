#pragma once
#include "Library.h"
#include "Sync.h"
#include <QJsonObject>

/** Telefonun kitaplığındaki şarkı; bilgisayarda dosyası olmayabilir. */
struct PhoneSong { qint64 id = 0; QString title, artist, album; qint64 durationMs = 0; bool liked = false; };

/** Çalma listesi. Şarkı eksi ise telefonundur (kimliğinin eksisi) ve bilgisayarda dosyası yoktur. */
struct SongList { qint64 id = 0, phone = 0; QString name; QList<qint64> songs; };

/**
 * Listeler ve telefonla eşitlenmeleri. Telefonun şarkısı bilgisayardakiyle ad, sanatçı ve süreden eşlenir. Son ortak hal
 * saklanır; değişiklikler [Sync::merge] ile birleşir.
 */
class Shelf {
public:
    explicit Shelf(Library &library) : library(library) {}
    void load();
    /** Kitaplık değişti: telefonun şarkıları yeniden eşlenir, artık bilgisayarda olanlar yerine geçer. Beğenisi dosyasına geçecek şarkılar döner. */
    QList<qint64> match(const QHash<qint64, Song> &songs);

    const QList<SongList> &lists() const { return all; }
    const SongList *list(qint64 id) const;
    QList<qint64> songsOf(qint64 id) const { const auto *one = list(id); return one ? one->songs : QList<qint64>(); }
    /** Listelerde ya da beğenilenlerde olup bilgisayarda dosyası olmayanlar; kimlikleri eksi. */
    QList<Song> away() const;

    qint64 create(const QString &name, const QList<qint64> &songs = {});
    void rename(qint64 id, const QString &name);
    void drop(qint64 id);
    /** Eklenen sayısı; listede olan ikinci kez eklenmez. */
    int add(qint64 id, const QList<qint64> &songs);
    void take(qint64 id, const QList<qint64> &songs);
    void move(qint64 id, qint64 song, int by);
    void like(qint64 awaySong, bool on);

    struct Met { QJsonObject answer; QHash<qint64, bool> likes; bool changed = false, done = false; };
    /** Telefonun hali geldi. [likedHere]: bilgisayardaki beğenilenler. */
    Met meet(const QJsonObject &state, const QSet<qint64> &likedHere);
    /** Telefon değişiklikleri yaptı; ortak hal saklanır. */
    bool did(const QJsonObject &message);
    /** Bağ kalktı: listeler kalır, telefonla ilgisi biter. */
    void part();

private:
    qint64 key(qint64 song) const { return song > 0 ? -toPhone.value(song, -song) : song; }
    qint64 home(qint64 key) const { return key < 0 ? toPc.value(-key, key) : key; }
    void keep(const SongList &list);
    void keepBase(const Sync::Side &both);
    Sync::Side base() const;
    Library &library;
    QList<SongList> all;
    QHash<qint64, PhoneSong> phone;
    QHash<qint64, qint64> toPc, toPhone;
    Sync::Side waiting;
    QString waitingRev;
};
