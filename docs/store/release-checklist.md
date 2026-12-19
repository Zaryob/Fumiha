# Fumiha 1.0.0 — Play ve App Store çıkış listesi

Amaç: Android (Google Play) ve iOS (App Store) sürümlerini **aynı gün** yayına vermek.
İmzalama adımı Süleyman'dadır; anahtar, parola ve dağıtım profili bu depoya girmez.

İlgili belgeler:

- Gizlilik: [../privacy.md](../privacy.md), [../privacy.en.md](../privacy.en.md)
- Data safety yanıtları: [data-safety.md](data-safety.md)
- Ön plan hizmeti beyanları: [foreground-services.md](foreground-services.md)

## 0. Sahiplik

| İş | Kimde |
| --- | --- |
| Sürüm numarası ve etiket | Depo bakımı |
| Android upload anahtarı ve AAB imzalama | **Süleyman** |
| iOS dağıtım sertifikası, profil ve arşiv imzalama | **Süleyman** |
| Play Console / App Store Connect gönderimi | **Süleyman** |
| Mağaza metinleri ve ekran görüntüleri | Depo + Süleyman onayı |

## 1. Çıkıştan önce (T-7 … T-1)

- [ ] Özellik dondurma: `main` üzerinde yalnız düzeltme; yeni özellik yok.
- [ ] `version.xcconfig` içinde `FUMIHA_VERSION_NAME = 1.0.0` ve `FUMIHA_VERSION_CODE`
      bir artırılmış. (Android ve iOS aynı dosyayı okur.)
- [ ] `CHANGELOG.md` içindeki `1.0.0` bölümü maddelerle doldurulmuş.
- [ ] Gizlilik politikası herkese açık bir URL'de yayımlanmış (GitHub Pages veya depo
      üzerinden); Play Console ve App Store Connect'e aynı URL girilmiş.
- [ ] Play Console "Data safety" formu [data-safety.md](data-safety.md) ile
      doldurulmuş.
- [ ] Ön plan hizmeti beyanları ve video yüklenmiş
      ([foreground-services.md](foreground-services.md)).
- [ ] Mağaza metinleri ve ekran görüntüleri TR/EN/JA hazır; ekran görüntülerinde kişisel
      kitap adı veya bildirim yok.
- [ ] Play "App content" bölümleri: reklam yok, hesap girişi yok, haber uygulaması değil,
      sağlık/finans/devlet uygulaması değil, COVID-19 izleme değil.
- [ ] Hedef kitle ve içerik derecelendirmesi formu doldurulmuş.
- [ ] Test cihazları hazır: Android 10, Android 15/16 telefon ve tablet; iPhone ve iPad.

### Açık kararlar (gönderimden önce kapatılacak)

- [ ] **Google istemcisi:** 1.0.0 yapısı `FUMIHA_GOOGLE_CLIENT_ID` (ya da
      `local.properties` içinde `fumiha.googleClientId`) ile mi derlenecek? Değer yoksa
      yapıda Drive eşitlemesi hiç görünmez. Verilecekse Google Cloud'da OAuth onay ekranı
      yayımlanmış ve `drive.appdata` kapsamı eklenmiş olmalı; istemci kimliği depoya
      girmez.
- [ ] **iCloud:** `iCloud.io.github.zaryob.fumiha` kapsayıcısı ve iCloud yetkisi
      (`ios/Fumiha/Fumiha.entitlements`) eklenecek mi? Bugünkü yetki dosyasında yalnız
      uygulama grubu var; bu hâliyle iCloud eşitlemesi görünmez.
- [ ] **iOS Hotspot Configuration yetkisi:** iPhone'un, gönderen Android telefonun açtığı
      geçici ağa koddan katılabilmesi bu yetkiyi ister; yetki dosyasında yok. Eklenmezse
      "Wi-Fi yokken Android'den iPhone'a gönderme" çalışmaz ve mağaza metninde
      vaat edilmemeli.
- [ ] **`dataSync` mi `mediaProcessing` mi:** `VoicePrepareService` türü için karar
      verildi ([foreground-services.md](foreground-services.md)).
