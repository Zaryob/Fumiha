<p align="center">
  <img src="docs/images/icon.png" width="96" alt="Fumiha icon">
</p>

<h1 align="center">Fumiha</h1>

<p align="center">
  <b>Read, write by hand, keep notes — on your e-ink tablet.</b><br>
  A calm, offline library, reader and notebook, made on a BOOX Note Air6 C.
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

**Yours, offline**
- No account, no ads, no analytics
- Offline dictionaries (StarDict, TSV) and read-aloud with your device's voices
- Optional Calibre Content Server catalog
- Backup and restore of everything you read and wrote
- English, Türkçe, 日本語
- Home screen cards for the books and notebooks you used last

<p align="center">
  <img src="docs/images/en-03.jpg" width="31%" alt="Selection strip">
  <img src="docs/images/en-05.jpg" width="31%" alt="Vertical Japanese">
  <img src="docs/images/en-06.jpg" width="31%" alt="Reader menu">
</p>

## Home screen

Pick up where you left off without opening the app. The cards come in the sizes the BOOX launcher offers: the books you read last as a list, large covers, a grid, a shelf or a row; the notebooks you wrote in last as a list or as pages; or both side by side.

<p align="center">
  <img src="docs/images/en-07.jpg" width="31%" alt="Home screen cards on a tablet">
  <img src="docs/images/widget-pair-en.jpg" width="66%" alt="Library and notes widget, 6×3">
</p>

## Install

Fumiha runs on Android 8.0 or later; it is designed for 10″ e-ink tablets and works best on BOOX devices.

To build it yourself you need JDK 17 and Android SDK Platform 37:

```sh
./gradlew :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Building, testing and releasing are described in [docs/gelistirme.md](docs/gelistirme.md).

## How it is made

The [docs](docs/README.md) (in Turkish) cover the concept, the architecture, and what we learned making a pen feel right on E Ink: how the firmware paints the ink, why a dragged shape never reached the panel, and how the screen is refreshed.

The books in the screenshots are in the public domain: *Alice's Adventures in Wonderland*, *Pride and Prejudice*, *Frankenstein* and *The Art of War* from [Standard Ebooks](https://standardebooks.org), 夏目漱石『こころ』 and 宮沢賢治『銀河鉄道の夜』 from [青空文庫](https://www.aozora.gr.jp), and Ömer Seyfettin's stories from [Vikikaynak](https://tr.wikisource.org). [scripts/make-showcase-books.py](scripts/make-showcase-books.py) rebuilds them with their covers.

## Name

*Fumi* (文) is writing, a letter; *ha* (羽) is a wing, a feather. Words, and the quill that answers them.

## License

Fumiha is free software under the [GNU General Public License v3.0](LICENSE). The libraries it uses and their licences are listed in the app under **Settings → About**. Scanned Turkish pages are read with the words of the [Turkish Data Depository's Hunspell dictionary](https://github.com/tdd-ai/hunspell-tr) (MPL-2.0), which [scripts/TurkishWords.java](scripts/TurkishWords.java) turns into the app's word list.
