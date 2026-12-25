# Play Console — Data safety formu yanıt taslağı

Bu dosya, Fumiha 1.0.0 için Google Play "Data safety" formunun soru soru yanıtlarını
hazırlar. Dayanak: `AndroidManifest.xml`, `DriveSync.kt`, `NearbyShare.kt`,
`CalibreCatalogModel.kt`, `NeuralVoiceStore.kt`, `OfflineTranslator.kt`,
`VoicePrepare.kt`, `ReadAloudService.kt` ve `docs/privacy.md`.

> Not: Play formunun metni zaman zaman değişir. Aşağıdaki yanıtlar, formun bugünkü
> bölümlerine göre yazılmıştır; gönderim sırasında etiketler birebir eşleşmiyorsa
> **anlamı** koruyarak uyarlayın, yanıtı değiştirmeyin.

## 1. Veri toplama ve paylaşma

**Soru: Uygulamanız gerekli kullanıcı verisi türlerinden herhangi birini topluyor veya
paylaşıyor mu?**

**Yanıt: Evet — yalnız Google ML Kit'in kendi tanılama verisi için.**

Gerekçe:

- Fumiha'nın hesabı, sunucusu, analizi ve reklamı yoktur.
- Geliştiriciye ulaşan kullanıcı verisi yoktur.
- Kitaplar, okuma konumları, vurgular, notlar, defterler ve ayarlar cihazda kalır.
- İsteğe bağlı Google Drive ve iCloud eşitlemesi, veriyi **kullanıcının kendi bulut
  hesabına** yazar; geliştiricinin bu dosyalara erişimi yoktur. Dosyada okuma
  süreleri ve Fumiha'nın cihaza verdiği kimlik de bulunur. Drive eşitlemesi
  Android'in yanında iPhone ve iPad'de de vardır; eşitleme belirteci Android'de
  Keystore ile şifrelenir, Apple cihazlarında yalnız o cihazda okunabilen Keychain
  kaydı olarak tutulur.
- Yakındaki cihaza gönderme yalnız yakındaki iki cihaz arasında olur: aynı yerel ağda ya
  da gönderen telefonun açtığı internetsiz erişim noktasında.
- **Ancak** uygulama metin tanıma ve çeviri için Google ML Kit'i içerir
  (`com.google.mlkit:text-recognition`, `com.google.mlkit:translate`). Bu SDK, kendi
  çalışmasına ilişkin tanılama verisini Google'a gönderir: cihaz ve uygulama bilgisi,
  kurulum kimliği, performans ve hata verisi. Kitap metni ve çevrilen metin gönderilmez.
  Uygulama bu gönderimi kapatmaz; kullanıcı da kapatamaz.

"Data collected" bölümünde işaretlenecekler:

| Play veri türü | Toplanıyor | Paylaşılıyor | İsteğe bağlı mı | Amaç |
| --- | --- | --- | --- | --- |
| App info and performance → Diagnostics (ve Crash logs, hata verisi için) | Evet | Hayır | Hayır (zorunlu) | Analytics; App functionality |
| Device or other IDs (kurulum kimliği) | Evet | Hayır | Hayır (zorunlu) | Analytics; App functionality |

Başka hiçbir veri türü işaretlenmez.

> **Dayanak ve yeniden kontrol:** Bu yanıt Google'ın yayımladığı "ML Kit Android data
> disclosure" sayfasına dayanır, uygulamanın ağ trafiği ölçülerek doğrulanmamıştır. Form
> doldurulurken o sayfa yeniden okunmalı; veri türleri, amaçlar ve "paylaşım" yanıtı
> sayfadaki güncel metne göre düzeltilmelidir.

## 2. Toplanmayan veri türleri (gerekirse açıklama için)

