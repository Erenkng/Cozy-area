#pragma once
#include <QObject>
#include <QString>
#include <atomic>
#include <condition_variable>
#include <deque>
#include <memory>
#include <mutex>
#include <thread>
#include <vector>

class Speaker;

struct Track { qint64 item = 0; QString path; };

/**
 * Ses motoru: dosyayı ayrı bir iş parçacığında açar, halkaya koyar, ses kartı oradan çeker. Sıradaki şarkı önceden
 * açılır, araya boşluk girmez. Ara, sar ve duraklat birkaç milisaniyede erir, çıtlamaz. İşaretler arayüzün iş
 * parçacığında gelir.
 */
class Engine : public QObject {
    Q_OBJECT
public:
    /** [silent] ses kartı olmadan, gerçek hızda çalar; denemelerde ve kartsız makinede. */
    explicit Engine(bool silent = false, QObject *parent = nullptr);
    ~Engine() override;

    void load(const Track &track, qint64 fromMs, bool play);
    /** Sıradaki; boş yolla yok. Çalana dokunmaz. */
    void setNext(const Track &track);
    void seek(qint64 ms);
    void setPlaying(bool on);
    void setVolume(float volume) { wantedVolume = volume; }
    void stop();

    bool playing() const { return on; }
    /** Kulağa varan yer. */
    qint64 positionMs() const;
    int rate() const { return outRate; }

    /** Ses kartının çektiği yer; yalnız [Speaker] çağırır. */
    void pull(float *out, int frames);

signals:
    /** Sıradaki şarkı duyulmaya başladı. */
    void moved(qint64 item);
    /** Son şarkı bitti. */
    void ended();
    void failed(qint64 item);

private:
    struct Mark { Track track; qint64 at; qint64 startMs; };
    void run();
    void flush();
    qint64 queued() const { return written - taken; }

    int outRate = 48'000;
    std::unique_ptr<Speaker> speaker;
    mutable std::mutex lock;
    std::condition_variable wake;
    std::vector<float> ring;
    /** Halkaya yazılan ve halkadan çekilen kare sayısı. */
    qint64 written = 0, taken = 0;
    /** Hangi kareden sonra hangi şarkı. */
    std::deque<Mark> marks;
    Track now, next;
    qint64 wantedMs = 0;
    /** İstekler numaralıdır: eski istekten kalan ses halkaya giremez. */
    quint64 turn = 0;
    bool nextChanged = false, cut = false, over = false, quit = false;
    std::atomic_bool on{false};
    std::atomic<float> wantedVolume{1.f};
    float gain = 0.f;
    /** Atlayınca eski sesin eriyen kuyruğu. */
    std::vector<float> tail;
    size_t tailAt = 0;
    qint64 heardItem = 0;
    std::thread reader;
};
