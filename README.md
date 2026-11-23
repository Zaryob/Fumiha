# Fumiha

**フミハ — Let words take flight.**

Fumiha, e-ink tabletler için bir kitaplık, okuyucu ve çalışma defteri. Ana hedef BOOX Note Air6 C; uygulama Android 8.0 (API 26) ve üzerinde, BOOX olmayan cihazlarda da standart Android yollarıyla çalışır.

Ad iki Japonca sözcükten geliyor: *fumi* (文, yazı, mektup) ve *ha* (羽, kanat, tüy). Okuduğun yazı ile tüy kalemle yazdığın not aynı yerde buluşsun diye.

## Ne yapar

- **Kitaplık.** Android klasör izniyle kitapları bulur; kapak ve liste görünümü, raflar, arama, okuma ilerlemesi.
- **Okuyucu.** PDF, EPUB, CBZ, sıkıştırmasız CBR, TXT, FB2 ve DRM'siz MOBI. Taranmış PDF'lerde cihaz içi OCR, çevrimdışı sözlük, sesli okuma.
- **Kalem.** Kitap sayfasına, deftere ve hızlı nota aynı mürekkeple yazılır. BOOX'ta mürekkebi cihazın kendi kalem motoru çizer.
- **Defter.** Kitaptan alıntıları, el yazısını ve klavye notlarını aynı kâğıtta toplar; alıntıdan kitaptaki yerine dönülür.

## Derleme

JDK 17 ve Android SDK Platform 36 gerekir. `ANDROID_HOME` ya da takip edilmeyen `local.properties` içinde `sdk.dir` tanımlı olmalı.

```sh
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest :data:testDebugUnitTest :app:lintDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Ayrıntılar için [docs/](docs/README.md).
