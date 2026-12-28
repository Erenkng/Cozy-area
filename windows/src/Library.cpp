#include "Library.h"
#include "Media.h"
#include "Text.h"
#include <QBuffer>
#include <QCryptographicHash>
#include <QDateTime>
#include <QDir>
#include <QDirIterator>
#include <QFileInfo>
#include <QImage>
#include <QImageReader>
#include <QSaveFile>
#include <QSet>
#include <QSqlError>
#include <QSqlQuery>
#include <QVariant>

Library::Library(const QString &dir) : dir(dir), name(QStringLiteral("kitaplik")) {}

Library::~Library() {
    db.close();
    db = {};
    QSqlDatabase::removeDatabase(name);
}

bool Library::prepare(QSqlDatabase &db) {
    if (!db.open()) return false;
    QSqlQuery q(db);
    for (const char *sql : {
             "PRAGMA journal_mode=WAL", "PRAGMA busy_timeout=8000", "PRAGMA synchronous=NORMAL",
             "CREATE TABLE IF NOT EXISTS songs(id INTEGER PRIMARY KEY, path TEXT NOT NULL UNIQUE, size INTEGER NOT NULL, modified INTEGER NOT NULL, title TEXT NOT NULL, artist TEXT NOT NULL DEFAULT '', album TEXT NOT NULL DEFAULT '', track INTEGER NOT NULL DEFAULT 0, disc INTEGER NOT NULL DEFAULT 0, year INTEGER NOT NULL DEFAULT 0, duration_ms INTEGER NOT NULL DEFAULT 0, format TEXT NOT NULL DEFAULT '', cover TEXT NOT NULL DEFAULT '', added INTEGER NOT NULL, plays INTEGER NOT NULL DEFAULT 0, last_played INTEGER NOT NULL DEFAULT 0, liked INTEGER NOT NULL DEFAULT 0, missing INTEGER NOT NULL DEFAULT 0)",
             "CREATE TABLE IF NOT EXISTS lists(id INTEGER PRIMARY KEY AUTOINCREMENT, phone INTEGER NOT NULL DEFAULT 0, name TEXT NOT NULL, songs TEXT NOT NULL DEFAULT '', created INTEGER NOT NULL)",
             "CREATE TABLE IF NOT EXISTS phone_songs(id INTEGER PRIMARY KEY, title TEXT NOT NULL, artist TEXT NOT NULL, album TEXT NOT NULL, duration_ms INTEGER NOT NULL, liked INTEGER NOT NULL DEFAULT 0)",
             "CREATE TABLE IF NOT EXISTS settings(key TEXT PRIMARY KEY, value TEXT NOT NULL)"})
        if (!q.exec(QLatin1String(sql))) return false;
    return true;
}

bool Library::open() {
    QDir().mkpath(coverDir());
    db = QSqlDatabase::addDatabase(QStringLiteral("QSQLITE"), name);
    db.setDatabaseName(dir + QStringLiteral("/muzik.db"));
    return prepare(db);
}

QList<Song> Library::songs() const {
    QList<Song> out;
    QSqlQuery q(db);
    q.setForwardOnly(true);
    q.exec(QStringLiteral("SELECT id,path,title,artist,album,format,cover,track,disc,year,plays,duration_ms,added,last_played,liked,missing FROM songs"));
    while (q.next()) {
        Song s;
        s.id = q.value(0).toLongLong(); s.path = q.value(1).toString();
        s.folder = s.path.left(s.path.lastIndexOf(u'/'));
        s.title = q.value(2).toString(); s.artist = q.value(3).toString(); s.album = q.value(4).toString();
        s.format = q.value(5).toString(); s.cover = q.value(6).toString();
        s.track = q.value(7).toInt(); s.disc = q.value(8).toInt(); s.year = q.value(9).toInt(); s.plays = q.value(10).toInt();
        s.durationMs = q.value(11).toLongLong(); s.added = q.value(12).toLongLong(); s.lastPlayed = q.value(13).toLongLong();
        s.liked = q.value(14).toBool(); s.missing = q.value(15).toBool();
        s.folded = Text::fold(s.title + u' ' + s.artist + u' ' + s.album);
        out += s;
    }
    return out;
}

void Library::setLiked(qint64 id, bool liked) {
    QSqlQuery q(db);
    q.prepare(QStringLiteral("UPDATE songs SET liked=? WHERE id=?"));
    q.addBindValue(int(liked)); q.addBindValue(id);
    q.exec();
}

