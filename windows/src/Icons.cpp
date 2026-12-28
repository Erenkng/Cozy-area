#include "Icons.h"
#include <QFile>
#include <QPainter>
#include <QSvgRenderer>

Icons::Icons() : QQuickImageProvider(Image) {
    QFile file(QStringLiteral(":/qt/qml/Muzik/simgeler.txt"));
    if (!file.open(QIODevice::ReadOnly)) return;
    for (const QByteArray &row : file.readAll().split('\n')) if (const int tab = int(row.indexOf('\t')); tab > 0) shapes.insert(QString::fromLatin1(row.left(tab)), row.mid(tab + 1));
}

QImage Icons::requestImage(const QString &id, QSize *size, const QSize &requested) {
    const QString name = id.section(u'/', 0, 0), colour = id.section(u'/', 1, 1);
    const int side = requested.width() > 0 ? requested.width() : 48;
    QByteArray svg = "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 24 24\" fill=\"none\" stroke=\"#000\" stroke-width=\"1.6\" stroke-linecap=\"round\" stroke-linejoin=\"round\">" + shapes.value(name) + "</svg>";
    svg.replace("currentColor", "#000");
    QImage image(side, side, QImage::Format_ARGB32_Premultiplied);
    image.fill(Qt::transparent);
    QPainter p(&image);
    QSvgRenderer(svg).render(&p, QRectF(0, 0, side, side));
    p.setCompositionMode(QPainter::CompositionMode_SourceIn);
    p.fillRect(image.rect(), QColor(colour.mid(2, 2).toInt(nullptr, 16), colour.mid(4, 2).toInt(nullptr, 16), colour.mid(6, 2).toInt(nullptr, 16), colour.left(2).toInt(nullptr, 16)));
    if (size) *size = image.size();
    return image;
}
