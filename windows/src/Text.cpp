#include "Text.h"
#include <QRegularExpression>

namespace Text {
static QString known(const QString &text) {
    const QString t = text.trimmed();
    return t == QLatin1String("<unknown>") ? QString() : t;
}

Naming naming(const QString &title, const QString &artist, const QString &album, const QString &fileName, const QString &folderName) {
    QString raw = known(title);
    if (raw.isEmpty()) {
        const int dot = fileName.lastIndexOf(u'.');
        raw = dot > 0 ? fileName.left(dot) : fileName;
    }
    const QString who = known(artist);
    // Sanatçı etiketi varsa ada karışma: "Gece - Gündüz" şarkının adı olabilir.
    if (!who.isEmpty()) return {raw, who, known(album)};
    static const QRegularExpression number(QStringLiteral(R"(^\s*\d{1,3}\s*[-._)]\s*)"));
    static const QRegularExpression dash(QStringLiteral(R"(\s+[-–—]\s+)"));
    // "01 - Gece Treni" dosya adındaki sıra numarası sanatçı değildir.
    QString rest = raw;
    rest.remove(number);
    if (rest.isEmpty()) rest = raw;
    QString found, name = rest;
    if (const auto m = dash.match(rest); m.hasMatch() && m.capturedStart() > 0 && m.capturedEnd() < rest.size()) {
        found = rest.left(m.capturedStart()).trimmed();
        name = rest.mid(m.capturedEnd()).trimmed();
    }
    const QString record = known(album);
    return {name, found, record == folderName ? QString() : record};
}

QString fold(const QString &text) {
    QString out;
    out.reserve(text.size());
    for (const QChar c : text.normalized(QString::NormalizationForm_D)) {
        if (c.category() == QChar::Mark_NonSpacing) continue;
        if (c == QChar(0x0131) || c == u'I') out += u'i';
        else out += c.toLower();
    }
    return out;
}

bool matches(const QString &folded, const QString &query) {
    for (const auto &word : QStringView(query).split(u' ', Qt::SkipEmptyParts)) if (!folded.contains(word)) return false;
    return true;
}

QString clock(qint64 ms) {
    const qint64 s = qMax<qint64>(0, ms) / 1000;
    const auto two = [](qint64 n) { return QString::number(n).rightJustified(2, u'0'); };
    if (s >= 3600) return QString::number(s / 3600) + u':' + two(s / 60 % 60) + u':' + two(s % 60);
    return QString::number(s / 60) + u':' + two(s % 60);
}
}
