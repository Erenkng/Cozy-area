#pragma once
#include "Engine.h"
#include "Library.h"
#include "Lyrics.h"
#include "Models.h"
#include "Peaks.h"
#include "Queue.h"
#include "Tone.h"
#include <QObject>
#include <QTimer>
#include <QUrl>
#include <QVariant>
#include <QtQml/qqmlregistration.h>

/** Arayüzün gördüğü her şey: kitaplık, oynatıcı, sıra ve çalan şarkının dalgası, sözü, rengi. */
class App : public QObject {
    Q_OBJECT
    QML_ELEMENT
    QML_UNCREATABLE("Uygulama birdir")
    Q_PROPERTY(SongModel *songs READ songs CONSTANT)
    Q_PROPERTY(GroupModel *groups READ groups CONSTANT)
    Q_PROPERTY(QueueModel *queue READ queue CONSTANT)
    Q_PROPERTY(int total READ total NOTIFY libraryChanged)
    Q_PROPERTY(QStringList folders READ folders NOTIFY foldersChanged)
    Q_PROPERTY(bool scanning READ scanning NOTIFY scanChanged)
    Q_PROPERTY(QString scanText READ scanText NOTIFY scanChanged)

    Q_PROPERTY(bool hasSong READ hasSong NOTIFY songChanged)
    Q_PROPERTY(qint64 songId READ songId NOTIFY songChanged)
    Q_PROPERTY(QString title READ title NOTIFY songChanged)
    Q_PROPERTY(QString artist READ artist NOTIFY songChanged)
    Q_PROPERTY(QString format READ format NOTIFY songChanged)
    Q_PROPERTY(QString cover READ cover NOTIFY songChanged)
    Q_PROPERTY(QString coverDir READ coverDir CONSTANT)
    Q_PROPERTY(bool liked READ liked NOTIFY songChanged)
    Q_PROPERTY(qint64 duration READ duration NOTIFY songChanged)
    Q_PROPERTY(QColor ground READ ground NOTIFY toneChanged)
    Q_PROPERTY(QColor spine READ spine NOTIFY toneChanged)
    Q_PROPERTY(QColor accent READ accent NOTIFY toneChanged)
    Q_PROPERTY(QList<float> peaks READ peaks NOTIFY peaksChanged)
    Q_PROPERTY(QVariantList lyrics READ lyrics NOTIFY lyricsChanged)
    Q_PROPERTY(bool synced READ synced NOTIFY lyricsChanged)
    Q_PROPERTY(bool translated READ translated NOTIFY lyricsChanged)

    /** Windows ayarlarında "Animasyon efektleri" açık mı? */
    Q_PROPERTY(bool motion READ motion CONSTANT)
    Q_PROPERTY(bool playing READ playing NOTIFY playingChanged)
    Q_PROPERTY(qint64 position READ position NOTIFY positionChanged)
    Q_PROPERTY(int line READ line NOTIFY lineChanged)
    Q_PROPERTY(double volume READ volume WRITE setVolume NOTIFY volumeChanged)
    Q_PROPERTY(bool shuffle READ shuffle NOTIFY queueChanged)
    Q_PROPERTY(int repeat READ repeat NOTIFY queueChanged)
    Q_PROPERTY(QString endsAt READ endsAt NOTIFY queueChanged)
    Q_PROPERTY(QString queueLength READ queueLength NOTIFY queueChanged)
public:
    App(const QString &dir, bool silent, QObject *parent = nullptr);
    ~App() override;
    bool start();

    SongModel *songs() { return &songModel; }
    GroupModel *groups() { return &groupModel; }
    QueueModel *queue() { return &queueModel; }
    int total() const { return int(all.size()); }
    QStringList folders() const { return library.folders(); }
    bool scanning() const { return scanRunning; }
    QString scanText() const { return scanNote; }

