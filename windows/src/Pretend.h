#pragma once
#include <QJsonArray>
#include <QJsonObject>
#include <QObject>
#include <QTcpServer>
#include <QUdpSocket>
#include <memory>

/** Denemelerdeki telefon: gerçek kapıdan, gerçek şifreyle konuşur. Gerçeği `app/.../link/PcLink.kt`. */
class Pretend : public QObject {
    Q_OBJECT
public:
    Pretend(quint16 port, const QString &id, const QString &name, int color, const QByteArray &photo = {});
    void approve();
    void reject();
    /** Telefonda listeler değişti. */
    void tell();
    void leave();
    QString code() const;

    QJsonArray songs, lists, likes;
    QString asked;
    /** Aynı bilgisayarda ikinci sahte telefon: onun yerine de cevap verir. */
    Pretend *beside = nullptr;
    QByteArray secret;
    bool connected = false, forgotten = false;
    int synced = 0;
signals:
    void changed();
private:
    void take(const QByteArray &frame);
    void hear(const QJsonObject &message);
    void frame(const QByteArray &bytes);
    void send(const QJsonObject &message);
    void apply(const QJsonObject &message);
    QString id, name;
    int color;
    QByteArray photo, buffer, mine, master, up, down;
    QUdpSocket ear;
    QTcpServer door;
    QTcpSocket *line = nullptr;
    std::shared_ptr<struct PretendKeys> keys;
    int step = 0, rev = 1, nextId = 100;
    quint64 sent = 0, received = 0;
};
