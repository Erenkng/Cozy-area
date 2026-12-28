#pragma once
#include <QList>
#include <QString>

struct LyricWord { qint64 ms = 0; QString text; };
struct LyricLine {
    /** Zamansız sözde -1. */
    qint64 ms = -1;
    QString text;
    /** Dosyada aynı zamanla ikinci satır olarak duran çeviri. */
    QString translation;
    /** Kelime zamanı dosyada varsa; uydurulmaz. */
    QList<LyricWord> words;
};

struct Lyrics {
    QList<LyricLine> lines;
    bool synced = false;
    /** O anda söylenen satır; başlamadıysa -1. */
    int at(qint64 ms) const;
    /** LRC (kelime zamanlı da) ya da düz yazı. */
    static Lyrics parse(const QString &text);
};