void Library::addPlay(qint64 id, qint64 at) {
    QSqlQuery q(db);
    q.prepare(QStringLiteral("UPDATE songs SET plays=plays+1, last_played=? WHERE id=?"));
    q.addBindValue(at); q.addBindValue(id);
    q.exec();
}

QString Library::setting(const QString &key, const QString &otherwise) const {
    QSqlQuery q(db);
    q.prepare(QStringLiteral("SELECT value FROM settings WHERE key=?"));
    q.addBindValue(key);
    return q.exec() && q.next() ? q.value(0).toString() : otherwise;
}

void Library::set(const QString &key, const QString &value) {
    QSqlQuery q(db);
    q.prepare(QStringLiteral("INSERT INTO settings(key,value) VALUES(?,?) ON CONFLICT(key) DO UPDATE SET value=excluded.value"));
    q.addBindValue(key); q.addBindValue(value.isNull() ? QStringLiteral("") : value);
    q.exec();
}

QStringList Library::folders() const { return setting(QStringLiteral("folders")).split(u'\n', Qt::SkipEmptyParts); }
void Library::setFolders(const QStringList &folders) { set(QStringLiteral("folders"), folders.join(u'\n')); }

QString Library::lyricsOf(const QString &path) {
    const int dot = path.lastIndexOf(u'.');
    for (const char *kind : {".lrc", ".LRC", ".txt"}) {
        QFile beside(path.left(dot) + QLatin1String(kind));
        if (beside.size() > 0 && beside.size() < 500'000 && beside.open(QIODevice::ReadOnly)) {
            const QByteArray bytes = beside.readAll();
            QStringDecoder utf(QStringConverter::encodingForData(bytes).value_or(QStringConverter::Utf8));
            const QString text = utf(bytes);
            return utf.hasError() ? QString::fromLocal8Bit(bytes) : text;
        }
    }
    const auto info = MediaInfo::read(path);
    if (!info) return {};
    if (const QString text = info->tag({"syncedlyrics", "lyrics", "unsyncedlyrics", "unsynced lyrics"}); !text.isEmpty()) return text;
    // ID3'te anahtarın sonunda dil durur: "lyrics-tur".
    for (auto it = info->tags.begin(); it != info->tags.end(); ++it) if (it.key().startsWith(QLatin1String("lyrics-"))) return it.value();
    return {};
}

/** Kapağı en çok 720 piksel saklar; aynı kapak bir kez durur. */
static QString keepCover(const QByteArray &bytes, const QString &dir, QHash<QByteArray, QString> &known) {
    if (bytes.isEmpty()) return {};
    const QByteArray key = QCryptographicHash::hash(bytes, QCryptographicHash::Sha1).toHex().left(20);
    if (const auto it = known.constFind(key); it != known.cend()) return *it;
    const QString file = dir + u'/' + QString::fromLatin1(key) + QStringLiteral(".jpg");
    if (!QFileInfo::exists(file)) {
        QImage image = QImage::fromData(bytes);
        if (image.isNull()) return known[key] = QString();
        const int side = qMin(image.width(), image.height());
        image = image.copy((image.width() - side) / 2, (image.height() - side) / 2, side, side);
        if (side > 720) image = image.scaled(720, 720, Qt::KeepAspectRatio, Qt::SmoothTransformation);
        QSaveFile out(file);
        if (!out.open(QIODevice::WriteOnly) || !image.convertToFormat(QImage::Format_RGB32).save(&out, "JPG", 90) || !out.commit()) return {};
    }
    return known[key] = QString::fromLatin1(key);
}

/** Klasördeki kapak resmi; yalnız dosyanın içinde kapak yoksa. */
static QByteArray besideCover(const QString &folder) {
    static const QSet<QString> names{"cover", "folder", "front", "album", "kapak"};
    for (const auto &info : QDir(folder).entryInfoList({"*.jpg", "*.jpeg", "*.png", "*.webp"}, QDir::Files))
        if (names.contains(info.completeBaseName().toLower()) && info.size() < 20'000'000) if (QFile f(info.filePath()); f.open(QIODevice::ReadOnly)) return f.readAll();
    return {};
}

