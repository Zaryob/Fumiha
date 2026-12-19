<p align="center">
  <img src="docs/images/icon.png" width="96" alt="Fumiha icon">
</p>

<h1 align="center">Fumiha</h1>

<p align="center">
  <b>Read, write by hand, keep notes — on your e-ink tablet, iPhone and iPad.</b><br>
  A calm, offline library, reader and notebook. Made on a BOOX Note Air6 C, now on Apple devices too.
</p>

<p align="center">
  <b>English</b> · <a href="README.tr.md">Türkçe</a> · <a href="README.ja.md">日本語</a>
</p>

<p align="center">
  <img src="docs/images/banner.jpg" alt="Fumiha on an e-ink tablet" width="760">
</p>

---

Most reading apps treat notes as an afterthought. Fumiha treats the page, the pen and the notebook as one way of reading: mark a passage, drop it onto a notebook page, write beside it by hand, and tap the quote to jump back to the book.

It is built for e-ink. No shadows, no animations, nothing floating over the page. On BOOX tablets the device's own pen engine lays down the ink, so writing keeps up with the pen.

<p align="center">
  <img src="docs/images/en-01.jpg" width="31%" alt="Library">
  <img src="docs/images/en-02.jpg" width="31%" alt="Writing in the margins">
  <img src="docs/images/en-04.jpg" width="31%" alt="Notebook">
</p>

## Features

**Read calmly**
- PDF, EPUB, CBZ, CBR, TXT, FB2 and DRM-free MOBI
- The page stays in front: one tap opens a short menu, and it is gone when you go back to reading
- PDF crop, columns, right-to-left comics, contrast and whitening
- EPUB fonts, sizes, spacing and margins — including your own fonts
- Vertical Japanese with ruby, page browser, contents, bookmarks and search

**Write by hand**
- Fountain pen, ballpoint, pencil, charcoal, brush and marker in three pen slots
- Shapes, underlines and strike-throughs that settle on the line of text
- An eraser for whole strokes, an area, or only what it touches
- Handwriting export to PDF

**Keep a notebook**
- Quotes remember their book: tap to go back to the page, then back to your notes
- Ruled, dotted, grid and many more papers, covers, and papers made from your own image or PDF
- Book on the left, notebook on the right in landscape

**Scanned books too**
- On-device text recognition for scanned PDFs, including two-page spreads
- Search, select, quote and listen to the recognised text

**Listen**
- Read-aloud from the first line on screen, one sentence at a time, with the sentence marked on the page
- A natural voice made on the device on Android; Premium and Siri voices on iPhone and iPad
- Keeps reading with the screen off; pause from the notification, headphones or lock screen
- A one-sentence view: the sentence being read stands alone in large type in the middle of the screen, the one before it faint above it — for listening from across the room or reading along
- Speed from 0.8× to 2×; stop at the end of a chapter with the voice fading out, or after 15, 30 or 60 minutes

**Translate and look up**
- Offline translation of a selection or a whole page (ML Kit on Android, Apple Translation on iOS)
- Offline dictionaries (StarDict, TSV, Yomitan on Android) and the system dictionary

**Across your devices**
- Optional sync of your library, positions, marks and notebooks to your own Google Drive (Android) or iCloud (iPhone and iPad). Fumiha has no server of its own
- Send a book to a nearby device with no Wi-Fi around: scan a QR code and the file goes over a direct, encrypted connection (between iPhone and iPad over Multipeer)
- Backup and restore of everything you read and wrote, in one file both platforms open

**Keep track**
- Reading statistics for today, this week and all time: minutes read, books finished and time per book
- A daily reading goal, also on the Apple Watch

**Yours**
- No Fumiha account, no ads, no tracking
- Optional Calibre Content Server (OPDS) catalog
- English, Türkçe, 日本語
- Home screen cards for the books and notebooks you used last; on iPhone also Lock Screen widgets and an Apple Watch app that turns pages and shows your reading

<p align="center">
  <img src="docs/images/en-03.jpg" width="31%" alt="Selection strip">
  <img src="docs/images/en-05.jpg" width="31%" alt="Vertical Japanese">
  <img src="docs/images/en-06.jpg" width="31%" alt="Reader menu">
</p>

<p align="center">
  <img src="docs/images/en-08.jpg" width="31%" alt="One-sentence view">
  <img src="docs/images/en-10.jpg" width="31%" alt="Send to a nearby device">
  <img src="docs/images/en-09.jpg" width="31%" alt="Reading statistics">
</p>

## Home screen

Pick up where you left off without opening the app. The cards come in the sizes the BOOX launcher offers: the books you read last as a list, large covers, a grid, a shelf or a row; the notebooks you wrote in last as a list or as pages; or both side by side.

