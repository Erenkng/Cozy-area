#include "Media.h"
#include <QFileInfo>
#include <QSet>
#include <algorithm>
#include <vector>
extern "C" {
#include <libavcodec/avcodec.h>
#include <libavformat/avformat.h>
#include <libavutil/channel_layout.h>
#include <libavutil/opt.h>
#include <libswresample/swresample.h>
}

namespace {
struct FormatClose { void operator()(AVFormatContext *c) const { avformat_close_input(&c); } };
struct CodecFree { void operator()(AVCodecContext *c) const { avcodec_free_context(&c); } };
struct SwrFree { void operator()(SwrContext *c) const { swr_free(&c); } };
struct PacketFree { void operator()(AVPacket *p) const { av_packet_free(&p); } };
struct FrameFree { void operator()(AVFrame *f) const { av_frame_free(&f); } };
using Format = std::unique_ptr<AVFormatContext, FormatClose>;

Format openFile(const QString &path) {
    static const bool quiet = [] { av_log_set_level(AV_LOG_QUIET); return true; }();
    Q_UNUSED(quiet)
    AVFormatContext *raw = nullptr;
    // "file:" olmadan adında iki nokta geçen dosya bir ağ adresi sanılırdı.
    if (avformat_open_input(&raw, ("file:" + path).toUtf8().constData(), nullptr, nullptr) < 0) return {};
    Format format(raw);
    if (avformat_find_stream_info(raw, nullptr) < 0) return {};
    return format;
}

void collect(QHash<QString, QString> &tags, const AVDictionary *from) {
    const AVDictionaryEntry *entry = nullptr;
    while ((entry = av_dict_iterate(from, entry))) {
        const QString key = QString::fromUtf8(entry->key).toLower();
        const QString value = QString::fromUtf8(entry->value).trimmed();
        if (!value.isEmpty() && !tags.contains(key)) tags.insert(key, value);
    }
}
}

QString MediaInfo::tag(std::initializer_list<const char *> names) const {
    for (const char *name : names) if (const auto it = tags.find(QLatin1String(name)); it != tags.end()) return *it;
    return {};
}

bool MediaInfo::plays(const QString &fileName) {
    static const QSet<QString> kinds{"mp3", "flac", "m4a", "aac", "ogg", "oga", "opus", "wav", "wma", "aif", "aiff", "ape", "wv", "alac", "mka", "webm"};
    return !fileName.startsWith(u"._") && kinds.contains(QFileInfo(fileName).suffix().toLower());
}

QString MediaInfo::label() const {
    static const QSet<QString> lossless{"FLAC", "ALAC", "WAV", "AIFF", "APE", "WAVPACK"};
    if (lossless.contains(codec)) {
        const double k = rate / 1000.0;
        return QStringLiteral("%1 %2 bit / %3 kHz").arg(codec).arg(bits ? bits : 16).arg(QString::number(k, 'f', rate % 1000 ? 1 : 0).replace(u'.', u','));
    }
    return bitrate > 0 ? QStringLiteral("%1 %2 kbps").arg(codec).arg((bitrate + 500) / 1000) : codec;
}

