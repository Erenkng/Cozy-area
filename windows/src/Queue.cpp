#include "Queue.h"
#include <algorithm>

static qint64 nextId(const QueueState &state) {
    qint64 most = 0;
    for (const auto &item : state.items) most = qMax(most, item.id);
    return most + 1;
}

QueueState QueueRules::play(const QueueState &before, const QList<QueueSong> &songs, std::optional<qint64> tapped, const QString &context, bool shuffle) {
    // Kimlikler hiç tekrar etmesin ki motordan geç gelen eski olay yeni sırayla karışmasın.
    const qint64 first = nextId(before);
    QList<QueueItem> items;
    for (int i = 0; i < songs.size(); i++) if (songs[i].id == tapped || !songs[i].missing) items += QueueItem{first + i, songs[i].id, Origin::Context, i};
    if (items.isEmpty()) return before;
    int start = 0;
    for (int i = 0; i < items.size(); i++) if (items[i].songId == tapped) { start = i; break; }
    QueueState out = before;
    if (!shuffle) out.items = items;
    else if (!tapped) out.items = shuffled(items, nullptr, songs);
    else {
        const QueueItem head = items.takeAt(start);
        out.items = QList<QueueItem>{head} + shuffled(items, &head, songs);
    }
    out.at = shuffle ? 0 : start;
    out.shuffle = shuffle;
    out.context = context;
    return out;
}

QueueState QueueRules::add(QueueState state, qint64 songId) const {
    int index = state.at + 1;
    while (index < state.items.size() && state.items[index].origin == Origin::User) index++;
    state.items.insert(index, QueueItem{nextId(state), songId, Origin::User, -1});
    state.at = qMax(state.at, 0);
    return state;
}

QueueState QueueRules::setShuffle(QueueState state, bool on, const QList<QueueSong> &songs) {
    const QueueItem *now = state.current();
    if (!now) { state.shuffle = on; return state; }
    const QueueItem current = *now;
    const auto before = state.items.first(state.at);
    QList<QueueItem> user, context, head, tail;
    for (const auto &item : state.items.sliced(state.at + 1)) (item.origin == Origin::User ? user : context) += item;
    if (on) {
        head = before;
        tail = shuffled(context, user.isEmpty() ? &current : &user.last(), songs);
    } else {
        // Elle eklenen bir şarkı çalıyorsa listede kalınan yer, ondan önce çalan liste şarkısıdır.
        int anchor = current.source;
        for (auto it = before.crbegin(); anchor < 0 && it != before.crend(); ++it) if (it->origin == Origin::Context) anchor = it->source;
        QList<QueueItem> list;
        for (const auto &item : before + context) if (item.origin == Origin::Context) list += item;
        std::stable_sort(list.begin(), list.end(), [](const auto &a, const auto &b) { return a.source < b.source; });
        for (const auto &item : list) (item.source <= anchor ? head : tail) += item;
        for (const auto &item : before) if (item.origin == Origin::User) head += item;
    }
    state.items = head + QList<QueueItem>{current} + user + tail;
    state.at = head.size();
    state.shuffle = on;
    return state;
}

QueueState QueueRules::move(QueueState state, int from, int to) const {
    if (from == to || from < 0 || to < 0 || from >= state.items.size() || to >= state.items.size()) return state;
    const qint64 current = state.current() ? state.current()->id : 0;
    state.items.move(from, to);
    for (int i = 0; i < state.items.size(); i++) if (state.items[i].id == current) state.at = i;
    return state;
}

QueueState QueueRules::remove(QueueState state, qint64 itemId) const {
    for (int i = 0; i < state.items.size(); i++) if (state.items[i].id == itemId) {
        state.items.removeAt(i);
        if (i < state.at) state.at--;
        state.at = qMin(state.at, int(state.items.size()) - 1);
        break;
    }
    return state;
}

int QueueRules::following(const QueueState &state) {
    if (!state.current()) return -1;
    if (state.repeat == RepeatMode::One) return state.at;
    if (state.at + 1 < state.items.size()) return state.at + 1;
    return state.repeat == RepeatMode::All ? 0 : -1;
}

/**
 * Her sanatçının şarkıları listeye eşit aralıklarla serpilir; saf rastgelede olan "hep aynı sanatçı geldi" yığılmaları
 * olmaz. Az önce dinlenenler ikinci yarıya kalır. Sonra yan yana düşen aynı sanatçılar bir kez ayrılır.
 */
QList<QueueItem> QueueRules::shuffled(QList<QueueItem> items, const QueueItem *before, const QList<QueueSong> &songs) {
    QHash<qint64, const QueueSong *> known;
    for (const auto &song : songs) known.insert(song.id, &song);
    const auto artist = [&](qint64 id) { const auto *song = known.value(id); return song ? song->artist : QString(); };
    QHash<QString, QList<QueueItem>> groups;
    for (const auto &item : items) { const QString who = artist(item.songId); groups[who.isEmpty() ? QStringLiteral("#%1").arg(item.songId) : who] += item; }
    QHash<qint64, double> places;
    QStringList names = groups.keys();
    names.sort();
    for (const auto &name : names) {
        auto &group = groups[name];
        std::shuffle(group.begin(), group.end(), random);
        const double gap = 1.0 / group.size(), start = random.generateDouble() * gap;
        for (int i = 0; i < group.size(); i++) {
            const double place = start + i * gap + (random.generateDouble() - 0.5) * gap * 0.4;
            const auto *song = known.value(group[i].songId);
            places[group[i].id] = song && song->justPlayed ? 0.5 + place / 2 : place;
        }
    }
    std::stable_sort(items.begin(), items.end(), [&](const auto &a, const auto &b) { return places[a.id] < places[b.id]; });
    QString last = before ? artist(before->songId) : QString();
    for (int i = 0; i < items.size(); i++) {
        if (!last.isEmpty() && artist(items[i].songId) == last)
            for (int j = i + 1; j < items.size(); j++) if (artist(items[j].songId) != last) { items.swapItemsAt(i, j); break; }
        last = artist(items[i].songId);
    }
    return items;
}
