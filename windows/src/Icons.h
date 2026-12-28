#pragma once
#include <QHash>
#include <QQuickImageProvider>

/** "image://simge/ad/RRGGBBAA": tek çizgi biçimli simgeler, istenen boyda ve renkte. */
class Icons : public QQuickImageProvider {
public:
    Icons();
    QImage requestImage(const QString &id, QSize *size, const QSize &requested) override;
private:
    QHash<QString, QByteArray> shapes;
};