std::unique_ptr<MediaInfo> MediaInfo::read(const QString &path) {
    const Format format = openFile(path);
    if (!format) return nullptr;
    const int index = av_find_best_stream(format.get(), AVMEDIA_TYPE_AUDIO, -1, -1, nullptr, 0);
    if (index < 0) return nullptr;
    auto info = std::make_unique<MediaInfo>();
    const AVStream *stream = format->streams[index];
    const AVCodecParameters *par = stream->codecpar;
    collect(info->tags, format->metadata);
    collect(info->tags, stream->metadata);
    if (format->duration > 0) info->durationMs = format->duration / (AV_TIME_BASE / 1000);
    else if (stream->duration > 0) info->durationMs = av_rescale_q(stream->duration, stream->time_base, {1, 1000});
    static const QHash<int, QString> names{{AV_CODEC_ID_MP3, "MP3"}, {AV_CODEC_ID_FLAC, "FLAC"}, {AV_CODEC_ID_AAC, "AAC"}, {AV_CODEC_ID_ALAC, "ALAC"}, {AV_CODEC_ID_OPUS, "OPUS"}, {AV_CODEC_ID_VORBIS, "OGG"}, {AV_CODEC_ID_WMAV2, "WMA"}, {AV_CODEC_ID_APE, "APE"}, {AV_CODEC_ID_WAVPACK, "WAVPACK"}};
    const QString name = QString::fromLatin1(avcodec_get_name(par->codec_id));
    info->codec = names.value(par->codec_id, name.startsWith(QLatin1String("pcm")) ? QString(QFileInfo(path).suffix().startsWith(QLatin1String("aif"), Qt::CaseInsensitive) ? "AIFF" : "WAV") : name.toUpper());
    info->rate = par->sample_rate;
    info->bits = par->bits_per_raw_sample ? par->bits_per_raw_sample : par->bits_per_coded_sample ? par->bits_per_coded_sample : av_get_bits_per_sample(par->codec_id);
    info->bitrate = int(par->bit_rate ? par->bit_rate : format->bit_rate);
    for (unsigned i = 0; i < format->nb_streams; i++) {
        const AVStream *one = format->streams[i];
        if (one->disposition & AV_DISPOSITION_ATTACHED_PIC && one->attached_pic.size > 0) { info->cover = QByteArray(reinterpret_cast<const char *>(one->attached_pic.data), one->attached_pic.size); break; }
    }
    return info;
}

struct Decoder::Parts {
    Format format;
    std::unique_ptr<AVCodecContext, CodecFree> codec;
    std::unique_ptr<SwrContext, SwrFree> swr;
    std::unique_ptr<AVPacket, PacketFree> packet{av_packet_alloc()};
    std::unique_ptr<AVFrame, FrameFree> frame{av_frame_alloc()};
    int index = -1, rate = 0;
    /** Aranan yere kadar atılacak kareler. */
    qint64 skipTo = -1;
    std::vector<float> ready;
    size_t used = 0;
    bool ended = false;
    // Çözücünün o an hazır olduğu biçim; dosyanın ortasında değişebilir.
    int inRate = 0, inFormat = -1, inChannels = 0;
};

Decoder::Decoder() = default;
Decoder::~Decoder() = default;

bool Decoder::open(const QString &path, int rate) {
    auto p = std::make_unique<Parts>();
    p->format = openFile(path);
    if (!p->format) return false;
    const AVCodec *codec = nullptr;
    p->index = av_find_best_stream(p->format.get(), AVMEDIA_TYPE_AUDIO, -1, -1, &codec, 0);
    if (p->index < 0 || !codec) return false;
    for (unsigned i = 0; i < p->format->nb_streams; i++) if (int(i) != p->index) p->format->streams[i]->discard = AVDISCARD_ALL;
    p->codec.reset(avcodec_alloc_context3(codec));
    if (avcodec_parameters_to_context(p->codec.get(), p->format->streams[p->index]->codecpar) < 0) return false;
    p->codec->pkt_timebase = p->format->streams[p->index]->time_base;
    if (avcodec_open2(p->codec.get(), codec, nullptr) < 0) return false;
    p->rate = rate;
    d = std::move(p);
    return true;
}

qint64 Decoder::durationMs() const { return d && d->format->duration > 0 ? d->format->duration / (AV_TIME_BASE / 1000) : 0; }

bool Decoder::seek(qint64 ms) {
    if (!d) return false;
    const AVStream *stream = d->format->streams[d->index];
    const qint64 start = stream->start_time == AV_NOPTS_VALUE ? 0 : stream->start_time;
    const qint64 at = av_rescale_q(qMax<qint64>(0, ms), {1, 1000}, stream->time_base) + start;
    if (av_seek_frame(d->format.get(), d->index, at, AVSEEK_FLAG_BACKWARD) < 0) return false;
    avcodec_flush_buffers(d->codec.get());
    d->swr.reset();
    d->inFormat = -1;
    d->ready.clear();
    d->used = 0;
    d->ended = false;
    d->skipTo = at;
    return true;
}