- [ ] **Data safety — ML Kit:** Google'ın "ML Kit Android data disclosure" sayfası
      yeniden okundu, form ona göre dolduruldu ([data-safety.md](data-safety.md)).
- [ ] **Etiket denetimi:** `git tag -l 'v*'` ile `CHANGELOG.md` başlıkları bire bir
      eşleşiyor; her etiketin GitHub sürümü var; `v1.0.0` henüz atılmamış.

## 2. Yerel doğrulama (çıkış sabahı)

Depo temiz olmalı; derleme sürerken ağaçta değişiklik yapılmamalı.

```sh
# Üç dil eksiksiz mi?
python3 scripts/check-translations.py

# Android: derleme, birim testleri, veri testleri, lint
JAVA_HOME=/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home \
ANDROID_HOME=/opt/homebrew/share/android-commandlinetools \
./gradlew --console=plain :app:assembleDebug testDebugUnitTest \
  :data:testAndroidHostTest :app:lintDebug

# Android: küçültülmüş sürüm derlemesi (imzasız da olsa hata yakalar)
./gradlew --console=plain :app:assembleRelease
```

```sh
# iOS: ortak modüller ve veri testleri
./gradlew --console=plain :engine:compileKotlinIosArm64 :data:compileKotlinIosArm64 \
  :data:iosSimulatorArm64Test
./gradlew --console=plain :core-ui:compileKotlinIosArm64 :library:compileKotlinIosArm64 \
  :reader:compileKotlinIosArm64 :shared:compileKotlinIosArm64

# iOS: imzasız cihaz derlemesi
xcodebuild -project ios/Fumiha.xcodeproj -scheme Fumiha -configuration Release \
  -destination 'generic/platform=iOS' -derivedDataPath build/ios \
  CODE_SIGNING_ALLOWED=NO CODE_SIGNING_REQUIRED=NO CODE_SIGN_IDENTITY="" build
```

- [ ] Yukarıdaki komutların hepsi hatasız.
- [ ] CI (Android + iOS işleri) yeşil.

### Elle duman testi

- [ ] Temiz kurulum: hesap sormadan kütüphane açılıyor; klasör eklenip kitap açılıyor.
- [ ] PDF ve EPUB: okuma konumu kapatıp açınca korunuyor; vurgu/not kalıcı.
- [ ] Defter: sayfa yazma, silme, geri alma; PDF/Markdown dışa aktarma.
- [ ] Bildirim izni (Android 13+, temiz kurulum): sesli okuma ya da bölüm hazırlama ilk
      başlatıldığında soruluyor; reddedilince ikisi de çalışıyor.
- [ ] Sesli okuma: ekran kapalıyken sürüyor, bildirimden duraklat/bitir çalışıyor.
- [ ] "Bölümü dinlemeye hazırla": ekran kapalıyken ilerliyor, bildirim görünüyor, bitince
      okuma beklemiyor.
- [ ] Yakına gönder: aynı Wi-Fi'de çalışıyor; yanlış kodla açılmıyor; almadan önce
      soruyor.
- [ ] Yakına gönder, Wi-Fi yokken: Android → Android (alan telefon koddaki geçici ağa
      katılıyor; `CHANGE_NETWORK_STATE`), iPhone ↔ iPad (Multipeer), Android → iPhone
      (yalnız Hotspot Configuration yetkisi eklendiyse).
- [ ] Calibre: HTTP ve HTTPS sunucu; kimlik doğrulamalı sunucu.
- [ ] Drive eşitleme (yapıda etkinse): bağlan, eşitle, ikinci cihazda gör, bağlantıyı kes
      ve sil.
- [ ] iCloud eşitleme (iOS yapısında etkinse): aç, eşitle, kapat ve sil.
- [ ] Yedek al / geri yükle.
- [ ] Dil değiştir: TR, EN, JA; eksik metin yok.

## 3. İmzalama (Süleyman)

### Android

- [ ] Upload anahtarıyla imzalı **AAB** üretildi (`:app:bundleRelease`).
- [ ] İmza Gradle özelliklerinden okunuyor: `fumiha.storeFile`, `fumiha.storePassword`,
      `fumiha.keyAlias`, `fumiha.keyPassword`. Anahtar ve parola depoda veya CI
      günlüğünde yok.
