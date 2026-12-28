#pragma once
#include <QHash>
#include <QJsonObject>
#include <QObject>
#include <QTcpServer>
#include <QTcpSocket>
#include <QTimer>
#include <QUdpSocket>
#include <functional>
#include <memory>

/** Bir telefonla açık hat; el sıkışması ve şifresi `docs/windows/bag.md`. */
class LinkLine : public QObject {
    Q_OBJECT
public:
    /** [secretOf] eşleşilmiş telefonun sırrını verir, tanımıyorsa boş. */
    LinkLine(QTcpSocket *socket, const QString &id, std::function<QByteArray(const QString &)> secretOf, QObject *parent);
    void send(const QJsonObject &message);
    void close();
    QString phoneId() const { return phone; }
    bool known() const { return trusted; }
    /** İki ekranda da görünen dört rakam. */
    QString code() const;
    /** Onaylanınca saklanacak sır. */
    QByteArray lasting() const;
signals:
    void heard(const QJsonObject &message);
    void closed();
private:
    void read();
    void frame(const QByteArray &bytes);
    void take(const QByteArray &bytes);
    QTcpSocket *socket;
    QString id, phone;
    std::function<QByteArray(const QString &)> secretOf;
    QByteArray buffer, promise, mine, master, up, down;
    std::shared_ptr<class LinkKeys> keys;
    int step = 0;
    quint64 sent = 0, received = 0;
    bool trusted = false, done = false;
    QTimer silence;
};

/**
 * Bilgisayarın kapısı. Yalnız eşleşilmişse ya da [open] iken dinler; yalnız ev ağından gelen kabul edilir. Ağdaki
 * telefonlar sorar, bilgisayar cevap verir.
 */
class Link : public QObject {
    Q_OBJECT
public:
    struct Guest { QString id, name, phone; int color = 0; QByteArray photo; LinkLine *line = nullptr; };
    static constexpr quint16 PORT = 47'831;

    Link(const QString &id, const QString &name, QObject *parent = nullptr, quint16 finder = PORT);
    /** Eşleşilmiş telefonun kimliği ve sırrı; boşsa yok. */
    void setPaired(const QString &phone, const QByteArray &secret);
    /** Yeni telefon aranıyor mu? */
    void setOpen(bool open);
    bool isOpen() const { return looking; }
    quint16 port() const { return server.serverPort(); }
    bool listening() const { return server.isListening(); }

    QList<Guest> guests() const { return near.values(); }
    /** Profil seçildi: telefonda ışık yanar. */
    void ask(const QString &phone);
    void cancel();
    QString asking() const { return asked; }
    QString code() const { return near.contains(asked) ? near[asked].line->code() : QString(); }
    void forget();
    bool connected() const { return live; }
    void send(const QJsonObject &message) { if (live) live->send(message); }

signals:
    void guestsChanged();
    void askingChanged();
    /** Telefon onayladı; sır saklanmalı. */
    void paired(const QString &phone, const QString &name, const QByteArray &secret);
    void refused(const QString &name);
    void connectedChanged();
    void heard(const QJsonObject &message);
    /** Karşı taraf eşleşmeyi kaldırdı. */
    void forgotten();

private:
    void listen();
    void answer();
    void welcome();
    void hear(LinkLine *line, const QJsonObject &message);
    void drop(LinkLine *line);
    void setLive(LinkLine *line);
    QString id, name;
    quint16 finder;
    QTcpServer server;
    QUdpSocket door;
    QHash<QString, Guest> near;
    QString asked, pairedId;
    QByteArray secret;
    LinkLine *live = nullptr;
    bool looking = false;
};
