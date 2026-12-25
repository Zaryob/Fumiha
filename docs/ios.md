# Fumiha on iOS

Fumiha uses Kotlin Multiplatform and Compose Multiplatform for the library, reader controls, catalog models and shared state. The iPhone and iPad targets host Compose in SwiftUI and use Apple frameworks for document rendering, storage, OCR, speech, pen input and system dialogs. The shared controls follow the [e-ink design guidelines](e-ink-tasarim.md).

The deployment target is iOS 17. Translation requires iOS 18 or later. The iPhone and iPad app ships with 1.0.0 together with the Android release; the checks at the end of this page are still done by hand before each release.

## Architecture

The iOS entry point in `FumihaIosRoot.kt` hosts the library, shelves, notebooks, backup and restore, reading settings, table of contents, search, annotations and bookmarks. Android and iOS use shared Compose components for the OCR, text and voice sheets, selection menu, dictionary and translation cards and Calibre catalog.

The `:engine` and `:data` modules supply the document and catalog models, ink data, reducers and pure Kotlin DjVu decoder. The Apple app links these through `FumihaKit`.

| Source | Responsibility |
| --- | --- |
| `BookDocument.swift`, `ZipArchive.swift` and `RarArchive.kt` | Open PDF, EPUB, FB2, zipped FB2, MOBI/PalmDOC, TXT, CBZ, stored RAR4/RAR5 CBR (compressed RAR rejected with a GPLv3 UnRAR notice) and DjVu. The shared `:engine` module decodes DjVu pages and uncompressed RAR archives. |
| `FlowWebReaderView.swift` and `PdfPageRenderer.swift` | Display reflowable text in WebKit with CSS, custom TTF/OTF `@font-face` fonts (`importFont`), vertical Japanese and ruby support. Render fixed pages with PDFKit and Core Image, including filters, cropping, spreads and reading regions. |
| `ReaderExport.swift` | Export highlights, notes, study notebooks and handwritten ink strokes to A4 PDF, Markdown (with SVG sketches) or plain text (`exportNotes`, `exportSelectedNotes`, `exportInkPdf`) with an exported-file action banner. |
| `CatalogDatabase.swift` and `BookStore.swift` | Store books, shelves, positions, attachments, sessions, coverage, custom reading themes, pen presets and study notebooks in SQLite schema v10 / preferences. Deduplicate files with SHA-256 and import or export v2 JSON backups. |
| `PDFTextSource.swift` and `BookSpeaker.swift` | Recognize text locally with Vision, extract ink-mark / lasso regions (`inkMarks`, `inkMarkOcr`, `lassoRect`), retain OCR coverage, show `SharedBookMap` and read aloud with `AVSpeechSynthesizer` (all-language Premium / Siri Neural / Enhanced voice ranking + optional on-device Apple Intelligence `FoundationModels` narration prep), `MPNowPlayingInfoCenter` and sentence-by-sentence highlighting. |
| `IosTranslator.swift` and `DictionaryStore.swift` | Use Apple Translation, imported local dictionaries and `UIReferenceLibraryViewController`. |
| `CalibreClient.swift` | Browse OPDS feeds and download books using `URLSession` and `XMLParser`. |
| `PencilInput.ios.kt` and `CommonSoftwareInk.kt` | Collect Apple Pencil force, tilt and coalesced samples through UIKit. Predicted samples affect only the preview. Shared Compose draws the software pen tips (`pen`, `brush`, `pencil`, `charcoal`, `marker`, `calligraphy`), isometric/hexagonal/dated paper templates (`tileUnitPx` aware), and stores page strokes locally for v2 backups. |

## Reader and library behavior