- [ ] `versionCode` Play'deki son sürümden büyük; `versionName` 1.0.0.
- [ ] AAB, Play Console'a **internal testing** kanalına yüklendi.

### iOS

- [ ] Xcode arşivi dağıtım sertifikası ve profiliyle imzalandı.
- [ ] `MARKETING_VERSION` 1.0.0, `CURRENT_PROJECT_VERSION` artırılmış.
- [ ] Arşiv App Store Connect'e yüklendi (TestFlight).

## 4. Google Play gönderimi

- [ ] Uygulama içeriği: gizlilik politikası URL'si, data safety, ön plan hizmeti
      beyanları, reklam yok, hesap girişi yok.
- [ ] İzin beyanları: `NEARBY_WIFI_DEVICES` ve (yalnız Android 12 ve öncesi)
      konum izinleri için gerekçe metni; `neverForLocation` ve `maxSdkVersion=32`
      doğrulandı. Birleştirilmiş manifestteki izin listesi gizlilik politikasındaki
      tabloyla aynı.
- [ ] Mağaza girişi: kısa/uzun açıklama, ekran görüntüleri, öne çıkan görsel, uygulama
      simgesi; TR/EN/JA.
- [ ] Sürüm notları 1.0.0 için yazıldı.
- [ ] İçerik derecelendirmesi ve hedef kitle tamamlandı.
- [ ] Ülke/bölge dağıtımı seçildi.
- [ ] İnceleme için notlar: Fumiha hesabı yok; tüm özellikler girişsiz (Drive eşitlemesi
      yapıda varsa isteğe bağlıdır); yerel ağ yalnız Calibre ve yakına gönderme için; ön
      plan hizmeti videosu eklendi.
- [ ] **Aşamalı yayın**: %10 → %50 → %100.

## 5. App Store gönderimi

- [ ] App Privacy: "Data Not Collected". `ios/Fumiha/PrivacyInfo.xcprivacy` ile uyumlu
      (`NSPrivacyTracking = false`, toplanan veri türleri boş).
- [ ] Yaş derecelendirmesi dolduruldu.
- [ ] İhracat uyumluluğu: `ITSAppUsesNonExemptEncryption = false` ile aynı yanıt.
- [ ] Mağaza girişi ve ekran görüntüleri TR/EN/JA; iPhone ve iPad boyutları.
- [ ] İnceleme notları:
      - Hesap ve giriş yok.
      - Yerel ağ izni Calibre sunucusu ve yakındaki cihaza kitap gönderme içindir.
      - Sesli okuma arka planda `audio` modunu kullanır.
      - iCloud eşitlemesi isteğe bağlıdır ve yalnız kapsayıcı yapılandırıldıysa görünür;
        Drive eşitlemesi iOS'ta yoktur.
- [ ] TestFlight'ta 1.0.0 doğrulandı.
- [ ] İncelemeye gönderildi.
- [ ] **Aşamalı yayın** (phased release) açık.

## 6. Aynı gün çıkış

- [ ] İki mağaza da "Ready for review / In review" durumunda; biri diğerini beklemiyor.
- [ ] Yayın onayı geldiğinde önce Play aşamalı yayını, sonra App Store aşamalı yayını
      başlatıldı.
- [ ] Duyuru, iki mağazada da sürüm görünür olduktan sonra yapıldı.
- [ ] İzleme: Play Console Android vitals ve App Store Connect çökme raporları (uygulama
      içi analiz yok).
- [ ] Geri dönüş planı: Play'de aşamalı yayını durdur; App Store'da sürümü duraklat.
      Önceki AAB/IPA arşivde hazır.

## 7. Çıkış sonrası

- [ ] `v1.0.0` etiketi atıldı ve push edildi (Süleyman).
- [ ] GitHub sürümü ve `CHANGELOG.md` yayımlandı.
- [ ] Gizlilik politikası URL'si hâlâ erişilebilir.
- [ ] İlk hafta: mağaza yorumları ve çökme raporları izlendi; düzeltmeler 1.0.1'e.
