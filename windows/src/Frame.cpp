#include "Frame.h"
#include <QGuiApplication>
#ifdef Q_OS_WIN
#include <windows.h>
#include <windowsx.h>
#include <dwmapi.h>
#endif

Frame::Frame(QObject *parent) : QObject(parent) { qApp->installNativeEventFilter(this); }
Frame::~Frame() { if (qApp) qApp->removeNativeEventFilter(this); }

void Frame::setWindow(QQuickWindow *window) {
    if (win == window) return;
#ifdef Q_OS_WIN
    // Kimlik önce alınır: pencere oluşurken gelen iletilere yanıt verilseydi pencere kendini yeniden oluştururdu.
    const HWND handle = window ? reinterpret_cast<HWND>(window->winId()) : nullptr;
#endif
    win = window;
    emit changed();
#ifdef Q_OS_WIN
    handleNow = reinterpret_cast<quintptr>(handle);
    if (!handle) return;
    // Çerçevesiz pencere Windows'un gölgesini, yerleştirmesini ve canlandırmasını bu biçimlerle geri alır.
    SetWindowLongPtrW(handle, GWL_STYLE, GetWindowLongPtrW(handle, GWL_STYLE) | WS_THICKFRAME | WS_CAPTION | WS_MAXIMIZEBOX | WS_MINIMIZEBOX | WS_SYSMENU);
    const BOOL dark = TRUE;
    DwmSetWindowAttribute(handle, 20 /* koyu */, &dark, sizeof dark);
    const DWORD corner = 2;
    DwmSetWindowAttribute(handle, 33 /* yuvarlak köşe */, &corner, sizeof corner);
    const MARGINS margins{0, 0, 1, 0};
    DwmExtendFrameIntoClientArea(handle, &margins);
    SetWindowPos(handle, nullptr, 0, 0, 0, 0, SWP_FRAMECHANGED | SWP_NOMOVE | SWP_NOSIZE | SWP_NOZORDER | SWP_NOACTIVATE);
#endif
}

void Frame::toggleMaximized() {
    if (!win) return;
#ifdef Q_OS_WIN
    // Windows'un kendi büyütmesi: canlandırması, yaslaması ve eski boya dönüşü onundur.
    const HWND handle = reinterpret_cast<HWND>(handleNow);
    ShowWindow(handle, IsZoomed(handle) ? SW_RESTORE : SW_MAXIMIZE);
#else
    if (win->visibility() == QWindow::Maximized) win->showNormal(); else win->showMaximized();
#endif
}

int Frame::buttonAt(const QPointF &point) const {
    int number = 1;
    for (const auto &item : {minimize, maximize, close}) {
        if (item && item->isVisible() && item->contains(item->mapFromScene(point))) return number;
        number++;
    }
    return 0;
}

void Frame::setHot(int hot, int pressed) {
    if (hotNow == hot && pressedNow == pressed) return;
    hotNow = hot;
    pressedNow = pressed;
    emit hotChanged();
}

bool Frame::nativeEventFilter(const QByteArray &type, void *message, qintptr *result) {
#ifdef Q_OS_WIN
    if (!win || !handleNow || type != "windows_generic_MSG") return false;
    const auto *msg = static_cast<MSG *>(message);
    const HWND handle = reinterpret_cast<HWND>(handleNow);
    if (msg->hwnd != handle) return false;
    const auto point = [&](LPARAM l) {
        POINT p{GET_X_LPARAM(l), GET_Y_LPARAM(l)};
        ScreenToClient(handle, &p);
        const double ratio = win->devicePixelRatio();
        return QPointF(p.x / ratio, p.y / ratio);
    };
    switch (msg->message) {
    case WM_NCCALCSIZE:
        if (!msg->wParam) return false;
        // Bütün pencere bizim; büyütülünce kenarları ekranın dışına taşabilir, çalışma alanına kırpılır.
        if (IsZoomed(handle)) {
            RECT &area = reinterpret_cast<NCCALCSIZE_PARAMS *>(msg->lParam)->rgrc[0];
            MONITORINFO screen{};
            screen.cbSize = sizeof screen;
            RECT inside{};
            if (GetMonitorInfoW(MonitorFromRect(&area, MONITOR_DEFAULTTONEAREST), &screen) && IntersectRect(&inside, &area, &screen.rcWork)) area = inside;
        }
        *result = 0;
        return true;
    case WM_NCHITTEST: {
        const QPointF p = point(msg->lParam);
        if (!IsZoomed(handle) && win->visibility() != QWindow::FullScreen) {
            const double edge = 6, w = win->width(), h = win->height();
            const bool left = p.x() < edge, right = p.x() >= w - edge, top = p.y() < edge, bottom = p.y() >= h - edge;
            const int hit = top ? (left ? HTTOPLEFT : right ? HTTOPRIGHT : HTTOP) : bottom ? (left ? HTBOTTOMLEFT : right ? HTBOTTOMRIGHT : HTBOTTOM) : left ? HTLEFT : right ? HTRIGHT : 0;
            if (hit) { *result = hit; return true; }
        }
        // Yerleşim menüsü yalnız büyütme düğmesi "HTMAXBUTTON" derse açılır.
        static const int hits[] = {HTCLIENT, HTMINBUTTON, HTMAXBUTTON, HTCLOSE};
        *result = hits[buttonAt(p)];
        return true;
    }
    case WM_NCMOUSEMOVE: {
        setHot(buttonAt(point(msg->lParam)), pressedNow);
        TRACKMOUSEEVENT track{sizeof track, TME_LEAVE | TME_NONCLIENT, handle, 0};
        TrackMouseEvent(&track);
        return false;
    }
    case WM_NCMOUSELEAVE: case WM_MOUSEMOVE: setHot(0, 0); return false;
    case WM_NCLBUTTONDOWN: case WM_NCLBUTTONDBLCLK:
        if (const int button = buttonAt(point(msg->lParam))) { setHot(button, button); *result = 0; return true; }
        return false;
    case WM_NCLBUTTONUP:
        if (const int button = buttonAt(point(msg->lParam))) {
            const bool same = button == pressedNow;
            setHot(button, 0);
            if (same) QMetaObject::invokeMethod(this, [this, button] { if (!win) return; if (button == 1) win->showMinimized(); else if (button == 2) toggleMaximized(); else win->close(); }, Qt::QueuedConnection);
            *result = 0;
            return true;
        }
        return false;
    }
#else
    Q_UNUSED(type) Q_UNUSED(message) Q_UNUSED(result)
#endif
    return false;
}
