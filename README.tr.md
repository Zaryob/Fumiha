<p align="center">
  <img src="docs/images/icon.png" width="96" alt="Fumiha simgesi">
</p>

<h1 align="center">Fumiha</h1>

<p align="center">
  <b>E-ink tablette oku, elle yaz, not tut.</b><br>
  BOOX Note Air6 C üzerinde yapılmış sakin, çevrimdışı bir kitaplık, okuyucu ve defter.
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
- **Senin, çevrimdışı:** Hesap, reklam ve analiz yok ([gizlilik politikası](PRIVACY.md)). Çevrimdışı sözlükler, sesli okuma, isteğe bağlı Calibre kataloğu, yedekleme.

## Ana ekran

Uygulamayı açmadan kaldığın yerden devam et. Kartlar BOOX başlatıcısının sunduğu boyutlarda: son okuduğun kitaplar liste, büyük kapak, ızgara, raf ya da sıra olarak; son yazdığın defterler liste ya da sayfa olarak; ya da ikisi yan yana.

<p align="center">
  <img src="docs/images/widget-pair-tr.jpg" width="62%" alt="Kütüphane ve notlar widget'ı, 6×3">
  <img src="docs/images/widget-row-tr.jpg" width="35%" alt="Kütüphane sırası widget'ı, 4×3">
</p>

## Kurulum

Android 8.0 ve üzerinde çalışır; 10 inç e-ink tabletler için tasarlandı. Kendin derlemek için JDK 17 ve Android SDK Platform 36 gerekir:

```sh
./gradlew :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Konsept, mimari ve BOOX'ta kalemle uğraşırken öğrendiklerimiz [docs/](docs/README.md) altında.

## Ad

*Fumi* (文) yazı, mektup; *ha* (羽) kanat, tüy. Okuduğun yazı ve ona cevap veren tüy kalem.

## Lisans

Fumiha, [GNU General Public License v3.0](LICENSE) lisanslı özgür yazılımdır. Kullanılan kitaplıklar ve lisansları uygulamada **Ayarlar → Hakkında** altında.
