# iOS

Fumiha'nın iOS uygulaması iPhone ve iPad için geliştirilir. Bütün işlevler ve doğrulama kapıları tamamlanmadan iOS tarafında yayın ya da dağıtım yapılmaz.

## İlkeler

- **Üst katmanda ortak arayüz, alt katmanlarda native dallanma:** Arayüz (`:core-ui`, `:library`, `:reader`) ve iş mantığı (`:engine`, `:data`) Compose Multiplatform ve KMP ile Android ve iOS'ta tek koddan paylaşılır; platform ayrımı yalnızca alt katmanlarda (dosya erişimi, veritabanı, belge motorları, kalem yüzeyi, OCR, sesli okuma, sistem hizmetleri) yapılır.
- **Doğrudan Apple çerçeveleri:** iOS alt katmanında harici okuma veya mürekkep SDK'larına bağımlılık alınmaz; her alt sistem doğrudan Apple çerçeveleriyle yazılır.
- **Aynı tasarım dili:** Gölge yok, sürekli animasyon yok, sayfanın üstünde kalıcı kontrol durmaz, menü açılınca sayfa kaymaz ([E-ink tasarım dili](e-ink-tasarim.md)).
- **Çapraz uyumluluk:** Android ve iOS aynı kitap kimliği mantığını, 1000 × 1333 defter sayfası koordinatlarını, `InkSample` mürekkep biçimini, v10 SQLite şemasını ve v2 JSON yedeklerini paylaşır.

## Ortak kod

`:engine`, `:data`, `:core-ui`, `:library` ve `:reader` modülleri `iosArm64` ve `iosSimulatorArm64` hedefleri için derlenir; Xcode derlemesi [ios/build-shared.sh](../ios/build-shared.sh) üzerinden static `FumihaKit` framework'ünü bağlar.

- **`:engine` ve `:data`:** `BookFormat`, `DocumentEngine`, `DocumentTimeline`, `InkSample`, `BuiltInPaperTemplateIds`, `UiState`, `Reducer`, `SmartInkGestures`, `TouchZones`, `JumpTrail`, `NotebookLinks`, `ReadingPace`, `LibraryModels`, v2 `LibraryBackup` ve saf Kotlin belge/düzen algoritmaları (`djvu/`, `PdfPageLayout`, `PdfInkSnapping`, `InkEditHistory`, `StarDict`).
- **`:core-ui`, `:library`, `:reader`:** Compose Multiplatform ile ortak tema, simgeler, denetimler, kâğıt şablonları, kitaplık/defter ekranları, okuyucu alt menüleri, kalem çubuğu ve `en`/`tr`/`ja` Compose Resources metinleri.

## PDF okuyucuyu çalıştırma

Apple Silicon üzerinde Xcode, iOS simülatörü ve JDK 17 gerekir. `ios/Fumiha.xcodeproj` dosyasını açıp Fumiha şemasını ve bir iPhone veya iPad simülatörünü seçin. Xcode, Kotlin kodunu Gradle ile derler ve Compose kaynaklarını uygulamaya kopyalar.

```sh
./gradlew :data:iosSimulatorArm64Test
xcodebuild -project ios/Fumiha.xcodeproj -scheme Fumiha \
  -destination 'platform=iOS Simulator,name=iPhone 17' test
```

Simülatör adını kurulu modele göre değiştirebilirsiniz. Kitaplıkta **Dosya seç** ile PDF ekleyin veya **Klasör ekle** ile bir klasördeki ve alt klasörlerindeki PDF’leri içe aktarın. Uygulama yerel kopyaları tutar. Klasörün içeriği daha sonra otomatik olarak eşitlenmez.

