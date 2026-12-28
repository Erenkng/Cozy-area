#pragma once
#include <QByteArray>
#include <QHash>
#include <QString>
#include <memory>

struct AVFormatContext;

/** Dosyanın etiketleri ve sesinin gerçek biçimi. */
struct MediaInfo {
    QHash<QString, QString> tags;
    QByteArray cover;
    qint64 durationMs = 0;
    QString codec;
    int bitrate = 0, rate = 0, bits = 0;
    QString tag(std::initializer_list<const char *> names) const;
    /** "FLAC 24 bit / 96 kHz", "MP3 320 kbps". */
    QString label() const;
    static std::unique_ptr<MediaInfo> read(const QString &path);
    static bool plays(const QString &fileName);
};

/** Ses dosyasını iki kanallı kayan noktalı örneklere açar. Tek iş parçacığında kullanılır. */
class Decoder {
public:
    Decoder();
    ~Decoder();
    bool open(const QString &path, int rate);
    /** En çok [frames] kare; bitince 0, bozuk yer atlanır. */
    int read(float *out, int frames);
    bool seek(qint64 ms);
    qint64 durationMs() const;

private:
    bool fill();
    struct Parts;
    std::unique_ptr<Parts> d;
};
