#include "Secure.h"
#include <algorithm>
#include <QCryptographicHash>
#include <QMessageAuthenticationCode>
#include <QRandomGenerator>

static QByteArray counter(quint64 number) {
    QByteArray out(12, 0);
    for (int i = 0; i < 8; i++) out[11 - i] = char(number >> (8 * i));
    return out;
}

QByteArray Secure::random(int bytes) {
    QByteArray out(bytes, Qt::Uninitialized);
    for (int i = 0; i < bytes; i++) out[i] = char(QRandomGenerator::system()->bounded(256));
    return out;
}

QByteArray Secure::hmac(const QByteArray &key, const QByteArray &what) { return QMessageAuthenticationCode::hash(what, key, QCryptographicHash::Sha256); }

#ifdef Q_OS_WIN
#include <windows.h>
#include <bcrypt.h>
#include <dpapi.h>

namespace {
BCRYPT_ALG_HANDLE curve() { static BCRYPT_ALG_HANDLE a = [] { BCRYPT_ALG_HANDLE h{}; BCryptOpenAlgorithmProvider(&h, BCRYPT_ECDH_P256_ALGORITHM, nullptr, 0); return h; }(); return a; }
BCRYPT_ALG_HANDLE gcm() {
    static BCRYPT_ALG_HANDLE a = [] {
        BCRYPT_ALG_HANDLE h{};
        BCryptOpenAlgorithmProvider(&h, BCRYPT_AES_ALGORITHM, nullptr, 0);
        BCryptSetProperty(h, BCRYPT_CHAINING_MODE, reinterpret_cast<PUCHAR>(const_cast<wchar_t *>(BCRYPT_CHAIN_MODE_GCM)), sizeof(BCRYPT_CHAIN_MODE_GCM), 0);
        return h;
    }();
    return a;
}
PUCHAR bytes(QByteArray &a) { return reinterpret_cast<PUCHAR>(a.data()); }
PUCHAR bytes(const QByteArray &a) { return reinterpret_cast<PUCHAR>(const_cast<char *>(a.constData())); }

bool turn(bool sealing, const QByteArray &key, quint64 number, const QByteArray &in, QByteArray &out, QByteArray &tag) {
    BCRYPT_KEY_HANDLE k{};
    if (BCryptGenerateSymmetricKey(gcm(), &k, nullptr, 0, bytes(key), ULONG(key.size()), 0) < 0) return false;
    QByteArray nonce = counter(number);
    BCRYPT_AUTHENTICATED_CIPHER_MODE_INFO info;
    BCRYPT_INIT_AUTH_MODE_INFO(info);
    info.pbNonce = bytes(nonce); info.cbNonce = 12;
    info.pbTag = bytes(tag); info.cbTag = 16;
    out.resize(in.size());
    ULONG done = 0;
    const NTSTATUS ok = sealing ? BCryptEncrypt(k, bytes(in), ULONG(in.size()), &info, nullptr, 0, bytes(out), ULONG(out.size()), &done, 0) : BCryptDecrypt(k, bytes(in), ULONG(in.size()), &info, nullptr, 0, bytes(out), ULONG(out.size()), &done, 0);
    BCryptDestroyKey(k);
    return ok >= 0;
}
}

struct Secure::Pair::Parts { BCRYPT_KEY_HANDLE key{}; ~Parts() { if (key) BCryptDestroyKey(key); } };
Secure::Pair::Pair() : d(new Parts) { BCryptGenerateKeyPair(curve(), &d->key, 256, 0); BCryptFinalizeKeyPair(d->key, 0); }
Secure::Pair::~Pair() = default;
QByteArray Secure::Pair::open() const {
    QByteArray blob(sizeof(BCRYPT_ECCKEY_BLOB) + 64, 0);
    ULONG done = 0;
    if (BCryptExportKey(d->key, nullptr, BCRYPT_ECCPUBLIC_BLOB, bytes(blob), ULONG(blob.size()), &done, 0) < 0) return {};
    return char(4) + blob.mid(sizeof(BCRYPT_ECCKEY_BLOB));
}
QByteArray Secure::Pair::agree(const QByteArray &theirs) const {
    if (theirs.size() != 65 || theirs[0] != 4) return {};
    const BCRYPT_ECCKEY_BLOB head{BCRYPT_ECDH_PUBLIC_P256_MAGIC, 32};
    const QByteArray blob = QByteArray(reinterpret_cast<const char *>(&head), sizeof head) + theirs.mid(1);
    BCRYPT_KEY_HANDLE other{};
    if (BCryptImportKeyPair(curve(), nullptr, BCRYPT_ECCPUBLIC_BLOB, &other, bytes(blob), ULONG(blob.size()), 0) < 0) return {};
    BCRYPT_SECRET_HANDLE secret{};
    QByteArray out(32, 0);
    ULONG done = 0;
    bool ok = BCryptSecretAgreement(d->key, other, &secret, 0) >= 0;
    if (ok) ok = BCryptDeriveKey(secret, BCRYPT_KDF_RAW_SECRET, nullptr, bytes(out), 32, &done, 0) >= 0 && done == 32;
    if (secret) BCryptDestroySecret(secret);
    BCryptDestroyKey(other);
    // Windows ham sırrı ters sırada verir.
    std::reverse(out.begin(), out.end());
    return ok ? out : QByteArray();
}
QByteArray Secure::seal(const QByteArray &key, quint64 number, const QByteArray &plain) { QByteArray out, tag(16, 0); return turn(true, key, number, plain, out, tag) ? out + tag : QByteArray(); }
std::optional<QByteArray> Secure::unseal(const QByteArray &key, quint64 number, const QByteArray &sealed) {
    if (sealed.size() < 16) return {};
    QByteArray out, tag = sealed.right(16);
    if (!turn(false, key, number, sealed.chopped(16), out, tag)) return {};
    return out;
}
static QByteArray vault(bool in, const QByteArray &data) {
    DATA_BLOB from{DWORD(data.size()), bytes(data)}, to{};
    if (!(in ? CryptProtectData(&from, L"Muzik", nullptr, nullptr, nullptr, CRYPTPROTECT_UI_FORBIDDEN, &to) : CryptUnprotectData(&from, nullptr, nullptr, nullptr, nullptr, CRYPTPROTECT_UI_FORBIDDEN, &to))) return {};
    const QByteArray out(reinterpret_cast<char *>(to.pbData), qsizetype(to.cbData));
    SecureZeroMemory(to.pbData, to.cbData);
    LocalFree(to.pbData);
    return out;
}
QByteArray Secure::lock(const QByteArray &plain) { return vault(true, plain); }
QByteArray Secure::unlock(const QByteArray &locked) { return vault(false, locked); }
#else
#include <openssl/ec.h>
#include <openssl/evp.h>
#include <openssl/core_names.h>
#include <openssl/param_build.h>

