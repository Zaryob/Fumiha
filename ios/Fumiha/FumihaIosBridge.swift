import AVFoundation
import Foundation
import FumihaKit
import PDFKit
import UIKit
import UniformTypeIdentifiers

@MainActor
final class FumihaIosBridge: NSObject, ObservableObject, UIDocumentPickerDelegate {
    private enum PickerMode {
        case importPDF
        case importFolder
        case restoreBackup
        case exportBackup(URL)
    }

    private let store: BookStore
    private(set) lazy var controller = FumihaIosController(platform: Platform(self))

    // Keep the weak link on the ARC side so the catalog closes even if Kotlin GC runs later.
    private final class Platform: NSObject, FumihaIosPlatform {
        weak var bridge: FumihaIosBridge?

        init(_ bridge: FumihaIosBridge) { self.bridge = bridge }

        func handleAction(action: String, state: UiState) -> Bool {
            MainActor.assumeIsolated { [weak bridge] in
                guard let bridge else { return false }
                return bridge.handleActionOnMain(action: action, state: bridge.controller.currentState())
            }
        }

        func loadCoverBytes(bookId: Int32) -> KotlinByteArray? {
            bridge?.loadCoverBytes(bookId: bookId)
        }

        func createReaderPageView(bookId: Int32, page: Int32) -> UIView {
            MainActor.assumeIsolated { [weak bridge] in bridge?.createReaderPageViewOnMain() ?? UIView() }
        }

        func updateReaderPageView(view: UIView, bookId: Int32, page: Int32, background: String) {
            MainActor.assumeIsolated { [weak bridge] in
                bridge?.updateReaderPageViewOnMain(view: view, bookId: bookId, page: page, background: background)
            }
        }
    }

    private var idByBookKey: [String: Int32] = [:]
    private var bookById: [Int32: Book] = [:]
    private var nextUiId: Int32 = 1

    private weak var activePdfView: PDFView?
    private var activeBookUiId: Int32 = 0
    private var activePdfDocument: PDFDocument?
    private var isSyncingPage = false
    private var textSource: PDFTextSource?
    private var textTask: Task<Void, Never>?
    private var searchTask: Task<Void, Never>?
    private var stopScan = false
    private let speaker = BookSpeaker()
    private var speechMarks: [PDFAnnotation] = []
    nonisolated(unsafe) private var pageObserver: NSObjectProtocol?
    private var pickerMode: PickerMode?

    init(store: BookStore = BookStore()) {
        self.store = store
        super.init()
        speaker.changed = { [weak self] in self?.syncSpeech() }
        speaker.failed = { [weak self] in self?.showMessage($0) }
        speaker.focus = { [weak self] page, words, range in self?.showSentence(page, words: words, range: range) }
        refreshCatalog()
    }

    deinit {
        if let pageObserver {
            NotificationCenter.default.removeObserver(pageObserver)
        }
    }

    func makeViewController() -> UIViewController {
        controller.makeViewController()
    }

    // MARK: - Catalog Sync

    func refreshCatalog() {
        Task { @MainActor in
            do {
                let loadedBooks = try await store.books()
                let loadedShelves = try store.shelves()
                applyCatalog(books: loadedBooks, shelves: loadedShelves)
            } catch {
                showMessage(error.localizedDescription)
            }
        }
    }

