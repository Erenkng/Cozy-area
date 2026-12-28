#pragma once
#include <QByteArray>
#include <memory>
#include <optional>

/** Şifreleme: Windows'ta kendi kitaplığı (CNG), Linux'taki denemede OpenSSL. İkisi aynı sonucu verir. */
namespace Secure {
QByteArray random(int bytes);
QByteArray hmac(const QByteArray &key, const QByteArray &what);

/** P-256 anahtar çifti. */
class Pair {
public:
    Pair();
    ~Pair();
    /** 65 bayt: 4, x, y. */
    QByteArray open() const;
    /** Ortak x; karşının anahtarı bozuksa boş. */
    QByteArray agree(const QByteArray &theirs) const;
private:
    struct Parts;
    std::unique_ptr<Parts> d;
};

/** AES-256-GCM; imza sonda. */
QByteArray seal(const QByteArray &key, quint64 number, const QByteArray &plain);
/** Değiştirilmişse ya da anahtar tutmuyorsa boş değil, hiç yok. */
std::optional<QByteArray> unseal(const QByteArray &key, quint64 number, const QByteArray &sealed);

/** Bu Windows hesabına kilitler (DPAPI); başka bilgisayarda açılmaz. */
QByteArray lock(const QByteArray &plain);
QByteArray unlock(const QByteArray &locked);
}