int Decoder::read(float *out, int frames) {
    if (!d) return 0;
    int done = 0;
    while (done < frames) {
        const size_t left = (d->ready.size() - d->used) / 2;
        if (left == 0) { if (!fill()) break; continue; }
        const int n = int(std::min<size_t>(left, size_t(frames - done)));
        std::copy_n(d->ready.data() + d->used, n * 2, out + done * 2);
        d->used += size_t(n) * 2;
        done += n;
    }
    return done;
}

/** Sıradaki çözülmüş parçayı hazırlar; dosya bittiyse yanlış. */
bool Decoder::fill() {
    auto &p = *d;
    p.ready.clear();
    p.used = 0;
    while (!p.ended) {
        const int got = avcodec_receive_frame(p.codec.get(), p.frame.get());
        if (got == AVERROR(EAGAIN)) {
            const int read = av_read_frame(p.format.get(), p.packet.get());
            if (read < 0) { avcodec_send_packet(p.codec.get(), nullptr); continue; }
            // Bozuk paket şarkıyı kesmez, atlanır.
            if (p.packet->stream_index == p.index) avcodec_send_packet(p.codec.get(), p.packet.get());
            av_packet_unref(p.packet.get());
            continue;
        }
        if (got < 0) {
            p.ended = true;
            if (!p.swr) return false;
            // Hız çeviricinin içinde kalan son örnekler.
            const int rest = int(swr_get_delay(p.swr.get(), p.rate)) + 32;
            p.ready.resize(size_t(rest) * 2);
            uint8_t *to = reinterpret_cast<uint8_t *>(p.ready.data());
            const int n = swr_convert(p.swr.get(), &to, rest, nullptr, 0);
            p.ready.resize(size_t(qMax(0, n)) * 2);
            return n > 0;
        }
        AVFrame *f = p.frame.get();
        int drop = 0;
        if (p.skipTo >= 0 && f->best_effort_timestamp != AV_NOPTS_VALUE) {
            const qint64 early = av_rescale_q(p.skipTo - f->best_effort_timestamp, p.codec->pkt_timebase, {1, f->sample_rate});
            if (early >= f->nb_samples) { av_frame_unref(f); continue; }
            drop = int(qMax<qint64>(0, early));
        }
        p.skipTo = -1;
        if (!p.swr || p.inFormat != f->format || p.inRate != f->sample_rate || p.inChannels != f->ch_layout.nb_channels) {
            AVChannelLayout stereo, in;
            av_channel_layout_default(&stereo, 2);
            if (f->ch_layout.order == AV_CHANNEL_ORDER_UNSPEC) av_channel_layout_default(&in, f->ch_layout.nb_channels); else av_channel_layout_copy(&in, &f->ch_layout);
            SwrContext *swr = nullptr;
            swr_alloc_set_opts2(&swr, &stereo, AV_SAMPLE_FMT_FLT, p.rate, &in, AVSampleFormat(f->format), f->sample_rate, 0, nullptr);
            // Uzun süzgeç: hız çevirince tizler kaybolmaz.
            av_opt_set_int(swr, "filter_size", 64, 0);
            av_opt_set_double(swr, "cutoff", 0.97, 0);
            av_channel_layout_uninit(&in);
            p.swr.reset(swr);
            if (!swr || swr_init(swr) < 0) { p.ended = true; return false; }
            p.inFormat = f->format; p.inRate = f->sample_rate; p.inChannels = f->ch_layout.nb_channels;
        }
        const int most = swr_get_out_samples(p.swr.get(), f->nb_samples) + 16;
        p.ready.resize(size_t(most) * 2);
        uint8_t *to = reinterpret_cast<uint8_t *>(p.ready.data());
        const int n = swr_convert(p.swr.get(), &to, most, const_cast<const uint8_t **>(f->extended_data), f->nb_samples);
        const int rate = f->sample_rate;
        av_frame_unref(f);
        p.ready.resize(size_t(qMax(0, n)) * 2);
        p.used = std::min(p.ready.size(), size_t(av_rescale(drop, p.rate, rate)) * 2);
        if (p.used < p.ready.size()) return true;
    }
    return false;
}
