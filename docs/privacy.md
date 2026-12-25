# Fumiha Gizlilik Politikası

Son güncelleme: 25 Aralık 2026

Fumiha bir kitap okuyucu, el yazısı defteri ve kütüphanedir. Bu politika, Fumiha'nın
Android ve iOS sürümlerinde hangi verilerin nerede tutulduğunu ve hangi izinleri neden
istediğini anlatır. Aynı metnin İngilizcesi [privacy.en.md](privacy.en.md) dosyasındadır.

## Kısa özet

- **Fumiha hesabı yoktur.** Kayıt, e-posta adresi veya parola ile giriş yoktur.
- **Fumiha'nın sunucusu yoktur.** Uygulama sizin cihazınız ile seçtiğiniz hizmetler
  arasında doğrudan çalışır.
- **Geliştirici analiz, reklam, izleme veya çökme raporlama kullanmaz** ve uygulamanın
  kullanımına ilişkin veri toplamaz. Android'de metin tanıma ve çeviri için kullanılan
  Google ML Kit, kendi tanılama ölçümlerini (cihaz ve uygulama bilgisi, kurulum kimliği,
  performans ve hata verisi) Google'a gönderir; kitap metni ve çevrilen metin gönderilmez.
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
silmek, uygulamanın kendi verilerini siler. Kendi klasörlerinizdeki kitap dosyaları ve
dışa aktardığınız yedek, PDF veya metin dosyaları silinmez; onlar sizin seçtiğiniz yerde
durur.

Kitap sayfaları ağdan hiçbir şey yükleyemez: EPUB içindeki uzak bağlantılı görseller ve
betikler engellenir.

## İsteğe bağlı Google Drive eşitlemesi

