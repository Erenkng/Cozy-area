#include "Shelf.h"
#include "Text.h"
#include <QDateTime>
#include <QJsonArray>
#include <QJsonDocument>
#include <QSqlQuery>
#include <QVariant>
#include <algorithm>

static QString numbers(const QList<qint64> &list) { QStringList out; for (const qint64 x : list) out += QString::number(x); return out.join(u','); }
static QList<qint64> numbers(const QString &text) { QList<qint64> out; for (const auto &x : text.split(u',', Qt::SkipEmptyParts)) out += x.toLongLong(); return out; }
static QJsonArray array(const QList<qint64> &list) { QJsonArray out; for (const qint64 x : list) out += x; return out; }

void Shelf::load() {
    all.clear(); phone.clear();
    QSqlQuery q(library.handle());
    q.exec(QStringLiteral("SELECT id, phone, name, songs FROM lists ORDER BY id"));
    while (q.next()) all += SongList{q.value(0).toLongLong(), q.value(1).toLongLong(), q.value(2).toString(), numbers(q.value(3).toString())};
    q.exec(QStringLiteral("SELECT id, title, artist, album, duration_ms, liked FROM phone_songs"));
    while (q.next()) { PhoneSong s{q.value(0).toLongLong(), q.value(1).toString(), q.value(2).toString(), q.value(3).toString(), q.value(4).toLongLong(), q.value(5).toBool()}; phone.insert(s.id, s); }
}

const SongList *Shelf::list(qint64 id) const { for (const auto &one : all) if (one.id == id) return &one; return nullptr; }

void Shelf::keep(const SongList &list) {
    QSqlQuery q(library.handle());
    q.prepare(QStringLiteral("UPDATE lists SET phone=?, name=?, songs=? WHERE id=?"));
    q.addBindValue(list.phone); q.addBindValue(list.name); q.addBindValue(numbers(list.songs)); q.addBindValue(list.id);
    q.exec();
}

