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

### Verilen kararlar ve hesap/konsol adımları (Süleyman)

Dört karar da verildi ve kod tarafı depoda. Aşağıdaki adımlar hesap ve konsol
işleridir; sırayla yapılır.

> **Bu adımlar bitene kadar:** Google istemci kimliği verilmeden hiçbir release
> APK/AAB derlenemez (derleme açık bir hatayla durur; debug derlemesi çalışır ama Drive
> sunmaz). Apple portal adımları yapılmadan imzalı cihaz derlemesi profil aşamasında
> başarısız olur; imzasız CI derlemesi ve simülatör etkilenmez.

#### 1. Google Drive — **Karar verildi:** 1.0.0 Drive eşitlemesiyle çıkar; istemci kimliği olmadan release derlenmez

1. [ ] Google Cloud Console'da Fumiha için bir proje açın (ya da var olanı seçin) ve
       **Google Drive API**'yi etkinleştirin.
2. [ ] **OAuth onay ekranı** (Google Auth Platform → Branding/Audience): kullanıcı türü
       "External"; uygulama adı "Fumiha", destek e-postası, geliştirici iletişim
       e-postası, gizlilik politikası URL'si.
3. [ ] **Kapsam** (Data Access): yalnız `https://www.googleapis.com/auth/drive.appdata`
       ekleyin (`DriveSync.kt` yalnız bunu ister). Kapsamın hassas/kısıtlı sayılıp
       sayılmadığı konsolda görünen sınıfa göre belirlenir; doğrulama isteniyorsa
       başvurun.
4. [ ] Onay ekranını **"In production"** durumuna yayımlayın. "Testing" durumunda yalnız
       eklenen test kullanıcıları bağlanabilir ve oturum kısa sürede düşer.
5. [ ] **OAuth istemcisi** oluşturun. Kodun istediği: gizli anahtarı (client secret)
       olmayan, PKCE ile çalışan bir **yüklü uygulama** istemcisi. Yönlendirme adresi
       özel şemadır ve istemci kimliğinin ters çevrilmiş hâlinden üretilir
       (`com.googleusercontent.apps.<kimlik>:/oauth2redirect`; `DriveSync.kt`,
       `app/build.gradle.kts`, manifestteki `${googleRedirectScheme}`). Bu yüzden:
       istemci kimliği `….apps.googleusercontent.com` biçiminde olmalı, "Web application"
       türü **olmaz**, ve istemcide **özel URI şeması** açık olmalıdır. Konsolda bu,
       tür "Android" (paket adı `io.github.zaryob.fumiha`, imza sertifikasının SHA-1'i:
       hem upload anahtarı hem Play App Signing anahtarı için) seçilip gelişmiş
       ayarlardan "Custom URI scheme" etkinleştirilerek yapılır; konsol bunu sunmuyorsa
       orada özel şemayı kabul eden yüklü uygulama türünü seçin.
6. [ ] Kimliği depoya **girmeyen** `local.properties` dosyasına yazın:
       `fumiha.googleClientId=<kimlik>.apps.googleusercontent.com`
       (ya da derleme ortamında `FUMIHA_GOOGLE_CLIENT_ID`). Release derlemesi bunu
       `app/build.gradle.kts` içinde okur; `BuildConfig.GOOGLE_CLIENT_ID` ve yönlendirme
       şeması buradan üretilir. CI'daki release adımı gerçek bir istemciyi göstermeyen
       bir yer tutucu kullanır; o APK dağıtılmaz.
7. [ ] Gerçek cihazda, imzalı release yapısıyla deneyin: Ayarlar → Eşitleme → **Bağlan**
       (tarayıcıdan uygulamaya dönüyor), **Şimdi eşitle**, ikinci cihazda görünüyor,
       **Bağlantıyı kes ve sil** (Drive'daki kopya ve Google Hesabı'ndaki izin gidiyor).
8. [ ] **iOS için ayrı bir istemci:** Google Cloud Console → Credentials → Create
       credentials → OAuth client ID → tür **iOS**, bundle id `io.github.zaryob.fumiha`.
       Konsolun gösterdiği **client id** ile **iOS URL scheme** (ters çevrilmiş kimlik)
       değerlerini depoya girmeyen `ios/FumihaLocal.xcconfig` dosyasına yazın:
       `FUMIHA_GOOGLE_IOS_CLIENT_ID` ve `FUMIHA_GOOGLE_IOS_URL_SCHEME`. Dosya yoksa ya da
       bu iki değer boşsa iPhone/iPad'de Drive seçeneği görünmez; `version.xcconfig` dosyayı
       varsa içeri alır ve `Info.plist`'e geçirir. Aynı Drive API ve `drive.appdata`
       kapsamı kullanılır.
