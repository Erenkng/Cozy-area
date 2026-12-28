#pragma once
#include <QHash>
#include <QList>
#include <QRandomGenerator>
#include <QString>
#include <optional>

enum class Origin { User, Context };
enum class RepeatMode { Off, All, One };

struct QueueSong {
    qint64 id = 0;
    QString artist;
    bool missing = false;
    /** Son birkaç saatte dinlendi mi? */
    bool justPlayed = false;
};

struct QueueItem {
    qint64 id = 0;
    qint64 songId = 0;
    Origin origin = Origin::Context;
    /** Listedeki asıl yeri; karıştırma kapanınca buna dönülür. */
    int source = -1;
    bool operator==(const QueueItem &) const = default;
};

struct QueueState {
    QList<QueueItem> items;
    int at = -1;
    bool shuffle = false;
    RepeatMode repeat = RepeatMode::Off;
    QString context;
    const QueueItem *current() const { return at >= 0 && at < items.size() ? &items[at] : nullptr; }
};

/** Sıranın kuralları; telefondaki QueueEngine ile aynı. Durum alır, yeni durum verir. */
class QueueRules {
public:
    explicit QueueRules(quint32 seed = QRandomGenerator::global()->generate()) : random(seed) {}

    /** [tapped] hemen çalar, karıştırma açık olsa bile. Verilmezse (Karışık çal) ilk şarkıyı karıştırma belirler. */
    QueueState play(const QueueState &before, const QList<QueueSong> &songs, std::optional<qint64> tapped, const QString &context, bool shuffle);
    /** Çalan şarkıdan ve daha önce elle eklenenlerden sonra, listeden gelenlerden önce. */
    QueueState add(QueueState state, qint64 songId) const;
    /** Açınca kalanlar karılır, kapatınca listenin asıl sırasına dönülür; çalan şarkı yerinde kalır. */
    QueueState setShuffle(QueueState state, bool on, const QList<QueueSong> &songs);
    QueueState move(QueueState state, int from, int to) const;
    /** Çalan şarkı çıkarılırsa sıradaki çalar; sondaysa bir önceki. */
    QueueState remove(QueueState state, qint64 itemId) const;
    /** Şarkı kendiliğinden bitince çalacak yer; yoksa -1. */
    static int following(const QueueState &state);

private:
    QList<QueueItem> shuffled(QList<QueueItem> items, const QueueItem *before, const QList<QueueSong> &songs);
    QRandomGenerator random;
};