Drive eşitlemesi Android'de ve iPhone/iPad'de bulunur; varsayılan olarak kapalıdır ve siz "Bağlan"
deyip Google'da izin verene kadar hiçbir şey gönderilmez. Bağlandıktan sonra uygulama açılırken, uygulamadan çıkarken ve
"Şimdi eşitle" dediğinizde kendiliğinden eşitler. Bağlanırken Fumiha, Google'ın
tarayıcıdaki onay ekranını açar (iPhone ve iPad'de sistemin oturum açma sayfası) ve yalnız
`https://www.googleapis.com/auth/drive.appdata` (`drive.appdata`) iznini ister. Bu izin,
Drive'ınızdaki **gizli uygulama klasörüne** (`appDataFolder`) erişir; Fumiha bu klasörün
dışındaki hiçbir dosyayı görmez ve bu klasör yalnız uygulamaya görünür.

Eşitlenen tek dosya `fumiha-sync.json` şunları taşır:

- Kütüphane bilgileri: kitap üst verileri, raflar, okuma konumları ve ilerleme.
- Okuma ayarları.
- Vurgular, notlar, yer imleri, el yazısı ve çalışma defteri sayfaları.
- Okuma süreleri: hangi kitabın hangi cihazda ne zamandan ne zamana okunduğu. Cihazlar,
  Fumiha'nın verdiği bir kimlikle ayrılır.

Kitap dosyaları, ses modelleri ve sözlükler eşitlenmez; her cihazda kalır. Dosya sizin
Drive kotanızda durur ve Google'ın kendi hizmet şartlarına tabidir. Geliştiricinin bu
dosyaya erişimi yoktur.

Kalıcı Google oturum belirteci (refresh token) Android'de Keystore içindeki bir anahtarla
şifrelenerek (AES-GCM), iPhone ve iPad'de ise yalnız o cihazda okunabilen bir Keychain
kaydı olarak saklanır; kısa ömürlü erişim belirteci de aynı korumayla tutulur.
Ayarlar → Eşitleme → "Bağlantıyı kes ve sil" hem Drive'daki kopyayı
siler hem de Fumiha'nın iznini geri alır. Bu işlem internet bağlantısı ister; bağlantı
yoksa cihaz hesabı unutur ama Drive'daki kopya ve izin kalabilir. O durumda kopyayı
Google Drive ayarlarından (Uygulamaları yönet → Fumiha → Gizli uygulama verilerini sil),
izni Google Hesabı'ndan kaldırın.

## İsteğe bağlı iCloud eşitlemesi

iCloud eşitlemesi yalnız Apple cihazlarında ve cihaz iCloud'a giriş yapmışsa görünür;
siz açana kadar kapalıdır. iPhone ve iPad'de iCloud ile Google Drive birlikte açık
olabilir; o zaman birinden gelen bilgi ötekine de yazılır. Açtığınızda Google Drive
eşitlemesiyle aynı içeriği taşıyan tek bir dosya, Fumiha'nın kendi iCloud kapsayıcısında
(`iCloud.io.github.zaryob.fumiha`) ve Dosyalar uygulamasında görünmeyen bir klasörde
tutulur. Veri Apple'ın iCloud hizmetinde, Apple'ın kendi şartlarına tabidir; geliştirici
bu dosyaya erişemez. "Kapat ve sil" iCloud'daki kopyayı siler; cihazdaki veriler kalır.

## Yakındaki cihaza kitap gönderme

Bu özellik isteğe bağlıdır ve yalnız yakındaki cihazlar arasında çalışır: aynı yerel
ağda, gönderen Android telefonun açtığı internetsiz erişim noktasında (alan Android
telefon ya da iPhone, sizin onayınızla o geçici ağa koddan katılır) ya da iki Apple
cihazı arasında doğrudan (Multipeer) bağlantıyla. Hiçbir sunucudan geçmez. Gönderen cihaz
yerel ağda kendini mDNS ile duyurur ve ekranda bir QR kod gösterir. Kodun içindeki
`fumiha://receive` bağlantısı; adresi, bağlantı noktasını, hizmet adını, **yalnız o
gönderim için üretilmiş 32 baytlık bir anahtarı** ve erişim noktası açıldıysa o geçici
ağın adını ve parolasını taşır.

Kitap, o anahtardan ve bağlantı sırasında alınan 16 rastgele bayttan türetilen oturum
anahtarıyla **AES-256-GCM** ile şifrelenmiş çerçeveler hâlinde aktarılır. Kodu görmeyen
bir cihaz veriyi çözemez; değiştirilmiş bir bayt fark edilir. Apple cihazları arasındaki
doğrudan bağlantıda da kitap aynı anahtarla şifrelenmiş gider. Çevrede Wi-Fi yoksa
Android telefon yalnız yerel, internetsiz bir erişim noktası açabilir; bu da yine cihazlar
arasında kalır. Alan cihaz yalnız yerel ağ adresinden gelen kitabı kabul eder ve almadan
önce sorar.

## Ağ erişimi ve üçüncü taraf hizmetler

`INTERNET` izni şu işler için kullanılır:

- **Google Drive eşitlemesi (Android):** yalnız siz bağlandıysanız, doğrudan Google'a.
- **Calibre kataloğu:** sizin girdiğiniz Calibre sunucusuna. Sunucu adresi cihazda
  saklanır; kullanıcı adı, parola ve katalogda yaptığınız aramalar yalnız o sunucuya
  gönderilir. Sunucunuz HTTP ise trafik şifrelenmez; HTTPS kullanmanız önerilir. HTTP
  üzerinde parola yalnız özet (Digest) olarak gönderilir, düz (Basic) kimlik doğrulama
  yalnız HTTPS'te kullanılır. iOS'ta HTTP yalnız yerel ağ adreslerinde çalışır.
- **Doğal ses modeli indirme (Android):** ses modeli dosyaları Fumiha'nın GitHub sürüm
  sayfasından ve modelin yayıncısının (Hugging Face) sayfasından indirilir; bu siteler
  dosyayı kendi içerik dağıtım sunucularından verebilir. İndirmeyi siz başlatırsınız;
  yarıda kalan indirme uygulama açılınca sürer ve daha önce indirilmiş bir sesin hızlı
  sürümü, kotasız bir bağlantıda kendiliğinden inebilir. Kitap metniniz bu isteklerle
  gönderilmez.
- **Çeviri modeli indirme:** cihaz üstü çeviri için Android'de ML Kit, siz onaylayınca
  Google'dan dil modeli indirir; iOS'ta dil modellerini Apple'ın Translation çerçevesi
  Apple'dan indirir. Çevrilecek metin cihazda işlenir; Google'a veya Apple'a gönderilmez.
- **ML Kit tanılama ölçümleri (Android):** Google ML Kit, kendi çalışmasına ilişkin
  tanılama verisini (cihaz ve uygulama bilgisi, kurulum kimliği, performans ve hata
  verisi) Google'a gönderir. Bu veri kitap metnini veya çevrilen metni içermez ve
  Google'ın gizlilik politikasına tabidir.
- **Yerel ağ:** yakındaki cihazla kitap aktarımı için yerel soketler.

Bu bağlantıların hepsinde karşıdaki sunucu, her İnternet bağlantısında olduğu gibi IP
adresini ve isteği görür; bu bilgiler ilgili hizmetin kendi gizlilik politikasına
tabidir.

`ACCESS_NETWORK_STATE` yalnız ağın durumunu öğrenmek için kullanılır.

## Cihazda işlenen içerik

- Taranmış PDF sayfalarındaki metin, cihaz üstü ML Kit (Android) veya Vision (iOS) ile
  tanınır.
- Çeviri, cihaz üstü ML Kit (Android) veya Apple Translation (iOS) ile yapılır.
- Sesli okuma, cihazın kendi ses motoruyla ya da (Android'de) cihazda çalışan ONNX
  Runtime doğal ses modeliyle üretilir; ağ gerektiren sistem sesleri kullanılmaz. iOS'ta
  sistem sesleri ve varsa Apple'ın cihaz üstü dil modeli cümleleri hazırlamak için
  kullanılır. Doğal ses yalnız Android'dedir.

Bu içerik geliştiriciye veya üçüncü bir sunucuya gönderilmez.

## Sizin başlattığınız paylaşımlar

Şunlar yalnız siz istediğinizde olur ve veriyi sizin seçtiğiniz yere götürür: sistemin
paylaşım menüsüyle bir kitabı ya da seçili metni paylaşmak, bir kitabı başka bir
uygulamada açmak, metni panoya kopyalamak, yedek dosyası kaydetmek ve notları PDF,
Markdown ya da metin olarak dışa aktarmak. iOS'ta okuma durumu (kitap adı, sayfa ve okuma
istatistikleri) kendi Apple Watch'ınıza ve ana ekran bileşenlerine aktarılır; bu veri cihazlarınız
arasında kalır.

## İzinler

Android:

| İzin | Neden |
| --- | --- |
| `INTERNET`, `ACCESS_NETWORK_STATE` | Drive eşitlemesi, Calibre, model indirmeleri, yerel aktarım |
| `ACCESS_WIFI_STATE`, `CHANGE_WIFI_STATE` | Gönderen telefonda yerel, internetsiz erişim noktasını açıp kapatmak; alan telefonda koddaki o ağa (kullanıcı onayıyla) katılmak |
| `CHANGE_NETWORK_STATE` | Alan telefonda koddaki geçici ağa katılmak |
| `NEARBY_WIFI_DEVICES` (`neverForLocation`) | Android 13 ve sonrasında yakındaki cihazla kitap gönderme |
| `ACCESS_FINE_LOCATION`, `ACCESS_COARSE_LOCATION` (yalnız Android 12 ve öncesi) | Android'in o sürümlerde Wi-Fi taraması ve yerel erişim noktası için istediği izin; konum çıkarımı için kullanılmaz |
| `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MEDIA_PLAYBACK` | Ekran kapalıyken sesli okuma |
| `FOREGROUND_SERVICE_MEDIA_PROCESSING`, `FOREGROUND_SERVICE_DATA_SYNC` | Ekran kapalıyken bir bölümün sesini cihazda önceden hazırlama (Android 15 ve sonrasında ilki, Android 14 ve öncesinde ikincisi kullanılır); ağa veri gönderilmez |
| `POST_NOTIFICATIONS` | Sesli okuma ve hazırlama bildirimleri. Android 13 ve sonrasında, sesli okumayı ya da bölüm hazırlamayı ilk başlattığınızda sorulur; vermeseniz de ikisi çalışır, yalnız bildirim görünmez |
| `WAKE_LOCK` | Kitap okunurken/hazırlanırken cihazı uyanık tutmak |
| `WRITE_SETTINGS` | Yalnız BOOX cihazlarda sorulur. Kitap açıkken cihazın uyku süresini okuma uyku zamanlayıcısına göre ayarlamak; kitaptan çıkınca eski süre geri konur |

Kamera izni istenmez. QR kod uygulama tarafından gösterilir; kodu başka bir kamera
uygulamasıyla okutup bağlantıyı Fumiha'da açabilirsiniz.

iOS'ta yerel ağ izni, Calibre sunucusuna ve yakındaki cihazlara bağlanmak için istenir;
gönderen Android telefonun geçici ağına katılırken iOS ayrıca onayınızı sorar;
sesli okuma arka planda ses çalmak üzere `audio` arka plan modunu kullanır.

## Verilerinizi silme

- **Drive kopyası:** Ayarlar → Eşitleme → "Bağlantıyı kes ve sil". Bu işlem Drive'daki
  `fumiha-sync.json` dosyasını siler ve Fumiha'nın iznini geri alır.
- **iCloud kopyası:** Ayarlar → Eşitleme → "Kapat ve sil".
- **Cihazdaki her şey:** Android'de Ayarlar → Uygulamalar → Fumiha → Depolama → Verileri
  temizle; iOS'ta uygulamayı silin. Uygulamayı kaldırmak cihazdaki kütüphaneyi, notları
  ve ayarları siler; kendi klasörlerinizdeki kitap dosyaları ve dışa aktardığınız
  dosyalar kalır.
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
