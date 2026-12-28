#include "Models.h"
#include "Shelf.h"
#include "Text.h"
#include <QCollator>
#include <QDateTime>
#include <QFileInfo>
#include <QLocale>
#include <algorithm>

static const QLocale &turkish() { static const QLocale locale(QLocale::Turkish, QLocale::Turkey); return locale; }
static QCollator &names() {
    static QCollator order = [] { QCollator c(turkish()); c.setNumericMode(true); c.setCaseSensitivity(Qt::CaseInsensitive); return c; }();
    return order;
}

QVariant SongModel::data(const QModelIndex &index, int role) const {
    if (!all || index.row() < 0 || index.row() >= rows.size()) return {};
    const auto it = all->constFind(rows[index.row()]);
    if (it == all->cend()) return {};
    const Song &s = *it;
    switch (role) {
    case IdRole: return s.id;
    case TitleRole: return s.title;
    case ArtistRole: return s.artist;
    case AlbumRole: return s.album;
    case CoverRole: return s.cover;
    case TimeRole: return Text::clock(s.durationMs);
    case AddedRole: return s.away ? QString() : turkish().toString(QDateTime::fromMSecsSinceEpoch(s.added).date(), QStringLiteral("d MMM yyyy"));
    case PlaysRole: return s.plays;
    case LikedRole: return s.liked;
    case MissingRole: return s.missing;
    case AwayRole: return s.away;
    case SelectedRole: return marks.contains(s.id);
    }
    return {};
}

QHash<int, QByteArray> SongModel::roleNames() const {
    return {{IdRole, "songId"}, {TitleRole, "title"}, {ArtistRole, "artist"}, {AlbumRole, "album"}, {CoverRole, "cover"}, {TimeRole, "time"}, {AddedRole, "added"}, {PlaysRole, "plays"}, {LikedRole, "liked"}, {MissingRole, "missing"}, {AwayRole, "away"}, {SelectedRole, "picked"}};
}

void SongModel::show(const QString &kind, const QString &key, const QString &search) {
    const QString folded = Text::fold(search);
    if (this->kind == kind && this->key == key && this->search == folded) return;
    if (this->kind != kind || this->key != key) {
        // Albüm kendi sırasıyla, ötekiler en yeniden.
        key_ = kind == QLatin1String("album") ? QStringLiteral("track") : kind == QLatin1String("folder") ? QStringLiteral("title") : kind == QLatin1String("list") ? QStringLiteral("own") : QStringLiteral("added");
        down = key_ == QLatin1String("added");
        marks.clear();
    }
    this->kind = kind; this->key = key; this->search = folded;
    rebuild(true);
}

void SongModel::refresh() { rebuild(true); }

void SongModel::rebuild(bool keepPicks) {
    beginResetModel();
    rows.clear();
    QList<const Song *> found;
    if (all && kind == QLatin1String("list")) {
        if (order) for (const qint64 id : order(key.toLongLong())) if (const auto it = all->constFind(id); it != all->cend() && (search.isEmpty() || Text::matches(it->folded, search))) found += &*it;
    } else if (all) for (const Song &s : *all) {
        // Dosyası bilgisayarda olmayan şarkı yalnız listelerde ve beğenilenlerde görünür.
        if (s.away && kind != QLatin1String("liked")) continue;
        if (kind == QLatin1String("liked") && !s.liked) continue;
        if (kind == QLatin1String("album") && GroupModel::albumKey(s) != key) continue;
        if (kind == QLatin1String("artist") && s.artist != key) continue;
        if (kind == QLatin1String("folder") && s.folder != key) continue;
        if (!search.isEmpty() && !Text::matches(s.folded, search)) continue;
        found += &s;
    }
    const auto text = [&](const Song *s) -> const QString & { return key_ == QLatin1String("artist") ? s->artist : key_ == QLatin1String("album") ? s->album : s->title; };
    const auto number = [&](const Song *s) -> qint64 { return key_ == QLatin1String("added") ? s->added : key_ == QLatin1String("plays") ? s->plays : key_ == QLatin1String("time") ? s->durationMs : s->disc * 1000 + s->track; };
    const bool words = key_ == QLatin1String("title") || key_ == QLatin1String("artist") || key_ == QLatin1String("album");
    if (key_ == QLatin1String("own")) {
        if (down) std::reverse(found.begin(), found.end());
    } else if (words) {
        QHash<const Song *, QCollatorSortKey> keys;
        for (const Song *s : found) keys.insert(s, names().sortKey(text(s)));
        std::sort(found.begin(), found.end(), [&](const Song *a, const Song *b) { const int c = keys.constFind(a)->compare(*keys.constFind(b)); return c ? (down ? c > 0 : c < 0) : a->id < b->id; });
    } else std::sort(found.begin(), found.end(), [&](const Song *a, const Song *b) { const qint64 x = number(a), y = number(b); if (x != y) return down ? x > y : x < y; return names().compare(a->path, b->path) < 0; });
    for (const Song *s : found) rows += s->id;
    if (keepPicks) marks.intersect(QSet<qint64>(rows.begin(), rows.end())); else marks.clear();
    endResetModel();
    emit changed();
    emit selectionChanged();
}

