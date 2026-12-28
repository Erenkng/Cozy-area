#pragma once
#include <QAbstractNativeEventFilter>
#include <QObject>
#include <QPointer>
#include <QQuickItem>
#include <QQuickWindow>
#include <QtQml/qqmlregistration.h>

/**
 * Pencerenin çerçevesi. Başlık çubuğu bizimdir ama pencere Windows'unki gibi davranır: gölge, yuvarlak köşe, kenardan
 * boyutlama, yan yana yerleştirme ve büyütme düğmesinin üstünde yerleşim menüsü. Başka sistemde yalnız taşır.
 */
class Frame : public QObject, public QAbstractNativeEventFilter {
    Q_OBJECT
    QML_NAMED_ELEMENT(WindowFrame)
    Q_PROPERTY(QQuickWindow *window READ window WRITE setWindow NOTIFY changed)
    Q_PROPERTY(QQuickItem *minimize MEMBER minimize NOTIFY changed)
    Q_PROPERTY(QQuickItem *maximize MEMBER maximize NOTIFY changed)
    Q_PROPERTY(QQuickItem *close MEMBER close NOTIFY changed)
    /** 0 yok, 1 küçült, 2 büyüt, 3 kapat; fare Windows'un elindeyken düğmeler buradan boyanır. */
    Q_PROPERTY(int hot READ hot NOTIFY hotChanged)
    Q_PROPERTY(int pressed READ pressed NOTIFY hotChanged)
public:
    explicit Frame(QObject *parent = nullptr);
    ~Frame() override;
    QQuickWindow *window() const { return win; }
    void setWindow(QQuickWindow *window);
    int hot() const { return hotNow; }
    int pressed() const { return pressedNow; }
    bool nativeEventFilter(const QByteArray &type, void *message, qintptr *result) override;
    Q_INVOKABLE void toggleMaximized();
signals:
    void changed();
    void hotChanged();
private:
    int buttonAt(const QPointF &point) const;
    void setHot(int hot, int pressed);
    QPointer<QQuickWindow> win;
    QPointer<QQuickItem> minimize, maximize, close;
    /** Windows'un pencere kimliği. Pencere oluşup bittikten sonra bilinir; o ana kadar iletiler Qt'ye kalır. */
    quintptr handleNow = 0;
    int hotNow = 0, pressedNow = 0;
};