9. [ ] iPhone/iPad'de deneyin: Ayarlar → Eşitleme → **Google Drive → Bağlan** (sistem
       oturum açma sayfasından uygulamaya dönüyor), **Şimdi eşitle**, Android'le aynı
       hesapta tek kopya, **Bağlantıyı kes ve sil**.

#### 2. iCloud — **Karar verildi:** 1.0.0'da iCloud eşitlemesi görünür; yetki ve kapsayıcı `Fumiha.entitlements` içinde

1. [ ] Apple Developer → Certificates, Identifiers & Profiles → Identifiers → **iCloud
       Containers** → `iCloud.io.github.zaryob.fumiha` kapsayıcısını kaydedin.
2. [ ] Identifiers → App IDs → `io.github.zaryob.fumiha` → **iCloud** yeteneğini açın
       (portalın adlandırmasıyla "Include CloudKit support"; uygulama iCloud Documents
       kullanır) ve kapsayıcıyı bu App ID'ye atayın.
3. [ ] Provisioning profillerini yeniden üretin (geliştirme ve dağıtım) ya da Xcode'un
       otomatik imzalamasına bırakın.
4. [ ] Aynı Apple hesabına giriş yapmış iki Apple cihazında deneyin: Ayarlar → Eşitleme
       görünüyor, **Aç**, eşitle, öbür cihazda gör, **Kapat ve sil**. iCloud'a giriş
       yapmamış cihazda seçenek görünmemeli.

#### 3. iOS Hotspot Configuration — **Karar verildi:** iPhone, gönderen Android telefonun geçici ağına koddan katılır

1. [ ] Identifiers → App IDs → `io.github.zaryob.fumiha` → **Hotspot** (Hotspot
       Configuration) yeteneğini açın.
2. [ ] Provisioning profillerini yeniden üretin.
3. [ ] Deneyin: Android telefon hiçbir Wi-Fi'da değilken "Yakına gönder"; iPhone kodu
       okutuyor, iOS ağa katılmayı soruyor, kitap geliyor, sonra ağ bırakılıyor.

#### 4. Ses hazırlama hizmeti — **Karar verildi:** Android 15 ve sonrasında `mediaProcessing`, Android 14 ve öncesinde `dataSync`

1. [ ] Play Console → App content → **Foreground service permissions**: üç türü beyan
       edin — `mediaProcessing` ve `dataSync` (ikisi de `VoicePrepareService`),
       `mediaPlayback` (`ReadAloudService`).
2. [ ] Her tür için gerekçe metnini ve video bağlantısını
       [foreground-services.md](foreground-services.md) dosyasından alın.
3. [ ] Android 15/16 ve Android 10–14 cihazlarında "Bölümü dinlemeye hazırla"yı ekran
       kapalıyken deneyin.

### Gönderimden önce kapatılacak öbür işler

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

# Android: küçültülmüş sürüm derlemesi (imzasız da olsa hata yakalar).
# Google istemci kimliği ister: local.properties içinde fumiha.googleClientId ya da
# ortamda FUMIHA_GOOGLE_CLIENT_ID; yoksa derleme açık bir hatayla durur.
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
      (iPhone geçici ağa katılıyor; Hotspot Configuration yetkisi).
- [ ] Calibre: HTTP ve HTTPS sunucu; kimlik doğrulamalı sunucu.
- [ ] Drive eşitleme (Android ve iOS): bağlan, eşitle, ikinci cihazda gör, bağlantıyı kes ve sil.
- [ ] iCloud eşitleme (iOS, iCloud'a giriş yapmış cihaz): aç, eşitle, kapat ve sil.
- [ ] iOS'ta sağlayıcı seçimi: Drive açıkken iCloud'u açınca Drive kapanıyor; tersi de öyle.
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
      isteğe bağlıdır ve kullanıcının kendi Google hesabını kullanır); yerel ağ yalnız
      Calibre ve yakına gönderme için; ön plan hizmeti videosu eklendi.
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
      - iCloud ve Google Drive eşitlemesi isteğe bağlıdır; cihaz iCloud'a giriş
        yapmışsa iCloud, istemci kimliği ayarlıysa Drive görünür. İkisinden yalnız biri
        açık olabilir.
      - Hotspot Configuration yalnız, kitabı gönderen Android telefonun geçici ağına
        kullanıcının onayıyla bir kez katılmak içindir.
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