void SongModel::touch(qint64 id) {
    const int row = int(rows.indexOf(id));
    if (kind == QLatin1String("liked")) { rebuild(true); return; }
    if (row >= 0) emit dataChanged(index(row), index(row));
}

QList<qint64> SongModel::chosen() const { QList<qint64> out; for (const qint64 id : rows) if (marks.contains(id)) out += id; return out; }

QString SongModel::length() const {
    qint64 ms = 0;
    if (all) for (const qint64 id : rows) if (const auto it = all->constFind(id); it != all->cend()) ms += it->durationMs;
    const qint64 minutes = ms / 60'000;
    return minutes < 60 ? QStringLiteral("%1 dk").arg(minutes) : minutes < 600 ? QStringLiteral("%1 sa %2 dk").arg(minutes / 60).arg(minutes % 60) : QStringLiteral("%1 saat").arg(minutes / 60);
}

void SongModel::sortBy(const QString &key) {
    if (key == QLatin1String("own") && kind != QLatin1String("list")) return;
    if (key_ == key) down = !down;
    else { key_ = key; down = key == QLatin1String("added") || key == QLatin1String("plays"); }
    rebuild(true);
}

void SongModel::paint() { if (!rows.isEmpty()) emit dataChanged(index(0), index(int(rows.size()) - 1), {SelectedRole}); emit selectionChanged(); }

void SongModel::pick(int row, bool ctrl, bool shift) {
    if (row < 0 || row >= rows.size()) return;
    if (!ctrl) marks.clear();
    if (shift) for (int i = qMin(anchor, row); i <= qMin(qMax(anchor, row), int(rows.size()) - 1); i++) marks.insert(rows[i]);
    else {
        if (marks.contains(rows[row])) marks.remove(rows[row]); else marks.insert(rows[row]);
        anchor = row;
    }
    paint();
}
void SongModel::pickAll() { marks = QSet<qint64>(rows.begin(), rows.end()); paint(); }
void SongModel::clearPicks() { if (marks.isEmpty()) return; marks.clear(); paint(); }

QVariant GroupModel::data(const QModelIndex &index, int role) const {
    if (index.row() < 0 || index.row() >= groups.size()) return {};
    const Group &g = groups[index.row()];
    switch (role - Qt::UserRole) { case 0: return g.key; case 1: return g.title; case 2: return g.detail; case 3: return g.cover; case 4: return g.songs; }
    return {};
}