    private func applyCatalog(books: [Book], shelves: [CatalogShelf]) {
        var newMap: [Int32: Book] = [:]
        var uiIdForBookId: [String: Int32] = [:]

        for book in books {
            let uiId: Int32
            if let existing = idByBookKey[book.id] {
                uiId = existing
            } else {
                uiId = nextUiId
                nextUiId += 1
                idByBookKey[book.id] = uiId
            }
            newMap[uiId] = book
            uiIdForBookId[book.id] = uiId
        }
        bookById = newMap

        let openedOrder = books.sorted { $0.lastOpened > $1.lastOpened }
        let addedOrder = books.sorted { $0.added > $1.added }
        var lastRank: [String: Int32] = [:]
        var addedRank: [String: Int32] = [:]
        for (idx, b) in openedOrder.enumerated() { lastRank[b.id] = Int32(idx + 1) }
        for (idx, b) in addedOrder.enumerated() { addedRank[b.id] = Int32(idx + 1) }

        func toDemoBook(_ book: Book) -> DemoBook {
            let uiId = uiIdForBookId[book.id] ?? 0
            let progress = Int32(book.progress ?? CatalogDatabase.progressForPage(book.page, total: book.pages))
            let mb = Double(book.size) / (1024.0 * 1024.0)
            let openedMs = Int64((book.lastOpened.timeIntervalSince1970 * 1000.0).rounded())
            return DemoBook(
                id: uiId,
                t: book.title,
                a: book.author ?? "",
                f: book.format,
                p: progress,
                series: book.series,
                sn: 0,
                tags: book.tags,
                mb: mb,
                dir: "",
                last: lastRank[book.id] ?? 0,
                added: addedRank[book.id] ?? 0,
                pages: Int32(book.pages),
                fixed: true,
                filename: book.filename,
                favorite: book.favorite,
                folderIds: Set<String>(),
                openedAt: openedMs,
                addedAt: book.added,
                positionLabel: "\(book.page) / \(max(1, book.pages))"
            )
        }

        let demoBooks = books.map(toDemoBook)
        let demoRecent = openedOrder.filter {
            let pct = $0.progress ?? CatalogDatabase.progressForPage($0.page, total: $0.pages)
            return (1...99).contains(pct)
        }.prefix(12).map(toDemoBook)

        let demoShelves = shelves.map { shelf -> DemoShelf in
            let ids = books.filter { $0.shelfId == shelf.id }.compactMap { book -> KotlinInt? in
                guard let uiId = uiIdForBookId[book.id] else { return nil }
                return KotlinInt(value: uiId)
            }
            return DemoShelf(n: shelf.name, ids: ids, catalogId: KotlinLong(value: shelf.id))
        }

        let appVersion = Bundle.main.infoDictionary?["CFBundleShortVersionString"] as? String ?? "1.0"
        let next = FumihaIosRootKt.applyCatalogSnapshot(
            state: controller.currentState(),
            books: demoBooks,
            shelves: demoShelves,
            recent: Array(demoRecent),
            loading: false,
            appVersion: appVersion
        )
        controller.replaceState(next: next)
        controller.bumpCovers()
    }

    private func showMessage(_ text: String) {
        let next = FumihaIosRootKt.setMessageInState(state: controller.currentState(), message: text)
        controller.replaceState(next: next)
    }

    // MARK: - FumihaIosPlatform

    nonisolated private func loadCoverBytes(bookId: Int32) -> KotlinByteArray? {
        let urlPair: (cover: URL, pdf: URL)? = DispatchQueue.main.sync {
            guard let book = bookById[bookId] else { return nil }
            return (store.cover(book), store.pdf(book))
        }
        guard let urlPair else { return nil }

        let imageData: Data?
        if let saved = try? Data(contentsOf: urlPair.cover), !saved.isEmpty {
            imageData = saved
        } else if let doc = PDFDocument(url: urlPair.pdf),
                  let firstPage = doc.page(at: 0) {
            let thumb = firstPage.thumbnail(of: CGSize(width: 240, height: 340), for: .mediaBox)
            imageData = thumb.jpegData(compressionQuality: 0.85)
        } else {
            imageData = nil
        }

        guard let data = imageData, !data.isEmpty else { return nil }
        return data.kotlinBytes()
    }

