#include "Engine.h"
#include "Library.h"
#include "Lyrics.h"
#include "Media.h"
#include "Peaks.h"
#include "Queue.h"
#include "Link.h"
#include "Secure.h"
#include "Pretend.h"
#include "Shelf.h"
#include <QSignalSpy>
#include <QJsonArray>
#include <QJsonDocument>
#include "Sync.h"
#include "Text.h"
#include "Tone.h"
#include <QSet>
#include <QSignalSpy>
#include <QSqlQuery>
#include <QTemporaryDir>
#include <QtTest>
#include <cmath>

/** İki kanallı 16 bit WAV; [seconds] boyunca [hz] sesi, ortasından sonra yarı yükseklikte. */
static void writeWav(const QString &path, double seconds, double hz, int rate = 44'100) {
    QFile file(path);
    QVERIFY(file.open(QIODevice::WriteOnly));
    const int frames = int(seconds * rate);
    QDataStream out(&file);
    out.setByteOrder(QDataStream::LittleEndian);
    file.write("RIFF"); out << quint32(36 + frames * 4); file.write("WAVEfmt "); out << quint32(16) << quint16(1) << quint16(2) << quint32(rate) << quint32(rate * 4) << quint16(4) << quint16(16);
    file.write("data"); out << quint32(frames * 4);
    for (int i = 0; i < frames; i++) { const qint16 v = qint16(std::sin(2 * M_PI * hz * i / rate) * (i < frames / 2 ? 24'000 : 6'000)); out << v << v; }
}

class Tests : public QObject {
    Q_OBJECT
    QTemporaryDir dir;

    static QList<QueueSong> songs(int n) { QList<QueueSong> out; for (int i = 1; i <= n; i++) out += QueueSong{i, QString::number(i % 4), false, false}; return out; }
    static QList<qint64> ids(const QueueState &s) { QList<qint64> out; for (const auto &i : s.items) out += i.songId; return out; }

private slots:
    void clickedSongPlaysEvenShuffled() {
        QueueRules rules(7);
        const auto s = rules.play({}, songs(30), 17, "songs", true);
        QCOMPARE(s.current()->songId, 17);
        const auto all = ids(s);
        QCOMPARE(QSet<qint64>(all.begin(), all.end()).size(), 30);
    }
    void shuffleNeverLeavesTheListOrRepeats() {
        QueueRules rules(3);
        for (int turn = 0; turn < 40; turn++) {
            const auto s = rules.play({}, songs(25), {}, "songs", true);
            const auto all = ids(s);
            QCOMPARE(all.size(), 25);
            QCOMPARE(QSet<qint64>(all.begin(), all.end()).size(), 25);
        }
    }
    void shuffleOffReturnsToListOrder() {
        QueueRules rules(5);
        auto s = rules.play({}, songs(12), 5, "songs", true);
        s = rules.setShuffle(s, false, songs(12));
        QCOMPARE(ids(s), (QList<qint64>{1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12}));
        QCOMPARE(s.current()->songId, 5);
    }
    void addedSongsPlayNextInOrder() {
        QueueRules rules(1);
        auto s = rules.play({}, songs(4), 1, "songs", false);
        s = rules.add(rules.add(s, 90), 91);
        QCOMPARE(ids(s), (QList<qint64>{1, 90, 91, 2, 3, 4}));
        s = rules.move(s, 0, 3);
        QCOMPARE(s.current()->songId, 1);
        s = rules.remove(s, s.current()->id);
        QCOMPARE(s.current()->songId, 3);
    }
    void repeatAndEnd() {
        QueueRules rules(1);
        auto s = rules.play({}, songs(2), 2, "songs", false);
        QCOMPARE(QueueRules::following(s), -1);
        s.repeat = RepeatMode::All;
        QCOMPARE(QueueRules::following(s), 0);
        s.repeat = RepeatMode::One;
        QCOMPARE(QueueRules::following(s), 1);
    }
    void missingSongsAreSkippedUnlessClicked() {
        QueueRules rules(1);
        auto list = songs(3);
        list[1].missing = true;
        QCOMPARE(ids(rules.play({}, list, 1, "songs", false)), (QList<qint64>{1, 3}));
    }

