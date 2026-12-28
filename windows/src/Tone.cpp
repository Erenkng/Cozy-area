#include "Tone.h"
#include <array>
#include <cmath>

static double light(const QColor &c) {
    const auto f = [](double v) { return v <= 0.03928 ? v / 12.92 : std::pow((v + 0.055) / 1.055, 2.4); };
    return 0.2126 * f(c.redF()) + 0.7152 * f(c.greenF()) + 0.0722 * f(c.blueF());
}

double Tone::contrast(const QColor &a, const QColor &b) {
    const double x = light(a), y = light(b);
    return (qMax(x, y) + 0.05) / (qMin(x, y) + 0.05);
}

Tone Tone::of(const QImage &cover) {
    if (cover.isNull()) return {};
    const QImage small = cover.scaled(48, 48, Qt::IgnoreAspectRatio, Qt::SmoothTransformation).convertToFormat(QImage::Format_RGB32);
    struct Bin { double weight = 0, s = 0, x = 0, y = 0; };
    std::array<Bin, 24> bins;
    double grey = 0;
    for (int y = 0; y < small.height(); y++) for (int x = 0; x < small.width(); x++) {
        const QColor c = small.pixelColor(x, y);
        const double s = c.hslSaturationF(), l = c.lightnessF(), h = c.hslHueF();
        const double colour = s * (1 - std::abs(2 * l - 1));
        if (h < 0 || colour < 0.08) { grey += 0.25; continue; }
        Bin &bin = bins[int(h * 24) % 24];
        bin.weight += 0.3 + colour;
        bin.s += s * (0.3 + colour);
        bin.x += std::cos(h * 2 * M_PI) * (0.3 + colour);
        bin.y += std::sin(h * 2 * M_PI) * (0.3 + colour);
    }
    // Komşu dilimler birlikte sayılır; renk iki dilimin sınırına düşünce ikiye bölünmesin.
    const auto sum = [&](int i) { return bins[i].weight + (bins[(i + 1) % 24].weight + bins[(i + 23) % 24].weight) / 2; };
    int main = 0, second = -1;
    for (int i = 1; i < 24; i++) if (sum(i) > sum(main)) main = i;
    double all = grey;
    for (const auto &bin : bins) all += bin.weight;
    if (all <= 0 || sum(main) < all * 0.06) return {};
    for (int i = 0; i < 24; i++) {
        const int far = qMin((i - main + 24) % 24, (main - i + 24) % 24);
        if (far >= 3 && bins[i].weight > all * 0.04 && (second < 0 || bins[i].weight * bins[i].s / bins[i].weight > bins[second].s)) second = i;
    }
    const auto hue = [&](int i) { const double h = std::atan2(bins[i].y, bins[i].x) / (2 * M_PI); return h < 0 ? h + 1 : h; };
    Tone out;
    const double h = hue(main), s = qBound(0.25, bins[main].s / bins[main].weight * 0.75, 0.6);
    out.ground = QColor::fromHslF(float(h), float(s), 0.105f);
    out.spine = QColor::fromHslF(float(h), float(s * 0.92), 0.145f);
    const int from = second < 0 ? main : second;
    for (float l = 0.66f; l < 0.95f; l += 0.03f) {
        out.accent = QColor::fromHslF(float(hue(from)), float(qBound(0.6, bins[from].s / bins[from].weight, 1.0)), l);
        if (contrast(out.accent, out.spine) >= 6 && contrast(out.accent, QColor(0x14, 0x14, 0x17)) >= 6) break;
    }
    return out;
}
