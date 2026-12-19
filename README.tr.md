<p align="center">
  <img src="docs/images/icon.png" width="96" alt="Fumiha simgesi">
</p>

<h1 align="center">Fumiha</h1>

<p align="center">
  <b>E-ink tablette, iPhone'da ve iPad'de oku, elle yaz, not tut.</b><br>
  Sakin, çevrimdışı bir kitaplık, okuyucu ve defter. BOOX Note Air6 C üzerinde yapıldı, artık Apple cihazlarında da var.
</p>

<p align="center">
  <a href="README.md">English</a> · <b>Türkçe</b> · <a href="README.ja.md">日本語</a>
</p>

<p align="center">
  <img src="docs/images/tr-01.jpg" width="31%" alt="Kitaplık">
  <img src="docs/images/tr-04.jpg" width="31%" alt="Defter">
  <img src="docs/images/tr-05.jpg" width="31%" alt="Dikey Japonca">
</p>

Okuma uygulamalarının çoğunda not sonradan eklenmiş bir şeydir. Fumiha sayfayı, kalemi ve defteri tek bir okuma biçimi olarak ele alır: bir pasajı işaretle, defter sayfasına bırak, yanına elle yaz, alıntıya dokununca kitaptaki yerine dön.

E-ink için yapıldı: gölge yok, animasyon yok, sayfanın üstünde yüzen bir şey yok. BOOX tabletlerde mürekkebi cihazın kendi kalem motoru çizer; yazı kalemin ucundan geri kalmaz.

## Neler var

- **Okuma:** PDF, EPUB, CBZ, CBR, TXT, FB2 ve DRM'siz MOBI. PDF'te kırpma, sütunlar, sağdan sola çizgi roman, kontrast; EPUB'da yazı tipi, boyut, aralık ve kenar boşluğu; furiganalı dikey Japonca.
- **El yazısı:** Dolma kalem, tükenmez, kurşun kalem, kömür, fırça ve fosforlu; üç kalem yuvası; satıra oturan şekil ve çizgiler; üç kipli silgi; PDF'e dışa aktarma.
- **Defter:** Kitabını hatırlayan alıntılar, birçok kâğıt şablonu ve kapak, kendi resminden ya da PDF'inden kâğıt, yatayda kitapla yan yana.
- **Taranmış kitaplar:** Çift sayfa taramalar dahil cihazda metin tanıma; tanınan metinde arama, alıntı ve sesli okuma.
- **Dinleme:** Ekrandaki ilk satırdan başlayan, cümle cümle ilerleyen ve okunan cümleyi sayfada işaretleyen sesli okuma. Android'de cihazda üretilen doğal ses, iPhone ve iPad'de Premium ve Siri sesleri. Ekran kapalıyken sürer; bölüm sonunda ses kısılarak durur, uyku zamanlayıcısı da var.
- **Çeviri ve sözlük:** Seçimi ya da bütün sayfayı çevrimdışı çevirme (Android'de ML Kit, iOS'ta Apple Translation). StarDict, TSV ve Android'de Yomitan sözlükleri.
- **Cihazlar arası:** Kitaplık, konumlar, işaretler ve defterler isteğe bağlı olarak kendi Google Drive'ına (Android) ya da iCloud'una (iPhone, iPad) eşitlenir; Fumiha'nın kendi sunucusu yok. Wi-Fi olmayan yerde bile QR kodla yakındaki cihaza şifreli, doğrudan bağlantıyla kitap gönderme. İki platformun da açtığı tek dosyalık yedek.
- **Senin:** Fumiha hesabı, reklam ve izleme yok. İsteğe bağlı Calibre (OPDS) kataloğu. Türkçe, İngilizce, Japonca. iPhone'da kilit ekranı widget'ları ve sayfa çeviren, okuma istatistiğini gösteren bir Apple Watch uygulaması.

## Ana ekran

Uygulamayı açmadan kaldığın yerden devam et. Kartlar BOOX başlatıcısının sunduğu boyutlarda: son okuduğun kitaplar liste, büyük kapak, ızgara, raf ya da sıra olarak; son yazdığın defterler liste ya da sayfa olarak; ya da ikisi yan yana.

<p align="center">
  <img src="docs/images/tr-07.jpg" width="31%" alt="Tablette ana ekran kartları">
  <img src="docs/images/widget-pair-tr.jpg" width="66%" alt="Kütüphane ve notlar widget'ı, 6×3">
</p>

## iPhone ve iPad

Apple uygulaması kitaplığı, okuyucu denetimlerini ve defteri Android ile Kotlin ve Compose Multiplatform üzerinden paylaşır; sayfalar, metin tanıma, ses, çeviri ve Apple Pencil için Apple'ın kendi çatılarını kullanır. Hangi platformda ne olduğu [özellik tablosunda](docs/ozellik-tablosu.md), iOS uygulamasının yapısı [docs/ios.md](docs/ios.md) içinde.

<p align="center">
  <img src="docs/images/ios/iphone-01.jpg" width="31%" alt="Library">
  <img src="docs/images/ios/iphone-02.jpg" width="31%" alt="Writing in the margins">
  <img src="docs/images/ios/iphone-03.jpg" width="31%" alt="Marking a passage">
</p>

<p align="center">
  <img src="docs/images/ios/iphone-04.jpg" width="31%" alt="Quotes and handwriting">
  <img src="docs/images/ios/iphone-05.jpg" width="31%" alt="Vertical Japanese">
  <img src="docs/images/ios/iphone-06.jpg" width="31%" alt="Reader menu">
</p>

## Kurulum

Android 8.0 ve üzerinde, iOS 17 ve üzerinde çalışır (çeviri iOS 18 ister). Android'de 10 inç e-ink tabletler için tasarlandı. Android uygulamasını kendin derlemek için JDK 17 ve Android SDK Platform 37 gerekir:

```sh
./gradlew :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

iPhone ve iPad uygulaması Apple Silicon'da Xcode ile derlenir, ayrıntısı [docs/ios.md](docs/ios.md) içinde. Konsept, mimari ve BOOX'ta kalemle uğraşırken öğrendiklerimiz [docs/](docs/README.md) altında, her sürümde neyin değiştiği [CHANGELOG.md](CHANGELOG.md) içinde.

## Gizlilik

Kitapların ve notların eşitlemeyi açmadıkça cihazında kalır; açarsan yalnız kendi Drive'ına ya da iCloud'una gider. Android'de metni cihazda tanıyan ve çeviren Google ML Kit kendi tanılama verisini Google'a gönderir; kitap metni gönderilmez. Politikanın tamamı: [Türkçe](docs/privacy.md) · [English](docs/privacy.en.md).

## Ad

*Fumi* (文) yazı, mektup; *ha* (羽) kanat, tüy. Okuduğun yazı ve ona cevap veren tüy kalem.

## Lisans

Fumiha, [GNU General Public License v3.0](LICENSE) lisanslı özgür yazılımdır. Kullanılan kitaplıklar ve lisansları uygulamada **Ayarlar → Hakkında** altında.
