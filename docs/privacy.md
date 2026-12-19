# Fumiha Gizlilik Politikası

Son güncelleme: 19 Aralık 2026

Fumiha bir kitap okuyucu, el yazısı defteri ve kütüphanedir. Bu politika, Fumiha'nın
Android ve iOS sürümlerinde hangi verilerin nerede tutulduğunu ve hangi izinleri neden
istediğini anlatır. Aynı metnin İngilizcesi [privacy.en.md](privacy.en.md) dosyasındadır.

## Kısa özet

- **Fumiha hesabı yoktur.** Kayıt, e-posta adresi veya parola ile giriş yoktur.
- **Fumiha'nın sunucusu yoktur.** Uygulama sizin cihazınız ile seçtiğiniz hizmetler
  arasında doğrudan çalışır.
- **Analiz, reklam, izleme ve çökme raporlama yoktur.** Geliştirici, uygulamanın
  kullanımına ilişkin veri toplamaz.
- Kitaplarınız, okuma konumlarınız, vurgularınız, notlarınız ve defterleriniz
  **cihazınızda** kalır. Yalnız siz açarsanız Google Drive veya iCloud eşitlemesiyle
  **kendi** bulut hesabınıza yazılır.
- Uygulamayı bağlanmadan, tam olarak kullanabilirsiniz.

## Cihazda tutulan veriler

Aşağıdakiler cihazın uygulama alanında tutulur ve Fumiha'nın geliştiricisine gönderilmez:

- Açtığınız kitaplar ve dosyalar; kütüphane kayıtları, kapaklar ve okuma konumları.
- Vurgular, notlar, yer imleri, el yazısı mürekkebi ve çalışma defterleri.
- Ayarlar, okuma tercihleri, sözlükler, yazı tipleri ve sesli okuma için indirilen
  ses modelleri.
- Calibre sunucunuzun adresi. Sunucu parolası yalnız bağlantı sırasında bellekte
  tutulur ve Calibre penceresi kapandığında silinir; kullanıcı adı da yalnız bellekte
  tutulur, diske yazılmaz.

Android'de uygulama yedeği kapalıdır (`android:allowBackup="false"`); veriler Google
yedeklemesine veya cihazdan cihaza kopyalamaya alınmaz. Uygulamayı kaldırmak ya da
Android ayarlarından uygulama verilerini temizlemek bu verileri siler. iOS'ta uygulamayı
silmek, uygulamanın kendi verilerini siler.

## İsteğe bağlı Google Drive eşitlemesi

Drive eşitlemesi varsayılan olarak kapalıdır ve yalnız siz "Bağlan" dediğinizde çalışır.
Fumiha, Google'ın tarayıcıdaki onay ekranını açar ve yalnız
`https://www.googleapis.com/auth/drive.appdata` (`drive.appdata`) iznini ister. Bu izin,
Drive'ınızdaki **gizli uygulama klasörüne** (`appDataFolder`) erişir; Fumiha bu klasörün
dışındaki hiçbir dosyayı görmez ve bu klasör yalnız uygulamaya görünür.

Eşitlenen tek dosya `fumiha-sync.json` şunları taşır:

- Kütüphane bilgileri: kitap üst verileri, raflar, okuma konumları ve ilerleme.
- Okuma ayarları.
- Vurgular, notlar, yer imleri, el yazısı ve çalışma defteri sayfaları.

Kitap dosyaları, ses modelleri ve sözlükler eşitlenmez; her cihazda kalır. Dosya sizin
Drive kotanızda durur ve Google'ın kendi hizmet şartlarına tabidir. Geliştiricinin bu
dosyaya erişimi yoktur.

Google oturum belirteci cihazda Android Keystore içindeki bir anahtarla şifrelenerek
(AES-GCM) saklanır. "Ayarlar → Eşitleme → Bağlantıyı kes ve sil" hem Drive'daki kopyayı
siler hem de Fumiha'nın iznini geri alır.

## İsteğe bağlı iCloud eşitlemesi

iCloud eşitlemesi yalnız Apple cihazlarında ve o sürümde iCloud kapsayıcısı
yapılandırılmışsa görünür; varsayılan olarak kapalıdır. Açtığınızda Google Drive
eşitlemesiyle aynı içeriği taşıyan tek bir dosya, Fumiha'nın kendi iCloud kapsayıcısında
(`iCloud.io.github.zaryob.fumiha`) ve Dosyalar uygulamasında görünmeyen bir klasörde
tutulur. Veri Apple'ın iCloud hizmetinde, Apple'ın kendi şartlarına tabidir; geliştirici
bu dosyaya erişemez. "Kapat ve sil" iCloud'daki kopyayı siler; cihazdaki veriler kalır.

## Yakındaki cihaza kitap gönderme

Bu özellik isteğe bağlıdır ve yalnız aynı yerel ağdaki cihazlar arasında çalışır; hiçbir
sunucudan geçmez. Gönderen cihaz yerel ağda kendini mDNS ile duyurur ve ekranda bir QR
kod gösterir. Kodun içindeki `fumiha://receive` bağlantısı; adresi, bağlantı noktasını,
hizmet adını ve **yalnız o gönderim için üretilmiş 32 baytlık bir anahtarı** taşır.

