#include "Link.h"
#include "Secure.h"
#include <QCryptographicHash>
#include <QJsonDocument>
#include <QNetworkDatagram>
#include <QtEndian>

static constexpr int MOST = 32'000'000;
class LinkKeys { public: Secure::Pair pair; };

static QByteArray sha(const QByteArray &bytes) { return QCryptographicHash::hash(bytes, QCryptographicHash::Sha256); }

LinkLine::LinkLine(QTcpSocket *socket, const QString &id, std::function<QByteArray(const QString &)> secretOf, QObject *parent) : QObject(parent), socket(socket), id(id), secretOf(std::move(secretOf)), keys(new LinkKeys) {
    socket->setParent(this);
    socket->setSocketOption(QAbstractSocket::LowDelayOption, 1);
    connect(socket, &QTcpSocket::readyRead, this, &LinkLine::read);
    connect(socket, &QTcpSocket::disconnected, this, &LinkLine::close);
    connect(socket, &QTcpSocket::errorOccurred, this, &LinkLine::close);
    // Tanışma uzarsa, sonra da telefon susarsa kapanır.
    silence.setSingleShot(true);
    connect(&silence, &QTimer::timeout, this, &LinkLine::close);
    silence.start(12'000);
}

void LinkLine::close() {
    if (done) return;
    done = true;
    socket->disconnectFromHost();
    emit closed();
}

void LinkLine::frame(const QByteArray &bytes) {
    QByteArray head(4, 0);
    qToBigEndian(quint32(bytes.size()), head.data());
    socket->write(head + bytes);
}

void LinkLine::read() {
    buffer += socket->readAll();
    while (!done && buffer.size() >= 4) {
        const quint32 size = qFromBigEndian<quint32>(buffer.constData());
        if (size < 1 || size > quint32(step < 2 ? 4'000 : MOST)) { close(); return; }
        if (quint32(buffer.size()) - 4 < size) return;
        const QByteArray one = buffer.mid(4, size);
        buffer.remove(0, 4 + size);
        take(one);
    }
}

void LinkLine::take(const QByteArray &bytes) {
    if (step == 0) {
        // Telefon önce selamının özetini verir; bizim anahtarımızı görünce kendininkini değiştiremez.
        if (bytes.size() != 32) { close(); return; }
        promise = bytes;
        mine = QJsonDocument(QJsonObject{{"v", 2}, {"id", id}, {"key", QString::fromLatin1(keys->pair.open().toBase64())}, {"n", QString::fromLatin1(Secure::random(32).toBase64())}}).toJson(QJsonDocument::Compact);
        frame(mine);
        step = 1;
        return;
    }
    if (step == 1) {
        const auto hello = QJsonDocument::fromJson(bytes).object();
        const QByteArray shared = keys->pair.agree(QByteArray::fromBase64(hello["key"].toString().toLatin1()));
        phone = hello["id"].toString().left(64);
        if (sha(bytes) != promise || hello["v"].toInt() != 2 || shared.isEmpty() || phone.isEmpty()) { close(); return; }
        const QByteArray secret = hello["known"].toBool() ? secretOf(phone) : QByteArray();
        if (hello["known"].toBool() && secret.isEmpty()) { close(); return; }
        trusted = !secret.isEmpty();
        master = Secure::hmac(shared + secret, sha(bytes + mine));
        up = Secure::hmac(master, "telefondan");
        down = Secure::hmac(master, "bilgisayardan");
        keys.reset();
        step = 2;
        silence.start(45'000);
        return;
    }
    const auto plain = Secure::unseal(up, received++, bytes);
    if (!plain) { close(); return; }
    silence.start(45'000);
    emit heard(QJsonDocument::fromJson(*plain).object());
}

void LinkLine::send(const QJsonObject &message) { if (step == 2 && !done) frame(Secure::seal(down, sent++, QJsonDocument(message).toJson(QJsonDocument::Compact))); }

QString LinkLine::code() const {
    if (master.isEmpty()) return {};
    const QByteArray bytes = Secure::hmac(master, "kod");
    return QString::number(qFromBigEndian<quint32>(bytes.constData()) % 10'000).rightJustified(4, u'0');
}
QByteArray LinkLine::lasting() const { return Secure::hmac(master, "sır").toHex(); }

Link::Link(const QString &id, const QString &name, QObject *parent, quint16 finder) : QObject(parent), id(id), name(name), finder(finder) {
    connect(&server, &QTcpServer::newConnection, this, &Link::welcome);
    connect(&door, &QUdpSocket::readyRead, this, &Link::answer);
}

void Link::listen() {
    const bool wanted = looking || !pairedId.isEmpty();
    if (wanted == server.isListening()) return;
    if (wanted) {
        server.listen(QHostAddress::AnyIPv4);
        door.bind(QHostAddress::AnyIPv4, finder, QUdpSocket::ShareAddress | QUdpSocket::ReuseAddressHint);
    } else {
        server.close();
        door.close();
    }
}

void Link::setPaired(const QString &phone, const QByteArray &key) { pairedId = phone; secret = key; listen(); }

void Link::setOpen(bool open) {
    if (looking == open) return;
    looking = open;
    listen();
    if (!open) { cancel(); for (const auto &guest : near.values()) if (guest.line != live) guest.line->close(); }
}

void Link::answer() {
    while (door.hasPendingDatagrams()) {
        const auto asked = door.receiveDatagram(64);
        if (asked.data() != "MUZIK-NEREDE/2") continue;
        door.writeDatagram(asked.makeReply(QJsonDocument(QJsonObject{{"app", "muzik-pc"}, {"name", name}, {"id", id}, {"port", server.serverPort()}, {"open", looking}}).toJson(QJsonDocument::Compact)));
    }
}

static bool home(QHostAddress a) {
    bool four = false;
    const quint32 v = a.toIPv4Address(&four);
    return a.isLoopback() || (four && (v >> 24 == 10 || v >> 20 == 0xAC1 || v >> 16 == 0xC0A8 || v >> 16 == 0xA9FE));
}

void Link::welcome() {
    while (QTcpSocket *socket = server.nextPendingConnection()) {
        // İnternetten gelen hiç kabul edilmez.
        if (!home(socket->peerAddress()) || near.size() > 20) { socket->abort(); socket->deleteLater(); continue; }
        auto *line = new LinkLine(socket, id, [this](const QString &phone) { return phone == pairedId ? secret : QByteArray(); }, this);
        connect(line, &LinkLine::heard, this, [this, line](const QJsonObject &message) { hear(line, message); });
        connect(line, &LinkLine::closed, this, [this, line] { drop(line); });
    }
}

void Link::hear(LinkLine *line, const QJsonObject &message) {
    const QString type = message["t"].toString(), phone = line->phoneId();
    if (type == QLatin1String("me")) {
        const auto clean = [](QString text) { text.removeIf([](QChar c) { return c.unicode() < 32; }); return text.trimmed().left(40); };
        Guest guest{phone, clean(message["name"].toString()), clean(message["phone"].toString()), message["color"].toInt(), QByteArray::fromBase64(message["photo"].toString().toLatin1()).left(400'000), line};
        if (line->known()) {
            setLive(line);
            line->send({{"t", "paired"}});
            return;
        }
        if (!looking) { line->close(); return; }
        if (const auto old = near.constFind(phone); old != near.cend() && old->line != line) { LinkLine *before = old->line; near.remove(phone); before->close(); }
        near.insert(phone, guest);
        emit guestsChanged();
        return;
    }
    if (type == QLatin1String("yes") && phone == asked && near.contains(phone)) {
        const Guest guest = near.take(phone);
        asked.clear();
        const QByteArray fresh = line->lasting();
        setPaired(phone, fresh);
        line->send({{"t", "paired"}});
        setLive(line);
        emit paired(phone, guest.name.isEmpty() ? guest.phone : guest.name, fresh);
        emit askingChanged();
        emit guestsChanged();
        return;
    }
    if (type == QLatin1String("no") && phone == asked) {
        const QString who = near.value(phone).name;
        asked.clear();
        emit refused(who);
        emit askingChanged();
        return;
    }
    if (line != live) return;
    if (type == QLatin1String("forget")) { setPaired({}, {}); line->close(); emit forgotten(); return; }
    if (type != QLatin1String("ping")) emit heard(message);
}

void Link::setLive(LinkLine *line) {
    if (live == line) return;
    LinkLine *before = live;
    live = line;
    if (before) before->close();
    emit connectedChanged();
}

void Link::drop(LinkLine *line) {
    if (live == line) { live = nullptr; emit connectedChanged(); }
    if (const auto it = near.constFind(line->phoneId()); it != near.cend() && it->line == line) {
        near.erase(it);
        if (asked == line->phoneId()) { asked.clear(); emit askingChanged(); }
        emit guestsChanged();
    }
    line->deleteLater();
}

void Link::ask(const QString &phone) {
    if (!near.contains(phone)) return;
    if (!asked.isEmpty() && asked != phone) cancel();
    asked = phone;
    near[phone].line->send({{"t", "ask"}, {"name", name}});
    emit askingChanged();
}

void Link::cancel() {
    if (asked.isEmpty()) return;
    if (near.contains(asked)) near[asked].line->send({{"t", "never"}});
    asked.clear();
    emit askingChanged();
}

void Link::forget() {
    if (live) { live->send({{"t", "forget"}}); live->close(); }
    setPaired({}, {});
}
