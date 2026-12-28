#include "App.h"
#include "Check.h"
#include "Icons.h"
#include <QDir>
#include <QFontDatabase>
#include <QGuiApplication>
#include <QIcon>
#include <QLocalServer>
#include <QLocalSocket>
#include <QLockFile>
#include <QPainter>
#include <QQmlApplicationEngine>
#include <QQmlContext>
#include <QQuickStyle>
#include <QQuickWindow>
#include <QStandardPaths>
#include <QTimer>

/** Logo: gece zeminde, oluğu yalnız sağ yarıda krem plak; telefondaki simge. */
static QIcon logo() {
    QIcon icon;
    for (const int side : {16, 20, 24, 32, 48, 64, 128, 256}) {
        QPixmap map(side, side);
        map.fill(Qt::transparent);
        QPainter p(&map);
        p.setRenderHint(QPainter::Antialiasing);
        p.scale(side / 256.0, side / 256.0);
        p.setPen(Qt::NoPen);
        p.setBrush(QColor(0x1D, 0x1D, 0x1F));
        p.drawRoundedRect(QRectF(0, 0, 256, 256), 60, 60);
        p.setBrush(QColor(0xF6, 0xF1, 0xE7));
        p.drawEllipse(QPointF(128, 128), 90, 90);
        p.setBrush(Qt::NoBrush);
        p.setPen(QPen(QColor(0x1D, 0x1D, 0x1F), 5));
        for (const int r : {72, 56, 40}) p.drawArc(QRectF(128 - r, 128 - r, 2 * r, 2 * r), -90 * 16, 180 * 16);
        p.setPen(Qt::NoPen);
        p.setBrush(QColor(0x1D, 0x1D, 0x1F));
        p.drawEllipse(QPointF(128, 128), 12, 12);
        icon.addPixmap(map);
    }
    return icon;
}

int main(int argc, char **argv) {
    const QStringList raw(argv + 1, argv + argc);
    const bool check = raw.value(0) == QLatin1String("--kontrol");
    QGuiApplication::setApplicationName(QStringLiteral("Muzik"));
    QGuiApplication::setApplicationVersion(QStringLiteral(MUZIK_VERSION));
    QGuiApplication app(argc, argv);
    QGuiApplication::setApplicationDisplayName(QStringLiteral("Müzik"));
    QLocale::setDefault(QLocale(QLocale::Turkish, QLocale::Turkey));
    const QString checkDir = check ? QDir(app.arguments().value(2)).absolutePath() : QString();
    // Kurulumun klasöründe veri durmaz; güncelleme onu siler.
    const QString data = check ? checkDir + QStringLiteral("/veri") : QStandardPaths::writableLocation(QStandardPaths::GenericDataLocation) + QStringLiteral("/MuzikWindows");
    QDir().mkpath(data);
    QLockFile once(data + QStringLiteral("/acik.kilit"));
    // İki kez açılırsa ilki öne gelir; aynı kitaplığı iki uygulama yazmaz.
    const QString door = QStringLiteral("muzik-kapi");
    if (!once.tryLock(200)) {
        QLocalSocket bell;
        bell.connectToServer(door);
        bell.waitForConnected(500);
        return 0;
    }
    for (const char *face : {"regular", "semibold", "bold", "extrabold"}) QFontDatabase::addApplicationFont(QStringLiteral(":/qt/qml/Muzik/yazi/outfit_%1.ttf").arg(QLatin1String(face)));
    QFont font(QStringLiteral("Outfit"));
    font.setPixelSize(14);
    font.setFeature("tnum", 1);
    QGuiApplication::setFont(font);
    QGuiApplication::setWindowIcon(logo());
    QQuickStyle::setStyle(QStringLiteral("Basic"));
    QQuickWindow::setTextRenderType(QQuickWindow::QtTextRendering);

    // Denemenin telefonu gerçek telefonla karışmasın.
    if (check) qputenv("MUZIK_KAPI", "47931");
    App music(data, check && qEnvironmentVariableIsSet("MUZIK_SESSIZ"));
    if (check) QFile::remove(data + QStringLiteral("/muzik.db"));
    if (!music.start()) return 2;
    if (check) { for (const auto &folder : music.folders()) music.removeFolder(folder); music.addFolder(QUrl::fromLocalFile(checkDir + QStringLiteral("/muzik"))); }
    QQmlApplicationEngine engine;
    engine.addImageProvider(QStringLiteral("simge"), new Icons);
    if (auto *theme = engine.singletonInstance<QObject *>("Muzik", "Theme")) theme->setProperty("app", QVariant::fromValue(&music));
    engine.setInitialProperties({{QStringLiteral("app"), QVariant::fromValue(&music)}});
    engine.loadFromModule("Muzik", "Main");
    if (engine.rootObjects().isEmpty()) return 3;
    auto *window = qobject_cast<QQuickWindow *>(engine.rootObjects().first());
    QLocalServer server;
    QLocalServer::removeServer(door);
    if (!check) server.listen(door);
    QObject::connect(&server, &QLocalServer::newConnection, window, [&server, window] { delete server.nextPendingConnection(); if (window->visibility() == QWindow::Minimized) window->showNormal(); window->raise(); window->requestActivate(); });
    if (check) QTimer::singleShot(500, window, [&] { Check::run(&music, window, checkDir); });
    return app.exec();
}
