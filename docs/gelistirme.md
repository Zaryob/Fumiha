# Geliştirme

## Gereksinimler

JDK 17, Android SDK Platform 36, Build Tools 35.0.0, Platform Tools. SDK yolu `ANDROID_HOME` ya da takip edilmeyen `local.properties` ile verilir.

## Derleme ve testler

```sh
./gradlew :app:assembleDebug :app:assembleDebugAndroidTest
./gradlew :app:testDebugUnitTest :data:testDebugUnitTest :app:lintDebug
./gradlew :app:connectedDebugAndroidTest
```

`bench` yapısı release koduyla derlenir ama debug anahtarıyla imzalanır; cihaza kurulup gerçek hızda denenmesi için.

## Google Play sürümü

Yükleme anahtarı depoya girmez. Kökte takip edilmeyen bir `keystore.properties` anahtarı tanımlar:

```properties
storeFile=../fumiha-upload.jks
storePassword=…
keyAlias=upload
keyPassword=…
```

Dosya varsa release yapısı bu anahtarla imzalanır, yoksa imzasız kalır.

```sh
./gradlew :app:bundleRelease
```

Çıktı `app/build/outputs/bundle/release/app-release.aab`. Bağımlılık değişince Hakkında'daki açık kaynak bildirimleri yeniden üretilir:

```sh
scripts/generate-licenses.py
```

CI her gönderimde derlemeyi, birim testlerini ve okuyucu entegrasyon testlerini çalıştırır (`.github/workflows/android.yml`).

## Emülatör profili

Note Air6 C'yi taklit etmek için API 36 emülatörü 1860 × 2480 px, 320 dpi. Kısa pencere davranışını denemek için ayrıca yatay 1640 × 780 px; ilk menü panelinin çöktüğü hata bu boyutta bulunmuştu.

Emülatör kalemi, basıncı, firmware mürekkebini ve panel yenilemesini göstermez. Kalem ve ekranla ilgili her değişiklik cihazda denenmeli.

## Ölçümler

```sh
ANDROID_SERIAL=emulator-5554 scripts/benchmark-cold-start.sh 3
```

Betik Android'in ilk karesini ve kataloğun tam çizildiği anı ayrı raporlar. Hedefler: 500+ kitaplık katalogda kullanılabilir ilk görünüm 2 sn altında, cihazda okunabilir yeni sayfa 300 ms altında. Emülatör ve cihaz sonuçları ayrı tutulur.

## Cihazda hata ayıklama

BOOX'ta kalem ve panel davranışını loglardan izlemek çoğu zaman ekrana bakmaktan daha güvenilir. Şekil sürükleme sorunu da ancak önizlemenin her karede zamanında çizildiği loglarda görülünce çözülebildi. [Şekil sürükleme](boox/sekil-surukleme.md)
