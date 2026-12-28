#pragma once
#include <QList>
#include <QString>
#include <atomic>

/** Şarkının boydan boya dalgası: 480 değer, 0-1. Dosyadan bir kez hesaplanır ve saklanır; uydurma dalga yoktur. */
class Peaks {
public:
    static constexpr int COUNT = 480;
    explicit Peaks(QString dir) : dir(std::move(dir)) {}
    /** Okunamıyorsa boş. [stop] doğru olursa yarıda bırakır. */
    QList<float> of(qint64 songId, const QString &path, const std::atomic_bool &stop) const;

private:
    QString dir;
};