- Import files or folders with the system picker. Fumiha keeps local copies. When a folder is chosen, Fumiha asks whether books put in it later should be added too; those come when the app is opened or the library is refreshed.
- Sync the library, positions, marks and notebooks through the reader's own iCloud or Google Drive (Settings → Sync). Both can be on together. Turning a provider off asks whether to delete the synced copy too.
- Send a book to a nearby iPhone or iPad over Multipeer, sealed under the key in the QR code, or to an Android device by joining its hotspot.
- Long-press a scanned PDF to run Vision locally when embedded text is unavailable. New scans keep word rectangles when Vision provides them. Older OCR caches select whole lines until a rescan. The page text view, search and read-aloud use the same cache.
- Use **Listen from here** in the selection menu to start speech at the selected occurrence. The device voice continues to the next sentence and page. PDF and WebKit readers show a temporary highlight separate from saved notes. For reflowable text, the highlight requires a matching passage in the displayed chapter.
- Switch read-aloud to the one-sentence view with **One sentence**: the sentence being read stands alone in large type, the previous one faint above it. **Page** returns to the page view. Speed runs from 0.8× to 2×.
- The Apple Watch app turns the pages of the book open on the iPhone and shows today's reading against the daily goal, the week's minutes and the reading streak. It talks to the phone through `WatchRemoteBridge.swift`; when the phone is out of reach it says so and keeps the last state.
- Long-press text to highlight, underline, strike out or add a note. The notes list keeps the quote and any handwritten strokes. PDFKit projects saved line rectangles onto the current page. WebKit uses chapter text offsets to restore selections across inline elements. If an older record has no matching offset, only an unambiguous quote is marked. Filtered and cropped PDFs use the same page geometry for selection, markup and pen input.
- In landscape, the two-page PDF layout advances by a spread and switches to a single page for pen input or text selection. Manual crops, alternate odd-page crops and reading regions are stored per book on this device. Drawing a new region after zooming or panning uses coordinates on the original page. Resetting PDF appearance clears the current book’s saved regions.
- Import a UTF-8 TSV file, a StarDict ZIP, or the matching `.ifo`, `.idx` (optionally gzipped) and `.dict` or `.dict.dz` files together. The system dictionary is available for supported terms.
- Translate a selection or open the translation pane for the current page. Missing models require an explicit download action. The Wi-Fi option checks the active connection before starting Apple’s preparation flow. The OS manages the model download and consent.
- Enter the Calibre Content Server address, with or without `/opds`. The app remembers the address after a successful connection. It accepts Digest authentication and HTTPS Basic authentication, restricts navigation and downloads to the same origin, and clears the password on close. Local servers may trigger a local network permission prompt.

<p align="center">
  <img src="images/ios/iphone-04.jpg" width="24%" alt="One-sentence view on iPhone">
  <img src="images/ios/iphone-06.jpg" width="24%" alt="Sending a book to a nearby device">
  <img src="images/ios/watch-01.jpg" width="22%" alt="Turning pages from the watch">
  <img src="images/ios/watch-02.jpg" width="22%" alt="Daily goal on the watch">
</p>

## Building and Testing

Use Apple Silicon, Xcode, a simulator and JDK 17. Xcode runs [build-shared.sh](../ios/build-shared.sh) to build `FumihaKit`. To run the full development checks from the repository root, use the following commands.

```sh
./gradlew :app:assembleDebug :app:testDebugUnitTest \
  :data:testAndroidHostTest :core-ui:testAndroidHostTest \
  :data:iosSimulatorArm64Test :shared:linkDebugFrameworkIosSimulatorArm64

xcodebuild -project ios/Fumiha.xcodeproj -scheme Fumiha \
  -destination 'platform=iOS Simulator,name=iPhone 17' test
```

To check device SDK linkage without signing, use this build command.

```sh
xcodebuild -project ios/Fumiha.xcodeproj -scheme Fumiha -configuration Debug \
  -destination 'generic/platform=iOS' CODE_SIGNING_ALLOWED=NO build
```

Google Drive sync on iPhone and iPad needs its own OAuth client; without one the Drive
option stays hidden and iCloud works as before. In Google Cloud, create an OAuth client of
type **iOS** with the bundle id `io.github.zaryob.fumiha`, then put its client id and its
shown iOS URL scheme (the reversed client id) in `ios/FumihaLocal.xcconfig`, which is
git-ignored like Android's `local.properties`:

```
FUMIHA_GOOGLE_IOS_CLIENT_ID = 1234567890-abcdef.apps.googleusercontent.com
FUMIHA_GOOGLE_IOS_URL_SCHEME = com.googleusercontent.apps.1234567890-abcdef
```

`version.xcconfig` includes that file when it exists and passes both values through
`Info.plist`. The scope is `drive.appdata` only, the file is the same `fumiha-sync.json`
Android writes, and the refresh token is kept in the Keychain.

## Checks that require a device or external service

- Compare the shared controls on iPhone and iPad against Android at matching viewport sizes. Exercise the reader on iOS 17 as well, since the Kotlin ICU object can emit a newer deployment target warning at link time.
- Check Apple Pencil latency, pressure, tilt and palm rejection on iPad. Verify speech output, lock-screen controls, headset transport and audio interruption recovery.
- Verify translation with installed and missing language models and connect to a real Calibre server to check authentication, pagination and book downloads.
