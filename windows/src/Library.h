#pragma once
#include <QHash>
#include <QList>
#include <QObject>
#include <QSqlDatabase>
#include <QString>
#include <atomic>
#include <functional>
#include <optional>

struct Song {
    qint64 id = 0;
    QString path, folder, title, artist, album, format, cover;
    int track = 0, disc = 0, year = 0, plays = 0;
    qint64 durationMs = 0, added = 0, lastPlayed = 0;
    bool liked = false, missing = false;
    /** Yalnız telefonda: bilgisayarda dosyası yok, kimliği eksi. */
    bool away = false;
    /** Aramada bakılan yazı ([Text::fold]). */
    QString folded;
};

/** Dosyayı taramanın sonucu. */
struct ScanResult { int found = 0, fresh = 0, missing = 0, unreadable = 0; bool stopped = false; };

/**
 * Kitaplık: SQLite'ta durur, müzik dosyasına dokunmaz. Tarama ayrı bir iş parçacığında, kendi bağlantısıyla yapılır.
 * Kaybolan dosyanın şarkısı silinmez, "eksik" olur; beğenisi ve sayısı dosya dönünce yerindedir.
 */
class Library {
public:
    explicit Library(const QString &dir);
    ~Library();
    bool open();

    QSqlDatabase handle() const { return db; }
    QList<Song> songs() const;
    void setLiked(qint64 id, bool liked);
    void addPlay(qint64 id, qint64 at);

    QStringList folders() const;
    void setFolders(const QStringList &folders);
    QString setting(const QString &key, const QString &otherwise = {}) const;
    void set(const QString &key, const QString &value);

    QString coverDir() const { return dir + QStringLiteral("/kapaklar"); }
    /** Herhangi bir iş parçacığında çalışır. [step]: bakılan ve toplam dosya. */
    ScanResult scan(const QStringList &roots, const std::atomic_bool &stop, const std::function<void(int, int)> &step) const;
    /** Dosyanın yanındaki .lrc, yoksa içindeki söz. */
    static QString lyricsOf(const QString &path);

private:
    static bool prepare(QSqlDatabase &db);
    QString dir, name;
    QSqlDatabase db;
};
