#include "Tone.h"
#include <algorithm>
#include <cmath>
#include <numbers>
#include <vector>

static double light(const QColor &c) {
    const auto f = [](double v) { return v <= 0.03928 ? v / 12.92 : std::pow((v + 0.055) / 1.055, 2.4); };
    return 0.2126 * f(c.redF()) + 0.7152 * f(c.greenF()) + 0.0722 * f(c.blueF());
}

double Tone::contrast(const QColor &a, const QColor &b) {
    const double x = light(a), y = light(b);
    return (qMax(x, y) + 0.05) / (qMin(x, y) + 0.05);
}

namespace {
constexpr int SLICES = 24;
struct Slice { double weight = 0, saturation = 0, x = 0, y = 0; };

/** Çembere sarar; ne gelirse gelsin 0-23 arasında kalır. */
int around(int i) { return ((i % SLICES) + SLICES) % SLICES; }

double hueOf(const Slice &slice) {
    const double turn = std::atan2(slice.y, slice.x) / (2 * std::numbers::pi);
    return turn < 0 ? turn + 1 : turn;
}

QColor shade(double hue, double saturation, double lightness) {
    return QColor::fromHslF(float(std::clamp(hue, 0.0, 0.9999)), float(std::clamp(saturation, 0.0, 1.0)), float(std::clamp(lightness, 0.0, 1.0)));
}
}

Tone Tone::of(const QImage &cover) {
    if (cover.isNull()) return {};
    const QImage tiny = cover.scaled(48, 48, Qt::IgnoreAspectRatio, Qt::SmoothTransformation).convertToFormat(QImage::Format_RGB32);
    std::vector<Slice> slices(SLICES);
    double whole = 0;
    for (int y = 0; y < tiny.height(); y++) for (int x = 0; x < tiny.width(); x++) {
        const QColor pixel = tiny.pixelColor(x, y);
        const double hue = pixel.hslHueF(), saturation = pixel.hslSaturationF(), lightness = pixel.lightnessF();
        const double colour = saturation * (1 - std::abs(2 * lightness - 1));
        if (!(hue >= 0) || !(colour >= 0.08)) { whole += 0.25; continue; }
        const double weight = 0.3 + colour;
        Slice &slice = slices.at(size_t(around(int(hue * SLICES))));
        slice.weight += weight;
        slice.saturation += saturation * weight;
        slice.x += std::cos(hue * 2 * std::numbers::pi) * weight;
        slice.y += std::sin(hue * 2 * std::numbers::pi) * weight;
        whole += weight;
    }
    // Komşu dilimler birlikte sayılır; renk iki dilimin sınırına düşünce ikiye bölünmesin.
    int first = 0;
    double most = 0;
    for (int i = 0; i < SLICES; i++) {
        const double weight = slices.at(size_t(i)).weight + (slices.at(size_t(around(i + 1))).weight + slices.at(size_t(around(i - 1))).weight) / 2;
        if (weight > most) { most = weight; first = i; }
    }
    if (slices.at(size_t(first)).weight <= 0) for (int i = 0; i < SLICES; i++) if (slices.at(size_t(i)).weight > slices.at(size_t(first)).weight) first = i;
    const Slice ground = slices.at(size_t(first));
    if (whole <= 0 || ground.weight <= 0 || most < whole * 0.06) return {};
    // Vurgu, zeminden uzaktaki en canlı renktir.
    Slice bright = ground;
    double best = 0;
    for (int i = 0; i < SLICES; i++) {
        const Slice &slice = slices.at(size_t(i));
        if (std::min(around(i - first), around(first - i)) >= 3 && slice.weight > whole * 0.04 && slice.saturation > best) { best = slice.saturation; bright = slice; }
    }
    Tone out;
    const double hue = hueOf(ground), saturation = std::clamp(ground.saturation / ground.weight * 0.75, 0.25, 0.6);
    out.ground = shade(hue, saturation, 0.105);
    out.spine = shade(hue, saturation * 0.92, 0.145);
    for (int step = 0; step < 10; step++) {
        out.accent = shade(hueOf(bright), std::max(0.6, bright.saturation / bright.weight), 0.66 + step * 0.03);
        if (contrast(out.accent, out.spine) >= 6 && contrast(out.accent, QColor(0x14, 0x14, 0x17)) >= 6) break;
    }
    return out;
}
