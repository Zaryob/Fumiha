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

**Yanıt: Hayır.**

Gerekçe:

- Fumiha'nın hesabı, sunucusu, analizi ve reklamı yoktur.
- Geliştiriciye ulaşan kullanıcı verisi yoktur.
- Kitaplar, okuma konumları, vurgular, notlar, defterler ve ayarlar cihazda kalır.
- İsteğe bağlı Google Drive ve iCloud eşitlemesi, veriyi **kullanıcının kendi bulut
  hesabına** yazar; geliştiricinin bu dosyalara erişimi yoktur.
- Yakındaki cihaza gönderme yalnız yerel ağda, iki cihaz arasında olur.

Bu nedenle "Data collected" ve "Data shared" bölümlerinde hiçbir veri türü
işaretlenmez. Formun "No" yanıtından sonra sorduğu güvenlik ve silme soruları aşağıdadır.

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
| Uygulama bilgileri ve performansı | Çökme raporlama/telemetri yok; ONNX Runtime telemetrisi kapatılmış ve başlatıcısı manifestten kaldırılmıştır |
| Cihaz veya diğer kimlikler | Reklam kimliği, cihaz kimliği veya parmak izi toplanmaz |

## 3. Veri kullanımı ve işleme

**Soru: Toplanan veriler şifreli olarak aktarılıyor mu?**

**Yanıt: Toplanan veri olmadığı için formda bu bölüm atlanır.** Yine de uygulamanın
yaptığı aktarımlar için doğru olan şudur:

- Google Drive eşitlemesi HTTPS (TLS) üzerinden Google'a gider.
- Calibre kataloğu kullanıcının seçtiği sunucuya gider; sunucu HTTPS ise TLS vardır,
  HTTP ise yoktur (kullanıcı seçer).
- Ses ve çeviri modeli indirmeleri HTTPS üzerinden yapılır.
- Yakındaki cihaza gönderme AES-256-GCM ile uçtan uca şifrelenir; anahtar QR koddadır.

**Soru: Veriler geçici olarak işleniyor mu?**

Hayır. Kalıcı veri geliştiriciye aktarılmaz. Cihazdaki veriler kullanıcı silene kadar
kalır; eşitleme kopyası kullanıcının kendi bulutunda durur.

**Soru: Veriler isteğe bağlı mı, zorunlu mu?**

Veri toplanmadığı için kapsam dışıdır. İşlevsel olarak: Drive ve iCloud eşitlemesi
isteğe bağlıdır; uygulama bağlanmadan tam çalışır.

## 4. Veri paylaşımı

**Soru: Veriler üçüncü taraflarla paylaşılıyor mu?**

**Yanıt: Hayır.**

- Reklam ağı, veri simsarı veya analiz sağlayıcısı yoktur.
- Google Drive ve iCloud, kullanıcının kendi hesabında kullandığı hizmetlerdir; veri
  geliştiriciye veya başka bir üçüncü tarafa satılmaz/paylaşılmaz.
- Calibre, kullanıcının kendi seçtiği sunucudur.
- Yakındaki cihaz, kullanıcının kendi cihazıdır; aktarım yerel ağda kalır.

## 5. Veri silme

**Soru: Kullanıcılar verilerinin silinmesini talep edebiliyor mu?**

**Yanıt: Evet.**

- **Drive kopyası:** Ayarlar → Eşitleme → "Bağlantıyı kes ve sil" — Drive dosyasını
  siler ve izni geri alır.
- **iCloud kopyası:** Ayarlar → Eşitleme → "Kapat ve sil".
- **Cihazdaki veriler:** Android Ayarlar → Uygulamalar → Fumiha → Depolama → Verileri
  temizle; veya uygulamayı kaldırma.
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
| Uygulama analiz/izleme içeriyor mu? | Hayır |
| Kullanıcı hesabı oluşturuluyor mu? | Hayır |
| Uygulama içi satın alma var mı? | Hayır |
| Çocuklara yönelik mi? | Genel amaçlı okuyucu; kişisel veri toplamaz (hedef kitle/yaş derecelendirmesi ayrı formda seçilir) |

