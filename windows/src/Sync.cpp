#include "Sync.h"
#include "Text.h"
#include <algorithm>

namespace Sync {
static QSet<qint64> setOf(const QList<qint64> &list) { return {list.begin(), list.end()}; }
static QList<qint64> only(const QList<qint64> &list, const QSet<qint64> &in) { QList<qint64> out; for (const qint64 x : list) if (in.contains(x)) out += x; return out; }
static QList<qint64> phoneSongs(const QList<qint64> &list) { QList<qint64> out; for (const qint64 x : list) if (x < 0) out += x; return out; }

QList<qint64> songs(const QList<qint64> &base, const QList<qint64> &pc, const QList<qint64> &phone) {
    const QSet<qint64> b = setOf(base), c = setOf(pc);
    QSet<qint64> p = setOf(phone);
    // Telefonda bulunamayan şarkı telefondan çıkarılmış sayılmaz.
    for (const qint64 x : base) if (x > 0) p.insert(x);
    const auto keep = [&](qint64 x) { return (c.contains(x) && p.contains(x)) || (!b.contains(x) && (c.contains(x) || p.contains(x))); };
    // Diziliş, onu değiştiren taraftan gelir; ikisi de değiştirdiyse bilgisayardan.
    const QSet<qint64> common = QSet<qint64>(b).intersect(c);
    const bool moved = only(base, common) != only(pc, common);
    const auto &lead = moved || base.isEmpty() ? pc : phone;
    const auto &rest = moved || base.isEmpty() ? phone : pc;
    QList<qint64> out;
    for (const qint64 x : lead) if (keep(x) && !out.contains(x)) out += x;
    // Ötekinin fazladan şarkıları, kendi listesindeki komşusunun ardına girer.
    for (int i = 0; i < rest.size(); i++) {
        if (!keep(rest[i]) || out.contains(rest[i])) continue;
        qsizetype at = i == 0 && !out.isEmpty() && !base.isEmpty() ? 0 : out.size();
        for (int j = i - 1; j >= 0; j--) if (const auto k = out.indexOf(rest[j]); k >= 0) { at = k + 1; break; }
        out.insert(at, rest[i]);
    }
    return out;
}

Result merge(const Side &base, const Side &pc, const Side &phone) {
    Result r;
    QHash<qint64, const List *> known, mine;
    for (const auto &list : base.lists) known.insert(list.phone, &list);
    for (const auto &list : pc.lists) if (list.phone) mine.insert(list.phone, &list);
    QSet<qint64> used;
    for (const auto &p : phone.lists) {
        const List *b = known.value(p.phone), *c = mine.value(p.phone);
        if (!c && !b) {
            // İlk tanışma: aynı adlı iki liste birdir.
            for (const auto &one : pc.lists) if (!one.phone && !used.contains(one.pc) && Text::fold(one.name) == Text::fold(p.name)) { c = &one; break; }
        }
        if (!c) {
            // Bilgisayarda silinmiş. Telefonda da dokunulmadıysa oradan da kalkar; değiştiyse geri gelir.
            if (b && b->name == p.name && phoneSongs(b->songs) == p.songs) { r.phone += Op{Op::Drop, p.phone, {}, {}, false}; continue; }
            r.both.lists += List{0, p.phone, p.name, p.songs};
            continue;
        }
        used.insert(c->pc);
        List both{c->pc, p.phone, b && c->name != b->name ? c->name : p.name, songs(b ? b->songs : QList<qint64>(), c->songs, p.songs)};
        if (both.name != p.name) r.phone += Op{Op::Name, p.phone, both.name, {}, false};
        QSet<qint64> fresh = setOf(both.songs);
        if (b) fresh.subtract(setOf(b->songs));
        const bool offer = std::any_of(fresh.begin(), fresh.end(), [](qint64 x) { return x > 0; });
        if (phoneSongs(both.songs) != p.songs || offer) r.phone += Op{Op::Songs, p.phone, {}, both.songs, false};
        r.both.lists += both;
    }
    for (const auto &c : pc.lists) {
        if (used.contains(c.pc)) continue;
        const List *b = c.phone ? known.value(c.phone) : nullptr;
        // Telefonda silinmiş ve burada dokunulmamış.
        if (b && b->name == c.name && b->songs == c.songs) { r.dropped += c.pc; continue; }
        r.phone += Op{Op::New, c.pc, c.name, c.songs, false};
        r.both.lists += List{c.pc, 0, c.name, c.songs};
    }
    QSet<qint64> hearts = pc.likes;
    hearts.unite(phone.likes).unite(base.likes);
    for (const qint64 x : std::as_const(hearts)) {
        const bool b = base.likes.contains(x), c = pc.likes.contains(x), p = x > 0 && b ? true : phone.likes.contains(x);
        const bool on = c != b ? c : p;
        if (on) r.both.likes.insert(x);
        if (on != p && (x < 0 || on)) r.phone += Op{Op::Like, x, {}, {}, on};
    }
    return r;
}
}