Kitap, o anahtardan ve bağlantı sırasında alınan 16 rastgele bayttan türetilen oturum
anahtarıyla **AES-256-GCM** ile şifrelenmiş çerçeveler hâlinde aktarılır. Kodu görmeyen
bir cihaz veriyi çözemez; değiştirilmiş bir bayt fark edilir. Çevrede Wi-Fi yoksa telefon
yalnız yerel, internetsiz bir erişim noktası açabilir; bu da yine cihazlar arasında kalır.

## Ağ erişimi ve üçüncü taraf hizmetler

`INTERNET` izni şu işler için kullanılır:

- **Google Drive eşitlemesi:** yalnız siz bağlandıysanız, doğrudan Google'a.
- **Calibre kataloğu:** sizin girdiğiniz Calibre sunucusuna. Sunucu adresi cihazda
  saklanır; kullanıcı adı ve parola yalnız o sunucuya gönderilir. Sunucunuz HTTP ise
  trafik şifrelenmez; HTTPS kullanmanız önerilir.
- **Doğal ses modeli indirme:** ses modeli dosyaları Fumiha'nın GitHub sürüm sayfasından
  ve modelin yayıncısının (Hugging Face) sayfasından indirilir. Kitap metniniz bu
  isteklerle gönderilmez.
- **Çeviri modeli indirme:** cihaz üstü çeviri için ML Kit, gerektiğinde Google'dan dil
  modeli indirir. Çevrilecek metin cihazda işlenir ve Google'a gönderilmez.
- **Yerel ağ:** yakındaki cihazla kitap aktarımı için yerel soketler.

Bu indirmelerde sunucular, her İnternet bağlantısında olduğu gibi IP adresi ve istek
bilgisi görür; bu bilgiler ilgili hizmetin kendi gizlilik politikasına tabidir.

`ACCESS_NETWORK_STATE` yalnız ağın durumunu öğrenmek için kullanılır.

## Cihazda işlenen içerik

- Taranmış PDF sayfalarındaki metin, cihaz üstü ML Kit (Android) veya Vision (iOS) ile
  tanınır.
- Çeviri, cihaz üstü ML Kit (Android) veya Apple Translation (iOS) ile yapılır.
- Sesli okuma, cihazın kendi ses motoruyla ya da cihazda çalışan ONNX Runtime doğal ses
  modeliyle üretilir.

Bu içerik geliştiriciye veya üçüncü bir sunucuya gönderilmez.

## İzinler

Android:

| İzin | Neden |
| --- | --- |
| `INTERNET`, `ACCESS_NETWORK_STATE` | Drive eşitlemesi, Calibre, model indirmeleri, yerel aktarım |
| `ACCESS_WIFI_STATE`, `CHANGE_WIFI_STATE` | Yerel ağdaki cihazı bulmak ve gerekirse yerel erişim noktası açmak |
| `NEARBY_WIFI_DEVICES` (`neverForLocation`) | Android 13 ve sonrasında yakındaki cihazla kitap gönderme |
| `ACCESS_FINE_LOCATION`, `ACCESS_COARSE_LOCATION` (yalnız Android 12 ve öncesi) | Android'in o sürümlerde Wi-Fi taraması ve yerel erişim noktası için istediği izin; konum çıkarımı için kullanılmaz |
| `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MEDIA_PLAYBACK`, `FOREGROUND_SERVICE_DATA_SYNC` | Ekran kapalıyken sesli okuma ve ses hazırlama |
| `POST_NOTIFICATIONS` | Sesli okuma ve hazırlama bildirimleri |
| `WAKE_LOCK` | Kitap okunurken/hazırlanırken cihazı uyanık tutmak |

Kamera izni istenmez. QR kod uygulama tarafından gösterilir; kodu başka bir kamera
uygulamasıyla okutup bağlantıyı Fumiha'da açabilirsiniz.

iOS'ta yerel ağ izni, Calibre sunucusuna ve yakındaki cihazlara bağlanmak için istenir;
sesli okuma arka planda ses çalmak üzere `audio` arka plan modunu kullanır.

## Verilerinizi silme

- **Drive kopyası:** Ayarlar → Eşitleme → "Bağlantıyı kes ve sil". Bu işlem Drive'daki
  `fumiha-sync.json` dosyasını siler ve Fumiha'nın iznini geri alır.
- **iCloud kopyası:** Ayarlar → Eşitleme → "Kapat ve sil".
- **Cihazdaki her şey:** Android'de Ayarlar → Uygulamalar → Fumiha → Depolama → Verileri
  temizle; iOS'ta uygulamayı silin. Uygulamayı kaldırmak cihazdaki kütüphaneyi, notları
  ve ayarları siler.
- Cihazı kaybettiyseniz veya uygulamayı zaten kaldırdıysanız, kopyayı Google Drive veya
  iCloud hesabınızın kendi arayüzünden de silebilirsiniz.

## Çocuklar

Fumiha genel amaçlı bir okuyucudur ve hiç kimseden kişisel veri toplamaz; bu, çocuklar
için de geçerlidir.

## Değişiklikler

Bu politika değişirse güncel metin bu dosyada yayımlanır ve yukarıdaki tarih yenilenir.

## İletişim

Sorular ve veri silme talepleri için:
<https://github.com/Zaryob/Fumiha/issues>