void GroupModel::build(const QHash<qint64, Song> &songs, const QString &kind, const QString &search) {
    const QString folded = Text::fold(search);
    struct More { Group g; QSet<QString> artists; int year = 0; qint64 coverTrack = -1; };
    QHash<QString, More> found;
    for (const Song &s : songs) {
        if (s.away) continue;
        const QString key = kind == QLatin1String("album") ? (s.album.isEmpty() ? QString() : albumKey(s)) : kind == QLatin1String("artist") ? s.artist : s.folder;
        if (key.isEmpty() || (!folded.isEmpty() && !Text::matches(kind == QLatin1String("folder") ? Text::fold(s.folder) : s.folded, folded))) continue;
        More &m = found[key];
        m.g.key = key;
        m.g.title = kind == QLatin1String("album") ? s.album : kind == QLatin1String("artist") ? s.artist : QFileInfo(s.folder).fileName();
        m.g.songs++;
        if (!s.artist.isEmpty()) m.artists.insert(s.artist);
        m.year = qMax(m.year, s.year);
        const qint64 track = s.disc * 1000 + s.track;
        if (!s.cover.isEmpty() && (m.coverTrack < 0 || track < m.coverTrack)) { m.coverTrack = track; m.g.cover = s.cover; }
    }
    beginResetModel();
    groups.clear();
    for (More &m : found) {
        if (kind == QLatin1String("album")) m.g.detail = (m.artists.size() == 1 ? *m.artists.cbegin() : m.artists.isEmpty() ? QString() : QStringLiteral("Çeşitli sanatçılar")) + (m.year ? QStringLiteral(" · %1").arg(m.year) : QString());
        else m.g.detail = QStringLiteral("%1 şarkı").arg(m.g.songs);
        groups += m.g;
    }
    std::sort(groups.begin(), groups.end(), [](const Group &a, const Group &b) { const int c = names().compare(a.title, b.title); return c ? c < 0 : a.key < b.key; });
    endResetModel();
    emit changed();
}

void GroupModel::buildLists(const QList<SongList> &lists, const QHash<qint64, Song> &songs, const QString &search) {
    const QString folded = Text::fold(search);
    beginResetModel();
    groups.clear();
    for (const auto &one : lists) {
        if (!folded.isEmpty() && !Text::matches(Text::fold(one.name), folded)) continue;
        Group g{QString::number(one.id), one.name, {}, {}, 0};
        for (const qint64 id : one.songs) if (const auto it = songs.constFind(id); it != songs.cend()) { g.songs++; if (g.cover.isEmpty()) g.cover = it->cover; }
        g.detail = g.songs ? QStringLiteral("%1 şarkı").arg(g.songs) : QStringLiteral("Boş");
        groups += g;
    }
    std::sort(groups.begin(), groups.end(), [](const Group &a, const Group &b) { const int c = names().compare(a.title, b.title); return c ? c < 0 : a.key.toLongLong() < b.key.toLongLong(); });
    endResetModel();
    emit changed();
}

QVariant QueueModel::data(const QModelIndex &index, int role) const {
    if (!all || index.row() < 0 || index.row() >= rows.size()) return {};
    const Row &r = rows[index.row()];
    const auto it = all->constFind(r.song);
    if (it == all->cend()) return {};
    switch (role - Qt::UserRole) { case 0: return r.item; case 1: return it->title; case 2: return it->artist; case 3: return it->cover; case 4: return r.at; case 5: return r.added; case 6: return Text::clock(it->durationMs); }
    return {};
}

void QueueModel::set(const QList<Row> &fresh, const QHash<qint64, Song> *all) {
    this->all = all;
    const auto same = [](const Row &a, const Row &b) { return a.item == b.item; };
    // Baştan ve sondan aynı kalanlar ayrılır; ortada yalnız çıkan, giren ya da yer değiştiren varsa liste kayarak uyar.
    int head = 0, tail = 0;
    const int a = int(rows.size()), b = int(fresh.size());
    while (head < a && head < b && same(rows[head], fresh[head])) head++;
    while (tail < a - head && tail < b - head && same(rows[a - 1 - tail], fresh[b - 1 - tail])) tail++;
    const int gone = a - head - tail, come = b - head - tail;
    if (!gone && !come) rows = fresh;
    else if (!come) { beginRemoveRows({}, head, head + gone - 1); rows = fresh; endRemoveRows(); }
    else if (!gone) { beginInsertRows({}, head, head + come - 1); rows = fresh; endInsertRows(); }
    else if (gone == come && same(rows[head], fresh[head + come - 1])) { beginMoveRows({}, head, head, {}, head + gone); rows = fresh; endMoveRows(); }
    else if (gone == come && same(rows[head + gone - 1], fresh[head])) { beginMoveRows({}, head + gone - 1, head + gone - 1, {}, head); rows = fresh; endMoveRows(); }
    else { beginResetModel(); rows = fresh; endResetModel(); }
    if (!rows.isEmpty()) emit dataChanged(index(0), index(int(rows.size()) - 1));
    emit changed();
}