## 7. İzinler ve Play beyanları

### `NEARBY_WIFI_DEVICES` (Android 13+)

- **Kullanım:** Yakındaki cihaza kitap gönderme sırasında yerel ağ bağlantısı ve gerekirse
  yerel erişim noktası.
- **Kanıt:** `neverForLocation` işaretlidir; konum çıkarımı yapılmaz.
- **Kullanıcıya gösterim:** İzin yalnız kullanıcı "Yakına gönder" dediğinde ve cihaz bir
  Wi-Fi ağında değilken istenir.

### `ACCESS_FINE_LOCATION` / `ACCESS_COARSE_LOCATION`

- `android:maxSdkVersion="32"` ile yalnız eski Android sürümlerinde geçerlidir.
- Android 12 ve öncesinde Wi-Fi taraması ve yerel erişim noktası için Android'in zorunlu
  tuttuğu izindir; Fumiha konum hesaplamaz, saklamaz veya göndermez.
- Android 13 ve sonrasında bu izinler istenmez; yerlerine `NEARBY_WIFI_DEVICES` kullanılır.

### Wi-Fi durumu

- `ACCESS_WIFI_STATE`: yerel ağda olup olmadığını anlamak.
- `CHANGE_WIFI_STATE`: gerekirse yerel, internetsiz erişim noktası açmak ve kapanınca
  kapatmak.

### Bildirimler ve ön plan hizmetleri

- `POST_NOTIFICATIONS`: sesli okuma ve ses hazırlama bildirimleri.
- `FOREGROUND_SERVICE_MEDIA_PLAYBACK`: `ReadAloudService`.
- `FOREGROUND_SERVICE_DATA_SYNC`: `VoicePrepareService`.
- Ayrıntılı beyan ve video senaryosu: `docs/store/foreground-services.md`.

### İstenmeyen/ilgisiz izinler

Manifest'te `BLUETOOTH`, `DUMP`, `WRITE_SETTINGS`, `READ_EXTERNAL_STORAGE`,
`WRITE_EXTERNAL_STORAGE` ve `SYSTEM_ALERT_WINDOW` açıkça kaldırılmıştır
(`tools:node="remove"`). Kamera, mikrofon, kişiler, SMS, çağrı geçmişi, takvim, sağlık
ve "tüm dosyalara erişim" izni yoktur.

## 8. Üçüncü taraf SDK'lar

| Bileşen | Veri toplar mı? | Not |
| --- | --- | --- |
| Google ML Kit (metin tanıma, çeviri) | Hayır (cihaz üstü işleme) | Çeviri modeli gerektiğinde Google'dan indirilir; çevrilecek metin gönderilmez |
| ONNX Runtime | Hayır | Telemetri kapatılmış; telemetri başlatıcısı manifestten kaldırılmış |
| AndroidX / Jetpack Compose | Hayır | Arayüz |
| Reklam/analiz/çökme SDK'sı | Yok | Firebase, Crashlytics, Sentry vb. yok |

## 9. Gönderim öncesi tutarlılık kontrolü

- [ ] `docs/privacy.md` ve `docs/privacy.en.md` yayımlanmış ve Play Console'a URL olarak
      girilmiş.
- [ ] Data safety yanıtları bu dosyayla ve gizlilik politikasıyla aynı.
- [ ] Foreground service beyanı ve video yüklenmiş.
- [ ] `NEARBY_WIFI_DEVICES` ve konum izinleri için mağaza girişinde gerekçe metni hazır.
- [ ] Uygulama "Data collected: No" dediği hâlde ağa veri gönderen bir özellik
      eklenmemiş (yeni sürümde kontrol et).