| Play veri türü | Neden toplanmıyor |
| --- | --- |
| Kişisel bilgiler (ad, e-posta, telefon, adres, kimlik) | Hesap, kayıt ve e-posta girişi yok |
| Konum | Konum izni yalnız Android 12 ve öncesinde Wi-Fi taraması/yerel erişim noktası için istenir; konum çıkarılmaz ve gönderilmez |
| Finansal bilgiler | Ödeme, abonelik veya satın alma yok |
| Sağlık ve fitness | İlgili özellik yok |
| Mesajlar, kişiler, takvim, çağrı geçmişi | İlgili izin ve özellik yok |
| Fotoğraflar ve videolar | Kamera/galeri izni yok; kapaklar kullanıcının kendi kitap dosyalarından cihazda üretilir |
| Ses kayıtları | Mikrofon izni yok. Sesli okuma metni cihazda sese çevirir, kayıt yapmaz |
| Dosyalar ve belgeler | Açılan kitaplar kullanıcının seçtiği yerel dosyalardır; geliştiriciye yüklenmez. Eşitleme açılırsa yalnız kullanıcının kendi Drive/iCloud kopyasına yazılır |
| Uygulama etkinliği (kullanım, arama geçmişi) | Analiz/izleme yok; okuma konumları cihazda ve kullanıcının kendi bulutunda kalır |
| Web tarama geçmişi | Tarayıcı yok; Calibre kataloğu yalnız kullanıcının girdiği sunucuya bağlanır |

