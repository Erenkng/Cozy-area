#include "Wave.h"
#include <QPainter>
#include <algorithm>

Wave::Wave(QQuickItem *parent) : QQuickPaintedItem(parent) {
    setAntialiasing(true);
    connect(this, &Wave::changed, this, [this] { update(); });
}

void Wave::setPosition(double ms) {
    if (qFuzzyCompare(1 + position, 1 + ms)) return;
    position = ms;
    emit moved();
    // Yarım çubuk ilerlemeden yeniden çizilmez.
    const int step = duration > 0 ? int(position / duration * height() / 2.5) : 0;
    if (step != drawn) { drawn = step; update(); }
}

void Wave::paint(QPainter *p) {
    const double w = width(), h = height();
    const int n = int(h / 5);
    if (n < 2) return;
    const double head = duration > 0 ? position / duration * h : 0, seconds = duration / 1000;
    struct Mark { double y; int minute; };
    QList<Mark> marks;
    const int gap = h < 200 || (seconds > 420 && h < 500) ? 2 : 1;
    for (int m = std::max(gap, seconds > 1500 ? 5 : gap); m * 60 < seconds - 12; m += seconds > 1500 ? 5 : gap) {
        const double y = m * 60 / seconds * h;
        if (std::abs(y - head) > 13) marks += {y, m};
    }
    p->setPen(Qt::NoPen);
    const QColor rest(245, 245, 247, 77);
    for (int i = 0; i < n; i++) {
        const double y = i * 5;
        if (std::any_of(marks.begin(), marks.end(), [&](const Mark &m) { return std::abs(y + 1.5 - m.y) < 9; })) continue;
        double level = 0.16;
        if (!peaks.isEmpty()) {
            const int from = int(i * peaks.size() / n), to = std::max(from + 1, int((i + 1) * peaks.size() / n));
            level = 0;
            for (int k = from; k < to && k < peaks.size(); k++) level = std::max<double>(level, peaks[k]);
        }
        // Açılırken her çubuk üsttekinden biraz sonra büyür.
        const double turn = std::clamp((grown * 1.6 - 0.6 * i / n), 0.0, 1.0), ease = 1 - std::pow(1 - turn, 3);
        const double width = std::max(4.0, level * (w - 32) * ease);
        p->setBrush(y + 1 < head ? accent : rest);
        p->drawRoundedRect(QRectF((w - width) / 2, y, width, 3), 1.5, 1.5);
    }
    QFont font(QStringLiteral("Outfit"));
    font.setPixelSize(11);
    p->setFont(font);
    p->setPen(QColor(245, 245, 247, 184));
    for (const Mark &m : marks) p->drawText(QRectF(0, m.y - 8, w, 16), Qt::AlignCenter, QStringLiteral("%1:00").arg(m.minute));
}
