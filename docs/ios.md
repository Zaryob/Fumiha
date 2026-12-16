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

## Alt katmanda iOS native dallanması

iOS uygulaması ortak Compose arayüzünü `ComposeUIViewController` içinde açar ve alt katman köprülerini doğrudan Apple çerçeveleriyle sağlar:

| Alan | Kullanılan Apple teknolojisi | Sınır ve notlar |
| --- | --- | --- |
| Giriş kabuğu | SwiftUI + `ComposeUIViewController` | Ortak `:core-ui` / `:library` / `:reader` arayüzünü iPhone ve iPad'de barındırır |
| Veritabanı ve dosyalar | Sistem `libsqlite3`, `UIDocumentPicker` | Android `LibraryDatabase` v10 şemasıyla birebir uyum (`CatalogDatabase.swift`), security-scoped bookmarks |
| PDF | `PDFKit`, `CoreGraphics`, `CIFilter` | Kırpma, sütunlar, çift sayfa, sağdan sola düzen, kontrast/beyazlatma, metin görünümü, arama, karşılaştırma bölmesi |
| EPUB (+ FB2/MOBI) | `WKWebView`, `Compression` | Native ZIP/OPF/NCX/NAV çözümleyici, CSS `column-width` sayfalama, Japonca için `writing-mode: vertical-rl` ve `<ruby>` furigana |
| CBZ / CBR / DJVU | Native arşiv açıcı + KMP `djvu/` → `CGImage` | Sabit sayfa ve sağdan sola çizgi roman düzeni |
| Apple Pencil ve mürekkep | `UIKitView` içinde özel `UITouch` (`coalescedTouches`, `predictedTouches`, `force`, `altitudeAngle`, `azimuthAngle`) + `CoreGraphics` / `Metal` | `InkSample`, 6 kalem ucu, `SmartInkGestures` ve `PdfInkSnapping` ile tam uyum |
| Defter ve kâğıt şablonları | `CoreGraphics` / Compose `Canvas` | 1000 × 1333 mantıksal alan; 25 yerleşik şablon, 5 kapak ve özel resim/PDF şablonları |
| OCR ve çeviri | `Vision` (`VNRecognizeTextRequest`), `Translation` | Tamamen cihaz içi; tek kare, otomatik ve elle çift sayfa bölme |
| Sesli okuma | `AVSpeechSynthesizer`, `AVAudioSession`, `MediaPlayer` | Arka plan oynatma, kilit ekranı ve kulaklık denetimleri, cümle vurgusu, otomatik sayfa çevirme |
| Sözlük, Calibre, araç takımları | StarDict/TSV, `UIReferenceLibraryViewController`, `URLSession` + `XMLParser`, `WidgetKit` | Ağ yalnızca kullanıcı Calibre kataloğunu açtığında kullanılır |