Aşağıdaki iki tür **toplanır** (yalnız ML Kit'in tanılama verisi olarak; bkz. bölüm 1):

| Play veri türü | Durum |
| --- | --- |
| Uygulama bilgileri ve performansı | Geliştiricinin çökme raporlaması/telemetrisi yok; ONNX Runtime telemetrisi kodda kapatılmış ve başlatıcısı manifestten kaldırılmıştır. Google ML Kit kendi tanılama, performans ve hata verisini Google'a gönderir |
| Cihaz veya diğer kimlikler | Reklam kimliği, cihaz kimliği veya parmak izi toplanmaz. ML Kit'in kurulum kimliği Google'a gider |

## 3. Veri kullanımı ve işleme

**Soru: Toplanan veriler şifreli olarak aktarılıyor mu?**

**Yanıt: Evet.** ML Kit'in tanılama verisi Google'a şifreli bağlantıyla gider (Google'ın
açıklamasına göre; yeniden kontrol edin). Uygulamanın öbür aktarımları için doğru olan
şudur:

- Google Drive eşitlemesi HTTPS (TLS) üzerinden Google'a gider.
- Calibre kataloğu kullanıcının seçtiği sunucuya gider; sunucu HTTPS ise TLS vardır,
  HTTP ise yoktur (kullanıcı seçer).
- Ses ve çeviri modeli indirmeleri HTTPS üzerinden yapılır.
- Yakındaki cihaza gönderme AES-256-GCM ile uçtan uca şifrelenir; anahtar QR koddadır.
- Kalıcı Drive oturum belirteci cihazda Android Keystore anahtarıyla şifreli saklanır;
  kısa ömürlü erişim belirteci uygulamanın özel alanında durur.

**Soru: Veriler geçici olarak işleniyor mu?**

Hayır. Kalıcı veri geliştiriciye aktarılmaz. Cihazdaki veriler kullanıcı silene kadar
kalır; eşitleme kopyası kullanıcının kendi bulutunda durur. ML Kit tanılama verisinin
Google'da ne kadar tutulduğu Google'ın açıklamasına tabidir.

**Soru: Veriler isteğe bağlı mı, zorunlu mu?**

ML Kit tanılama verisi **zorunludur**: kullanıcı kapatamaz. İşlevsel olarak: Drive ve
iCloud eşitlemesi isteğe bağlıdır; uygulama bağlanmadan tam çalışır. Drive eşitlemesi
kullanıcı "Bağlan" deyene kadar kapalıdır; bağlandıktan sonra uygulama açılırken,
çıkarken ve "Şimdi eşitle" denince eşitler. Drive eşitlemesi Android'in yanında
iPhone ve iPad'de de vardır; Apple cihazlarında Drive ile iCloud birlikte açık
olabilir.

## 4. Veri paylaşımı

**Soru: Veriler üçüncü taraflarla paylaşılıyor mu?**

**Yanıt: Hayır.**

- Reklam ağı, veri simsarı veya geliştiricinin seçtiği bir analiz sağlayıcısı yoktur.
- ML Kit tanılama verisi SDK'nın sağlayıcısı olan Google'a gider; Play'in tanımında
  hizmet sağlayıcıya aktarım "paylaşım" sayılmaz (formu doldururken Google'ın ML Kit
  açıklamasıyla yeniden kontrol edin).
- Google Drive ve iCloud, kullanıcının kendi hesabında kullandığı hizmetlerdir; veri
  geliştiriciye veya başka bir üçüncü tarafa satılmaz/paylaşılmaz.
- Calibre, kullanıcının kendi seçtiği sunucudur.
- Yakındaki cihaz, kullanıcının kodu gösterdiği cihazdır; aktarım iki cihaz arasında
  kalır.
- Paylaşım menüsü, başka uygulamada açma, panoya kopyalama, yedek ve dışa aktarma yalnız
  kullanıcının kendi eylemiyle olur.

## 5. Veri silme

**Soru: Kullanıcılar verilerinin silinmesini talep edebiliyor mu?**

**Yanıt: Evet.**

- **Drive kopyası:** Ayarlar → Eşitleme → "Bağlantıyı kes ve sil" — Drive dosyasını
  siler ve izni geri alır (Android, iPhone ve iPad). İnternet bağlantısı ister; bağlantı
  yoksa cihaz hesabı unutur
  ama Drive'daki kopya ve izin kalabilir. O durumda kopya Google Drive ayarlarından, izin
  Google Hesabı'ndan kaldırılır.
- **iCloud kopyası:** Ayarlar → Eşitleme → "Kapat ve sil" (yalnız Apple cihazları).
- **Cihazdaki veriler:** Android Ayarlar → Uygulamalar → Fumiha → Depolama → Verileri
  temizle; veya uygulamayı kaldırma. Kullanıcının kendi klasörlerindeki kitap dosyaları
  ve dışa aktardığı dosyalar silinmez.
- ML Kit tanılama verisi geliştiricide değil Google'dadır; geliştirici onu silemez.
- Hesap olmadığı için "hesap silme" adımı yoktur.
- Uygulama zaten kaldırıldıysa kopya, Google Drive veya iCloud hesabının kendi
  arayüzünden silinebilir.

Play'in "data deletion request" bölümünde hesap gerektirmeyen bir uygulama olduğu ve
silme yolunun uygulama içinde bulunduğu belirtilir. Silme URL'si gerekiyorsa
`docs/privacy.md` yayımlanmış adresi verilebilir.

## 6. Reklam, analiz ve hesap

| Soru | Yanıt |
| --- | --- |
| Uygulama reklam içeriyor mu? | Hayır |
| Uygulama analiz/izleme içeriyor mu? | Geliştiricinin analizi/izlemesi yok; ML Kit'in kendi tanılama ölçümleri var (bölüm 1) |
| Kullanıcı hesabı oluşturuluyor mu? | Hayır |
| Uygulama içi satın alma var mı? | Hayır |
| Çocuklara yönelik mi? | Genel amaçlı okuyucu; kişisel veri toplamaz (hedef kitle/yaş derecelendirmesi ayrı formda seçilir) |

## 7. İzinler ve Play beyanları

### `NEARBY_WIFI_DEVICES` (Android 13+)

- **Kullanım:** Yakındaki cihaza kitap gönderirken, telefon bir Wi-Fi ağında değilse
  yerel, internetsiz erişim noktası açmak.
- **Kanıt:** `neverForLocation` işaretlidir; konum çıkarımı yapılmaz.
- **Kullanıcıya gösterim:** İzin yalnız kullanıcı "Yakına gönder" dediğinde ve cihaz bir
  Wi-Fi ağında değilken istenir.

### `ACCESS_FINE_LOCATION` / `ACCESS_COARSE_LOCATION`

- `android:maxSdkVersion="32"` ile yalnız eski Android sürümlerinde geçerlidir.
- Android 12 ve öncesinde Wi-Fi taraması ve yerel erişim noktası için Android'in zorunlu
  tuttuğu izindir; Fumiha konum hesaplamaz, saklamaz veya göndermez.
- Android 13 ve sonrasında bu izinler istenmez; yerlerine `NEARBY_WIFI_DEVICES` kullanılır.

### Wi-Fi durumu

- `ACCESS_WIFI_STATE`, `CHANGE_WIFI_STATE`: gönderen telefonda yerel, internetsiz erişim
  noktasını açıp kapatmak; alan telefonda koddaki o ağa (kullanıcı onayıyla) katılmak.
- `CHANGE_NETWORK_STATE`: alan telefonda koddaki geçici ağa katılmak.
- `ACCESS_NETWORK_STATE`: telefonun Wi-Fi'da olup olmadığını ve bağlantının kotalı olup
  olmadığını öğrenmek.

### `WRITE_SETTINGS`

- Yalnız BOOX cihazlarda, bir kitap açıkken sorulur. Cihazın uyku süresi okuma uyku
  zamanlayıcısına göre ayarlanır, kitaptan çıkınca eski süre geri konur.
- Reddedilirse uygulama çalışır, cihaz kendi süresinde uyur.

### Bildirimler ve ön plan hizmetleri

- `POST_NOTIFICATIONS`: sesli okuma ve ses hazırlama bildirimleri. Android 13 ve
  sonrasında, okuyucu sesli okumayı ya da bölüm hazırlamayı ilk başlattığında sorulur;
  reddedilirse ikisi de çalışır, yalnız bildirim görünmez.
- `FOREGROUND_SERVICE_MEDIA_PLAYBACK`: `ReadAloudService`.
- `FOREGROUND_SERVICE_MEDIA_PROCESSING`: `VoicePrepareService`, Android 15 ve sonrası.
- `FOREGROUND_SERVICE_DATA_SYNC`: `VoicePrepareService`, Android 14 ve öncesi.
- Ayrıntılı beyan ve video senaryosu: `docs/store/foreground-services.md`.

### İstenmeyen/ilgisiz izinler

Manifest'te `BLUETOOTH`, `DUMP`, `READ_EXTERNAL_STORAGE`,
`WRITE_EXTERNAL_STORAGE` ve `SYSTEM_ALERT_WINDOW` açıkça kaldırılmıştır
(`tools:node="remove"`). Kamera, mikrofon, kişiler, SMS, çağrı geçmişi, takvim, sağlık
ve "tüm dosyalara erişim" izni yoktur.

## 8. Üçüncü taraf SDK'lar

| Bileşen | Veri toplar mı? | Not |
| --- | --- | --- |
| Google ML Kit (metin tanıma, çeviri) ve onunla gelen Google Play services temel/veri aktarım bileşenleri | **Evet** — SDK'nın kendi tanılama verisi: cihaz ve uygulama bilgisi, kurulum kimliği, performans ve hata verisi | İşleme cihaz üstüdedir; kitap metni ve çevrilen metin gönderilmez. Çeviri modeli kullanıcı onaylayınca Google'dan indirilir. Google'ın "ML Kit Android data disclosure" sayfasına göre beyan edilir; form doldurulurken yeniden kontrol edin |
| ONNX Runtime | Hayır | Telemetri kodda kapatılmış; telemetri başlatıcısı manifestten kaldırılmış |
| EPUB motoru (açık kaynak okuma kitaplığı) | Hayır | EPUB sayfalarının ağdan yükleme yapması uygulamada engellenir |
| pdfium tabanlı PDF kitaplığı (`pdfiumandroid`) | Bilinen bir veri toplaması yok | Yerel PDF işleme |
| `jsoup`, `commons-compress`, `xz` | Hayır | Yerel HTML ayrıştırma ve arşiv açma; ağ kullanılmaz |
| Onyx BOOX SDK (`onyxsdk-device`, `onyxsdk-pen`) | Bilinen bir veri toplaması yok — ikili paket incelenemedi | E-ink ekran ve kalem denetimi. SDK'nın istediği depolama ve üstte çizme izinleri manifestten kaldırılmıştır; sistem ayarı izni uyku süresi için kullanılır (bölüm 7) |
| `hiddenapibypass` | Bilinen bir veri toplaması yok — ikili paket incelenmedi | Yalnız cihaz içi sistem çağrıları için |
| AndroidX / Jetpack Compose / Jetpack Ink | Hayır | Arayüz ve mürekkep |
| Reklam/analiz/çökme SDK'sı | Yok | Geliştiricinin eklediği Firebase Analytics, Crashlytics, Sentry vb. yok |

## 9. Gönderim öncesi tutarlılık kontrolü

- [ ] `docs/privacy.md` ve `docs/privacy.en.md` yayımlanmış ve Play Console'a URL olarak
      girilmiş.
- [ ] Data safety yanıtları bu dosyayla ve gizlilik politikasıyla aynı.
- [ ] Foreground service beyanı ve video yüklenmiş.
- [ ] `NEARBY_WIFI_DEVICES` ve konum izinleri için mağaza girişinde gerekçe metni hazır.
- [ ] Google'ın "ML Kit Android data disclosure" sayfası yeniden okunmuş; bölüm 1'deki
      veri türleri, amaçlar ve paylaşım yanıtı ona göre düzeltilmiş.
- [ ] Beyan edilenin dışında ağa veri gönderen bir özellik veya SDK eklenmemiş (yeni
      sürümde kontrol et).