QList<qint64> Shelf::match(const QHash<qint64, Song> &songs) {
    toPc.clear(); toPhone.clear();
    if (phone.isEmpty()) return {};
    QHash<QString, QList<const Song *>> byTitle;
    for (const auto &s : songs) if (s.id > 0) byTitle[Text::fold(s.title)] += &s;
    QList<qint64> ids = phone.keys();
    std::sort(ids.begin(), ids.end());
    // Önce sanatçısı da tutanlar, sonra tek aday olanlar; bir dosya bir şarkıya düşer.
    for (const bool exact : {true, false}) for (const qint64 id : ids) {
        if (toPc.contains(id)) continue;
        const PhoneSong &p = phone[id];
        QList<const Song *> near;
        for (const Song *s : byTitle.value(Text::fold(p.title))) if (!toPhone.contains(s->id) && qAbs(s->durationMs - p.durationMs) < 3'000) near += s;
        const Song *found = nullptr;
        if (exact) {
            const QString artist = Text::fold(p.artist);
            // Aynı kaydın iki dosyası varsa duranı, sonra eskisi.
            for (const Song *s : near) if (Text::fold(s->artist) == artist && (!found || (found->missing && !s->missing) || (found->missing == s->missing && s->id < found->id))) found = s;
        } else if (near.size() == 1 && (near[0]->artist.isEmpty() || p.artist.isEmpty())) found = near[0];
        if (found) { toPc.insert(id, found->id); toPhone.insert(found->id, id); }
    }
    // Artık bilgisayarda olan şarkı listede dosyasıyla durur.
    for (auto &one : all) {
        QList<qint64> fresh;
        for (const qint64 x : one.songs) if (const qint64 to = home(x); !fresh.contains(to)) fresh += to;
        if (fresh != one.songs) { one.songs = fresh; keep(one); }
    }
    QList<qint64> hearts;
    for (auto it = toPc.cbegin(); it != toPc.cend(); ++it) if (phone[it.key()].liked) { hearts += it.value(); like(-it.key(), false); }
    return hearts;
}

QList<Song> Shelf::away() const {
    QSet<qint64> wanted;
    for (const auto &one : all) for (const qint64 x : one.songs) if (x < 0) wanted.insert(-x);
    for (const auto &p : phone) if (p.liked && !toPc.contains(p.id)) wanted.insert(p.id);
    QList<Song> out;
    for (const qint64 id : wanted) if (const auto it = phone.constFind(id); it != phone.cend()) {
        Song s;
        s.id = -id; s.title = it->title; s.artist = it->artist; s.album = it->album; s.durationMs = it->durationMs; s.liked = it->liked;
        s.missing = s.away = true;
        s.folded = Text::fold(s.title + u' ' + s.artist + u' ' + s.album);
        out += s;
    }
    return out;
}

qint64 Shelf::create(const QString &name, const QList<qint64> &songs) {
    QSqlQuery q(library.handle());
    q.prepare(QStringLiteral("INSERT INTO lists(phone, name, songs, created) VALUES(0, ?, ?, ?)"));
    q.addBindValue(name); q.addBindValue(numbers(songs)); q.addBindValue(QDateTime::currentMSecsSinceEpoch());
    if (!q.exec()) return 0;
    all += SongList{q.lastInsertId().toLongLong(), 0, name, songs};
    return all.last().id;
}
void Shelf::rename(qint64 id, const QString &name) { for (auto &one : all) if (one.id == id && !name.trimmed().isEmpty()) { one.name = name.trimmed().left(200); keep(one); } }
void Shelf::drop(qint64 id) {
    QSqlQuery q(library.handle());
    q.prepare(QStringLiteral("DELETE FROM lists WHERE id=?"));
    q.addBindValue(id);
    q.exec();
    all.removeIf([&](const SongList &one) { return one.id == id; });
}
int Shelf::add(qint64 id, const QList<qint64> &songs) {
    int n = 0;
    for (auto &one : all) if (one.id == id) { for (const qint64 x : songs) if (!one.songs.contains(x)) { one.songs += x; n++; } if (n) keep(one); }
    return n;
}
void Shelf::take(qint64 id, const QList<qint64> &songs) { for (auto &one : all) if (one.id == id) { one.songs.removeIf([&](qint64 x) { return songs.contains(x); }); keep(one); } }
void Shelf::move(qint64 id, qint64 song, int by) {
    for (auto &one : all) if (one.id == id) {
        const qsizetype from = one.songs.indexOf(song), to = qBound<qsizetype>(0, from + by, one.songs.size() - 1);
        if (from >= 0 && from != to) { one.songs.move(from, to); keep(one); }
    }
}
void Shelf::like(qint64 awaySong, bool on) {
    if (!phone.contains(-awaySong)) return;
    phone[-awaySong].liked = on;
    QSqlQuery q(library.handle());
    q.prepare(QStringLiteral("UPDATE phone_songs SET liked=? WHERE id=?"));
    q.addBindValue(int(on)); q.addBindValue(-awaySong);
    q.exec();
}

Sync::Side Shelf::base() const {
    const auto o = QJsonDocument::fromJson(library.setting(QStringLiteral("link_base")).toUtf8()).object();
    Sync::Side out;
    // O zaman yalnız bilgisayarda olan şarkı artık telefonda da varsa yeni sayılır; telefondan çıkarılmış sanılmaz.
    const auto still = [&](qint64 x) { return x < 0 || key(x) == x; };
    for (const auto &v : o["lists"].toArray()) {
        const auto one = v.toObject();
        Sync::List l{one["pc"].toInteger(), one["phone"].toInteger(), one["name"].toString(), {}};
        for (const auto &x : one["songs"].toArray()) if (still(x.toInteger())) l.songs += x.toInteger();
        out.lists += l;
    }
    for (const auto &x : o["likes"].toArray()) if (still(x.toInteger())) out.likes.insert(x.toInteger());
    return out;
}

void Shelf::keepBase(const Sync::Side &both) {
    QJsonArray lists;
    for (const auto &l : both.lists) lists += QJsonObject{{"pc", l.pc}, {"phone", l.phone}, {"name", l.name}, {"songs", array(l.songs)}};
    library.set(QStringLiteral("link_base"), QString::fromUtf8(QJsonDocument(QJsonObject{{"lists", lists}, {"likes", array(both.likes.values())}}).toJson(QJsonDocument::Compact)));
}

Shelf::Met Shelf::meet(const QJsonObject &state, const QSet<qint64> &likedHere) {
    Met met;
    QSet<qint64> liked = likedHere;
    QSqlDatabase db = library.handle();
    db.transaction();
    if (state.contains(QLatin1String("songs"))) {
        QHash<qint64, PhoneSong> fresh;
        QSqlQuery q(db);
        q.exec(QStringLiteral("DELETE FROM phone_songs"));
        q.prepare(QStringLiteral("INSERT OR REPLACE INTO phone_songs(id, title, artist, album, duration_ms, liked) VALUES(?,?,?,?,?,?)"));
        for (const auto &v : state["songs"].toArray()) {
            const auto a = v.toArray();
            PhoneSong s{a[0].toInteger(), a[1].toString().left(400), a[2].toString().left(400), a[3].toString().left(400), a[4].toInteger(), false};
            if (s.id <= 0 || s.title.isEmpty()) continue;
            s.liked = phone.value(s.id).liked;
            for (const QVariant &x : {QVariant(s.id), QVariant(s.title), QVariant(s.artist), QVariant(s.album), QVariant(s.durationMs), QVariant(int(s.liked))}) q.addBindValue(x);
            q.exec();
            fresh.insert(s.id, s);
        }
        phone = fresh;
        QHash<qint64, Song> songs;
        for (const Song &s : library.songs()) songs.insert(s.id, s);
        for (const qint64 id : match(songs)) if (!liked.contains(id)) { liked.insert(id); met.likes.insert(id, true); }
        met.changed = true;
    }
    Sync::Side pc, theirs;
    const auto keys = [&](const QList<qint64> &list) { QList<qint64> out; for (const qint64 x : list) out += key(x); return out; };
    for (const auto &one : all) pc.lists += Sync::List{one.id, one.phone, one.name, keys(one.songs)};
    for (const qint64 x : liked) if (x > 0) pc.likes.insert(key(x));
    for (const auto &p : std::as_const(phone)) if (p.liked && !toPc.contains(p.id)) pc.likes.insert(-p.id);
    for (const auto &v : state["lists"].toArray()) {
        const auto o = v.toObject();
        Sync::List l{0, o["id"].toInteger(), o["name"].toString().left(200), {}};
        for (const auto &x : o["songs"].toArray()) if (phone.contains(x.toInteger())) l.songs += -x.toInteger();
        if (l.phone > 0) theirs.lists += l;
    }
    for (const auto &x : state["likes"].toArray()) if (phone.contains(x.toInteger())) theirs.likes.insert(-x.toInteger());

    Sync::Result r = Sync::merge(base(), pc, theirs);
    for (const qint64 id : r.dropped) { drop(id); met.changed = true; }
    for (auto &l : r.both.lists) {
        QList<qint64> songs;
        for (const qint64 x : l.songs) if (const qint64 to = home(x); !songs.contains(to)) songs += to;
        if (!l.pc) { l.pc = create(l.name, songs); met.changed = true; }
        for (auto &one : all) if (one.id == l.pc && (one.name != l.name || one.phone != l.phone || one.songs != songs)) { met.changed |= one.name != l.name || one.songs != songs; one.name = l.name; one.phone = l.phone; one.songs = songs; keep(one); }
    }
    QSet<qint64> hearts = pc.likes;
    hearts.unite(r.both.likes);
    for (const qint64 x : std::as_const(hearts)) if (const bool on = r.both.likes.contains(x); on != pc.likes.contains(x)) {
        met.changed = true;
        if (const qint64 to = home(x); to > 0) met.likes.insert(to, on); else like(to, on);
    }
    if (r.phone.isEmpty()) { keepBase(r.both); waitingRev.clear(); met.done = true; }
    else {
        QJsonArray ops;
        const auto theirs2 = [](const QList<qint64> &list) { QJsonArray out; for (const qint64 x : list) out += -x; return out; };
        for (const auto &op : r.phone) switch (op.kind) {
        case Sync::Op::New: ops += QJsonObject{{"k", "new"}, {"ref", op.id}, {"name", op.name}, {"songs", theirs2(op.songs)}}; break;
        case Sync::Op::Name: ops += QJsonObject{{"k", "name"}, {"id", op.id}, {"name", op.name}}; break;
        case Sync::Op::Songs: ops += QJsonObject{{"k", "songs"}, {"id", op.id}, {"songs", theirs2(op.songs)}}; break;
        case Sync::Op::Drop: ops += QJsonObject{{"k", "drop"}, {"id", op.id}}; break;
        case Sync::Op::Like: ops += QJsonObject{{"k", "like"}, {"id", -op.id}, {"on", op.on}}; break;
        }
        waiting = r.both;
        waitingRev = state["rev"].toString();
        met.answer = {{"t", "do"}, {"rev", waitingRev}, {"ops", ops}};
    }
    db.commit();
    return met;
}

bool Shelf::did(const QJsonObject &message) {
    // Bu arada telefonun yeni hali geldiyse eski cevap geçersizdir.
    if (waitingRev.isEmpty() || message["rev"].toString() != waitingRev || !message["ok"].toBool()) return false;
    waitingRev.clear();
    for (const auto &v : message["made"].toArray()) {
        const QJsonArray pair = v.toArray();
        const qint64 pc = pair.at(0).toInteger(), id = pair.at(1).toInteger();
        if (pc <= 0 || id <= 0) continue;
        for (auto &l : waiting.lists) if (l.pc == pc) l.phone = id;
        for (auto &one : all) if (one.id == pc) { one.phone = id; keep(one); }
    }
    keepBase(waiting);
    return true;
}

void Shelf::part() {
    waitingRev.clear();
    library.set(QStringLiteral("link_base"), {});
    for (auto &one : all) if (one.phone) { one.phone = 0; keep(one); }
}