    void lyricsWithTimesWordsAndTranslation() {
        const auto l = Lyrics::parse("[ar:Harbour Lanterns]\n[offset:100]\n[00:10.50]Quiet sea\n[00:10.50]Sessiz deniz\n[00:05.00]<00:05.00>I <00:05.40>came\n[00:20.00][00:30.00]Again\n");
        QVERIFY(l.synced);
        QCOMPARE(l.lines.size(), 4);
        QCOMPARE(l.lines[0].text, "I came");
        QCOMPARE(l.lines[0].words.size(), 2);
        QCOMPARE(l.lines[0].words[1].ms, 5300);
        QCOMPARE(l.lines[1].ms, 10400);
        QCOMPARE(l.lines[1].translation, "Sessiz deniz");
        QCOMPARE(l.at(0), -1);
        QCOMPARE(l.at(10400), 1);
        QCOMPARE(l.at(99'000), 3);
    }
    void plainLyricsStayPlain() {
        const auto l = Lyrics::parse("\nBir\n\nİki\n");
        QVERIFY(!l.synced);
        QCOMPARE(l.lines.size(), 3);
        QCOMPARE(l.lines[2].text, QStringLiteral("İki"));
    }

    void turkishSearch() {
        QCOMPARE(Text::fold(QStringLiteral("IŞIK Hızında İĞÜÖÇ")), "isik hizinda iguoc");
        QVERIFY(Text::matches(Text::fold(QStringLiteral("Işık Hızında Uzak Şehir")), Text::fold(QStringLiteral("sehir ışık"))));
        QVERIFY(!Text::matches("gece treni", "gece vapur"));
    }
    void namesFromFiles() {
        auto n = Text::naming("", "", "Indirilenler", QStringLiteral("Mavi Kedi - Gece Treni.mp3"), "Indirilenler");
        QCOMPARE(n.title, "Gece Treni"); QCOMPARE(n.artist, "Mavi Kedi"); QCOMPARE(n.album, "");
        n = Text::naming("", "", "", QStringLiteral("01 - Gece Treni.mp3"), "x");
        QCOMPARE(n.title, "Gece Treni"); QCOMPARE(n.artist, "");
        n = Text::naming(QStringLiteral("Gece - Gündüz"), "Mavi Kedi", "", "a.mp3", "x");
        QCOMPARE(n.title, QStringLiteral("Gece - Gündüz"));
        QCOMPARE(Text::clock(3'729'000), "1:02:09");
        QCOMPARE(Text::clock(80'999), "1:20");
    }

    void toneKeepsTextReadable() {
        for (int hue = 0; hue < 360; hue += 15) for (int light : {60, 128, 220}) {
            QImage image(60, 60, QImage::Format_RGB32);
            image.fill(QColor::fromHsl(hue, 220, light));
            for (int y = 0; y < 20; y++) for (int x = 0; x < 60; x++) image.setPixelColor(x, y, QColor::fromHsl((hue + 150) % 360, 200, 140));
            const Tone t = Tone::of(image);
            QVERIFY(Tone::contrast(t.ground, QColor("#F5F5F7")) > 12);
            QVERIFY(Tone::contrast(t.accent, t.ground) > 4.5);
        }
        QCOMPARE(Tone::of(QImage()).accent, Tone().accent);
    }

    void decoderReadsSeeksAndResamples() {
        const QString path = dir.filePath("ton.wav");
        writeWav(path, 3, 440);
        Decoder d;
        QVERIFY(d.open(path, 48'000));
        QCOMPARE(d.durationMs(), 3000);
        std::vector<float> block(2 * 48'000 * 4);
        const int n = d.read(block.data(), 48'000 * 4);
        QVERIFY2(std::abs(n - 144'000) < 60, qPrintable(QString::number(n)));
        QVERIFY(d.seek(2'000));
        const int rest = d.read(block.data(), 48'000 * 4);
        QVERIFY2(std::abs(rest - 48'000) < 60, qPrintable(QString::number(rest)));
        QVERIFY(!Decoder().open(dir.filePath("yok.mp3"), 48'000));
    }
    void peaksFollowTheSong() {
        const QString path = dir.filePath("dalga.wav");
        writeWav(path, 4, 200);
        std::atomic_bool stop{false};
        const Peaks peaks(dir.filePath("dalga"));
        const auto p = peaks.of(1, path, stop);
        QCOMPARE(p.size(), Peaks::COUNT);
        QVERIFY(p[100] > 0.95f);
        QVERIFY(std::abs(p[400] - 0.5f) < 0.05f);
        QCOMPARE(peaks.of(1, path, stop).size(), Peaks::COUNT);
        QVERIFY(peaks.of(2, dir.filePath("yok.wav"), stop).isEmpty());
    }

    void engineGoesOnWithoutAGap() {
        const QString a = dir.filePath("a.wav"), b = dir.filePath("b.wav");
        writeWav(a, 0.8, 300); writeWav(b, 0.6, 500);
        Engine e(true);
        QSignalSpy moved(&e, &Engine::moved), ended(&e, &Engine::ended);
        e.load({1, a}, 0, true);
        e.setNext({2, b});
        QTRY_COMPARE_WITH_TIMEOUT(moved.size(), 1, 3000);
        QCOMPARE(moved[0][0].toLongLong(), 2);
        QVERIFY(e.positionMs() < 200);
        QTRY_COMPARE_WITH_TIMEOUT(ended.size(), 1, 3000);
        QVERIFY(!e.playing());
    }
    void enginePausesAndSeeks() {
        const QString a = dir.filePath("uzun.wav");
        writeWav(a, 20, 300);
        Engine e(true);
        e.load({1, a}, 5'000, false);
        QTest::qWait(150);
        QCOMPARE(e.positionMs(), 5'000);
        e.setPlaying(true);
        QTRY_VERIFY_WITH_TIMEOUT(e.positionMs() > 5'200, 2000);
        e.seek(12'000);
        QTRY_VERIFY_WITH_TIMEOUT(e.positionMs() > 12'050 && e.positionMs() < 13'000, 2000);
        e.setPlaying(false);
        QTest::qWait(80);
        const qint64 at = e.positionMs();
        QTest::qWait(150);
        QCOMPARE(e.positionMs(), at);
    }
    void engineSwapsTheNextSongInTime() {
        const QString a = dir.filePath("kisa.wav"), b = dir.filePath("eski.wav"), c = dir.filePath("yeni.wav");
        writeWav(a, 0.9, 300); writeWav(b, 5, 500); writeWav(c, 0.4, 700);
        Engine e(true);
        QSignalSpy moved(&e, &Engine::moved), ended(&e, &Engine::ended);
        e.load({1, a}, 0, true);
        e.setNext({2, b});
        // Sıradaki halkaya çoktan girdi; yerine başkası konuyor.
        QTest::qWait(400);
        e.setNext({3, c});
        QTRY_COMPARE_WITH_TIMEOUT(moved.size(), 1, 3000);
        QCOMPARE(moved[0][0].toLongLong(), 3);
        QTRY_COMPARE_WITH_TIMEOUT(ended.size(), 1, 3000);
    }
    void engineTellsBrokenFiles() {
        Engine e(true);
        QSignalSpy failed(&e, &Engine::failed);
        e.load({9, dir.filePath("yok.flac")}, 0, true);
        QTRY_COMPARE_WITH_TIMEOUT(failed.size(), 1, 2000);
        QCOMPARE(failed[0][0].toLongLong(), 9);
    }

    void syncAddsFromBothSides() {
        // Ortak: a b c. Bilgisayar d ekledi, telefon b'yi çıkarıp e ekledi.
        const auto s = Sync::songs({-1, -2, -3}, {-1, -2, -3, 4}, {-1, -3, -5});
        QCOMPARE(QSet<qint64>(s.begin(), s.end()), (QSet<qint64>{-1, -3, 4, -5}));
        // Bilgisayarın dizilişi korunur.
        QCOMPARE(Sync::songs({-1, -2, -3}, {-3, -1, -2}, {-1, -2, -3}), (QList<qint64>{-3, -1, -2}));
        QCOMPARE(Sync::songs({-1, -2, -3}, {-1, -2, -3}, {-2, -1, -3}), (QList<qint64>{-2, -1, -3}));
        // Telefonda bulunamayan şarkı kaybolmaz.
        QCOMPARE(Sync::songs({-1, 7}, {-1, 7}, {-1}), (QList<qint64>{-1, 7}));
    }
    void syncMeetsWithoutLosingAnything() {
        const Sync::Side pc{{{1, 0, "Yol", {5, -2}}, {2, 0, QStringLiteral("Gece"), {6}}}, {5}}, phone{{{0, 10, "yol", {-1, -2}}, {0, 11, QStringLiteral("Sabah"), {-3}}}, {-1}};
        const auto r = Sync::merge({}, pc, phone);
        QCOMPARE(r.dropped.size(), 0);
        QCOMPARE(r.both.lists.size(), 3);
        QCOMPARE(r.both.lists[0].pc, 1); QCOMPARE(r.both.lists[0].phone, 10);
        QCOMPARE(QSet<qint64>(r.both.lists[0].songs.begin(), r.both.lists[0].songs.end()), (QSet<qint64>{5, -2, -1}));
        QCOMPARE(r.both.likes, (QSet<qint64>{5, -1}));
        // İkinci kez: hiçbir şey değişmedi, telefona iş çıkmaz.
        Sync::Side base = r.both;
        for (auto &l : base.lists) if (!l.phone) l.phone = 12;
        for (int i = 0; i < base.lists.size(); i++) if (!base.lists[i].pc) base.lists[i].pc = 3;
        Sync::Side again = base;
        for (auto &l : again.lists) { l.pc = 0; l.songs.removeIf([](qint64 x) { return x > 0; }); }
        again.likes = {-1};
        const auto calm = Sync::merge(base, base, again);
        QCOMPARE(calm.phone.size(), 0); QCOMPARE(calm.dropped.size(), 0);
        QCOMPARE(calm.both.lists.size(), 3); QCOMPARE(calm.both.likes, base.likes);
    }
    void syncDeletesOnlyWhatNobodyTouched() {
        const Sync::Side base{{{1, 10, "A", {-1}}, {2, 11, "B", {-2}}, {3, 12, "C", {-3}}, {4, 13, "D", {-4}}}, {-1, -2}};
        // Bilgisayar A ile B'yi, telefon C ile D'yi sildi; B telefonda, D bilgisayarda değişmişti.
        const Sync::Side pc{{{3, 12, "C", {-3}}, {4, 13, "D", {-4, -9}}}, {-2}}, phone{{{0, 10, "A", {-1}}, {0, 11, "B", {-2, -8}}}, {-1, -2, -7}};
        const auto r = Sync::merge(base, pc, phone);
        QCOMPARE(r.dropped, QList<qint64>{3});
        QStringList names;
        for (const auto &l : r.both.lists) names += l.name;
        names.sort();
        QCOMPARE(names, (QStringList{"B", "D"}));
        QCOMPARE(r.both.likes, (QSet<qint64>{-2, -7}));
        int drops = 0, news = 0, unlikes = 0;
        for (const auto &op : r.phone) { drops += op.kind == Sync::Op::Drop && op.id == 10; news += op.kind == Sync::Op::New && op.id == 4; unlikes += op.kind == Sync::Op::Like && op.id == -1 && !op.on; }
        QCOMPARE(drops, 1); QCOMPARE(news, 1); QCOMPARE(unlikes, 1); QCOMPARE(r.phone.size(), 3);
    }
    void shelfMatchesMergesAndKeepsAwaySongs() {
        QTemporaryDir place;
        Library lib(place.path());
        QVERIFY(lib.open());
        QSqlQuery q(lib.handle());
        const auto put = [&](int id, const char *title, const char *artist, int ms) { QVERIFY(q.exec(QStringLiteral("INSERT INTO songs(id,path,size,modified,title,artist,duration_ms,added) VALUES(%1,'/m/%1.mp3',1,1,'%2','%3',%4,1)").arg(id).arg(QString::fromUtf8(title), QString::fromUtf8(artist)).arg(ms))); };
        put(1, "Işık", "Deniz", 200'000); put(2, "Yalnız Bende", "Ada", 100'000);
        Shelf shelf(lib);
        shelf.load();
        const qint64 mine = shelf.create("Yol", {2, 1});
        const QJsonArray songs{QJsonArray{10, "ışık", "DENİZ", QJsonValue(), 201'000}, QJsonArray{11, "Telefonda", "Biri", "Albüm", 90'000}};
        QJsonObject state{{"t", "state"}, {"rev", "r1"}, {"songs", songs}, {"lists", QJsonArray{QJsonObject{{"id", 5}, {"name", "Gece"}, {"songs", QJsonArray{11, 10}}}}}, {"likes", QJsonArray{11}}};
        auto met = shelf.meet(state, {1});
        // Telefonun listesi geldi: biri dosyasıyla, öteki "telefonda" diye.
        QCOMPARE(shelf.lists().size(), 2);
        const SongList night = shelf.lists()[1];
        QCOMPARE(night.songs, (QList<qint64>{-11, 1}));
        QCOMPARE(shelf.away().size(), 1);
        QCOMPARE(shelf.away()[0].title, QStringLiteral("Telefonda"));
        QVERIFY(shelf.away()[0].liked);
        // Telefona: yeni liste yalnız onda olan şarkıyla ve bilgisayardaki beğeni.
        const auto ops = met.answer["ops"].toArray();
        QCOMPARE(ops.size(), 2);
        QCOMPARE(ops[0].toObject()["songs"].toArray(), QJsonArray{10});
        QCOMPARE(ops[1].toObject(), (QJsonObject{{"k", "like"}, {"id", 10}, {"on", true}}));
        QVERIFY(!shelf.did({{"rev", "eski"}, {"ok", true}}));
        // Köşeli ayraç içinde tek dizi derleyiciye göre başka okunur; eklenerek kurulur.
        QJsonArray made;
        made.append(QJsonArray{mine, 6});
        made.append(7);
        made.append(QJsonArray());
        QVERIFY(shelf.did({{"rev", "r1"}, {"ok", true}, {"made", made}}));
        // Telefondan yeni hal: hiçbir şey değişmemeli.
        const QJsonArray both{QJsonObject{{"id", 5}, {"name", "Gece"}, {"songs", QJsonArray{11, 10}}}, QJsonObject{{"id", 6}, {"name", "Yol"}, {"songs", QJsonArray{10}}}};
        met = shelf.meet({{"rev", "r2"}, {"lists", both}, {"likes", QJsonArray{10, 11}}}, {1});
        QVERIFY(met.done && !met.changed && met.likes.isEmpty());
        QCOMPARE(shelf.songsOf(mine), (QList<qint64>{2, 1}));
        // Şarkının dosyası bilgisayara gelince listede yerine geçer ve telefondan çıkarılmaz.
        put(3, "telefonda", "biri", 90'500);
        QHash<qint64, Song> all;
        for (const Song &s : lib.songs()) all.insert(s.id, s);
        QCOMPARE(shelf.match(all), QList<qint64>{3});
        QVERIFY(shelf.match(all).isEmpty());
        QCOMPARE(shelf.songsOf(night.id), (QList<qint64>{3, 1}));
        met = shelf.meet({{"rev", "r3"}, {"lists", both}, {"likes", QJsonArray{10, 11}}}, {1, 3});
        QVERIFY(met.done && met.likes.isEmpty());
        // Yalnız bilgisayarda olan şarkı telefona inince iki listede de olur.
        QJsonArray more = songs;
        more += QJsonArray{12, "Yalnız Bende", "Ada", QJsonValue(), 100'100};
        met = shelf.meet({{"rev", "r4"}, {"songs", more}, {"lists", both}, {"likes", QJsonArray{10, 11}}}, {1, 3});
        QCOMPARE(met.answer["ops"].toArray()[0].toObject()["songs"].toArray(), (QJsonArray{12, 10}));
        QCOMPARE(shelf.songsOf(mine), (QList<qint64>{2, 1}));
        // Bağ kalkınca listeler durur.
        shelf.part();
        QCOMPARE(shelf.lists().size(), 2);
        Shelf again(lib);
        again.load();
        QCOMPARE(again.songsOf(mine), (QList<qint64>{2, 1}));
    }
    void brokenMessagesDoNoHarm() {
        QTemporaryDir place;
        Library lib(place.path());
        QVERIFY(lib.open());
        Shelf shelf(lib);
        shelf.load();
        shelf.create("Yol");
        for (const char *text : {"{}", R"({"songs":7,"lists":{},"likes":"x"})", R"({"songs":[1,[],[2],[-3,"a"],["x","y","z"],[4,"Ad",7,null,"uzun"],{}],"lists":[1,[],{"id":-2,"name":"a"},{"id":5},{"id":6,"name":"Gece","songs":[4,4,99,"4",null]}],"likes":[4,99,null,"x"],"rev":3})", R"({"rev":"r","lists":[{"id":6,"name":"","songs":{}}]})"}) {
            shelf.meet(QJsonDocument::fromJson(text).object(), {5, -4});
            shelf.did(QJsonDocument::fromJson(R"({"rev":"r","ok":true,"made":[null,[],[1],["a","b"],{"0":1}]})").object());
        }
        QVERIFY(shelf.lists().size() >= 1);
        QVERIFY(shelf.away().size() <= 1);
    }
    void linkPairsOnlyWithConsent() {
        Pretend phone(47'941, "tel", "Ada", -5, QByteArray(40'000, 'x'));
        Link link("pc", "Ev", nullptr, 47'941);
        QSignalSpy paired(&link, &Link::paired), refused(&link, &Link::refused), gone(&link, &Link::forgotten);
        // Kimse aramıyorken telefon görünmez.
        QTest::qWait(300);
        QCOMPARE(link.guests().size(), 0);
        link.setOpen(true);
        QTRY_COMPARE_WITH_TIMEOUT(link.guests().size(), 1, 6'000);
        QCOMPARE(link.guests()[0].photo.size(), 40'000);
        link.ask("tel");
        QTRY_COMPARE(phone.asked, QString("Ev"));
        QCOMPARE(phone.code(), link.code());
        phone.reject();
        QTRY_COMPARE(refused.size(), 1);
        QVERIFY(!link.connected() && link.asking().isEmpty());
        // Sorulmadan gelen "evet" bir şey getirmez.
        phone.approve();
        QTest::qWait(150);
        QVERIFY(!link.connected());
        link.ask("tel");
        QTRY_COMPARE(phone.asked, QString("Ev"));
        phone.approve();
        QTRY_VERIFY(link.connected());
        QCOMPARE(paired.size(), 1);
        QCOMPARE(paired[0][1].toByteArray(), phone.secret);
        link.setOpen(false);
        // Kopunca kendiliğinden ve sormadan.
        phone.leave();
        QTRY_VERIFY(!link.connected());
        QTRY_VERIFY_WITH_TIMEOUT(link.connected(), 8'000);
        QVERIFY(phone.asked.isEmpty());
        // Başka sırlı bilgisayar aynı kimliği söylese de giremez.
        Link thief("pc", "Yabancı", nullptr, 47'941);
        thief.setPaired("tel", QByteArray(64, 'a'));
        QTest::qWait(600);
        QVERIFY(!thief.connected());
    }
    void secretsMatchAndTamperingShows() {
        const Secure::Pair a, b;
        QCOMPARE(a.open().size(), 65);
        QCOMPARE(a.agree(b.open()), b.agree(a.open()));
        QCOMPARE(a.agree(b.open()).size(), 32);
        QByteArray wrong = b.open();
        wrong[40] = char(wrong[40] ^ 1);
        QVERIFY(a.agree(wrong).isEmpty());
        // NIST örneği: boş anahtar, ilk sayaç.
        const QByteArray key(32, 0);
        QCOMPARE(Secure::seal(key, 0, QByteArray(16, 0)).toHex(), QByteArray("cea7403d4d606b6e074ec5d3baf39d18d0d1c8a799996bf0265b98b5d48ab919"));
        QByteArray sealed = Secure::seal(key, 7, "liste");
        QCOMPARE(*Secure::unseal(key, 7, sealed), QByteArray("liste"));
        QVERIFY(!Secure::unseal(key, 8, sealed));
        sealed[1] = char(sealed[1] ^ 4);
        QVERIFY(!Secure::unseal(key, 7, sealed));
        QCOMPARE(Secure::unlock(Secure::lock("sır")), QByteArray("sır"));
    }

    void scanKeepsEverythingWhenFilesVanish() {
        const QString music = dir.filePath(QStringLiteral("Müzik ğüşı")), data = dir.filePath("veri");
        QDir().mkpath(music + QStringLiteral("/Yağmur")); QDir().mkpath(data);
        writeWav(music + QStringLiteral("/Mavi Kedi - Gece Treni.wav"), 1, 300);
        writeWav(music + QStringLiteral("/Yağmur/02 - Işık.wav"), 1, 300);
        QImage cover(300, 200, QImage::Format_RGB32); cover.fill(Qt::red); QVERIFY(cover.save(music + QStringLiteral("/Yağmur/cover.png")));
        QVERIFY(QFile::copy(music + QStringLiteral("/Yağmur/cover.png"), music + "/not.txt"));
        Library lib(data);
        QVERIFY(lib.open());
        std::atomic_bool stop{false};
        const auto none = [](int, int) {};
        auto r = lib.scan({music}, stop, none);
        QCOMPARE(r.found, 2); QCOMPARE(r.fresh, 2);
        auto all = lib.songs();
        std::sort(all.begin(), all.end(), [](auto &x, auto &y) { return x.title < y.title; });
        QCOMPARE(all[0].artist, "Mavi Kedi");
        QCOMPARE(all[1].title, QStringLiteral("Işık"));
        QVERIFY(!all[1].cover.isEmpty());
        QCOMPARE(all[0].format, "WAV 16 bit / 44,1 kHz");
        lib.setLiked(all[0].id, true); lib.addPlay(all[0].id, 5);
        QFile::rename(all[0].path, all[0].path + ".x");
        r = lib.scan({music}, stop, none);
        QCOMPARE(r.missing, 1); QCOMPARE(lib.songs().size(), 2);
        QFile::rename(all[0].path + ".x", all[0].path);
        r = lib.scan({music}, stop, none);
        QCOMPARE(r.fresh, 0);
        for (const auto &s : lib.songs()) { QVERIFY(!s.missing); if (s.id == all[0].id) { QVERIFY(s.liked); QCOMPARE(s.plays, 1); } }
        lib.setFolders({music}); QCOMPARE(lib.folders(), QStringList{music});
    }
};
QTEST_MAIN(Tests)
#include "tests.moc"
