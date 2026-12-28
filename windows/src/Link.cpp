#include "Link.h"
#include "Secure.h"
#include <QCryptographicHash>
#include <QJsonDocument>
#include <QNetworkDatagram>
#include <QNetworkInterface>
#include <QNetworkProxy>
#include <QtEndian>

static constexpr int MOST = 32'000'000;
class LinkKeys { public: Secure::Pair pair; };

static QByteArray sha(const QByteArray &bytes) { return QCryptographicHash::hash(bytes, QCryptographicHash::Sha256); }
static QByteArray json(const QJsonObject &o) { return QJsonDocument(o).toJson(QJsonDocument::Compact); }

LinkLine::LinkLine(const QHostAddress &at, quint16 port, const QString &id, const QString &phone, const QByteArray &secret, QObject *parent) : QObject(parent), at(at), id(id), phone(phone), secret(secret), keys(new LinkKeys) {
    connect(&socket, &QTcpSocket::readyRead, this, &LinkLine::read);
    connect(&socket, &QTcpSocket::disconnected, this, &LinkLine::close);
    connect(&socket, &QTcpSocket::errorOccurred, this, &LinkLine::close);
    // Tanışma uzarsa, sonra da telefon susarsa kapanır.
    silence.setSingleShot(true);
    connect(&silence, &QTimer::timeout, this, &LinkLine::close);
    connect(&beat, &QTimer::timeout, this, [this] { send({{"t", "ping"}}); });
    silence.start(8'000);
    socket.setProxy(QNetworkProxy::NoProxy);
    socket.connectToHost(at, port);
}

void LinkLine::close() {
    if (done) return;
    done = true;
    socket.disconnectFromHost();
    emit closed();
}

void LinkLine::frame(const QByteArray &bytes) {
    QByteArray head(4, 0);
    qToBigEndian(quint32(bytes.size()), head.data());
    socket.write(head + bytes);
}

void LinkLine::read() {
    buffer += socket.readAll();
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
        mine = json({{"v", 2}, {"id", id}, {"key", QString::fromLatin1(keys->pair.open().toBase64())}, {"n", QString::fromLatin1(Secure::random(32).toBase64())}, {"known", known()}});
        frame(mine);
        step = 1;
        // Telefon bu kimliği tanımıyorsa burada kapatır.
        stranger = known();
        return;
    }
    if (step == 1) {
        const auto hello = QJsonDocument::fromJson(bytes).object();
        const QByteArray shared = keys->pair.agree(QByteArray::fromBase64(hello["key"].toString().toLatin1()));
        if (sha(bytes) != promise || hello["v"].toInt() != 2 || shared.isEmpty() || hello["id"].toString() != phone) { close(); return; }
        master = Secure::hmac(shared + secret, sha(bytes + mine));
        up = Secure::hmac(master, "telefondan");
        down = Secure::hmac(master, "bilgisayardan");
        keys.reset();
        step = 2;
        silence.start(45'000);
        beat.start(15'000);
        return;
    }
    const auto plain = Secure::unseal(up, received++, bytes);
    if (!plain) { close(); return; }
    stranger = false;
    silence.start(45'000);
    emit heard(QJsonDocument::fromJson(*plain).object());
}

void LinkLine::send(const QJsonObject &message) { if (step == 2 && !done) frame(Secure::seal(down, sent++, json(message))); }

QString LinkLine::code() const {
    if (master.isEmpty()) return {};
    const QByteArray bytes = Secure::hmac(master, "kod");
    return QString::number(qFromBigEndian<quint32>(bytes.constData()) % 10'000).rightJustified(4, u'0');
}
QByteArray LinkLine::lasting() const { return Secure::hmac(master, "sır").toHex(); }

Link::Link(const QString &id, const QString &name, QObject *parent, quint16 port) : QObject(parent), id(id), name(name), port(port) {
    connect(&ear, &QUdpSocket::readyRead, this, &Link::answers);
    connect(&turn, &QTimer::timeout, this, &Link::search);
}

void Link::setPaired(const QString &phone, const QByteArray &key) { pairedId = phone; secret = key; strangers = 0; round = 0; if (!phone.isEmpty() && !live) search(); }

void Link::setOpen(bool open) {
    if (looking == open) return;
    looking = open;
    round = 0;
    if (open) { search(); return; }
    cancel();
    for (const auto &guest : near.values()) if (guest.line != live) guest.line->close();
}

void Link::search() {
    const bool wanted = looking || (!pairedId.isEmpty() && !live);
    if (!wanted) { turn.stop(); return; }
    // Yeni telefon aranırken sık; eşleşilmiş telefon yokken seyrek.
    turn.start(looking ? 1'200 : round < 20 ? 3'000 : 10'000);
    if (ear.state() != QAbstractSocket::BoundState) ear.bind(QHostAddress::AnyIPv4, 0);
    static const QByteArray ask = "MUZIK-NEREDE/3";
    if (!last.isNull()) ear.writeDatagram(ask, last, port);
    // Bazı modemler yayını telefona iletmez: ev ağındaki adreslere tek tek de sorulur.
    const bool each = round++ % (looking ? 4 : 10) == 1;
    for (const auto &card : QNetworkInterface::allInterfaces()) {
        if (!(card.flags() & QNetworkInterface::IsUp)) continue;
        for (const auto &one : card.addressEntries()) {
            bool four = false;
            const quint32 v = one.ip().toIPv4Address(&four);
            if (!four) continue;
            if (one.ip().isLoopback()) { ear.writeDatagram(ask, one.ip(), port); continue; }
            if (!(v >> 24 == 10 || v >> 20 == 0xAC1 || v >> 16 == 0xC0A8 || v >> 16 == 0xA9FE)) continue;
            if (!one.broadcast().isNull()) ear.writeDatagram(ask, one.broadcast(), port);
            if (each) for (quint32 i = 1; i < 255; i++) if (const quint32 to = (v & 0xFFFFFF00) | i; to != v) ear.writeDatagram(ask, QHostAddress(to), port);
        }
    }
}

void Link::answers() {
    while (ear.hasPendingDatagrams()) {
        const auto packet = ear.receiveDatagram(600);
        const auto o = QJsonDocument::fromJson(packet.data()).object();
        const QString phone = o["id"].toString().left(64);
        const int door = o["port"].toInt();
        if (o["app"].toString() != QLatin1String("muzik") || phone.isEmpty() || door < 1 || door > 65'535 || lines.contains(phone) || lines.size() > 12) continue;
        // Bağı telefonda kaldırılmış telefon, yeniden aranırken yeni sayılır.
        const bool ours = phone == pairedId && !(looking && strangers > 0);
        if (!ours && !looking) continue;
        auto *line = new LinkLine(packet.senderAddress(), quint16(door), id, phone, ours ? secret : QByteArray(), this);
        lines.insert(phone, line);
        connect(line, &LinkLine::heard, this, [this, line](const QJsonObject &message) { hear(line, message); });
        connect(line, &LinkLine::closed, this, [this, line] { drop(line); });
    }
}

void Link::hear(LinkLine *line, const QJsonObject &message) {
    const QString type = message["t"].toString(), phone = line->phoneId();
    if (type == QLatin1String("me")) {
        const auto clean = [](QString text) { text.removeIf([](QChar c) { return c.unicode() < 32; }); return text.trimmed().left(40); };
        const Guest guest{phone, clean(message["name"].toString()), clean(message["phone"].toString()), message["color"].toInt(), QByteArray::fromBase64(message["photo"].toString().toLatin1()), line};
        if (guest.photo.size() > 200'000) { line->close(); return; }
        if (line->known()) {
            strangers = 0;
            live = line;
            last = line->address();
            line->send({{"t", "paired"}});
            emit seen(guest);
            emit connectedChanged();
            return;
        }
        if (!looking) { line->close(); return; }
        near.insert(phone, guest);
        emit guestsChanged();
        return;
    }
    if (type == QLatin1String("yes") && phone == asked && near.contains(phone)) {
        Guest guest = near.take(phone);
        asked.clear();
        LinkLine *before = live;
        live = line;
        last = line->address();
        setPaired(phone, line->lasting());
        if (before) before->close();
        line->send({{"t", "paired"}});
        emit paired(phone, secret);
        emit seen(guest);
        emit askingChanged();
        emit guestsChanged();
        emit connectedChanged();
        return;
    }
    if (type == QLatin1String("no") && phone == asked) {
        asked.clear();
        emit refused();
        emit askingChanged();
        return;
    }
    if (line != live) return;
    if (type == QLatin1String("forget")) { setPaired({}, {}); line->close(); emit forgotten(); return; }
    if (type != QLatin1String("ping")) emit heard(message);
}

void Link::drop(LinkLine *line) {
    lines.remove(line->phoneId());
    if (line->strange()) strangers++;
    if (near.contains(line->phoneId())) {
        near.remove(line->phoneId());
        if (asked == line->phoneId()) { asked.clear(); emit askingChanged(); }
        emit guestsChanged();
    }
    if (live == line) { live = nullptr; round = 0; emit connectedChanged(); }
    line->deleteLater();
    if (!turn.isActive()) turn.start(1'200);
}

void Link::ask(const QString &phone) {
    if (!near.contains(phone) || asked == phone) return;
    cancel();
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
    LinkLine *line = live;
    setPaired({}, {});
    if (line) { line->send({{"t", "forget"}}); line->close(); }
}
