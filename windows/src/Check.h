#pragma once
#include <QString>
class App;
class QQuickWindow;
/** "--kontrol klasör": kurulu uygulamanın kendini denemesi. Sonuç ve ekran görüntüleri klasöre yazılır. */
namespace Check { void run(App *app, QQuickWindow *window, const QString &dir); }