<p align="center">
  <img src="docs/images/en-07.jpg" width="31%" alt="Home screen cards on a tablet">
  <img src="docs/images/widget-pair-en.jpg" width="66%" alt="Library and notes widget, 6×3">
</p>

## iPhone and iPad

The Apple app shares the library, reader controls and notebook with Android through Kotlin and Compose Multiplatform, and uses Apple's own frameworks for pages, text recognition, speech, translation and the Apple Pencil. What each platform has is set out in the [feature table](docs/ozellik-tablosu.md); how the iOS app is built is in [docs/ios.md](docs/ios.md).

### iPhone

The same library, reader and notebook on a phone, with read-aloud in the one-sentence view and a book sent to a nearby device by QR code.

<p align="center">
  <img src="docs/images/ios/iphone-01.jpg" width="24%" alt="Library">
  <img src="docs/images/ios/iphone-02.jpg" width="24%" alt="Reading">
  <img src="docs/images/ios/iphone-03.jpg" width="24%" alt="Notebook with the pen">
</p>

<p align="center">
  <img src="docs/images/ios/iphone-04.jpg" width="24%" alt="Listening one sentence at a time">
  <img src="docs/images/ios/iphone-05.jpg" width="24%" alt="Vertical Japanese">
  <img src="docs/images/ios/iphone-06.jpg" width="24%" alt="Sending a book nearby">
</p>

### iPad

With the Apple Pencil, the book and its notebook side by side.

<p align="center">
  <img src="docs/images/ios/ipad-01.jpg" width="31%" alt="Library">
  <img src="docs/images/ios/ipad-02.jpg" width="31%" alt="Writing in the margins">
  <img src="docs/images/ios/ipad-03.jpg" width="31%" alt="Marking a passage">
</p>

<p align="center">
  <img src="docs/images/ios/ipad-04.jpg" width="31%" alt="Quotes and handwriting">
  <img src="docs/images/ios/ipad-05.jpg" width="31%" alt="Vertical Japanese">
  <img src="docs/images/ios/ipad-06.jpg" width="31%" alt="Reader menu">
</p>

### Apple Watch

The watch turns the pages of the book open on the iPhone and shows today's reading against your daily goal, the week and your reading streak.

<p align="center">
  <img src="docs/images/ios/watch-01.jpg" width="22%" alt="Turning pages from the watch">
  <img src="docs/images/ios/watch-02.jpg" width="22%" alt="Today's reading against the daily goal">
  <img src="docs/images/ios/watch-03.jpg" width="22%" alt="Reading statistics">
</p>

## Install

Fumiha runs on Android 8.0 or later and on iOS 17 or later (translation needs iOS 18). On Android it is designed for 10″ e-ink tablets and works best on BOOX devices.

To build the Android app yourself you need JDK 17 and Android SDK Platform 37:

```sh
./gradlew :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

The iPhone and iPad app is built with Xcode on Apple Silicon; see [docs/ios.md](docs/ios.md). Building, testing and releasing are described in [docs/gelistirme.md](docs/gelistirme.md), and what changed in each version in [CHANGELOG.md](CHANGELOG.md).

## Privacy

Your books and notes stay on your device unless you turn on sync, and then they go only to your own Drive or iCloud. On Android, Google ML Kit, which recognises and translates text on the device, sends its own diagnostic data to Google; book text is not sent. The full policy: [English](docs/privacy.en.md) · [Türkçe](docs/privacy.md).

## How it is made

The [docs](docs/README.md) (mostly in Turkish) cover the concept, the architecture, and what we learned making a pen feel right on E Ink: how the firmware paints the ink, why a dragged shape never reached the panel, and how the screen is refreshed.

The books in the screenshots are in the public domain: *Alice's Adventures in Wonderland*, *Pride and Prejudice*, *Frankenstein* and *The Art of War* from [Standard Ebooks](https://standardebooks.org), 夏目漱石『こころ』 and 宮沢賢治『銀河鉄道の夜』 from [青空文庫](https://www.aozora.gr.jp), and Ömer Seyfettin's stories from [Vikikaynak](https://tr.wikisource.org). [scripts/make-showcase-books.py](scripts/make-showcase-books.py) rebuilds them with their covers.

## Name

*Fumi* (文) is writing, a letter; *ha* (羽) is a wing, a feather. Words, and the quill that answers them.

## License

Fumiha is free software under the [GNU General Public License v3.0](LICENSE). The libraries it uses and their licences are listed in the app under **Settings → About**. Scanned Turkish pages are read with the words of the [Turkish Data Depository's Hunspell dictionary](https://github.com/tdd-ai/hunspell-tr) (MPL-2.0), which [scripts/TurkishWords.java](scripts/TurkishWords.java) turns into the app's word list.