    const Song *now() const { const auto *i = state.current(); if (!i) return nullptr; const auto it = all.constFind(i->songId); return it == all.cend() ? nullptr : &*it; }
    bool hasSong() const { return now(); }
    qint64 songId() const { return now() ? now()->id : 0; }
    QString title() const { return now() ? now()->title : QString(); }
    QString artist() const { return now() ? now()->artist : QString(); }
    QString format() const { return now() ? now()->format : QString(); }
    QString cover() const { return now() ? now()->cover : QString(); }
    QString coverDir() const;
    bool liked() const { return now() && now()->liked; }
    qint64 duration() const { return now() ? now()->durationMs : 0; }
    QColor ground() const { return tone.ground; }
    QColor spine() const { return tone.spine; }
    QColor accent() const { return tone.accent; }
    QList<float> peaks() const { return wave; }
    QVariantList lyrics() const { return lines; }
    bool synced() const { return words.synced; }
    bool translated() const;

    bool motion() const;
    bool playing() const { return engine.playing(); }
    qint64 position() const { return qMin(engine.positionMs(), duration()); }
    int line() const { return lineNow; }
    double volume() const { return loud; }
    void setVolume(double v);
    bool shuffle() const { return state.shuffle; }
    int repeat() const { return int(state.repeat); }
    QString endsAt() const;
    QString queueLength() const;

    Q_INVOKABLE void play(int row);
    Q_INVOKABLE void playAll(bool shuffled);
    Q_INVOKABLE void playGroup(const QString &kind, const QString &key);
    Q_INVOKABLE void playPicked();
    Q_INVOKABLE void addPicked();
    Q_INVOKABLE void addToQueue(qint64 song);
    Q_INVOKABLE void toggle();
    Q_INVOKABLE void next();
    Q_INVOKABLE void previous();
    Q_INVOKABLE void seek(qint64 ms);
    Q_INVOKABLE void toggleShuffle();
    Q_INVOKABLE void cycleRepeat();
    Q_INVOKABLE void toggleLike(qint64 song);
    Q_INVOKABLE void jumpTo(qint64 item);
    Q_INVOKABLE void moveInQueue(int from, int to);
    Q_INVOKABLE void dropFromQueue(qint64 item);
    Q_INVOKABLE void show(const QString &kind, const QString &key = {}, const QString &search = {});
    Q_INVOKABLE void showGroups(const QString &kind, const QString &search = {});
    Q_INVOKABLE void addFolder(const QUrl &folder);
    Q_INVOKABLE void removeFolder(const QString &folder);
    Q_INVOKABLE void rescan();
    Q_INVOKABLE QString clock(qint64 ms) const;
    Q_INVOKABLE QString setting(const QString &key, const QString &otherwise = {}) const { return library.setting(key, otherwise); }
    Q_INVOKABLE void set(const QString &key, const QString &value) { library.set(key, value); }
    Q_INVOKABLE void showFile(qint64 song) const;
    Q_INVOKABLE void copyName(qint64 song) const;
    Q_INVOKABLE QVariantMap info(qint64 song) const;

signals:
    void libraryChanged();
    void foldersChanged();
    void scanChanged();
    void songChanged();
    void toneChanged();
    void peaksChanged();
    void lyricsChanged();
    void playingChanged();
    void positionChanged();
    void lineChanged();
    void volumeChanged();
    void queueChanged();
    /** Altta kısa süre görünen bilgi. */
    void said(const QString &text);

private:
    void reload();
    void begin(const QList<qint64> &ids, std::optional<qint64> tapped, bool shuffled);
    /** Durum değişti: motorun sıradaki şarkısı ve ekran. */
    void queueMoved();
    void playCurrent(qint64 fromMs = 0, bool on = true);
    void songMoved();
    void showQueue();
    void saveQueue();
    void restoreQueue();
    void tick();
    QList<QueueSong> known(const QList<qint64> &ids) const;

    Library library;
    Peaks waves;
    Engine engine;
    QueueRules rules;
    QueueState state;
    QHash<qint64, Song> all;
    SongModel songModel;
    GroupModel groupModel;
    QueueModel queueModel;
    Tone tone;
    QList<float> wave;
    Lyrics words;
    QVariantList lines;
    QTimer clockTimer, saveTimer;
    std::atomic_bool stop{false}, stopWave{false};
    std::shared_ptr<std::atomic_bool> waveStop;
    bool scanRunning = false, scanAgain = false, counted = false;
    int failures = 0, lineNow = -1;
    qint64 heardMs = 0, lastMs = 0;
    double loud = 0.8;
    QString scanNote, groupKind, groupSearch;
};
