#include "Peaks.h"
#include "Media.h"
#include <QDateTime>
#include <QDir>
#include <QFileInfo>
#include <QSaveFile>
#include <cmath>

QList<float> Peaks::of(qint64 songId, const QString &path, const std::atomic_bool &stop) const {
    const QFileInfo info(path);
    // Dosya değişince dalga da yeniden hesaplanır.
    const QString name = QStringLiteral("%1/%2-%3-%4").arg(dir).arg(songId).arg(info.size()).arg(info.lastModified().toSecsSinceEpoch());
    if (QFile kept(name); kept.open(QIODevice::ReadOnly)) {
        const QByteArray bytes = kept.readAll();
        if (bytes.size() == COUNT) { QList<float> out; for (const char b : bytes) out += quint8(b) / 255.f; return out; }
    }
    constexpr int RATE = 11'025;
    Decoder decoder;
    if (!decoder.open(path, RATE) || decoder.durationMs() < 1'000 || decoder.durationMs() > 60 * 60'000) return {};
    const double whole = decoder.durationMs() / 1000.0 * RATE;
    QList<double> sums(COUNT, 0.0);
    QList<int> counts(COUNT, 0);
    QList<float> block(2 * 4096);
    qint64 at = 0;
    for (int n; (n = decoder.read(block.data(), 4096)) > 0; at += n) {
        if (stop) return {};
        for (int i = 0; i < n; i++) {
            const int slot = int((at + i) * COUNT / whole);
            if (slot >= COUNT) break;
            const double x = (std::abs(block[2 * i]) + std::abs(block[2 * i + 1])) / 2;
            sums[slot] += x * x;
            counts[slot]++;
        }
    }
    if (at == 0) return {};
    double top = 0.01;
    for (int i = 0; i < COUNT; i++) { sums[i] = counts[i] ? std::sqrt(sums[i] / counts[i]) : 0; top = qMax(top, sums[i]); }
    QList<float> out;
    QByteArray bytes;
    // Karekökten geçer ki kısık yerler de görünsün.
    for (const double level : sums) { const float v = float(std::sqrt(level / top)); out += v; bytes += char(quint8(v * 255)); }
    QDir().mkpath(dir);
    if (QSaveFile file(name); file.open(QIODevice::WriteOnly)) { file.write(bytes); file.commit(); }
    return out;
}
