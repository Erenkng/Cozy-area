#include "Pretend.h"
#include "Secure.h"
#include <QCryptographicHash>
#include <QJsonDocument>
#include <QNetworkDatagram>
#include <QTcpSocket>
#include <QtEndian>

struct PretendKeys { Secure::Pair pair; };
static QByteArray sha(const QByteArray &b) { return QCryptographicHash::hash(b, QCryptographicHash::Sha256); }
static QByteArray json(const QJsonObject &o) { return QJsonDocument(o).toJson(QJsonDocument::Compact); }

Pretend::Pretend(quint16 port, const QString &id, const QString &name, int color, const QByteArray &photo) : id(id), name(name), color(color), photo(photo) {
    door.listen(QHostAddress::LocalHost);
    if (port) ear.bind(QHostAddress::AnyIPv4, port, QUdpSocket::ShareAddress | QUdpSocket::ReuseAddressHint);
    connect(&ear, &QUdpSocket::readyRead, this, [this] {
        while (ear.hasPendingDatagrams()) {
            const auto d = ear.receiveDatagram();
            if (d.data() == "MUZIK-NEREDE/3") for (const auto *phone : {const_cast<const Pretend *>(this), const_cast<const Pretend *>(beside)}) if (phone) ear.writeDatagram(d.makeReply(json({{"app", "muzik"}, {"id", phone->id}, {"port", phone->door.serverPort()}})));
        }
    });
    connect(&door, &QTcpServer::newConnection, this, [this] {
        if (line) line->abort();
        line = door.nextPendingConnection();
        buffer.clear();
        step = 0; sent = received = 0;
        keys = std::make_shared<PretendKeys>();
        mine = json({{"v", 2}, {"id", this->id}, {"key", QString::fromLatin1(keys->pair.open().toBase64())}, {"n", QString::fromLatin1(Secure::random(32).toBase64())}});
        frame(sha(mine));
        connect(line, &QTcpSocket::readyRead, this, [this, from = line] {
            if (from != line) return;
            buffer += from->readAll();
            while (line && buffer.size() >= 4) {
                const quint32 size = qFromBigEndian<quint32>(buffer.constData());
                if (quint32(buffer.size()) - 4 < size) return;
                const QByteArray one = buffer.mid(4, size);
                buffer.remove(0, 4 + size);
                take(one);
            }
        });
        connect(line, &QTcpSocket::disconnected, this, [this, from = line] { from->deleteLater(); if (from == line) { line = nullptr; connected = false; emit changed(); } });
    });
}

void Pretend::frame(const QByteArray &bytes) {
    QByteArray head(4, 0);
    qToBigEndian(quint32(bytes.size()), head.data());
    if (line) line->write(head + bytes);
}
void Pretend::send(const QJsonObject &message) { frame(Secure::seal(up, sent++, json(message))); }

void Pretend::take(const QByteArray &bytes) {
    if (step == 0) {
        const auto hello = QJsonDocument::fromJson(bytes).object();
        const bool known = hello["known"].toBool();
        if (known && secret.isEmpty()) { line->abort(); return; }
        frame(mine);
        master = Secure::hmac(keys->pair.agree(QByteArray::fromBase64(hello["key"].toString().toLatin1())) + (known ? secret : QByteArray()), sha(mine + bytes));
        up = Secure::hmac(master, "telefondan");
        down = Secure::hmac(master, "bilgisayardan");
        step = 1;
        send({{"t", "me"}, {"name", name}, {"phone", "Galaxy A55"}, {"color", color}, {"photo", QString::fromLatin1(photo.toBase64())}});
        return;
    }
    if (const auto plain = Secure::unseal(down, received++, bytes)) hear(QJsonDocument::fromJson(*plain).object()); else if (line) line->abort();
}

void Pretend::hear(const QJsonObject &m) {
    const QString type = m["t"].toString();
    if (type == QLatin1String("ask")) asked = m["name"].toString();
    else if (type == QLatin1String("never")) asked.clear();
    else if (type == QLatin1String("paired")) { if (secret.isEmpty()) secret = Secure::hmac(master, "sır").toHex(); connected = true; asked.clear(); tell(); }
    else if (type == QLatin1String("want")) tell();
    else if (type == QLatin1String("do")) apply(m);
    else if (type == QLatin1String("synced")) synced++;
    else if (type == QLatin1String("forget")) { forgotten = true; secret.clear(); }
    emit changed();
}

void Pretend::tell() { rev++; send({{"t", "state"}, {"rev", QString::number(rev)}, {"lists", lists}, {"likes", likes}, {"songs", songs}}); }
void Pretend::approve() { send({{"t", "yes"}}); }
void Pretend::reject() { asked.clear(); send({{"t", "no"}}); }
void Pretend::leave() { if (line) line->disconnectFromHost(); }
QString Pretend::code() const { return QString::number(qFromBigEndian<quint32>(Secure::hmac(master, "kod").constData()) % 10'000).rightJustified(4, u'0'); }

void Pretend::apply(const QJsonObject &m) {
    if (m["rev"].toString() != QString::number(rev)) { send({{"t", "did"}, {"rev", m["rev"]}, {"ok", false}}); return; }
    QJsonArray made;
    for (const auto &v : m["ops"].toArray()) {
        const auto op = v.toObject();
        const QString kind = op["k"].toString();
        if (kind == QLatin1String("new")) { lists += QJsonObject{{"id", ++nextId}, {"name", op["name"]}, {"songs", op["songs"]}}; made += QJsonArray{op["ref"], nextId}; }
        else if (kind == QLatin1String("like")) {
            QJsonArray left;
            for (const auto &x : likes) if (x != op["id"]) left += x;
            if (op["on"].toBool()) left += op["id"];
            likes = left;
        } else for (int i = int(lists.size()) - 1; i >= 0; i--) {
            auto one = lists[i].toObject();
            if (one["id"] != op["id"]) continue;
            if (kind == QLatin1String("drop")) { lists.removeAt(i); continue; }
            if (kind == QLatin1String("name")) one["name"] = op["name"]; else one["songs"] = op["songs"];
            lists[i] = one;
        }
    }
    send({{"t", "did"}, {"rev", m["rev"]}, {"ok", true}, {"made", made}});
    tell();
}
