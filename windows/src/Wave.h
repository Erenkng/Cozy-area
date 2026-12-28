#pragma once
#include <QColor>
#include <QQuickPaintedItem>

/** Omurganın dalgası: yukarıdan aşağı, saniyeyle doğrusal; dakikalar üstünde yazar. Dalga yoksa düz çentik. */
class Wave : public QQuickPaintedItem {
    Q_OBJECT
    QML_ELEMENT
    Q_PROPERTY(QList<float> peaks MEMBER peaks NOTIFY changed)
    Q_PROPERTY(double duration MEMBER duration NOTIFY changed)
    Q_PROPERTY(double position READ getPosition WRITE setPosition NOTIFY moved)
    Q_PROPERTY(QColor accent MEMBER accent NOTIFY changed)
    /** 0-1: dalga yukarıdan aşağı açılır. */
    Q_PROPERTY(double grown MEMBER grown NOTIFY changed)
public:
    explicit Wave(QQuickItem *parent = nullptr);
    void paint(QPainter *painter) override;
    double getPosition() const { return position; }
    void setPosition(double ms);
signals:
    void changed();
    void moved();
private:
    QList<float> peaks;
    double duration = 0, position = 0, grown = 1;
    int drawn = -1;
    QColor accent;
};
