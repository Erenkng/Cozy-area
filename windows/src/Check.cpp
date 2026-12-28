#include "Check.h"
#include "Pretend.h"
#include <QJsonDocument>
#include "App.h"
#include <QCoreApplication>
#include <QDir>
#include <QElapsedTimer>
#include <QEventLoop>
#include <QFile>
#include <QImage>
#include <QQuickWindow>
#include <QTimer>
#include <functional>
#ifdef Q_OS_WIN
#include <windows.h>
#endif

static void wait(int ms) { QEventLoop loop; QTimer::singleShot(ms, &loop, &QEventLoop::quit); loop.exec(); }
static bool until(const std::function<bool()> &done, int most) { QElapsedTimer t; t.start(); while (!done()) { if (t.elapsed() > most) return false; wait(30); } return true; }

void Check::run(App *app, QQuickWindow *window, const QString &dir) {
    QStringList report;
    bool bad = false;
    const auto step = [&](const QString &name, bool good, const auto &detail) {
        report += (good ? QStringLiteral("geçti  ") : QStringLiteral("KALDI  ")) + name + QStringLiteral(": ") + [&] { if constexpr (std::is_invocable_v<decltype(detail)>) return QString(detail()); else return QString(detail); }();
        bad |= !good;
        QFile file(dir + QStringLiteral("/sonuc.txt"));
        if (file.open(QIODevice::WriteOnly)) file.write(report.join(u'\n').toUtf8());
    };
    const auto shot = [&](const QString &name, int w, int h) {
        window->resize(w, h);
        wait(900);
        const QImage image = window->grabWindow();
        step(QStringLiteral("ekran ") + name, !image.isNull() && image.save(dir + u'/' + name + QStringLiteral(".png")), QStringLiteral("%1x%2").arg(image.width()).arg(image.height()));
    };
    const auto page = [&](const QString &name) { QMetaObject::invokeMethod(window, "go", Q_ARG(QVariant, name)); };
    step(QStringLiteral("açılış"), true, QStringLiteral("%1x%2").arg(window->width()).arg(window->height()));
    step(QStringLiteral("tarama"), until([&] { return !app->scanning(); }, 60'000) && app->total() > 0, [&] { return QStringLiteral("%1 şarkı").arg(app->total()); });
    const bool gpu = window->rendererInterface()->graphicsApi() != QSGRendererInterface::Software;
    step(QStringLiteral("çizim"), true, gpu ? QStringLiteral("ekran kartı, %1").arg(int(window->rendererInterface()->graphicsApi())) : QStringLiteral("yazılım"));
    app->show(QStringLiteral("songs"));
    app->songs()->sortBy(QStringLiteral("title"));
    app->play(0);
    step(QStringLiteral("çalma"), until([&] { return app->position() > 400; }, 8'000), [&] { return QStringLiteral("%1 ms, %2").arg(app->position()).arg(app->title()); });
    step(QStringLiteral("dalga"), until([&] { return !app->peaks().isEmpty(); }, 15'000), [&] { return QStringLiteral("%1").arg(app->peaks().size()); });
    // Sözlü bir şarkı varsa ekranlar onunla çekilir.
    for (int i = 0; i < 60 && !until([&] { return !app->lyrics().isEmpty() && app->synced(); }, 250); i++) app->next();
    until([&] { return !app->peaks().isEmpty(); }, 10'000);
    app->seek(app->duration() / 3);
    step(QStringLiteral("sarma"), until([&] { return app->position() > app->duration() / 3; }, 4'000), [&] { return QStringLiteral("%1 ms").arg(app->position()); });
    page(QStringLiteral("songs"));
    shot(QStringLiteral("sarkilar"), 1440, 900);
    app->songs()->pick(1, false, false);
    app->songs()->pick(4, false, true);
    shot(QStringLiteral("secim"), 1440, 900);
    app->songs()->clearPicks();
    page(QStringLiteral("albums"));
    shot(QStringLiteral("albumler"), 1440, 900);
    page(QStringLiteral("queue"));
    shot(QStringLiteral("sira"), 1440, 900);
    page(QStringLiteral("folders"));
    shot(QStringLiteral("klasorler"), 1440, 900);
    {
        // Telefon bağlama: sahte telefon gerçek kapıdan konuşur.
        page(QStringLiteral("phone"));
        shot(QStringLiteral("telefon1"), 1440, 900);
        Pretend one(47931, QStringLiteral("tel-1"), QStringLiteral("Ada"), int(0xFF7BE0A4)), two(0, QStringLiteral("tel-2"), QStringLiteral("Deniz"), int(0xFFFFC36B));
        one.beside = &two;
        const auto list = app->songs();
        app->show(QStringLiteral("songs"));
        int id = 1;
        for (const qint64 song : list->ids()) { const auto s = app->info(song); one.songs += QJsonArray{id++, s["title"].toString(), s["artist"].toString(), s["album"].toString(), app->songMs(song)}; }
        one.songs += QJsonArray{id, QStringLiteral("Yolda Bir Şarkı"), QStringLiteral("Ada"), QJsonValue(), 201'000};
        one.lists = {QJsonObject{{"id", 1}, {"name", QStringLiteral("Akşam yürüyüşü")}, {"songs", QJsonArray{3, 1, id, 2}}}, QJsonObject{{"id", 2}, {"name", QStringLiteral("Sabah")}, {"songs", QJsonArray{4, 5}}}};
        one.likes = {id, 2};
        const qint64 mine = app->newList(QStringLiteral("Bilgisayarda açılan"), list->idAt(0), true);
        step(QStringLiteral("telefon bulundu"), until([&] { return app->guests().size() == 2; }, 9'000), [&] { return QString::number(app->guests().size()); });
        wait(900);
        shot(QStringLiteral("telefon2"), 1440, 900);
        app->askPhone(QStringLiteral("tel-1"));
        step(QStringLiteral("telefon soruldu"), until([&] { return !one.asked.isEmpty(); }, 4'000) && one.code() == app->askCode() && app->askCode().size() == 4, [&] { return one.asked + u' ' + app->askCode() + u' ' + one.code(); });
        shot(QStringLiteral("telefon3"), 1440, 900);
        one.approve();
        step(QStringLiteral("telefon bağlandı"), until([&] { return app->phone()["connected"].toBool(); }, 4'000), [&] { return app->phone()["name"].toString(); });
        wait(520);
        window->grabWindow().save(dir + QStringLiteral("/telefon4.png"));
        step(QStringLiteral("eşitlendi"), until([&] { return one.synced > 0 && app->lists().size() == 3 && one.lists.size() == 3; }, 5'000), [&] { return QStringLiteral("bilgisayarda %1, telefonda %2 liste").arg(app->lists().size()).arg(one.lists.size()); });
        wait(2'600);
        shot(QStringLiteral("telefon5"), 1440, 900);
        page(QStringLiteral("lists"));
        shot(QStringLiteral("listeler"), 1440, 900);
        qint64 walk = 0;
        for (const auto &v : app->lists()) if (v.toMap()["name"].toString().startsWith(QStringLiteral("Akşam"))) walk = v.toMap()["id"].toLongLong();
        QMetaObject::invokeMethod(window, "openGroup", Q_ARG(QVariant, QStringLiteral("list")), Q_ARG(QVariant, QString::number(walk)));
        shot(QStringLiteral("liste"), 1440, 900);
        // Bilgisayarda çıkarılan şarkı ve silinen liste telefona da gider; telefonda eklenen buraya gelir.
        app->takeFromList(walk, list->idAt(0));
        app->deleteList(mine);
        step(QStringLiteral("telefona yazıldı"), until([&] { return one.lists.size() == 2 && one.lists[0].toObject()["songs"].toArray().size() == 3; }, 4'000), [&] { return QString::fromUtf8(QJsonDocument(one.lists).toJson(QJsonDocument::Compact)); });
        auto sabah = one.lists[1].toObject();
        sabah["songs"] = QJsonArray{4, 5, 1};
        one.lists[1] = sabah;
        one.tell();
        step(QStringLiteral("telefondan geldi"), until([&] { for (const auto &v : app->lists()) if (v.toMap()["name"] == QStringLiteral("Sabah") && v.toMap()["count"].toInt() == 3) return true; return false; }, 4'000), QString());
        // Telefon gidip gelince sormadan bağlanır.
        one.leave();
        until([&] { return !app->phone()["connected"].toBool(); }, 3'000);
        step(QStringLiteral("yeniden bağlandı"), until([&] { return app->phone()["connected"].toBool(); }, 9'000) && one.asked.isEmpty(), QString());
        shot(QStringLiteral("telefon-dar"), 500, 800);
        app->forgetPhone();
        step(QStringLiteral("bağ kaldırıldı"), until([&] { return one.forgotten; }, 3'000) && app->phone().isEmpty() && app->lists().size() == 2, QString());
    }
    page(QStringLiteral("songs"));
    QMetaObject::invokeMethod(window, "setWide", Q_ARG(QVariant, true));
    shot(QStringLiteral("calan"), 1440, 900);
    QMetaObject::invokeMethod(window, "setWide", Q_ARG(QVariant, false));
    shot(QStringLiteral("yarim"), 960, 1000);
    shot(QStringLiteral("dar"), 500, 800);
#ifdef Q_OS_WIN
    {
        // Windows, düğmelerin yerini bize sorar; yerleşim menüsü "9" (HTMAXBUTTON) yanıtıyla açılır.
        window->resize(1200, 800);
        wait(600);
        const HWND handle = reinterpret_cast<HWND>(window->winId());
        const auto ask = [&](double x, double y) { const double r = window->devicePixelRatio(); POINT p{LONG(x * r), LONG(y * r)}; ClientToScreen(handle, &p); return int(SendMessageW(handle, WM_NCHITTEST, 0, MAKELPARAM(p.x, p.y))); };
        const double w = window->width(), h = window->height();
        const QList<int> got{ask(w - 23, 24), ask(w - 69, 24), ask(w - 115, 24), ask(2, h / 2), ask(w - 2, h - 2), ask(w / 2, h / 2)};
        QString text;
        for (const int g : got) text += QString::number(g) + u' ';
        step(QStringLiteral("çerçeve"), got == QList<int>{HTCLOSE, HTMAXBUTTON, HTMINBUTTON, HTLEFT, HTBOTTOMRIGHT, HTCLIENT}, text);
        RECT area{};
        GetClientRect(handle, &area);
        RECT outer{};
        GetWindowRect(handle, &outer);
        step(QStringLiteral("başlıksız"), area.bottom == outer.bottom - outer.top, QStringLiteral("%1 / %2").arg(area.bottom).arg(outer.bottom - outer.top));
        ShowWindow(handle, SW_MAXIMIZE);
        wait(900);
        RECT work{}, client{};
        SystemParametersInfoW(SPI_GETWORKAREA, 0, &work, 0);
        GetClientRect(handle, &client);
        step(QStringLiteral("büyütme"), IsZoomed(handle) && window->visibility() == QWindow::Maximized && client.right == work.right - work.left && client.bottom == work.bottom - work.top, QStringLiteral("%1x%2, çalışma alanı %3x%4").arg(client.right).arg(client.bottom).arg(work.right - work.left).arg(work.bottom - work.top));
        window->grabWindow().save(dir + QStringLiteral("/buyuk.png"));
        ShowWindow(handle, SW_RESTORE);
        wait(700);
        step(QStringLiteral("küçültme"), !IsZoomed(handle) && window->width() == 1200 && window->height() == 800, QStringLiteral("%1x%2").arg(window->width()).arg(window->height()));
    }
#endif
    const qint64 before = app->songId();
    app->next();
    step(QStringLiteral("sonraki"), app->songId() != before && until([&] { return app->position() > 200; }, 8'000), [&] { return app->title(); });
    report += bad ? QStringLiteral("SONUÇ: sorun var") : QStringLiteral("SONUÇ: temiz");
    step(QStringLiteral("bitti"), true, QString());
    QCoreApplication::exit(bad ? 1 : 0);
}