ScanResult Library::scan(const QStringList &roots, const std::atomic_bool &stop, const std::function<void(int, int)> &step) const {
    ScanResult result;
    const QString link = QStringLiteral("tarama");
    {
        QSqlDatabase own = QSqlDatabase::addDatabase(QStringLiteral("QSQLITE"), link);
        own.setDatabaseName(dir + QStringLiteral("/muzik.db"));
        if (!prepare(own)) return result;
        struct Known { qint64 id, size, modified; bool missing; };
        QHash<QString, Known> known;
        QSqlQuery q(own);
        q.exec(QStringLiteral("SELECT path,id,size,modified,missing FROM songs"));
        while (q.next()) known.insert(q.value(0).toString(), {q.value(1).toLongLong(), q.value(2).toLongLong(), q.value(3).toLongLong(), q.value(4).toBool()});
        QStringList reachable;
        QList<QFileInfo> files;
        QSet<QString> seen;
        for (const auto &root : roots) {
            if (!QFileInfo(root).isDir()) continue;
            reachable += QDir::cleanPath(root) + u'/';
            QDirIterator it(root, QDir::Files | QDir::Readable, QDirIterator::Subdirectories | QDirIterator::FollowSymlinks);
            while (it.hasNext() && !stop) { const QFileInfo info = it.nextFileInfo(); const QString path = QDir::cleanPath(info.absoluteFilePath()); if (MediaInfo::plays(info.fileName()) && !seen.contains(path)) { seen += path; files += info; } }
        }
        result.found = int(files.size());
        QHash<QByteArray, QString> covers;
        QHash<QString, QString> folderCovers;
        const qint64 now = QDateTime::currentMSecsSinceEpoch();
        QSqlQuery add(own), same(own);
        add.prepare(QStringLiteral("INSERT INTO songs(path,size,modified,title,artist,album,track,disc,year,duration_ms,format,cover,added) VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?) "
                                   "ON CONFLICT(path) DO UPDATE SET size=excluded.size,modified=excluded.modified,title=excluded.title,artist=excluded.artist,album=excluded.album,track=excluded.track,disc=excluded.disc,year=excluded.year,duration_ms=excluded.duration_ms,format=excluded.format,cover=excluded.cover,missing=0"));
        own.transaction();
        for (int i = 0; i < files.size(); i++) {
            if (stop) { result.stopped = true; break; }
            const QFileInfo &file = files[i];
            const QString path = QDir::cleanPath(file.absoluteFilePath());
            const qint64 modified = file.lastModified().toMSecsSinceEpoch();
            if (i % 20 == 0) step(i, int(files.size()));
            if (const auto it = known.constFind(path); it != known.cend() && it->size == file.size() && it->modified == modified) {
                if (it->missing) { same.prepare(QStringLiteral("UPDATE songs SET missing=0 WHERE id=?")); same.addBindValue(it->id); same.exec(); }
                continue;
            }
            const auto info = MediaInfo::read(path);
            if (!info) { result.unreadable++; continue; }
            const QString folder = file.absolutePath();
            const auto naming = Text::naming(info->tag({"title"}), info->tag({"artist", "album_artist"}), info->tag({"album"}), file.fileName(), QFileInfo(folder).fileName());
            QString cover = keepCover(info->cover, coverDir(), covers);
            if (cover.isEmpty()) {
                if (!folderCovers.contains(folder)) folderCovers.insert(folder, keepCover(besideCover(folder), coverDir(), covers));
                cover = folderCovers[folder];
            }
            const auto number = [&](std::initializer_list<const char *> names) { return info->tag(names).section(u'/', 0, 0).left(4).toInt(); };
            const QVariantList values{path, file.size(), modified, naming.title, naming.artist, naming.album, number({"track"}), number({"disc"}), number({"originaldate", "date", "year"}), info->durationMs, info->label(), cover, now};
            // Boş yazı NULL sayılmasın.
            for (int v = 0; v < values.size(); v++) add.bindValue(v, values[v].typeId() == QMetaType::QString && values[v].toString().isNull() ? QVariant(QStringLiteral("")) : values[v]);
            if (add.exec() && !known.contains(path)) result.fresh++;
            // Uzun ilk taramada yazılanlar arada görünsün ve kaybolmasın.
            if (result.fresh % 200 == 199) { own.commit(); own.transaction(); }
        }
        if (!result.stopped) {
            QSqlQuery gone(own);
            gone.prepare(QStringLiteral("UPDATE songs SET missing=1 WHERE id=?"));
            for (auto it = known.cbegin(); it != known.cend(); ++it) {
                if (it->missing || seen.contains(it.key())) continue;
                // Takılı olmayan diskteki şarkılar da çalınamaz, ama kaydı durur.
                gone.bindValue(0, it->id);
                gone.exec();
                result.missing++;
            }
        }
        own.commit();
        step(int(files.size()), int(files.size()));
        own.close();
    }
    QSqlDatabase::removeDatabase(link);
    return result;
}
