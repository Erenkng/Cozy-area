#pragma once
#include <QColor>
#include <QImage>

/** Kapaktan çıkan renkler: çok koyu zemin, omurganın zemini ve vurgu. Yazı her kapakta okunur. */
struct Tone {
    QColor ground{QStringLiteral("#1B1B20")}, spine{QStringLiteral("#26262C")}, accent{QStringLiteral("#F5F5F7")};
    static Tone of(const QImage &cover);
    static double contrast(const QColor &a, const QColor &b);
};
