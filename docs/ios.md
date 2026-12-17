# Fumiha on iOS

Fumiha uses Kotlin Multiplatform and Compose Multiplatform for the library, reader controls, catalog models and shared state. The iPhone and iPad targets host Compose in SwiftUI and use Apple frameworks for document rendering, storage, OCR, speech, pen input and system dialogs. The shared controls follow the [e-ink design guidelines](e-ink-tasarim.md).

The deployment target is iOS 17. Translation requires iOS 18 or later. Distribution stays on hold until the outstanding device and compatibility checks are complete.

## Architecture

The iOS entry point in `FumihaIosRoot.kt` hosts the library, shelves, notebooks, backup and restore, reading settings, table of contents, search, annotations and bookmarks. Android and iOS use shared Compose components for the OCR, text and voice sheets, selection menu, dictionary and translation cards and Calibre catalog.

The `:engine` and `:data` modules supply the document and catalog models, ink data, reducers and pure Kotlin DjVu decoder. The Apple app links these through `FumihaKit`.

| Source | Responsibility |
| --- | --- |
| `BookDocument.swift` and `ZipArchive.swift` | Open PDF, EPUB, FB2, zipped FB2, MOBI/PalmDOC, TXT, CBZ and DjVu. The shared DjVu decoder supplies pixels for a `CGImage`. |
| `FlowWebReaderView.swift` and `PdfPageRenderer.swift` | Display reflowable text in WebKit with CSS, vertical Japanese and ruby support. Render fixed pages with PDFKit and Core Image, including filters, cropping, spreads and reading regions. |
| `CatalogDatabase.swift` and `BookStore.swift` | Store books, shelves, positions, attachments, sessions, coverage and study notebooks in SQLite schema v10. Deduplicate files with SHA-256 and import or export v2 JSON backups. |
| `PDFTextSource.swift` and `BookSpeaker.swift` | Recognize text locally with Vision, retain OCR coverage and read aloud with `AVSpeechSynthesizer` and `MPNowPlayingInfoCenter`. |
| `IosTranslator.swift` and `DictionaryStore.swift` | Use Apple Translation, imported local dictionaries and `UIReferenceLibraryViewController`. |
| `CalibreClient.swift` | Browse OPDS feeds and download books using `URLSession` and `XMLParser`. |
| `PencilInput.ios.kt` | Collect Apple Pencil force, tilt and coalesced samples through UIKit. Predicted samples affect only the preview. Compose draws the shared ink format, and page strokes are stored locally and included in v2 backups. |

## Reader and library behavior

- Import files or folders with the system picker. Fumiha keeps local copies. A folder import does not set up ongoing synchronization.
- Read-aloud and page text can use Vision when a PDF has no embedded text. Speech uses voices available on the device. The reader controls expose voice selection, rate, pause, sentence navigation and a sleep timer.
- Long-press text to highlight, underline, strike out or add a note. The notes list keeps the quote and any handwritten strokes. PDFKit projects saved line rectangles onto the current page. WebKit uses chapter text offsets to restore selections across inline elements. If an older record has no matching offset, only an unambiguous quote is marked. The custom rasterized PDF layout does not expose PDFKit text selection.
- Import a UTF-8 TSV file, a StarDict ZIP, or the matching `.ifo`, `.idx` (optionally gzipped) and `.dict` or `.dict.dz` files together. The system dictionary is available for supported terms.
- Translate a selection or open the translation pane for the current page. Missing models require an explicit download action. The Wi-Fi option checks the active connection before starting Apple’s preparation flow. The OS manages the model download and consent.
- Enter the Calibre Content Server address, with or without `/opds`. The app remembers the address after a successful connection. It accepts Digest authentication and HTTPS Basic authentication, restricts navigation and downloads to the same origin, and clears the password on close. Local servers may trigger a local network permission prompt.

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

## Checks that require a device or external service

- Compare the shared controls on iPhone and iPad against Android at matching viewport sizes. Exercise the reader on iOS 17 as well, since the Kotlin ICU object can emit a newer deployment target warning at link time.
- Check Apple Pencil latency, pressure, tilt and palm rejection on iPad. Verify speech output, lock-screen controls, headset transport and audio interruption recovery.
- Verify translation with installed and missing language models and connect to a real Calibre server to check authentication, pagination and book downloads.