struct Secure::Pair::Parts { EVP_PKEY *key = nullptr; ~Parts() { EVP_PKEY_free(key); } };
Secure::Pair::Pair() : d(new Parts) { d->key = EVP_EC_gen("P-256"); }
Secure::Pair::~Pair() = default;
QByteArray Secure::Pair::open() const {
    QByteArray out(65, 0);
    size_t done = 0;
    EVP_PKEY_get_octet_string_param(d->key, OSSL_PKEY_PARAM_PUB_KEY, reinterpret_cast<unsigned char *>(out.data()), 65, &done);
    return done == 65 ? out : QByteArray();
}
QByteArray Secure::Pair::agree(const QByteArray &theirs) const {
    if (theirs.size() != 65 || theirs[0] != 4) return {};
    EVP_PKEY *other = EVP_PKEY_new();
    EVP_PKEY_copy_parameters(other, d->key);
    QByteArray out(32, 0);
    size_t size = 32;
    bool ok = EVP_PKEY_set1_encoded_public_key(other, reinterpret_cast<const unsigned char *>(theirs.constData()), 65) == 1;
    if (ok) {
        EVP_PKEY_CTX *c = EVP_PKEY_CTX_new(d->key, nullptr);
        ok = EVP_PKEY_derive_init(c) == 1 && EVP_PKEY_derive_set_peer(c, other) == 1 && EVP_PKEY_derive(c, reinterpret_cast<unsigned char *>(out.data()), &size) == 1 && size == 32;
        EVP_PKEY_CTX_free(c);
    }
    EVP_PKEY_free(other);
    return ok ? out : QByteArray();
}
QByteArray Secure::seal(const QByteArray &key, quint64 number, const QByteArray &plain) {
    EVP_CIPHER_CTX *c = EVP_CIPHER_CTX_new();
    const QByteArray nonce = counter(number);
    QByteArray out(plain.size() + 16, 0);
    int n = 0, m = 0;
    const auto u = [](const QByteArray &a) { return reinterpret_cast<const unsigned char *>(a.constData()); };
    auto *to = reinterpret_cast<unsigned char *>(out.data());
    EVP_EncryptInit_ex(c, EVP_aes_256_gcm(), nullptr, u(key), u(nonce));
    EVP_EncryptUpdate(c, to, &n, u(plain), int(plain.size()));
    EVP_EncryptFinal_ex(c, to + n, &m);
    EVP_CIPHER_CTX_ctrl(c, EVP_CTRL_GCM_GET_TAG, 16, to + plain.size());
    EVP_CIPHER_CTX_free(c);
    return out;
}
std::optional<QByteArray> Secure::unseal(const QByteArray &key, quint64 number, const QByteArray &sealed) {
    if (sealed.size() < 16) return {};
    EVP_CIPHER_CTX *c = EVP_CIPHER_CTX_new();
    const QByteArray nonce = counter(number);
    QByteArray out(sealed.size() - 16, 0), tag = sealed.right(16);
    int n = 0, m = 0;
    const auto u = [](const QByteArray &a) { return reinterpret_cast<const unsigned char *>(a.constData()); };
    auto *to = reinterpret_cast<unsigned char *>(out.data());
    EVP_DecryptInit_ex(c, EVP_aes_256_gcm(), nullptr, u(key), u(nonce));
    EVP_DecryptUpdate(c, to, &n, u(sealed), int(out.size()));
    EVP_CIPHER_CTX_ctrl(c, EVP_CTRL_GCM_SET_TAG, 16, tag.data());
    const bool ok = EVP_DecryptFinal_ex(c, to + n, &m) == 1;
    EVP_CIPHER_CTX_free(c);
    if (!ok) return {};
    return out;
}
// Yalnız Linux'taki denemelerde: dosya kullanıcıya özeldir, kilit yoktur.
QByteArray Secure::lock(const QByteArray &plain) { return plain; }
QByteArray Secure::unlock(const QByteArray &locked) { return locked; }
#endif