- **OCR ve arama** için **Diğer → OCR ve arama kapsamı** yolundan bir sayfa veya aralık seçin. Tek sayfa, otomatik bölme ve elle bölme seçenekleri vardır. Arama, gömülü metin ile kaydedilmiş OCR metnini kullanır. Metin görünümü ve sesli okuma, metin katmanı olmayan sayfayı gerektiğinde Vision ile tarar. Satır konumları ve metin, kitapla birlikte yerel olarak saklanır.
- **Sesli okuma** sırasında sistem diliyle eşleşen metinlerde iOS tercihleri geçerlidir. Diğer diller için cihazdaki sesler arasından seçim yapılır. Ses, hız, cümleler arasında geçiş, duraklatma ve uyku zamanlayıcısı ortak okuyucu çubuğundadır.
- **Kalem** açıkken UIKit, Apple Pencil örneklerini basınç ve eğimle alır. Tahmin edilen uç konumları yalnızca önizlemede kullanılır. Kalıcı çizgiler ortak okuyucuda çizilir ve v2 yedeğine sayfa bazında girer. Bir silgi hareketi tek seferde geri alınır.

Xcode 27.3 ile iOS 27 simülatöründe PDF, OCR ve mürekkep testleri çalışır. Projenin alt sınırı iOS 17’dir. Simülatör derlemesinde Kotlin’in ICU veri nesnesi için 18.5 sürüm uyarısı alındığından iOS 17 ayrıca doğrulanmalıdır.

Fiziksel iPad’de kalem gecikmesini, avuç kilidini, basıncı ve eğimi deneyin. Kilit ekranı, kulaklık ve ses kesintisi davranışı da cihazda sınanmalıdır.

## Platform kapsamı ve hedefler

Aşağıdaki tablo hedef mimariyi de içerir. iOS belge açma yolu şu anda PDF ile sınırlıdır. Diğer biçimler, Android’deki tüm PDF düzenleri, bağımsız defter akışının tamamı, çeviri, sözlük ve Calibre henüz tamamlanmadı.

| Alan | Kullanılan Apple teknolojisi | Sınır ve notlar |
| --- | --- | --- |
| Giriş kabuğu | SwiftUI + `ComposeUIViewController` | Ortak `:core-ui` / `:library` / `:reader` arayüzünü iPhone ve iPad'de barındırır |
| Veritabanı ve dosyalar | Sistem `libsqlite3`, `UIDocumentPicker` | Android `LibraryDatabase` v10 şemasıyla birebir uyum (`CatalogDatabase.swift`), yerel PDF kopyaları |
| PDF | `PDFKit`, `CoreGraphics`, `CIFilter` | Kırpma, sütunlar, çift sayfa, sağdan sola düzen, kontrast/beyazlatma, metin görünümü, arama, karşılaştırma bölmesi |
| EPUB (+ FB2/MOBI) | `WKWebView`, `Compression` | Native ZIP/OPF/NCX/NAV çözümleyici, CSS `column-width` sayfalama, Japonca için `writing-mode: vertical-rl` ve `<ruby>` furigana |
| CBZ / CBR / DJVU | Native arşiv açıcı + KMP `djvu/` → `CGImage` | Sabit sayfa ve sağdan sola çizgi roman düzeni |
| Apple Pencil ve mürekkep | `UIKitView` içinde özel `UITouch` (`coalescedTouches`, `predictedTouches`, `force`, `altitudeAngle`, `azimuthAngle`) + Compose `Canvas` | `InkSample`, ortak kalem uçları ve sayfa koordinatları |
| Defter ve kâğıt şablonları | `CoreGraphics` / Compose `Canvas` | 1000 × 1333 mantıksal alan; 25 yerleşik şablon, 5 kapak ve özel resim/PDF şablonları |
| OCR ve çeviri | `Vision` (`VNRecognizeTextRequest`), `Translation` | Tamamen cihaz içi; tek kare, otomatik ve elle çift sayfa bölme |
| Sesli okuma | `AVSpeechSynthesizer`, `AVAudioSession`, `MediaPlayer` | Arka plan oynatma, kilit ekranı ve kulaklık denetimleri, cümle vurgusu, otomatik sayfa çevirme |
| Sözlük, Calibre, araç takımları | StarDict/TSV, `UIReferenceLibraryViewController`, `URLSession` + `XMLParser`, `WidgetKit` | Ağ yalnızca kullanıcı Calibre kataloğunu açtığında kullanılır |
