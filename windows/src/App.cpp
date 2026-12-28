#include "App.h"
#include "Secure.h"
#include "Text.h"
#include <QUuid>
#include <algorithm>
#include <QClipboard>
#include <QDateTime>
#include <QDir>
#include <QFile>
#include <QFileInfo>
#include <QGuiApplication>
#include <QImage>
#include <QJsonArray>
#include <QJsonDocument>
#include <QJsonObject>
#include <QLocale>
#include <QPointer>
#include <QProcess>
#include <QDesktopServices>
#include <QStandardPaths>
#include <QThreadPool>
#include <QtConcurrentRun>
#ifdef Q_OS_WIN
#include <windows.h>
#endif

App::App(const QString &dir, bool silent, QObject *parent) : QObject(parent), library(dir), shelf(library), waves(dir + QStringLiteral("/dalga")), engine(silent) {
    songModel.setSource(&all);
    songModel.setLists([this](qint64 id) { return shelf.songsOf(id); });
    connect(&engine, &Engine::moved, this, [this](qint64 item) {
        for (int i = 0; i < state.items.size(); i++) if (state.items[i].id == item) { state.at = i; failures = 0; songMoved(); queueMoved(); break; }
    });
    connect(&engine, &Engine::ended, this, [this] {
        // Sıradaki geç hazırlandıysa oradan sürer, yoksa durur.
        if (const int to = QueueRules::following(state); to >= 0) { state.at = to; playCurrent(); } else { engine.load({state.current() ? state.current()->id : 0, now() ? now()->path : QString()}, 0, false); emit playingChanged(); tick(); }
    });
    connect(&engine, &Engine::failed, this, [this](qint64 item) {
        const auto *current = state.current();
        QString name;
        for (const auto &one : state.items) if (one.id == item) name = all.value(one.songId).title;
        emit said(QStringLiteral("“%1” çalınamadı").arg(name));
        if (!current) return;
        // Art arda beş dosya açılmazsa durulur; bütün sıra sessizce akıp gitmesin.
        if (current->id == item) {
            if (++failures < 5 && state.at + 1 < state.items.size()) { state.at++; playCurrent(); } else emit playingChanged();
        } else { state = rules.remove(state, item); queueMoved(); }
    });
    clockTimer.setInterval(33);
    connect(&clockTimer, &QTimer::timeout, this, &App::tick);
    saveTimer.setInterval(5'000);
    connect(&saveTimer, &QTimer::timeout, this, &App::saveQueue);
}

App::~App() {
    saveQueue();
    stop = true;
    if (waveStop) *waveStop = true;
    QThreadPool::globalInstance()->waitForDone();
}

bool App::start() {
    if (!library.open()) return false;
    shelf.load();
    if (library.setting(QStringLiteral("folders"), QStringLiteral("?")) == QLatin1String("?")) {
        const QString music = QStandardPaths::writableLocation(QStandardPaths::MusicLocation);
        library.setFolders(music.isEmpty() || !QDir(music).exists() ? QStringList() : QStringList{music});
    }
    loud = library.setting(QStringLiteral("volume"), QStringLiteral("0.8")).toDouble();
    engine.setVolume(float(loud));
    reload();
    restoreQueue();
    clockTimer.start();
    saveTimer.start();
    rescan();
    startLink();
    return true;
}

bool App::motion() const {
#ifdef Q_OS_WIN
    BOOL on = TRUE;
    SystemParametersInfoW(SPI_GETCLIENTAREAANIMATION, 0, &on, 0);
    return on;
#else
    return true;
#endif
}

QString App::coverDir() const { return QUrl::fromLocalFile(library.coverDir()).toString() + u'/'; }

void App::reload() {
    all.clear();
    const QStringList roots = library.folders();
    // Listeden çıkarılan klasörün şarkıları görünmez ama kaydı durur; klasör geri eklenince beğenileriyle döner.
    for (const Song &s : library.songs()) if (!s.missing || std::any_of(roots.begin(), roots.end(), [&](const QString &root) { return s.path.startsWith(root + u'/'); })) all.insert(s.id, s);
    here = int(all.size());
    for (const qint64 id : shelf.match(all)) { library.setLiked(id, true); if (all.contains(id)) all[id].liked = true; }
    for (const Song &s : shelf.away()) all.insert(s.id, s);
    songModel.refresh();
    if (groupKind == QLatin1String("list")) groupModel.buildLists(shelf.lists(), all, groupSearch); else if (!groupKind.isEmpty()) groupModel.build(all, groupKind, groupSearch);
    emit listsChanged();
    emit libraryChanged();
    emit songChanged();
    showQueue();
}

QList<QueueSong> App::known(const QList<qint64> &ids) const {
    const qint64 recent = QDateTime::currentMSecsSinceEpoch() - 3 * 60 * 60'000;
    QList<QueueSong> out;
    for (const qint64 id : ids) if (const auto it = all.constFind(id); it != all.cend()) out += QueueSong{id, it->artist, it->missing, it->lastPlayed > recent};
    return out;
}

void App::begin(const QList<qint64> &ids, std::optional<qint64> tapped, bool shuffled) {
    if (ids.isEmpty()) return;
    state = rules.play(state, known(ids), tapped, QStringLiteral("list"), shuffled);
    failures = 0;
    playCurrent();
}

void App::playCurrent(qint64 fromMs, bool on) {
    const Song *song = now();
    if (!song) return;
    engine.load({state.current()->id, song->path}, fromMs, on);
    songMoved();
    queueMoved();
    emit playingChanged();
}

void App::queueMoved() {
    const int to = QueueRules::following(state);
    if (to < 0) engine.setNext({});
    else if (to == state.at) {
        // Aynı şarkı yeniden: motor sıradakini kimliğinden tanır, bu yüzden bitince baştan yüklenir.
        engine.setNext({});
    } else engine.setNext({state.items[to].id, all.value(state.items[to].songId).path});
    showQueue();
}

void App::songMoved() {
    counted = false;
    heardMs = 0;
    lastMs = engine.positionMs();
    lineNow = -1;
    wave.clear();
    words = {};
    lines.clear();
    if (waveStop) *waveStop = true;
    const Song *song = now();
    if (song) {
        const auto halt = waveStop = std::make_shared<std::atomic_bool>(false);
        const Song s = *song;
        const QString art = s.cover.isEmpty() ? QString() : library.coverDir() + u'/' + s.cover + QStringLiteral(".jpg");
        const auto still = [this, id = state.current()->id] { return state.current() && state.current()->id == id; };
        QtConcurrent::run([art] { return Tone::of(QImage(art)); }).then(this, [this, still](Tone t) { if (still()) { tone = t; emit toneChanged(); } });
        QtConcurrent::run([path = s.path] { return Lyrics::parse(Library::lyricsOf(path)); }).then(this, [this, still](Lyrics l) {
            if (!still()) return;
            words = l;
            lines.clear();
            for (const auto &line : words.lines) {
                QVariantList parts;
                for (const auto &w : line.words) parts += QVariantMap{{"ms", w.ms}, {"text", w.text}};
                lines += QVariantMap{{"ms", line.ms}, {"text", line.text}, {"translation", line.translation}, {"words", parts}};
            }
            lineNow = words.at(position());
            emit lyricsChanged();
            emit lineChanged();
        });
        QtConcurrent::run([this, s, halt] { return waves.of(s.id, s.path, *halt); }).then(this, [this, still](QList<float> p) { if (still()) { wave = p; emit peaksChanged(); } });
    }
    emit songChanged();
    emit peaksChanged();
    emit lyricsChanged();
    emit lineChanged();
    emit positionChanged();
}

void App::tick() {
    const Song *song = now();
    if (!song) return;
    const qint64 at = position();
    if (const int line = words.at(at); line != lineNow) { lineNow = line; emit lineChanged(); }
    if (playing()) {
        const qint64 step = at - lastMs;
        if (step > 0 && step < 1'500) heardMs += step;
        // Yarısı ya da dört dakikası dinlenince bir dinleme sayılır.
        if (!counted && heardMs > qMin<qint64>(song->durationMs / 2, 240'000) && song->durationMs > 0) {
            counted = true;
            const qint64 id = song->id, when = QDateTime::currentMSecsSinceEpoch();
            library.addPlay(id, when);
            all[id].plays++;
            all[id].lastPlayed = when;
            songModel.touch(id);
        }
    }
    if (at != lastMs) emit positionChanged();
    lastMs = at;
}

bool App::translated() const { for (const auto &line : words.lines) if (!line.translation.isEmpty()) return true; return false; }

void App::setVolume(double v) {
    v = qBound(0.0, v, 1.0);
    if (qFuzzyCompare(1 + v, 1 + loud)) return;
    loud = v;
    engine.setVolume(float(v));
    emit volumeChanged();
}

void App::play(int row) { if (const qint64 id = songModel.idAt(row); id < 0) emit said(QStringLiteral("Bu şarkı telefonunda, bilgisayarda dosyası yok")); else if (id) begin(songModel.ids(), id, state.shuffle); }
void App::playAll(bool shuffled) {
    const auto ids = songModel.ids();
    if (ids.isEmpty()) return;
    if (shuffled) begin(ids, {}, true); else begin(ids, {}, false);
}
void App::playGroup(const QString &kind, const QString &key) {
    SongModel one;
    one.setSource(&all);
    one.setLists([this](qint64 id) { return shelf.songsOf(id); });
    one.show(kind, key, {});
    begin(one.ids(), {}, false);
}
void App::playPicked() { begin(songModel.chosen(), {}, false); }
void App::addPicked() {
    auto ids = songModel.chosen();
    ids.removeIf([](qint64 id) { return id < 0; });
    if (ids.isEmpty()) return;
    for (const qint64 id : ids) state = rules.add(state, id);
    if (!now() || engine.positionMs() == 0) { if (state.items.size() == ids.size()) playCurrent(0, false); }
    queueMoved();
    emit said(QStringLiteral("%1 şarkı sıraya eklendi").arg(ids.size()));
}
void App::addToQueue(qint64 song) {
    if (song < 0) return;
    const bool empty = state.items.isEmpty();
    state = rules.add(state, song);
    if (empty) playCurrent(0, false); else queueMoved();
    emit said(QStringLiteral("Sıraya eklendi"));
}

void App::toggle() {
    if (!state.current()) { playAll(false); return; }
    engine.setPlaying(!engine.playing());
    lastMs = engine.positionMs();
    emit playingChanged();
    showQueue();
}

void App::next() {
    if (!state.current()) return;
    if (state.at + 1 < state.items.size()) state.at++; else if (state.repeat == RepeatMode::All) state.at = 0; else return;
    playCurrent();
}
void App::previous() {
    if (!state.current()) return;
    // Şarkı ilerlemişse başa döner.
    if (engine.positionMs() > 4'000 || state.at == 0) { seek(0); return; }
    state.at--;
    playCurrent();
}
void App::seek(qint64 ms) {
    if (!now()) return;
    ms = qBound<qint64>(0, ms, qMax<qint64>(0, duration() - 300));
    engine.seek(ms);
    lastMs = ms;
    lineNow = words.at(ms);
    emit lineChanged();
    emit positionChanged();
    showQueue();
}

void App::toggleShuffle() {
    QList<qint64> ids;
    for (const auto &item : state.items) ids += item.songId;
    state = rules.setShuffle(state, !state.shuffle, known(ids));
    queueMoved();
}
void App::cycleRepeat() { state.repeat = RepeatMode((int(state.repeat) + 1) % 3); queueMoved(); }

void App::toggleLike(qint64 song) {
    const auto it = all.find(song);
    if (it == all.end()) return;
    it->liked = !it->liked;
    if (song > 0) library.setLiked(song, it->liked); else shelf.like(song, it->liked);
    songModel.touch(song);
    if (song == songId()) emit songChanged();
    if (link) link->send({{"t", "want"}});
}

void App::jumpTo(qint64 item) { for (int i = 0; i < state.items.size(); i++) if (state.items[i].id == item) { state.at = i; playCurrent(); return; } }
void App::moveInQueue(int from, int to) { state = rules.move(state, state.at + 1 + from, state.at + 1 + to); queueMoved(); }
void App::dropFromQueue(qint64 item) { if (state.current() && state.current()->id != item) { state = rules.remove(state, item); queueMoved(); } }

void App::showQueue() {
    QList<QueueModel::Row> rows;
    QDateTime at = QDateTime::currentDateTime().addMSecs(qMax<qint64>(0, duration() - engine.positionMs()));
    for (int i = state.at + 1; i < state.items.size() && rows.size() < 500; i++) {
        const auto it = all.constFind(state.items[i].songId);
        if (it == all.cend()) continue;
        rows += {state.items[i].id, it->id, state.items[i].origin == Origin::User, at.toString(QStringLiteral("HH:mm"))};
        at = at.addMSecs(it->durationMs);
    }
    queueModel.set(rows, &all);
    emit queueChanged();
}

static qint64 leftMs(const QueueState &state, const QHash<qint64, Song> &all, qint64 now) {
    qint64 ms = now;
    for (int i = state.at + 1; i < state.items.size(); i++) if (const auto it = all.constFind(state.items[i].songId); it != all.cend()) ms += it->durationMs;
    return ms;
}
QString App::endsAt() const { return QDateTime::currentDateTime().addMSecs(leftMs(state, all, duration() - position())).toString(QStringLiteral("HH:mm")); }
QString App::queueLength() const {
    const qint64 minutes = (leftMs(state, all, duration() - position()) + 30'000) / 60'000;
    const auto time = minutes < 60 ? QStringLiteral("%1 dk").arg(minutes) : QStringLiteral("%1 sa %2 dk").arg(minutes / 60).arg(minutes % 60);
    return QStringLiteral("Sırada %1 şarkı · %2").arg(qMax<qsizetype>(0, state.items.size() - state.at - 1)).arg(time);
}

void App::saveQueue() {
    if (!state.current()) return;
    QJsonArray items;
    for (const auto &i : state.items) items += QJsonArray{i.id, i.songId, int(i.origin), i.source};
    const QJsonObject o{{"items", items}, {"at", state.at}, {"shuffle", state.shuffle}, {"repeat", int(state.repeat)}, {"ms", engine.positionMs()}};
    library.set(QStringLiteral("queue"), QString::fromUtf8(QJsonDocument(o).toJson(QJsonDocument::Compact)));
    library.set(QStringLiteral("volume"), QString::number(loud));
}

void App::restoreQueue() {
    const auto o = QJsonDocument::fromJson(library.setting(QStringLiteral("queue")).toUtf8()).object();
    QueueState s;
    const int at = o["at"].toInt(-1);
    const auto items = o["items"].toArray();
    for (int i = 0; i < items.size(); i++) {
        const auto a = items[i].toArray();
        const qint64 song = a[1].toInteger();
        if (i == at) s.at = int(s.items.size());
        if (all.contains(song)) s.items += QueueItem{a[0].toInteger(), song, Origin(a[2].toInt()), a[3].toInt(-1)};
    }
    s.shuffle = o["shuffle"].toBool();
    s.repeat = RepeatMode(qBound(0, o["repeat"].toInt(), 2));
    if (!s.current()) return;
    state = s;
    // Açılışta kendiliğinden çalmaz, kalınan yerde bekler.
    playCurrent(o["ms"].toInteger(), false);
}

void App::show(const QString &kind, const QString &key, const QString &search) { songModel.show(kind, key, search); }
void App::showGroups(const QString &kind, const QString &search) {
    if (groupKind == kind && groupSearch == search && groupModel.count()) return;
    groupKind = kind;
    groupSearch = search;
    if (kind == QLatin1String("list")) groupModel.buildLists(shelf.lists(), all, search); else groupModel.build(all, kind, search);
}

void App::addFolder(const QUrl &folder) {
    const QString path = QDir::cleanPath(folder.toLocalFile());
    QStringList now = folders();
    if (path.isEmpty() || now.contains(path)) return;
    library.setFolders(now << path);
    emit foldersChanged();
    rescan();
}
void App::removeFolder(const QString &folder) {
    QStringList now = folders();
    now.removeAll(folder);
    library.setFolders(now);
    emit foldersChanged();
    rescan();
}

void App::rescan() {
    if (scanRunning) { scanAgain = true; return; }
    scanRunning = true;
    scanNote = QStringLiteral("Müziğin aranıyor");
    emit scanChanged();
    QPointer<App> self(this);
    const auto step = [self](int done, int whole) {
        QMetaObject::invokeMethod(qApp, [self, done, whole] {
            if (!self) return;
            self->scanNote = QStringLiteral("%1 / %2 dosyaya bakıldı").arg(QLocale(QLocale::Turkish).toString(done), QLocale(QLocale::Turkish).toString(whole));
            emit self->scanChanged();
            // İlk taramada şarkılar geldikçe görünür.
            if (done && done % 400 == 0) self->reload();
        });
    };
    QtConcurrent::run([this, roots = folders(), step] { return library.scan(roots, stop, step); }).then(this, [this](ScanResult r) {
        scanRunning = false;
        reload();
        QStringList parts;
        if (r.fresh) parts += QStringLiteral("%1 yeni şarkı").arg(r.fresh);
        if (r.missing) parts += QStringLiteral("%1 şarkının dosyası yerinde yok").arg(r.missing);
        if (r.unreadable) parts += QStringLiteral("%1 dosya okunamadı").arg(r.unreadable);
        scanNote = r.found ? QStringLiteral("%1 şarkı").arg(QLocale(QLocale::Turkish).toString(r.found)) : QStringLiteral("Bu klasörlerde müzik bulunamadı");
        emit scanChanged();
        if (!parts.isEmpty()) emit said(parts.join(QStringLiteral(", ")));
        if (scanAgain) { scanAgain = false; rescan(); }
    });
}

QVariantList App::lists() const {
    QVariantList out;
    for (const auto &one : shelf.lists()) out += QVariantMap{{"id", one.id}, {"name", one.name}, {"count", int(one.songs.size())}};
    std::sort(out.begin(), out.end(), [](const QVariant &a, const QVariant &b) { return QString::localeAwareCompare(a.toMap()["name"].toString(), b.toMap()["name"].toString()) < 0; });
    return out;
}
void App::listsTouched(bool tell) {
    songModel.refresh();
    if (groupKind == QLatin1String("list")) groupModel.buildLists(shelf.lists(), all, groupSearch);
    emit listsChanged();
    if (tell && link) link->send({{"t", "want"}});
}
qint64 App::newList(const QString &name, qint64 song, bool withSongs) {
    if (name.trimmed().isEmpty()) return 0;
    const qint64 id = shelf.create(name.trimmed().left(200), withSongs ? picked(song) : QList<qint64>());
    listsTouched();
    if (withSongs) emit said(QStringLiteral("“%1” açıldı").arg(name.trimmed()));
    return id;
}
void App::addToList(qint64 list, qint64 song) {
    const int n = shelf.add(list, picked(song));
    const auto *one = shelf.list(list);
    if (!one) return;
    emit said(n ? QStringLiteral("%1 şarkı “%2” listesine eklendi").arg(n).arg(one->name) : QStringLiteral("Zaten “%1” listesinde").arg(one->name));
    if (n) listsTouched();
}
void App::takeFromList(qint64 list, qint64 song) { shelf.take(list, picked(song)); songModel.clearPicks(); listsTouched(); }
void App::moveInList(qint64 list, qint64 song, int by) { shelf.move(list, song, by); listsTouched(); }
void App::renameList(qint64 list, const QString &name) { shelf.rename(list, name); listsTouched(); }
void App::deleteList(qint64 list) { shelf.drop(list); listsTouched(); }

static QString picture(const QByteArray &jpeg) { return jpeg.isEmpty() ? QString() : QStringLiteral("data:image/jpeg;base64,") + QString::fromLatin1(jpeg.toBase64()); }
static QColor ink(int argb) { QColor c = QColor::fromRgba(QRgb(argb)); c.setAlpha(255); return argb ? c : QColor(0x7F, 0xB2, 0xFF); }

void App::startLink() {
    QString id = library.setting(QStringLiteral("link_id"));
    if (id.isEmpty()) library.set(QStringLiteral("link_id"), id = QUuid::createUuid().toString(QUuid::WithoutBraces));
    const int port = qEnvironmentVariableIntValue("MUZIK_KAPI");
    link = std::make_unique<Link>(id, QSysInfo::machineHostName().isEmpty() ? QStringLiteral("Windows") : QSysInfo::machineHostName().left(40), nullptr, port > 0 ? quint16(port) : Link::PORT);
    connect(link.get(), &Link::guestsChanged, this, &App::guestsChanged);
    connect(link.get(), &Link::askingChanged, this, &App::askingChanged);
    connect(link.get(), &Link::refused, this, [this] { emit said(QStringLiteral("Telefonda reddedildi")); });
    connect(link.get(), &Link::connectedChanged, this, &App::phoneChanged);
    connect(link.get(), &Link::heard, this, &App::phoneSaid);
    connect(link.get(), &Link::paired, this, [this](const QString &phone, const QByteArray &secret) {
        // Yeni telefon: eski ortak hal onunla ilgili değil.
        if (phone != library.setting(QStringLiteral("link_phone"))) shelf.part();
        library.set(QStringLiteral("link_phone"), phone);
        library.set(QStringLiteral("link_secret"), QString::fromLatin1(Secure::lock(secret).toBase64()));
        library.set(QStringLiteral("link_at"), {});
        linkedNow = true;
    });
    connect(link.get(), &Link::seen, this, [this](const Link::Guest &guest) {
        const QJsonObject card{{"name", guest.name.isEmpty() ? guest.phone : guest.name}, {"color", guest.color}, {"photo", QString::fromLatin1(guest.photo.toBase64())}};
        library.set(QStringLiteral("link_card"), QString::fromUtf8(QJsonDocument(card).toJson(QJsonDocument::Compact)));
        emit phoneChanged();
        if (linkedNow) { linkedNow = false; emit linked(); }
    });
    connect(link.get(), &Link::forgotten, this, [this] { forgetPhone(); emit said(QStringLiteral("Bağ telefonda kaldırıldı")); });
    link->setPaired(library.setting(QStringLiteral("link_phone")), Secure::unlock(QByteArray::fromBase64(library.setting(QStringLiteral("link_secret")).toLatin1())));
}

QVariantMap App::phone() const {
    if (library.setting(QStringLiteral("link_phone")).isEmpty()) return {};
    const auto card = QJsonDocument::fromJson(library.setting(QStringLiteral("link_card")).toUtf8()).object();
    const qint64 at = library.setting(QStringLiteral("link_at")).toLongLong();
    const QDateTime when = QDateTime::fromMSecsSinceEpoch(at);
    return {{"name", card["name"].toString()}, {"color", ink(card["color"].toInt())}, {"photo", picture(QByteArray::fromBase64(card["photo"].toString().toLatin1()))}, {"connected", link && link->connected()},
            {"at", at ? when.date() == QDate::currentDate() ? when.toString(QStringLiteral("HH:mm")) : QLocale(QLocale::Turkish).toString(when, QStringLiteral("d MMMM HH:mm")) : QString()}};
}
QVariantList App::guests() const {
    QVariantList out;
    if (link) for (const auto &g : link->guests()) out += QVariantMap{{"id", g.id}, {"name", g.name}, {"model", g.phone}, {"color", ink(g.color)}, {"photo", picture(g.photo)}};
    return out;
}
void App::findPhones(bool on) { if (link) link->setOpen(on); }
void App::forgetPhone() {
    if (link) link->forget();
    for (const char *key : {"link_phone", "link_secret", "link_card", "link_at"}) library.set(QLatin1String(key), {});
    shelf.part();
    emit phoneChanged();
}
void App::syncNow() { if (link) link->send({{"t", "want"}}); }

void App::phoneSaid(const QJsonObject &message) {
    const QString type = message["t"].toString();
    bool synced = false;
    if (type == QLatin1String("state")) {
        QSet<qint64> liked;
        for (const Song &s : library.songs()) if (s.liked) liked.insert(s.id);
        const auto met = shelf.meet(message, liked);
        for (auto it = met.likes.cbegin(); it != met.likes.cend(); ++it) library.setLiked(it.key(), it.value());
        if (!met.answer.isEmpty()) link->send(met.answer);
        if (met.changed || !met.likes.isEmpty()) reload();
        synced = met.done;
    } else if (type == QLatin1String("did")) synced = shelf.did(message);
    if (!synced) return;
    link->send({{"t", "synced"}});
    library.set(QStringLiteral("link_at"), QString::number(QDateTime::currentMSecsSinceEpoch()));
    emit phoneChanged();
}

QString App::clock(qint64 ms) const { return Text::clock(ms); }

void App::showFile(qint64 song) const {
    const QString path = all.value(song).path;
    if (path.isEmpty()) return;
#ifdef Q_OS_WIN
    QProcess explorer;
    explorer.setProgram(QStringLiteral("explorer.exe"));
    explorer.setNativeArguments(QStringLiteral("/select,\"%1\"").arg(QDir::toNativeSeparators(path)));
    explorer.startDetached();
#else
    QDesktopServices::openUrl(QUrl::fromLocalFile(QFileInfo(path).absolutePath()));
#endif
}
void App::copyName(qint64 song) const { const Song s = all.value(song); QGuiApplication::clipboard()->setText(s.artist.isEmpty() ? s.title : s.artist + QStringLiteral(" - ") + s.title); }
QVariantMap App::info(qint64 song) const {
    const Song s = all.value(song);
    return {{"title", s.title}, {"artist", s.artist}, {"album", s.album}, {"albumKey", s.album.isEmpty() ? QString() : GroupModel::albumKey(s)}, {"format", s.format}, {"path", QDir::toNativeSeparators(s.path)}, {"liked", s.liked}, {"missing", s.missing}, {"away", s.away}, {"plays", s.plays}, {"time", Text::clock(s.durationMs)}};
}
