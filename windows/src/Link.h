#pragma once
#include <QHash>
#include <QHostAddress>
#include <QJsonObject>
#include <QObject>
#include <QTcpSocket>
#include <QTimer>
#include <QUdpSocket>
#include <memory>

/** Bir telefonla açık hat; el sıkışması ve şifresi `docs/windows/bag.md`. */
class LinkLine : public QObject {
    Q_OBJECT
public:
    /** [secret] eşleşilmiş telefonun sırrı; yoksa boş. */
    LinkLine(const QHostAddress &at, quint16 port, const QString &id, const QString &phone, const QByteArray &secret, QObject *parent);
    void send(const QJsonObject &message);
    void close();
    QString phoneId() const { return phone; }
    bool known() const { return !secret.isEmpty(); }
    QHostAddress address() const { return at; }
    /** Telefon tanıştı ama sırrı tutmadı: bağ telefonda kaldırılmış. */
    bool strange() const { return stranger; }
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
    QTcpSocket socket;
    QHostAddress at;
    QString id, phone;
    QByteArray secret, buffer, promise, mine, master, up, down;
    std::shared_ptr<class LinkKeys> keys;
    int step = 0;
    quint64 sent = 0, received = 0;
    bool done = false, stranger = false;
    QTimer silence, beat;
};

/**
 * Ev ağındaki telefonlar. Bilgisayar sorar ve bağlantıyı kendi açar: Windows güvenlik duvarı izin istemez. Yalnız
 * eşleşilmiş telefon ararken ya da [setOpen] iken sorar.
 */
class Link : public QObject {
    Q_OBJECT
public:
    struct Guest { QString id, name, phone; int color = 0; QByteArray photo; LinkLine *line = nullptr; };
    static constexpr quint16 PORT = 47'831;

    Link(const QString &id, const QString &name, QObject *parent = nullptr, quint16 port = PORT);
    /** Eşleşilmiş telefonun kimliği ve sırrı; boşsa yok. */
    void setPaired(const QString &phone, const QByteArray &secret);
    /** Yeni telefon aranıyor mu? */
    void setOpen(bool open);
    bool isOpen() const { return looking; }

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
    void paired(const QString &phone, const QByteArray &secret);
    /** Eşleşilmiş telefonun adı, rengi ve fotoğrafı geldi. */
    void seen(const Link::Guest &guest);
    void refused();
    void connectedChanged();
    void heard(const QJsonObject &message);
    /** Karşı taraf eşleşmeyi kaldırdı. */
    void forgotten();

private:
    void search();
    void answers();
    void hear(LinkLine *line, const QJsonObject &message);
    void drop(LinkLine *line);
    QString id, name;
    quint16 port;
    QUdpSocket ear;
    QTimer turn;
    QHash<QString, Guest> near;
    QHash<QString, LinkLine *> lines;
    QHostAddress last;
    QString asked, pairedId;
    QByteArray secret;
    LinkLine *live = nullptr;
    bool looking = false;
    int round = 0, strangers = 0;
};
