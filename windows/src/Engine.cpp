#include "Engine.h"
#include "Media.h"
#include <QAudioSink>
#include <QIODevice>
#include <QMediaDevices>
#include <QThread>
#include <algorithm>
#include <chrono>
#include <cmath>

/** Ses kartı; kart yoksa gerçek hızda çeken bir saat. Kendi iş parçacığında yaşar ki arayüz takılsa da ses takılmasın. */
class Speaker : public QIODevice {
public:
    Speaker(Engine *engine, bool silent) : engine(engine) {
        open(QIODevice::ReadOnly);
        if (!silent && !QMediaDevices::defaultAudioOutput().isNull()) {
            moveToThread(&thread);
            thread.setObjectName(QStringLiteral("ses"));
            thread.start(QThread::TimeCriticalPriority);
            QMetaObject::invokeMethod(this, [this] {
                devices = new QMediaDevices(this);
                connect(devices, &QMediaDevices::audioOutputsChanged, this, [this] { if (QMediaDevices::defaultAudioOutput().id() != device.id()) start(); });
                start();
            });
            real = true;
        } else ticker = std::thread([this] {
            std::vector<float> block(480 * 2);
            auto at = std::chrono::steady_clock::now();
            while (!quit) {
                at += std::chrono::microseconds(480 * 1'000'000LL / this->engine->rate());
                std::this_thread::sleep_until(at);
                this->engine->pull(block.data(), 480);
            }
        });
    }
    ~Speaker() override {
        quit = true;
        if (ticker.joinable()) ticker.join();
        if (real) {
            QMetaObject::invokeMethod(this, [this] { delete sink; sink = nullptr; delete devices; devices = nullptr; moveToThread(nullptr); }, Qt::BlockingQueuedConnection);
            thread.quit();
            thread.wait();
        }
    }
    static int preferredRate(bool silent) {
        const auto out = QMediaDevices::defaultAudioOutput();
        const int rate = silent || out.isNull() ? 48'000 : out.preferredFormat().sampleRate();
        return rate >= 32'000 && rate <= 192'000 ? rate : 48'000;
    }
    /** Karta verilmiş ama henüz duyulmamış kareler. */
    qint64 pending() const { return waiting; }
    bool isSequential() const override { return true; }
    qint64 bytesAvailable() const override { return 1 << 20; }

protected:
    qint64 readData(char *data, qint64 most) override {
        const int size = format.sampleFormat() == QAudioFormat::Float ? 8 : 4;
        const int frames = int(qMin<qint64>(most / size, 8192));
        block.resize(size_t(frames) * 2);
        engine->pull(block.data(), frames);
        if (size == 8) std::copy_n(block.data(), block.size(), reinterpret_cast<float *>(data));
        else std::transform(block.begin(), block.end(), reinterpret_cast<qint16 *>(data), [](float x) { return qint16(std::lround(std::clamp(x, -1.f, 1.f) * 32767)); });
        if (sink) waiting = qMax<qint64>(0, sink->bufferSize() - sink->bytesFree()) / size;
        return qint64(frames) * size;
    }
    qint64 writeData(const char *, qint64) override { return -1; }

private:
    void start() {
        delete sink;
        sink = nullptr;
        device = QMediaDevices::defaultAudioOutput();
        if (device.isNull()) return;
        format.setSampleRate(engine->rate());
        format.setChannelCount(2);
        format.setSampleFormat(QAudioFormat::Float);
        if (!device.isFormatSupported(format)) format.setSampleFormat(QAudioFormat::Int16);
        sink = new QAudioSink(device, format, this);
        sink->setBufferSize(format.bytesForDuration(80'000));
        sink->start(this);
    }
    Engine *engine;
    QThread thread;
    std::thread ticker;
    std::atomic_bool quit{false};
    std::atomic<qint64> waiting{0};
    bool real = false;
    QAudioSink *sink = nullptr;
    QMediaDevices *devices = nullptr;
    QAudioDevice device;
    QAudioFormat format;
    std::vector<float> block;
};

Engine::Engine(bool silent, QObject *parent) : QObject(parent) {
    outRate = Speaker::preferredRate(silent);
    ring.resize(size_t(outRate) * 2 * 2);
    speaker = std::make_unique<Speaker>(this, silent);
    reader = std::thread([this] { run(); });
}

Engine::~Engine() {
    { std::lock_guard hold(lock); quit = true; }
    wake.notify_all();
    reader.join();
    speaker.reset();
}

/** Halkayı boşaltır; içindeki ilk 15 ms erimek üzere ayrılır. Kilit tutulurken çağrılır. */
void Engine::flush() {
    const size_t size = ring.size() / 2;
    const int n = int(std::min<qint64>(queued(), outRate * 15 / 1000));
    tail.assign(size_t(n) * 2, 0.f);
    tailAt = 0;
    for (int i = 0; i < n; i++) {
        const float fade = gain * (1.f - float(i) / n);
        const size_t from = size_t((taken + i) % qint64(size)) * 2;
        tail[2 * i] = ring[from] * fade;
        tail[2 * i + 1] = ring[from + 1] * fade;
    }
    taken = written;
    marks.clear();
    gain = 0.f;
    over = false;
}

void Engine::load(const Track &track, qint64 fromMs, bool play) {
    {
        std::lock_guard hold(lock);
        flush();
        now = track;
        next = {};
        wantedMs = fromMs;
        heardItem = track.item;
        turn++;
        on = play;
    }
    wake.notify_all();
}

void Engine::setNext(const Track &track) {
    {
        std::lock_guard hold(lock);
        if (next.item == track.item && next.path == track.path) return;
        next = track;
        nextChanged = true;
        over = false;
        // Eski sıradaki halkaya girmiş ama henüz duyulmamışsa geri alınır.
        if (marks.size() > 1 && marks.back().at > taken && marks.back().track.item != track.item) { written = marks.back().at; marks.pop_back(); cut = true; }
    }
    wake.notify_all();
}

void Engine::seek(qint64 ms) {
    {
        std::lock_guard hold(lock);
        if (now.path.isEmpty()) return;
        // Halkada sıradaki şarkı başlamış olabilir; duyulan şarkıda aranır.
        flush();
        wantedMs = qMax<qint64>(0, ms);
        turn++;
    }
    wake.notify_all();
}

void Engine::setPlaying(bool play) { on = play; }

void Engine::stop() { load({}, 0, false); }

qint64 Engine::positionMs() const {
    std::lock_guard hold(lock);
    if (marks.empty()) return wantedMs;
    const qint64 heard = taken - (on ? speaker->pending() : 0);
    const Mark *mark = &marks.front();
    for (const auto &one : marks) if (one.at <= heard) mark = &one;
    return mark->startMs + qMax<qint64>(0, heard - mark->at) * 1000 / outRate;
}

void Engine::pull(float *out, int frames) {
    std::fill_n(out, size_t(frames) * 2, 0.f);
    qint64 passed = 0;
    bool finished = false;
    {
        std::lock_guard hold(lock);
        const qint64 size = qint64(ring.size() / 2);
        // 20 ms'de açılır ve kapanır.
        const float step = 1.f / (outRate * 0.02f);
        for (int i = 0; i < frames; i++) {
            const float volume = wantedVolume;
            const float goal = on ? volume * volume : 0.f;
            if ((on || gain > 0.f) && queued() > 0) {
                gain = gain < goal ? std::min(goal, gain + step) : std::max(goal, gain - step);
                const size_t from = size_t(taken % size) * 2;
                out[2 * i] = ring[from] * gain;
                out[2 * i + 1] = ring[from + 1] * gain;
                taken++;
            }
            if (tailAt < tail.size()) { out[2 * i] += tail[tailAt]; out[2 * i + 1] += tail[tailAt + 1]; tailAt += 2; }
        }
        while (marks.size() > 1 && marks[1].at <= taken) { marks.pop_front(); }
        if (!marks.empty() && marks.front().track.item != heardItem) { now = marks.front().track; passed = heardItem = now.item; }
        if (over && queued() == 0 && on) { finished = true; over = false; on = false; }
    }
    wake.notify_all();
    if (passed) QMetaObject::invokeMethod(this, [this, passed] { emit moved(passed); }, Qt::QueuedConnection);
    if (finished) QMetaObject::invokeMethod(this, [this] { emit ended(); }, Qt::QueuedConnection);
}

/** Dosya okuyan iş parçacığı: halkayı dolu tutar, şarkı bitince sıradakine geçer. */
void Engine::run() {
    std::unique_ptr<Decoder> decoder;
    std::vector<float> block(2048 * 2);
    quint64 mine = 0;
    Track open;
    std::unique_lock hold(lock);
    while (!quit) {
        if (mine != turn) {
            mine = turn;
            cut = false;
            const Track track = now;
            const qint64 from = wantedMs;
            decoder.reset();
            open = track;
            if (track.path.isEmpty()) continue;
            hold.unlock();
            auto fresh = std::make_unique<Decoder>();
            const bool good = fresh->open(track.path, outRate) && (from < 50 || fresh->seek(from));
            hold.lock();
            if (mine != turn) continue;
            if (!good) { on = false; QMetaObject::invokeMethod(this, [this, item = track.item] { emit failed(item); }, Qt::QueuedConnection); continue; }
            decoder = std::move(fresh);
            marks.push_back({track, written, from});
        }
        if (cut) { cut = false; nextChanged = false; decoder.reset(); open = marks.empty() ? now : marks.back().track; goto advance; }
        if (nextChanged) {
            nextChanged = false;
            // Son şarkı okunup bittikten sonra sıraya şarkı geldi.
            if (!decoder && !next.path.isEmpty() && !marks.empty() && open.item != next.item) goto advance;
        }
        if (!decoder || queued() + 2048 > qint64(ring.size() / 2)) { wake.wait(hold, [&] { return quit || cut || mine != turn || nextChanged || (decoder && queued() + 2048 <= qint64(ring.size() / 2)); }); continue; }
        {
            hold.unlock();
            const int n = decoder->read(block.data(), 2048);
            hold.lock();
            if (mine != turn || quit || cut) continue;
            const qint64 size = qint64(ring.size() / 2);
            for (int i = 0; i < n; i++) { const size_t to = size_t((written + i) % size) * 2; ring[to] = block[2 * i]; ring[to + 1] = block[2 * i + 1]; }
            written += n;
            if (n > 0) continue;
            decoder.reset();
        }
    advance:
        if (next.path.isEmpty() || next.item == open.item) { over = true; continue; }
        {
            const Track track = next;
            hold.unlock();
            auto fresh = std::make_unique<Decoder>();
            const bool good = fresh->open(track.path, outRate);
            hold.lock();
            if (mine != turn || cut) continue;
            if (next.item != track.item) goto advance;
            open = track;
            if (!good) { QMetaObject::invokeMethod(this, [this, item = track.item] { emit failed(item); }, Qt::QueuedConnection); over = true; continue; }
            decoder = std::move(fresh);
            over = false;
            marks.push_back({track, written, 0});
        }
    }
}
