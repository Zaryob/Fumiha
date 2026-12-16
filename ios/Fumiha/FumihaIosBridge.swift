import Foundation
import FumihaKit
import PDFKit
import UIKit
import UniformTypeIdentifiers

@MainActor
final class FumihaIosBridge: NSObject, ObservableObject, FumihaIosPlatform, UIDocumentPickerDelegate {
    private enum PickerMode {
        case importPDF
        case restoreBackup
        case exportBackup(URL)
    }

    private let store = BookStore()
    private(set) lazy var controller: FumihaIosController = FumihaIosController(platform: self)

    private var idByBookKey: [String: Int32] = [:]
    private var bookById: [Int32: Book] = [:]
    private var nextUiId: Int32 = 1

    private weak var activePdfView: PDFView?
    private var activeBookUiId: Int32 = 0
    private var activePdfDocument: PDFDocument?
    private var isSyncingPage = false
    nonisolated(unsafe) private var pageObserver: NSObjectProtocol?
    private var pickerMode: PickerMode?

    override init() {
        super.init()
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

    nonisolated func loadCoverBytes(bookId: Int32) -> KotlinByteArray? {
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
        let kotlinBytes = KotlinByteArray(size: Int32(data.count))
        data.withUnsafeBytes { rawBuffer in
            let bytes = rawBuffer.bindMemory(to: UInt8.self)
            for i in 0..<bytes.count {
                kotlinBytes.set(index: Int32(i), value: Int8(bitPattern: bytes[i]))
            }
        }
        return kotlinBytes
    }

    nonisolated func createReaderPageView(bookId: Int32, page: Int32) -> UIView {
        MainActor.assumeIsolated {
            createReaderPageViewOnMain(bookId: bookId, page: page)
        }
    }

    private func createReaderPageViewOnMain(bookId: Int32, page: Int32) -> UIView {
        let pdfView = PDFView()
        pdfView.autoScales = true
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
            }
        }

        activePdfView = pdfView
        updateReaderPageViewOnMain(view: pdfView, bookId: bookId, page: page, background: "doc")
        return pdfView
    }

    nonisolated func updateReaderPageView(view: UIView, bookId: Int32, page: Int32, background: String) {
        MainActor.assumeIsolated {
            updateReaderPageViewOnMain(view: view, bookId: bookId, page: page, background: background)
        }
    }

    private func updateReaderPageViewOnMain(view: UIView, bookId: Int32, page: Int32, background: String) {
        guard let pdfView = view as? PDFView else { return }
        activePdfView = pdfView

        pdfView.backgroundColor = switch background {
        case "night": UIColor(red: 0.09, green: 0.09, blue: 0.09, alpha: 1)
        case "sepia": UIColor(red: 0.96, green: 0.93, blue: 0.86, alpha: 1)
        default: UIColor(red: 0.97, green: 0.96, blue: 0.93, alpha: 1)
        }

        if bookId != activeBookUiId || pdfView.document == nil {
            if let book = bookById[bookId], let doc = PDFDocument(url: store.pdf(book)) {
                activeBookUiId = bookId
                activePdfDocument = doc
                isSyncingPage = true
                pdfView.document = doc
                isSyncingPage = false
            }
        }

        guard let doc = pdfView.document, doc.pageCount > 0 else { return }
        let clamped = max(0, min(doc.pageCount - 1, Int(page) - 1))
        if let targetPage = doc.page(at: clamped) {
            let currentIdx = pdfView.currentPage.map { doc.index(for: $0) } ?? -1
            if currentIdx != clamped {
                isSyncingPage = true
                pdfView.go(to: targetPage)
                isSyncingPage = false
            }
        }
    }

    nonisolated func handleAction(action: String, state: UiState) -> Bool {
        MainActor.assumeIsolated {
            handleActionOnMain(action: action, state: controller.currentState())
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

        case "turn", "jump", "ch", "backpos", "forwardpos", "bookmarkGo", "bm", "zone":
            controller.reduceAction(action: action)
            persistAndSyncReaderState()
            return true

        case "go", "back", "tabclose":
            persistCurrentBookPosition(from: state)
            controller.reduceAction(action: action)
            let nextState = controller.currentState()
            if nextState.s(path: "screen", default: "library") == "library" {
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
            showMessage("PDF açılamadı.")
            return
        }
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
    }

    private func handleCatalogAction(payload: String, state: UiState) -> Bool {
        let sub = payload.split(separator: ":", maxSplits: 1, omittingEmptySubsequences: false).first.map(String.init) ?? payload
        let arg = payload.contains(":") ? String(payload.split(separator: ":", maxSplits: 1, omittingEmptySubsequences: false).last ?? "") : ""

        switch sub {
        case "openFile", "import":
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
    }

    private func persistAndSyncReaderState() {
        let state = controller.currentState()
        persistCurrentBookPosition(from: state)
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
        let bookmarks = Set(state.ints(path: "r.bookmarks").map { Int($0.int32Value) })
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
        case .importPDF:
            Task { @MainActor in
                var imported = 0
                for url in urls {
                    if (try? await store.importPDF(from: url)) != nil {
                        imported += 1
                    }
                }
                if imported == 0 {
                    showMessage("PDF içe aktarılamadı.")
                }
                refreshCatalog()
            }

        case .restoreBackup:
            guard let url = urls.first else { return }
            let scoped = url.startAccessingSecurityScopedResource()
            defer { if scoped { url.stopAccessingSecurityScopedResource() } }
            do {
                let raw = try String(contentsOf: url, encoding: .utf8)
                let result = try store.restoreBackupJSON(raw)
                showMessage("\(result.matched) kitap geri yüklendi")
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
