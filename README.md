# Müzik

Tek telefon için Android müzik uygulaması. Şu an Aşama 0: yalnız "Motor denemesi" ekranı var.

- Kurallar: `CLAUDE.md`, `docs/mimari.md`
- İş sırası: `docs/asamalar.md`
- Aşama 0 sonuçları: `docs/olcumler.md`

## Derleme ve kurulum

Gerekenler: Android Studio (JDK ve SDK onunla gelir) ve Android 17 yüklü telefon.

1. İmza anahtarını **bir kez** üret, proje klasöründe çalıştır, parolayı not et:

   ```
   keytool -genkeypair -v -keystore muzik.jks -alias muzik -keyalg RSA -keysize 4096 -validity 20000
   ```

   `muzik.jks` dosyasını yedekle. Diğer bilgisayara aynı dosyayı kopyala, yenisini üretme. Git'e girmez.

2. `local.properties` dosyasına ekle:

   ```
   muzik.keystore.path=muzik.jks
   muzik.keystore.password=PAROLAN
   ```

3. Derle ve kur (Windows'ta `gradlew.bat`):

   ```
   ./gradlew assembleDebug
   adb install -r app/build/outputs/apk/debug/app-debug.apk
   ```
