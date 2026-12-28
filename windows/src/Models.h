#pragma once
#include "Library.h"
#include "Queue.h"
#include <QAbstractListModel>
#include <QSet>
#include <functional>

/** Bir listenin satırları: süzülmüş, sıralanmış şarkılar ve seçim. Şarkıların kendisi [App] içindedir. */
class SongModel : public QAbstractListModel {
    Q_OBJECT
    Q_PROPERTY(int count READ count NOTIFY changed)
    Q_PROPERTY(QString length READ length NOTIFY changed)
    Q_PROPERTY(int selected READ selected NOTIFY selectionChanged)
    Q_PROPERTY(QString sortKey READ sortKey NOTIFY changed)
    Q_PROPERTY(bool descending READ descending NOTIFY changed)
public:
    enum Role { IdRole = Qt::UserRole, TitleRole, ArtistRole, AlbumRole, CoverRole, TimeRole, AddedRole, PlaysRole, LikedRole, MissingRole, AwayRole, SelectedRole };
    using QAbstractListModel::QAbstractListModel;

    int rowCount(const QModelIndex & = {}) const override { return int(rows.size()); }
    QVariant data(const QModelIndex &index, int role) const override;
    QHash<int, QByteArray> roleNames() const override;

    void setSource(const QHash<qint64, Song> *all) { this->all = all; }
    /** Çalma listesinin kendi sırası. */
    void setLists(std::function<QList<qint64>(qint64)> order) { this->order = std::move(order); }
    /** [kind]: songs, liked, album, artist, folder, list. */
    void show(const QString &kind, const QString &key, const QString &search);
    void refresh();
    /** Yalnız şarkının satırı değişti (beğeni, sayı). */
    void touch(qint64 id);
    QList<qint64> ids() const { return rows; }
    QList<qint64> chosen() const;

    int count() const { return int(rows.size()); }
    QString length() const;
    int selected() const { return int(marks.size()); }
    QString sortKey() const { return key_; }
    bool descending() const { return down; }

    Q_INVOKABLE void sortBy(const QString &key);
    /** Tıklama: [ctrl] ekler çıkarır, [shift] aralığı seçer. */
    Q_INVOKABLE void pick(int row, bool ctrl, bool shift);
    Q_INVOKABLE void pickAll();
    Q_INVOKABLE void clearPicks();
    Q_INVOKABLE qint64 idAt(int row) const { return row >= 0 && row < rows.size() ? rows[row] : 0; }
    Q_INVOKABLE bool isPicked(int row) const { return marks.contains(idAt(row)); }

signals:
    void changed();
    void selectionChanged();

private:
    void rebuild(bool keepPicks);
    void paint();
    const QHash<qint64, Song> *all = nullptr;
    std::function<QList<qint64>(qint64)> order;
    QList<qint64> rows;
    QSet<qint64> marks;
    int anchor = 0;
    QString kind = QStringLiteral("songs"), key, search, key_ = QStringLiteral("added");
    bool down = true;
};

/** Albümler, sanatçılar ya da klasörler. */
class GroupModel : public QAbstractListModel {
    Q_OBJECT
    Q_PROPERTY(int count READ count NOTIFY changed)
public:
    struct Group { QString key, title, detail, cover; int songs = 0; };
    using QAbstractListModel::QAbstractListModel;
    int rowCount(const QModelIndex & = {}) const override { return int(groups.size()); }
    QVariant data(const QModelIndex &index, int role) const override;
    QHash<int, QByteArray> roleNames() const override { return {{Qt::UserRole, "key"}, {Qt::UserRole + 1, "title"}, {Qt::UserRole + 2, "detail"}, {Qt::UserRole + 3, "cover"}, {Qt::UserRole + 4, "songs"}}; }
    void build(const QHash<qint64, Song> &songs, const QString &kind, const QString &search);
    void buildLists(const QList<struct SongList> &lists, const QHash<qint64, Song> &songs, const QString &search);
    int count() const { return int(groups.size()); }
    static QString albumKey(const Song &song) { return song.album + QChar(0x1F) + song.folder; }
signals:
    void changed();
private:
    QList<Group> groups;
};

/** Çalandan sonrakiler ve kaçta çalacakları. */
class QueueModel : public QAbstractListModel {
    Q_OBJECT
    Q_PROPERTY(int count READ count NOTIFY changed)
public:
    using QAbstractListModel::QAbstractListModel;
    struct Row { qint64 item, song; bool added; QString at; };
    int rowCount(const QModelIndex & = {}) const override { return int(rows.size()); }
    QVariant data(const QModelIndex &index, int role) const override;
    QHash<int, QByteArray> roleNames() const override { return {{Qt::UserRole, "item"}, {Qt::UserRole + 1, "title"}, {Qt::UserRole + 2, "artist"}, {Qt::UserRole + 3, "cover"}, {Qt::UserRole + 4, "at"}, {Qt::UserRole + 5, "added"}, {Qt::UserRole + 6, "time"}}; }
    void set(const QList<Row> &fresh, const QHash<qint64, Song> *all);
    int count() const { return int(rows.size()); }
signals:
    void changed();
private:
    QList<Row> rows;
    const QHash<qint64, Song> *all = nullptr;
};
