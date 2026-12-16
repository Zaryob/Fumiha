# iOS

Fumiha'nın iOS uygulaması iPhone ve iPad için geliştirilir. Bütün işlevler ve doğrulama kapıları tamamlanmadan iOS tarafında yayın ya da dağıtım yapılmaz.

## İlkeler

- **Tamamen Apple native ve ortak KMP:** Arayüz, belge motorları, Apple Pencil mürekkebi, OCR, sesli okuma ve sistem entegrasyonları doğrudan Apple çerçeveleriyle; iş kuralları ve veri modelleri ortak `FumihaKit` ile yazılır, harici okuma veya mürekkep SDK'larına bağımlılık alınmaz.
- **Aynı tasarım dili:** Gölge yok, sürekli animasyon yok, sayfanın üstünde kalıcı kontrol durmaz, menü açılınca sayfa kaymaz ([E-ink tasarım dili](e-ink-tasarim.md)).
- **Çapraz uyumluluk:** Android ve iOS aynı kitap kimliği mantığını, 1000 × 1333 defter sayfası koordinatlarını, `InkSample` mürekkep biçimini, v10 SQLite şemasını ve v2 JSON yedeklerini paylaşır.

## Ortak kod (FumihaKit)

`:engine` ve `:data` modülleri Kotlin Multiplatform olarak `iosArm64` ve `iosSimulatorArm64` hedefleri için derlenir; Xcode derlemesi [ios/build-shared.sh](../ios/build-shared.sh) üzerinden `:data:embedAndSignAppleFrameworkForXcode` ile static `FumihaKit` framework'ünü bağlar.

**Ortak modüllerde yer alanlar:**
- `:engine`: `BookFormat`, `DocumentEngine`, `DocumentTimeline`, `DocumentChapter`, `InkSample` kodlama ve çözme, `BuiltInPaperTemplateIds`, kapak şablonu kimlikleri.
- `:data`: `UiState`, `Reducer`, `SmartInkGestures` (karalama silgisi, şekil oturtma, daireyle vurgulama, kement), `TouchZones`, `JumpTrail`, `NotebookLinks`, `ReadingPace`, `InkBounds`, `FormText`.

**Ortak katmana ait olan ve Android'den taşınacak saf Kotlin kuralları:**
- Katalog modelleri (`LibraryModels`: başlık çözümleme, arama, sıralama) ve Android ↔ iOS uyumlu v2 `LibraryBackup` JSON şeması.
- İşaret ve defter JSON modelleri (`ReaderAnnotations`, `Scrapbook` sayfa yapısı).
- Düzen ve mürekkep algoritmaları (`PdfPageLayout`, `PdfInkSnapping`, `InkEditHistory`).
- Saf Kotlin `djvu/` motoru, `MobiReader` / `Fb2` / `Txt` çözümleyicileri ve `StarDict` indeks okuyucusu.
- Konuşma metni ve dışa aktarma kuralları (`PdfSpeechMargins`, `VoicePace`, `SpokenNames`, `ReaderNotesExport`).

## iOS native katmanı

| Alan | Kullanılan Apple teknolojisi | Sınır ve notlar |
| --- | --- | --- |
| Arayüz | SwiftUI ve `UIViewRepresentable` | iPad yatayda yan yana Kitap + Defter, iPhone'da kompakt akış; `en`, `tr`, `ja` yerelleştirmesi |
| Veritabanı ve dosyalar | Sistem `libsqlite3`, `UIDocumentPicker` | Android `LibraryDatabase` v10 şemasıyla birebir uyum; security-scoped bookmarks |
| PDF | `PDFKit`, `CoreGraphics`, `CIFilter` | Kırpma, sütunlar, çift sayfa, sağdan sola düzen, kontrast/beyazlatma, metin görünümü, arama, karşılaştırma bölmesi |
| EPUB (+ FB2/MOBI) | `WKWebView`, `Compression` | Native ZIP/OPF/NCX/NAV çözümleyici, CSS `column-width` sayfalama, Japonca için `writing-mode: vertical-rl` ve `<ruby>` furigana |
| CBZ / CBR / DJVU | Native arşiv açıcı + KMP `djvu/` → `CGImage` | Sabit sayfa ve sağdan sola çizgi roman düzeni |
| Apple Pencil ve mürekkep | Özel `UITouch` (`coalescedTouches`, `predictedTouches`, `force`, `altitudeAngle`, `azimuthAngle`) + `CoreGraphics` / `Metal` | `PencilKit`'in kapalı veri modeli yerine `InkSample`, 6 kalem ucu, `SmartInkGestures` ve `PdfInkSnapping` ile tam uyum |
| Defter ve kâğıt şablonları | `CoreGraphics` çizicisi | 1000 × 1333 mantıksal alan; 25 yerleşik şablon, 5 kapak ve özel resim/PDF şablonları tam sayfa, önizleme ve WidgetKit'te aynı kodu kullanır |
| OCR ve çeviri | `Vision` (`VNRecognizeTextRequest`), `Translation` | Tamamen cihaz içi; tek kare, otomatik ve elle çift sayfa bölme |
| Sesli okuma | `AVSpeechSynthesizer`, `AVAudioSession`, `MediaPlayer` | Arka plan oynatma, kilit ekranı ve kulaklık denetimleri, cümle vurgusu, otomatik sayfa çevirme |
| Sözlük, Calibre, araç takımları | StarDict/TSV, `UIReferenceLibraryViewController`, `URLSession` + `XMLParser`, `WidgetKit` | Ağ yalnızca kullanıcı Calibre kataloğunu açtığında kullanılır |