    private func createReaderPageViewOnMain() -> UIView {
        let pdfView = ReaderPDFView()
        pdfView.onLayout = { [weak self, weak pdfView] in
            guard let self, let pdfView, pdfView === self.activePdfView, !pdfView.bounds.isEmpty else { return }
            if pdfView.document !== self.activePdfDocument {
                let state = self.controller.currentState()
                self.updateReaderPageViewOnMain(view: pdfView, bookId: self.activeBookUiId,
                    page: state.i(path: "r.page", default: 1), background: state.readingBackground())
            }
            guard let page = pdfView.currentPage, let document = pdfView.document,
                  document === self.activePdfDocument else { return }
            let number = document.index(for: page)
            guard number < document.pageCount else { return }
            let bounds = pdfView.convert(page.bounds(for: pdfView.displayBox), from: page)
            let scale = pdfView.traitCollection.displayScale
            guard !bounds.isEmpty, bounds.minX.isFinite, bounds.minY.isFinite,
                  bounds.width.isFinite, bounds.height.isFinite, scale > 0 else { return }
            self.controller.projectPage(book: self.activeBookUiId, page: Int32(number + 1),
                left: Float(bounds.minX * scale), top: Float(bounds.minY * scale),
                width: Float(bounds.width * scale), height: Float(bounds.height * scale))
        }
        pdfView.displayMode = .singlePage
        pdfView.displayDirection = .horizontal
        pdfView.usePageViewController(true)

        let tapRecognizer = UITapGestureRecognizer(target: self, action: #selector(handleReaderTap(_:)))
        tapRecognizer.cancelsTouchesInView = false
        pdfView.addGestureRecognizer(tapRecognizer)

        if let oldObserver = pageObserver {
            NotificationCenter.default.removeObserver(oldObserver)
        }
        pageObserver = NotificationCenter.default.addObserver(
            forName: .PDFViewPageChanged,
            object: pdfView,
            queue: .main
        ) { [weak self] _ in
            Task { @MainActor in
                self?.handlePdfPageChanged()
                self?.activePdfView?.setNeedsLayout()
            }
        }

        activePdfView = pdfView
        return pdfView
    }

    private func updateReaderPageViewOnMain(view: UIView, bookId: Int32, page: Int32, background: String) {
        guard let pdfView = view as? PDFView else { return }
        activePdfView = pdfView

        pdfView.backgroundColor = switch background {
        case "night": UIColor(red: 0.09, green: 0.09, blue: 0.09, alpha: 1)
        case "sepia": UIColor(red: 0.96, green: 0.93, blue: 0.86, alpha: 1)
        default: UIColor(red: 0.97, green: 0.96, blue: 0.93, alpha: 1)
        }

        // Compose creates the view at zero size. Let PDFKit fit the page only after layout.
        guard !pdfView.bounds.isEmpty, bookId == activeBookUiId, let document = activePdfDocument else { return }
        if pdfView.document !== document {
            isSyncingPage = true
            pdfView.autoScales = true
            pdfView.document = document
            isSyncingPage = false
        }

        guard let doc = pdfView.document, doc.pageCount > 0 else { return }
        let clamped = max(0, min(doc.pageCount - 1, Int(page) - 1))
        if let targetPage = doc.page(at: clamped) {
            let currentIdx = pdfView.currentPage.map { doc.index(for: $0) } ?? -1
            if currentIdx != clamped {
                isSyncingPage = true
                pdfView.go(to: targetPage)
                pdfView.setNeedsLayout()
                isSyncingPage = false
            }
        }
    }

    private func handleActionOnMain(action: String, state: UiState) -> Bool {
        let command = action.split(separator: ":", maxSplits: 1, omittingEmptySubsequences: false).first.map(String.init) ?? action
        let payload = action.contains(":") ? String(action.split(separator: ":", maxSplits: 1, omittingEmptySubsequences: false).last ?? "") : ""

        switch command {
        case "open":
            if let uiId = Int32(payload) {
                openBook(uiId: uiId)
            }
            return true

        case "book":
            if state.b(path: "lib.select", default: false) {
                return false
            }
            if let uiId = Int32(payload) {
                openBook(uiId: uiId)
            }
            return true

        case "catalog":
            return handleCatalogAction(payload: payload, state: state)

        case "reader" where payload.hasPrefix("tap:"):
            if let zone = payload.split(separator: ":").last {
                controller.dispatch(action: "zone:\(zone)")
            }
            return true

        case "ink", "inksplit", "inkFill", "inkTextCommit", "eraseink", "erasesplit",
             "eraseInkBatch", "eraseInkAt", "undo", "redo", "clearink":
            if let book = bookById[activeBookUiId], let slot = controller.editInk(action: action) {
                do {
                    let strokes = controller.currentState().ink(split: slot == "notebook")
                    try store.saveInk(strokes, book: book, slot: slot)
                } catch {
                    showMessage(error.localizedDescription)
                }
            }
            return true

        case "tts":
            controller.reduceAction(action: "tts")
            toggleSpeech()
            return true
        case "ttsPause":
            speaker.togglePause()
            return true
        case "ttsSkip":
            speaker.skip(payload == "-1" ? -1 : 1)
            return true
        case "ttsSpeed":
            if let speed = Double(payload) { speaker.setSpeed(speed) }
            return true
        case "ttsSleep":
            speaker.setSleep(Int(payload) ?? 0)
            return true
        case "ttsVoices":
            let preferred = Set(Locale.preferredLanguages.map { String($0.prefix(2)) })
            let options = AVSpeechSynthesisVoice.speechVoices().map { voice in
                let locale = Locale.current.localizedString(forIdentifier: voice.language) ?? voice.language
                return DeviceVoice(id: voice.identifier, label: "\(locale) · \(voice.name)",
                                   preferred: preferred.contains(String(voice.language.prefix(2))))
            }.sorted { $0.label.localizedStandardCompare($1.label) == .orderedAscending }
            controller.showVoices(options: options)
            return true
        case "ttsVoice":
            speaker.setVoice(payload)
            return true

        case "pdfOcr":
            guard let source = textSource else { return true }
            controller.showOcr()
            let number = Int(state.i(path: "r.page", default: 1))
            textTask?.cancel()
            textTask = Task {
                let preview = try? await source.preview(number)
                await refreshCoverage(source, preview: preview)
            }
            return true
        case "pdfOcrStart":
            scanPages(payload)
            return true
        case "pdfOcrStop":
            stopScan = true
            controller.stopOcr()
            return true
        case "closePdfOcr", "closePdfText":
            textTask?.cancel()
            controller.closeOcr()
            return true
        case "pdfText", "pdfTextTurn":
            if command == "pdfTextTurn" { controller.dispatch(action: "turn:\(payload)") }
            readPageText()
            return true
        case "searchBook":
            search(state)
            return true
        case "searchHit", "bookmarkGo":
            if let page = Int32(payload), page > 0, page <= state.document.pages {
                controller.reduceAction(action: "jump:\(page)")
                controller.reduceAction(action: "set:r.menu:false")
                persistAndSyncReaderState()
            }
            return true

        case "turn", "jump", "ch", "backpos", "forwardpos", "bm", "zone", "zact":
            controller.reduceAction(action: action)
            if controller.currentState().b(path: "r.tts", default: false) != speaker.active { toggleSpeech() }
            persistAndSyncReaderState()
            return true

        case "go", "back", "tabclose", "lib", "libDirect", "exitDocumentConfirm":
            persistCurrentBookPosition(from: state)
            controller.reduceAction(action: action)
            let nextState = controller.currentState()
            if speaker.active && !nextState.b(path: "r.tts", default: false) { speaker.stop() }
            if nextState.s(path: "screen", default: "library") == "library" {
                cancelReaderTasks()
                activeBookUiId = 0
                activePdfDocument = nil
                refreshCatalog()
            } else {
                let nextBook = nextState.i(path: "r.book", default: 0)
                if nextBook > 0 && nextBook != activeBookUiId {
                    openBook(uiId: nextBook)
                }
            }
            return true

        default:
            return false
        }
    }

    // MARK: - Actions

    private func openBook(uiId: Int32) {
        guard var book = bookById[uiId] else { return }
        guard let doc = PDFDocument(url: store.pdf(book)) else {
            showMessage(BookError.unreadable.localizedDescription)
            return
        }
        cancelReaderTasks()
        textSource = PDFTextSource(url: store.pdf(book))
        book.lastOpened = Date()
        bookById[uiId] = book
        try? store.save(book)

        activeBookUiId = uiId
        activePdfDocument = doc
        let chapters = extractChapters(from: doc.outlineRoot, in: doc, level: 0)
        let totalPages = Int32(max(1, doc.pageCount))
        let page = Int32(max(1, min(doc.pageCount, book.page)))
        let bookmarks = book.bookmarks.sorted().map { KotlinInt(value: Int32($0)) }

        let next = FumihaIosRootKt.openBookInState(
            state: controller.currentState(),
            bookId: uiId,
            page: page,
            totalPages: totalPages,
            bookmarks: bookmarks,
            chapters: chapters
        )
        controller.replaceState(next: next)
        do {
            try store.loadInk(book: book, into: controller)
        } catch {
            showMessage(error.localizedDescription)
        }
    }

    private func handleCatalogAction(payload: String, state: UiState) -> Bool {
        let sub = payload.split(separator: ":", maxSplits: 1, omittingEmptySubsequences: false).first.map(String.init) ?? payload
        let arg = payload.contains(":") ? String(payload.split(separator: ":", maxSplits: 1, omittingEmptySubsequences: false).last ?? "") : ""

        switch sub {
        case "import":
            controller.reduceAction(action: "sheet:")
            presentPicker(UIDocumentPickerViewController(forOpeningContentTypes: [.folder], asCopy: false),
                          allowsMultiple: false, mode: .importFolder)
            return true

        case "openFile":
            controller.reduceAction(action: "sheet:")
            presentPicker(
                UIDocumentPickerViewController(forOpeningContentTypes: [.pdf], asCopy: true),
                allowsMultiple: true,
                mode: .importPDF
            )
            return true

        case "refresh":
            refreshCatalog()
            return true

        case "favorite":
            if let uiId = Int32(arg), var book = bookById[uiId] {
                book.favorite.toggle()
                try? store.setFavorite(book, favorite: book.favorite)
                refreshCatalog()
            }
            return true

        case "newShelf":
            let name = arg.trimmingCharacters(in: .whitespacesAndNewlines)
            if !name.isEmpty {
                do {
                    _ = try store.createShelf(name: name)
                    controller.reduceAction(action: "sheet:")
                    refreshCatalog()
                } catch {
                    showMessage(error.localizedDescription)
                }
            }
            return true

        case "renameShelf":
            let parts = arg.split(separator: ":", maxSplits: 1, omittingEmptySubsequences: false)
            if parts.count == 2, let shelfId = Int64(parts[0]) {
                let name = String(parts[1]).trimmingCharacters(in: .whitespacesAndNewlines)
                if !name.isEmpty {
                    do {
                        try store.database().renameShelf(id: shelfId, name: name)
                        refreshCatalog()
                    } catch {
                        showMessage(error.localizedDescription)
                    }
                }
            }
            return true

        case "deleteShelf":
            if let shelfId = Int64(arg) {
                try? store.deleteShelf(id: shelfId)
                refreshCatalog()
            }
            return true

        case "move":
            if let shelfId = Int64(arg) {
                for id in targetUiIds(in: state) {
                    if let book = bookById[id] {
                        try? store.assignShelf(bookId: book.id, shelfId: shelfId)
                    }
                }
                controller.reduceAction(action: "sheet:")
                if state.b(path: "lib.select", default: false) {
                    controller.reduceAction(action: "selend")
                }
                refreshCatalog()
            }
            return true

        case "hide":
            for id in targetUiIds(in: state) {
                if let book = bookById[id] {
                    try? store.remove(book)
                }
            }
            controller.reduceAction(action: "sheet:")
            if state.b(path: "lib.select", default: false) {
                controller.reduceAction(action: "selend")
            }
            refreshCatalog()
            return true

        case "exportBackup":
            do {
                let json = try store.exportBackupJSON()
                let tempURL = FileManager.default.temporaryDirectory.appendingPathComponent("Fumiha-backup.json")
                try json.write(to: tempURL, atomically: true, encoding: .utf8)
                presentPicker(
                    UIDocumentPickerViewController(forExporting: [tempURL], asCopy: true),
                    allowsMultiple: false,
                    mode: .exportBackup(tempURL)
                )
            } catch {
                showMessage(error.localizedDescription)
            }
            return true

        case "restoreBackup":
            presentPicker(
                UIDocumentPickerViewController(forOpeningContentTypes: [.json, .plainText], asCopy: true),
                allowsMultiple: false,
                mode: .restoreBackup
            )
            return true

        default:
            return false
        }
    }

    private func targetUiIds(in state: UiState) -> [Int32] {
        let selected = state.ints(path: "lib.sel").map { $0.int32Value }
        if !selected.isEmpty { return selected }
        let single = state.i(path: "lib.book", default: 0)
        return single > 0 ? [single] : []
    }

    // MARK: - Reader Sync & Taps

    private func handlePdfPageChanged() {
        guard !isSyncingPage,
              let pdfView = activePdfView,
              let doc = pdfView.document,
              let currentPage = pdfView.currentPage else { return }
        let pageOneBased = Int32(doc.index(for: currentPage) + 1)
        let currentState = controller.currentState()
        if pageOneBased == currentState.i(path: "r.page", default: 1) { return }

        let next = FumihaIosRootKt.updatePageInState(state: currentState, page: pageOneBased, bookmarks: nil)
        controller.replaceState(next: next)
        persistCurrentBookPosition(from: next)
        speaker.move(to: Int(pageOneBased))
    }

    private func persistAndSyncReaderState() {
        let state = controller.currentState()
        persistCurrentBookPosition(from: state)
        speaker.move(to: Int(state.i(path: "r.page", default: 1)))
        if let pdfView = activePdfView {
            updateReaderPageViewOnMain(
                view: pdfView,
                bookId: state.i(path: "r.book", default: 0),
                page: state.i(path: "r.page", default: 1),
                background: state.readingBackground()
            )
        }
    }

    private func persistCurrentBookPosition(from state: UiState) {
        let uiId = state.i(path: "r.book", default: 0)
        guard uiId > 0, var book = bookById[uiId] else { return }
        let page = max(1, Int(state.i(path: "r.page", default: Int32(book.page))))
        let bookmarks = Set(state.ints(path: "r.bms").map { Int($0.int32Value) })
        book.page = page
        book.progress = CatalogDatabase.progressForPage(page, total: book.pages)
        book.bookmarks = bookmarks
        book.lastOpened = Date()
        bookById[uiId] = book
        try? store.save(book)
    }

    @objc private func handleReaderTap(_ gesture: UITapGestureRecognizer) {
        guard gesture.state == .ended,
              let view = gesture.view,
              view.bounds.width > 0,
              view.bounds.height > 0 else { return }
        let point = gesture.location(in: view)
        let zone = TouchZonesKt.touchZoneIndex(
            xFraction: Float(point.x / view.bounds.width),
            yFraction: Float(point.y / view.bounds.height)
        )
        controller.dispatch(action: "zone:\(zone)")
    }

    private func extractChapters(from root: PDFOutline?, in doc: PDFDocument, level: Int32) -> [DocumentChapter] {
        guard let root else { return [] }
        var chapters: [DocumentChapter] = []
        for idx in 0..<root.numberOfChildren {
            guard let child = root.child(at: idx) else { continue }
            let title = child.label?.trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
            if let page = child.destination?.page, !title.isEmpty {
                let pageNum = Int32(doc.index(for: page) + 1)
                chapters.append(DocumentChapter(title: title, page: pageNum, level: level))
            }
            chapters.append(contentsOf: extractChapters(from: child, in: doc, level: level + 1))
        }
        return chapters
    }

    // MARK: - Read aloud

    private func toggleSpeech() {
        if speaker.active { speaker.stop(); return }
        guard let source = textSource, let book = bookById[activeBookUiId] else { syncSpeech(); return }
        let state = controller.currentState()
        speaker.start(source: source, page: Int(state.i(path: "r.page", default: 1)),
                      pages: Int(state.document.pages), title: book.title)
    }

    private func syncSpeech() {
        let name = speaker.voiceID == "device" ? "" : AVSpeechSynthesisVoice(identifier: speaker.voiceID)?.name ?? ""
        controller.speechState(active: speaker.active, paused: speaker.paused, waiting: speaker.waiting,
                               speed: speaker.speed, sleep: Int32(speaker.sleepMinutes), voice: speaker.voiceID, name: name)
    }

    private func showSentence(_ number: Int, words: PageWords, range: NSRange?) {
        for mark in speechMarks { mark.page?.removeAnnotation(mark) }
        speechMarks.removeAll()
        activePdfView?.highlightedSelections = nil
        guard let range else { return }
        let state = controller.currentState()
        if number != state.i(path: "r.page", default: 1) {
            controller.replaceState(next: FumihaIosRootKt.updatePageInState(state: state, page: Int32(number), bookmarks: nil))
            persistAndSyncReaderState()
        }
        guard let view = activePdfView, let page = view.document?.page(at: number - 1) else { return }
        if !words.recognized {
            let original = (page.string ?? "") as NSString
            let offset = original.range(of: words.text).location
            guard offset != NSNotFound, let selection = page.selection(for:
                NSRange(location: offset + range.location, length: range.length)) else { return }
            selection.color = UIColor.systemYellow.withAlphaComponent(0.38)
            view.highlightedSelections = [selection]
            return
        }
        let bounds = view.convert(page.bounds(for: .cropBox), from: page)
        var offset = 0
        for line in words.lines {
            let length = (line.text as NSString).length
            defer { offset += length + 1 }
            guard NSIntersectionRange(range, NSRange(location: offset, length: length)).length > 0 else { continue }
            let rect = CGRect(x: bounds.minX + line.box.minX * bounds.width,
                              y: bounds.minY + (1 - line.box.maxY) * bounds.height,
                              width: line.box.width * bounds.width, height: line.box.height * bounds.height)
            let mark = PDFAnnotation(bounds: view.convert(rect, to: page), forType: .highlight, withProperties: nil)
            mark.color = UIColor.systemYellow.withAlphaComponent(0.38)
            page.addAnnotation(mark)
            speechMarks.append(mark)
        }
    }

    // MARK: - Page text, OCR and book search

    private func cancelReaderTasks() {
        speaker.stop()
        textTask?.cancel()
        searchTask?.cancel()
        textSource = nil
        controller.closeOcr()
    }

    private func readPageText() {
        guard let source = textSource else { return }
        let page = controller.currentState().i(path: "r.page", default: 1)
        textTask?.cancel()
        controller.showText(page: page, text: nil, recognized: false, failed: false)
        textTask = Task {
            let words = try? await source.read(Int(page))
            guard !Task.isCancelled else { return }
            controller.showText(page: page, text: words?.text, recognized: words?.recognized ?? false, failed: words == nil)
        }
    }

    private func refreshCoverage(_ source: PDFTextSource, preview: Data? = nil) async {
        let pages = try? await source.coverage()
        guard !Task.isCancelled else { return }
        controller.ocrCoverage(pages: pages?.map { KotlinInt(value: Int32($0)) }, preview: preview?.kotlinBytes())
    }

    private func scanPages(_ payload: String) {
        let fields = payload.split(separator: ":")
        guard let source = textSource, fields.count == 5,
              let start = Int(fields[0]), let end = Int(fields[1]), start >= 1, start <= end,
              end <= controller.currentState().document.pages, let division = Int(fields[3]) else { return }
        textTask?.cancel()
        stopScan = false
        textTask = Task {
            var recognized: Int32 = 0, cached: Int32 = 0, empty: Int32 = 0, failures: Int32 = 0
            @MainActor func report(running: Bool) {
                controller.ocrProgress(total: Int32(end - start + 1), recognized: recognized, cached: cached,
                                       empty: empty, failures: failures, running: running)
            }
            report(running: true)
            for number in start...end {
                if stopScan { break }
                let result = try? await source.scan(number, mode: String(fields[2]), division: division, force: fields[4] == "true")
                guard !Task.isCancelled else { return }
                switch result {
                case .recognized: recognized += 1
                case .cached: cached += 1
                case .empty: empty += 1
                case nil: failures += 1
                }
                report(running: true)
            }
            await refreshCoverage(source)
            if !Task.isCancelled { report(running: false) }
        }
    }

    private func search(_ state: UiState) {
        guard let source = textSource else { return }
        searchTask?.cancel()
        let query = state.s(path: "r.find", default: "").trimmingCharacters(in: .whitespacesAndNewlines)
        let marks = state.s(path: "r.search.scope", default: "") == "marks"
        let numbers = marks ? state.ints(path: "r.bms").map(\.intValue) : Array(1...Int(state.document.pages))
        controller.searchResults(query: query, status: "busy", pages: [], excerpts: [])
        searchTask = Task {
            var pages: [KotlinInt] = [], excerpts: [String] = []
            do {
                for number in numbers {
                    let words = try await source.read(number, recognizeIfNeeded: false)
                    try Task.checkCancellation()
                    let text = words.text.replacingOccurrences(of: "\n", with: " ")
                    let range = text.localizedStandardRange(of: query)
                    guard let match = range?.lowerBound ?? (marks && query.isEmpty ? text.startIndex : nil) else { continue }
                    let start = text.index(match, offsetBy: -48, limitedBy: text.startIndex) ?? text.startIndex
                    excerpts.append(String(text[start...].prefix(150)))
                    pages.append(KotlinInt(value: Int32(number)))
                }
                if !Task.isCancelled {
                    controller.searchResults(query: query, status: pages.isEmpty ? "empty" : "ready", pages: pages, excerpts: excerpts)
                }
            } catch {
                if !Task.isCancelled { controller.searchResults(query: query, status: "error", pages: [], excerpts: []) }
            }
        }
    }

    // MARK: - Document Picker

    private func presentPicker(_ picker: UIDocumentPickerViewController, allowsMultiple: Bool, mode: PickerMode) {
        picker.allowsMultipleSelection = allowsMultiple
        picker.delegate = self
        pickerMode = mode
        topViewController()?.present(picker, animated: true)
    }

    func documentPickerWasCancelled(_ controller: UIDocumentPickerViewController) {
        if case let .exportBackup(tempURL) = pickerMode {
            try? FileManager.default.removeItem(at: tempURL)
        }
        pickerMode = nil
    }

    func documentPicker(_ controller: UIDocumentPickerViewController, didPickDocumentsAt urls: [URL]) {
        guard let mode = pickerMode else { return }
        pickerMode = nil

        switch mode {
        case .importPDF, .importFolder:
            Task { @MainActor in
                var imported = 0
                if case .importFolder = mode, let folder = urls.first {
                    imported = (try? await store.importFolder(folder)) ?? 0
                } else {
                    for url in urls {
                        if (try? await store.importPDF(from: url)) != nil { imported += 1 }
                    }
                }
                if imported == 0 { showMessage(BookError.invalidPDF.localizedDescription) }
                refreshCatalog()
            }

        case .restoreBackup:
            guard let url = urls.first else { return }
            let scoped = url.startAccessingSecurityScopedResource()
            defer { if scoped { url.stopAccessingSecurityScopedResource() } }
            do {
                let raw = try String(contentsOf: url, encoding: .utf8)
                let result = try store.restoreBackupJSON(raw)
                showMessage(String(localized: "Matched \(Int64(result.matched)) books, \(Int64(result.unmatched)) unmatched."))
                refreshCatalog()
            } catch {
                showMessage(error.localizedDescription)
            }

        case .exportBackup(let tempURL):
            try? FileManager.default.removeItem(at: tempURL)
        }
    }

    private func topViewController() -> UIViewController? {
        let scenes = UIApplication.shared.connectedScenes.compactMap { $0 as? UIWindowScene }
        let root = scenes.first(where: { $0.activationState == .foregroundActive })?.windows.first(where: \.isKeyWindow)?.rootViewController
            ?? scenes.first?.windows.first?.rootViewController
        var current = root
        while let presented = current?.presentedViewController {
            current = presented
        }
        return current
    }
}

/// PDFKit can finish laying out a new page after the Compose update has returned.
private final class ReaderPDFView: PDFView {
    var onLayout: () -> Void = {}
    private var pending = false

    override func layoutSubviews() {
        super.layoutSubviews()
        guard !pending else { return }
        pending = true
        DispatchQueue.main.async { [weak self] in
            self?.pending = false
            self?.onLayout()
        }
    }
}

private extension Data {
    func kotlinBytes() -> KotlinByteArray {
        let kotlinBytes = KotlinByteArray(size: Int32(count))
        withUnsafeBytes { rawBuffer in
            let bytes = rawBuffer.bindMemory(to: UInt8.self)
            for i in 0..<bytes.count {
                kotlinBytes.set(index: Int32(i), value: Int8(bitPattern: bytes[i]))
            }
        }
        return kotlinBytes
    }
}
