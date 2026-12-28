#include "Lyrics.h"
#include <QRegularExpression>
#include <algorithm>

static qint64 timeOf(const QRegularExpressionMatch &m) {
    const QString part = m.captured(3).leftJustified(3, u'0').left(3);
    return m.captured(1).toLongLong() * 60'000 + m.captured(2).toLongLong() * 1000 + (m.captured(3).isEmpty() ? 0 : part.toLongLong());
}

int Lyrics::at(qint64 ms) const {
    if (!synced) return -1;
    const auto it = std::upper_bound(lines.begin(), lines.end(), ms, [](qint64 t, const LyricLine &line) { return t < line.ms; });
    return int(it - lines.begin()) - 1;
}

Lyrics Lyrics::parse(const QString &text) {
    static const QRegularExpression stamp(QStringLiteral(R"(^\s*\[(\d{1,3}):(\d{1,2})(?:[.:](\d{1,3}))?\])"));
    static const QRegularExpression word(QStringLiteral(R"(<(\d{1,3}):(\d{1,2})(?:[.:](\d{1,3}))?>)"));
    static const QRegularExpression tag(QStringLiteral(R"(^\s*\[([a-zA-Z#]+):(.*)\]\s*$)"));
    Lyrics out;
    QStringList plain;
    qint64 offset = 0;
    for (QString row : text.split(u'\n')) {
        row.remove(u'\r');
        if (const auto m = tag.match(row); m.hasMatch()) {
            if (m.captured(1).compare(QLatin1String("offset"), Qt::CaseInsensitive) == 0) offset = m.captured(2).trimmed().toLongLong();
            continue;
        }
        QList<qint64> times;
        for (auto m = stamp.match(row); m.hasMatch(); m = stamp.match(row)) { times += timeOf(m); row.remove(0, m.capturedEnd()); }
        if (times.isEmpty()) { plain += row.trimmed(); continue; }
        LyricLine line;
        auto it = word.globalMatch(row);
        if (it.hasNext()) {
            QString whole;
            while (it.hasNext()) {
                const auto m = it.next();
                const int end = it.hasNext() ? it.peekNext().capturedStart() : row.size();
                const QString piece = row.mid(m.capturedEnd(), end - m.capturedEnd());
                if (!piece.trimmed().isEmpty()) line.words += LyricWord{timeOf(m), piece.trimmed()};
                whole += piece;
            }
            line.text = whole.simplified();
        } else line.text = row.trimmed();
        // Aynı söz birkaç yerde söyleniyorsa kelime zamanları yalnız ilkine uyar.
        for (int i = 0; i < times.size(); i++) { LyricLine one = line; one.ms = times[i]; if (i) one.words.clear(); out.lines += one; }
    }
    if (out.lines.isEmpty()) {
        while (!plain.isEmpty() && plain.first().isEmpty()) plain.removeFirst();
        while (!plain.isEmpty() && plain.last().isEmpty()) plain.removeLast();
        for (const auto &row : plain) out.lines += LyricLine{-1, row, {}, {}};
        return out;
    }
    // [offset:+] sözü öne alır.
    for (auto &line : out.lines) { line.ms = qMax<qint64>(0, line.ms - offset); for (auto &w : line.words) w.ms = qMax<qint64>(0, w.ms - offset); }
    std::stable_sort(out.lines.begin(), out.lines.end(), [](const auto &a, const auto &b) { return a.ms < b.ms; });
    QList<LyricLine> joined;
    for (const auto &line : out.lines) {
        if (!joined.isEmpty() && joined.last().ms == line.ms && !joined.last().text.isEmpty() && !line.text.isEmpty() && joined.last().translation.isEmpty()) joined.last().translation = line.text;
        else joined += line;
    }
    out.lines = joined;
    out.synced = true;
    return out;
}
