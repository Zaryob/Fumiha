# Geliştirme

## Gereksinimler

JDK 17, Android SDK Platform 37, Build Tools 36.0.0, Platform Tools. SDK yolu `ANDROID_HOME` ya da takip edilmeyen `local.properties` ile verilir.

## Derleme ve testler

```sh
./gradlew :app:assembleDebug :app:assembleDebugAndroidTest
./gradlew :app:testDebugUnitTest :data:testDebugUnitTest :app:lintDebug
./gradlew :app:connectedDebugAndroidTest
```

`bench` yapısı release koduyla derlenir ama debug anahtarıyla imzalanır; cihaza kurulup gerçek hızda denenmesi için.

## Açık kaynak bildirimleri ve CI

Bağımlılık değişince Hakkında'daki açık kaynak bildirimleri yeniden üretilir:

```sh
scripts/generate-licenses.py
```

CI her gönderimde debug ve release yapılarını derler, birim testlerini ve lint'i çalıştırır; okuyucu ve PDF testlerini Android 10 (API 29) ile Android 16 (API 36) emülatörlerinde dener (`.github/workflows/android.yml`). API 35'ten önce PDF metnini Pdfium, sonrasında Android'in kendisi verir; iki sürüm bu yüzden ayrı denenir. Sürüm imzalamak ve yayınlamak CI'da yapılmaz, anahtar depoda ve GitHub'da durmaz.

Onyx SDK eski destek kütüphanesine bağlı olduğu için `android.enableJetifier` gerekir. Android Gradle eklentisi 10 bu ayarı kaldırıyor; ona geçmeden önce Onyx bağımlılığının çözülmesi gerekir.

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
