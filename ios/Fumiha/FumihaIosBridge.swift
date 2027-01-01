import AVFoundation
import Foundation
@preconcurrency import FumihaKit
import PDFKit
import PhotosUI
import UIKit
import UniformTypeIdentifiers

/// How long the offer to put books back on a shelf stands: as long as the way back to a book taken out.
private let REMOVED_BOOKS_NOTICE_MS: Int64 = 10_000

/// The sentence before the one being read, found by where each sentence stands rather than by its
/// words: the same sentence can appear twice in a book, and a chapter change starts afresh.
struct SpokenSentenceHistory {
    private struct Key: Hashable {
        let page: Int
        let location: Int
        let length: Int
    }
    private var current: Key?
    private var currentText = ""
    private var before: [Key: String] = [:]

    mutating func previous(for text: String, page: Int, range: NSRange) -> String? {
        let key = Key(page: page, location: range.location, length: range.length)
        // A chapter or page change starts a new run: the last sentence of the old place is not
        // the one before the first sentence here, even when the same words appear in both.
        if current?.page != key.page {
            before.removeAll()
            current = nil
            currentText = ""
        }
        let previous: String?
        if let stored = before[key] {
            // The same sentence again, or one the reader went back to: its own predecessor.
            previous = stored.isEmpty ? nil : stored
        } else if current != nil {
            previous = currentText
            before[key] = currentText
        } else {
            previous = nil
            before[key] = ""
        }
        current = key
        currentText = text
        return previous
    }

    mutating func reset() {
        current = nil
        currentText = ""
        before.removeAll()
    }
}

@MainActor
final class FumihaIosBridge: NSObject, ObservableObject, UIDocumentPickerDelegate, PHPickerViewControllerDelegate {
    private enum PickerMode {
        case importPDF
        case importFolder
        case importDictionary
        case restoreBackup
        case exportBackup(URL)
        case importFonts
        case exportFile(URL)
        case importCustomTemplate
        case relinkFile
    }

    // Shared with notebook windows: one BookStore is one database connection, not two.
    let store: BookStore
    private let defaults: UserDefaults
    let customTemplateStore: IosCustomPaperTemplateStore
    private(set) lazy var controller = FumihaIosController(platform: Platform(self))
    // Keeps the hosting controller alive for as long as the bridge, so its layout callbacks keep
    // reporting the window's reserved regions.
    private var windowHost: FumihaWindowHostController?

    /// The reader this one stands beside as a second book; nil for the reader the window opens with.
    private weak var besideOf: FumihaIosBridge?
    /// A second book open beside this one. It is read by a bridge of its own, so the book keeps its
    /// place, its marks, its look and its handwriting exactly as it does when read alone.
    private var besideBridge: FumihaIosBridge?

    // Keep the weak link on the ARC side so the catalog closes even if Kotlin GC runs later.
    private final class Platform: NSObject, FumihaIosPlatform {
        weak var bridge: FumihaIosBridge?

        init(_ bridge: FumihaIosBridge) { self.bridge = bridge }

        func handleAction(action: String, state: UiState) -> Bool {
            MainActor.assumeIsolated { [weak bridge] in
                guard let bridge else { return false }
                // Continuous PDF scrolling only changes the native content offset. Avoid
                // scheduling a preferences write and a reading-session update for every frame.
                if action.hasPrefix("reader:pan:") {
                    return bridge.handleReaderCommand(payload: String(action.dropFirst("reader:".count)), state: state)
                }
                // Of two notebooks side by side, what the second asked for is done to that one.
                let handled = bridge.handleActionOnMain(action: action, state: bridge.controller.stateForHost())
                (bridge.besideOf ?? bridge).countTouchedBookOnly()
                DispatchQueue.main.async { [weak bridge] in
                    bridge?.persistPreferences()
                }
                return handled
            }
        }

        func loadCoverBytes(bookId: Int32) -> KotlinByteArray? {
            bridge?.loadCoverBytes(bookId: bookId)
        }

        func loadProfilePhotoBytes(name: String) -> KotlinByteArray? {
            bridge?.loadProfilePhotoBytes(name: name)
        }

        func loadPageThumbnailBytes(bookId: Int32, page: Int32) -> KotlinByteArray? {
            bridge?.loadPageThumbnailBytes(bookId: bookId, page: page)
        }

        private struct SendableBox<Value>: @unchecked Sendable {
            let value: Value
        }

        func currentPdfTextLayout(bookId: Int32, page: Int32) -> IosPdfTextLayoutSnapshot? {
            MainActor.assumeIsolated { [weak bridge] in
                SendableBox(value: bridge?.currentPdfTextLayoutOnMain(bookId: bookId, page: page))
            }.value
        }

        func loadPdfFigureBytes(page: Int32, left: Float, top: Float, right: Float, bottom: Float) -> KotlinByteArray? {
            bridge?.loadPdfFigureBytes(page: page, left: left, top: top, right: right, bottom: bottom)
        }

        func createReaderPageView(bookId: Int32, page: Int32) -> UIView {
            MainActor.assumeIsolated { [weak bridge] in bridge?.createReaderPageViewOnMain() ?? UIView() }
        }

        func updateReaderPageView(view: UIView, state: UiState) {
            MainActor.assumeIsolated { [weak bridge] in
                guard let bridge else { return }
                bridge.updateReaderPageViewOnMain(view: view, state: bridge.controller.currentState())
            }
        }

        func whenPageStands(view: UIView, done: @escaping () -> Void) {
            // Asked for and answered on the main thread.
            nonisolated(unsafe) let done = done
            MainActor.assumeIsolated { PageStanding.wait(for: view, done: done) }
        }

        func readerPageDrawn(view: UIView, done: @escaping () -> Void) {
            // Asked and answered on the main thread alone.
            nonisolated(unsafe) let told = done
            MainActor.assumeIsolated {
                guard let host = view as? ReaderPageHostView else { return told() }
                host.whenPageDrawn { told() }
            }
        }

        func pdfPreview(view: UIView, page: Int32, done: @escaping (UIImage?) -> Void) {
            nonisolated(unsafe) let completion = done
            MainActor.assumeIsolated { [weak bridge] in
                guard let bridge, let host = view as? ReaderPageHostView else { return completion(nil) }
                let options = PdfRenderOptions(state: bridge.controller.currentState(), page: page)
                host.previewPDF(page: page, options: options) { completion($0) }
            }
        }

        func createComparisonPageView() -> UIView {
            MainActor.assumeIsolated { [weak bridge] in bridge?.createComparisonPageViewOnMain() ?? UIView() }
        }

        func updateComparisonPageView(view: UIView, bookId: Int32, page: Int32, background: String) {
            MainActor.assumeIsolated { [weak bridge] in
                bridge?.updateComparisonPageViewOnMain(view: view, bookId: bookId, page: page, background: background)
            }
        }

        func keepSampleBook(path: String, sample: SampleBook) {
            // Handed over on the main thread, and not kept by the side that hands it.
            nonisolated(unsafe) let sample = sample
            MainActor.assumeIsolated { [weak bridge] in bridge?.keepSampleBook(path: path, sample: sample) }
        }

        func sampleShelf(bookId: Int32) -> SampleShelf? {
            MainActor.assumeIsolated { [weak bridge] in SendableBox(value: bridge?.sampleShelf(bookId: bookId)) }.value
        }

        func createTourPageView() -> UIView {
            MainActor.assumeIsolated { FlowWebReaderView.tourPage() }
        }

        func updateTourPageView(
            view: UIView, state: UiState, key: String, html: String,
            selected: String, marked: String, markStyle: String, spoken: String
        ) {
            MainActor.assumeIsolated {
                (view as? FlowWebReaderView)?.showTourPage(
                    state: state, key: key, html: html,
                    selected: selected, marked: marked, markStyle: markStyle, spoken: spoken
                )
            }
        }
    }

    private var idByBookKey: [String: Int32] = [:]
    private(set) var bookById: [Int32: Book] = [:]
    private var nextUiId: Int32 = 1

    private weak var activeHostView: ReaderPageHostView?
    /// How long the way back was still offered before the last page was turned, for a turn that is taken back.
    private var offerBeforeTurn: Int32 = 0
    /// What the foot line said of a place come back to, and which screen that was, before the last turn.
    private var saidBeforeTurn: (said: Bool, at: ReadingPosition?) = (false, nil)
    private weak var activePdfView: PDFView?
    private var activeBookUiId: Int32 = 0
    /// The book being read from its file, and whether it is still wanted once that is done.
    private var openings = OpeningTurns()
    private var activeOpenedDocument: OpenedBookDocument?
    private var activePdfDocument: PDFDocument? {
        if case let .pdf(doc) = activeOpenedDocument { return doc }
        return nil
    }
    private var currentRegionIndex: Int = 0
    private var isSyncingPage = false
    private var readingPosition: ReadingPosition?
    private var applyingLayoutChange = false
    private var layoutWarningVisible = false

    private weak var comparisonPdfView: PDFView?
    private var comparisonBookUiId: Int32 = 0
    private var comparisonPdfDocument: PDFDocument?

    private var pdfTextSource: PDFTextSource?
    private var anyTextSource: (any BookTextReading)?
    private var textTask: Task<Void, Never>?
    private var searchTask: Task<Void, Never>?
    /// Takes back the offer to put books on a shelf once it has stood long enough.
    private var shelfUndoTask: Task<Void, Never>?
    let translator = IosTranslator()
    private var translateTask: Task<Void, Never>?
    /// The words whose translation waits for a language pack, to be opened once it is here.
    private var textAwaitingPack = ""
    private var calibreTask: Task<Void, Never>?
    private var calibreRootURL: URL?
    private var calibreHistory: [CalibreUiFeed] = []
    private var dictionaryPendingRemoval: DictionarySource?
    private var stopScan = false
    private let speaker: BookSpeaker
    private var spokenNames: [String: String] = [:]
    private var nameFromVoices = false
    private let dictionaryStore: DictionaryStore
    private var meaningTask: Task<Void, Never>?
    private var dictionaryImport: Task<Void, Never>?
    private var drawnWait: Task<Void, Never>?
    private var annotations: [CatalogAnnotationRecord] = []
    private var removedBookId: String?
    private var removedMarks: [CatalogAnnotationRecord] = []
    private var removedBookmarks: [Int] = []
    private var removedBookmarkPlaces: [Int: String] = [:]
    private var pageMarks: [PDFAnnotation] = []
    private var markedPages: [Int] = []
    private var selectionTask: Task<Void, Never>?
    private var pdfSelection: PDFTextTarget?
    private var speechTarget: PDFTextTarget?
    /// The mark just made in a flowing book, until its page has it to draw over its words.
    private var madeMark: String?
    nonisolated(unsafe) private var pageObserver: NSObjectProtocol?
    nonisolated(unsafe) private var selectionObserver: NSObjectProtocol?
    nonisolated(unsafe) private var backgroundObserver: NSObjectProtocol?
    nonisolated(unsafe) private var foregroundObserver: NSObjectProtocol?
    nonisolated(unsafe) private var keyboardObservers: [NSObjectProtocol] = []
    private let icloud: ICloudSync
    private let drive: DriveSync
    private var nearbySender: NearbyShare.Sender?
    private var spokenHistory = SpokenSentenceHistory()
    private var sleepChapter: Int?
    private var syncing = false
    private var pickerMode: PickerMode?

    private var sessionBookId: String?
    private var sessionStartedAt: Date?
    private var visitedPagesByBook: [String: Set<Int>] = [:]
    private var bookMapReturnPage: Int?
    private var bookMapEntries: [SharedBookMapEntry] = []
    /// Where the rows of [bookMapEntries] that stand for a place inside a chapter lead.
    private var bookMapTargets: [Int: FlowWebReaderView.Target] = [:]
    private struct PdfLayoutCacheKey: Hashable {
        let bookId: Int32
        let page: Int32
    }
    private var pdfTextLayoutCache: [PdfLayoutCacheKey: IosPdfTextLayoutSnapshot] = [:]
    private var pdfTextLayoutPrefetchTask: Task<Void, Never>?
    private var inkMarkTextsTask: Task<Void, Never>?
    private var widgetSyncTask: Task<Void, Never>?
    private var pendingDeepLinkURL: URL?
    private let watchRemoteEnabled: Bool
    private struct PendingRelink {
        let noteId: String
        let oldBookKey: String
        let oldBookTitle: String
        let page: Int
        let entryId: String
        let scrapPage: Int?
        var location = ""
    }
    private var pendingRelink: PendingRelink?
    /// The books removed last, while they can still be put back, and what deletes them when that time is over.
    private var removedBookIds: [String] = []
    private var removedBooksTimer: Task<Void, Never>?
    var removedBooksStay: Duration = .milliseconds(RemovedBooksKt.REMOVED_BOOKS_MS)
    /// When the notebook deleted last had been changed and when it was deleted, and what ends the offer to put it back.
    private var removedNotebookTimes: (changed: Int64, deleted: Int64) = (0, 0)
    private var removedNotebookTimer: Task<Void, Never>?
    private var catalogNoteTargets: [String: (bookUiId: Int32, page: Int, location: String)] = [:]

    private static let prefsStorageKey = "fumiha.ui.prefs.v1"
    private static let calibreAddressKey = "fumiha.calibre.address.v1"
    private static let recentTemplatesKey = "fumiha.notes.recentTemplates.v1"
    private static let spokenNamesKey = "fumiha.speech.spokenNames.v1"
    private static let dailyPagesKey = "fumiha.stats.dailyPages.v1"
    private static let dailyGoalMinutesKey = "fumiha.stats.dailyGoalMinutes.v1"

    init(
        store: BookStore = BookStore(), defaults: UserDefaults = .standard, enableWatchRemote: Bool = false,
        besideOf: FumihaIosBridge? = nil, icloud: ICloudSync = ICloudSync(), drive: DriveSync = DriveSync()
    ) {
        self.store = store
        self.icloud = icloud
        self.drive = drive
        self.defaults = defaults
        self.besideOf = besideOf
        self.watchRemoteEnabled = enableWatchRemote
        self.customTemplateStore = IosCustomPaperTemplateStore(
            rootDir: store.root.appendingPathComponent("custom_templates", isDirectory: true)
        )
        self.speaker = BookSpeaker(defaults: defaults)
        self.dictionaryStore = DictionaryStore(root: store.root)
        super.init()
        // The window, the library, sync and the watch are the first reader's to look after.
        let first = besideOf == nil
        if first {
            NotebookWindowCoordinator.shared.registerMain(self)
            // A notebook gets its own window only where the system makes one; a phone never offers it.
            controller.canOpenNotebookWindow = UIDevice.current.userInterfaceIdiom == .pad
                && UIApplication.shared.supportsMultipleScenes
        }
        loadSpokenNames()
        restorePreferences()
        syncSpokenNameEntries()
        controller.attachNotebookBackend(backend: NotebookBackend(self, customTemplateStore: customTemplateStore))
        controller.applyDictionarySources(sources: dictionaryStore.sources())
        if let savedCalibre = defaults.string(forKey: Self.calibreAddressKey), !savedCalibre.isEmpty {
            controller.updateCalibreState(next: CalibreDialogState(
                visible: false, address: savedCalibre, username: "", password: "",
                feed: nil, busy: false, canGoBack: false, status: CalibreStatus.none, detailMessage: ""
            ))
        }
        speaker.changed = { [weak self] in self?.syncSpeech() }
        speaker.failed = { [weak self] in self?.showMessage($0) }
        speaker.readToEnd = { [weak self] in self?.finishBook(.voiceended) }
        speaker.focus = { [weak self] page, words, range in self?.showSentence(page, words: words, range: range) }
        FumihaIosRootKt.finishSweepsWith { [weak self] in self?.activeHostView?.finishSweeps() }
        // Unlocking the device, or coming back to the app, takes the reader up again.
        foregroundObserver = NotificationCenter.default.addObserver(
            forName: UIApplication.didBecomeActiveNotification, object: nil, queue: .main
        ) { [weak self] _ in
            Task { @MainActor in
                self?.sleepTimer.activity()
                self?.forgetStoredDrafts()
                self?.backInApp()
            }
        }
        backgroundObserver = NotificationCenter.default.addObserver(
            forName: UIApplication.willResignActiveNotification,
            object: nil,
            queue: .main
        ) { [weak self] _ in
            Task { @MainActor in
                self?.finishReadingSession()
                self?.leftAppAt = Date()
                if let bridge = self {
                    // The app may not come back to a note that was being written.
                    _ = bridge.controller.keepOpenNote(tell: false)
                    bridge.storeDrafts()
                    bridge.persistCurrentBookPosition(from: bridge.controller.currentState())
                    // What was read and marked here reaches the other devices when the app is left.
                    if bridge.besideOf == nil { bridge.syncNow(quiet: true) }
                }
            }
        }
        let center = NotificationCenter.default
        keyboardObservers = [
            center.addObserver(forName: UIResponder.keyboardWillShowNotification, object: nil, queue: .main) { [weak self] _ in
                MainActor.assumeIsolated {
                    guard let self, self.pageBeforeKeyboard == nil else { return }
                    self.pageBeforeKeyboard = self.activeHostView?.flowWebView.bounds.size
                }
            },
            center.addObserver(forName: UIResponder.keyboardDidHideNotification, object: nil, queue: .main) { [weak self] _ in
                MainActor.assumeIsolated { self?.pageBeforeKeyboard = nil }
            },
        ]
        if let besideOf {
            // The library is one: the second reader knows the books by the same numbers.
            idByBookKey = besideOf.idByBookKey
            bookById = besideOf.bookById
            nextUiId = besideOf.nextUiId
            return
        }
        // Books whose removal could still be taken back when the app was last closed go now.
        store.finishRemovals()
        offerSyncWithLibrary()
        startSync()
        if enableWatchRemote {
            WatchRemoteBridge.shared.activate { [weak self] command in
                self?.handleWatchRemoteCommand(command) ?? .empty
            }
        }
        if controller.currentState().b(path: "opt.autoScan", default: true) { scanFolders() } else { refreshCatalog() }
    }

    deinit {
        if let pageObserver {
            NotificationCenter.default.removeObserver(pageObserver)
        }
        if let selectionObserver {
            NotificationCenter.default.removeObserver(selectionObserver)
        }
        if let backgroundObserver {
            NotificationCenter.default.removeObserver(backgroundObserver)
        }
        if let foregroundObserver {
            NotificationCenter.default.removeObserver(foregroundObserver)
        }
        keyboardObservers.forEach(NotificationCenter.default.removeObserver)
    }

    func makeViewController() -> UIViewController {
        // One Compose view for the main window, reused when the scene comes back. A second
        // ComposeUIViewController over the same controller would block in its first layout, and
        // one UIView can never be in two windows anyway.
        if let windowHost { return windowHost }
        let host = FumihaWindowHostController(content: controller.makeViewController(), controller: controller)
        windowHost = host
        return host
    }

    static func libraryPositionLabel(for book: Book, isFixed: Bool) -> String {
        if book.pages > 0, book.progress != nil, isFixed {
            let page = max(1, min(book.pages, book.page))
            return "\(page) / \(book.pages)"
        }
        if let progress = book.progress, progress > 0 {
            let formatter = NumberFormatter()
            formatter.numberStyle = .percent
            formatter.maximumFractionDigits = 0
            // The language the app is shown in, not the region: English on a Turkish region read "%7".
            formatter.locale = Locale(identifier: Bundle.main.preferredLocalizations.first ?? "en")
            return formatter.string(from: NSNumber(value: Double(progress) / 100.0)) ?? "\(progress)%"
        }
        return ""
    }

    func handleIncomingURL(_ url: URL) {
        if url.scheme?.lowercased() == "fumiha" {
            routeDeepLink(url)
            return
        }
        Task { @MainActor [weak self] in
            guard let self else { return }
            let scoped = url.startAccessingSecurityScopedResource()
            defer { if scoped { url.stopAccessingSecurityScopedResource() } }
            do {
                let imported = try await self.store.importBook(from: url)
                self.refreshCatalog()
                for _ in 0..<100 where self.idByBookKey[imported.id] == nil {
                    try? await Task.sleep(for: .milliseconds(20))
                }
                if let uiId = self.idByBookKey[imported.id] {
                    self.openBook(uiId: uiId)
                }
            } catch {
                self.showMessage(error.localizedDescription)
            }
        }
    }

    @discardableResult
    func routeDeepLink(_ url: URL) -> Bool {
        guard url.scheme?.lowercased() == "fumiha" else { return false }
        let host = url.host?.lowercased() ?? ""
        let components = URLComponents(url: url, resolvingAgainstBaseURL: false)
        let query: [String: String] = Dictionary(
            (components?.queryItems ?? []).compactMap { item in
                item.value.map { (item.name, $0) }
            },
            uniquingKeysWith: { first, _ in first }
        )

        func leaveReaderIfNeeded() {
            let screen = controller.currentState().s(path: "screen", default: "library")
            if screen == "reader" || screen == "zones" || screen == "qbset" {
                controller.dispatch(action: "libDirect")
            }
        }

        switch host {
        case "receive":
            pendingDeepLinkURL = nil
            guard let link = NearbyShare.Link(url: url) else { return false }
            // Any page or app can open such a link, so nothing is fetched yet: one that points away
            // from this network is turned down, and for the rest the reader asks first.
            // An iPhone on no Wi-Fi has no address to give and offers the book over Multipeer alone.
            guard NearbyAddressKt.isNearbyAddress(host: link.host) || (link.host == "none" && link.multipeer) else {
                showMessage(String(localized: "This link does not point to a device on your network, so no book was taken."))
                return true
            }
            nearbyOffer = link
            controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(
                state: controller.currentState(), updates: ["receive.host": link.host, "receive.device": link.device]
            ))
            return true

        case "library":
            pendingDeepLinkURL = nil
            controller.dispatch(action: "libDirect")
            return true

        case "open":
            let bookId = query["bookId"] ?? ""
            guard !bookId.isEmpty else { return false }
            let page = query["page"].flatMap(Int.init).flatMap { $0 > 0 ? $0 : nil }
            if let uiId = idByBookKey[bookId] {
                pendingDeepLinkURL = nil
                openBook(uiId: uiId, initialPage: page)
            } else {
                pendingDeepLinkURL = url
            }
            return true

        case "notes":
            pendingDeepLinkURL = nil
            leaveReaderIfNeeded()
            if url.path == "/new" {
                let template = controller.currentState().s(path: "notes.template", default: "dot")
                let createdId = createNotebookFromShared(
                    title: "",
                    paperTemplate: template,
                    cloth: "",
                    firstPages: [],
                    landscape: false
                )
                if !createdId.isEmpty {
                    controller.dispatch(action: "noteOpen:\(createdId)")
                } else {
                    controller.dispatch(action: "notesIndex")
                }
            } else if let targetId = query["id"], !targetId.isEmpty {
                controller.dispatch(action: "noteOpen:\(targetId)")
            } else {
                controller.dispatch(action: "notesIndex")
            }
            return true

        default:
            return false
        }
    }

    // MARK: - Catalog Sync

    func refreshCatalog() {
        Task { @MainActor in
            do {
                let loadedBooks = try await store.books()
                let loadedShelves = try store.shelves()
                applyCatalog(books: loadedBooks, shelves: loadedShelves)
            } catch {
                // A library that cannot be read is not still being read.
                if controller.currentState().catalog?.loading == true { applyCatalog(books: [], shelves: []) }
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
        // An EPUB keeps its place by the file it is in; which chapter that is only the open book can say.
        if let open = newMap[activeBookUiId], let place = activeFlow?.place(of: BookLocator(open.location)) {
            newMap[activeBookUiId]?.page = place.page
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
            let progress = Int32(book.progress ?? 0)
            let mb = Double(book.size) / (1024.0 * 1024.0)
            let openedMs = Int64((book.lastOpened.timeIntervalSince1970 * 1000.0).rounded())
            let fmt = book.format.uppercased()
            let isFixed = fmt == "PDF" || fmt == "CBZ" || fmt == "CBR" || fmt == "DJVU"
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
                fixed: isFixed,
                filename: book.filename,
                favorite: book.favorite,
                folderIds: Set<String>(),
                openedAt: openedMs,
                addedAt: book.added,
                positionLabel: Self.libraryPositionLabel(for: book, isFixed: isFixed),
                elsewhere: false
            )
        }

        let away = (try? store.database().elsewhereBooks()) ?? []
        let hereFiles = Set(books.map { BackupBookKey(book: $0.toSharedBook()).file })
        let demoElsewhere = away.filter { $0.shown && !hereFiles.contains($0.key.file) }.map(elsewhereView)
        let finishedElsewhere = Set(away.filter { $0.progress?.intValue == 100 }.map(\.key.file)).subtracting(hereFiles).count

        let demoBooks = books.map(toDemoBook)
        // A book has a progress once it was opened, however little of it was read.
        let reading = openedOrder.filter { book in book.progress.map { $0 < Int(BookFinishKt.BOOK_FINISHED) } ?? false }
        let demoRecent = reading.prefix(12).map(toDemoBook)

        let demoShelves = shelves.map { shelf -> DemoShelf in
            let ids = books.filter { $0.shelfIds.contains(shelf.id) }.compactMap { book -> KotlinInt? in
                guard let uiId = uiIdForBookId[book.id] else { return nil }
                return KotlinInt(value: uiId)
            }
            return DemoShelf(n: shelf.name, ids: ids, catalogId: KotlinLong(value: shelf.id))
        }

        let appVersion = Bundle.main.infoDictionary?["CFBundleShortVersionString"] as? String ?? "1.0"
        var next = FumihaIosRootKt.applyCatalogSnapshot(
            state: controller.currentState(),
            books: demoBooks,
            shelves: demoShelves,
            recent: Array(demoRecent),
            loading: false,
            appVersion: appVersion,
            sources: store.folders.map { folder in
                CatalogSource(uri: folder.id, name: folder.name,
                              bookCount: Int32(Set(folder.books.values).filter { idByBookKey[$0] != nil }.count))
            },
            elsewhere: demoElsewhere,
            finishedElsewhere: Int32(finishedElsewhere)
        )
        if let stats = try? store.database().readingStatsSnapshot() {
            next = applyStats(stats, to: next)
        }
        // How long the book on the continue-reading row still takes.
        let left = reading.first.flatMap { book in pace(of: book).map { (book, $0) } }
        next = FumihaIosRootKt.updateFieldsInState(state: next, updates: [
            "lib.leftBook": left.flatMap { uiIdForBookId[$0.0.id] }.map { $0 as Any } ?? NSNull(),
            "lib.leftMin": left.map { ReadingPaceKt.minutesLeftAt(wholeMillis: $0.1.millis, progress: Int32($0.0.progress ?? 0)) as Any } ?? NSNull(),
            "lib.leftGuess": left?.1.guess ?? false,
        ])
        controller.replaceState(next: next)
        takeKeptBookmarks()
        besideBridge?.takeKeptBookmarks()
        takeKeptInk()
        besideBridge?.takeKeptInk()
        restoreTabs()
        refreshStudyNotebooks()
        controller.bumpCovers()
        if let pendingURL = pendingDeepLinkURL {
            pendingDeepLinkURL = nil
            _ = routeDeepLink(pendingURL)
        } else {
            scheduleWidgetSnapshotSync(immediate: true)
        }
    }

    /// A book of another device as the library shows it. It is not among `bookById`, so nothing here can open it.
    private func elsewhereView(_ book: ElsewhereBook) -> DemoBook {
        let id = CatalogDatabase.elsewhereID + book.id
        let uiId: Int32
        if let known = idByBookKey[id] {
            uiId = known
        } else {
            uiId = nextUiId
            nextUiId += 1
            idByBookKey[id] = uiId
        }
        let opened = book.opened?.int64Value ?? 0
        let days = (Date().timeIntervalSince1970 - Double(opened) / 1000.0) / 86_400
        return DemoBook(
            id: uiId, t: LibraryModelsKt.resolveBookTitle(title: book.key.title, filename: book.key.filename), a: book.key.author,
            f: book.key.format.label, p: book.progress?.int32Value ?? 0, series: "", sn: 0, tags: [],
            mb: Double(book.key.size) / (1024.0 * 1024.0), dir: "", last: opened > 0 ? Int32(max(0, min(998, days))) : 999, added: 0,
            pages: 0, fixed: book.key.format.isFixedLayout, filename: book.key.filename, favorite: false, folderIds: [],
            openedAt: opened, addedAt: 0, positionLabel: "", elsewhere: true
        )
    }

    private static let tabsKey = "fumiha.reader.tabs.v1"
    private var tabsRestored = false

    /// Brings back the tabs of the last run once the shelf is known, and drops those whose book is gone.
    private func restoreTabs() {
        // An empty shelf is usually one that has not been read yet; it says nothing about the tabs.
        guard besideOf == nil, !bookById.isEmpty else { return }
        let saved = tabsRestored ? [:] : defaults.dictionary(forKey: Self.tabsKey) ?? [:]
        tabsRestored = true
        func ids(_ key: String) -> [KotlinInt] {
            (saved[key] as? [String] ?? []).compactMap { idByBookKey[$0].map { KotlinInt(value: $0) } }
        }
        let state = controller.currentState()
        let tabs = UiStateKt.restoreReaderTabs(
            saved: ids("tabs"), savedUsed: ids("used"),
            current: state.ints(path: "r.tabs"), currentUsed: state.ints(path: "r.tabsUsed"),
            known: Set(bookById.keys.map { KotlinInt(value: $0) })
        )
        controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(state: state, updates: [
            "r.tabs": tabs.first ?? [], "r.tabsUsed": tabs.second ?? [],
        ]))
        keepTabs()
        // How long each of the open books still takes, for the lists they stand in.
        let left = controller.currentState().ints(path: "r.tabs").compactMap { tab -> BookLeft? in
            guard let book = bookById[tab.int32Value], let pace = pace(of: book) else { return nil }
            let minutes = ReadingPaceKt.minutesLeftAt(wholeMillis: pace.millis, progress: Int32(book.progress ?? 0))
            return BookLeft(book: tab.int32Value, minutes: minutes, guess: pace.guess)
        }
        controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(state: controller.currentState(), updates: ["lib.openLeft": left]))
    }

    /// Tabs are kept by the books' lasting ids; the numbers the screen uses change between runs.
    private func keepTabs() {
        guard besideOf == nil, tabsRestored else { return }
        let state = controller.currentState()
        func keys(_ path: String) -> [String] { state.ints(path: path).compactMap { bookById[$0.int32Value]?.id } }
        let now = ["tabs": keys("r.tabs"), "used": keys("r.tabsUsed")]
        if defaults.dictionary(forKey: Self.tabsKey) as? [String: [String]] != now { defaults.set(now, forKey: Self.tabsKey) }
    }

    /// Brings in what was put in the watched folders since they were last looked through.
    private func scanFolders() {
        refreshCatalog()
        guard !store.folders.isEmpty, folderScan == nil else { return }
        folderScan = Task { @MainActor [weak self, store] in
            let scan = await Task.detached(priority: .utility) { await store.lookThroughFolders() }.value
            guard let self else { return }
            self.folderScan = nil
            if scan.added > 0 { self.refreshCatalog() }
            if let lost = scan.lost.first {
                self.showMessage(String(localized: "The folder “\(lost)” could not be opened. Choose it again with Add."))
            } else {
                self.tellUnread(scan.unread)
            }
        }
    }

    private var folderScan: Task<Void, Never>?

    /// Names the first of the files in a folder that look like books and could not be read as one.
    private func tellUnread(_ files: [String]) {
        guard let first = files.first else { return }
        let name = (first as NSString).lastPathComponent
        showMessage(files.count == 1 ? String(localized: "“\(name)” could not be read as a book.")
            : String(localized: "“\(name)” and \(Int64(files.count - 1)) more files could not be read as books."))
    }

    private static let scanAskedKey = "fumiha.folderScanAsked"

    /// Whether books put in a folder later are to come by themselves is asked once, with the first folder
    /// added: the setting for it is off, and nothing told of it.
    private func offerFolderScan() {
        guard !defaults.bool(forKey: Self.scanAskedKey),
              !controller.currentState().b(path: "opt.autoScan", default: false) else { return }
        defaults.set(true, forKey: Self.scanAskedKey)
        controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(
            state: controller.currentState(), updates: ["folders.askScan": true]))
    }

    /// Lists the notebooks' quotes from the open book among its notes. The page of a book laid out
    /// for the screen is the chapter the quote lies in.
    private func refreshBookQuotes() {
        guard activeOpenedDocument != nil, let book = bookById[activeBookUiId], let db = try? store.database() else { return }
        let titles = Dictionary(((try? db.studyNotebooks(binned: false)) ?? []).map { ($0.id, $0.title) }) { first, _ in first }
        var quotes: [[String: Any]] = []
        for row in (try? db.allStudyPages()) ?? [] where row.payload.contains(book.id) {
            guard let title = titles[row.notebookId] else { continue }
            for item in ScrapbookKt.decodeScrapPage(raw: row.payload).items where item.isQuote && item.bookKey == book.id {
                let chapter = activeFlow?.place(of: BookLocator(item.location)).map { Int32($0.page) }
                quotes.append(["noteId": row.notebookId, "noteTitle": title, "scrapPage": Int32(row.page), "itemId": item.id,
                               "text": item.text, "page": max(1, chapter ?? item.page)])
            }
        }
        controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(
            state: controller.currentState(), updates: ["r.bookScrapQuotes": quotes]
        ))
    }

    /// Notebooks that have been in the bin their full time leave for good, with their pages.
    private func emptyNotebookBin(in db: CatalogDatabase) {
        let now = Int64((Date().timeIntervalSince1970 * 1000).rounded())
        for old in ((try? db.studyNotebooks(binned: true)) ?? []) where NotebookBin.isOver(deletedAt: old.deletedAt, now: now) {
            NotebookWindowCoordinator.shared.notebookDeleted(old.id)
            controller.forgetScrapbook(notebookId: old.id)
            try? db.permanentlyDeleteStudyNotebook(id: old.id)
        }
    }

    func refreshStudyNotebooks(preferredActiveId: String? = nil) {
        if let db = try? store.database() { emptyNotebookBin(in: db) }
        guard let db = try? store.database(),
              let activeRows = try? db.studyNotebooks(binned: false),
              let binnedRows = try? db.studyNotebooks(binned: true),
              let entryRows = try? db.allStudyEntries() else { return }

        var counts: [String: Int32] = [:]
        for entry in entryRows {
            counts[entry.notebookId, default: 0] += 1
        }
        let pageCounts = (try? db.studyPageCounts()) ?? [:]

        // A notebook made on its own that a book has since used is that book's too: the book
        // remembers it, and the notebook names the book as the one it belongs to.
        var rememberedBook: [String: Int32] = [:]
        for uiId in bookById.keys.sorted() {
            guard let book = bookById[uiId], let notebook = defaults.string(forKey: bookNotebookKey(book)),
                  rememberedBook[notebook] == nil else { continue }
            rememberedBook[notebook] = uiId
        }
        var byBook: [String: String] = [:]
        func makeSnapshot(_ row: CatalogStudyNotebook) -> IosStudyNotebookSnapshot {
            let ownBook: Int32 = row.bookId.flatMap { idByBookKey[$0] } ?? 0
            let bookUiId: Int32 = ownBook > 0 ? ownBook : (rememberedBook[row.id] ?? 0)
            let bookTitle = bookUiId > 0 ? (bookById[bookUiId]?.title ?? "") : ""
            if row.deletedAt == 0 && ownBook > 0 && byBook["\(ownBook)"] == nil {
                byBook["\(ownBook)"] = row.id
            }
            return IosStudyNotebookSnapshot(
                id: row.id,
                title: row.title,
                template: row.template,
                count: counts[row.id] ?? 0,
                book: bookUiId,
                bookTitle: bookTitle,
                updatedAt: row.updatedAt,
                cover: row.cover,
                deletedAt: row.deletedAt,
                pages: Int32(pageCounts[row.id] ?? 0)
            )
        }

        let entrySnapshots = entryRows.map { row -> IosStudyEntrySnapshot in
            let resolvedUiId: KotlinInt? = row.bookId.flatMap { idByBookKey[$0] }.map { KotlinInt(value: $0) }
            let citation: String
            if let pg = row.page, pg > 0 {
                citation = row.bookTitle.isEmpty ? "s. \(pg)" : "\(row.bookTitle) · s. \(pg)"
            } else {
                citation = row.bookTitle
            }
            return IosStudyEntrySnapshot(
                id: row.id,
                noteId: row.notebookId,
                kind: row.kind,
                body: row.body,
                quote: row.quote,
                bookId: resolvedUiId,
                bookKey: row.bookId,
                bookTitle: row.bookTitle,
                page: Int32(row.page ?? 0),
                citation: citation,
                location: row.location ?? "",
                inkPayload: row.inkPayload ?? ""
            )
        }

        let next = FumihaIosRootKt.applyStudyNotebooks(
            state: controller.currentState(),
            active: activeRows.map(makeSnapshot),
            binned: binnedRows.map(makeSnapshot),
            entries: entrySnapshots,
            byBook: byBook,
            // What the second of two notebooks side by side asked for leaves this window's own open.
            preferredActiveId: controller.notebookAfterRefresh(preferred: preferredActiveId)
        )
        controller.replaceState(next: next)
        controller.refreshNotebookPreviews()
        refreshBookQuotes()
        let resolvedActive = next.s(path: "notes.active", default: "")
        if !resolvedActive.isEmpty &&
            (!next.b(path: "notes.browse", default: true) || next.s(path: "r.split", default: "") == "text" || next.b(path: "r.scrap.full", default: false)) {
            openNotebookInMain(resolvedActive, reload: false)
        }
        scheduleWidgetSnapshotSync(immediate: false)
    }

    // MARK: - Notebook windows

    /// "Open in a New Window". The notebook is flushed here and let go before the window loads it;
    /// the reservation keeps this window from opening it again while the scene is being made. The
    /// main window then returns to its book at full width, or to the notebook list when the person
    /// opened the window from the library.
    private func openNotebookWindowFromMain() async {
        guard controller.canOpenNotebookWindow else { return }
        let id = controller.currentState().s(path: "notes.active", default: "")
        guard !id.isEmpty else { return }
        if let owner = NotebookWindowCoordinator.shared.owner(id) {
            owner.bringToFront()
            return
        }
        guard await releaseNotebookForWindow(id) else {
            reportSaveFailure()
            return
        }
        guard NotebookWindowCoordinator.shared.reserve(id) else { return }
        // Reserving marks it taken; the main window is not showing its place, so no line here.
        controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(
            state: controller.currentState(),
            updates: ["notes.elsewhere": false]
        ))
        requestNotebookScene(id)
    }

    /// The main window lets go of a notebook another window is about to take. Its last save must be
    /// in the store first; then its notebook page closes and the window shows the book at full
    /// width, or the notebook list when it came from the library. False when that save failed.
    func releaseNotebookForWindow(_ notebookId: String) async -> Bool {
        // A notebook that stands beside another here is stored and closed first: one writer for each.
        controller.closeNotebookBeside()
        let state = controller.currentState()
        let holds = controller.scrapbookNotebookId() == notebookId
        if holds {
            guard await flushScrapbookAndWait() else { return false }
            controller.closeScrapbook()
            // A stroke drawn while that save ran is written by the close; wait for it too, or the
            // window would load the page without it.
            guard await flushScrapbookAndWait() else {
                openNotebookInMain(notebookId, reload: false)
                return false
            }
        }
        var updates: [String: Any] = ["notes.elsewhere": false]
        if holds {
            updates["r.scrap.full"] = false
            if state.s(path: "screen", default: "") == "notes" {
                // Opened from the library: the notebook list is where this window belongs now.
                updates["notes.browse"] = true
            } else if state.s(path: "r.split", default: "") == "text" {
                // Opened from the book: the page takes the width the notebook was using.
                updates["r.split"] = NSNull()
            }
        }
        if holds || controller.currentState().s(path: "notes.active", default: "") == notebookId
            || state.s(path: "notes.active", default: "") == notebookId {
            controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(
                state: controller.currentState(), updates: updates
            ))
        }
        return true
    }

    /// The writes the coordinator held for a window that never came: this window does them itself.
    func applyNotebookWrites(_ notebookId: String, _ writes: [NotebookWrite]) {
        guard let db = try? store.database() else { return }
        let nowMs = Int64((Date().timeIntervalSince1970 * 1000).rounded())
        for write in writes {
            switch write {
            case let .quote(quote):
                openNotebookInMain(notebookId, reload: false)
                controller.stageScrapQuote(
                    id: quote.id,
                    text: quote.text,
                    bookKey: quote.bookKey,
                    bookTitle: quote.bookTitle,
                    page: quote.page,
                    location: quote.location,
                    pageLabel: quote.pageLabel
                )
            case let .addEntry(row, sketchInk):
                try? db.saveStudyEntry(row)
                if let sketchInk { saveSketchPage(notebookId: row.notebookId, sketchInk: sketchInk, nowMs: nowMs) }
            case let .updateEntry(row):
                try? db.saveStudyEntry(row)
            case let .deleteEntry(entryId, _):
                try? db.deleteStudyEntry(id: entryId)
            case let .reorderEntries(id, orderedIds):
                try? db.reorderStudyEntries(notebookId: id, orderedIds: orderedIds)
            case let .rename(title):
                try? db.renameStudyNotebook(id: notebookId, title: title, updatedAt: nowMs)
            case let .template(template):
                controller.reduceAction(action: "noteTemplate:\(template)")
                try? db.updateStudyNotebookTemplate(id: notebookId, template: template, updatedAt: nowMs)
            case let .cover(cover):
                try? db.updateStudyNotebookCover(id: notebookId, cover: cover, updatedAt: nowMs)
            case let .relinkPages(oldKey, newKey, newTitle, entryId):
                relinkScrapPages(notebookId: notebookId, oldKey: oldKey, newKey: newKey, newTitle: newTitle, entryId: entryId, nowMs: nowMs)
            }
        }
        refreshStudyNotebooks()
    }

    /// Rewrites this window's stored pages for a book that moved, after flushing what it holds.
    private func relinkScrapPages(notebookId: String, oldKey: String, newKey: String, newTitle: String, entryId: String?, nowMs: Int64) {
        guard let db = try? store.database() else { return }
        controller.flushScrapbook()
        let pages = (try? db.studyPages(notebookId: notebookId)) ?? []
        let updated: [(page: Int, payload: String)] = pages.compactMap { row in
            guard let nextPayload = FumihaIosRootKt.relinkScrapPagesPayload(
                payload: row.payload,
                oldKey: oldKey,
                newKey: newKey,
                newTitle: newTitle,
                entryId: entryId ?? ""
            ) else { return nil }
            return (page: row.page, payload: nextPayload)
        }
        if !updated.isEmpty {
            try? db.saveStudyPages(notebookId: notebookId, pages: updated, updatedAt: nowMs)
        }
        if controller.scrapbookNotebookId() == notebookId {
            controller.openScrapbook(notebookId: notebookId, reload: true)
        }
    }

    /// A sketch on a page of its own after every page already there; never on top of ink.
    private func saveSketchPage(notebookId: String, sketchInk: String, nowMs: Int64) {
        guard !notebookId.isEmpty, let db = try? store.database() else { return }
        let stored = (try? db.studyPages(notebookId: notebookId)) ?? []
        let afterStored = (stored.map(\.page).max() ?? -1) + 1
        let inMemory = controller.scrapbookNotebookId() == notebookId ? Int(controller.scrapbookPageCount()) : 0
        let index = max(afterStored, inMemory)
        let lastPayload = stored.first { $0.page == index - 1 }?.payload ?? ""
        let payload = NotebookCompatKt.sketchPagePayload(inkPayload: sketchInk, lastPagePayload: lastPayload)
        try? db.saveStudyPage(CatalogStudyPage(notebookId: notebookId, page: index, payload: payload, updatedAt: nowMs))
        if controller.scrapbookNotebookId() == notebookId {
            controller.openScrapbook(notebookId: notebookId, reload: true)
        }
    }

    /// Asks the system for one more scene; the first scene is the main one and is never asked for.
    private func requestNotebookScene(_ notebookId: String) {
        let activity = NSUserActivity(activityType: NotebookWindowBridge.activityType)
        activity.title = String(localized: "Notebook")
        activity.userInfo = ["notebookId": notebookId]
        activity.targetContentIdentifier = "notebook:\(notebookId)"
        activity.isEligibleForHandoff = false
        activity.isEligibleForSearch = false
        activity.isEligibleForPrediction = false
        let options = UIScene.ActivationRequestOptions()
        options.requestingScene = windowHost?.view.window?.windowScene
        UIApplication.shared.requestSceneSessionActivation(nil, userActivity: activity, options: options) { [weak self] _ in
            NotebookWindowCoordinator.shared.releaseReservation(notebookId)
            self?.notebookOwnershipChanged()
        }
    }

    #if DEBUG
    /// The screenshots and UI tests ask for a window exactly as the More menu does.
    func openNotebookWindowForUITest() {
        Task { @MainActor [weak self] in
            await self?.openNotebookWindowFromMain()
        }
    }

    /// Brings the main window forward for the screenshots, as tapping its window would.
    func activateMainSceneForUITest() {
        if let scene = SceneRoleRegistry.shared.mainScene() {
            UIApplication.shared.requestSceneSessionActivation(scene.session, userActivity: nil, options: nil, errorHandler: nil)
        }
    }

    /// A window the system's "+" makes: no notebook chosen yet, so it asks which one to open.
    func openEmptyNotebookWindowForUITest() {
        let activity = NSUserActivity(activityType: NotebookWindowBridge.activityType)
        activity.userInfo = [:]
        activity.isEligibleForHandoff = false
        activity.isEligibleForSearch = false
        activity.isEligibleForPrediction = false
        let options = UIScene.ActivationRequestOptions()
        options.requestingScene = windowHost?.view.window?.windowScene
        UIApplication.shared.requestSceneSessionActivation(nil, userActivity: activity, options: options, errorHandler: nil)
    }
    #endif

    private func flushScrapbookAndWait() async -> Bool {
        await withCheckedContinuation { continuation in
            controller.awaitNotebookWindowWrites { error in
                continuation.resume(returning: error == nil)
            }
        }
    }

    /// Says, over this window, that a notebook page could not be saved and so did not change hands.
    private func reportSaveFailure() {
        guard let presenter = topViewController() else { return }
        if presenter is UIAlertController { return }
        let alert = UIAlertController(
            title: String(localized: "Notebook"),
            message: String(localized: "The notebook page could not be saved."),
            preferredStyle: .alert
        )
        alert.addAction(UIAlertAction(title: String(localized: "OK"), style: .default))
        presenter.present(alert, animated: true)
    }

    /// Called by the coordinator whenever a notebook changes hands, so the main window shows the
    /// short "open in another window" line exactly when one owns the notebook it is showing.
    func notebookOwnershipChanged() {
        let state = controller.currentState()
        let active = state.s(path: "notes.active", default: "")
        let taken = !active.isEmpty && NotebookWindowCoordinator.shared.isTaken(active)
        if state.b(path: "notes.elsewhere", default: false) != taken {
            controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(
                state: state,
                updates: ["notes.elsewhere": taken]
            ))
        }
    }

    /// "Bring It Back Here" finished on the window's side: open the notebook here from the store.
    func adoptNotebookFromWindow(_ notebookId: String) {
        NotebookWindowCoordinator.shared.releaseReservation(notebookId)
        let state = controller.currentState()
        controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(state: state, updates: [
            "notes.active": notebookId,
            "notes.elsewhere": false,
        ]))
        controller.reduceAction(action: "noteOpen:\(notebookId)")
        refreshStudyNotebooks(preferredActiveId: notebookId)
        openNotebookInMain(notebookId, reload: true)
        if let scene = SceneRoleRegistry.shared.mainScene() {
            UIApplication.shared.requestSceneSessionActivation(scene.session, userActivity: nil, options: nil, errorHandler: nil)
        }
    }

    /// A notebook window closed: its page position is a preference, and preferences live here.
    func rememberNotebookPage(_ notebookId: String, page: Int) {
        guard !notebookId.isEmpty else { return }
        defaults.set(page, forKey: "notes.page.\(notebookId)")
    }

    /// A notebook window asked to delete a custom template; clearing files is the main window's work.
    func deleteCustomTemplateFromWindow(id: String) {
        customTemplateStore.delete(id: id)
        controller.refreshCustomTemplates()
    }

    /// A quote's book opens in the main window, which owns the reader and its position.
    func openScrapSourceFromNotebookWindow(bookKey: String, bookTitle: String, page: Int, location: String = "") {
        openScrapSourceInReader(bookKey: bookKey, bookTitle: bookTitle, page: page, location: location)
        if let scene = SceneRoleRegistry.shared.mainScene() {
            UIApplication.shared.requestSceneSessionActivation(scene.session, userActivity: nil, options: nil, errorHandler: nil)
        }
    }

    /// Opens a notebook here unless a notebook window owns it. Then this window shows a short line
    /// saying so instead of a second, editable copy of the same pages: two writers would lose ink.
    private func openNotebookInMain(_ notebookId: String, reload: Bool = false) {
        guard !notebookId.isEmpty else { return }
        let state = controller.currentState()
        if NotebookWindowCoordinator.shared.isTaken(notebookId) {
            if controller.scrapbookNotebookId() == notebookId { controller.closeScrapbook() }
            if !state.b(path: "notes.elsewhere", default: false)
                || state.s(path: "notes.active", default: "") != notebookId {
                controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(state: state, updates: [
                    "notes.active": notebookId,
                    "notes.elsewhere": true,
                ]))
            }
            return
        }
        if state.b(path: "notes.elsewhere", default: false) {
            controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(
                state: state, updates: ["notes.elsewhere": false]
            ))
        }
        controller.openScrapbook(notebookId: notebookId, reload: reload)
    }

    private func scheduleWidgetSnapshotSync(immediate: Bool) {
        widgetSyncTask?.cancel()
        widgetSyncTask = Task { @MainActor [weak self] in
            if !immediate {
                try? await Task.sleep(for: .milliseconds(250))
            }
            guard !Task.isCancelled, let self else { return }
            await self.syncWidgetSnapshotNow()
        }
    }

    private func syncWidgetSnapshotNow() async {
        let booksInput = bookById.values.map { book in
            WidgetSnapshotStore.BookInput(
                id: book.id,
                title: book.title,
                author: book.author ?? "",
                progress: book.progress ?? 0,
                format: book.format,
                lastOpened: book.lastOpened,
                added: Date(timeIntervalSince1970: TimeInterval(book.added) / 1000.0),
                coverFileURL: store.cover(book),
                bookFileURL: store.bookFile(book)
            )
        }
        var notebooksInput: [WidgetSnapshotStore.NotebookInput] = []
        if let db = try? store.database(),
           let notebooks = try? db.studyNotebooks(binned: false) {
            let pages = (try? db.allStudyPages()) ?? []
            let grouped = Dictionary(grouping: pages, by: \.notebookId)
            notebooksInput = notebooks.map { nb in
                let nbPages = (grouped[nb.id] ?? []).sorted { $0.page < $1.page }
                return WidgetSnapshotStore.NotebookInput(
                    id: nb.id,
                    title: nb.title,
                    template: nb.template,
                    cover: nb.cover,
                    updatedAtMs: nb.updatedAt,
                    pageCount: max(1, nbPages.count),
                    firstPagePayload: nbPages.first?.payload
                )
            }
        }
        await Task.detached(priority: .utility) {
            WidgetSnapshotStore.saveSnapshot(books: booksInput, notebooks: notebooksInput)
        }.value
    }

    private func applyStats(_ stats: CatalogReadingStatsSnapshot, to state: UiState) -> UiState {
        func byUiId(_ millis: [String: Int64]) -> [KotlinInt: KotlinLong] {
            var result: [KotlinInt: KotlinLong] = [:]
            for (bookKey, value) in millis {
                if let uiId = idByBookKey[bookKey] {
                    result[KotlinInt(value: uiId)] = KotlinLong(value: value)
                }
            }
            return result
        }
        let applied = FumihaIosRootKt.applyReadingStats(
            state: state,
            todayMillis: stats.todayMillis,
            daysMillis: Self.mondayWeek(fromLastSevenDays: stats.daysMillis).map { KotlinLong(value: $0) },
            totalMillis: stats.totalMillis,
            booksMillis: byUiId(stats.booksMillis),
            todayBooksMillis: byUiId(stats.todayBooksMillis),
            weekBooksMillis: byUiId(stats.weekBooksMillis)
        )
        // The statistics chart keeps its Monday-first week; the streak looks back over the whole window.
        let streakDays = (try? store.database().readingDays()) ?? []
        return FumihaIosRootKt.updateFieldsInState(
            state: applied,
            updates: ["readingStreak": Int32(readingStreakDays(from: streakDays, activeTodayExtraMs: 0))]
        )
    }

    /// The statistics chart runs Monday to Sunday, as on Android; the snapshot keeps the last seven days ending today.
    nonisolated static func mondayWeek(fromLastSevenDays days: [Int64], now: Date = Date(), calendar: Calendar = .current) -> [Int64] {
        guard days.count == 7 else { return days }
        let today = (calendar.component(.weekday, from: now) + 5) % 7
        return (0..<7).map { index in index <= today ? days[6 - (today - index)] : 0 }
    }

    /// Reads the statistics anew. A read that fails says so on the page, which then offers to try again.
    private func refreshReadingStats() {
        do {
            let stats = try store.database().readingStatsSnapshot()
            let updated = applyStats(stats, to: controller.currentState())
            controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(state: updated, updates: ["readingStatsError": false]))
        } catch {
            controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(
                state: controller.currentState(), updates: ["readingStats": NSNull(), "readingStatsError": true]
            ))
        }
    }

    // MARK: - Nearby sharing

    private func startNearbySend(_ book: Book) {
        stopNearbySend()
        let url = store.bookFile(book)
        guard FileManager.default.fileExists(atPath: url.path) else { return }
        let header: [String: Any] = [
            "v": 1, "name": book.filename, "format": book.format, "size": book.size,
            "title": book.title, "author": book.author ?? "",
        ]
        let sender = NearbyShare.Sender(fileURL: url, header: header, device: UIDevice.current.name) { [weak self] in
            Task { @MainActor in
                guard let self else { return }
                let state = self.controller.currentState()
                self.controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(
                    state: state, updates: ["share.sent": Int32(state.i(path: "share.sent", default: 0)) + 1]
                ))
            }
        }
        nearbySender = sender
        sender.start { [weak self] link in
            Task { @MainActor in
                guard let self, self.nearbySender === sender else { return }
                guard let link else {
                    self.nearbySender = nil
                    self.showMessage(String(localized: "Connect to a Wi-Fi network to send the book nearby."))
                    return
                }
                self.controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(
                    state: self.controller.currentState(),
                    updates: ["share.link": link, "share.title": book.title, "share.sent": Int32(0), "sheet": ""]
                ))
            }
        }
    }

    private func stopNearbySend() {
        nearbySender?.stop()
        nearbySender = nil
        controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(
            state: controller.currentState(),
            updates: ["share.link": "", "share.title": "", "share.sent": Int32(0)]
        ))
    }

    private var nearbyOffer: NearbyShare.Link?

    private func receiveNearby(_ link: NearbyShare.Link) {
        showMessage(String(localized: "Receiving the book…"))
        Task { @MainActor in
            do {
                let file = try await NearbyShare.receiveAnyFile(link)
                defer { try? FileManager.default.removeItem(at: file.deletingLastPathComponent()) }
                let imported = try await store.importBook(from: file)
                refreshCatalog()
                for _ in 0..<100 where idByBookKey[imported.id] == nil {
                    try? await Task.sleep(for: .milliseconds(20))
                }
                if let uiId = idByBookKey[imported.id] { openBook(uiId: uiId) }
            } catch {
                showMessage(String(localized: "The book did not come. Keep both devices on the same Wi-Fi with the code open, and try again."))
            }
        }
    }

    // MARK: - Sync

    /// When something was last synced. An iPhone says today and yesterday in words.
    private static func syncTime(_ date: Date) -> String {
        let format = DateFormatter()
        format.dateStyle = .short
        format.timeStyle = .short
        if UIDevice.current.userInterfaceIdiom == .phone {
            format.doesRelativeDateFormatting = true
            format.formattingContext = .middleOfSentence
        }
        return format.string(from: date)
    }

    private func showSyncState() {
        let icloudLast = icloud.lastSync.map { Self.syncTime($0) } ?? ""
        let driveLast = drive.lastSync.map { Self.syncTime($0) } ?? ""
        controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(
            state: controller.currentState(),
            updates: [
                "sync.available": drive.available,
                "sync.connected": drive.active,
                "sync.last": driveLast,
                "sync.icloud.available": icloud.available,
                "sync.icloud.on": icloud.enabled,
                "sync.icloud.last": icloudLast,
            ]
        ))
    }

    /// Asked once, and only while there is somewhere to sync to and nothing is connected. Told
    /// before the first frame, so the question comes with the library or waits for the next launch;
    /// iCloud counts here when an account is signed in, which is known at once.
    private func offerSyncWithLibrary() {
        guard !defaults.bool(forKey: "sync.offered"), !drive.active, !defaults.bool(forKey: "sync.icloud.on") else { return }
        controller.syncOfferGate.canOffer(
            drive: drive.available,
            icloud: FileManager.default.ubiquityIdentityToken != nil
        )
    }

    /// Learns whether iCloud can be reached, then syncs with the providers that are on.
    func startSync() {
        let icloud = icloud
        Task { @MainActor in
            await Task.detached(priority: .utility) { icloud.probe() }.value
            showSyncState()
            syncNow(quiet: true)
        }
    }

    /// A place a copy of the library is kept, each with its own file and its own memory of what was agreed on.
    /// By these names the library keeps which books it took from each.
    private enum SyncPlace: String, Sendable { case icloud, drive }

    /// Syncs with every provider that is on; `quiet` for the automatic syncs, which say nothing and
    /// come no closer than a minute. With both on this device stands between the two: what one brings
    /// is taken here first and then goes to the other, removals too. When the second brought something,
    /// the first is synced once more, so neither waits for the next time.
    func syncNow(quiet: Bool) {
        guard !syncing else { return }
        let places: [SyncPlace] = (icloud.enabled ? [.icloud] : []) + (drive.active ? [.drive] : [])
        guard let first = places.first else { return }
        if quiet, places.allSatisfy({ place in
            lastSync(place).map { Date().timeIntervalSince($0) < 60 } ?? false
        }) { return }
        syncing = true
        if !quiet {
            showMessage(places.count > 1 ? String(localized: "Syncing with iCloud and Google Drive…")
                : first == .icloud ? String(localized: "Syncing with iCloud…") : String(localized: "Syncing with Google Drive…"))
        }
        Task { @MainActor in
            defer { syncing = false }
            // Read on the main thread, where the profile lives; plain values cross to the sync.
            let sent = syncedProfile(from: controller.currentState())
            var profile = sent
            var failed: [String] = []
            var synced = 0
            var brought = false
            for place in places {
                do {
                    let result = try await sync(with: place, profile: profile)
                    profile = result.profile ?? profile
                    brought = result.brought
                    synced += 1
                } catch let error as NSError where error.userInfo["KotlinException"] is SyncUnreadableException {
                    // Said even on the quiet syncs: this one cannot sync until it is updated.
                    failed.append(place == .icloud
                        ? String(localized: "Fumiha cannot read the copy in iCloud; a newer version probably wrote it. Update Fumiha on this device and sync again. Nothing was changed.")
                        : String(localized: "Fumiha cannot read the copy in Google Drive; a newer version probably wrote it. Update Fumiha on this device and sync again. Nothing was changed."))
                } catch {
                    if !quiet {
                        failed.append(place == .icloud
                            ? String(localized: "iCloud sync did not work. Check that iCloud Drive is on and try again.")
                            : String(localized: "Google Drive sync did not work. Check your connection and try again."))
                    }
                }
            }
            if synced > 1, brought, let again = try? await sync(with: first, profile: profile) {
                profile = again.profile ?? profile
            }
            if synced > 0 {
                // The profile saved later on another device takes this one's place, photo and all.
                applySyncedProfile(profile, sent: sent)
                refreshCatalog()
                // A stroke drawn during the sync was flushed before this reload, so it stays.
                await NotebookWindowCoordinator.shared.reloadAll()
                // The open book may have received strokes the removed drawing split kept.
                if activeBookUiId > 0, let book = bookById[activeBookUiId] {
                    await migrateSplitPad(book: book)
                }
            }
            if !failed.isEmpty {
                showFailure(failed.joined(separator: "\n"))
            } else if !quiet {
                showMessage(places.count > 1 ? String(localized: "Synced with iCloud and Google Drive")
                    : first == .icloud ? String(localized: "Synced with iCloud") : String(localized: "Synced with Google Drive"))
            }
            showSyncState()
        }
    }

    private func lastSync(_ place: SyncPlace) -> Date? { place == .icloud ? icloud.lastSync : drive.lastSync }

    /// One sync with one provider: its copy merged with this device's library, taken here, and only
    /// then counted as agreed on. The file in Drive is the one Android writes. Says whether it
    /// brought anything the other provider may lack.
    private func sync(with place: SyncPlace, profile: SyncedProfile?) async throws -> (profile: SyncedProfile?, brought: Bool) {
        // A window's wet stroke is saved before the store is read, so the merge sees it.
        await NotebookWindowCoordinator.shared.flushAll()
        let store = store, icloud = icloud, drive = drive
        return try await Task.detached(priority: .utility) {
            let (local, held) = try store.syncState(profile: profile?.kotlin, place: place.rawValue)
            func take(_ merged: SyncState) throws {
                try store.applySync(local: local.library, merged: merged.library, log: merged.readingLog, place: place.rawValue)
            }
            switch place {
            case .icloud:
                let pending = try icloud.sync(local: local, held: held)
                try take(pending.merged)
                try icloud.accept(pending)
                return (pending.merged.profile.map { SyncedProfile($0) }, pending.brought)
            case .drive:
                let pending = try await drive.sync(local: local, held: held)
                try take(pending.merged)
                try drive.accept(pending)
                return (pending.merged.profile.map { SyncedProfile($0) }, pending.brought)
            }
        }.value
    }

    /// The profile this device sends with a sync, or nil when it was never saved here. A photo
    /// the profile no longer names, or one whose file is gone, is not sent.
    private func syncedProfile(from state: UiState) -> SyncedProfile? {
        let savedName = state.s(path: "profile.photo", default: "")
        let data = savedName.isEmpty
            ? nil
            : try? Data(contentsOf: ProfilePhotoStore.directory.appending(path: savedName))
        let name = state.s(path: "profile.name", default: "")
        let bio = state.s(path: "profile.bio", default: "")
        let current = state.s(path: "profile.current", default: "")
        let genres = state.strings(path: "profile.genres")
        var updatedAt = state.l(path: "profile.updatedAt", default: 0)
        // A profile saved before this version kept no time. It was written all the same, so it
        // travels with the oldest time there is: any later save on another device wins over it.
        if updatedAt == 0,
           !(name.isEmpty && bio.isEmpty && current.isEmpty && genres.isEmpty && data == nil) {
            updatedAt = 1
        }
        if updatedAt == 0 { return nil }
        return SyncedProfile(
            name: name,
            bio: bio,
            genres: genres,
            current: current,
            accent: state.s(path: "profile.accent", default: "amber"),
            photoHash: data.map(profilePhotoHash) ?? "",
            photo: data?.base64EncodedString() ?? "",
            updatedAt: updatedAt,
            photoRemoved: state.b(path: "profile.photoRemoved", default: false)
        )
    }

    /// Takes the profile a sync merged in. An edit in progress keeps its draft and the sync tries
    /// again next time. The photo goes in in one step and the revision is bumped so the screen
    /// reloads it; a removal clears both the file and the revision.
    private func applySyncedProfile(_ merged: SyncedProfile?, sent: SyncedProfile?) {
        guard let merged, merged != sent else { return }
        let state = controller.currentState()
        guard !(state.s(path: "screen", default: "") == "profile"
            && state.b(path: "profile.edit", default: false)) else { return }
        guard let applied = applySyncedProfilePhoto(
            merged,
            currentName: state.s(path: "profile.photo", default: ""),
            currentRev: state.i(path: "profile.photoRev", default: 0)
        ) else { return }
        controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(
            state: state,
            updates: [
                "profile.name": merged.name,
                "profile.bio": merged.bio,
                "profile.current": merged.current,
                "profile.accent": merged.accent,
                "profile.genres": merged.genres,
                "profile.photo": applied.photo,
                "profile.photoRev": applied.rev,
                "profile.updatedAt": merged.updatedAt,
                // A file from before removal was stated says it by having no photo at all.
                "profile.photoRemoved": merged.photoRemoved ?? merged.photo.isEmpty,
            ]
        ))
        persistPreferences()
    }

    func showMessage(_ text: String) {
        let next = FumihaIosRootKt.setMessageInState(state: controller.currentState(), message: text)
        controller.replaceState(next: next)
    }

    /// Says that something did not work; an iPad's settings show such news in red.
    func showFailure(_ text: String) {
        controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(
            state: controller.currentState(), updates: ["msg": text, "msgError": text]
        ))
    }

    // MARK: - FumihaIosPlatform

    nonisolated private func loadCoverBytes(bookId: Int32) -> KotlinByteArray? {
        let info: (cover: URL, file: URL, format: String)? = DispatchQueue.main.sync {
            guard let book = bookById[bookId] else { return nil }
            return (store.cover(book), store.bookFile(book), book.format)
        }
        guard let info else { return nil }

        let imageData: Data?
        if let saved = try? Data(contentsOf: info.cover), !saved.isEmpty {
            imageData = saved
        } else {
            switch info.format.uppercased() {
            case "PDF":
                if let doc = PDFDocument(url: info.file), let firstPage = doc.page(at: 0) {
                    let thumb = firstPage.thumbnail(of: CGSize(width: 240, height: 340), for: .mediaBox)
                    imageData = thumb.jpegData(compressionQuality: 0.85)
                } else {
                    imageData = nil
                }
            case "CBZ":
                imageData = try? CbzBook(url: info.file).coverData()
            case "CBR":
                imageData = try? CbrBook(url: info.file).coverData()
            case "DJVU":
                imageData = (try? DjvuBook(url: info.file).renderImage(at: 0, maxDimension: 360))?
                    .jpegData(compressionQuality: 0.85)
            default:
                imageData = nil
            }
        }

        guard let data = imageData, !data.isEmpty else { return nil }
        return data.kotlinBytes()
    }

    /// The profile photo is kept by name, since the container's path changes between installs.
    nonisolated private func loadProfilePhotoBytes(name: String) -> KotlinByteArray? {
        guard !name.isEmpty, !name.contains("/"), !name.contains("..") else { return nil }
        let url = ProfilePhotoStore.directory.appending(path: name)
        guard let data = try? Data(contentsOf: url), !data.isEmpty else { return nil }
        return data.kotlinBytes()
    }

    nonisolated func loadPageThumbnailBytes(bookId: Int32, page: Int32) -> KotlinByteArray? {
        let info: (file: URL, format: String)? = DispatchQueue.main.sync {
            guard let book = bookById[bookId] else { return nil }
            return (store.bookFile(book), book.format)
        }
        guard let info else { return nil }
        let idx = max(0, Int(page) - 1)
        let data: Data?
        switch info.format.uppercased() {
        case "PDF":
            if let doc = PDFDocument(url: info.file), let pdfPage = doc.page(at: idx) {
                let thumb = pdfPage.thumbnail(of: CGSize(width: 240, height: 320), for: .cropBox)
                data = thumb.jpegData(compressionQuality: 0.78)
            } else {
                data = nil
            }
        case "CBZ":
            if let cbz = try? CbzBook(url: info.file), let img = cbz.image(at: idx) {
                data = img.jpegData(compressionQuality: 0.78)
            } else {
                data = nil
            }
        case "CBR":
            if let cbr = try? CbrBook(url: info.file), let img = cbr.image(at: idx) {
                data = img.jpegData(compressionQuality: 0.78)
            } else {
                data = nil
            }
        case "DJVU":
            if let djvu = try? DjvuBook(url: info.file), let img = djvu.renderImage(at: idx, maxDimension: 320) {
                data = img.jpegData(compressionQuality: 0.78)
            } else {
                data = nil
            }
        default:
            data = nil
        }
        guard let data, !data.isEmpty else { return nil }
        return data.kotlinBytes()
    }

    private func createReaderPageViewOnMain() -> UIView {
        let host = ReaderPageHostView()
        // A page made anew, as when the window is laid out otherwise, has no words picked on it.
        let shown = controller.currentState()
        if case .flow = activeOpenedDocument, shown.s(path: "r.tool.mode", default: "") == "selection" {
            _ = handleAnnotationAction(command: "dismissTool", payload: "", state: shown)
        }
        let pdfView = host.pdfView
        pdfView.onLayout = { [weak self, weak host, weak pdfView] in
            guard let self, let host, let pdfView, host === self.activeHostView, !host.bounds.isEmpty else { return }
            let state = self.controller.currentState()
            if PdfRenderOptions(state: state).needsCustomRender { return }
            if pdfView.document !== self.activePdfDocument {
                self.updateReaderPageViewOnMain(view: host, state: state)
            }
            guard let page = pdfView.currentPage, let document = pdfView.document,
                  document === self.activePdfDocument else { return }
            let number = document.index(for: page)
            guard number < document.pageCount else { return }
            let bounds = pdfView.convert(page.bounds(for: pdfView.displayBox), from: page)
            let scale = pdfView.traitCollection.displayScale
            guard !bounds.isEmpty, bounds.minX.isFinite, bounds.minY.isFinite,
                  bounds.width.isFinite, bounds.height.isFinite, scale > 0 else { return }
            self.updatePageMarks(numbers: [number + 1])
            host.showHighlights(selection: self.pdfSelection, speech: self.litTarget, flows: self.lineFlows, spoken: self.lineSpoken)
            self.controller.projectPage(book: self.activeBookUiId, page: Int32(number + 1),
                left: Float(bounds.minX * scale), top: Float(bounds.minY * scale),
                width: Float(bounds.width * scale), height: Float(bounds.height * scale))
            self.tellOnceDrawn(page, in: pdfView, book: self.activeBookUiId)
        }

        host.onProjectPage = { [weak self, weak host] pageNumber, bounds in
            // Laid out again before the book just opened has reached it, the view still has the last one's page.
            guard let self, let host, host === self.activeHostView, host.currentBookId == self.activeBookUiId else { return }
            let scale = host.traitCollection.displayScale
            guard !bounds.isEmpty, bounds.minX.isFinite, bounds.minY.isFinite,
                  bounds.width.isFinite, bounds.height.isFinite, scale > 0 else { return }
            // A custom-rendered page sets its number from the shared state, not from a PDFView page change,
            // so the state's page is the one ink belongs to even before the position catches up.
            self.controller.projectPage(book: self.activeBookUiId, page: Int32(pageNumber),
                left: Float(bounds.minX * scale), top: Float(bounds.minY * scale),
                width: Float(bounds.width * scale), height: Float(bounds.height * scale))
            // Such a page is a picture drawn before it is put in its place.
            self.controller.fixedPageDrawn(book: self.activeBookUiId)
        }

        host.onSelectionEdges = { [weak self, weak host] first, last in
            guard let self, let host, self.activeHostView === host else { return }
            let scale = host.traitCollection.displayScale
            self.controller.projectSelection(x1: Float(first.minX * scale), top: Float(first.minY * scale),
                height1: Float(first.height * scale), x2: Float(last.maxX * scale), bottom: Float(last.maxY * scale),
                height2: Float(last.height * scale))
        }

        host.onFlowSelection = { [weak self, weak host] text, offset, bottom in
            guard let self, let host, host === self.activeHostView, !host.flowWebView.isHidden else { return }
            if !text.isEmpty { self.takeFront() }
            let state = self.controller.currentState()
            let mode = state.s(path: "r.tool.mode", default: "")
            if text.isEmpty {
                // The words were let go: the tools that belonged to them close, and a page turn
                // is left for the next tap.
                self.controller.flowSelectionBottom = nil
                self.controller.flowSelectionTop = nil
                self.controller.selectionDragging = false
                if mode == "selection" {
                    _ = self.handleAnnotationAction(command: "dismissTool", payload: "", state: state)
                }
                return
            }
            self.controller.flowSelectionBottom = KotlinFloat(value: Float(bottom))
            self.controller.flowSelectionTop = KotlinFloat(value: Float(host.flowWebView.selectionTop))
            self.controller.selectionDragging = false
            if mode.isEmpty || mode == "selection" {
                self.controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(state: state, updates: [
                    "r.tool.mode": "selection", "r.tool.id": "", "r.tool.flowOffset": offset, "r.ttsHere": true,
                    "r.tool.ink": [Any](), "r.tool.undo": [Any](),
                    "r.tool.text": text, "r.tool.meaning": self.meaning(of: text, in: state),
                ]))
                self.lookUpFirstMeaning(of: text)
            }
        }

        host.flowWebView.onSelectionDrag = { [weak self, weak host] in
            guard let self, let host, host === self.activeHostView else { return }
            self.controller.selectionDragging = true
        }

        host.flowWebView.onMarkTap = { [weak self, weak host] tap in
            guard let self, let host, host === self.activeHostView, !host.flowWebView.isHidden else { return }
            self.takeFront()
            let now = self.controller.currentState()
            let itsTools = (now.s(path: "r.tool.mode", default: "") == "annotation"
                || now.s(path: "r.tool.mode", default: "") == "annotationNote") && now.s(path: "r.tool.id", default: "") == tap.id
            if now.readerTouchEnabled(), TouchZonesKt.markTapIsPages(
                x: Float(tap.x), left: Float(tap.left), right: Float(tap.right), toolsOpen: itsTools
            ) {
                // A page marked from end to end is still turned at its sides, and a second tap on the
                // mark whose tools are open puts them away and is the page's too.
                if now.s(path: "r.tool.mode", default: "") == "annotation" || now.s(path: "r.tool.mode", default: "") == "annotationNote" {
                    self.controller.dispatch(action: "dismissTool")
                }
                let zone = TouchZonesKt.touchZoneIndex(xFraction: Float(tap.x), yFraction: Float(tap.y))
                self.controller.dispatch(action: "zone:\(zone)")
                return
            }
            // Where the mark lies, so its tools open on the side of it that has room and not over it.
            if tap.bottom >= 0 {
                self.controller.flowSelectionTop = KotlinFloat(value: Float(tap.top))
                self.controller.flowSelectionBottom = KotlinFloat(value: Float(tap.bottom))
            }
            _ = self.handleAnnotationAction(
                command: "annotationInspect", payload: tap.id, state: self.controller.currentState()
            )
        }

        host.onTap = { [weak self] point, size in
            guard let self, size.width > 0, size.height > 0 else { return }
            let state = self.controller.currentState()
            // A tap while a tool is open closes it; it does not turn the page underneath.
            if !state.s(path: "r.tool.mode", default: "").isEmpty {
                self.controller.dispatch(action: "dismissTool")
                return
            }
            let zone = TouchZonesKt.touchZoneIndex(
                xFraction: Float(point.x / size.width),
                yFraction: Float(point.y / size.height)
            )
            self.controller.dispatch(action: "zone:\(zone)")
        }

        host.flowWebView.onPages = { [weak self, weak host] index, count in
            guard let self, let host, host === self.activeHostView, !host.flowWebView.isHidden else { return }
            let state = self.controller.currentState()
            let position = ReadingPosition(
                page: Int(state.i(path: "r.page", default: 1)),
                pages: Int(state.document.pages),
                screen: index,
                screens: count,
                isFlowing: true,
                positions: self.positions
            )
            let moved = host.flowWebView.placeSettled
                && self.rememberChapterPlace(position, offset: host.flowWebView.placeOffset)
            if moved, position == self.readingPosition, let book = self.bookById[self.activeBookUiId] {
                try? self.store.save(book, before: book)
            }
            if host.flowWebView.placeSettled {
                // Turned or scrolled to another screen of the same layout, the place come back to is left.
                if let shown = self.settledPosition, shown.page != position.page
                    || shown.screens == position.screens && shown.screen != position.screen {
                    self.controller.replaceState(next: self.controller.currentState().movedOn())
                }
                self.settledPosition = position
            }
            self.applyReadingPosition(position)
            self.findBookmarkWords()
            if host.flowWebView.placeSettled, let positions = position.positions, let book = self.bookById[self.activeBookUiId] {
                self.recordVisitedPageToday(bookId: book.id, page: position.shownNumber)
                let share = positions.share(page: position.page, through: position.placeInChapter)
                self.showCoverage(Int(share * Double(ReadingCoverage.flowSlots)))
            }
            // Each screen of the chapter keeps its own ink, and every report may bring a new layout.
            let web = host.flowWebView
            let file = self.activeFlow.map { $0.inkFile(page: position.page) } ?? ""
            self.controller.epubScreen(signature: web.layoutSignature, screen: Int32(position.screen), file: file,
                plain: self.activeFlow?.isRightToLeft == false, width: Float(web.bounds.width), height: Float(web.bounds.height))
            // A lone column of a chapter's last page stands in the middle, its handwriting with it.
            let aside = web.loneColumnShift, scale = web.traitCollection.displayScale
            let placed = self.controller.placeEpubPaper(left: Float(aside * scale),
                width: Float(web.bounds.width * scale), height: Float(web.bounds.height * scale))
            web.pageShift = placed ? aside : 0
        }
        host.flowWebView.onLeaving = { [weak self, weak host] in
            guard let self, let host, host === self.activeHostView else { return }
            self.controller.leavingEpubScreen()
        }

        host.flowWebView.onSwipe = { [weak self, weak host] delta in
            guard let self, let host, host === self.activeHostView else { return }
            let state = self.controller.currentState()
            // A swipe is a finger's gesture and waits, as a tap does, while a menu or a selection is open.
            guard state.b(path: "r.touch", default: true), !state.b(path: "r.menu", default: false),
                  state.s(path: "r.tool.mode", default: "").isEmpty else { return }
            self.controller.dispatch(action: "turn:\(delta)")
        }

        host.flowWebView.followPulls(of: controller)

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
        if let oldSelObserver = selectionObserver {
            NotificationCenter.default.removeObserver(oldSelObserver)
        }
        selectionObserver = NotificationCenter.default.addObserver(
            forName: .PDFViewSelectionChanged,
            object: pdfView,
            queue: .main
        ) { [weak self, weak pdfView] _ in
            Task { @MainActor in
                guard let self, let pdfView, pdfView === self.activePdfView, !pdfView.isHidden,
                      let doc = self.activePdfDocument, doc === pdfView.document,
                      let page = pdfView.currentPage, let selected = pdfView.currentSelection,
                      let target = PDFTextTarget(selection: selected, on: page, number: doc.index(for: page) + 1)
                else { return }
                self.presentSelection(target)
            }
        }

        activeHostView = host
        activePdfView = pdfView
        return host
    }

    /// Lets a cover waiting over [page] go once the page is drawn and not only in its place, which a
    /// heavy scan is a while before. The cover waits a second and a half at most, and so is this looked for.
    private func tellOnceDrawn(_ page: PDFPage, in pdfView: PDFView, book: Int32) {
        drawnWait?.cancel()
        drawnWait = nil
        if pdfView.hasDrawn(page) {
            controller.fixedPageDrawn(book: book)
            return
        }
        drawnWait = Task { @MainActor [weak self, weak pdfView] in
            for _ in 0..<75 {
                try? await Task.sleep(for: .milliseconds(20))
                guard !Task.isCancelled, let self, let pdfView, pdfView === self.activePdfView, self.activeBookUiId == book,
                      pdfView.currentPage === page else { return }
                guard pdfView.hasDrawn(page) else { continue }
                self.controller.fixedPageDrawn(book: book)
                return
            }
        }
    }

    private func updateReaderPageViewOnMain(view: UIView, state: UiState) {
        guard let host = view as? ReaderPageHostView else { return }
        activeHostView = host
        activePdfView = host.pdfView
        watchTouches(in: host.window)

        let bookId = state.i(path: "r.book", default: 0)
        let page = state.i(path: "r.page", default: 1)
        let options = PdfRenderOptions(state: state)
        let doc = (bookId == activeBookUiId) ? activeOpenedDocument : nil
        if case .pdf = doc {
            updatePageMarks(numbers: options.spread ? [Int(page), Int(page) + 1] : [Int(page)])
            warmPdfTextLayoutCacheIfNeeded(bookId: bookId, page: page)
        }
        let flowStyle = flowStyle(state: state, size: pageSize(host))
        var flowTarget: FlowWebReaderView.Target?
        if case .flow = doc {
            flowTarget = pendingFlowTarget.flatMap { $0.page == page ? $0.target : nil }
            pendingFlowTarget = nil
        }
        let spreads = host.coverOldColour(for: PageLook(state: state, region: currentRegionIndex), still: motionIsDown)
        host.update(
            openedDocument: doc,
            bookId: bookId,
            page: page,
            regionIndex: currentRegionIndex,
            options: options,
            flowStyle: flowStyle,
            flowStart: chapterPlace(page: Int(page)),
            flowTarget: flowTarget,
            isSyncingPage: &isSyncingPage
        )
        if spreads { host.openColourCover() }
        host.showHighlights(selection: pdfSelection, speech: litTarget, flows: lineFlows, spoken: lineSpoken)
        if let light = waitingLight {
            waitingLight = nil
            if light.page == Int(page) || options.spread && light.page == Int(page) + 1 { host.lightUp(light, still: motionIsDown) }
        }
        if case .flow = doc {
            host.flowWebView.setMarks(annotations.filter { $0.page == page }.map(FlowWebReaderView.Mark.init), made: madeMark)
            madeMark = nil
        }
    }

    /// The page a flowing book is laid out in. Before the view has been measured its bounds are
    /// empty, so the window it will fill answers instead: a reader opened lying across must not
    /// lay its first chapter out as one page and stay that way.
    private func pageSize(_ host: ReaderPageHostView) -> CGSize {
        let bounds = host.bounds.size
        if bounds.width > 0, bounds.height > 0 { return bounds }
        if let window = host.window?.bounds.size, window.width > 0, window.height > 0 { return window }
        return UIScreen.main.bounds.size
    }

    /// Whether a flowing page lies as two pages across: the reader chose "two" columns, the book
    /// is in rows, no notebook or second book shares the window, and the window has room for two
    /// readable pages. The one width rule lives in core-ui (`WindowLayout.canShowTwoPages`).
    /// "Automatic" and "one" stay one page here, so no existing drawing moves when the reader
    /// updates: the pages only move when the reader asks for two.
    private func twoPageSpread(state: UiState, verticalRTL: Bool, size: CGSize) -> Bool {
        guard !verticalRTL,
              state.s(path: "r.a.cols", default: "auto") == "2",
              state.s(path: "r.split", default: "").isEmpty,
              size.width > 0, size.height > 0 else { return false }
        return WindowLayoutKt.windowAllowsTwoPages(
            widthDp: Int32(size.width.rounded()),
            heightDp: Int32(size.height.rounded())
        )
    }

    /// How the open flowing book is laid out in a view of [size]. [choosing] is a change about to be
    /// made: one to the text layout ends the old layout a book was kept in.
    private func flowStyle(state: UiState, size: CGSize, choosing action: String = "") -> FlowTypographyStyle {
        var vertical = false, fromRight = false, language = ""
        if case let .flow(book) = activeOpenedDocument {
            vertical = book.isVerticalRTL
            fromRight = book.isHorizontalRTL
            language = book.language
        }
        var style = FlowTypographyStyle(
            state: state,
            verticalRTL: vertical,
            twoPageSpread: twoPageSpread(state: state, verticalRTL: vertical, size: size),
            language: language,
            rowsFromRight: fromRight,
            oldLayout: Self.choosesTextLayout(action) ? nil : oldTextLayout(in: state)
        )
        style.overrulesVertical = activeFlow?.flow == "horizontal"
        return style
    }

    private func flowKey(_ book: Book) -> String { "fumiha.flow.direction.v1.\(book.id)" }
    private func pdfTurnKey(_ book: Book) -> String { "fumiha.pdf.turn.v1.\(book.id)" }

    /// Lays the open book in vertical lines or in rows, as just chosen, at the place it was at.
    private func turnFlow(_ flow: String) {
        guard var book = activeFlow, let record = bookById[activeBookUiId] else { return }
        defaults.set(flow, forKey: flowKey(record))
        let place = readingPosition
        book.flow = flow
        activeOpenedDocument = .flow(book)
        if let place { pendingFlowTarget = (Int32(place.page), .init(share: place.placeInChapter)) }
        activeHostView?.flowWebView.invalidateChapter()
        controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(
            state: controller.currentState(), updates: ["r.rtl": book.isRightToLeft]
        ))
    }

    private static func choosesTextLayout(_ action: String) -> Bool {
        TextLayoutChoice.keys.contains { action.hasPrefix("set:\($0):") }
    }

    private static let textLayoutKey = "fumiha.textLayout.v2"
    private func oldTextLayoutKey(_ book: Book) -> String { "fumiha.flow.oldLayout.v1.\(book.id)" }

    /// Until this version the text layout settings lost to the publisher's style, and the switch
    /// that would have let them win was off for everyone. Once, on the first start of it, what is
    /// kept is brought to where it does what it says. How it stood is kept, for books with handwriting.
    private func bringTextLayoutForward() {
        guard defaults.dictionary(forKey: Self.textLayoutKey) == nil else { return }
        guard var saved = defaults.dictionary(forKey: Self.prefsStorageKey), !saved.isEmpty else {
            defaults.set(["fresh": true], forKey: Self.textLayoutKey)
            return
        }
        let before = TextLayoutChoice(fields: saved, unset: .unusedBefore)
        saved.merge(before.brought.fields) { $1 }
        for slot in 0..<Int(FumihaIosRootKt.customThemeSlotCount()) {
            let key = "r.customThemes.\(slot)"
            guard let raw = saved[key] as? String, let data = raw.data(using: .utf8),
                  var theme = (try? JSONSerialization.jsonObject(with: data)) as? [String: Any],
                  var values = theme["values"] as? [String: Any], values["r.a.nopub"] as? Bool == false else { continue }
            values.merge(TextLayoutChoice(fields: values, unset: .unusedBefore).brought.fields) { $1 }
            theme["values"] = values
            if let data = try? JSONSerialization.data(withJSONObject: theme) {
                saved[key] = String(decoding: data, as: UTF8.self)
            }
        }
        defaults.set(saved, forKey: Self.prefsStorageKey)
        if var standard = defaults.dictionary(forKey: Self.globalDefaultsKey) {
            standard.merge(TextLayoutChoice(fields: standard, unset: .unusedBefore).brought.fields) { $1 }
            defaults.set(standard, forKey: Self.globalDefaultsKey)
        }
        defaults.set(["before": before.fields], forKey: Self.textLayoutKey)
    }

    /// The same for one book, the first time it is opened since: a look of its own is brought
    /// forward, and a book with handwriting stays in the layout the handwriting lies on until its
    /// reader chooses another.
    private func bringTextLayoutForward(of book: Book) {
        guard defaults.dictionary(forKey: oldTextLayoutKey(book)) == nil,
              let before = defaults.dictionary(forKey: Self.textLayoutKey)?["before"] as? [String: Any] else { return }
        var old = TextLayoutChoice(fields: before, unset: .unusedBefore)
        if var own = defaults.dictionary(forKey: bookAppearanceKey(book)) {
            old = TextLayoutChoice(fields: own, unset: .unusedBefore)
            own.merge(old.brought.fields) { $1 }
            defaults.set(own, forKey: bookAppearanceKey(book))
        }
        let ink = ((try? store.database().readerAttachments(bookId: book.id, kind: "ink")) ?? [:])
            .contains { Int($0.key) != nil && !ReaderNotesExporter.decodeInk($0.value).isEmpty }
        defaults.set(ink ? ["old": old.fields, "now": old.brought.fields] : [:], forKey: oldTextLayoutKey(book))
    }

    /// The settings the open book is still laid out by the old way, or nil. A setting changed since,
    /// here or on another book, is a new choice, and the page follows it.
    private func oldTextLayout(in state: UiState) -> TextLayoutChoice? {
        guard let book = bookById[activeBookUiId],
              let kept = defaults.dictionary(forKey: oldTextLayoutKey(book)),
              let old = kept["old"] as? [String: Any], let now = kept["now"] as? [String: Any],
              TextLayoutChoice(state: state) == TextLayoutChoice(fields: now, unset: .standard) else { return nil }
        return TextLayoutChoice(fields: old, unset: .unusedBefore)
    }

    private func createComparisonPageViewOnMain() -> UIView {
        let pdfView = PDFView()
        pdfView.displayMode = .singlePage
        pdfView.displayDirection = .horizontal
        pdfView.usePageViewController(true)
        pdfView.autoScales = true
        comparisonPdfView = pdfView
        return pdfView
    }

    private func updateComparisonPageViewOnMain(view: UIView, bookId: Int32, page: Int32, background: String, attempt: Int = 0) {
        guard let pdfView = view as? PDFView else { return }
        comparisonPdfView = pdfView
        pdfView.backgroundColor = switch background {
        case "night": UIColor(red: 0.09, green: 0.09, blue: 0.09, alpha: 1)
        case "sepia": UIColor(red: 0.96, green: 0.93, blue: 0.86, alpha: 1)
        default: UIColor.white
        }

        guard bookId > 0, bookId == comparisonBookUiId, let doc = comparisonPdfDocument else { return }
        if pdfView.bounds.isEmpty {
            // The view is told its page before it has been given a place on the screen. It has no
            // room to show one yet, and nothing told it again: the second page stood empty until
            // the first turn. It is told again once it has been laid out.
            guard attempt < 20 else { return }
            DispatchQueue.main.asyncAfter(deadline: .now() + 0.05) { [weak self, weak pdfView] in
                guard let self, let pdfView, pdfView === self.comparisonPdfView else { return }
                let now = self.controller.currentState()
                guard now.i(path: "r.compare.book", default: 0) == bookId else { return }
                self.updateComparisonPageViewOnMain(
                    view: pdfView, bookId: bookId, page: now.i(path: "r.compare.page", default: page),
                    background: background, attempt: attempt + 1
                )
            }
            return
        }
        if pdfView.document !== doc {
            pdfView.document = doc
        }
        let idx = max(0, min(doc.pageCount - 1, Int(page) - 1))
        if let target = doc.page(at: idx),
           (pdfView.currentPage.map { doc.index(for: $0) } ?? -1) != idx {
            pdfView.go(to: target)
        }
        // Where the page's paper lies in the view, for the handwriting drawn over it. The view
        // settles its scale a moment after it is given a page, so it is asked again then.
        reportComparisonPaper(pdfView, bookId: bookId)
        DispatchQueue.main.asyncAfter(deadline: .now() + 0.35) { [weak self, weak pdfView] in
            guard let self, let pdfView, pdfView === self.comparisonPdfView else { return }
            self.reportComparisonPaper(pdfView, bookId: bookId)
        }
    }

    private func reportComparisonPaper(_ pdfView: PDFView, bookId: Int32) {
        guard bookId == comparisonBookUiId, let page = pdfView.currentPage, let document = pdfView.document else { return }
        let bounds = pdfView.convert(page.bounds(for: pdfView.displayBox), from: page)
        let scale = pdfView.traitCollection.displayScale
        guard !bounds.isEmpty, bounds.minX.isFinite, bounds.minY.isFinite,
              bounds.width.isFinite, bounds.height.isFinite, scale > 0 else { return }
        controller.projectSidePage(book: bookId, page: Int32(document.index(for: page) + 1),
            left: Float(bounds.minX * scale), top: Float(bounds.minY * scale),
            width: Float(bounds.width * scale), height: Float(bounds.height * scale))
    }

    /// What stands beside the book is chosen on the menu's own page for it; the menu stays open
    /// there, so the direction or the order of the pages can be set next.
    private func sidePageMenuStays(_ state: UiState) -> Bool {
        state.b(path: "r.menu", default: false) && state.s(path: "r.panel", default: "") == "split"
    }

    /// The chapters of a PDF's own outline, for the menu opened on the page beside the book.
    private func comparisonChapters(_ doc: PDFDocument?) -> [[String: Any]] {
        guard let doc, let root = doc.outlineRoot else { return [] }
        var chapters: [[String: Any]] = []
        for index in 0..<root.numberOfChildren {
            guard let item = root.child(at: index), let page = item.destination?.page else { continue }
            chapters.append(["title": item.label ?? "", "page": Int32(doc.index(for: page) + 1)])
        }
        return chapters
    }

    /// Ink that stands by no words belongs to the layout it was written in, and a layout change hides it.
    /// A chapter with such ink under the layout being shown asks before the change.
    private func warnBeforeLayoutChange(action: String, state: UiState) -> Bool {
        guard !applyingLayoutChange, !layoutWarningVisible,
              case .flow = activeOpenedDocument else { return false }
        let size = activeHostView?.flowWebView.bounds.size ?? .zero
        let style = flowStyle(state: state, size: size)
        let signature = style.layoutSignature(size: size)
        guard currentLayoutHasInk(state, signature: signature) else { return false }
        let nextState = state.reduce(action: action)
        let next = flowStyle(state: nextState, size: size, choosing: action)
        guard signature != next.layoutSignature(size: size) else { return false }

        layoutWarningVisible = true
        let alert = UIAlertController(
            title: String(localized: "Change the text layout?"),
            message: String(localized: "The drawing in this chapter belongs to the current layout and will not show after the change."),
            preferredStyle: .alert
        )
        alert.addAction(UIAlertAction(title: String(localized: "Keep"), style: .cancel) { [weak self] _ in
            self?.layoutWarningVisible = false
        })
        alert.addAction(UIAlertAction(title: String(localized: "Apply"), style: .default) { [weak self] _ in
            guard let self else { return }
            self.layoutWarningVisible = false
            self.applyingLayoutChange = true
            self.controller.dispatch(action: action)
            self.applyingLayoutChange = false
        })
        topViewController()?.present(alert, animated: true)
        return true
    }

    private func currentLayoutHasInk(_ state: UiState, signature: String) -> Bool {
        guard let allInk = state.value(path: "r.ink") as? [String: Any], !allInk.isEmpty else { return false }
        let book = state.i(path: "r.book", default: 0)
        let position = state.i(path: "r.page", default: 1)
        let layout = UiStateKt.epubInkLayout(signature: signature)
        let prefix = "\(book):"
        for (key, contents) in allInk {
            guard key.hasPrefix(prefix),
                  let sheet = Int32(key.dropFirst(prefix.count)),
                  sheet / UiStateKt.EPUB_INK_LAYOUT_STRIDE == layout,
                  UiStateKt.inkSheetPage(sheet: sheet) == position else { continue }
            // A stroke that knows its words goes with them into the new layout.
            let strokes = contents as? [Any] ?? []
            if strokes.contains(where: { ($0 as? [String: Any])?["a"] == nil }) { return true }
        }
        return false
    }

    private func handleActionOnMain(action: String, state: UiState) -> Bool {
        sleepTimer.activity()
        if warnBeforeLayoutChange(action: action, state: state) { return true }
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

        case "finish":
            guard let uiId = Int32(payload), let book = bookById[uiId] else { return true }
            do {
                let database = try store.database()
                if book.progress == Int(BookFinishKt.BOOK_FINISHED) {
                    try database.resetReadingPosition(bookId: book.id)
                } else {
                    try database.markFinished(bookId: book.id)
                }
            } catch {
                showMessage(error.localizedDescription)
            }
            refreshCatalog()
            return true

        case "catalog":
            return handleCatalogAction(payload: payload, state: state)

        case "profile":
            switch payload {
            case "choosePhoto":
                presentProfilePhotoPicker()
            case "removePhoto":
                // The draft goes now; the saved photo is deleted only when Save is pressed.
                try? FileManager.default.removeItem(at: ProfilePhotoStore.draftURL)
                controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(state: state, updates: [
                    "profile.draft.photo": "",
                    "profile.draft.photoRev": state.i(path: "profile.draft.photoRev", default: 0) + 1,
                ]))
            default:
                return false
            }
            return true

        case "profileSave":
            // The draft photo takes the saved photo's place before the reducer records its name;
            // the reducer still runs (false) unless the move failed and the edit stays open (true).
            if !prepareProfilePhotoForSave(state: state) { return true }
            // Saving, a new photo or a removed one is a whole-profile write for the sync; the wall
            // clock lives here, not in the shared reducer.
            controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(
                state: controller.currentState(),
                updates: ["profile.updatedAt": Int64((Date().timeIntervalSince1970 * 1000).rounded())]
            ))
            return false

        case "profileCancel":
            discardProfilePhotoDraft()
            return false

        case "back":
            if state.s(path: "screen", default: "") == "profile",
               state.b(path: "profile.edit", default: false) {
                discardProfilePhotoDraft()
            }
            // Back from a notebook opened on the shelf leads to the shelf.
            if state.s(path: "screen", default: "") == "notes",
               !state.b(path: "notes.browse", default: true), state.b(path: "notes.fromShelf", default: false),
               ["sheet", "notes.view", "notes.menu", "share.link"].allSatisfy({ state.s(path: $0, default: "").isEmpty }) {
                controller.dispatch(action: "notesIndex")
                return true
            }
            return false

        case "share":
            switch payload {
            case "stop":
                stopNearbySend()
            case "take", "refuse":
                let offer = nearbyOffer
                nearbyOffer = nil
                controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(
                    state: controller.currentState(), updates: ["receive.host": "", "receive.device": ""]
                ))
                if payload == "take", let offer { receiveNearby(offer) }
            default:
                return false
            }
            return true

        case "sync":
            switch payload {
            case "later":
                defaults.set(true, forKey: "sync.offered")
                controller.syncOfferGate.settle()
                showSyncState()
            case "drive":
                defaults.set(true, forKey: "sync.offered")
                controller.syncOfferGate.settle()
                if drive.connected {
                    // Connected before: turning Drive on again needs no browser.
                    drive.enabled = true
                    showSyncState()
                    syncNow(quiet: false)
                } else if let anchor = topViewController()?.view.window {
                    Task { @MainActor in
                        do {
                            try await drive.signIn(presentationAnchor: anchor)
                            // Only now is Drive on; a cancelled sign-in changes nothing.
                            drive.enabled = true
                            showSyncState()
                            syncNow(quiet: false)
                        } catch {
                            showMessage(String(localized: "Google sign-in did not finish. Try again."))
                        }
                    }
                }
            case "driveForget":
                // The copy in Drive may be one an Android device uses, and cannot be brought back: it is asked first.
                let alert = UIAlertController(
                    title: String(localized: "Turn off Google Drive sync?"),
                    message: String(localized: "Other devices can go on using the copy in Google Drive if you leave it there. A deleted copy cannot be brought back. What is on this device stays."),
                    preferredStyle: .alert
                )
                alert.addAction(UIAlertAction(title: String(localized: "Cancel"), style: .cancel))
                alert.addAction(UIAlertAction(title: String(localized: "Turn off, leave the copy"), style: .default) { [weak self] _ in
                    self?.drive.enabled = false
                    self?.showSyncState()
                })
                alert.addAction(UIAlertAction(title: String(localized: "Turn off and delete the copy"), style: .destructive) { [weak self] _ in
                    guard let self else { return }
                    let drive = self.drive
                    Task { @MainActor in
                        await drive.disconnectAndDelete()
                        self.showMessage(String(localized: "Google Drive sync is off and its copy is deleted."))
                        self.showSyncState()
                    }
                })
                topViewController()?.present(alert, animated: true)
            case "icloud":
                defaults.set(true, forKey: "sync.offered")
                controller.syncOfferGate.settle()
                icloud.enabled = true
                showSyncState()
                syncNow(quiet: false)
            case "icloudForget":
                // The copy in iCloud cannot be brought back, so it is asked first.
                let alert = UIAlertController(
                    title: String(localized: "Turn off iCloud sync?"),
                    message: String(localized: "Other devices can go on using the copy in iCloud if you leave it there. A deleted copy cannot be brought back. What is on this device stays."),
                    preferredStyle: .alert
                )
                alert.addAction(UIAlertAction(title: String(localized: "Cancel"), style: .cancel))
                alert.addAction(UIAlertAction(title: String(localized: "Turn off, leave the copy"), style: .default) { [weak self] _ in
                    self?.icloud.enabled = false
                    self?.showSyncState()
                })
                alert.addAction(UIAlertAction(title: String(localized: "Turn off and delete the copy"), style: .destructive) { [weak self] _ in
                    guard let self else { return }
                    let icloud = self.icloud
                    Task { @MainActor in
                        await Task.detached { icloud.turnOffAndDelete() }.value
                        self.showMessage(String(localized: "iCloud sync is off and its copy is deleted."))
                        self.showSyncState()
                    }
                })
                topViewController()?.present(alert, animated: true)
            default:
                return false
            }
            return true

        case "reader":
            return handleReaderCommand(payload: payload, state: state)

        case "pdfSelect":
            controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(state: state, updates: [
                "r.pdf.select": true, "r.menu": false, "r.panel": NSNull(),
            ]))
            return true

        case "pdfCropSelect":
            controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(state: state, updates: [
                "r.pdf.cropSelect": true,
                "r.pdf.regionSelect": false,
                "r.menu": false,
                "r.panel": NSNull(),
            ]))
            return true

        case "pdfRegionSelect":
            controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(state: state, updates: [
                "r.pdf.regionSelect": true,
                "r.pdf.cropSelect": false,
                "r.menu": false,
                "r.panel": NSNull(),
            ]))
            return true

        case "pdfRegionClear":
            currentRegionIndex = 0
            controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(state: state, updates: [
                "r.pdf.regions": [String](),
                "r.pdf.column": 0,
                "r.pdf.panX": 0.0,
                "r.pdf.panY": 0.0,
            ]))
            persistAndSyncReaderState()
            return true

        case "pdfManualCropReset":
            controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(state: state, updates: [
                "r.pdf.cropRect": "",
                "r.pdf.cropRectOdd": "",
                "r.pdf.panX": 0.0,
                "r.pdf.panY": 0.0,
            ]))
            persistAndSyncReaderState()
            return true

        case "resetPdfAppearance":
            currentRegionIndex = 0
            PdfPageRenderer.clearAutoCropCache()
        pdfTextLayoutCache.removeAll()
        pdfTextLayoutPrefetchTask?.cancel()
            controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(state: state, updates: [
                "r.pdf.layout": "page",
                "r.pdf.zoom": "fit",
                "r.pdf.manual": 100,
                "r.pdf.spread": false,
                "r.pdf.direction": "system",
                "r.pdf.crop": "auto",
                "r.pdf.odd": false,
                "r.pdf.cropRect": "",
                "r.pdf.cropRectOdd": "",
                "r.pdf.regions": [String](),
                "r.pdf.contrast": 0,
                "r.pdf.enh": 0,
                "r.pdf.bleach": 0,
                "r.pdf.sharpen": 0,
                "r.pdf.watermark": 0,
                "r.pdf.confirmReset": NSNull(),
                "r.menu": false,
            ]))
            persistAndSyncReaderState()
            return true

        case "pdfPreview":
            let cols = Int32(payload)
            let grid = (cols == 4 || cols == 9) ? cols! : Int32(4)
            controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(state: state, updates: [
                "r.pdf.grid": grid,
                "r.pdf.previewTarget": NSNull(),
                "r.pdf.previewFocus": NSNull(),
                "r.menu": false,
            ]))
            return true

        case "pdfPreviewColumns":
            if let cols = Int32(payload), cols == 4 || cols == 9, state.i(path: "r.pdf.grid", default: 1) > 1 {
                controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(state: state, updates: ["r.pdf.grid": cols]))
            }
            return true

        case "pdfPreviewScroll":
            if let page = Int32(payload), page >= 1, page <= state.document.pages {
                controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(state: state, updates: [
                    "r.pdf.previewTarget": page,
                    "r.pdf.previewFocus": page,
                ]))
            }
            return true

        case "pdfPreviewArrived":
            if Int32(payload) == state.i(path: "r.pdf.previewTarget", default: 0) {
                controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(state: state, updates: ["r.pdf.previewTarget": NSNull()]))
            }
            return true

        case "previewJump":
            currentRegionIndex = 0
            controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(state: state, updates: ["r.pdf.grid": 1]))
            if let target = Int32(payload), target >= 1 {
                controller.reduceAction(action: "jump:\(target)")
                persistAndSyncReaderState()
            }
            return true

        case "compare":
            return handleComparisonAction(payload: payload, state: state)

        case "besidePromote":
            // The book beside takes this reader's place, alone; what was asked for is done next.
            guard let reader = besideBridge else { return true }
            let id = reader.activeBookUiId
            closeComparison(state: state)
            let next: @MainActor () -> Void = { [controller] in if !payload.isEmpty { controller.dispatch(action: payload) } }
            if id > 0 { openBook(uiId: id, then: next) } else { next() }
            return true

        case "compareTurn":
            let delta = Int32(payload) ?? 0
            changeComparisonPage(to: state.i(path: "r.compare.page", default: 1) + delta, state: state)
            return true

        case "compareJump":
            if let target = Int32(payload) {
                changeComparisonPage(to: target, state: state)
            }
            return true

        case "compareReturn":
            let prev = state.i(path: "r.compare.previous", default: 0)
            if prev > 0 {
                changeComparisonPage(to: prev, state: state)
            }
            return true

        case "compareBookmark":
            let page = state.i(path: "r.compare.page", default: 1)
            var marks = state.ints(path: "r.compare.bookmarks").map { $0.int32Value }
            if let idx = marks.firstIndex(of: page) {
                marks.remove(at: idx)
            } else {
                marks.append(page)
            }
            controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(state: state, updates: [
                "r.compare.bookmarks": marks.map { KotlinInt(value: $0) },
            ]))
            return true

        case "notebookTaken":
            // Asked before a notebook opens beside another: one a window of its own holds stays there.
            return NotebookWindowCoordinator.shared.isTaken(payload)

        case "noteBeside":
            // A book opened beside the notebook that is on screen: the book in the reader, and in
            // the side page's place this notebook, not the one the book would open by itself.
            // Asked for the book the notebook already lies over, the notebook only moves from
            // over the page to beside it.
            guard let uiId = Int32(payload), let book = bookById[uiId] else { return true }
            let besideId = state.s(path: "notes.active", default: "")
            guard !besideId.isEmpty else { return true }
            controller.flushScrapbook()
            let placeBeside: @MainActor () -> Void = { [weak self] in
                guard let self, self.activeBookUiId == uiId,
                      self.controller.currentState().s(path: "screen", default: "") == "reader" else { return }
                let opened = self.controller.currentState()
                if ["doc", "other"].contains(opened.s(path: "r.split", default: "")) { self.closeComparison(state: opened) }
                self.controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(state: self.controller.currentState(), updates: [
                    "r.split": "text",
                    "r.scrap.full": false,
                    "r.scrap.highlights": false,
                    "r.pen.on": false,
                    "r.menu": false,
                ]))
                self.refreshStudyNotebooks(preferredActiveId: besideId)
                self.openNotebookInMain(besideId, reload: false)
                // The book keeps the notebook it was opened with.
                self.defaults.set(besideId, forKey: self.bookNotebookKey(book))
            }
            let alreadyOpen = state.s(path: "screen", default: "") == "reader" && activeBookUiId == uiId
            if alreadyOpen { placeBeside() } else { openBook(uiId: uiId, then: placeBeside) }
            return true

        case "notebookOpenWindow":
            Task { @MainActor [weak self] in
                await self?.openNotebookWindowFromMain()
            }
            return true

        case "notebookShowWindow":
            let showId = state.s(path: "notes.active", default: "")
            if !showId.isEmpty { NotebookWindowCoordinator.shared.owner(showId)?.bringToFront() }
            return true

        case "notebookBringBack":
            let bringId = state.s(path: "notes.active", default: "")
            guard !bringId.isEmpty else { return true }
            Task { @MainActor in
                await NotebookWindowCoordinator.shared.bringToMain(bringId)
            }
            return true

        case "noteCreate", "noteRename", "noteTemplate", "noteCover", "noteDelete", "notePutBack", "noteRestore", "notePurge",
             "noteSelect", "noteOpen", "notesIndex", "notebookOpen",
             "noteAddEntry", "noteAddSketch", "noteEntryEdit", "noteEntryDelete", "noteEntryMove",
             "noteCiteJump", "noteReturn", "liveSave", "liveToSplit", "exportStudyNote":
            return handleNotebookAction(command: command, payload: payload, state: state)

        case "openCalibre", "calibreConnect", "calibreSearch", "calibreLoad", "calibreDownload", "calibreBack", "calibreClose":
            return handleCalibreAction(command: command, payload: payload)

        case "importDictionary", "dictionaryRemoveRequest", "dictionaryRemoveCancel", "dictionaryRemoveConfirm",
             "dictionary", "dictionarySource", "systemDictionary":
            return handleDictionaryAction(command: command, payload: payload, state: state)

        case "split":
            // A state or a shortcut saved before the drawing split was removed names the notebook.
            let requested = payload == "ink" ? "text" : payload
            let actionName = requested == payload ? action : "split:\(requested)"
            let current = state.s(path: "r.split", default: "") == "ink"
                ? "text" : state.s(path: "r.split", default: "")
            if requested == "translate" || current == "translate" {
                controller.reduceAction(action: actionName)
                if controller.currentState().s(path: "r.split", default: "") == "translate" {
                    translateCurrentPage(allowDownload: false)
                } else {
                    stopTranslation()
                }
                return true
            }
            if requested == "text" || current == "text" {
                let wasText = current == "text"
                // Asking for the notebook beside the book when a window already holds it brings
                // that window forward; this window does not turn on a second copy of the pages.
                if !wasText, let db = try? store.database() {
                    let nowMs = Int64((Date().timeIntervalSince1970 * 1000.0).rounded())
                    let targetId = ensureBookNotebookId(
                        in: db, book: bookById[activeBookUiId], state: state, nowMs: nowMs
                    )
                    if let owner = NotebookWindowCoordinator.shared.owner(targetId) {
                        owner.bringToFront()
                        return true
                    }
                }
                if wasText { controller.flushScrapbook() }
                controller.reduceAction(action: actionName)
                let isTextNow = controller.currentState().s(path: "r.split", default: "") == "text"
                if isTextNow, let db = try? store.database() {
                    let nowMs = Int64((Date().timeIntervalSince1970 * 1000.0).rounded())
                    let activeId = ensureBookNotebookId(in: db, book: bookById[activeBookUiId], state: controller.currentState(), nowMs: nowMs)
                    controller.reduceAction(action: "noteOpened:\(activeId)")
                    refreshStudyNotebooks(preferredActiveId: activeId)
                    openNotebookInMain(activeId, reload: false)
                }
                return true
            }
            return false

        case "translatePage", "translateSelection", "translateSwap", "translateLang",
             "translateDownload", "translateSelDownload", "copyTranslation",
             "translatePacks", "translatePackStop", "translateOpen":
            return handleTranslationAction(command: command, payload: payload, state: state)

        case "markSelection", "saveMark", "annotationInspect", "annotationEdit", "markToNotebook",
             "annotationGo", "annotationDelete", "annotationDeleteBatch",
             "removedRestore", "removedDismiss",
             "copySelection", "findSelection", "shareSelection", "scrapAdd", "scrapMove", "quoteOfNote", "quoteInto",
             "scrapToastBeside", "scrapToastOpen", "scrapToastUndo", "scrapToastDismiss", "dismissTool":
            return handleAnnotationAction(command: command, payload: payload, state: state)

        case "bmdel":
            guard let book = bookById[activeBookUiId], let targetPage = Int(payload) else { return true }
            let currentBms = state.ints(path: "r.bms").map { Int($0.int32Value) }
            guard currentBms.contains(targetPage) else { return true }
            let updatedBms = currentBms.filter { $0 != targetPage }.sorted()
            let places = book.bookmarkPlaces.filter { $0.key == targetPage }
            controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(state: state, updates: [
                "r.bms": updatedBms.map { KotlinInt(value: Int32($0)) },
            ]))
            persistAndSyncReaderState()
            rememberRemoved(bookId: book.id, bookmarks: [targetPage])
            removedBookmarkPlaces = places
            return true

        case "bookQuotes":
            refreshBookQuotes()
            return true

        case "bookMap", "bookMapSeek", "bookMapEntry", "bookMapReturn", "closeBookMap":
            return handleBookMapAction(command: command, payload: payload, state: state)

        case "relinkSelect":
            relinkToBook(bookKey: payload)
            return true

        case "relinkPickFile":
            let epubType = UTType(filenameExtension: "epub") ?? .data
            presentPicker(
                UIDocumentPickerViewController(
                    forOpeningContentTypes: [.pdf, epubType, .plainText, .zip, .xml, .data, .item],
                    asCopy: true
                ),
                allowsMultiple: false,
                mode: .relinkFile
            )
            return true

        case "inkGo":
            handleInkGoAction(payload: payload, state: state)
            return true

        case "inkMarks", "inkMark", "inkMarkOcr", "inkMarkAt", "inkMarkTexts":
            return handleInkMarkAction(command: command, payload: payload, state: state)

        case "lassoRect", "lassoNote", "liveOpen":
            return handleLassoAndLiveAction(command: command, payload: payload, state: state)

        case "gotoOpen":
            controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(state: state, updates: [
                "r.goto": true,
                "r.menu": false,
                "r.panel": NSNull(),
            ]))
            return true

        case "gotoClose":
            controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(state: state, updates: ["r.goto": false]))
            return true

        case "epubSeek":
            let pct = max(0, min(100, Int(payload) ?? 0))
            let total = max(1, Int(state.document.pages))
            if let positions {
                jump(toPlace: positions.place(share: Double(pct) / 100))
            } else {
                let targetPage = total <= 1 ? 1 : max(1, min(total, Int((Double(pct) / 100.0 * Double(total - 1)).rounded()) + 1))
                controller.reduceAction(action: "jump:\(targetPage)")
            }
            // A place sought on the progress rail is a jump like any other.
            rememberSeek(from: state)
            controller.reduceAction(action: "set:r.goto:false")
            controller.reduceAction(action: "set:r.menu:false")
            persistAndSyncReaderState()
            return true

        case "epubPage":
            // A typed page number names its page itself. Sent as a share of the book and read
            // back as a place on the rail, the last page typed opened the one before it.
            let total = max(1, Int(state.document.pages))
            if let place = state.placeOfScreen(page: Int32(payload) ?? 1),
               let file = place.first?.int32Value, let screen = place.second?.doubleValue, let screens = place.third?.doubleValue {
                jump(to: file + 1, target: .init(share: (screen + 0.01) / max(1, screens)))
            } else if let positions {
                jump(toPlace: positions.place(of: Int(payload) ?? 1))
            } else {
                controller.reduceAction(action: "jump:\(max(1, min(total, Int(payload) ?? 1)))")
            }
            lastSeekAt = 0
            rememberJump(from: state)
            controller.reduceAction(action: "set:r.goto:false")
            controller.reduceAction(action: "set:r.menu:false")
            persistAndSyncReaderState()
            return true

        case "openNote":
            guard let target = catalogNoteTargets[payload] else { return true }
            openBook(uiId: target.bookUiId, initialPage: target.page > 0 ? target.page : nil, location: target.location, then: { [weak self] in
                guard let self, let row = self.annotations.first(where: { "\(target.bookUiId):\($0.id)" == payload }) else { return }
                // A flowing book opens at the words the note was put on, not at the head of their chapter.
                if self.activeBookUiId == target.bookUiId, let place = self.flowTarget(of: row) {
                    self.pendingFlowTarget = (row.page, place)
                } else {
                    self.lightWords(on: Int(row.page), boxes: row.boxes)
                }
            })
            return true

        case "pdfTonePreview":
            let key = payload.split(separator: ":", maxSplits: 1, omittingEmptySubsequences: false).first.map(String.init) ?? ""
            guard ["contrast", "enh", "bleach"].contains(key) else { return true }
            let raw = payload.contains(":") ? String(payload.split(separator: ":", maxSplits: 1, omittingEmptySubsequences: false).last ?? "") : ""
            let preview: Any = Int32(raw).map { max(0, min(100, $0)) } ?? NSNull()
            controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(state: state, updates: ["r.tonePreview.\(key)": preview]))
            return true

        case "set":
            if payload.hasPrefix("r.a.enc:") {
                let enc = String(payload.dropFirst("r.a.enc:".count))
                keepTextEncoding(enc)
                controller.reduceAction(action: action)
                reloadTxtEncoding(enc)
                return true
            }
            if payload.hasPrefix("q.text:") || payload.hasPrefix("q.tab:") {
                controller.reduceAction(action: action)
                refreshLibrarySearchResults(state: controller.currentState())
                return true
            }
            if payload.hasPrefix("r.flow:") {
                controller.reduceAction(action: action)
                turnFlow(String(payload.dropFirst("r.flow:".count)))
                return true
            }
            if payload.hasPrefix("r.pdf.turn:"), let book = bookById[activeBookUiId] {
                controller.reduceAction(action: action)
                let turn = String(payload.dropFirst("r.pdf.turn:".count))
                defaults.set(turn, forKey: pdfTurnKey(book))
                currentRegionIndex = 0
                controller.reduceAction(action: "set:r.rtl:\(turn == "rtl")")
                return true
            }
            // The progress rail of a book of pages sets the page itself: that is a jump too.
            if payload.hasPrefix("r.page:") {
                controller.reduceAction(action: action)
                rememberSeek(from: state)
                return true
            }
            // A text layout setting is chosen: a book kept in its old layout follows it from here,
            // also when what is chosen is what the panel showed all along.
            if Self.choosesTextLayout(action), let book = bookById[activeBookUiId], oldTextLayout(in: state) != nil {
                defaults.set([String: Any](), forKey: oldTextLayoutKey(book))
                controller.reduceAction(action: action)
                persistAndSyncReaderState()
                return true
            }
            // An old shortcut may still name the removed drawing split; it opens the notebook.
            if payload == "r.split:ink" || payload == "r.split:text" {
                controller.reduceAction(action: action)
                if let db = try? store.database() {
                    let nowMs = Int64((Date().timeIntervalSince1970 * 1000.0).rounded())
                    let activeId = ensureBookNotebookId(
                        in: db, book: bookById[activeBookUiId], state: controller.currentState(), nowMs: nowMs
                    )
                    controller.reduceAction(action: "noteOpened:\(activeId)")
                    refreshStudyNotebooks(preferredActiveId: activeId)
                    openNotebookInMain(activeId, reload: false)
                }
                return true
            }
            return false

        case "side":
            // The same ink steps, on the page that stands beside the book; saved with the book that page is from.
            let sideBook = state.i(path: "r.compare.book", default: 0)
            if let book = bookById[sideBook], let slot = controller.editSideInk(action: payload) {
                do {
                    try store.saveInk(controller.sidePageInk(), book: book, slot: slot)
                } catch {
                    showMessage(error.localizedDescription)
                }
            }
            return true

        case "ink", "inksplit", "inkFill", "inkTextCommit", "eraseink", "erasesplit",
             "eraseInkBatch", "eraseInkCarried", "eraseInkAt", "inkCopy", "undo", "redo", "clearink":
            if let book = bookById[activeBookUiId] {
                // A screen that shows two sheets together saves each one that the action changed.
                for slot in controller.editInk(action: action) {
                    do {
                        try store.saveInk(fields: controller.sheetInkFields(sheet: slot), book: book, slot: slot)
                    } catch {
                        showMessage(error.localizedDescription)
                    }
                }
            }
            return true

        case "tts":
            controller.reduceAction(action: "tts")
            toggleSpeech()
            return true
        case "ttsHere":
            guard let source = anyTextSource, let book = bookById[activeBookUiId] else { return true }
            let text = state.s(path: "r.tool.text", default: "")
            guard !text.isEmpty else { return true }
            let page = pdfSelection?.page ?? Int(state.i(path: "r.page", default: 1))
            let offset = pdfSelection?.offset ?? Int(state.i(path: "r.tool.flowOffset", default: 0))
            let position = BookSpeaker.StartPosition(quote: text, offset: offset)
            _ = handleAnnotationAction(command: "dismissTool", payload: "", state: state)
            silenceBookBeside()
            speaker.start(source: source, page: page, pages: Int(state.document.pages),
                          title: book.title, from: position, artwork: speechArtwork(for: book))
            return true
        case "ttsPause":
            speaker.togglePause()
            listeningTap()
            return true
        case "ttsSkip":
            speaker.skip(payload == "-1" ? -1 : 1)
            listeningTap()
            return true
        case "ttsHold":
            // A long press in the single-sentence view: the reading stops and the page comes back
            // with the sentence underlined, to be chosen there for a highlight, a note or a copy.
            if !speaker.paused { speaker.togglePause() }
            UIImpactFeedbackGenerator(style: .medium).impactOccurred()
            controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(
                state: controller.currentState(), updates: ["r.ttsSingle": false]
            ))
            return true
        case "ttsSpeed":
            if let speed = Double(payload) { speaker.setSpeed(speed) }
            return true
        case "ttsSleep":
            let minutes = Int(payload) ?? 0
            speaker.setSleep(minutes)
            sleepChapter = minutes == -1 ? chapterIndex(Int(state.i(path: "r.page", default: 1))) : nil
            return true
        case "exportNotes", "exportSelectedNotes":
            handleNotesExportAction(selectedOnly: command == "exportSelectedNotes", state: state)
            return true

        case "exportInkPdf":
            handleInkPdfExportAction(state: state)
            return true

        case "openExportedFile":
            let rawPath = state.s(path: "exportedFileUri", default: "")
            controller.reduceAction(action: "set:exportedFileUri:")
            if !rawPath.isEmpty, let url = URL(string: rawPath), FileManager.default.fileExists(atPath: url.path) {
                presentShareSheet(for: url)
            }
            return true

        case "showLicenses":
            let kind = payload == "fumiha" ? "fumiha" : "thirdParty"
            controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(state: state, updates: [
                "r.tool.mode": "licenses",
                "r.tool.licenseKind": kind,
                "r.tool.text": "",
            ]))
            return true

        case "rotateScreen":
            let windowScene = topViewController()?.view.window?.windowScene
                ?? UIApplication.shared.connectedScenes.compactMap { $0 as? UIWindowScene }.first
            let isLandscape = windowScene?.interfaceOrientation.isLandscape
                ?? (UIScreen.main.bounds.width > UIScreen.main.bounds.height)
            // A PDF that holds the screen one way has a setting for it, and turning changes that.
            let held = state.s(path: "r.pdf.direction", default: "system")
            let fixed = activeOpenedDocument?.isFixedLayout == true
            if state.s(path: "screen", default: "") == "reader", fixed,
               ["portrait", "landscape"].contains(held) {
                controller.dispatch(action: "set:r.pdf.direction:\(isLandscape ? "portrait" : "landscape")")
                controller.reduceAction(action: "set:r.menu:false")
                return true
            }
            // A flowing book that is held one way is turned by its setting too, as on Android.
            let flowHeld = state.s(path: "r.direction", default: "system")
            if state.s(path: "screen", default: "") == "reader", activeOpenedDocument != nil, !fixed,
               ["portrait", "landscape"].contains(flowHeld) {
                controller.dispatch(action: "set:r.direction:\(isLandscape ? "portrait" : "landscape")")
                controller.reduceAction(action: "set:r.menu:false")
                return true
            }
            let targetOrientations: UIInterfaceOrientationMask = isLandscape ? .portrait : .landscapeRight
            windowScene?.requestGeometryUpdate(.iOS(interfaceOrientations: targetOrientations)) { _ in }
            controller.reduceAction(action: "set:r.menu:false")
            return true

        case "saveDefaultAppearance":
            persistGlobalDefaults(from: state)
            showMessage(String(localized: "Default appearance saved."))
            return true

        case "resetBookAppearance":
            if let book = bookById[activeBookUiId] {
                defaults.removeObject(forKey: bookAppearanceKey(book))
                var restored = defaultAppearanceFields()
                restored["r.scope"] = "all"
                controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(state: state, updates: restored))
                persistAndSyncReaderState()
            }
            return true

        case "savePdfFolderAppearance":
            if let book = bookById[activeBookUiId] {
                defaults.set(pdfAppearancePayload(from: state), forKey: pdfFolderKey(book))
                controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(state: state, updates: [
                    "r.pdf.folderProfile": true,
                ]))
                showMessage(String(localized: "Folder PDF appearance saved."))
            }
            return true

        case "resetPdfFolderAppearance":
            if let book = bookById[activeBookUiId] {
                defaults.removeObject(forKey: pdfFolderKey(book))
                controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(state: state, updates: [
                    "r.pdf.folderProfile": false,
                    "r.pdf.confirmReset": NSNull(),
                ]))
                persistAndSyncReaderState()
            }
            return true

        case "importFont":
            var fontTypes: [UTType] = [.font, .data]
            if let ttf = UTType(filenameExtension: "ttf") { fontTypes.insert(ttf, at: 0) }
            if let otf = UTType(filenameExtension: "otf") { fontTypes.insert(otf, at: 0) }
            presentPicker(
                UIDocumentPickerViewController(forOpeningContentTypes: fontTypes, asCopy: true),
                allowsMultiple: true,
                mode: .importFonts
            )
            return true

        case "ttsVoices":
            openVoicesSheet()
            return true
        case "ttsVoice":
            speaker.setVoice(payload)
            return true
        case "ttsName":
            let selected = payload.isEmpty ? state.s(path: "r.tool.text", default: "") : payload
            let name = FumihaIosRootKt.spokenNameCandidate(selected: selected)
            guard !name.isEmpty else { return true }
            nameFromVoices = state.s(path: "r.tool.mode", default: "") == "voices" || controller.hasOpenVoices()
            if nameFromVoices { controller.showVoices(options: nil) }
            let reading = FumihaIosRootKt.spokenNameReading(name: name, languageTag: speaker.currentLanguage, own: spokenNames) ?? name
            let isOwn = spokenNames.keys.contains { $0.caseInsensitiveCompare(name) == .orderedSame }
            controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(state: controller.currentState(), updates: [
                "r.tool.mode": "name",
                "r.tool.name": name,
                "r.tool.reading": reading,
                "r.tool.nameOwn": isOwn,
            ]))
            return true
        case "ttsNameSave":
            let name = state.s(path: "r.tool.name", default: "")
            guard !name.isEmpty else { return true }
            let reading = String(payload.trimmingCharacters(in: .whitespacesAndNewlines).prefix(120))
            spokenNames = spokenNames.filter { $0.key.caseInsensitiveCompare(name) != .orderedSame }
            if !reading.isEmpty {
                spokenNames[name] = reading
            }
            persistSpokenNames()
            speaker.spokenNames = spokenNames
            _ = handleAnnotationAction(command: "dismissTool", payload: "", state: controller.currentState())
            syncSpokenNameEntries()
            if speaker.active && !speaker.paused {
                speaker.restartCurrentSentence()
            }
            return true
        case "ttsNameTry":
            let sample = payload.trimmingCharacters(in: .whitespacesAndNewlines)
            guard !sample.isEmpty else { return true }
            controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(state: controller.currentState(), updates: [
                "r.voice.sampling": true,
            ]))
            speaker.samplePronunciation(text: sample) { [weak self] in
                guard let self else { return }
                self.controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(state: self.controller.currentState(), updates: [
                    "r.voice.sampling": false,
                ]))
            }
            return true

        case "pdfOcr":
            guard let source = pdfTextSource else {
                showMessage(String(localized: "OCR works on PDF pages only."))
                return true
            }
            controller.showOcr()
            let number = Int(state.i(path: "r.page", default: 1))
            textTask?.cancel()
            textTask = Task {
                let preview = try? await source.preview(number)
                await refreshCoverage(source, preview: preview)
            }
            return true
        case "pdfOcrScanPage":
            guard pdfTextSource != nil else {
                showMessage(String(localized: "OCR works on PDF pages only."))
                return true
            }
            let currentPage = max(1, Int(state.i(path: "r.page", default: 1)))
            controller.showOcr()
            scanPages("\(currentPage):\(currentPage):AUTO:50:false")
            return true
        case "pdfOcrStart":
            scanPages(payload)
            return true
        case "pdfOcrStop":
            stopScan = true
            controller.stopOcr()
            return true
        case "closePdfOcr":
            textTask?.cancel()
            controller.closeOcr()
            return true
        case "closePdfText":
            textTask?.cancel()
            controller.closeText()
            return true
        case "pdfTextSelect":
            guard controller.canSelectPageText() else { return true }
            controller.closeText()
            controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(state: controller.currentState(), updates: [
                "r.pdf.select": true,
                "r.menu": false,
                "r.panel": NSNull(),
            ]))
            return true
        case "pdfText", "pdfTextTurn":
            if command == "pdfTextTurn" { controller.dispatch(action: "turn:\(payload)") }
            readPageText()
            return true
        case "searchBook":
            search(state)
            return true
        case "searchHit" where state.b(path: "r.epub", default: false):
            if let index = Int(payload), flowSearchHits.indices.contains(index) {
                let hit = flowSearchHits[index]
                jump(to: hit.page, target: hit.target)
                rememberJump(from: state)
                controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(state: controller.currentState(), updates: [
                    "r.menu": false, "r.panel": NSNull(),
                ]))
                persistAndSyncReaderState()
            }
            return true

        case "bookmarkGo" where positions != nil:
            guard let number = Int(payload), let place = bookmarkTarget(number) else { return true }
            jump(to: place.page, target: place.target)
            rememberJump(from: state)
            controller.reduceAction(action: "set:r.menu:false")
            persistAndSyncReaderState()
            return true

        case "searchHit", "bookmarkGo":
            if let page = Int32(payload), page > 0, page <= state.document.pages {
                currentRegionIndex = 0
                controller.reduceAction(action: "jump:\(page)")
                controller.reduceAction(action: "set:r.menu:false")
                if command == "searchHit", let hit = pdfSearchHits[page] {
                    searchTarget = pdfTarget(on: Int(page), words: hit.words, range: hit.range)
                }
                persistAndSyncReaderState()
            }
            return true

        case "pastLastPage":
            finishBook(.forward)
            return true

        case "turn":
            let handled = turningPage(by: Int32(payload) ?? 0, state: state) { performTurn(action: action, payload: payload, state: state) }
            // Each page the reader turns brings the foot line's offer of the way back one nearer its end.
            let turned = controller.currentState()
            let offer = turned.i(path: "r.returnOffer", default: 0)
            offerBeforeTurn = offer
            saidBeforeTurn = (state.saysWereHere, settledPosition)
            if turned.i(path: "r.page", default: 1) != state.i(path: "r.page", default: 1)
                || turned.i(path: "r.turns", default: 0) != state.i(path: "r.turns", default: 0) {
                let moved = turned.movedOn()
                controller.replaceState(next: offer > 0
                    ? FumihaIosRootKt.updateFieldsInState(state: moved, updates: ["r.returnOffer": offer - 1]) : moved)
            }
            return handled

        case "unturn":
            // A page let go of before its middle falls back, and the book with it to the page it was on.
            let parts = payload.split(separator: ":")
            guard let page = parts.first.flatMap({ Int32($0) }), let delta = parts.last.flatMap({ Int32($0) }) else { return true }
            let prevBeforeUnturn = state.value(path: "r.prev")
            if case .flow = activeOpenedDocument {
                _ = performTurn(action: "turn:\(-delta)", payload: "\(-delta)", state: state)
            } else {
                currentRegionIndex = 0
                controller.reduceAction(action: "jump:\(page)")
                persistAndSyncReaderState()
            }
            var restore: [String: Any] = ["r.prev": prevBeforeUnturn ?? NSNull()]
            if offerBeforeTurn > 0 {
                restore["r.returnOffer"] = offerBeforeTurn
            }
            controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(
                state: controller.currentState(), updates: restore))
            // Fallen back, the page was not turned: what the foot line said of the place stands.
            settledPosition = saidBeforeTurn.at
            controller.replaceState(next: controller.currentState().turnTakenBack(said: saidBeforeTurn.said))
            return true

        case LongBreakKt.CHAPTER_HEAD:
            controller.dispatch(action: "jump:\(payload)")
            return true

        case "jump", "ch", "backpos", "forwardpos", "bm", "zone", "zact":
            if (command == "zone" || command == "zact") && state.pdfSpread() && activePdfDocument != nil {
                let zones = state.strings(path: "zones")
                let index = Int(payload) ?? -1
                let name = command == "zact" ? payload : (zones.indices.contains(index) ? zones[index] : "")
                if name == "next" || name == "prev" {
                    // Let the reducer consume a menu dismissal or locked touch before turning a spread.
                    let next = state.reduce(action: action)
                    if next.i(path: "r.page", default: 1) != state.i(path: "r.page", default: 1) {
                        controller.dispatch(action: name == "next" ? "turn:1" : "turn:-1")
                    } else {
                        controller.replaceState(next: next)
                    }
                    return true
                }
            }
            if command == "zone" || command == "zact", activeOpenedDocument != nil, activeHostView != nil {
                // A tap that turns the page goes the way every other turn goes: through a chapter's own
                // pages, and with the turn the reader has chosen, which a tap on a PDF went without.
                let delta = FumihaIosRootKt.pageTurnOf(state: state, action: action)
                if delta != 0 {
                    controller.dispatch(action: "turn:\(delta)")
                    return true
                }
            }
            if command == "jump" || command == "ch" { currentRegionIndex = 0 }
            controller.reduceAction(action: action)
            // The chapter being read, chosen from the contents, is gone back to its head.
            if command == "jump", case .flow = activeOpenedDocument, let page = Int32(payload),
               page == state.i(path: "r.page", default: 1) {
                pendingFlowTarget = (page, .init())
            }
            if command == "jump" || command == "ch" {
                rememberJump(from: state)
            } else if command == "backpos" {
                if let back = returnPlace, controller.currentState().i(path: "r.page", default: 0) == back.page {
                    pendingFlowTarget = (back.page, .init(offset: back.place.offset ?? -1, share: back.place.at))
                }
                forgetJump()
            }
            if controller.currentState().b(path: "r.tts", default: false) != speaker.active { toggleSpeech() }
            persistAndSyncReaderState()
            return true

        case "openingCancel":
            guard openings.isOpen else { return true }
            dropOpening()
            // A reader that stood empty under the opening has nothing to go back to.
            if state.s(path: "screen", default: "") == "reader", activeBookUiId != state.i(path: "r.book", default: 0) {
                controller.dispatch(action: "libDirect")
            }
            return true

        case "statsRetry":
            refreshReadingStats()
            return true

        case "pdfTextOffer":
            // Answered either way: the book is not asked again. The shared rule takes the card away.
            if let book = bookById[activeBookUiId] { defaults.set(true, forKey: PdfSmallType.askedKey(book.id)) }
            return false

        case "go", "back", "tabclose", "lib", "libDirect", "exitDocumentConfirm":
            // Whatever leads elsewhere gives up the book that is still being opened.
            dropOpening()
            if command == "back" && state.b(path: "r.goto", default: false) {
                controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(state: state, updates: ["r.goto": false]))
                return true
            }
            if command == "back" && (state.b(path: "r.pdf.cropSelect", default: false) || state.b(path: "r.pdf.regionSelect", default: false)) {
                controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(state: state, updates: [
                    "r.pdf.cropSelect": false,
                    "r.pdf.regionSelect": false,
                    "msg": "",
                ]))
                return true
            }
            // The page of a book that would not open has no place to keep.
            if !state.b(path: "r.err", default: false) {
                rememberPageRegions()
                persistCurrentBookPosition(from: state)
            }
            // A book finished by leaving it closes first, and is left from there.
            if finishBook(state.moveOf(action: action, next: state.reduce(action: action)), by: action) { return true }
            controller.reduceAction(action: action)
            keepTabs()
            let nextState = controller.currentState()
            if speaker.active && !nextState.b(path: "r.tts", default: false) { speaker.stop() }
            if nextState.s(path: "screen", default: "") == "stats" || nextState.s(path: "screen", default: "") == "profile" {
                refreshReadingStats()
            } else if nextState.s(path: "screen", default: "") == "search" {
                refreshLibrarySearchResults(state: nextState)
            }
            if nextState.s(path: "screen", default: "library") == "library" {
                finishReadingSession()
                closeComparison(state: nextState)
                cancelReaderTasks()
                forgetRemoved()
                updateAwakeTimer(inReader: false, state: nextState)
                activeBookUiId = 0
                activeOpenedDocument = nil
                readingPosition = nil
                refreshCatalog()
                publishWatchRemoteState()
            } else if nextState.s(path: "screen", default: "") == "reader" {
                // The state keeps the last book read after its reader is left. Only a step that
                // lands in the reader opens it: Settings reached from the library is not one.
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

    private func performTurn(action: String, payload: String, state: UiState) -> Bool {
        let delta = Int32(payload) ?? 0
        if delta != 0 && turnInsideChapter(delta: delta, state: state) { return true }
        if state.pdfSpread(), activePdfDocument != nil {
            let page = Int(state.i(path: "r.page", default: 1))
            let count = Int(state.document.pages)
            if delta > 0 && page + 1 >= count {
                finishBook(.forward)
                return true
            }
            controller.reduceAction(action: "jump:\(max(1, min(count, page + 2 * Int(delta))))")
            persistAndSyncReaderState()
            return true
        }
        if delta != 0 && stepRegionOrTurn(delta: delta, state: state) {
            persistAndSyncReaderState()
            return true
        }
        controller.reduceAction(action: action)
        if delta > 0, controller.currentState().i(path: "r.page", default: 1) == state.i(path: "r.page", default: 1) {
            finishBook(.forward)
        }
        currentRegionIndex = 0
        if controller.currentState().b(path: "r.tts", default: false) != speaker.active { toggleSpeech() }
        persistAndSyncReaderState()
        return true
    }

    /// Marks the open book finished, as the library's own switch does, if `move` is what ends it, and
    /// closes its cover over the page. `action` is what it was being left with. False where no cover closes.
    @discardableResult
    private func finishBook(_ move: LastMove, by action: String = "") -> Bool {
        guard activeOpenedDocument != nil, let book = bookById[activeBookUiId],
              BookFinishKt.bookEnds(move: move, onLastPage: controller.currentState().onLastPage(),
                                    progress: book.progress.map { KotlinInt(value: Int32($0)) }) else { return false }
        do {
            try store.database().markFinished(bookId: book.id)
        } catch {
            showMessage(error.localizedDescription)
            return false
        }
        bookById[activeBookUiId]?.progress = Int(BookFinishKt.BOOK_FINISHED)
        // Of two books side by side the first reader keeps the library.
        (besideOf ?? self).refreshCatalog()
        guard controller.finishedBookCloses() else { return false }
        speaker.stop()
        finishReadingSession()
        let language = Bundle.main.preferredLocalizations.first ?? "en"
        let day = DateFormatter()
        day.locale = Locale(identifier: language)
        day.setLocalizedDateFormatFromTemplate("dMMM")
        controller.closeFinishedBook(day: day.string(from: Date()), read: try? store.database().bookRead(bookId: book.id), by: action)
        return true
    }

    /// Lets the page that was read leave the new one the way the reader has chosen. The page is a view
    /// of the system's, which the shared turn cannot picture: a picture of it is taken here instead.
    private func turningPage(by delta: Int32, state: UiState, _ turn: () -> Bool) -> Bool {
        let style = PageTurnStyle(rawValue: state.s(path: "r.turnAnim", default: "none"))
        guard let style, delta != 0, let host = activeHostView,
              !state.b(path: "opt.reduceMotion", default: false), !UIAccessibility.isReduceMotionEnabled else { return turn() }
        if style == .curl {
            if activePdfDocument != nil { controller.preparePdfTurn() }
            host.coverPage()
        } else {
            host.holdPage()
        }
        // A page cut into regions turns from one region to the next without the page number
        // changing: that is a turn too, and the page that was read leaves it the same way.
        let regionBefore = currentRegionIndex
        let handled = turn()
        let now = controller.currentState()
        let moved = now.i(path: "r.page", default: 1) != state.i(path: "r.page", default: 1)
            || now.i(path: "r.turns", default: 0) != state.i(path: "r.turns", default: 0)
            || currentRegionIndex != regionBefore
        if style == .curl {
            // The shared code turns the sheet over once it hears that the book has turned.
            if !moved { host.uncoverPage() }
        } else if moved {
            host.letPageLeave(back: delta < 0, rightToLeft: state.b(path: "r.rtl", default: false))
        } else {
            host.dropHeldPage()
        }
        return handled
    }

    /// The screen a flowing book last showed once its place had been found.
    private var settledPosition: ReadingPosition?

    /// When the app was last left, with whatever book was open in it.
    private var leftAppAt: Date?

    /// After a long time away the open book says where reading stopped.
    private func backInApp() {
        guard let left = leftAppAt else { return }
        leftAppAt = nil
        guard activeOpenedDocument != nil, !speaker.active else { return }
        controller.replaceState(next: controller.currentState().backInApp(
            leftAt: KotlinLong(value: Int64(left.timeIntervalSince1970 * 1000)), now: Int64(Date().timeIntervalSince1970 * 1000)))
    }

    /// Opens a book where it was left, at [initialPage], or at [location], a place in the form both apps
    /// keep. A large one is read while the screen says so; [then] runs once it is open, or would not
    /// open, and never when it was given up.
    private func openBook(uiId: Int32, initialPage: Int? = nil, location: String = "", then: @escaping @MainActor () -> Void = {}) {
        lastSeekAt = 0
        // One book is never open in both readers: asked of the reader that does not hold it, the
        // side book closes and the first reader shows the book alone.
        if let first = besideOf, first.activeBookUiId == uiId {
            first.showAlone(page: initialPage, location: location)
            then()
            return
        }
        if let reader = besideBridge, reader.activeBookUiId == uiId {
            closeComparison(state: controller.currentState())
        }
        guard let book = bookById[uiId] else { return then() }
        let fileURL = store.bookFile(book)
        let resolvedFormat = BookFormat.companion.detect(name: fileURL.lastPathComponent, mime: "")
            ?? BookFormat.companion.detect(name: book.filename, mime: "")
            ?? .pdf
        let textEnc = textEncoding(of: book)
        let title = book.title
        let turn = openings.ask()
        BookLoading.start(read: {
            try BookDocumentLoader.open(url: fileURL, format: resolvedFormat, fallbackTitle: title, textEncoding: textEnc)
        }, waiting: { sayOpening(uiId) }, finished: { [weak self] outcome in
            guard let self, self.openings.take(turn) else { return }
            self.sayOpening(0)
            switch outcome {
            case let .success(opened): self.showOpened(opened, uiId: uiId, fileURL: fileURL, initialPage: initialPage, location: location)
            case let .failure(error):
                // A book that would not open has a page of its own in the reader; beside another book its half only says so.
                if self.besideOf == nil, let book = self.bookById[uiId] {
                    self.controller.replaceState(next: FumihaIosRootKt.openFailedInState(
                        state: self.controller.currentState(), bookId: uiId, filename: book.filename))
                } else {
                    self.showMessage(error.localizedDescription)
                }
            }
            then()
        })
    }

    /// Tells the screen which book is being opened; 0 for none. The state stays as it was until the
    /// book is there. A book beside another says it in its own half.
    private func sayOpening(_ uiId: Int32) {
        if besideOf == nil {
            controller.openingBook = uiId
        } else {
            controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(
                state: controller.currentState(), updates: ["r.loading": uiId > 0]
            ))
        }
    }

    /// The book being opened is not wanted any more: what is read of it is dropped when it is ready.
    private func dropOpening() {
        guard openings.isOpen else { return }
        openings.giveUp()
        sayOpening(0)
    }

    /// Puts the book that has been read into the reader.
    private func showOpened(_ read: OpenedBookDocument, uiId: Int32, fileURL: URL, initialPage: Int?, location: String) {
        guard var book = bookById[uiId] else { return }
        var opened = read
        readingPosition = nil

        if case var .flow(flow) = opened {
            flow.flow = defaults.string(forKey: flowKey(book)) ?? "auto"
            opened = .flow(flow)
        }
        rememberPageRegions()
        keepOpenDrafts()
        controller.flushScrapbook()
        finishReadingSession()
        cancelReaderTasks()
        forgetRemoved()
        PdfPageRenderer.clearAutoCropCache()
        pdfTextLayoutCache.removeAll()
        pdfTextLayoutPrefetchTask?.cancel()
        activeBookUiId = uiId
        controller.setActiveBookKey(key: book.id)
        activeOpenedDocument = opened
        if !opened.isFixedLayout { bringTextLayoutForward(of: book) }
        if case .pdf = opened {
            let pdfSrc = PDFTextSource(url: fileURL)
            pdfTextSource = pdfSrc
            anyTextSource = pdfSrc
        } else {
            pdfTextSource = nil
            anyTextSource = StaticBookTextSource { [weak self] pageNum in
                guard let self, self.activeBookUiId == uiId else { return "" }
                return self.activeOpenedDocument?.pageText(at: max(0, pageNum - 1)) ?? ""
            }
        }

        currentRegionIndex = 0
        let totalCount = max(1, opened.pageCount)
        let chapters = opened.chapters()
        let totalPages = Int32(totalCount)
        let asked = BookLocator(location)
        let askedPlace = activeFlow?.place(of: asked)
        let page = Int32(max(1, min(totalCount, askedPlace?.page ?? initialPage ?? keptPage(of: book, pages: totalCount))))
        if let asked, let askedPlace { pendingFlowTarget = (page, flowTarget(of: asked, at: askedPlace.at)) }
        let kept = book
        bringPlacesForward(of: &book, page: Int(page))
        let bookmarks = book.bookmarks.sorted().map { KotlinInt(value: Int32($0)) }
        bookById[uiId] = book
        let isFlowing = !opened.isFixedLayout
        let opening = openingReadingPosition(page: Int(page), pages: totalCount, isFlowing: isFlowing)
        readingPosition = opening

        // Before anything is saved for this opening.
        let openedAt = Int64(book.lastOpened.timeIntervalSince1970 * 1000)
        let lastRead = max(openedAt, ((try? store.database().readingPositionSavedAt(bookId: book.id)) ?? nil) ?? 0)
        book.page = Int(page)
        book.lastOpened = Date()
        // The book record takes the opening percent, the same number the menu shows; a page share
        // would read differently for a flowing chapter with several screens.
        book.progress = Self.keptProgress(of: book, reached: opening.percent)
        bookById[uiId] = book
        try? store.save(book, before: kept)
        startReadingSession(for: book.id)

        let next = FumihaIosRootKt.openBookInState(
            state: controller.currentState(),
            bookId: uiId,
            page: page,
            totalPages: totalPages,
            bookmarks: bookmarks,
            chapters: chapters,
            isReflowable: isFlowing,
            progress: KotlinInt(value: Int32(opening.percent))
        )
        let pageTurn = defaults.string(forKey: pdfTurnKey(book)) ?? "auto"
        // Tap zones, the progress rail, the turn's movement and the order of two pages follow "r.rtl";
        // the numbers shown for places in the book follow "r.pos".
        let faced = FumihaIosRootKt.updateFieldsInState(state: next, updates: [
            "r.rtl": opened.isFixedLayout ? pageTurn == "rtl" : opened.isRightToLeft,
            "r.pdf.turn": pageTurn,
            "r.flow": activeFlow?.flow ?? "auto",
            "r.flowChoice": activeFlow?.offersFlow ?? false,
            "r.bookScrapQuotes": [Any](),
            "r.bmWords": bookmarkWords(of: book),
            "r.pdf.textOffer": false,
            "r.pos": positions.map { [
                "starts": $0.starts.map { Int32($0) }, "total": Int32($0.total), "at": Int32(opening.shownNumber),
                "here": bookmarksOnScreen(opening, of: book), "far": bookmarksOnScreen(opening, of: book, secondHalf: true),
            ] as [String: Any] } ?? NSNull(),
        ].merging(paceFields(of: book)) { $1 })
        returnPlace = nil
        settledPosition = nil
        searchTarget = nil
        pdfSearchHits = [:]
        coverage = (book, ReadingCoverage(data: (try? store.database().readingCoverage(
            bookId: book.id, revision: coverageRevision(of: book))) ?? Data()))
        if opened.isFixedLayout { showCoverage(Int(page) - 1) }
        let withRegions = restoringPageRegions(for: book, in: faced)
        let withBookAppearance = restoringBookAppearance(for: book, isFixed: opened.isFixedLayout, in: withRegions)
        let withEncoding = book.format.uppercased() != "TXT" ? withBookAppearance
            : FumihaIosRootKt.updateFieldsInState(state: withBookAppearance, updates: ["r.a.enc": textEncoding(of: book)])
        controller.replaceState(next: withEncoding.comingBack(
            lastRead: KotlinLong(value: lastRead), now: Int64(Date().timeIntervalSince1970 * 1000),
            elsewhere: initialPage != nil || !location.isEmpty))
        keepTabs()
        visitedPagesByBook[book.id, default: []].insert(Int(page))
        updateAwakeTimer(inReader: true, state: controller.currentState())
        syncBookAnnotations(for: book)
        refreshBookQuotes()
        controller.applyDictionarySources(sources: dictionaryStore.sources())
        controller.openEpubInk(page: isFlowing ? EpubInkPage(bridge: self, bookId: uiId) : nil,
                               files: activeFlow.map { flow in flow.chapters.indices.map { flow.inkFile(page: $0 + 1) } } ?? [])
        do {
            try store.loadInk(book: book, into: controller)
        } catch {
            showMessage(error.localizedDescription)
        }
        restoreDrafts(of: book)
        // The removed drawing split kept its work on the book; it belongs in the notebook.
        let openedBook = book
        Task { await migrateSplitPad(book: openedBook) }
        publishWatchRemoteState()
        considerSmallType()
    }

    /// On an iPhone a PDF whose type stays small offers to cut the page's margins, over the foot of
    /// the page. The offer is made until it is answered, and never again in that book after.
    private func considerSmallType() {
        guard UIDevice.current.userInterfaceIdiom == .phone, besideOf == nil, activePdfDocument != nil,
              let book = bookById[activeBookUiId],
              !PdfSmallType.offered.contains(book.id), !defaults.bool(forKey: PdfSmallType.askedKey(book.id)) else { return }
        let state = controller.currentState()
        guard state.s(path: "screen", default: "") == "reader", state.i(path: "r.book", default: 0) == activeBookUiId,
              !state.b(path: "r.pdf.textOffer", default: false), state.s(path: "r.pdf.layout", default: "page") == "page",
              let layout = currentPdfTextLayoutOnMain(bookId: activeBookUiId, page: state.i(path: "r.page", default: 1)),
              let screen = (activeHostView?.window ?? topViewController()?.view.window)?.bounds.size,
              PdfSmallType.isSmall(layout, in: screen) else { return }
        PdfSmallType.offered.insert(book.id)
        controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(state: state, updates: ["r.pdf.textOffer": true]))
    }

    /// Puts away what is being written over the page, as its own save does, before the page goes.
    private func keepOpenDrafts() {
        controller.keepOpenDrafts()
        forgetStoredDrafts()
    }

    /// The app is left and may be ended while it is away: what is being written is put by for the book it is in.
    func storeDrafts() {
        guard let book = bookById[activeBookUiId], let drafts = controller.draftsToStore() else { return }
        let key = openDraftsKey(book)
        defaults.set(drafts, forKey: key)
        storedDraftsKey = key
    }

    /// The app is back with everything still open: what was put by is not needed.
    private func forgetStoredDrafts() {
        guard let key = storedDraftsKey else { return }
        storedDraftsKey = nil
        defaults.removeObject(forKey: key)
    }

    /// Opens again what was being written in [book] when the app was ended.
    private func restoreDrafts(of book: Book) {
        let key = openDraftsKey(book)
        guard let drafts = defaults.string(forKey: key), controller.restoreDrafts(drafts: drafts) else { return }
        defaults.removeObject(forKey: key)
        let state = controller.currentState()
        if state.liveNoteOpen() { refreshStudyNotebooks(preferredActiveId: state.s(path: "notes.active", default: "")) }
    }

    private func openDraftsKey(_ book: Book) -> String { "fumiha.reader.drafts.v1.\(book.id)" }

    /// Where the open drafts were put by while the app is away.
    private var storedDraftsKey: String?

    /// Copies what the removed drawing split kept on this book into the book's notebook: its strokes
    /// on a page of their own, and its typed note on another, once. The pad itself is left as it is.
    /// What was copied is kept in this device's settings only, never with the book: a backup or sync
    /// file holding a slot the released versions do not read could not be read at all. Another
    /// device finds the copy by the stroke ids on the notebook's synced pages.
    private func migrateSplitPad(book: Book) async {
        guard let db = try? store.database() else { return }
        let ink = (try? db.readerAttachments(bookId: book.id, kind: "ink")) ?? [:]
        let pad = ink[SplitPadMigrationKt.splitPadSlot()] ?? ""
        let padText = (try? db.readerAttachments(bookId: book.id, kind: "notebook"))?[SplitPadMigrationKt.splitPadTextSlot()] ?? ""
        guard !pad.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty ||
                !padText.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty else { return }
        let nowMs = Int64((Date().timeIntervalSince1970 * 1000.0).rounded())
        let notebookId = ensureBookNotebookId(
            in: db, book: book, state: controller.currentState(), nowMs: nowMs
        )
        let template = (try? db.studyNotebooks(binned: false))?.first { $0.id == notebookId }?.template ?? "dot"
        // A notebook open in its own window saves what it holds before the store is read.
        if let owner = NotebookWindowCoordinator.shared.owner(notebookId) {
            _ = await owner.flushAndWait()
        }
        let existing = (try? db.studyPages(notebookId: notebookId)) ?? []
        let markerKey = SplitPadMigrationKt.splitPadCopiedKey(bookId: book.id)
        let marker = defaults.string(forKey: markerKey) ?? ""
        let firstCopy = marker.isEmpty
        let screenWidth = max(1.0, UIScreen.main.bounds.width)
        let plan = SplitPadMigrationKt.planSplitPadCopy(
            existing: existing.map { SplitPadPage(page: Int32($0.page), payload: $0.payload) },
            template: template,
            padStrokesJson: pad,
            padText: padText,
            marker: marker,
            unitsPerDp: Float(1000.0 / (screenWidth / 2.0))
        )
        if !plan.pages.isEmpty {
            try? db.saveStudyPages(
                notebookId: notebookId,
                pages: plan.pages.map { (Int($0.page), $0.payload) },
                updatedAt: nowMs
            )
        }
        if !plan.marker.isEmpty && plan.marker != marker {
            defaults.set(plan.marker, forKey: markerKey)
        }
        // Later strokes from a syncing device still need the open notebook to read them again,
        // but the person is told only the first time this device moves the pad into the notebook.
        guard !plan.pages.isEmpty else { return }
        if let owner = NotebookWindowCoordinator.shared.owner(notebookId) {
            await owner.reloadFromStore()
        }
        refreshStudyNotebooks(preferredActiveId: notebookId)
        if firstCopy {
            controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(state: controller.currentState(), updates: [
                "msg": "El yazısı deftere taşındı",
            ]))
        }
    }

    private func localDayKey(for date: Date = Date()) -> String {
        let comps = Calendar.current.dateComponents([.year, .month, .day], from: date)
        return String(format: "%04d-%02d-%02d", comps.year ?? 0, comps.month ?? 0, comps.day ?? 0)
    }

    private func recordVisitedPageToday(bookId: String, page: Int, now: Date = Date()) {
        guard !bookId.isEmpty, page > 0 else { return }
        let day = localDayKey(for: now)
        var seen = Set<String>()
        if let dict = defaults.dictionary(forKey: Self.dailyPagesKey),
           (dict["day"] as? String) == day,
           let saved = dict["seen"] as? [String] {
            seen = Set(saved)
        }
        let key = "\(bookId):\(page)"
        if seen.insert(key).inserted || defaults.dictionary(forKey: Self.dailyPagesKey)?["day"] as? String != day {
            defaults.set(["day": day, "seen": Array(seen)], forKey: Self.dailyPagesKey)
        }
    }

    private func todayPagesReadCount(now: Date = Date()) -> Int {
        let day = localDayKey(for: now)
        guard let dict = defaults.dictionary(forKey: Self.dailyPagesKey),
              (dict["day"] as? String) == day else { return 0 }
        return (dict["seen"] as? [String])?.count ?? 0
    }

    func dailyReadingGoalMinutes() -> Int {
        let raw = defaults.integer(forKey: Self.dailyGoalMinutesKey)
        if raw <= 0 { return 30 }
        return min(240, max(5, raw))
    }

    func setDailyReadingGoalMinutes(_ minutes: Int) {
        let clamped = min(240, max(5, minutes))
        defaults.set(clamped, forKey: Self.dailyGoalMinutesKey)
    }

    private func readingStreakDays(from daysMillis: [Int64], activeTodayExtraMs: Int64) -> Int {
        // The common helper counts the streak, so Android and iOS agree on where a streak ends.
        Int(ProfileKt.readingStreakDays(
            daysMillis: daysMillis.map { KotlinLong(value: $0) },
            activeTodayExtraMillis: activeTodayExtraMs
        ))
    }

    func watchRemoteStatePayload() -> WatchReaderState {
        let state = controller.currentState()
        let inReader = state.s(path: "screen", default: "") == "reader"
        let page = max(1, Int(state.shownPage))
        let docPages = Int(state.shownPages)
        let bookUiId = state.i(path: "r.book", default: activeBookUiId)
        let activeBook = bookUiId > 0 ? bookById[bookUiId] : nil
        let pages = docPages > 0 ? docPages : (activeBook?.pages ?? 0)
        var title = (activeBook?.title ?? state.books.first(where: { $0.id == bookUiId })?.t ?? "")
            .trimmingCharacters(in: .whitespacesAndNewlines)
        var resolvedPage = page
        var resolvedPages = pages
        var resolvedProgress = inReader ? max(0, min(100, Int(state.i(path: "r.progress", default: 0)))) : 0

        if !inReader {
            let candidate = bookById.values.max { a, b in
                let aOpened = a.lastOpened.timeIntervalSince1970
                let bOpened = b.lastOpened.timeIntervalSince1970
                if (aOpened > 0) != (bOpened > 0) {
                    return bOpened > 0
                }
                if aOpened > 0 && bOpened > 0 && aOpened != bOpened {
                    return aOpened < bOpened
                }
                return a.added < b.added
            }
            if let recent = candidate {
                let recentTitle = recent.title.trimmingCharacters(in: .whitespacesAndNewlines)
                title = recentTitle.isEmpty ? recent.filename : recentTitle
                // An EPUB is counted in positions, as the reader and its status line count it.
                let length = defaults.integer(forKey: bookLengthKey(recent))
                let position = length > 0 ? BookLocator(recent.location)?.number : nil
                resolvedPage = max(1, position ?? recent.page)
                resolvedPages = max(0, position == nil ? recent.pages : length)
                resolvedProgress = max(0, min(100, recent.progress ?? 0))
            }
        }

        let stats = try? store.database().readingStatsSnapshot()
        let activeSessionMs: Int64 = if let startedAt = sessionStartedAt {
            max(0, Int64((Date().timeIntervalSince(startedAt) * 1000.0).rounded()))
        } else {
            0
        }
        let todayTotalMs = (stats?.todayMillis ?? 0) + activeSessionMs
        let weekTotalMs = (stats?.daysMillis.reduce(0, +) ?? 0) + activeSessionMs
        let todayMinutes = Int(todayTotalMs / 60_000)
        let weekMinutes = Int(weekTotalMs / 60_000)
        let streakDays = readingStreakDays(from: (try? store.database().readingDays()) ?? [], activeTodayExtraMs: activeSessionMs)
        let todayPages = todayPagesReadCount()
        let goalMinutes = dailyReadingGoalMinutes()

        return WatchReaderState(
            inReader: inReader,
            title: title,
            page: resolvedPage,
            pages: resolvedPages,
            progress: resolvedProgress,
            canPrev: inReader && page > 1,
            canNext: inReader && (pages <= 0 || page < pages),
            todayMinutes: todayMinutes,
            todayPages: todayPages,
            dailyGoalMinutes: goalMinutes,
            weekMinutes: weekMinutes,
            streakDays: streakDays,
            updatedAt: Date().timeIntervalSince1970
        )
    }

    @discardableResult
    func handleWatchRemoteCommand(_ command: String) -> WatchReaderState {
        var allowComplication = false
        if command.hasPrefix("setGoal:") {
            if let raw = Int(command.dropFirst("setGoal:".count)) {
                setDailyReadingGoalMinutes(raw)
                let clamped = dailyReadingGoalMinutes()
                controller.reduceAction(action: "set:opt.goal:\(clamped)")
                persistPreferences()
                allowComplication = true
            }
        } else {
            let state = controller.currentState()
            if state.s(path: "screen", default: "") == "reader" {
                switch command {
                case "next":
                    controller.dispatch(action: "turn:1")
                case "prev":
                    controller.dispatch(action: "turn:-1")
                default:
                    break
                }
            }
        }
        let latest = watchRemoteStatePayload()
        if watchRemoteEnabled {
            WatchRemoteBridge.shared.publishState(latest, allowComplicationTransfer: allowComplication)
        }
        return latest
    }

    private func publishWatchRemoteState(allowComplicationTransfer: Bool = false) {
        guard watchRemoteEnabled else { return }
        WatchRemoteBridge.shared.publishState(watchRemoteStatePayload(), allowComplicationTransfer: allowComplicationTransfer)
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
            let epubType = UTType(filenameExtension: "epub") ?? .data
            presentPicker(
                UIDocumentPickerViewController(
                    forOpeningContentTypes: [.pdf, epubType, .plainText, .zip, .xml, .data, .item],
                    asCopy: true
                ),
                allowsMultiple: true,
                mode: .importPDF
            )
            return true

        case "refresh":
            scanFolders()
            return true

        case "removeSource":
            store.forgetFolder(id: arg)
            refreshCatalog()
            return true

        case "favorite":
            if let uiId = Int32(arg), var book = bookById[uiId] {
                book.favorite.toggle()
                try? store.setFavorite(book, favorite: book.favorite)
                refreshCatalog()
            }
            return true

        case "newShelf", "newShelfWith":
            let name = arg.trimmingCharacters(in: .whitespacesAndNewlines)
            if !name.isEmpty {
                do {
                    let shelf = try store.createShelf(name: name)
                    if sub == "newShelfWith" {
                        try store.setOnShelf(bookIds: targetUiIds(in: state).compactMap { bookById[$0]?.id }, shelfId: shelf.id, on: true)
                        // Back to the list it was made from, with the new shelf ticked.
                        controller.reduceAction(action: "set:sheet:shelfpick")
                    } else {
                        controller.reduceAction(action: "sheet:")
                    }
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
                // The shelf is gone, so its sheet must go with it. Leaving it open would show the
                // shelf that took its place in the list, and a second tap would delete that one.
                controller.reduceAction(action: "set:lib.shelf:null")
                controller.reduceAction(action: "set:lib.page:0")
                controller.reduceAction(action: "sheet:")
                refreshCatalog()
            }
            return true

        case "onShelf", "offShelf":
            // The list of shelves stays open: a book can stand on several.
            if let tick = ShelvesKt.shelfTickOf(action: "\(sub):\(arg)") {
                do {
                    try store.setOnShelf(bookIds: tick.books.compactMap { bookById[$0.int32Value]?.id }, shelfId: tick.shelf, on: tick.on)
                    var next = controller.currentState().ticked(tick: tick)
                    // Books taken off a shelf stay in the library; the shelf is offered back for a while.
                    shelfUndoTask?.cancel()
                    if tick.on {
                        next = FumihaIosRootKt.updateFieldsInState(state: next, updates: ["lib.shelfUndo": NSNull()])
                    } else {
                        let name = next.shelves.first { $0.catalogId?.int64Value == tick.shelf }?.n ?? ""
                        next = FumihaIosRootKt.updateFieldsInState(state: next, updates: [
                            "lib.shelfUndo": ShelfUndo(shelf: tick.shelf, name: name, books: tick.books),
                        ])
                        shelfUndoTask = Task { @MainActor [weak self] in
                            try? await Task.sleep(for: .milliseconds(REMOVED_BOOKS_NOTICE_MS))
                            guard let self, !Task.isCancelled else { return }
                            self.controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(
                                state: self.controller.currentState(), updates: ["lib.shelfUndo": NSNull()]))
                        }
                    }
                    controller.replaceState(next: next)
                    // Taken off from a book's own menu, the menu gives the page back so the offer can be seen.
                    if !tick.on, controller.currentState().s(path: "sheet", default: "") == "book" {
                        controller.reduceAction(action: "sheet:")
                    }
                } catch {
                    showMessage(error.localizedDescription)
                }
                refreshCatalog()
            }
            return true

        case "shelfUndo":
            // The books a shelf let go of a moment ago are put back on it, each where it stood.
            guard let undo = state.shelfUndo() else { return true }
            shelfUndoTask?.cancel()
            do {
                try store.setOnShelf(bookIds: undo.books.compactMap { bookById[$0.int32Value]?.id }, shelfId: undo.shelf, on: true)
                let back = controller.currentState()
                    .ticked(tick: ShelfTick(shelf: undo.shelf, books: undo.books, on: true))
                controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(state: back, updates: ["lib.shelfUndo": NSNull()]))
            } catch {
                showMessage(error.localizedDescription)
            }
            refreshCatalog()
            return true

        case "delete":
            // The delete sheet's word for removal: the book and its own marks go for good, while
            // its notebooks and their quotes stay. The file this app keeps is removed too.
            for id in targetUiIds(in: state) {
                if let book = bookById[id] {
                    try? store.remove(book)
                }
            }
            controller.reduceAction(action: "sheet:")
            if state.b(path: "lib.select", default: false) {
                controller.reduceAction(action: "select")
            }
            refreshCatalog()
            return true

        case "remove":
            removeBooks(in: state)
            return true

        case "putBack":
            putBooksBack()
            return true

        case "hide":
            // A library that hides its books keeps them and their marks for a later bring-back, as
            // Android does. iOS removes a book for good, so the sheet's word is "delete" here.
            controller.reduceAction(action: "sheet:")
            return true

        case "exportBackup":
            Task { @MainActor [weak self] in
                guard let self else { return }
                // A notebook window's unsaved stroke goes into the backup, so it is saved first.
                await NotebookWindowCoordinator.shared.flushAll()
                do {
                    let json = try self.store.exportBackupJSON()
                    let tempURL = FileManager.default.temporaryDirectory.appendingPathComponent("Fumiha-backup.json")
                    try json.write(to: tempURL, atomically: true, encoding: .utf8)
                    self.presentPicker(
                        UIDocumentPickerViewController(forExporting: [tempURL], asCopy: true),
                        allowsMultiple: false,
                        mode: .exportBackup(tempURL)
                    )
                } catch {
                    self.showMessage(error.localizedDescription)
                }
            }
            return true

        case "restoreBackup":
            presentPicker(
                UIDocumentPickerViewController(forOpeningContentTypes: [.json, .plainText], asCopy: true),
                allowsMultiple: false,
                mode: .restoreBackup
            )
            return true

        case "nearby":
            if let uiId = Int32(arg), let book = bookById[uiId] {
                startNearbySend(book)
            }
            return true

        case "share", "external":
            if let uiId = Int32(arg), let book = bookById[uiId] {
                let url = store.bookFile(book)
                if FileManager.default.fileExists(atPath: url.path) {
                    presentShareSheet(for: url)
                }
            }
            return true

        default:
            return false
        }
    }

    private func presentShareSheet(for url: URL) {
        guard let presenter = topViewController() else { return }
        let activity = UIActivityViewController(activityItems: [url], applicationActivities: nil)
        if let popover = activity.popoverPresentationController {
            popover.sourceView = presenter.view
            popover.sourceRect = CGRect(x: presenter.view.bounds.midX, y: presenter.view.bounds.midY, width: 1, height: 1)
            popover.permittedArrowDirections = []
        }
        presenter.present(activity, animated: true)
    }

    // MARK: - Study Notebooks

    private func handleNotebookAction(command: String, payload: String, state: UiState) -> Bool {
        let nowMs = Int64((Date().timeIntervalSince1970 * 1000.0).rounded())
        guard let db = try? store.database() else { return false }

        switch command {
        case "noteCreate":
            let title = payload.trimmingCharacters(in: .whitespacesAndNewlines)
            guard !title.isEmpty else { return true }
            let id = "nb-\(UUID().uuidString.lowercased())"
            let template = state.s(path: "notes.template", default: "dot")
            let bookKey: String? = state.s(path: "screen", default: "") == "reader" ? bookById[activeBookUiId]?.id : nil
            let notebook = CatalogStudyNotebook(
                id: id,
                title: title,
                template: template,
                bookId: bookKey,
                updatedAt: nowMs,
                cover: "",
                deletedAt: 0
            )
            do {
                try db.saveStudyNotebook(notebook)
                controller.reduceAction(action: "noteSelect:\(id)")
                refreshStudyNotebooks(preferredActiveId: id)
            } catch {
                showMessage(error.localizedDescription)
            }
            return true

        case "noteRename":
            let parts = payload.split(separator: ":", maxSplits: 1, omittingEmptySubsequences: false)
            guard parts.count == 2 else { return true }
            let id = String(parts[0])
            let newTitle = String(parts[1]).trimmingCharacters(in: .whitespacesAndNewlines)
            guard !id.isEmpty, !newTitle.isEmpty else { return true }
            // A rename goes to the window that owns the notebook, so only one place writes it.
            if NotebookWindowCoordinator.shared.perform(id, .rename(title: newTitle)) { return true }
            try? db.renameStudyNotebook(id: id, title: newTitle, updatedAt: nowMs)
            refreshStudyNotebooks(preferredActiveId: id)
            return true

        case "noteTemplate":
            let tpl = payload.trimmingCharacters(in: .whitespacesAndNewlines)
            guard !tpl.isEmpty else { return true }
            let activeForTemplate = state.s(path: "notes.active", default: "")
            if !activeForTemplate.isEmpty,
               NotebookWindowCoordinator.shared.perform(activeForTemplate, .template(tpl)) {
                return true
            }
            controller.reduceAction(action: "noteTemplate:\(tpl)")
            let activeId = activeForTemplate
            if !activeId.isEmpty {
                try? db.updateStudyNotebookTemplate(id: activeId, template: tpl, updatedAt: nowMs)
                refreshStudyNotebooks(preferredActiveId: activeId)
            }
            return true

        case "noteCover":
            let parts = payload.split(separator: ":", maxSplits: 1, omittingEmptySubsequences: false)
            let targetId: String
            let cover: String
            if parts.count == 2 {
                targetId = String(parts[0])
                cover = String(parts[1])
            } else {
                targetId = state.s(path: "notes.active", default: "")
                cover = payload
            }
            guard !targetId.isEmpty else { return true }
            if NotebookWindowCoordinator.shared.perform(targetId, .cover(cover)) { return true }
            try? db.updateStudyNotebookCover(id: targetId, cover: cover, updatedAt: nowMs)
            refreshStudyNotebooks(preferredActiveId: targetId)
            return true

        case "noteDelete":
            let id = payload.isEmpty ? state.s(path: "notes.active", default: "") : payload
            guard !id.isEmpty else { return true }
            let before = controller.currentState()
            // Its window closes and drops what it held; the deleted notebook must not come back.
            NotebookWindowCoordinator.shared.notebookDeleted(id)
            if controller.scrapbookNotebookId() == id {
                controller.closeScrapbook()
            }
            let changedAt = (try? db.studyNotebooks(binned: false))?.first { $0.id == id }?.updatedAt
            try? db.softDeleteStudyNotebook(id: id, deletedAt: nowMs)
            controller.reduceAction(action: "noteDelete:\(id)")
            refreshStudyNotebooks()
            offerNotebookBack(id, changedAt: changedAt ?? nowMs, deletedAt: nowMs, before: before)
            return true

        case "notePutBack":
            putNotebookBack(db: db, now: nowMs)
            return true

        case "noteRestore":
            guard !payload.isEmpty else { return true }
            controller.replaceState(next: controller.currentState().withoutNotebookOffer(id: payload))
            try? db.restoreStudyNotebook(id: payload, updatedAt: nowMs)
            NotebookWindowCoordinator.shared.notebookRestored(payload)
            refreshStudyNotebooks(preferredActiveId: payload)
            return true

        case "notePurge":
            guard !payload.isEmpty else { return true }
            controller.replaceState(next: controller.currentState().withoutNotebookOffer(id: payload))
            NotebookWindowCoordinator.shared.notebookDeleted(payload)
            controller.forgetScrapbook(notebookId: payload)
            try? db.permanentlyDeleteStudyNotebook(id: payload)
            refreshStudyNotebooks()
            return true

        case "noteSelect", "noteOpen":
            controller.reduceAction(action: "\(command)\(payload.isEmpty ? "" : ":\(payload)")")
            refreshStudyNotebooks(preferredActiveId: payload.isEmpty ? nil : payload)
            let resolved = controller.currentState().s(path: "notes.active", default: "")
            if !resolved.isEmpty {
                // A notebook picked while a book is open becomes that book's, to open again from it.
                if state.s(path: "screen", default: "") == "reader", let book = bookById[activeBookUiId] {
                    defaults.set(resolved, forKey: bookNotebookKey(book))
                }
                openNotebookInMain(resolved, reload: false)
            }
            return true

        case "notesIndex":
            controller.flushScrapbook()
            controller.reduceAction(action: "notesIndex")
            refreshStudyNotebooks()
            return true

        case "notebookOpen":
            let activeBook = bookById[activeBookUiId]
            // The notebook that stood beside the book until now stays as it is.
            let shown = payload == "here" ? state.s(path: "notes.active", default: "") : ""
            let targetId = shown.isEmpty ? ensureBookNotebookId(in: db, book: activeBook, state: state, nowMs: nowMs) : shown
            // The notebook is in its own window: that window comes forward, rather than this book
            // being covered by a second copy of the same pages.
            if let owner = NotebookWindowCoordinator.shared.owner(targetId) {
                owner.bringToFront()
                return true
            }
            controller.reduceAction(action: "noteOpen:\(targetId)")
            refreshStudyNotebooks(preferredActiveId: targetId)
            openNotebookInMain(targetId, reload: false)
            // The book keeps the notebook it was opened with.
            if let activeBook { defaults.set(targetId, forKey: bookNotebookKey(activeBook)) }
            return true

        case "noteAddEntry":
            let parts = payload.split(separator: ":", maxSplits: 1, omittingEmptySubsequences: false)
            guard parts.count == 2 else { return true }
            let prefix = String(parts[0])
            let body = String(parts[1]).trimmingCharacters(in: .whitespacesAndNewlines)
            guard !body.isEmpty else { return true }

            let activeId = (prefix == "text" || prefix.isEmpty) ? ensureDefaultNotebookId(in: db, state: state, nowMs: nowMs) : prefix
            guard !activeId.isEmpty else { return true }

            let inReader = state.s(path: "screen", default: "") == "reader" && activeBookUiId > 0
            let book = inReader ? bookById[activeBookUiId] : nil
            let pageNum: Int? = inReader ? Int(state.i(path: "r.page", default: 1)) : nil
            let entryId = "entry-\(UUID().uuidString.lowercased())"
            let existingCount = (try? db.studyEntries(notebookId: activeId).count) ?? 0
            let entry = CatalogStudyEntry(
                id: entryId,
                notebookId: activeId,
                kind: "text",
                body: body,
                quote: "",
                bookId: book?.id,
                bookTitle: book?.title ?? "",
                page: pageNum,
                location: nil,
                inkPayload: nil,
                createdAt: nowMs,
                sortOrder: existingCount
            )
            // A text note into a notebook a window owns lands in that window's pages and state.
            if NotebookWindowCoordinator.shared.perform(activeId, .addEntry(entry, sketchInk: nil)) {
                if inReader {
                    controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(state: state, updates: [
                        "r.splitText.\(activeBookUiId)": "",
                    ]))
                }
                return true
            }
            try? db.saveStudyEntry(entry)
            if inReader {
                controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(state: state, updates: [
                    "r.splitText.\(activeBookUiId)": "",
                ]))
            }
            refreshStudyNotebooks(preferredActiveId: activeId)
            return true

        case "noteAddSketch":
            let rawInk = payload.trimmingCharacters(in: .whitespacesAndNewlines)
            guard !rawInk.isEmpty else { return true }
            let activeId = ensureDefaultNotebookId(in: db, state: state, nowMs: nowMs)
            guard !activeId.isEmpty else { return true }
            let entryId = "entry-\(UUID().uuidString.lowercased())"
            let existingCount = (try? db.studyEntries(notebookId: activeId).count) ?? 0
            let entry = CatalogStudyEntry(
                id: entryId,
                notebookId: activeId,
                kind: "sketch",
                body: "",
                quote: "",
                bookId: nil,
                bookTitle: "",
                page: nil,
                location: nil,
                inkPayload: rawInk,
                createdAt: nowMs,
                sortOrder: existingCount
            )
            if NotebookWindowCoordinator.shared.perform(activeId, .addEntry(entry, sketchInk: rawInk)) {
                return true
            }
            try? db.saveStudyEntry(entry)
            // A page of its own: writing the sketch over the first page would wipe the ink there.
            saveSketchPage(notebookId: activeId, sketchInk: rawInk, nowMs: nowMs)
            refreshStudyNotebooks(preferredActiveId: activeId)
            return true

        case "noteEntryEdit":
            let parts = payload.split(separator: ":", maxSplits: 1, omittingEmptySubsequences: false)
            guard parts.count == 2 else { return true }
            let entryId = String(parts[0])
            let newBody = String(parts[1]).trimmingCharacters(in: .whitespacesAndNewlines)
            guard !entryId.isEmpty, !newBody.isEmpty else { return true }
            if let entries = try? db.allStudyEntries(),
               let current = entries.first(where: { $0.id == entryId }) {
                let updated = CatalogStudyEntry(
                    id: current.id,
                    notebookId: current.notebookId,
                    kind: current.kind,
                    body: newBody,
                    quote: current.quote,
                    bookId: current.bookId,
                    bookTitle: current.bookTitle,
                    page: current.page,
                    location: current.location,
                    inkPayload: current.inkPayload,
                    createdAt: current.createdAt,
                    sortOrder: current.sortOrder
                )
                if NotebookWindowCoordinator.shared.perform(current.notebookId, .updateEntry(updated)) {
                    return true
                }
                try? db.saveStudyEntry(updated)
                refreshStudyNotebooks(preferredActiveId: current.notebookId)
            }
            return true

        case "noteEntryDelete":
            guard !payload.isEmpty else { return true }
            if let row = (try? db.allStudyEntries())?.first(where: { $0.id == payload }),
               NotebookWindowCoordinator.shared.perform(row.notebookId, .deleteEntry(id: payload, notebookId: row.notebookId)) {
                return true
            }
            try? db.deleteStudyEntry(id: payload)
            refreshStudyNotebooks()
            return true

        case "noteEntryMove":
            let parts = payload.split(separator: ":", maxSplits: 1, omittingEmptySubsequences: false)
            guard parts.count == 2, let delta = Int(parts[1]), delta != 0 else { return true }
            let entryId = String(parts[0])
            if let all = try? db.allStudyEntries(),
               let target = all.first(where: { $0.id == entryId }) {
                var sameNote = all.filter { $0.notebookId == target.notebookId }
                if let idx = sameNote.firstIndex(where: { $0.id == entryId }) {
                    let swapIdx = idx + delta
                    if (0..<sameNote.count).contains(swapIdx) {
                        sameNote.swapAt(idx, swapIdx)
                        if NotebookWindowCoordinator.shared.perform(
                            target.notebookId,
                            .reorderEntries(notebookId: target.notebookId, orderedIds: sameNote.map(\.id))
                        ) {
                            return true
                        }
                        try? db.reorderStudyEntries(notebookId: target.notebookId, orderedIds: sameNote.map(\.id))
                        refreshStudyNotebooks(preferredActiveId: target.notebookId)
                    }
                }
            }
            return true

        case "noteCiteJump":
            let parts = payload.split(separator: ":", maxSplits: 3, omittingEmptySubsequences: false)
            guard parts.count >= 3 else { return true }
            let noteId = String(parts[0])
            let rawBook = String(parts[1])
            let page = Int32(parts[2]) ?? 1
            let entryId = parts.count >= 4 ? String(parts[3]) : ""
            let resolvedUiId = Int32(rawBook) ?? idByBookKey[rawBook] ?? 0
            if resolvedUiId > 0, let book = bookById[resolvedUiId],
               FileManager.default.fileExists(atPath: store.bookFile(book).path) {
                openBook(uiId: resolvedUiId, then: { [weak self] in
                    guard let self, self.activeBookUiId == resolvedUiId else { return }
                    self.controller.reduceAction(action: "jump:\(page)")
                    self.persistAndSyncReaderState()
                })
            } else {
                let entryTitle = (try? db.studyEntries(notebookId: noteId))?.first(where: { $0.id == entryId })?.bookTitle ?? ""
                let bookTitle = !entryTitle.isEmpty ? entryTitle : (bookById[resolvedUiId]?.title ?? "")
                let oldKey = bookById[resolvedUiId]?.id ?? rawBook
                openRelinkDialog(PendingRelink(
                    noteId: noteId,
                    oldBookKey: oldKey,
                    oldBookTitle: bookTitle,
                    page: max(1, Int(page)),
                    entryId: entryId,
                    scrapPage: nil
                ))
                return true
            }
            let noteTitle = (try? db.studyNotebooks(binned: false))?.first(where: { $0.id == noteId })?.title ?? ""
            controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(state: controller.currentState(), updates: [
                "r.returnNote": [
                    "noteId": noteId,
                    "noteTitle": noteTitle,
                    "page": page,
                    "entryId": entryId,
                ],
            ]))
            return true

        case "noteReturn":
            let returnMap = state.value(path: "r.returnNote") as? [String: Any]
            let returnOverlay = (returnMap?["returnToOverlay"] as? NSNumber)?.boolValue ?? false
            let noteId = returnMap?["noteId"] as? String ?? ""
            let scrapPage = (returnMap?["scrapPage"] as? NSNumber)?.int32Value ?? 0
            let entryId = returnMap?["entryId"] as? String ?? ""
            if returnOverlay && !noteId.isEmpty {
                controller.requestScrapSelection(notebookId: noteId, page: scrapPage, itemId: entryId)
                controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(state: controller.currentState(), updates: [
                    "r.scrap.full": true,
                    "r.returnNote": NSNull(),
                ]))
                openNotebookInMain(noteId, reload: false)
                return true
            }
            // Gone back: the note is what is on the screen now, so nothing is left to go back to.
            controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(state: controller.currentState(), updates: [
                "r.returnNote": NSNull(),
            ]))
            controller.reduceAction(action: "go:notes")
            if !noteId.isEmpty {
                controller.requestScrapSelection(notebookId: noteId, page: scrapPage, itemId: entryId)
                controller.reduceAction(action: "noteOpen:\(noteId)")
                if !entryId.isEmpty {
                    controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(state: controller.currentState(), updates: [
                        "notes.focusEntry": entryId,
                    ]))
                }
                refreshStudyNotebooks(preferredActiveId: noteId)
                openNotebookInMain(noteId, reload: false)
            }
            return true

        case "liveSave", "liveToSplit":
            let body = state.s(path: "r.live.text", default: "").trimmingCharacters(in: .whitespacesAndNewlines)
            let quote = state.s(path: "r.live.quote", default: "").trimmingCharacters(in: .whitespacesAndNewlines)
            let inkPayload = FumihaIosRootKt.encodeLiveInkForStudy(state: state, prefix: "live")
            if !body.isEmpty || !quote.isEmpty || !inkPayload.isEmpty {
                let book = bookById[activeBookUiId]
                // The card names the notebook it saves into and lets another be picked, so the
                // note goes to that one; the book's own is only the answer when none is named.
                let chosen = state.s(path: "notes.active", default: "")
                let named = !chosen.isEmpty
                    && (try? db.studyNotebooks(binned: false).contains(where: { $0.id == chosen })) == true
                let activeId = named ? chosen : ensureBookNotebookId(in: db, book: book, state: state, nowMs: nowMs)
                let existingCount = (try? db.studyEntries(notebookId: activeId).count) ?? 0
                let entry = CatalogStudyEntry(
                    id: "entry-\(UUID().uuidString.lowercased())",
                    notebookId: activeId,
                    kind: quote.isEmpty ? "text" : "quote",
                    body: body,
                    quote: quote,
                    bookId: book?.id,
                    bookTitle: book?.title ?? "",
                    page: Int(state.i(path: "r.live.page", default: state.i(path: "r.page", default: 1))),
                    location: nil,
                    inkPayload: inkPayload.isEmpty ? nil : inkPayload,
                    createdAt: nowMs,
                    sortOrder: existingCount
                )
                if !NotebookWindowCoordinator.shared.perform(activeId, .addEntry(entry, sketchInk: nil)) {
                    try? db.saveStudyEntry(entry)
                    refreshStudyNotebooks(preferredActiveId: activeId)
                }
            }
            let currentSplit = controller.currentState().s(path: "r.split", default: "")
            let nextSplit: Any
            if command == "liveToSplit" {
                nextSplit = "text"
            } else if currentSplit.isEmpty {
                nextSplit = NSNull()
            } else {
                nextSplit = currentSplit
            }
            controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(state: controller.currentState(), updates: [
                "r.live.open": false,
                "r.live.text": "",
                "r.live.quote": "",
                "r.live.ink": [Any](),
                "r.split": nextSplit,
            ]))
            return true

        case "exportStudyNote":
            let activeId = state.s(path: "notes.active", default: "")
            guard !activeId.isEmpty else { return true }
            // A notebook window's unsaved stroke goes to the store before the file is written.
            if let owner = NotebookWindowCoordinator.shared.owner(activeId) {
                let format = exportFormat(state: state)
                Task { @MainActor [weak self] in
                    // A failed save leaves the window's stroke out of the file; say so instead.
                    guard await owner.flushAndWait() else {
                        self?.reportSaveFailure()
                        return
                    }
                    self?.exportStudyNotebook(activeId, format: format)
                }
                return true
            }
            exportStudyNotebook(activeId, format: exportFormat(state: state))
            return true

        default:
            return false
        }
    }

    private func exportFormat(state: UiState) -> String {
        let value = state.s(path: "opt.exp", default: "pdf")
        return ["pdf", "md", "txt"].contains(value) ? value : "pdf"
    }

    private var writingNotebookPdf = false

    private func exportStudyNotebook(_ activeId: String, format: String) {
        guard let db = try? store.database(),
              let notebook = ((try? db.studyNotebooks(binned: false)) ?? []).first(where: { $0.id == activeId })
        else { return }
        if format == "pdf" {
            exportStudyNotebookPdf(notebook)
            return
        }
        var exportViews = controller.currentScrapExportViews(notebookId: activeId)
        if exportViews.isEmpty, let legacy = try? db.studyEntries(notebookId: activeId) {
            exportViews = legacy.map { row in
                let strokes = UiStateKt.decodeStudyInk(raw: row.inkPayload ?? "")
                return StudyEntryView(
                    id: row.id,
                    noteId: row.notebookId,
                    kind: row.kind,
                    body: row.body,
                    quote: row.quote,
                    bookId: nil,
                    bookKey: row.bookId,
                    bookTitle: row.bookTitle,
                    page: Int32(row.page ?? 0),
                    citation: "",
                    location: row.location ?? "",
                    hasInk: !strokes.isEmpty,
                    inkStrokes: strokes
                )
            }
        }
        guard !exportViews.isEmpty else {
            showMessage(String(localized: "There is nothing in this notebook to export."))
            return
        }
        let filename = ReaderNotesExporter.studyNotebookFilename(title: notebook.title, format: format)
        let tempURL = FileManager.default.temporaryDirectory
            .appendingPathComponent("export-\(UUID().uuidString)")
            .appendingPathComponent(filename)
        do {
            try FileManager.default.createDirectory(at: tempURL.deletingLastPathComponent(), withIntermediateDirectories: true)
            try ReaderNotesExporter.writeStudyNotebookText(
                to: tempURL,
                format: format,
                title: notebook.title,
                entries: exportViews
            )
            presentPicker(
                UIDocumentPickerViewController(forExporting: [tempURL], asCopy: true),
                allowsMultiple: false,
                mode: .exportFile(tempURL.deletingLastPathComponent())
            )
        } catch {
            try? FileManager.default.removeItem(at: tempURL.deletingLastPathComponent())
            showMessage(error.localizedDescription)
        }
    }

    private func exportStudyNotebookPdf(_ notebook: CatalogStudyNotebook) {
        // A second touch while the pages are still being written asks for nothing more.
        guard !writingNotebookPdf else { return }
        guard controller.notebookHasPages(notebookId: notebook.id) else {
            showMessage(String(localized: "There is nothing in this notebook to export."))
            return
        }
        let folder = FileManager.default.temporaryDirectory.appendingPathComponent("export-\(UUID().uuidString)")
        let file = folder.appendingPathComponent(ReaderNotesExporter.studyNotebookFilename(title: notebook.title, format: "pdf"))
        do {
            try FileManager.default.createDirectory(at: folder, withIntermediateDirectories: true)
        } catch {
            showMessage(error.localizedDescription)
            return
        }
        writingNotebookPdf = true
        controller.exportNotebookPdf(notebookId: notebook.id, path: file.path) { [weak self] written in
            MainActor.assumeIsolated {
                guard let self else { return }
                self.writingNotebookPdf = false
                guard written.boolValue else {
                    try? FileManager.default.removeItem(at: folder)
                    self.showMessage(CocoaError(.fileWriteUnknown).localizedDescription)
                    return
                }
                self.presentPicker(
                    UIDocumentPickerViewController(forExporting: [file], asCopy: true),
                    allowsMultiple: false,
                    mode: .exportFile(folder)
                )
            }
        }
    }

    private func ensureDefaultNotebookId(in db: CatalogDatabase, state: UiState, nowMs: Int64) -> String {
        let active = state.s(path: "notes.active", default: "")
        if !active.isEmpty, (try? db.studyNotebooks(binned: false).contains(where: { $0.id == active })) == true {
            return active
        }
        if let first = try? db.studyNotebooks(binned: false).first {
            return first.id
        }
        let id = "nb-\(UUID().uuidString.lowercased())"
        let nb = CatalogStudyNotebook(id: id, title: "Notlar", template: state.s(path: "notes.template", default: "dot"), bookId: nil, updatedAt: nowMs, cover: "", deletedAt: 0)
        try? db.saveStudyNotebook(nb)
        return id
    }

    func ensureBookNotebookId(in db: CatalogDatabase, book: Book?, state: UiState, nowMs: Int64) -> String {
        if let there = bookNotebookId(in: db, book: book, state: state) { return there }
        let id = "nb-\(UUID().uuidString.lowercased())"
        let nb = CatalogStudyNotebook(
            id: id,
            title: book?.title ?? "Notlar",
            template: state.s(path: "notes.template", default: "dot"),
            bookId: book?.id,
            updatedAt: nowMs,
            cover: "",
            deletedAt: 0
        )
        try? db.saveStudyNotebook(nb)
        return id
    }

    /// The notebook a book writes in, if there is one yet.
    private func bookNotebookId(in db: CatalogDatabase, book: Book?, state: UiState) -> String? {
        if let book, let existing = try? db.studyNotebooks(binned: false).first(where: { $0.bookId == book.id }) {
            return existing.id
        }
        // A notebook the book used before is the book's own even when it was made on its own.
        if let book, let remembered = defaults.string(forKey: bookNotebookKey(book)),
           (try? db.studyNotebooks(binned: false).contains(where: { $0.id == remembered })) == true {
            return remembered
        }
        let active = state.s(path: "notes.active", default: "")
        if !active.isEmpty, (try? db.studyNotebooks(binned: false).contains(where: { $0.id == active })) == true {
            return active
        }
        return nil
    }

    // MARK: - Reader Layouts & Comparison

    /// A jump from contents, search or a note leaves the page it was made from, so "Go back" can
    /// return there. Turning a page is not a jump and writes nothing.
    private func rememberJump(from before: UiState) {
        let now = controller.currentState()
        let page = before.i(path: "r.page", default: 1)
        // In a flowing book a jump can stay in its chapter and still lead away from the page.
        guard now.s(path: "screen", default: "") == "reader",
              now.i(path: "r.page", default: 1) != page || pendingFlowTarget != nil else { return }
        if case .flow = activeOpenedDocument {
            // A chapter still being laid out has no place kept yet: the screen it shows is the one left.
            let shown = readingPosition.flatMap { $0.page == Int(page) ? ChapterPlace(at: $0.placeInChapter, offset: nil) : nil }
            let settled = activeHostView?.flowWebView.placeSettled ?? true
            returnPlace = (settled ? chapterPlace(page: Int(page)) : shown).map { (page, $0) }
        }
        controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(state: now.movedOn(), updates: [
            "r.prev": page,
            "r.canReturn": true,
            "r.canForward": false,
            // The foot line offers the way back until three pages are turned, by the number the page left had.
            "r.returnOffer": Int32(3),
            "r.returnPage": FumihaIosRootKt.shownPageNumber(state: before),
        ]))
    }

    /// The steps of one drag along the progress rail count as one jump: "Go back" returns to the
    /// page the drag began on, not to the step before its last.
    private func rememberSeek(from before: UiState) {
        // A step that moved nothing is no part of a drag: counted as one, it kept the next real
        // step from being remembered.
        guard pendingFlowTarget != nil ||
            controller.currentState().i(path: "r.page", default: 1) != before.i(path: "r.page", default: 1) else { return }
        let now = ProcessInfo.processInfo.systemUptime
        let sameDrag = now - lastSeekAt < Self.seekSettle
        lastSeekAt = now
        if !sameDrag { rememberJump(from: before) }
    }

    private var lastSeekAt: TimeInterval = 0
    private static let seekSettle: TimeInterval = 4

    /// "Go back" was taken, so there is nowhere else to go back to until another jump.
    private func forgetJump() {
        // A drag begun right after going back is a new jump, not more of the one just undone.
        lastSeekAt = 0
        returnPlace = nil
        let now = controller.currentState()
        guard now.b(path: "r.canReturn", default: false) else { return }
        controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(state: now, updates: [
            "r.canReturn": false,
            // No step forward is kept after going back, so the row offers none that would do nothing.
            "r.canForward": false,
        ]))
    }

    private func handleReaderCommand(payload: String, state: UiState) -> Bool {
        let sub = payload.split(separator: ":", maxSplits: 1, omittingEmptySubsequences: false).first.map(String.init) ?? payload
        let arg = payload.contains(":") ? String(payload.split(separator: ":", maxSplits: 1, omittingEmptySubsequences: false).last ?? "") : ""
        switch sub {
        case "tap":
            // A tap on a mark opens it, as on a flowing page; anywhere else it is the zone's.
            let coords = arg.split(separator: ":").dropLast().compactMap { Double($0) }
            if coords.count == 2, coords.allSatisfy(\.isFinite), let id = pdfMark(atViewPoint: coords) {
                // The mark is under the finger: its tools open clear of the line that was touched.
                let down = coords[1] / max(Double(activeHostView?.traitCollection.displayScale ?? 1), 1)
                controller.flowSelectionTop = KotlinFloat(value: Float(max(0, down - 16)))
                controller.flowSelectionBottom = KotlinFloat(value: Float(down + 16))
                _ = handleAnnotationAction(command: "annotationInspect", payload: id, state: state)
                return true
            }
            if let zone = arg.split(separator: ":").last {
                controller.dispatch(action: "zone:\(zone)")
            }
            return true

        case "adjust":
            let parts = arg.split(separator: ":")
            guard parts.count == 3, parts[0] == "start" || parts[0] == "end",
                  let x = Double(parts[1]), let y = Double(parts[2]), x.isFinite, y.isFinite,
                  state.s(path: "r.tool.mode", default: "") == "selection",
                  let host = activeHostView, let selection = pdfSelection, let document = activePdfDocument else { return true }
            let scale = max(host.traitCollection.displayScale, 1)
            let point = CGPoint(x: x / scale, y: y / scale)
            guard let hit = host.pdfPoints(from: point, to: nil), hit.page.document === document,
                  document.index(for: hit.page) + 1 == selection.page,
                  let target = selection.movingHandle(start: parts[0] == "start", to: hit.start, on: hit.page)
            else { return true }
            if host.pdfView.currentSelection != nil { host.pdfView.clearSelection() }
            presentSelection(target)
            return true

        case "select":
            selectionTask?.cancel()
            let coords = arg.split(separator: ":").compactMap { Double($0) }
            guard [2, 4].contains(coords.count), coords.allSatisfy(\.isFinite),
                  let host = activeHostView, let document = activePdfDocument else { return true }
            let scale = max(host.traitCollection.displayScale, 1)
            func point(_ i: Int) -> CGPoint {
                CGPoint(x: coords[i] / scale, y: coords[i + 1] / scale)
            }
            guard let hit = host.pdfPoints(from: point(0), to: coords.count == 4 ? point(2) : nil),
                  hit.page.document === document else { return true }
            let number = document.index(for: hit.page) + 1
            let selected: PDFSelection?
            if let end = hit.end {
                selected = hit.page.selection(from: hit.start, to: end)
            } else {
                selected = hit.page.selectionForWord(at: hit.start)
            }
            if let selected, let target = PDFTextTarget(selection: selected, on: hit.page, number: number) {
                // Compose owns this gesture. PDFKit can report a current selection without
                // drawing its tint, so use the same page overlay as for scanned text.
                if host.pdfView.currentSelection != nil { host.pdfView.clearSelection() }
                presentSelection(target)
            } else if let source = pdfTextSource {
                // An image-only PDF has no PDFKit text ranges. Use Vision, with the existing per-page cache.
                selectionTask = Task { [weak self, weak host] in
                    do {
                        let words = try await source.read(number)
                        guard !Task.isCancelled, words.recognized, let self, let host, self.activeHostView === host,
                              self.pdfTextSource === source, self.controller.currentState().i(path: "r.page", default: 0) == number,
                              let target = words.selection(on: hit.page, number: number, start: hit.start, end: hit.end)
                        else { return }
                        self.presentSelection(target)
                    } catch {
                        if !Task.isCancelled { self?.showMessage(error.localizedDescription) }
                    }
                }
            }
            return true

        case "cropRect", "customRegion":
            applyPdfDrawRect(arg, regionMode: sub == "customRegion", state: state)
            return true

        case "pan":
            let parts = arg.split(separator: ":").compactMap { Double($0) }
            if parts.count == 2, parts.allSatisfy(\.isFinite), let host = activeHostView {
                let scale = max(1, host.traitCollection.displayScale)
                host.pan(by: CGPoint(x: parts[0] / scale, y: parts[1] / scale))
            }
            return true

        default:
            return false
        }
    }

    /// The saved mark under a point of the PDF view, drawn as it is drawn: line by line.
    private func pdfMark(atViewPoint coords: [Double]) -> String? {
        guard let host = activeHostView, let document = activePdfDocument else { return nil }
        let scale = max(host.traitCollection.displayScale, 1)
        guard let hit = host.pdfPoints(from: CGPoint(x: coords[0] / scale, y: coords[1] / scale), to: nil),
              hit.page.document === document else { return nil }
        let number = document.index(for: hit.page) + 1
        let crop = hit.page.bounds(for: .cropBox)
        for row in annotations.reversed() where Int(row.page) == number {
            let pieces = row.boxes.filter { $0.count == 4 && $0.allSatisfy(\.isFinite) }.map { box in
                CGRect(x: crop.minX + box[0], y: crop.maxY - box[3], width: box[2] - box[0], height: box[3] - box[1])
            }
            // A finger is wider than a line of small type, so the mark is met a few points out.
            if PDFTextTarget.joinedByLine(pieces).contains(where: { $0.insetBy(dx: -4, dy: -4).contains(hit.start) }) {
                return row.id
            }
        }
        return nil
    }

    private func applyPdfDrawRect(_ coordsRaw: String, regionMode: Bool, state: UiState) {
        let values = coordsRaw.split(separator: ":", omittingEmptySubsequences: false).compactMap { Double($0) }
        var region: CGRect?
        if values.count == 4, values.allSatisfy(\.isFinite), values[2] > values[0], values[3] > values[1] {
            let raw = CGRect(x: values[0], y: values[1], width: values[2] - values[0], height: values[3] - values[1])
            let clipped = raw.intersection(CGRect(x: 0, y: 0, width: 1, height: 1))
            let drawing = state.b(path: regionMode ? "r.pdf.regionSelect" : "r.pdf.cropSelect", default: false)
            region = drawing ? activeHostView?.pageRegion(in: clipped) : clipped
        }
        guard let region, !region.isEmpty, region.width >= 0.05, region.height >= 0.05 else {
            controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(state: state, updates: [
                "r.pdf.cropSelect": false, "r.pdf.regionSelect": false, "msg": "",
            ]))
            return
        }
        let spec = String(format: "%.3f,%.3f,%.3f,%.3f", locale: Locale(identifier: "en_US_POSIX"),
                          region.minX, region.minY, region.maxX, region.maxY)
        currentRegionIndex = 0
        if regionMode {
            let existing = state.strings(path: "r.pdf.regions")
            let updated = Array((existing + [spec]).suffix(8))
            controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(state: state, updates: [
                "r.pdf.layout": "custom",
                "r.pdf.regions": updated,
                "r.pdf.column": 0,
                "r.pdf.regionSelect": false,
                "msg": "",
            ]))
        } else {
            let key = (state.b(path: "r.pdf.odd", default: false) && state.i(path: "r.page", default: 1) % 2 == 1)
                ? "r.pdf.cropRectOdd"
                : "r.pdf.cropRect"
            controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(state: state, updates: [
                "r.pdf.layout": "crop",
                "r.pdf.crop": "manual",
                key: spec,
                "r.pdf.cropSelect": false,
                "msg": "",
            ]))
        }
        persistAndSyncReaderState()
    }

    private func placeKey(_ book: Book) -> String { "fumiha.flow.place.v1.\(book.id)" }

    /// The book's saved page is a whole chapter. How far into it the reader was is kept beside it,
    /// as the letter its page begins at, so that it still holds when the type or the screen has changed.
    /// An EPUB's place also goes into the book's own record, for the other devices. Says whether that moved.
    private func rememberChapterPlace(_ position: ReadingPosition, offset: Int?) -> Bool {
        guard var book = bookById[activeBookUiId] else { return false }
        let at = position.placeInChapter
        var location = book.location
        if let flow = activeFlow, let place = flow.locator(page: position.page, at: at) {
            // A place that lies on the screen shown has not moved: opening a book leaves the place
            // another device kept as it is.
            let kept = flow.place(of: BookLocator(location))
            if kept.map({ !position.shows(page: $0.page, at: $0.at) }) ?? true { location = place.json }
        }
        var saved: [String: Any] = ["page": position.page, "at": at]
        if let offset { saved["offset"] = offset }
        if let location { saved["location"] = location }
        defaults.set(saved, forKey: placeKey(book))
        guard location != book.location else { return false }
        book.location = location
        bookById[activeBookUiId] = book
        return true
    }

    private func chapterPlace(page: Int) -> ChapterPlace? {
        guard let book = bookById[activeBookUiId] else { return nil }
        let saved = defaults.dictionary(forKey: placeKey(book)).flatMap { $0["page"] as? Int == page ? $0 : nil }
        // The letter kept on this device belongs to the place it was kept with, not to one reached on another.
        if let location = book.location, saved?["location"] as? String != location,
           let place = activeFlow?.place(of: BookLocator(location)) {
            return place.page == page ? ChapterPlace(at: place.at, offset: nil) : nil
        }
        guard let saved, let at = saved["at"] as? Double else { return nil }
        return ChapterPlace(at: at, offset: saved["offset"] as? Int)
    }

    private var activeFlow: FlowBook? {
        guard case let .flow(flow) = activeOpenedDocument else { return nil }
        return flow
    }

    /// The page the open book was left on. A place this app cannot read, as another format's on
    /// Android, leaves the share of the book that was read.
    private func keptPage(of book: Book, pages: Int) -> Int {
        guard let location = book.location else {
            // A MOBI book used to be cut into other chapters: the share that was read still holds.
            if book.pages != pages, let share = book.progress, activeFlow?.words != nil, let positions {
                return positions.place(share: Double(share) / 100).page
            }
            return book.page
        }
        if let place = activeFlow?.place(of: BookLocator(location)) { return place.page }
        return min(pages, Int(Double(max(0, book.progress ?? 0)) / 100 * Double(pages)) + 1)
    }

    /// Gives an EPUB's place and bookmarks, kept by chapter until now, the form both apps read.
    private func bringPlacesForward(of book: inout Book, page: Int) {
        guard let flow = activeFlow, flow.positions != nil else { return }
        if book.location == nil {
            if flow.words != nil, book.pages != flow.pageCount { book.page = page }
            let at = chapterPlace(page: book.page)?.at ?? 0
            book.location = flow.locator(page: book.page, at: at)?.json
            // The letter this device kept is still that place's.
            if let location = book.location, var saved = defaults.dictionary(forKey: placeKey(book)), saved["page"] as? Int == book.page {
                saved["location"] = location
                defaults.set(saved, forKey: placeKey(book))
            }
        }
        bringBookmarksForward(of: &book)
    }

    private func bringBookmarksForward(of book: inout Book) {
        guard let flow = activeFlow, flow.positions != nil else { return }
        let places = book.bookmarkPlaces
        for slot in book.bookmarks where places[slot] == nil || CatalogDatabase.decodePdfPage(from: places[slot]) != nil {
            guard let place = flow.locator(page: slot, at: 0), let number = place.number else { continue }
            book.bookmarks.remove(slot)
            if places[slot] != nil { book.bookmarkPlaces[slot] = nil }
            book.bookmarkPlaces[number] = book.bookmarkPlaces[number] ?? place.json
        }
        book.bookmarks.formUnion(book.bookmarkPlaces.keys)
    }

    /// Shows the open book's bookmarks as they are kept now: a sync may have brought some or taken
    /// some away. They are read here, not with the shelf, so that one put meanwhile is among them.
    private func takeKeptBookmarks() {
        guard activeOpenedDocument != nil, var book = bookById[activeBookUiId],
              let now = try? store.database().book(id: book.id) else { return }
        book.bookmarks = now.bookmarks
        book.bookmarkPlaces = now.bookmarkPlaces
        let kept = book
        bringBookmarksForward(of: &book)
        bookById[activeBookUiId] = book
        if book != kept { try? store.save(book, before: kept) }
        let state = controller.currentState()
        guard state.i(path: "r.book", default: 0) == activeBookUiId else { return }
        var updates: [String: Any] = ["r.bms": book.bookmarks.sorted().map { Int32($0) }, "r.bmWords": bookmarkWords(of: book)]
        if positions != nil, let shown = readingPosition {
            updates["r.pos.here"] = bookmarksOnScreen(shown, of: book)
            updates["r.pos.far"] = bookmarksOnScreen(shown, of: book, secondHalf: true)
        }
        controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(state: state, updates: updates))
    }

    /// Shows the open book's handwriting as it is kept now, after a sync.
    private func takeKeptInk() {
        guard activeOpenedDocument != nil, let book = bookById[activeBookUiId],
              controller.currentState().i(path: "r.book", default: 0) == activeBookUiId,
              let ink = try? store.ink(of: book) else { return }
        controller.inkReadAgain(slots: ink)
    }

    /// The page the notes of the open book are written on, for what asks it where its words are.
    private final class EpubInkPage: NSObject, FumihaIosEpubPage, @unchecked Sendable {
        private weak var bridge: FumihaIosBridge?
        private let bookId: Int32

        init(bridge: FumihaIosBridge, bookId: Int32) {
            self.bridge = bridge
            self.bookId = bookId
        }

        func ask(script: String, answer: IosPageAnswer) {
            nonisolated(unsafe) let answer = answer
            MainActor.assumeIsolated {
                guard let web = bridge?.activeHostView?.flowWebView else {
                    answer.answered(text: nil)
                    return
                }
                web.ask(script) { answer.answered(text: $0) }
            }
        }

        func saveInk(sheet: String, strokes: [[String: Any]]) {
            nonisolated(unsafe) let strokes = strokes
            MainActor.assumeIsolated {
                guard let bridge, let book = bridge.bookById[bookId] else { return }
                do {
                    try bridge.store.saveInk(fields: strokes, book: book, slot: sheet)
                } catch {
                    bridge.showMessage(error.localizedDescription)
                }
            }
        }
    }

    /// The chapter a bookmark of the open EPUB lies in and its place there; nil in other books,
    /// whose bookmarks are pages.
    private func bookmarkPlace(_ number: Int, in book: Book) -> (page: Int, at: Double)? {
        guard let flow = activeFlow, let positions = flow.positions else { return nil }
        return flow.place(of: BookLocator(book.bookmarkPlaces[number])) ?? positions.place(of: number)
    }

    /// Where a bookmark of the open EPUB leads: the words it was put on, or its place alone.
    private func bookmarkTarget(_ number: Int) -> (page: Int32, target: FlowWebReaderView.Target)? {
        guard let book = bookById[activeBookUiId], book.bookmarks.contains(number),
              let place = bookmarkPlace(number, in: book) else { return nil }
        let target = BookLocator(book.bookmarkPlaces[number]).map { flowTarget(of: $0, at: place.at, lit: false) }
        return (Int32(place.page), target ?? .init(share: place.at))
    }

    /// The bookmarks of the open EPUB that lie on the screen shown at [position]; with [secondHalf]
    /// only those in its later half, which is the second page where two stand across.
    private func bookmarksOnScreen(_ position: ReadingPosition, of book: Book, secondHalf: Bool = false) -> [Int32] {
        let start = secondHalf ? position.placeInChapter + 0.5 / Double(position.screens) - 0.0005 : 0
        return book.bookmarks.sorted().filter { number in
            bookmarkPlace(number, in: book).map { position.shows(page: $0.page, at: $0.at) && $0.at >= start } ?? false
        }.map { Int32($0) }
    }

    /// Takes the bookmarks shown into the book's record: pages, or an EPUB's positions. One already
    /// kept keeps its place; a new one in an EPUB takes the place shown.
    private func keepBookmarks(_ numbers: Set<Int>, in book: inout Book) {
        guard let flow = activeFlow, let positions = flow.positions else {
            book.bookmarks = numbers
            book.bookmarkPlaces = book.bookmarkPlaces.filter { numbers.contains($0.key) }
            return
        }
        for number in numbers.subtracting(book.bookmarkPlaces.keys) {
            var place = positions.place(of: number)
            if let shown = readingPosition, shown.shownNumber == number { place = (shown.page, shown.placeInChapter) }
            book.bookmarkPlaces[number] = flow.locator(page: place.page, at: place.at)?.json
        }
        book.bookmarkPlaces = book.bookmarkPlaces.filter { numbers.contains($0.key) }
        book.bookmarks = numbers
    }

    /// The first words of the pages [book]'s bookmarks are on, by their numbers, for those that have them.
    private func bookmarkWords(of book: Book) -> [String: String] {
        var words: [String: String] = [:]
        for (number, place) in book.bookmarkPlaces {
            let kept = BookmarkWordsKt.wordsOfBookmark(place: place)
            if !kept.isEmpty { words[String(number)] = kept }
        }
        return words
    }

    /// Bookmarks whose page was asked for its words and has none, as a scanned page.
    private var wordlessBookmarks: Set<String> = []

    /// Keeps the first words of the page in view with a bookmark on it that has none: one just put,
    /// or one from before the words were kept. A page without a bookmark costs nothing.
    private func findBookmarkWords() {
        guard let document = activeOpenedDocument, let book = bookById[activeBookUiId] else { return }
        func lacks(_ number: Int) -> Bool {
            book.bookmarks.contains(number) && BookmarkWordsKt.wordsOfBookmark(place: book.bookmarkPlaces[number]).isEmpty
                && !wordlessBookmarks.contains("\(book.id):\(number)")
        }
        guard positions != nil else {
            let state = controller.currentState()
            let page = Int(state.i(path: "r.page", default: 1))
            let shown = document.isFixedLayout && PdfRenderOptions(state: state).spread ? [page, page + 1] : [page]
            for number in shown where lacks(number) {
                keepBookmarkWords(document.pageText(at: number - 1), number: number, bookId: book.id)
            }
            return
        }
        guard let position = readingPosition, lacks(position.shownNumber),
              let place = bookmarkPlace(position.shownNumber, in: book), position.shows(page: place.page, at: place.at),
              let web = activeHostView?.flowWebView, web.placeSettled, let start = web.placeOffset else { return }
        let bookId = book.id
        web.ask("""
        (function() {
            if (!document.body) return '';
            // Letters are counted as a range counts them; a heading and the paragraph under it, or
            // two lines, are told apart, and how a word is read is left out.
            var from = \(start), to = from + 600, count = 0, block = null, words = '', node;
            var walk = document.createTreeWalker(document.body, NodeFilter.SHOW_TEXT | NodeFilter.SHOW_ELEMENT);
            while (count < to && (node = walk.nextNode())) {
                if (node.nodeType !== 3) { if (node.localName === 'br') words += ' '; continue; }
                var at = count, holder = node.parentElement;
                count += node.data.length;
                if (count <= from || holder.closest('rt,rp,script,style')) continue;
                while (holder !== document.body && /^(inline|ruby)/.test(getComputedStyle(holder).display)) holder = holder.parentElement;
                if (holder !== block) { words += ' '; block = holder; }
                words += node.data.slice(Math.max(0, from - at), to - at);
            }
            return words;
        })()
        """) { [weak self] text in
            guard let self, let text, self.readingPosition == position else { return }
            self.keepBookmarkWords(text, number: position.shownNumber, bookId: bookId)
        }
    }

    private func keepBookmarkWords(_ text: String, number: Int, bookId: String) {
        guard var book = bookById[activeBookUiId], book.id == bookId, book.bookmarks.contains(number) else { return }
        let words = BookmarkWordsKt.firstWords(text: text)
        guard !words.isEmpty else {
            wordlessBookmarks.insert("\(bookId):\(number)")
            return
        }
        let kept = book
        let place = book.bookmarkPlaces[number] ?? CatalogDatabase.encodePdfPosition(page: number)
        book.bookmarkPlaces[number] = BookmarkWordsKt.bookmarkWithWords(place: place, words: words)
        guard book != kept else { return }
        bookById[activeBookUiId] = book
        try? store.save(book, before: kept)
        controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(
            state: controller.currentState(), updates: ["r.bmWords": bookmarkWords(of: book)]))
    }

    /// The place inside a chapter a jump goes to, kept until that chapter shows.
    private var pendingFlowTarget: (page: Int32, target: FlowWebReaderView.Target)?

    /// How far into a chapter's text a letter lies, for a place whose words are no longer found.
    nonisolated static func flowShare(offset: Int, letters: Int) -> Double {
        guard offset >= 0, letters > 0 else { return 0 }
        return min(0.999, Double(offset) / Double(letters))
    }

    /// The words a mark was put on, as a place in its chapter; nil in a book of fixed pages.
    private func flowTarget(of row: CatalogAnnotationRecord) -> FlowWebReaderView.Target? {
        guard case let .flow(flow) = activeOpenedDocument, !row.quote.isEmpty else { return nil }
        let offset = (row.fields["flowOffset"] as? NSNumber)?.intValue ?? -1
        if let place = row.locator {
            return .init(quote: row.quote, offset: offset, before: place.before, after: place.after, share: place.share,
                         lit: true, still: motionIsDown)
        }
        return .init(quote: row.quote, offset: offset,
                     share: Self.flowShare(offset: offset, letters: flow.plainText(page: Int(row.page) - 1).utf16.count),
                     lit: true, still: motionIsDown)
    }

    /// The words, or the place alone, that a kept [locator] stands for in its chapter.
    private func flowTarget(of locator: BookLocator, at share: Double, lit: Bool = true) -> FlowWebReaderView.Target {
        .init(quote: locator.words, before: locator.before, after: locator.after, share: share, lit: lit, still: motionIsDown)
    }

    private var motionIsDown: Bool {
        controller.currentState().b(path: "opt.reduceMotion", default: false) || UIAccessibility.isReduceMotionEnabled
    }

    /// Lights the words in [boxes] up when their page of the open PDF is next shown. The boxes are as
    /// Android keeps them: points from the page's upper left corner.
    private func lightWords(on number: Int, boxes: [[Double]]) {
        guard let page = activePdfDocument?.page(at: number - 1) else { return }
        let crop = page.bounds(for: .cropBox)
        let bounds = boxes.filter { $0.count == 4 && $0.allSatisfy(\.isFinite) }.map { box in
            CGRect(x: crop.minX + box[0], y: crop.maxY - box[3], width: box[2] - box[0], height: box[3] - box[1]).intersection(crop)
        }
        guard !bounds.isEmpty else { return }
        waitingLight = PDFTextTarget(page: number, text: "", bounds: PDFTextTarget.joinedByLine(bounds), offset: nil)
    }

    /// The boxes a quote's [location] in a notebook keeps for a page of fixed layout.
    private func lightQuote(_ location: String, on number: Int) {
        guard let data = location.data(using: .utf8),
              let fields = try? JSONSerialization.jsonObject(with: data) as? [String: Any],
              let boxes = fields["boxes"] as? [[Double]] else { return }
        lightWords(on: number, boxes: boxes)
    }

    /// The screen a sheet of handwriting was written on, while its chapter is laid out as it was then.
    private func flowTarget(ofSheet sheet: Int32) -> FlowWebReaderView.Target? {
        guard case .flow = activeOpenedDocument, let web = activeHostView?.flowWebView else { return nil }
        let screen = UiStateKt.inkSheetScreen(sheet: sheet, layout: UiStateKt.epubInkLayout(signature: web.layoutSignature))
        return screen >= 0 ? .init(screen: Int(screen)) : nil
    }

    /// Goes to [page], and in a flowing book to the place inside that chapter.
    private func jump(to page: Int32, target: FlowWebReaderView.Target?) {
        currentRegionIndex = 0
        pendingFlowTarget = target.map { (page, $0) }
        controller.reduceAction(action: "jump:\(page)")
    }

    /// The positions of the open EPUB. They are what a place is shown as and asked for by.
    private var positions: BookPositions? {
        guard case let .flow(book) = activeOpenedDocument else { return nil }
        return book.positions
    }

    /// The place a jump was made from, for "Go back": the page alone would open its chapter at the head.
    private var returnPlace: (page: Int32, place: ChapterPlace)?

    /// Goes to a place asked for by its number or its share of the book, as a jump.
    private func jump(toPlace place: (page: Int, at: Double)) {
        jump(to: Int32(place.page), target: .init(share: place.at))
    }

    /// Every place a flowing chapter holds [query], each with the words around it.
    nonisolated static func flowHits(in text: String, query: String, limit: Int)
        -> [(target: FlowWebReaderView.Target, excerpt: String)] {
        guard !query.isEmpty else { return [] }
        var hits: [(target: FlowWebReaderView.Target, excerpt: String)] = []
        var from = text.startIndex
        while hits.count < limit, let match = text[from...].localizedStandardRange(of: query), !match.isEmpty {
            let lead = text.index(match.lowerBound, offsetBy: -48, limitedBy: text.startIndex) ?? text.startIndex
            hits.append((
                .init(quote: String(text[match]), before: String(text[lead..<match.lowerBound]),
                      after: String(text[match.upperBound...].prefix(48)),
                      share: flowShare(offset: text.utf16.distance(from: text.startIndex, to: match.lowerBound),
                                       letters: text.utf16.count),
                      marked: true),
                String(text[lead...].prefix(150)).replacingOccurrences(of: "\n", with: " ")
            ))
            from = match.upperBound
        }
        return hits
    }

    /// The places the last search found in a flowing book, in the order its list shows them.
    private var flowSearchHits: [(page: Int32, target: FlowWebReaderView.Target)] = []

    /// A chapter is one page of the book, and the web view lays it out in screens of its own.
    /// Only past its first or last screen does the book turn to the chapter beside it.
    private func turnInsideChapter(delta: Int32, state: UiState) -> Bool {
        guard case .flow = activeOpenedDocument, let web = activeHostView?.flowWebView, !web.isHidden else { return false }
        switch web.turn(by: Int(delta)) {
        case .turned:
            let now = controller.currentState()
            controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(state: now, updates: [
                "r.turns": now.i(path: "r.turns", default: 0) + delta,
            ]))
            return true
        case .waiting:
            return true
        case .edge:
            if delta < 0 && state.i(path: "r.page", default: 1) > 1 { web.opensNextChapterAtEnd = true }
            return false
        }
    }

    private func stepRegionOrTurn(delta: Int32, state: UiState) -> Bool {
        let options = PdfRenderOptions(state: state)
        guard ["columns", "comic", "custom", "split"].contains(options.layout),
              let opened = activeOpenedDocument, opened.isFixedLayout else { return false }
        let pageCount = max(1, opened.pageCount)
        let page = Int(state.i(path: "r.page", default: 1))
        let pdfPage = activePdfDocument?.page(at: max(0, min(pageCount - 1, page - 1)))
        let regions = PdfPageRenderer.regionRects(for: pdfPage, pageNumber: page, options: options)
        let candidate = currentRegionIndex + Int(delta)
        if (0..<regions.count).contains(candidate) {
            currentRegionIndex = candidate
            return true
        }
        let targetPage = Int(page) + Int(delta)
        guard (1...pageCount).contains(targetPage) else { return false }
        let nextPdfPage = activePdfDocument?.page(at: targetPage - 1)
        let nextRegions = PdfPageRenderer.regionRects(for: nextPdfPage, pageNumber: targetPage, options: options)
        currentRegionIndex = delta > 0 ? 0 : max(0, nextRegions.count - 1)
        controller.reduceAction(action: "jump:\(targetPage)")
        return true
    }

    private func handleComparisonAction(payload: String, state: UiState) -> Bool {
        switch payload {
        case "same":
            let page = state.i(path: "r.page", default: 1)
            let total = max(1, Int32(activePdfDocument?.pageCount ?? 1))
            // Open a separate reference without moving the reader, even at the end of the book.
            let reference = page < total ? page + 1 : max(1, total - 1)
            let book = bookById[activeBookUiId]
            comparisonBookUiId = activeBookUiId
            comparisonPdfDocument = activePdfDocument
            controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(state: state, updates: [
                "r.split": "doc",
                "r.menu": sidePageMenuStays(state),
                "r.pen.on": false,
                "r.compare.chapters": comparisonChapters(activePdfDocument),
                "r.compare.book": activeBookUiId,
                "r.compare.title": book?.title ?? "",
                "r.compare.page": reference,
                "r.compare.total": total,
                "r.compare.linked": false,
                "r.splitSwap": false,
                "r.compare.loading": false,
                "r.compare.error": false,
                "r.compare.previous": 0,
            ]))
            return true

        case "choose":
            closeComparison(state: state)
            controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(state: controller.currentState(), updates: [
                "r.split": "other",
                "r.menu": sidePageMenuStays(state),
                "r.pen.on": penStaysBesideAnother(state),
            ]))
            return true

        case "close":
            closeComparison(state: state)
            return true

        default:
            guard let id = Int32(payload), let book = bookById[id] else { return true }
            if id == activeBookUiId {
                return handleComparisonAction(payload: "same", state: state)
            }
            // Any book stands beside any other as a reader of its own.
            openBeside(id: id, book: book, state: state)
            return true
        }
    }

    /// Opens [book] beside the one being read, in a reader of its own.
    private func openBeside(id: Int32, book: Book, state: UiState) {
        let menu = sidePageMenuStays(state)
        let pen = penStaysBesideAnother(state)
        closeComparison(state: state)
        let reader = FumihaIosBridge(store: store, defaults: defaults, besideOf: self)
        besideBridge = reader
        controller.attachBeside(reader: reader.controller)
        controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(state: controller.currentState(), updates: [
            "r.split": "doc",
            "r.menu": menu,
            "r.pen.on": pen,
            "r.compare.reader": true,
            "r.compare.book": id,
            "r.compare.title": book.title,
        ]))
        reader.openBook(uiId: id, then: { [weak self, weak reader] in
            // What the second book opened with is its look as it found it; only what is changed on it from here is saved.
            reader?.persistPreferences()
            self?.countTouchedBookOnly()
        })
    }

    /// A page that is put beside the book for the first time closes the pen, as it changes what
    /// the pen would write on. Choosing another book for a side that already stands does not: the
    /// pen bar was opened to stay, and stays through the change.
    private func penStaysBesideAnother(_ state: UiState) -> Bool {
        state.b(path: "r.pen.on", default: false) && ["doc", "other"].contains(state.s(path: "r.split", default: ""))
    }

    /// The book this reader has open is wanted alone: the one beside it goes, and the book turns to [page].
    private func showAlone(page: Int?, location: String = "") {
        closeComparison(state: controller.currentState())
        if let asked = BookLocator(location), let place = activeFlow?.place(of: asked) {
            jump(to: Int32(place.page), target: flowTarget(of: asked, at: place.at))
            persistAndSyncReaderState()
        } else if let page {
            controller.reduceAction(action: "jump:\(page)")
            persistAndSyncReaderState()
        }
    }

    /// One voice at a time: the book beside falls silent before this one starts to be read aloud.
    private func silenceBookBeside() {
        guard let other = besideOf ?? besideBridge, other.speaker.active else { return }
        other.speaker.stop()
    }

    /// The page of this book was touched in a way only the page itself has seen. Of two books side by
    /// side the tools and the menu are drawn for the one in front, so it has to be this one.
    private func takeFront() {
        controller.takeFront()
        (besideOf ?? self).countTouchedBookOnly()
    }

    /// Of two books side by side, the one touched last is the one being read: its minutes count,
    /// and the other's wait until it is touched again.
    private func countTouchedBookOnly() {
        guard let second = besideBridge else { return }
        let secondRead = controller.besideFront
        (secondRead ? self : second).finishReadingSession()
        (secondRead ? second : self).resumeReadingSession()
    }

    private func resumeReadingSession() {
        guard sessionBookId == nil, let book = bookById[activeBookUiId],
              controller.currentState().s(path: "screen", default: "") == "reader" else { return }
        startReadingSession(for: book.id)
    }

    /// The second reader is let go: what it has to save is saved, and its book is closed.
    private func leaveBeside() {
        dropOpening()
        keepOpenDrafts()
        let state = controller.currentState()
        controller.flushScrapbook()
        rememberPageRegions()
        persistCurrentBookPosition(from: state)
        persistPreferences()
        finishReadingSession()
        if speaker.active { speaker.stop() }
        cancelReaderTasks()
    }

    private func changeComparisonPage(to requested: Int32, state: UiState) {
        let total = Int32(comparisonPdfDocument?.pageCount ?? Int(state.i(path: "r.compare.total", default: 1)))
        guard total > 0 else { return }
        let current = state.i(path: "r.compare.page", default: 1)
        let next = max(1, min(total, requested))
        guard next != current else { return }
        controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(state: state, updates: [
            "r.compare.page": next,
            "r.compare.previous": current,
        ]))
    }

    private func closeComparison(state: UiState) {
        if let reader = besideBridge {
            besideBridge = nil
            reader.leaveBeside()
            // Where the second book was left is this reader's to know too, should it open the book next.
            if let book = reader.bookById[reader.activeBookUiId] { bookById[reader.activeBookUiId] = book }
            controller.attachBeside(reader: nil)
            resumeReadingSession()
        }
        comparisonBookUiId = 0
        comparisonPdfDocument = nil
        if ["doc", "other"].contains(state.s(path: "r.split", default: "")) {
            controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(state: state, updates: [
                "r.split": NSNull(),
                "r.compare": NSNull(),
            ]))
        }
    }

    // MARK: - Reading Sessions & Preferences

    /// What has been read of the open book, and the book it is of.
    private var coverage: (book: Book, seen: ReadingCoverage)?

    private func coverageRevision(of book: Book) -> String { "\(book.format):\(book.size):\(book.modified)" }

    private func showCoverage(_ slot: Int) {
        if coverage?.seen.show(slot, now: ProcessInfo.processInfo.systemUptime) == true { keepCoverage() }
    }

    private func restCoverage() {
        if coverage?.seen.rest(now: ProcessInfo.processInfo.systemUptime) == true { keepCoverage() }
    }

    private func keepCoverage() {
        guard let coverage else { return }
        try? store.database().saveReadingCoverage(
            bookId: coverage.book.id, revision: coverageRevision(of: coverage.book), visited: coverage.seen.data
        )
    }

    /// The pace is taken once, as the book opens, as on Android.
    private func paceFields(of book: Book) -> [String: Any] {
        if let positions { defaults.set(positions.total, forKey: bookLengthKey(book)) }
        let pace = pace(of: book)
        return ["r.paceMs": pace.map { $0.millis as Any } ?? NSNull(), "r.paceGuess": pace?.guess ?? false]
    }

    private func bookLengthKey(_ book: Book) -> String { "fumiha.book.length.v1.\(book.id)" }

    /// How long the whole of [book] takes this reader, and whether that is still mostly a guess.
    /// Nil for a comic, and for a flowing book whose length is not known.
    private func pace(of book: Book) -> BookPace? {
        guard let db = try? store.database() else { return nil }
        let flowing = book.format == BookFormat.epub.name
        guard flowing || book.format == BookFormat.pdf.name || book.format == BookFormat.djvu.name else { return nil }
        let units = flowing ? defaults.integer(forKey: bookLengthKey(book)) : book.pages
        guard units > 0 else { return nil }
        let seen = ReadingCoverage(data: (try? db.readingCoverage(bookId: book.id, revision: coverageRevision(of: book))) ?? Data())
        return FumihaIosRootKt.paceOfBook(
            readMillis: (try? db.readingMillis(bookId: book.id)) ?? 0,
            visited: seen.visited.map { KotlinInt(value: Int32($0)) },
            slots: Int32(flowing ? ReadingCoverage.flowSlots : units),
            units: Int32(units),
            usual: flowing ? ReadingPaceKt.POSITION_READING_MILLIS : ReadingPaceKt.PAGE_READING_MILLIS
        )
    }

    private func startReadingSession(for bookId: String) {
        sessionBookId = bookId
        sessionStartedAt = Date()
    }

    private func finishReadingSession() {
        restCoverage()
        guard let bookId = sessionBookId, let startedAt = sessionStartedAt else { return }
        sessionBookId = nil
        sessionStartedAt = nil
        let now = Date()
        let durationMs = Int64((now.timeIntervalSince(startedAt) * 1000.0).rounded())
        guard durationMs >= 3_000 else { return }
        let startedMs = Int64((startedAt.timeIntervalSince1970 * 1000.0).rounded())
        try? store.database().recordReadingSession(bookId: bookId, started: startedMs, duration: durationMs)
        publishWatchRemoteState(allowComplicationTransfer: true)
    }

    private func restorePreferences() {
        bringTextLayoutForward()
        var saved = defaults.dictionary(forKey: Self.prefsStorageKey) ?? [:]
        if saved["r.turnAnim"] == nil {
            saved["r.turnAnim"] = PageTurnStyle.first(settings: saved, phone: UIDevice.current.userInterfaceIdiom == .phone)
            defaults.set(saved, forKey: Self.prefsStorageKey)
        }
        var updates: [String: Any] = TextLayoutChoice.standard.fields
        updates["opt.awake"] = true
        updates["opt.sleep"] = Self.defaultSleepMinutes
        // Where the menu is, said on the foot line until the menu has been opened once.
        updates["r.menuHint"] = true
        // One who has never had settings here starts as every phone does; whoever has keeps the page as it was.
        if saved["r.f.margin"] == nil { updates.merge(Self.startingMargins) { $1 } }
        for (key, value) in saved {
            if key.hasPrefix("r.customThemes."), let rawJson = value as? String,
               let data = rawJson.data(using: .utf8),
               let obj = try? JSONSerialization.jsonObject(with: data) as? [String: Any] {
                let slot = String(key.dropFirst("r.customThemes.".count))
                let defaultName = slot == "0" ? "Özel 1" : "Özel 2"
                let name = (obj["name"] as? String)?.trimmingCharacters(in: .whitespacesAndNewlines)
                updates["r.customThemes.\(slot).name"] = (name?.isEmpty == false) ? name! : defaultName
                updates["r.customThemes.\(slot).saved"] = (obj["saved"] as? Bool) ?? false
                if let valsObj = obj["values"] as? [String: Any] {
                    updates["r.customThemes.\(slot).values"] = valsObj
                }
                continue
            }
            // A wall clock time does not fit an Int; its last digits are what a merge compares.
            if key == "profile.updatedAt", let stamp = value as? NSNumber {
                updates[key] = stamp.int64Value
                continue
            }
            if let numVal = value as? NSNumber {
                if CFBooleanGetTypeID() == CFGetTypeID(numVal) {
                    updates[key] = numVal.boolValue
                } else if numVal.doubleValue.rounded() == numVal.doubleValue {
                    updates[key] = numVal.int32Value
                } else {
                    updates[key] = numVal.doubleValue
                }
            } else if let strVal = value as? String {
                // It used to name the side the pages turn to, which nothing could set.
                updates[key] = key == "r.pdf.direction" && ["ltr", "rtl"].contains(strVal) ? "system" : strVal
            } else if let arrVal = value as? [String] {
                updates[key] = arrVal
            }
        }
        if let goalObj = saved["opt.goal"] as? NSNumber {
            let clamped = min(240, max(5, goalObj.intValue))
            setDailyReadingGoalMinutes(clamped)
            updates["opt.goal"] = Int32(clamped)
        } else if defaults.integer(forKey: Self.dailyGoalMinutesKey) > 0 {
            updates["opt.goal"] = Int32(dailyReadingGoalMinutes())
        }
        if !updates.isEmpty {
            controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(state: controller.currentState(), updates: updates))
        }
    }

    private func regionKey(_ book: Book) -> String { "fumiha.pdf.regions.v1.\(book.id)" }

    /// A drawing belongs to one document, including its optional alternate crop for odd pages.
    private func rememberPageRegions() {
        let state = controller.currentState()
        guard state.i(path: "r.book", default: 0) == activeBookUiId,
              let book = bookById[activeBookUiId], activeOpenedDocument?.isFixedLayout == true else { return }
        let key = regionKey(book)
        let options = PdfRenderOptions(state: state)
        if options.regions.isEmpty && options.cropRect.isEmpty && options.cropRectOdd.isEmpty {
            if defaults.object(forKey: key) != nil { defaults.removeObject(forKey: key) }
            return
        }
        let profile: [String: Any] = [
            "r.pdf.layout": options.layout, "r.pdf.crop": options.cropMode, "r.pdf.odd": options.cropOdd,
            "r.pdf.cropRect": options.cropRect, "r.pdf.cropRectOdd": options.cropRectOdd,
            "r.pdf.regions": options.regions,
        ]
        if (defaults.dictionary(forKey: key) as NSDictionary?)?.isEqual(to: profile) != true {
            defaults.set(profile, forKey: key)
        }
    }

    private func restoringPageRegions(for book: Book, in state: UiState) -> UiState {
        let saved = defaults.dictionary(forKey: regionKey(book))
        var layout = state.s(path: "r.pdf.layout", default: "page")
        let mode = state.s(path: "r.pdf.crop", default: "auto")
        if layout == "custom" || (layout == "crop" && mode == "manual") { layout = "page" }
        if let own = saved?["r.pdf.layout"] as? String { layout = own }
        // An earlier build offered to set a PDF's words anew, which this app cannot do.
        if layout == "reflow" { layout = "page" }
        let values: [String: Any] = [
            "r.pdf.layout": layout,
            "r.pdf.crop": saved?["r.pdf.crop"] as? String ?? "auto",
            "r.pdf.odd": saved?["r.pdf.odd"] as? Bool ?? false,
            "r.pdf.cropRect": saved?["r.pdf.cropRect"] as? String ?? "",
            "r.pdf.cropRectOdd": saved?["r.pdf.cropRectOdd"] as? String ?? "",
            "r.pdf.regions": saved?["r.pdf.regions"] as? [String] ?? [],
            "r.pdf.cropSelect": false, "r.pdf.regionSelect": false, "r.pdf.column": Int32(0),
        ]
        return FumihaIosRootKt.updateFieldsInState(state: state, updates: values)
    }

    func persistPreferences() {
        rememberPageRegions()
        rememberBookAppearanceIfScoped()
        if let first = besideOf {
            // The second reader's state is a copy taken when its book opened: what the two share,
            // and what belongs to the window, is the first reader's to save. Only the look chosen
            // on this book for every book is handed on.
            shareChangedLook(with: first)
            return
        }
        let state = controller.currentState()
        updateAwakeTimer(inReader: state.s(path: "screen", default: "") == "reader", state: state)
        let stateGoal = min(240, max(5, Int(state.i(path: "opt.goal", default: Int32(dailyReadingGoalMinutes())))))
        if stateGoal != dailyReadingGoalMinutes() {
            setDailyReadingGoalMinutes(stateGoal)
            publishWatchRemoteState(allowComplicationTransfer: true)
        }
        var payload: [String: Any] = [
            "hand": state.s(path: "hand", default: "right"),
            // The profile is the reader's own and stays on this device until sync carries it.
            "profile.name": state.s(path: "profile.name", default: ""),
            "profile.bio": state.s(path: "profile.bio", default: ""),
            "profile.genres": state.strings(path: "profile.genres"),
            "profile.current": state.s(path: "profile.current", default: ""),
            "profile.accent": state.s(path: "profile.accent", default: "amber"),
            "profile.photo": state.s(path: "profile.photo", default: ""),
            "profile.photoRev": Int(state.i(path: "profile.photoRev", default: 0)),
            "profile.updatedAt": state.l(path: "profile.updatedAt", default: 0),
            "profile.photoRemoved": state.b(path: "profile.photoRemoved", default: false),
            "labels": state.b(path: "labels", default: false),
            "lib.view": state.s(path: "lib.view", default: "cover"),
            "lib.sort": state.s(path: "lib.sort", default: "recent"),
            "lib.asc": state.b(path: "lib.asc", default: false),
            "lib.elsewhereHidden": state.b(path: "lib.elsewhereHidden", default: false),
            "notes.sort": state.s(path: "notes.sort", default: "recent"),
            "notes.opened": state.s(path: "notes.opened", default: ""),
            "notes.day": state.s(path: "notes.day", default: ""),
            "opt.awake": state.b(path: "opt.awake", default: true),
            "opt.autoScan": state.b(path: "opt.autoScan", default: true),
            "opt.reduceMotion": state.b(path: "opt.reduceMotion", default: false),
            "r.turnAnim": state.s(path: "r.turnAnim", default: "none"),
            "opt.sleep": Int(state.i(path: "opt.sleep", default: Self.defaultSleepMinutes)),
            "opt.goal": stateGoal,
            "opt.sentence": state.b(path: "opt.sentence", default: true),
            "opt.exp": state.s(path: "opt.exp", default: "pdf"),
            "opt.expFolder": state.s(path: "opt.expFolder", default: "ask"),
            "opt.expChapter": state.b(path: "opt.expChapter", default: true),
            "opt.expTime": state.b(path: "opt.expTime", default: true),
            "opt.expPage": state.b(path: "opt.expPage", default: true),
            "r.bg": state.s(path: "r.bg", default: "doc"),
            "r.bgBeforeNight": state.s(path: "r.bgBeforeNight", default: "doc"),
            "r.night": state.b(path: "r.night", default: false),
            "r.hlc": Int(state.i(path: "r.hlc", default: 0)),
            "r.status": state.b(path: "r.status", default: true),
            "r.statusClock": state.b(path: "r.statusClock", default: false),
            "r.menuHint": state.b(path: "r.menuHint", default: true),
            "r.adv": state.b(path: "r.adv", default: false),
            "r.f.size": state.n(path: "r.f.size", default: 19.0),
            "r.f.family": state.s(path: "r.f.family", default: "serif"),
            "r.f.weight": state.n(path: "r.f.weight", default: 400.0),
            "r.f.line": state.n(path: "r.f.line", default: 1.55),
            "r.f.margin": state.n(path: "r.f.margin", default: 56.0),
            "r.f.marginTop": state.n(path: "r.f.marginTop", default: 28.0),
            "r.f.marginBottom": state.n(path: "r.f.marginBottom", default: 28.0),
            "r.f.customPath": state.s(path: "r.f.customPath", default: ""),
            "r.f.customName": state.s(path: "r.f.customName", default: ""),
            "r.f.customFaces": state.s(path: "r.f.customFaces", default: ""),
            // What the open book is read as is its own; this is for the books nothing was chosen for.
            "r.a.enc": textEncodingForAll,
            "r.pdf.layout": state.s(path: "r.pdf.layout", default: "page"),
            "r.pdf.zoom": state.s(path: "r.pdf.zoom", default: "fit"),
            "r.pdf.manual": Int(state.i(path: "r.pdf.manual", default: 100)),
            "r.pdf.spread": state.b(path: "r.pdf.spread", default: false),
            "r.pdf.direction": state.s(path: "r.pdf.direction", default: "system"),
            // The way the screen is held for a flowing book; a book of fixed pages keeps its own above.
            "r.direction": state.s(path: "r.direction", default: "system"),
            "r.pdf.splitRtl": state.b(path: "r.pdf.splitRtl", default: false),
            "r.pdf.crop": state.s(path: "r.pdf.crop", default: "auto"),
            "r.pdf.odd": state.b(path: "r.pdf.odd", default: false),
            "r.pdf.enh": Int(state.i(path: "r.pdf.enh", default: 0)),
            "r.pdf.bleach": Int(state.i(path: "r.pdf.bleach", default: 0)),
            "r.pdf.sharpen": Int(state.i(path: "r.pdf.sharpen", default: 0)),
            "r.pdf.watermark": Int(state.i(path: "r.pdf.watermark", default: 0)),
            "r.pdf.contrast": Int(state.i(path: "r.pdf.contrast", default: 0)),
            "r.quick": state.b(path: "r.quick", default: false),
            "r.qb": state.strings(path: "r.qb"),
            "r.qbStyle": state.s(path: "r.qbStyle", default: "v"),
            "r.qbSize": Int(state.i(path: "r.qbSize", default: 100)),
            "r.splitRatio": state.s(path: "r.splitRatio", default: "50"),
            "r.splitSwap": state.b(path: "r.splitSwap", default: false),
            "r.splitStyle": state.s(path: "r.splitStyle", default: "h"),
            "r.splitForm": state.s(path: "r.splitForm", default: ""),
            // The next run begins with a pen in hand, as on Android, not with a shape or the fill.
            "r.pen.tool": ["shapes", "fill"].contains(state.s(path: "r.pen.tool", default: "pen"))
                ? "pen" : state.s(path: "r.pen.tool", default: "pen"),
            "r.pen.w": Int(state.i(path: "r.pen.w", default: 3)),
            "r.pen.color": state.s(path: "r.pen.color", default: "#1E1D1B"),
            "r.pen.erase": state.s(path: "r.pen.erase", default: "stroke"),
            "r.pen.palm": state.b(path: "r.pen.palm", default: false),
            "r.pen.slotCount": Int(state.i(path: "r.pen.slotCount", default: 4)),
            "r.pen.slot": Int(state.i(path: "r.pen.slot", default: 0)),
            "r.pen.scribbleErase": state.b(path: "r.pen.scribbleErase", default: false),
            "r.pen.circleHighlight": state.b(path: "r.pen.circleHighlight", default: true),
            "r.pen.shape": state.s(path: "r.pen.shape", default: "line"),
            "r.pen.dash": state.s(path: "r.pen.dash", default: "solid"),
            "zp": state.s(path: "zp", default: "classic"),
            "zones": state.strings(path: "zones"),
            "ownZones": state.strings(path: "ownZones"),
            "r.speed": state.n(path: "r.speed", default: 1.0),
            "r.sleep": Int(state.i(path: "r.sleep", default: 0)),
            "r.tool.voice": state.s(path: "r.tool.voice", default: "device"),
            "r.translate.src": state.s(path: "r.translate.src", default: "en"),
            "r.translate.dst": state.s(path: "r.translate.dst", default: "tr"),
        ]
        payload.merge(TextLayoutChoice(state: state).fields) { $1 }
        let dock = state.s(path: "r.pen.dock", default: "")
        if !dock.isEmpty {
            payload["r.pen.dock"] = dock
        }
        // Left out until it is chosen: what it is then depends on the screen.
        if let day = state.value(path: "opt.dayHighlight") as? Bool { payload["opt.dayHighlight"] = day }
        if let fx = state.value(path: "r.fab.x") as? NSNumber { payload["r.fab.x"] = fx.doubleValue }
        if let fy = state.value(path: "r.fab.y") as? NSNumber { payload["r.fab.y"] = fy.doubleValue }
        for presetKey in FumihaIosRootKt.penPresetKeys() {
            if let str = state.value(path: presetKey) as? String {
                payload[presetKey] = str
            } else if let num = state.value(path: presetKey) as? NSNumber {
                payload[presetKey] = num.intValue
            }
        }
        let slotCount = Int(FumihaIosRootKt.customThemeSlotCount())
        for slot in 0..<slotCount {
            let name = FumihaIosRootKt.customThemeName(state: state, slot: Int32(slot))
            let saved = FumihaIosRootKt.customThemeSaved(state: state, slot: Int32(slot))
            let rawVals = FumihaIosRootKt.customThemeValues(state: state, slot: Int32(slot))
            var cleanVals: [String: Any] = [:]
            for (k, v) in rawVals {
                if let str = v as? String {
                    cleanVals[k] = str
                } else if let b = v as? Bool {
                    cleanVals[k] = b
                } else if let n = v as? NSNumber {
                    cleanVals[k] = n
                }
            }
            let obj: [String: Any] = ["name": name, "saved": saved, "values": cleanVals]
            if let data = try? JSONSerialization.data(withJSONObject: obj, options: []),
               let encoded = String(data: data, encoding: .utf8) {
                payload["r.customThemes.\(slot)"] = encoded
            }
        }
        // "This book" changes only this book. Its look is kept in the book's own record above; the
        // defaults every other book without a saved look falls back on must stay as they were.
        let scoped = state.s(path: "r.scope", default: "all") == "book"
        let kept = Set(payload.keys)
        if scoped {
            for key in Self.appearanceKeys { payload.removeValue(forKey: key) }
        }
        // The look chosen for every book on the book beside stays, until it is chosen anew here.
        for (key, look) in lookFromBeside where kept.contains(key) {
            if !scoped && (state.value(path: key) as? NSObject) != look.own {
                lookFromBeside[key] = nil
            } else {
                payload[key] = look.chosen
            }
        }
        defaults.set(payload, forKey: Self.prefsStorageKey)
    }

    /// The look this reader's book was last seen with while it stands beside another; nil until
    /// first looked at, empty while the book keeps a look of its own.
    private var lookSeenBeside: [String: NSObject]?
    /// The look chosen for every book on the book beside, each with what this reader's own book
    /// showed for it then.
    private var lookFromBeside: [String: (chosen: NSObject, own: NSObject?)] = [:]

    private func shareChangedLook(with first: FumihaIosBridge) {
        let state = controller.currentState()
        guard state.s(path: "r.scope", default: "all") != "book" else {
            lookSeenBeside = [:]
            return
        }
        var look: [String: NSObject] = [:]
        for key in Self.appearanceKeys {
            if let value = state.value(path: key) as? NSObject { look[key] = value }
        }
        let before = lookSeenBeside
        lookSeenBeside = look
        guard let before else { return }
        let changed = look.filter { before[$0.key] != $0.value }
        if !changed.isEmpty { first.takeLookFromBeside(changed) }
    }

    private func takeLookFromBeside(_ look: [String: NSObject]) {
        let state = controller.currentState()
        for (key, value) in look {
            lookFromBeside[key] = (chosen: value, own: state.value(path: key) as? NSObject)
        }
        persistPreferences()
    }

    private static let globalDefaultsKey = "fumiha.global.appearance.v1"

    /// Every key the look panel can change, so a book can hold its own and the defaults stay whole.
    private static let appearanceKeys: [String] = [
        "r.theme", "r.f.size", "r.f.family", "r.f.weight", "r.f.line",
        "r.f.margin", "r.f.marginTop", "r.f.marginBottom",
        "r.a.align", "r.a.cols", "r.a.hyph", "r.a.indent", "r.a.para", "r.a.letter",
        "r.a.nopub", "r.a.noruby", "r.a.head", "r.a.dark", "r.a.light", "r.a.mode", "r.a.dir",
        "r.bg", "r.bgBeforeNight", "r.night", "r.hlc",
    ]

    private func bookAppearanceKey(_ book: Book) -> String { "fumiha.book.appearance.v1.\(book.id)" }
    /// The notebook last used with a book, so the same one opens from it again, as on Android.
    private func bookNotebookKey(_ book: Book) -> String { "fumiha.book.notebook.v1.\(book.id)" }

    /// The notebook last chosen for a book's quotes, which may be another than the one made for it.
    private func quoteNotebookKey(_ book: Book) -> String { "fumiha.book.quotes.v1.\(book.id)" }

    private func quoteNotebookId(in db: CatalogDatabase, book: Book?) -> String? {
        guard let book, let chosen = defaults.string(forKey: quoteNotebookKey(book)),
              (try? db.studyNotebooks(binned: false).contains(where: { $0.id == chosen })) == true else { return nil }
        return chosen
    }
    private func pdfFolderKey(_ book: Book) -> String {
        let dir = (book.filename as NSString).deletingLastPathComponent
        return "fumiha.pdf.folder.v1.\(dir.isEmpty ? book.format : dir)"
    }

    /// As on Android, a reader who has chosen nothing.
    private static let defaultSleepMinutes: Int32 = 30

    /// One screen, one timer: two books side by side share the first reader's.
    private lazy var ownSleepTimer: ReadingSleepTimer = {
        let timer = ReadingSleepTimer()
        timer.busy = { [weak self] in self?.speaker.active == true || self?.besideBridge?.speaker.active == true }
        return timer
    }()
    private var sleepTimer: ReadingSleepTimer { besideOf?.ownSleepTimer ?? ownSleepTimer }

    private func updateAwakeTimer(inReader: Bool, state: UiState) {
        if besideOf == nil {
            // A book of fixed pages is held its own way; flowing books share theirs, as on Android.
            let screen = state.s(path: "screen", default: "")
            var held = "system"
            if ["reader", "zones", "qbset"].contains(screen), let document = activeOpenedDocument {
                held = document.isFixedLayout ? state.s(path: "r.pdf.direction", default: "system")
                    : state.s(path: "r.direction", default: "system")
            }
            ScreenTurn.hold(held)
        }
        sleepTimer.follow(
            awake: inReader && state.b(path: "opt.awake", default: true),
            minutes: Int(state.i(path: "opt.sleep", default: Self.defaultSleepMinutes))
        )
    }

    /// The window touches are counted in for the sleep timer.
    private weak var watchedWindow: UIWindow?

    private func watchTouches(in window: UIWindow?) {
        guard let window, window !== watchedWindow else { return }
        watchedWindow = window
        window.addGestureRecognizer(TouchWatch { [weak self] in self?.sleepTimer.activity() })
    }

    private func persistGlobalDefaults(from state: UiState) {
        let profile: [String: Any] = [
            "r.f.size": state.n(path: "r.f.size", default: 19.0),
            "r.f.family": state.s(path: "r.f.family", default: "serif"),
            "r.f.weight": state.n(path: "r.f.weight", default: 400.0),
            "r.f.line": state.n(path: "r.f.line", default: 1.55),
            "r.f.margin": state.n(path: "r.f.margin", default: 56.0),
            "r.f.marginTop": state.n(path: "r.f.marginTop", default: 28.0),
            "r.f.marginBottom": state.n(path: "r.f.marginBottom", default: 28.0),
            "r.bg": state.s(path: "r.bg", default: "doc"),
            "r.night": state.b(path: "r.night", default: false),
        ]
        defaults.set(profile.merging(TextLayoutChoice(state: state).fields) { $1 }, forKey: Self.globalDefaultsKey)
    }

    /// The margins a flowing page starts with. A phone's are the same as on Android: narrow at the
    /// sides, and none over and under the page, which already stands clear of the clock.
    private static var startingMargins: [String: Any] {
        UIDevice.current.userInterfaceIdiom == .phone
            ? ["r.f.margin": 24.0, "r.f.marginTop": 0.0, "r.f.marginBottom": 0.0]
            : ["r.f.margin": 56.0, "r.f.marginTop": 28.0, "r.f.marginBottom": 28.0]
    }

    private func defaultAppearanceFields() -> [String: Any] {
        defaults.dictionary(forKey: Self.globalDefaultsKey) ?? [
            "r.f.size": 19.0,
            "r.f.family": "serif",
            "r.f.weight": 400.0,
            "r.f.line": 1.55,
            "r.bg": "doc",
            "r.night": false,
        ].merging(Self.startingMargins) { $1 }.merging(TextLayoutChoice.standard.fields) { $1 }
    }

    private func rememberBookAppearanceIfScoped() {
        let state = controller.currentState()
        guard state.s(path: "screen", default: "") == "reader",
              state.s(path: "r.scope", default: "all") == "book",
              let book = bookById[activeBookUiId] else { return }
        var profile: [String: Any] = [:]
        for key in Self.appearanceKeys {
            if let value = state.value(path: key) { profile[key] = value }
        }
        defaults.set(profile, forKey: bookAppearanceKey(book))
    }

    private func pdfAppearancePayload(from state: UiState) -> [String: Any] {
        [
            "r.pdf.layout": state.s(path: "r.pdf.layout", default: "page"),
            "r.pdf.zoom": state.s(path: "r.pdf.zoom", default: "fit"),
            "r.pdf.manual": Int(state.i(path: "r.pdf.manual", default: 100)),
            "r.pdf.spread": state.b(path: "r.pdf.spread", default: false),
            "r.pdf.direction": state.s(path: "r.pdf.direction", default: "system"),
            "r.pdf.splitRtl": state.b(path: "r.pdf.splitRtl", default: false),
            "r.pdf.crop": state.s(path: "r.pdf.crop", default: "auto"),
            "r.pdf.odd": state.b(path: "r.pdf.odd", default: false),
            "r.pdf.enh": Int(state.i(path: "r.pdf.enh", default: 0)),
            "r.pdf.bleach": Int(state.i(path: "r.pdf.bleach", default: 0)),
            "r.pdf.sharpen": Int(state.i(path: "r.pdf.sharpen", default: 0)),
            "r.pdf.watermark": Int(state.i(path: "r.pdf.watermark", default: 0)),
            "r.pdf.contrast": Int(state.i(path: "r.pdf.contrast", default: 0)),
        ]
    }

    private func restoringBookAppearance(for book: Book, isFixed: Bool, in state: UiState) -> UiState {
        var updates: [String: Any] = [:]
        if isFixed {
            let folderSaved = defaults.dictionary(forKey: pdfFolderKey(book))
            updates["r.pdf.folderAvailable"] = true
            updates["r.pdf.folderProfile"] = folderSaved != nil
            if let folderSaved {
                for (k, v) in folderSaved { updates[k] = v }
            }
        } else if let saved = defaults.dictionary(forKey: bookAppearanceKey(book)) {
            for (k, v) in saved { updates[k] = v }
            updates["r.scope"] = "book"
        }
        return updates.isEmpty ? state : FumihaIosRootKt.updateFieldsInState(state: state, updates: updates)
    }

    /// The notebooks' quotes chosen among the book's notes, each as a mark without a note, for the export.
    private func chosenQuotes(of book: Book, in db: CatalogDatabase, state: UiState) -> [CatalogAnnotationRecord] {
        let chosen = Set(state.visibleSelectedQuotes().map { ChosenQuotesKt.quoteNoteId(notebook: $0.notebook, item: $0.item) })
        guard !chosen.isEmpty else { return [] }
        return ((try? db.allStudyPages()) ?? []).flatMap { row in
            ScrapbookKt.decodeScrapPage(raw: row.payload).items.compactMap { item in
                let id = ChosenQuotesKt.quoteNoteId(notebook: row.notebookId, item: item.id)
                guard chosen.contains(id) else { return nil }
                return CatalogAnnotationRecord(id: id, fields: ["page": item.page, "text": item.text, "note": "", "style": "highlight", "createdAt": Int64(0)])
            }
        }
    }

    private func handleNotesExportAction(selectedOnly: Bool, state: UiState) {
        guard let book = bookById[activeBookUiId],
              let db = try? store.database() else { return }
        var options = NotesExportOptions(state: state, selectedOnly: selectedOnly)
        if positions != nil, let shown = state.value(path: "r.pos.marks") as? [String: Any] {
            options.positions = shown.compactMapValues { ($0 as? NSNumber)?.intValue }
        }
        let inkBySlot = (try? db.readerAttachments(bookId: book.id, kind: "ink")) ?? [:]
        let notebookText = state.s(path: "r.splitText.\(activeBookUiId)", default: "")
        let annotations = keptAnnotations(of: book) + (selectedOnly ? chosenQuotes(of: book, in: db, state: state) : [])
        guard ReaderNotesExporter.hasNotesToExport(
            annotations: annotations,
            inkBySlot: inkBySlot,
            notebookText: notebookText,
            selectedIds: options.selectedIds
        ) else {
            showMessage(String(localized: "There are no highlights or notes to export."))
            return
        }
        let format = ["pdf", "md", "txt"].contains(state.s(path: "opt.exp", default: "pdf"))
            ? state.s(path: "opt.exp", default: "pdf") : "pdf"
        let filename = ReaderNotesExporter.notesFilename(book: book, format: format)
        let tempURL = FileManager.default.temporaryDirectory
            .appendingPathComponent("export-\(UUID().uuidString)")
            .appendingPathComponent(filename)
        do {
            try FileManager.default.createDirectory(at: tempURL.deletingLastPathComponent(), withIntermediateDirectories: true)
            let chapters = activeOpenedDocument?.chapters() ?? []
            try ReaderNotesExporter.writeNotes(
                to: tempURL,
                format: format,
                book: book,
                annotations: annotations,
                inkBySlot: inkBySlot,
                notebookText: notebookText,
                chapters: chapters,
                options: options
            )
            if selectedOnly {
                controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(state: state, updates: [
                    "r.notes.select": false,
                    "r.notes.selected": [String](),
                ]))
            }
            presentPicker(
                UIDocumentPickerViewController(forExporting: [tempURL], asCopy: true),
                allowsMultiple: false,
                mode: .exportFile(tempURL.deletingLastPathComponent())
            )
        } catch {
            showMessage(String(localized: "The notes could not be exported: \(error.localizedDescription)"))
        }
    }

    private func handleInkPdfExportAction(state: UiState) {
        guard let book = bookById[activeBookUiId],
              let db = try? store.database() else { return }
        let inkBySlot = (try? db.readerAttachments(bookId: book.id, kind: "ink")) ?? [:]
        let title = book.title.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty ? book.filename : book.title
        guard let pdfData = ReaderNotesExporter.renderInkPdfData(title: title, inkBySlot: inkBySlot) else {
            showMessage(String(localized: "There is no handwriting to export."))
            return
        }
        let filename = ReaderNotesExporter.inkPdfFilename(book: book)
        let tempDir = FileManager.default.temporaryDirectory.appendingPathComponent("ink-\(UUID().uuidString)")
        let tempURL = tempDir.appendingPathComponent(filename)
        do {
            try FileManager.default.createDirectory(at: tempDir, withIntermediateDirectories: true)
            try pdfData.write(to: tempURL, options: .atomic)
            presentPicker(
                UIDocumentPickerViewController(forExporting: [tempURL], asCopy: true),
                allowsMultiple: false,
                mode: .exportFile(tempDir)
            )
        } catch {
            showMessage(String(localized: "The handwriting PDF could not be exported: \(error.localizedDescription)"))
        }
    }

    /// Takes books out of the library without a question, and offers for a while to put them back. They
    /// are deleted when the offer has gone.
    private func removeBooks(in state: UiState) {
        // A second touch, before the list has let go of a book, must not end the offer for that same book.
        let chosen = targetUiIds(in: state).filter { bookById[$0].map { !removedBookIds.contains($0.id) } ?? false }
        let ids = chosen.compactMap { bookById[$0]?.id }
        controller.reduceAction(action: "sheet:")
        if state.b(path: "lib.select", default: false) {
            controller.reduceAction(action: "select")
        }
        guard !ids.isEmpty else { return }
        // Only the last removal can be taken back.
        finishRemovals()
        do {
            try store.setAside(ids)
        } catch {
            showMessage(error.localizedDescription)
            return
        }
        removedBookIds = ids
        controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(state: controller.currentState(), updates: [
            "lib.removed": state.removing(ids: chosen.map { KotlinInt(value: $0) }), "msg": NSNull(),
        ]))
        let stay = removedBooksStay
        removedBooksTimer = Task { @MainActor [weak self] in
            try? await Task.sleep(for: stay)
            guard let self, !Task.isCancelled else { return }
            self.finishRemovals()
            self.refreshCatalog()
        }
        refreshCatalog()
    }

    private func putBooksBack() {
        guard let removed = controller.currentState().removedBooks() else { return }
        // From here on nothing deletes them, also when the list cannot be written now.
        removedBooksTimer?.cancel()
        removedBooksTimer = nil
        do {
            try store.putBack(removedBookIds)
        } catch {
            showMessage(error.localizedDescription)
            return
        }
        removedBookIds = []
        controller.replaceState(next: controller.currentState().puttingBack(removed: removed))
        refreshCatalog()
    }

    private func finishRemovals() {
        removedBooksTimer?.cancel()
        removedBooksTimer = nil
        removedBookIds = []
        store.finishRemovals()
        controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(
            state: controller.currentState(), updates: ["lib.removed": NSNull()]))
    }

    /// Offers for a while to put back the notebook deleted in the state `before`; it is among the deleted ones all the same.
    private func offerNotebookBack(_ id: String, changedAt: Int64, deletedAt: Int64, before: UiState) {
        removedNotebookTimer?.cancel()
        removedNotebookTimes = (changedAt, deletedAt)
        controller.replaceState(next: controller.currentState().offeringNotebook(id: id, before: before))
        removedNotebookTimer = Task { @MainActor [weak self] in
            try? await Task.sleep(for: .milliseconds(RemovedNotebookKt.REMOVED_NOTEBOOK_MS))
            guard let self, !Task.isCancelled else { return }
            self.controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(
                state: self.controller.currentState(), updates: ["notes.removed": NSNull()]))
        }
    }

    private func putNotebookBack(db: CatalogDatabase, now: Int64) {
        guard let removed = controller.currentState().removedNotebook() else { return }
        removedNotebookTimer?.cancel()
        // What was written meanwhile on the page in sight is kept, as when the list is opened from it.
        controller.flushScrapbook()
        let synced = [icloud.lastSync, drive.lastSync].compactMap { $0 }.max().map { Int64($0.timeIntervalSince1970 * 1000) } ?? 0
        try? db.restoreStudyNotebook(id: removed.id, updatedAt: RemovedNotebookKt.notebookBackTime(
            before: removedNotebookTimes.changed, deletedAt: removedNotebookTimes.deleted, lastSync: synced, syncing: syncing, now: now))
        controller.replaceState(next: controller.currentState().puttingNotebookBack(removed: removed))
        refreshStudyNotebooks(preferredActiveId: controller.currentState().s(path: "notes.active", default: ""))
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
              let pdfView = activePdfView, !pdfView.isHidden,
              let doc = pdfView.document, doc === activePdfDocument,
              let currentPage = pdfView.currentPage else { return }
        let pageOneBased = Int32(doc.index(for: currentPage) + 1)
        let currentState = controller.currentState()
        if pageOneBased == currentState.i(path: "r.page", default: 1) { return }

        let position = positionForPage(Int(pageOneBased), state: currentState, isFlowing: false)
        let next = FumihaIosRootKt.updatePageInState(
            state: currentState,
            page: pageOneBased,
            bookmarks: nil,
            progress: KotlinInt(value: Int32(position.percent))
        )
        controller.replaceState(next: next)
        applyReadingPosition(position)
        speaker.move(to: Int(pageOneBased))
        publishWatchRemoteState()
    }

    private func persistAndSyncReaderState() {
        let state = controller.currentState()
        persistCurrentBookPosition(from: state)
        speaker.move(to: Int(state.i(path: "r.page", default: 1)))
        if let host = activeHostView {
            updateReaderPageViewOnMain(view: host, state: state)
        }
        publishWatchRemoteState(allowComplicationTransfer: true)
    }

    private func persistCurrentBookPosition(from state: UiState) {
        let uiId = state.i(path: "r.book", default: 0)
        guard uiId > 0, let book = bookById[uiId] else { return }
        let page = max(1, Int(state.i(path: "r.page", default: Int32(book.page))))
        // The menu shows r.progress, which every write takes from ReadingPosition.percent. A page
        // share is a different number for a flowing chapter with several screens, so falling back
        // to it here made the library card disagree with the menu after a relaunch.
        let fallback = CatalogDatabase.progressForPage(page, total: book.pages)
        let progress = Int(state.i(path: "r.progress", default: Int32(fallback)))
        saveBookPosition(page: page, progress: progress, state: state)
    }

    /// The screens of the open EPUB in the layout it has now, for the pages that are shown.
    private var bookScreens: (book: Int32, layout: String, screens: BookScreens)?

    /// How large the flowing page was when the keyboard came up; nil while there is none.
    private var pageBeforeKeyboard: CGSize?

    /// Whether the keyboard has left the page only a part of its height. The chapter is then laid out
    /// in more screens for as long as something is typed, and no page is counted by those.
    private var keyboardCrowdsPage: Bool {
        guard let before = pageBeforeKeyboard, let now = activeHostView?.flowWebView.bounds.size else { return false }
        return now.width == before.width && now.height < before.height
    }

    /// What the pages shown are counted from, now that the chapter at [position] is known to hold its screens.
    private func bookScreensNow(_ position: ReadingPosition) -> [String: Any] {
        // Until the page has laid the chapter out its screens are a fine grid that stands for its length.
        guard let positions = position.positions, position.screens < Self.openingGrid,
              let web = activeHostView?.flowWebView, let book = bookById[activeBookUiId] else { return [:] }
        if keyboardCrowdsPage {
            guard let kept = bookScreens, kept.book == activeBookUiId else { return [:] }
            return [
                "r.scr.starts": positions.starts.map { Int32($0) },
                "r.scr.counts": kept.screens.counts(file: Int32(position.page - 1)),
                "r.scr.file": Int32(position.page - 1),
            ]
        }
        let layout = web.layoutSignature
        let key = "fumiha.screens.\(book.id)"
        let screens: BookScreens
        if let kept = bookScreens, kept.book == activeBookUiId, kept.layout == layout {
            screens = kept.screens
        } else {
            let saved = defaults.stringArray(forKey: key) ?? []
            screens = BookScreens(starts: positions.starts.map { KotlinInt(value: Int32($0)) }, total: Int32(positions.total),
                                  saved: saved.first == layout ? saved.last ?? "" : "")
            bookScreens = (activeBookUiId, layout, screens)
        }
        let before = screens.saved()
        screens.measured(file: Int32(position.page - 1), count: Int32(position.screens))
        let now = screens.saved()
        if now != before { defaults.set([layout, now], forKey: key) }
        return [
            "r.scr.starts": positions.starts.map { Int32($0) },
            "r.scr.counts": screens.counts(file: Int32(position.page - 1)),
            "r.scr.file": Int32(position.page - 1),
        ]
    }

    /// Writes the reading position to the screen state, the book record and the saved chapter place together.
    private func applyReadingPosition(_ position: ReadingPosition) {
        if readingPosition == position { return }
        readingPosition = position

        let state = controller.currentState()
        var updates: [String: Any] = [
            "r.page": Int32(position.page),
            "r.progress": Int32(position.percent),
        ]
        if position.isFlowing {
            // The same page under the keyboard keeps its number.
            if !keyboardCrowdsPage || Int(state.i(path: "r.page", default: 1)) != position.page {
                updates["r.part"] = Int32(position.screen + 1)
                updates["r.parts"] = Int32(position.screens)
            }
            if position.positions != nil {
                updates["r.pos.at"] = Int32(position.shownNumber)
                if let book = bookById[activeBookUiId] {
                    updates["r.pos.here"] = bookmarksOnScreen(position, of: book)
                    updates["r.pos.far"] = bookmarksOnScreen(position, of: book, secondHalf: true)
                }
                updates.merge(bookScreensNow(position)) { _, new in new }
            }
        }
        controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(state: state, updates: updates))

        saveBookPosition(page: position.page, progress: position.percent, state: controller.currentState())
    }

    /// The position a page turn lands on. A flowing book keeps the screen it was on only while the
    /// chapter stays the same; a new chapter starts at its first screen.
    private func positionForPage(_ page: Int, state: UiState, isFlowing: Bool) -> ReadingPosition {
        let pages = max(1, Int(state.document.pages))
        guard isFlowing else {
            return ReadingPosition(page: page, pages: pages, isFlowing: false)
        }
        let sameChapter = page == Int(state.i(path: "r.page", default: 1))
        let screens = sameChapter ? Int(state.i(path: "r.parts", default: 0)) : 1
        let screen = sameChapter ? Int(state.i(path: "r.part", default: 0)) - 1 : 0
        return ReadingPosition(page: page, pages: pages, screen: screen, screens: screens, isFlowing: true, positions: positions)
    }

    private static let openingGrid = 1000

    /// The position a book opens on. The saved chapter place is a share of the chapter, so it is mapped
    /// onto a fine screen grid until the web view reports the chapter's real screens.
    private func openingReadingPosition(page: Int, pages: Int, isFlowing: Bool) -> ReadingPosition {
        guard isFlowing else {
            return ReadingPosition(page: page, pages: pages, isFlowing: false)
        }
        let grid = Self.openingGrid
        let place = chapterPlace(page: page)?.at ?? 0
        let screen = min(grid - 1, max(0, Int((place * Double(grid)).rounded())))
        return ReadingPosition(page: page, pages: pages, screen: screen, screens: grid, isFlowing: true, positions: positions)
    }

    private static func keptProgress(of book: Book, reached: Int) -> Int {
        Int(BookFinishKt.keptProgress(kept: book.progress.map { KotlinInt(value: Int32($0)) }, reached: Int32(reached)))
    }

    private func saveBookPosition(page: Int, progress: Int, state: UiState) {
        let uiId = state.i(path: "r.book", default: 0)
        guard uiId > 0, var book = bookById[uiId] else { return }
        let kept = book
        if uiId == activeBookUiId {
            keepBookmarks(Set(state.ints(path: "r.bms").map { Int($0.int32Value) }), in: &book)
            if book.page != page {
                // Until the new chapter is laid out its head is the place; other formats keep the page alone.
                let at = readingPosition.flatMap { $0.page == page ? $0.placeInChapter : nil } ?? 0
                book.location = activeFlow?.locator(page: page, at: at)?.json
            }
        }
        if book.page != page {
            selectionTask?.cancel()
            // An EPUB's chapter is no page: its positions are counted as its screens are shown.
            if positions == nil { recordVisitedPageToday(bookId: book.id, page: page) }
            if searchTarget?.page != page { searchTarget = nil }
        }
        if book.page != page && state.s(path: "r.split", default: "") == "translate" {
            translateCurrentPage(allowDownload: false)
        }
        book.page = page
        book.progress = Self.keptProgress(of: book, reached: progress)
        book.lastOpened = Date()
        bookById[uiId] = book
        visitedPagesByBook[book.id, default: []].insert(page)
        if uiId == activeBookUiId, activeOpenedDocument?.isFixedLayout == true { showCoverage(page - 1) }
        // Once the page that was turned to stands in the state.
        if kept.page != page, uiId == activeBookUiId, activePdfDocument != nil {
            Task { @MainActor [weak self] in self?.considerSmallType() }
        }
        try? store.save(book, before: kept)
        if uiId == activeBookUiId { findBookmarkWords() }
        scheduleWidgetSnapshotSync(immediate: false)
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
        guard let source = anyTextSource, let book = bookById[activeBookUiId] else { syncSpeech(); return }
        // A new reading run has no predecessor until its own first sentence is spoken.
        spokenHistory.reset()
        let state = controller.currentState()
        silenceBookBeside()
        speaker.start(source: source, page: Int(state.i(path: "r.page", default: 1)),
                      pages: Int(state.document.pages), title: book.title, artwork: speechArtwork(for: book))
    }

    /// The cover file the library shows for this book, read off the main thread. A book without
    /// one gets the plain cover the library draws.
    private func speechArtwork(for book: Book) -> BookSpeaker.ArtworkSource {
        let coverURL = store.cover(book)
        return BookSpeaker.ArtworkSource(key: book.id) {
            try? Data(contentsOf: coverURL)
        }
    }

    private func syncSpeech() {
        let name = speaker.voiceName
        controller.speechState(active: speaker.active, paused: speaker.paused, waiting: speaker.waiting,
                               speed: speaker.speed, sleep: Int32(speaker.sleepMinutes), voice: speaker.voiceID, name: name)
    }

    /// A light tap under the finger as the listening controls answer, as the system's own players do.
    private func listeningTap() {
        let feedback = UIImpactFeedbackGenerator(style: .light)
        feedback.impactOccurred()
    }

    /// The sentence being read, whole, and the one before it in the book, for the single-sentence view.
    /// The chapter the reader is in, from the contents, or nil when the book has none.
    private func chapterIndex(_ page: Int) -> Int? {
        let chapters = controller.currentState().document.chapters
        guard !chapters.isEmpty else { return nil }
        return chapters.lastIndex { Int($0.page) <= page } ?? 0
    }

    private func showSpokenSentence(_ text: String, page: Int, range: NSRange) {
        let previous = spokenHistory.previous(for: text, page: page, range: range)
        controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(
            state: controller.currentState(), updates: ["r.ttsFull": text, "r.ttsPrev": previous ?? ""]
        ))
    }

    private func showSentence(_ number: Int, words: PageWords, range: NSRange?) {
        speechTarget = nil
        defer { activeHostView?.showHighlights(selection: pdfSelection, speech: litTarget, flows: lineFlows, spoken: lineSpoken) }
        guard let range, NSMaxRange(range) <= words.text.utf16.count else {
            activeHostView?.flowWebView.setSpeech(nil)
            return
        }
        showSpokenSentence((words.text as NSString).substring(with: range), page: number, range: range)
        let state = controller.currentState()
        // The sleep timer set to the chapter's end: the voice fades as the next chapter begins.
        if let chapter = sleepChapter, speaker.sleepMinutes == -1, let now = chapterIndex(number), now != chapter {
            sleepChapter = nil
            let speaker = speaker
            Task { await speaker.fadeAndStop(over: 1.5) }
        }
        if number != state.i(path: "r.page", default: 1) {
            currentRegionIndex = 0
            let isFlowing = state.b(path: "r.epub", default: false)
            let position = positionForPage(number, state: state, isFlowing: isFlowing)
            controller.replaceState(next: FumihaIosRootKt.updatePageInState(
                state: state,
                page: Int32(position.page),
                bookmarks: nil,
                progress: KotlinInt(value: Int32(position.percent))
            ))
            applyReadingPosition(position)
            persistAndSyncReaderState()
        }
        if case .flow = activeOpenedDocument {
            let sentence = (words.text as NSString).substring(with: range)
            activeHostView?.flowWebView.setSpeech(.init(spokenText: sentence, offset: range.location), flows: !motionIsDown)
            return
        }
        speechTarget = pdfTarget(on: number, words: words, range: range)
    }

    /// Where the words at [range] of a page's text stand on the page of the open PDF.
    private func pdfTarget(on number: Int, words: PageWords, range: NSRange) -> PDFTextTarget? {
        guard let page = activePdfDocument?.page(at: number - 1), NSMaxRange(range) <= words.text.utf16.count else { return nil }
        let text = (words.text as NSString).substring(with: range)
        if words.recognized {
            let rects = words.fragments(on: page).compactMap { fragment in
                NSIntersectionRange(fragment.range, range).length > 0 ? fragment.rect : nil
            }
            return PDFTextTarget(page: number, text: text, bounds: rects, offset: range.location)
        }
        let original = (page.string ?? "") as NSString
        let offset = original.range(of: words.text).location
        if offset != NSNotFound,
           let selection = page.selection(for: NSRange(location: offset + range.location, length: range.length)),
           let target = PDFTextTarget(selection: selection, on: page, number: number) {
            return target
        }
        let directRange = original.range(of: text.trimmingCharacters(in: .whitespacesAndNewlines))
        if directRange.location != NSNotFound,
           let selection = page.selection(for: directRange),
           let target = PDFTextTarget(selection: selection, on: page, number: number) {
            return target
        }
        let cleaned = BookSpeaker.cleanSpokenSentence(text)
        guard !cleaned.isEmpty,
              let match = activePdfDocument?.findString(cleaned, withOptions: .caseInsensitive)
                  .first(where: { $0.pages.contains(page) }) else { return nil }
        return PDFTextTarget(selection: match, on: page, number: number)
    }

    /// The words a search has led to, marked on their page until the page is left.
    private var searchTarget: PDFTextTarget?
    /// Words a mark, a note or a quote has led to, until their page is shown and they are lit for a moment.
    private var waitingLight: PDFTextTarget?
    /// Where the last search found its words on each page of a PDF.
    private var pdfSearchHits: [Int32: (words: PageWords, range: NSRange)] = [:]
    /// The words lit on the page: the ones being read aloud, or the ones a search has led to.
    var litTarget: PDFTextTarget? { speechTarget ?? searchTarget }
    /// The line under a sentence read aloud passes on to the next one; a place found is simply there.
    private var lineFlows: Bool { speechTarget != nil && !motionIsDown }
    /// The words lit are the sentence read aloud, which is underlined and not laid on a ground.
    private var lineSpoken: Bool { speechTarget != nil }

    // MARK: - Page text, OCR and book search

    func currentPdfTextLayoutOnMain(bookId: Int32, page: Int32) -> IosPdfTextLayoutSnapshot? {
        guard bookId == activeBookUiId, let doc = activePdfDocument, page > 0,
              let pdfPage = doc.page(at: Int(page) - 1) else { return nil }
        let key = PdfLayoutCacheKey(bookId: bookId, page: page)
        if let cached = pdfTextLayoutCache[key] {
            return cached
        }
        if let embedded = PDFTextSource.textLayoutSnapshot(for: pdfPage, ocrWords: nil) {
            pdfTextLayoutCache[key] = embedded
            return embedded
        }
        warmPdfTextLayoutCacheIfNeeded(bookId: bookId, page: page)
        return nil
    }

    private func warmPdfTextLayoutCacheIfNeeded(bookId: Int32, page: Int32) {
        let key = PdfLayoutCacheKey(bookId: bookId, page: page)
        guard pdfTextLayoutCache[key] == nil,
              bookId == activeBookUiId,
              let doc = activePdfDocument,
              page > 0,
              let pdfPage = doc.page(at: Int(page) - 1) else { return }
        if pdfPage.string?.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty == false {
            if let snapshot = PDFTextSource.textLayoutSnapshot(for: pdfPage, ocrWords: nil) {
                pdfTextLayoutCache[key] = snapshot
            }
            return
        }
        guard let source = pdfTextSource else { return }
        pdfTextLayoutPrefetchTask?.cancel()
        pdfTextLayoutPrefetchTask = Task { @MainActor [weak self] in
            let words = await source.cachedWords(Int(page))
            guard !Task.isCancelled,
                  let self,
                  self.activeBookUiId == bookId,
                  let pageObj = self.activePdfDocument?.page(at: Int(page) - 1),
                  let words,
                  let snapshot = PDFTextSource.textLayoutSnapshot(for: pageObj, ocrWords: words) else { return }
            self.pdfTextLayoutCache[key] = snapshot
        }
    }

    private func cancelReaderTasks() {
        speaker.stop()
        clearTextSelection()
        for mark in pageMarks { mark.page?.removeAnnotation(mark) }
        pageMarks.removeAll()
        markedPages = []
        annotations.removeAll()
        textTask?.cancel()
        inkMarkTextsTask?.cancel()
        pdfTextLayoutPrefetchTask?.cancel()
        pdfTextLayoutCache.removeAll()
        searchTask?.cancel()
        stopTranslation()
        pdfTextSource = nil
        anyTextSource = nil
        controller.closeOcr()
    }

    nonisolated func loadPdfFigureBytes(page: Int32, left: Float, top: Float, right: Float, bottom: Float) -> KotlinByteArray? {
        let box = CGRect(x: CGFloat(left), y: CGFloat(top), width: CGFloat(right - left), height: CGFloat(bottom - top))
        guard box.width > 0, box.height > 0 else { return nil }
        let fileURL: URL? = if Thread.isMainThread {
            MainActor.assumeIsolated {
                bookById[activeBookUiId].map { store.bookFile($0) }
            }
        } else {
            DispatchQueue.main.sync {
                bookById[activeBookUiId].map { store.bookFile($0) }
            }
        }
        guard let fileURL,
              let doc = PDFDocument(url: fileURL),
              let pdfPage = doc.page(at: max(0, Int(page) - 1)),
              let data = PDFTextSource.renderFigureCrop(for: pdfPage, box: box),
              !data.isEmpty else { return nil }
        return data.kotlinBytes()
    }

    private func readPageText() {
        guard let source = anyTextSource else { return }
        let page = controller.currentState().i(path: "r.page", default: 1)
        let pdfFileURL = activeBookUiId > 0 ? bookById[activeBookUiId].map { store.bookFile($0) } : nil
        let isPdf = activePdfDocument != nil
        textTask?.cancel()
        controller.showText(page: page, text: nil, recognized: false, failed: false)
        textTask = Task {
            let words = try? await source.read(Int(page))
            guard !Task.isCancelled else { return }
            guard let words else {
                controller.showText(page: page, text: nil, recognized: false, failed: true)
                return
            }
            if isPdf, let pdfFileURL {
                let pageIndex = max(0, Int(page) - 1)
                let built: (Float, Float, [(String, Float, Float, Float, Float, Bool)], Bool)? = await Task.detached(priority: .userInitiated) {
                    guard let doc = PDFDocument(url: pdfFileURL),
                          let pdfPage = doc.page(at: pageIndex),
                          let layout = PDFTextSource.textLayoutSnapshot(for: pdfPage, ocrWords: words.recognized ? words : nil) else {
                        return nil
                    }
                    let textBoxes = layout.lines.map(\.bounds)
                    let figures = PDFTextSource.findFigures(
                        on: pdfPage,
                        textBoxes: textBoxes,
                        pageWidth: CGFloat(layout.pageWidth),
                        pageHeight: CGFloat(layout.pageHeight)
                    )
                    var items: [(String, Float, Float, Float, Float, Bool)] = layout.lines.map { line in
                        (line.text, line.bounds.left, line.bounds.top, line.bounds.right, line.bounds.bottom, false)
                    }
                    for fig in figures {
                        items.append(("", fig.left, fig.top, fig.right, fig.bottom, true))
                    }
                    let hasWords = layout.lines.contains { !$0.words.isEmpty }
                    return (layout.pageWidth, layout.pageHeight, items, hasWords)
                }.value
                guard !Task.isCancelled else { return }
                if let (pw, ph, items, hasWords) = built {
                    let inputs = items.map {
                        IosPdfTextLineInput(text: $0.0, left: $0.1, top: $0.2, right: $0.3, bottom: $0.4, isFigure: $0.5)
                    }
                    controller.showTextWithLayout(
                        page: page,
                        text: words.text,
                        recognized: words.recognized,
                        failed: false,
                        pageWidth: pw,
                        pageHeight: ph,
                        lines: inputs,
                        hasSelectableWords: hasWords
                    )
                    return
                }
            }
            controller.showText(page: page, text: words.text, recognized: words.recognized, failed: false)
        }
    }

    private func refreshCoverage(_ source: PDFTextSource, preview: Data? = nil) async {
        let pages = try? await source.coverage()
        guard !Task.isCancelled else { return }
        controller.ocrCoverage(pages: pages?.map { KotlinInt(value: Int32($0)) }, preview: preview?.kotlinBytes())
    }

    private func scanPages(_ payload: String) {
        let fields = payload.split(separator: ":")
        guard let source = pdfTextSource, fields.count == 5,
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
                if result == .recognized {
                    pdfTextLayoutCache[PdfLayoutCacheKey(bookId: activeBookUiId, page: Int32(number))] = nil
                }
                switch result {
                case .recognized: recognized += 1
                case .cached: cached += 1
                case .empty: empty += 1
                case nil: failures += 1
                }
                report(running: true)
            }
            let preview = start == end ? (try? await source.preview(start)) : nil
            await refreshCoverage(source, preview: preview)
            if !Task.isCancelled { report(running: false) }
        }
    }

    /// As many places as Android lists of one search.
    private static let searchLimit = 120

    private func search(_ state: UiState) {
        guard let source = anyTextSource else { return }
        searchTask?.cancel()
        let query = state.s(path: "r.find", default: "").trimmingCharacters(in: .whitespacesAndNewlines)
        let marks = state.s(path: "r.search.scope", default: "") == "marks"
        let marked = marks ? state.ints(path: "r.bms").map(\.intValue) : []
        let markTargets = marked.compactMap { bookmarkTarget($0) }
        let numbers = !marks ? Array(1...Int(state.document.pages))
            : positions == nil ? marked : Set(markTargets.map { Int($0.page) }).sorted()
        let flowing = state.b(path: "r.epub", default: false)
        flowSearchHits = []
        pdfSearchHits = [:]
        controller.searchResults(query: query, status: "busy", pages: [], excerpts: [])
        searchTask = Task {
            var pages: [KotlinInt] = [], excerpts: [String] = []
            var places: [(page: Int32, target: FlowWebReaderView.Target)] = []
            var found: [Int32: (words: PageWords, range: NSRange)] = [:]
            do {
                for number in numbers {
                    let words = try await source.read(number, recognizeIfNeeded: false)
                    try Task.checkCancellation()
                    if flowing && !query.isEmpty {
                        for hit in Self.flowHits(in: words.text, query: query, limit: Self.searchLimit - places.count) {
                            places.append((Int32(number), hit.target))
                            excerpts.append(hit.excerpt)
                            pages.append(KotlinInt(value: Int32(number)))
                        }
                        if places.count >= Self.searchLimit { break }
                        continue
                    }
                    let text = words.text.replacingOccurrences(of: "\n", with: " ")
                    if marks, query.isEmpty, !markTargets.isEmpty {
                        for mark in markTargets where Int(mark.page) == number {
                            places.append(mark)
                            excerpts.append(String(text.dropFirst(Int(Double(text.count) * mark.target.share)).prefix(150)))
                            pages.append(KotlinInt(value: mark.page))
                        }
                        continue
                    }
                    let range = text.localizedStandardRange(of: query)
                    guard let match = range?.lowerBound ?? (marks && query.isEmpty ? text.startIndex : nil) else { continue }
                    let start = text.index(match, offsetBy: -48, limitedBy: text.startIndex) ?? text.startIndex
                    excerpts.append(String(text[start...].prefix(150)))
                    pages.append(KotlinInt(value: Int32(number)))
                    if let range, !flowing { found[Int32(number)] = (words, NSRange(range, in: text)) }
                    if flowing { places.append((Int32(number), .init())) }
                }
                if !Task.isCancelled {
                    flowSearchHits = places
                    pdfSearchHits = found
                    if let positions {
                        controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(state: controller.currentState(), updates: [
                            "r.pos.hits": Dictionary(uniqueKeysWithValues: places.enumerated().map {
                                (String($0.offset), Int32(positions.number(page: Int($0.element.page), at: $0.element.target.share)))
                            }),
                        ]))
                    }
                    controller.searchResults(query: query, status: pages.isEmpty ? "empty" : "ready", pages: pages, excerpts: excerpts)
                }
            } catch {
                if !Task.isCancelled { controller.searchResults(query: query, status: "error", pages: [], excerpts: []) }
            }
        }
    }

    // MARK: - Profile Photo

    private func presentProfilePhotoPicker() {
        var configuration = PHPickerConfiguration()
        configuration.filter = .images
        configuration.selectionLimit = 1
        let picker = PHPickerViewController(configuration: configuration)
        picker.delegate = self
        topViewController()?.present(picker, animated: true)
    }

    func picker(_ picker: PHPickerViewController, didFinishPicking results: [PHPickerResult]) {
        picker.dismiss(animated: true)
        guard let provider = results.first?.itemProvider,
              provider.hasItemConformingToTypeIdentifier(UTType.image.identifier) else { return }
        // The picked file is only valid inside this callback, so it is squared and written here,
        // off the main thread, before the callback returns.
        provider.loadFileRepresentation(forTypeIdentifier: UTType.image.identifier) { [weak self] url, _ in
            guard let self else { return }
            let written = url
                .flatMap { UIImage(contentsOfFile: $0.path) }
                .map { ProfilePhotoProcessor.write($0, to: ProfilePhotoStore.draftURL) } ?? false
            Task { @MainActor in
                if written {
                    self.controller.dispatch(action: "profilePhotoChosen:\(ProfilePhotoStore.draftName)")
                } else {
                    self.showMessage(String(localized: "The photo could not be read."))
                }
            }
        }
    }

    /// Moves the chosen draft into the photo's place. False leaves the edit open when it cannot.
    private func prepareProfilePhotoForSave(state: UiState) -> Bool {
        guard state.b(path: "profile.edit", default: false) else { return true }
        let draft = state.s(path: "profile.draft.photo", default: "")
        let saved = state.s(path: "profile.photo", default: "")
        let manager = FileManager.default
        if draft == saved {
            try? manager.removeItem(at: ProfilePhotoStore.draftURL)
            return true
        }
        if draft.isEmpty {
            // The profile stops naming the old file, so it can go once Save is written.
            try? manager.removeItem(at: ProfilePhotoStore.photoURL)
            return true
        }
        do {
            try manager.createDirectory(at: ProfilePhotoStore.directory, withIntermediateDirectories: true)
            let source = ProfilePhotoStore.directory.appending(path: draft)
            let target = ProfilePhotoStore.photoURL
            if manager.fileExists(atPath: target.path) {
                // One step: a failed save leaves the old photo where it was.
                do {
                    _ = try manager.replaceItemAt(target, withItemAt: source)
                } catch {
                    try manager.removeItem(at: target)
                    try manager.moveItem(at: source, to: target)
                }
            } else {
                try manager.moveItem(at: source, to: target)
            }
            // The reducer saves this name, so the profile never stores a container path.
            controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(
                state: controller.currentState(),
                updates: ["profile.draft.photo": ProfilePhotoStore.fileName]
            ))
            return true
        } catch {
            showMessage(String(localized: "The photo could not be saved."))
            return false
        }
    }

    /// Cancel, or Back out of edit mode, throws a chosen draft away; the saved photo stays.
    private func discardProfilePhotoDraft() {
        try? FileManager.default.removeItem(at: ProfilePhotoStore.draftURL)
    }

    // MARK: - Document Picker

    private func presentPicker(_ picker: UIDocumentPickerViewController, allowsMultiple: Bool, mode: PickerMode) {
        picker.allowsMultipleSelection = allowsMultiple
        picker.delegate = self
        pickerMode = mode
        topViewController()?.present(picker, animated: true)
    }

    func documentPickerWasCancelled(_ controller: UIDocumentPickerViewController) {
        switch pickerMode {
        case let .exportBackup(tempURL), let .exportFile(tempURL):
            try? FileManager.default.removeItem(at: tempURL)
        default:
            break
        }
        pickerMode = nil
    }

    func documentPicker(_ picker: UIDocumentPickerViewController, didPickDocumentsAt urls: [URL]) {
        guard let mode = pickerMode else { return }
        pickerMode = nil

        switch mode {
        case .importPDF, .importFolder:
            Task { @MainActor in
                var imported = 0
                if case .importFolder = mode, let folder = urls.first {
                    imported = (try? await store.importFolder(folder)) ?? 0
                    if let kept = store.folders.last(where: { $0.name == folder.lastPathComponent }) {
                        tellUnread(kept.unread ?? [])
                        offerFolderScan()
                    }
                } else {
                    for url in urls {
                        if (try? await store.importBook(from: url)) != nil { imported += 1 }
                    }
                }
                if imported == 0 { showMessage(BookError.unreadable.localizedDescription) }
                refreshCatalog()
                // Several files chosen at once are counted in one message; none of them is opened.
                if case .importPDF = mode, urls.count > 1, imported > 0 {
                    showMessage(String(localized: "\(imported) books added"))
                }
            }

        case .importDictionary:
            importDictionary(urls)

        case .restoreBackup:
            guard let url = urls.first else { return }
            Task { @MainActor [weak self] in
                guard let self else { return }
                // The window's pages are saved before the restore rewrites the store, and the
                // window reloads after it, so a stroke on either side of it is not lost.
                await NotebookWindowCoordinator.shared.flushAll()
                let scoped = url.startAccessingSecurityScopedResource()
                defer { if scoped { url.stopAccessingSecurityScopedResource() } }
                do {
                    let raw = try String(contentsOf: url, encoding: .utf8)
                    let result = try self.store.restoreBackupJSON(raw)
                    await NotebookWindowCoordinator.shared.reloadAll()
                    // A restored backup may carry strokes the removed drawing split kept.
                    if self.activeBookUiId > 0, let book = self.bookById[self.activeBookUiId] {
                        await self.migrateSplitPad(book: book)
                    }
                    self.showMessage(String(localized: "Matched \(Int64(result.matched)) books, \(Int64(result.unmatched)) unmatched."))
                    self.refreshCatalog()
                } catch {
                    self.showMessage(error.localizedDescription)
                }
            }

        case .importFonts:
            let root = store.root
            Task { @MainActor in
                do {
                    let family = try await Task.detached(priority: .userInitiated) {
                        try CustomFontStore.importFonts(from: urls, into: root)
                    }.value
                    controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(
                        state: controller.currentState(),
                        updates: [
                            "r.f.customPath": family.regularPath,
                            "r.f.customName": family.name,
                            "r.f.customFaces": family.facesJson,
                            "r.f.family": "custom",
                        ]
                    ))
                    persistAndSyncReaderState()
                    showMessage(String(localized: "Font added: \(family.name)"))
                } catch {
                    showMessage(String(localized: "The font file could not be opened: \(error.localizedDescription)"))
                }
            }

        case .exportFile(let tempDir):
            if let exported = urls.first {
                let ext = exported.pathExtension.lowercased()
                let mime = ReaderNotesExporter.mimeType(forFormat: ext)
                controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(state: controller.currentState(), updates: [
                    "exportedFileUri": exported.absoluteString,
                    "exportedFileName": exported.lastPathComponent,
                    "exportedFileMime": mime,
                ]))
                showMessage(String(localized: "Saved: \(exported.lastPathComponent)"))
            }
            try? FileManager.default.removeItem(at: tempDir)

        case .exportBackup(let tempURL):
            try? FileManager.default.removeItem(at: tempURL)

        case .importCustomTemplate:
            guard let url = urls.first else { return }
            let storeRef = customTemplateStore
            Task { @MainActor [weak self] in
                let result = await Task.detached(priority: .userInitiated) {
                    storeRef.inspectOrImport(url: url)
                }.value
                guard let self else { return }
                switch result {
                case .imported(let template):
                    self.controller.notifyCustomTemplateImported(templateId: template.id)
                case let .needsPdfPageChoice(path, displayName, pageCount):
                    self.controller.notifyPendingPdfTemplate(handle: path, displayName: displayName, pageCount: Int32(pageCount))
                case .failed:
                    self.showMessage(String(localized: "The template could not be imported."))
                }
            }

        case .relinkFile:
            guard let url = urls.first else { return }
            Task { @MainActor [weak self] in
                guard let self else { return }
                guard let imported = try? await self.store.importBook(from: url) else {
                    self.showMessage(BookError.unreadable.localizedDescription)
                    return
                }
                self.refreshCatalog()
                self.relinkToBook(bookKey: imported.id)
            }
        }
    }

    private func topViewController() -> UIViewController? {
        // A picker or an alert belongs to the window that asked: the main window is the one this
        // bridge draws in, even when a notebook window is the frontmost scene.
        if let own = windowHost?.view.window?.rootViewController {
            var current: UIViewController? = own
            while let presented = current?.presentedViewController { current = presented }
            return current
        }
        let scenes = UIApplication.shared.connectedScenes.compactMap { $0 as? UIWindowScene }
        let root = scenes.first(where: { $0.activationState == .foregroundActive })?.windows.first(where: \.isKeyWindow)?.rootViewController
            ?? scenes.first?.windows.first?.rootViewController
        var current = root
        while let presented = current?.presentedViewController {
            current = presented
        }
        return current
    }

    // MARK: - Annotations & Selection Tools

    private func presentSelection(_ target: PDFTextTarget) {
        let state = controller.currentState()
        let mode = state.s(path: "r.tool.mode", default: "")
        guard mode.isEmpty || mode == "selection" else { return }
        pdfSelection = target
        activeHostView?.showHighlights(selection: target, speech: litTarget, flows: lineFlows, spoken: lineSpoken)
        controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(state: state, updates: [
            "r.tool.mode": "selection", "r.tool.id": "", "r.pdf.select": false, "r.ttsHere": true,
            "r.tool.ink": [Any](), "r.tool.undo": [Any](), "r.tool.text": target.text,
            "r.tool.meaning": meaning(of: target.text, in: state),
        ]))
        lookUpFirstMeaning(of: target.text)
    }

    /// The meaning that already stands over [text] while the same words are only told of again; none for others.
    private func meaning(of text: String, in state: UiState) -> Any {
        guard state.s(path: "r.tool.mode", default: "") == "selection", state.s(path: "r.tool.text", default: "") == text
        else { return NSNull() }
        return state.value(path: "r.tool.meaning") ?? NSNull()
    }

    /// Reads a dictionary in and says how far it is meanwhile. One is read in at a time.
    private func importDictionary(_ urls: [URL]) {
        guard dictionaryImport == nil else { return }
        // Only the latest percent waits to be shown, and the screen takes a new one ten times a second at most.
        let (steps, feed) = AsyncStream.makeStream(of: Int.self, bufferingPolicy: .bufferingNewest(1))
        updateFields(["r.tool.importing": true, "dictionaryImportStatus": String(localized: "Importing dictionary…")])
        let shown = Task { @MainActor [weak self] in
            for await percent in steps {
                guard !Task.isCancelled else { return }
                self?.updateFields([
                    "dictionaryImportStatus": String(localized: "Importing dictionary (\(percent)%)…"),
                    "dictionaryImportPercent": Int32(percent),
                ])
                try? await Task.sleep(for: .milliseconds(100))
            }
        }
        dictionaryImport = Task { @MainActor [weak self, dictionaryStore] in
            let result = await Task.detached(priority: .userInitiated) {
                Result {
                    let source = try dictionaryStore.importFiles(urls) { feed.yield($0) }
                    return (id: source.id, name: source.name)
                }
            }.value
            feed.finish()
            shown.cancel()
            guard let self else { return }
            self.dictionaryImport = nil
            var updates: [String: Any] = ["r.tool.importing": false, "dictionaryImportPercent": NSNull()]
            switch result {
            case let .success(imported):
                self.controller.applyDictionarySources(sources: dictionaryStore.sources())
                updates["dictionaryImportStatus"] = String(localized: "Dictionary added: \(imported.name)")
                updates["r.tool.dictionary"] = imported.id
            case let .failure(error):
                updates["dictionaryImportStatus"] = error.localizedDescription
                updates["msgError"] = error.localizedDescription
            }
            self.updateFields(updates)
        }
    }

    private func updateFields(_ updates: [String: Any]) {
        controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(state: controller.currentState(), updates: updates))
    }

    /// What a dictionary on the device says first about the one word chosen, for the head of the menu
    /// over it. More words, no dictionary and a word it does not have leave the menu as it is.
    private func lookUpFirstMeaning(of text: String) {
        meaningTask?.cancel()
        meaningTask = nil
        guard let word = DictionaryMarkupKt.singleWord(text: text) else { return }
        let state = controller.currentState()
        let book = state.i(path: "r.book", default: 0)
        let preferred = (state.value(path: "r.tool.dictionary") as? NSNumber)?.int64Value
        let letters = pickedLetters(of: text)
        meaningTask = Task { @MainActor [weak self, dictionaryStore] in
            // While the handles are dragged the choice changes with every letter: it is asked about once it rests.
            try? await Task.sleep(for: .milliseconds(150))
            guard !Task.isCancelled else { return }
            let found = await Task.detached(priority: .userInitiated) {
                dictionaryStore.firstMeaning(of: word, letters: letters, preferredSourceId: preferred)
            }.value
            guard let self, let found, !Task.isCancelled else { return }
            let now = self.controller.currentState()
            guard now.i(path: "r.book", default: 0) == book, now.s(path: "r.tool.mode", default: "") == "selection",
                  now.s(path: "r.tool.text", default: "") == text else { return }
            self.controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(state: now, updates: [
                "r.tool.meaning": ["text": found.text, "source": found.source],
            ]))
        }
    }

    /// What the flowing page told of [text] when it was picked; nothing for other words and other pages.
    private func pickedLetters(of text: String) -> PickedLetters? {
        guard let page = activeHostView?.flowWebView, !page.isHidden, let letters = page.pickedLetters,
              letters.text == text else { return nil }
        return letters
    }

    private func clearTextSelection() {
        selectionTask?.cancel()
        selectionTask = nil
        pdfSelection = nil
        activeHostView?.showHighlights(selection: nil, speech: litTarget, flows: lineFlows, spoken: lineSpoken)
        activePdfView?.clearSelection()
        if case .flow = activeOpenedDocument { activeHostView?.flowWebView.clearSelection() }
    }

    private func selectedLineBoxes(page number: Int) -> [[Double]] {
        guard let target = pdfSelection, target.page == number,
              let page = activePdfDocument?.page(at: number - 1) else { return [] }
        return target.boxes(in: page)
    }

    private func updatePageMarks(numbers: [Int]) {
        guard let document = activePdfDocument, numbers != markedPages else { return }
        for mark in pageMarks { mark.page?.removeAnnotation(mark) }
        pageMarks = []
        markedPages = numbers
        // Match the shared selection menu's ochre, blue, green and pink swatches.
        let colors: [UIColor] = [0xD4A017, 0x2E5E8E, 0x3D7051, 0xB5527A].map { rgb in
            UIColor(red: CGFloat(rgb >> 16) / 255, green: CGFloat((rgb >> 8) & 255) / 255,
                    blue: CGFloat(rgb & 255) / 255, alpha: 0.45)
        }
        for row in annotations where numbers.contains(Int(row.page)) {
            guard let page = document.page(at: Int(row.page) - 1) else { continue }
            let crop = page.bounds(for: .cropBox)
            let kind: PDFAnnotationSubtype = switch row.style {
            case "strike": .strikeOut
            case "underline": .underline
            case "wavy": .ink
            case "box": .square
            default: .highlight
            }
            let color = colors.indices.contains(Int(row.colorIndex)) ? colors[Int(row.colorIndex)] : colors[0]
            let pieces = row.boxes.filter { $0.count == 4 && $0.allSatisfy(\.isFinite) }.map { box in
                CGRect(x: crop.minX + box[0], y: crop.maxY - box[3],
                       width: box[2] - box[0], height: box[3] - box[1]).intersection(crop)
            }
            // Joined here too, so a mark saved word by word is drawn as one. Its note shows once.
            let joined = PDFTextTarget.joinedByLine(pieces)
            for (index, bounds) in joined.enumerated() {
                let mark = PDFAnnotation(bounds: bounds, forType: kind, withProperties: nil)
                mark.color = kind == .highlight ? color : kind == .square ? color.withAlphaComponent(1) : .black
                if kind == .square {
                    // A frame's line is drawn inside its bounds, no thicker than small print can bear.
                    let border = PDFBorder()
                    border.lineWidth = min(1.5, max(0.5, bounds.height * 0.1))
                    mark.border = border
                }
                if kind == .ink {
                    // PDFKit has no squiggly subtype. Its ink paths are local to the annotation box.
                    let path = UIBezierPath()
                    let amplitude = min(1.25, bounds.height / 4)
                    path.move(to: CGPoint(x: 0, y: amplitude))
                    let waves = max(1, min(1_024, (bounds.width / 5).rounded()))
                    let step = bounds.width / (waves * 2)
                    for i in 0..<Int(waves * 2) {
                        let x = CGFloat(i) * step
                        path.addQuadCurve(to: CGPoint(x: x + step, y: amplitude),
                                          controlPoint: CGPoint(x: x + step / 2, y: i.isMultiple(of: 2) ? 2 * amplitude : 0))
                    }
                    mark.add(path)
                }
                if index == 0, !row.note.isEmpty { mark.contents = row.note }
                page.addAnnotation(mark)
                pageMarks.append(mark)
            }
            // A mark that has a note keeps a small ring beside its first words.
            if !row.note.isEmpty || !row.ink.isEmpty, let first = joined.first {
                let dot = PDFAnnotation(bounds: CGRect(x: first.maxX + 2, y: first.maxY - 8, width: 6, height: 6),
                                        forType: .circle, withProperties: nil)
                dot.color = .black
                page.addAnnotation(dot)
                pageMarks.append(dot)
            }
        }
    }

    private func rememberRemoved(bookId: String, marks: [CatalogAnnotationRecord] = [], bookmarks: [Int] = [], quotes: Int32 = 0) {
        guard !marks.isEmpty || !bookmarks.isEmpty || quotes > 0 else { return }
        // Only what was deleted last can be put back.
        if quotes == 0 { controller.forgetTakenQuotes() }
        removedBookId = bookId
        removedMarks = marks
        removedBookmarks = bookmarks
        controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(state: controller.currentState(), updates: [
            "r.removed": [
                "marks": Int32(marks.count),
                "bookmarks": Int32(bookmarks.count),
                "quotes": quotes,
            ],
        ]))
    }

    private func forgetRemoved() {
        controller.forgetTakenQuotes()
        removedBookId = nil
        removedMarks = []
        removedBookmarks = []
        removedBookmarkPlaces = [:]
        let cur = controller.currentState()
        if cur.value(path: "r.removed") != nil {
            controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(state: cur, updates: [
                "r.removed": NSNull(),
            ]))
        }
    }

    private func restoreRemoved() {
        controller.putQuotesBack()
        guard let book = bookById[activeBookUiId], removedBookId == book.id else {
            forgetRemoved()
            return
        }
        let marks = removedMarks
        let bookmarksToRestore = removedBookmarks
        let places = removedBookmarkPlaces
        forgetRemoved()
        if !marks.isEmpty {
            do {
                let db = try store.database()
                let existingIds = Set((try? db.annotations(bookId: book.id))?.map(\.id) ?? [])
                for record in marks where !existingIds.contains(record.id) {
                    try db.saveAnnotation(record, bookId: book.id)
                }
                syncBookAnnotations(for: book)
            } catch {
                showMessage(error.localizedDescription)
            }
        }
        if !bookmarksToRestore.isEmpty {
            bookById[activeBookUiId]?.bookmarkPlaces.merge(places) { kept, _ in kept }
            let current = Set(controller.currentState().ints(path: "r.bms").map { Int($0.int32Value) })
            let merged = current.union(bookmarksToRestore).sorted()
            controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(state: controller.currentState(), updates: [
                "r.bms": merged.map { KotlinInt(value: Int32($0)) },
            ]))
            persistAndSyncReaderState()
        }
    }

    private func loadSpokenNames() {
        guard let raw = defaults.string(forKey: Self.spokenNamesKey),
              let data = raw.data(using: .utf8),
              let decoded = try? JSONDecoder().decode([String: String].self, from: data) else {
            spokenNames = [:]
            speaker.spokenNames = [:]
            return
        }
        spokenNames = decoded
        speaker.spokenNames = decoded
    }

    private func persistSpokenNames() {
        if let data = try? JSONEncoder().encode(spokenNames),
           let raw = String(data: data, encoding: .utf8) {
            defaults.set(raw, forKey: Self.spokenNamesKey)
        }
    }

    private func syncSpokenNameEntries() {
        controller.replaceState(next: FumihaIosRootKt.updateSpokenNameEntriesInState(
            state: controller.currentState(),
            own: spokenNames
        ))
    }

    private func openVoicesSheet() {
        let preferred = Set(Locale.preferredLanguages.map { String($0.prefix(2)) })
        let filtered = AVSpeechSynthesisVoice.speechVoices().filter { voice in
            !voice.voiceTraits.contains(.isNoveltyVoice) && !voice.identifier.contains(".super-compact.")
        }
        let options = filtered
            .sorted { lhs, rhs in
                let lRank = BookSpeaker.qualityRank(id: lhs.identifier, quality: lhs.quality)
                let rRank = BookSpeaker.qualityRank(id: rhs.identifier, quality: rhs.quality)
                if lRank != rRank { return lRank > rRank }
                return BookSpeaker.voiceDisplayLabel(for: lhs)
                    .localizedStandardCompare(BookSpeaker.voiceDisplayLabel(for: rhs)) == .orderedAscending
            }
            .map { voice in
                DeviceVoice(
                    id: voice.identifier,
                    label: BookSpeaker.voiceDisplayLabel(for: voice),
                    preferred: preferred.contains(String(voice.language.prefix(2)))
                )
            }
        syncSpokenNameEntries()
        controller.showVoices(options: options)
    }

    private func syncBookAnnotations(for book: Book) {
        annotations = keptAnnotations(of: book)
        let mapped = annotations.map { row in
            ReaderResult(
                id: row.id,
                text: row.quote,
                page: row.page,
                style: row.style,
                colorIndex: row.colorIndex,
                chapter: row.chapter,
                createdAt: row.createdAt,
                note: row.note,
                quote: row.quote,
                ink: NoteInkKt.openedNoteInk(saved: row.ink)
            )
        }
        controller.applyAnnotations(annotations: mapped)
        numberMarks()
        markedPages = []
        let state = controller.currentState()
        let page = Int(state.i(path: "r.page", default: 1))
        updatePageMarks(numbers: PdfRenderOptions(state: state).spread ? [page, page + 1] : [page])
        activeHostView?.invalidateMarks()
    }

    /// The book's marks. In the open EPUB each is given the chapter it lies in, whichever device made it.
    private func keptAnnotations(of book: Book) -> [CatalogAnnotationRecord] {
        let rows = (try? store.database().annotations(bookId: book.id)) ?? []
        guard let flow = activeFlow, flow.positions != nil else { return rows }
        return rows.map { row in
            var row = row
            if flow.words != nil, let own = flow.own(row.locator) { row.fields["locator"] = own.json }
            row.chapterPage = flow.place(of: row.locator).map { Int32($0.page) }
            return row
        }.sorted { $0.page != $1.page ? $0.page < $1.page : $0.createdAt > $1.createdAt }
    }

    /// Gives each mark in an EPUB the position it is shown under, and one kept by its chapter alone
    /// the place both apps read. That takes the chapter's text, which is read away from the screen;
    /// until then such a mark shows its chapter's first position.
    private func numberMarks() {
        markNumbersTask?.cancel()
        guard let positions, case let .flow(flow) = activeOpenedDocument, !annotations.isEmpty else { return }
        let bookId = activeBookUiId
        let marks = annotations.map {
            (id: $0.id, page: Int($0.page), quote: $0.quote, offset: ($0.fields["flowOffset"] as? NSNumber)?.intValue ?? -1, place: $0.locator)
        }
        let chapters = Dictionary(uniqueKeysWithValues: Set(marks.map(\.page)).compactMap { page in
            flow.chapters.indices.contains(page - 1) ? (page, flow.chapters[page - 1]) : nil
        })
        markNumbersTask = Task { [weak self] in
            let (numbers, found) = await Task.detached(priority: .utility) {
                var numbers: [String: Int32] = [:]
                var found: [String: BookLocator] = [:]
                for mark in marks {
                    var place = mark.place
                    if place == nil, let chapter = chapters[mark.page] {
                        place = positions.locator(page: mark.page, chapter: chapter, quote: mark.quote, offset: mark.offset)
                        found[mark.id] = place
                    }
                    numbers[mark.id] = Int32(place?.number ?? positions.number(page: mark.page, at: place?.share ?? 0))
                }
                return (numbers, found)
            }.value
            guard let self, !Task.isCancelled, self.activeBookUiId == bookId else { return }
            self.keepPlaces(found)
            self.controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(
                state: self.controller.currentState(), updates: ["r.pos.marks": numbers]
            ))
        }
    }

    private var markNumbersTask: Task<Void, Never>?

    /// Writes the places found for marks that were kept by their chapter alone.
    private func keepPlaces(_ found: [String: BookLocator]) {
        guard !found.isEmpty, let book = bookById[activeBookUiId], let db = try? store.database() else { return }
        for index in annotations.indices {
            guard let place = found[annotations[index].id], let number = place.number else { continue }
            var row = annotations[index]
            row.chapterPage = row.page
            row.fields["page"] = number
            row.fields["locator"] = place.json
            guard (try? db.saveAnnotation(row, bookId: book.id)) != nil else { continue }
            annotations[index] = row
        }
    }

    /// A mark [made] just now is kept first and then drawn over its words; one that is changed changes at once.
    private func saveMark(_ record: CatalogAnnotationRecord, book: Book, made: Bool = false) {
        do {
            try store.database().saveAnnotation(record, bookId: book.id)
            if made, !motionIsDown {
                if case .flow = activeOpenedDocument {
                    madeMark = record.id
                } else if let pdfSelection {
                    activeHostView?.sweepMark(on: pdfSelection)
                }
            }
            syncBookAnnotations(for: book)
            _ = handleAnnotationAction(command: "dismissTool", payload: "", state: controller.currentState())
        } catch { showMessage(error.localizedDescription) }
    }

    /// Puts the words of the note just kept on [mark], or on the mark made last, into the notebook, where
    /// the note's page was asked to. The note is in the store already: a quote that finds no place
    /// leaves it kept, and the page says which of the two there is. The wish is taken back at once.
    private func addQuoteOfNote(mark: String, state: UiState) {
        guard state.b(path: "r.tool.quoteToo", default: false) else { return }
        controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(state: state, updates: ["r.tool.quoteToo": false]))
        let row = mark == "new" ? annotations.max { $0.createdAt < $1.createdAt } : annotations.first { $0.id == mark }
        guard let row, let book = bookById[activeBookUiId] else { return }
        let quote = row.quote.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !quote.isEmpty else { return }
        let ofNote = row.note.isEmpty && row.ink.isEmpty ? "" : row.id
        func sayNoteKept(alone: Bool) {
            guard !ofNote.isEmpty else { return }
            controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(
                state: controller.currentState(), updates: ["r.noteKept": ofNote, "r.noteKeptAlone": alone]))
        }
        guard let db = try? store.database() else { return sayNoteKept(alone: true) }
        let chapter = Int(max(1, row.page))
        let place = row.locator ?? activeFlow.flatMap { flow in
            flow.chapters.indices.contains(chapter - 1) ? flow.positions?.locator(
                page: chapter, chapter: flow.chapters[chapter - 1], quote: quote,
                offset: (row.fields["flowOffset"] as? NSNumber)?.intValue ?? -1
            ) : nil
        }
        let page = Int32(place?.number ?? chapter)
        let location = place?.citation(text: quote) ?? ""
        // The label says the page the reader sees. A flowing book is counted by its own positions,
        // which stand a little ahead of the pages on the screen, and the note read higher than the foot.
        let pageLabel = state.b(path: "r.epub", default: false)
            ? "\(state.shownPageOf(page: page))"
            : "s. \(page)"
        let nowMs = Int64((Date().timeIntervalSince1970 * 1000.0).rounded())
        let into = quoteNotebookId(in: db, book: book) ?? ensureBookNotebookId(in: db, book: book, state: state, nowMs: nowMs)
        let id = "q-\(UUID().uuidString.lowercased())"
        // The notebook a window owns receives the quote there.
        if NotebookWindowCoordinator.shared.isTaken(into) {
            _ = NotebookWindowCoordinator.shared.perform(into, .quote(NotebookQuote(
                id: id, text: quote, bookKey: book.id, bookTitle: book.title, page: page, location: location, pageLabel: pageLabel)))
            return sayNoteKept(alone: false)
        }
        controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(
            state: controller.currentState(), updates: ["r.noteKept": "", "r.scrapToast": NSNull()]))
        // The first notebook of all may have just been made for it.
        if !state.studyNotebooks().contains(where: { $0.id == into }) { refreshStudyNotebooks() }
        controller.addQuote(notebookId: into, id: id, text: quote, bookKey: book.id, bookTitle: book.title,
                            page: page, location: location, pageLabel: pageLabel, ofNote: ofNote)
    }

    private func handleAnnotationAction(command: String, payload: String, state: UiState) -> Bool {
        let book = bookById[activeBookUiId]
        let nowMs = Int64((Date().timeIntervalSince1970 * 1000.0).rounded())

        switch command {
        case "dismissTool":
            let prevMode = state.s(path: "r.tool.mode", default: "")
            let wasTranslating = prevMode == "translate"
            if prevMode == "relink" { pendingRelink = nil }
            // A pack asked for goes on coming after the sheet is closed; its arrival is said over the page.
            if wasTranslating && state.s(path: "r.translate.coming", default: "").isEmpty { translateTask?.cancel() }
            controller.flowSelectionBottom = nil
            controller.flowSelectionTop = nil
            clearTextSelection()
            controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(state: state, updates: [
                "r.tool.mode": "",
                "r.tool.text": "",
                "r.tool.id": "",
                "r.tool.note": "",
                "r.tool.definition": "",
                "r.tool.name": "",
                "r.tool.reading": "",
                "r.tool.nameOwn": false,
                "r.tool.relinkMatches": [Any](),
                "r.tool.ink": [Any](), "r.tool.undo": [Any](), "r.pdf.select": false,
            ]))
            if prevMode == "name" && nameFromVoices {
                nameFromVoices = false
                openVoicesSheet()
            }
            if wasTranslating && state.s(path: "r.split", default: "") == "translate" {
                translateCurrentPage(allowDownload: false)
            }
            return true

        case "markSelection", "saveMark":
            guard let book else { return true }
            let quote = state.s(path: "r.tool.text", default: "").trimmingCharacters(in: .whitespacesAndNewlines)
            guard !quote.isEmpty else { return true }
            let existingId = state.s(path: "r.tool.id", default: "")
            let style = command == "saveMark" ? "highlight" : (payload.isEmpty ? "highlight" : payload)
            let colorIndex = ReadingRecordsKt.markHasColour(style: style) && state.color ? state.i(path: "r.hlc", default: 0) : -1
            let page = pdfSelection.map { Int32($0.page) } ?? state.i(path: "r.page", default: 1)
            let chapter = state.document.chapters.last(where: { $0.page <= page })?.title ?? ""
            var record: CatalogAnnotationRecord
            if !existingId.isEmpty {
                guard let existing = annotations.first(where: { $0.id == existingId }) else { return true }
                record = existing
            } else {
                record = CatalogAnnotationRecord(id: "ann-\(UUID().uuidString.lowercased())", fields: [
                    "page": page, "text": quote, "chapter": chapter, "createdAt": nowMs,
                    "boxes": selectedLineBoxes(page: Int(page)),
                    "note": command == "saveMark" ? payload.trimmingCharacters(in: .whitespacesAndNewlines) : "",
                    "ink": NoteInkKt.noteInkFields(state: state),
                ])
                if case .flow = activeOpenedDocument {
                    record.fields["flowOffset"] = state.i(path: "r.tool.flowOffset", default: -1)
                }
            }
            record.fields["style"] = style
            record.fields["hlc"] = colorIndex
            saveMark(record, book: book, made: existingId.isEmpty)
            return true

        case "annotationInspect":
            guard let row = annotations.first(where: { $0.id == payload }) else { return true }
            var updates: [String: Any] = [
                "r.tool.mode": "annotation",
                "r.tool.id": row.id,
                "r.tool.text": row.quote,
                "r.tool.note": row.note,
                "r.tool.ink": NoteInkKt.openedNoteInk(saved: row.ink),
                "r.tool.undo": [Any](),
                "r.tool.color": ReadingRecordsKt.markHasColour(style: row.style) ? row.colorIndex : -1,
                "r.tool.style": row.style,
                "r.menu": false,
            ]
            // A mark that has a note shows it first, as it was written; its Edit opens the field and pad.
            if !row.note.isEmpty || !row.ink.isEmpty {
                updates["r.tool.mode"] = "annotationNote"
                updates["r.tool.draft"] = row.note
                updates["r.tool.inkBefore"] = NoteInkKt.openedNoteInk(saved: row.ink)
                updates["r.tool.noteRead"] = true
                updates["r.tool.quoteToo"] = false
                updates["r.tool.quoteAsked"] = false
            }
            controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(state: state, updates: updates))
            return true

        case "annotationEdit":
            let targetId = state.s(path: "r.tool.id", default: "")
            guard let book, var row = annotations.first(where: { $0.id == targetId }) else { return true }
            row.fields["note"] = payload.trimmingCharacters(in: .whitespacesAndNewlines)
            row.fields["ink"] = NoteInkKt.noteInkFields(state: state)
            saveMark(row, book: book)
            return true

        case "markToNotebook":
            let targetId = state.s(path: "r.tool.id", default: "")
            guard let book, let row = annotations.first(where: { $0.id == targetId }),
                  !row.note.isEmpty || !row.ink.isEmpty, let db = try? store.database() else { return true }
            let quote = row.quote.trimmingCharacters(in: .whitespacesAndNewlines)
            guard !quote.isEmpty else { return true }
            let into = quoteNotebookId(in: db, book: book) ?? ensureBookNotebookId(in: db, book: book, state: state, nowMs: nowMs)
            let page = Int32(max(1, row.page))
            let location = row.locator?.citation(text: quote) ?? ""
            // What stands in the card goes in, as it stands there; the mark itself keeps its note.
            let note = (state.value(path: "r.tool.draft") as? String) ?? row.note
            let draftInk = (state.value(path: "r.tool.ink") as? [[String: Any]]) ?? row.ink
            // The notebook takes the hand's lines in one box, as the marks draw them.
            let ink = NoteInkKt.wholeNoteInk(strokes: NoteInkKt.openedNoteInk(saved: draftInk))
            let inkPayload = (try? JSONSerialization.data(withJSONObject: ink))
                .flatMap { String(data: $0, encoding: .utf8) } ?? ""
            controller.markToNotebook(
                notebookId: into, entryId: "entry-\(UUID().uuidString.lowercased())",
                quote: quote, note: note, bookId: book.id, bookTitle: book.title,
                page: page, location: location, inkPayload: inkPayload
            )
            return true

        case "annotationGo":
            guard let row = annotations.first(where: { $0.id == payload }) else { return true }
            lightWords(on: Int(row.page), boxes: row.boxes)
            // A flowing book is one page per chapter: it is turned to the screen the words are on.
            jump(to: row.page, target: flowTarget(of: row))
            // A note is a jump: the page it was read from is where "Go back" returns.
            rememberJump(from: state)
            controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(state: controller.currentState(), updates: [
                "r.tool.mode": "",
                "r.tool.id": "",
                "r.tool.text": "",
                "r.tool.note": "",
                "r.panel": NSNull(),
                "r.menu": false,
            ]))
            persistAndSyncReaderState()
            return true

        case "annotationDelete", "annotationDeleteBatch":
            guard let book else { return true }
            let ids = command == "annotationDeleteBatch" ? Array(state.visibleSelectedNoteIds()) : [payload]
            let withQuotes = command == "annotationDeleteBatch" && payload == "quotes" && !state.visibleSelectedQuotes().isEmpty
            guard !ids.isEmpty || withQuotes else { return true }
            let elsewhere = withQuotes && controller.choosesQuotesElsewhere()
            let existing = (try? store.database().annotations(bookId: book.id)) ?? annotations
            let idSet = Set(ids)
            let removed = existing.filter { idSet.contains($0.id) }
            do {
                try store.database().deleteAnnotations(ids: ids, bookId: book.id)
                let quotes = withQuotes ? controller.takeChosenQuotes() : 0
                syncBookAnnotations(for: book)
                controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(state: controller.currentState(), updates: [
                    "r.tool.mode": "", "r.tool.id": "", "r.tool.text": "", "r.tool.note": "",
                    "r.tool.ink": [Any](), "r.tool.undo": [Any](),
                    "r.notes.selected": [String](), "r.notes.select": false, "r.notes.confirmDelete": false,
                ]))
                rememberRemoved(bookId: book.id, marks: removed, quotes: quotes)
                if elsewhere {
                    showMessage(String(localized: "Quotes in a notebook that is open in another window were left there."))
                }
            } catch { showMessage(error.localizedDescription) }
            return true

        case "removedRestore":
            restoreRemoved()
            return true

        case "removedDismiss":
            forgetRemoved()
            return true

        case "copySelection":
            let text = state.s(path: "r.tool.text", default: "")
            if !text.isEmpty { UIPasteboard.general.string = text }
            return handleAnnotationAction(command: "dismissTool", payload: "", state: state)

        case "findSelection":
            clearTextSelection()
            let text = state.s(path: "r.tool.text", default: "").trimmingCharacters(in: .whitespacesAndNewlines)
            controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(state: state, updates: [
                "r.tool.mode": "",
                "r.find": text,
                "r.panel": "toc",
                "r.toc": "find",
                "r.menu": true,
            ]))
            if !text.isEmpty {
                search(controller.currentState())
            }
            return true

        case "shareSelection":
            let text = state.s(path: "r.tool.text", default: "")
            guard !text.isEmpty, let presenter = topViewController() else { return true }
            let activity = UIActivityViewController(activityItems: [text], applicationActivities: nil)
            if let popover = activity.popoverPresentationController {
                popover.sourceView = presenter.view
                popover.sourceRect = CGRect(x: presenter.view.bounds.midX, y: presenter.view.bounds.midY, width: 1, height: 1)
                popover.permittedArrowDirections = []
            }
            presenter.present(activity, animated: true)
            return true

        case "scrapAdd":
            clearTextSelection()
            let quote = state.s(path: "r.tool.text", default: "").trimmingCharacters(in: .whitespacesAndNewlines)
            guard !quote.isEmpty, let db = try? store.database() else { return true }
            let nowMs = Int64((Date().timeIntervalSince1970 * 1000.0).rounded())
            // On a phone the quote goes in by itself, into the notebook last chosen for this book's quotes.
            let staysOnPage = payload == "page"
            let chosen = staysOnPage ? quoteNotebookId(in: db, book: book) : nil
            let activeId = chosen ?? ensureBookNotebookId(in: db, book: book, state: state, nowMs: nowMs)
            let chapter = Int(max(1, state.i(path: "r.page", default: 1)))
            let place = activeFlow.flatMap { flow in
                flow.chapters.indices.contains(chapter - 1) ? flow.positions?.locator(
                    page: chapter, chapter: flow.chapters[chapter - 1], quote: quote,
                    offset: Int(state.i(path: "r.tool.flowOffset", default: -1))
                ) : nil
            }
            let page = Int32(place?.number ?? chapter)
            let location = place?.citation(text: quote) ?? ""
            let pageLabel = state.b(path: "r.epub", default: false) ? "\(state.shownPage)" : "s. \(page)"
            // The notebook a window owns receives the quote there; this window keeps none of it.
            if NotebookWindowCoordinator.shared.isTaken(activeId) {
                _ = NotebookWindowCoordinator.shared.perform(activeId, .quote(NotebookQuote(
                    id: "q-\(UUID().uuidString.lowercased())",
                    text: quote,
                    bookKey: book?.id ?? "",
                    bookTitle: book?.title ?? "",
                    page: page,
                    location: location,
                    pageLabel: pageLabel
                )))
                controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(state: state, updates: [
                    "r.tool.mode": "",
                    "r.tool.text": "",
                    "r.menu": false,
                    "r.panel": NSNull(),
                ]))
                return true
            }
            if staysOnPage {
                // The words are let go at once, so a second touch finds nothing to add.
                controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(state: state, updates: [
                    "r.tool.mode": "",
                    "r.tool.text": "",
                    "r.menu": false,
                    "r.panel": NSNull(),
                    "r.scrapToast": NSNull(),
                ]))
                // The first notebook of all may have just been made for it.
                if !state.studyNotebooks().contains(where: { $0.id == activeId }) { refreshStudyNotebooks() }
                controller.addQuote(
                    notebookId: activeId,
                    id: "q-\(UUID().uuidString.lowercased())",
                    text: quote,
                    bookKey: book?.id ?? "",
                    bookTitle: book?.title ?? "",
                    page: page,
                    location: location,
                    pageLabel: pageLabel,
                    ofNote: ""
                )
                return true
            }
            refreshStudyNotebooks(preferredActiveId: activeId)
            openNotebookInMain(activeId, reload: false)
            controller.stageScrapQuote(
                id: "q-\(UUID().uuidString.lowercased())",
                text: quote,
                bookKey: book?.id ?? "",
                bookTitle: book?.title ?? "",
                page: page,
                location: location,
                pageLabel: pageLabel
            )
            if payload == "split" {
                let style = state.s(path: "r.splitStyle", default: "h")
                controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(state: controller.currentState(), updates: [
                    "r.split": "text",
                    "r.splitStyle": style.isEmpty ? "h" : style,
                    "r.scrap.highlights": false,
                    "r.pen.on": false,
                    "r.menu": false,
                    "r.panel": NSNull(),
                    "r.tool.mode": "",
                    "r.tool.text": "",
                    "r.scrapToast": NSNull(),
                ]))
            } else {
                controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(state: controller.currentState(), updates: [
                    "r.scrap.full": true,
                    "r.pen.on": false,
                    "r.menu": false,
                    "r.panel": NSNull(),
                    "r.tool.mode": "",
                    "r.tool.text": "",
                ]))
            }
            return true

        case "quoteInto":
            // Which notebook this book's quotes go to, or the one they are to go to from now on. None is made for the asking.
            guard let book, let db = try? store.database() else { return true }
            if !payload.isEmpty { defaults.set(payload, forKey: quoteNotebookKey(book)) }
            let into = quoteNotebookId(in: db, book: book) ?? bookNotebookId(in: db, book: book, state: state)
            let named = into.flatMap { id in (try? db.studyNotebooks(binned: false))?.first { $0.id == id }?.title }
            controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(state: state, updates: [
                "r.quoteInto": ["id": into ?? "", "title": named ?? book.title],
            ]))
            return true

        case "quoteOfNote":
            addQuoteOfNote(mark: payload, state: state)
            return true

        case "scrapMove":
            guard controller.quoteWasJustAdded() else { return true }
            let target = payload == "new" ? controller.lastMadeNotebook() : payload
            controller.reduceAction(action: "scrapToastChange:false")
            guard !target.isEmpty else { return true }
            if let book { defaults.set(target, forKey: quoteNotebookKey(book)) }
            controller.moveAddedQuote(notebookId: target)
            return true

        case "scrapToastBeside":
            let addedTo = state.s(path: "r.scrapToast.noteId", default: "")
            guard !addedTo.isEmpty else { return true }
            let addedPage = state.i(path: "r.scrapToast.page", default: 0)
            controller.requestScrapSelection(
                notebookId: addedTo, page: addedPage, itemId: state.s(path: "r.scrapToast.itemId", default: "")
            )
            if ["doc", "other"].contains(state.s(path: "r.split", default: "")) { closeComparison(state: state) }
            controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(state: controller.currentState(), updates: [
                "r.scrapToast": NSNull(),
                "r.split": "text",
                "r.scrap.highlights": false,
                "r.pen.on": false,
                "r.menu": false,
                "r.panel": NSNull(),
            ]))
            controller.reduceAction(action: "splitTab:side")
            controller.reduceAction(action: "noteOpened:\(addedTo)")
            refreshStudyNotebooks(preferredActiveId: addedTo)
            openNotebookInMain(addedTo, reload: false)
            return true

        case "scrapToastDismiss":
            controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(state: state, updates: ["r.scrapToast": NSNull()]))
            return true

        case "scrapToastUndo":
            let noteId = state.s(path: "r.scrapToast.noteId", default: "")
            let pageIdx = state.i(path: "r.scrapToast.page", default: 0)
            let itemId = state.s(path: "r.scrapToast.itemId", default: "")
            if controller.undoOpenScrapbookIfMatching(notebookId: noteId, pageIndex: pageIdx) {
                showMessage(String(localized: "Notebook addition undone"))
            } else if !itemId.isEmpty, let db = try? store.database() {
                try? db.deleteStudyEntry(id: itemId)
                refreshStudyNotebooks(preferredActiveId: noteId.isEmpty ? nil : noteId)
                showMessage(String(localized: "Undone."))
            }
            controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(state: controller.currentState(), updates: ["r.scrapToast": NSNull()]))
            return true

        case "scrapToastOpen":
            let parts = payload.split(separator: ":", maxSplits: 2, omittingEmptySubsequences: false)
            let argNote = parts.first.map(String.init) ?? ""
            let targetNote = argNote.isEmpty ? state.s(path: "r.scrapToast.noteId", default: "") : argNote
            let targetPage = parts.count >= 2 ? (Int32(parts[1]) ?? state.i(path: "r.scrapToast.page", default: 0)) : state.i(path: "r.scrapToast.page", default: 0)
            let targetItem = parts.count >= 3 ? String(parts[2]) : state.s(path: "r.scrapToast.itemId", default: "")
            controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(state: state, updates: [
                "r.scrapToast": NSNull(),
                "r.panel": NSNull(),
                "r.menu": false,
            ]))
            if !targetNote.isEmpty, let db = try? store.database() {
                if let targetNb = (try? db.studyNotebooks(binned: false))?.first(where: { $0.id == targetNote }) {
                    if NotebookWindowCoordinator.shared.isTaken(targetNb.id) {
                        NotebookWindowCoordinator.shared.owner(targetNb.id)?.bringToFront()
                        return true
                    }
                    controller.requestScrapSelection(notebookId: targetNb.id, page: targetPage, itemId: targetItem)
                    defaults.set(Int(targetPage), forKey: "notes.page.\(targetNb.id)")
                    controller.reduceAction(action: "noteOpen:\(targetNb.id)")
                    refreshStudyNotebooks(preferredActiveId: targetNb.id)
                    openNotebookInMain(targetNb.id, reload: false)
                }
            }
            return true

        default:
            return false
        }
    }

    // MARK: - Book Map, Ink Marks, Lasso & TXT Encoding

    private func textEncodingKey(_ book: Book) -> String { "fumiha.book.encoding.v1.\(book.id)" }

    /// The encoding chosen for every text file, before each could have its own.
    private var textEncodingForAll: String {
        TextEncodingKt.textEncoding(ofBook: nil, forAll: defaults.dictionary(forKey: Self.prefsStorageKey)?["r.a.enc"] as? String)
    }

    private func textEncoding(of book: Book) -> String {
        TextEncodingKt.textEncoding(ofBook: defaults.string(forKey: textEncodingKey(book)), forAll: textEncodingForAll)
    }

    /// Keeps the encoding chosen for the open text file, or for all of them when none is open.
    private func keepTextEncoding(_ encoding: String) {
        if let book = bookById[activeBookUiId], book.format.uppercased() == "TXT" {
            defaults.set(encoding, forKey: textEncodingKey(book))
        } else {
            var saved = defaults.dictionary(forKey: Self.prefsStorageKey) ?? [:]
            saved["r.a.enc"] = encoding
            defaults.set(saved, forKey: Self.prefsStorageKey)
        }
    }

    private func reloadTxtEncoding(_ encoding: String) {
        guard let book = bookById[activeBookUiId],
              book.format.uppercased() == "TXT",
              let opened = try? BookDocumentLoader.open(
                  url: store.bookFile(book),
                  format: .txt,
                  fallbackTitle: book.title,
                  textEncoding: encoding
              ) else { return }
        activeOpenedDocument = opened
        activeHostView?.flowWebView.invalidateChapter()
        let current = controller.currentState()
        let page = Int(current.i(path: "r.page", default: 1))
        let progress = readingPosition?.page == page ? readingPosition.map { KotlinInt(value: Int32($0.percent)) } : nil
        let updated = FumihaIosRootKt.refreshDocumentTimelineInState(
            state: current,
            pages: Int32(opened.pageCount),
            chapters: opened.chapters(),
            progress: progress
        )
        controller.replaceState(next: updated)
        persistAndSyncReaderState()
    }

    private func handleBookMapAction(command: String, payload: String, state: UiState) -> Bool {
        switch command {
        case "bookMap":
            openBookMap(state: state, preserveReturn: false)
            return true
        case "bookMapSeek":
            if let value = Int(payload) {
                let pages = max(1, Int(state.document.pages))
                let isFlow = activeOpenedDocument?.isFixedLayout == false
                if let positions {
                    jump(toPlace: positions.place(share: Double(max(0, min(100, value))) / 100))
                    persistAndSyncReaderState()
                    openBookMap(state: controller.currentState(), preserveReturn: true)
                    return true
                }
                let targetPage = isFlow
                    ? max(1, min(pages, Int((Double(max(0, min(100, value))) / 100.0 * Double(pages - 1)).rounded()) + 1))
                    : max(1, min(pages, value))
                currentRegionIndex = 0
                controller.reduceAction(action: "jump:\(targetPage)")
                persistAndSyncReaderState()
                openBookMap(state: controller.currentState(), preserveReturn: true)
            }
            return true
        case "bookMapReturn":
            if let ret = bookMapReturnPage {
                currentRegionIndex = 0
                controller.reduceAction(action: "jump:\(ret)")
                persistAndSyncReaderState()
                openBookMap(state: controller.currentState(), preserveReturn: true)
            }
            return true
        case "bookMapEntry":
            if let idx = Int(payload), bookMapEntries.indices.contains(idx) {
                let entry = bookMapEntries[idx]
                let target = bookMapTargets[idx]
                closeBookMapState()
                jump(to: max(1, entry.page), target: target)
                controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(state: controller.currentState(), updates: [
                    "r.menu": false,
                    "r.panel": NSNull(),
                ]))
                persistAndSyncReaderState()
            }
            return true
        case "closeBookMap":
            closeBookMapState()
            return true
        default:
            return false
        }
    }

    private func closeBookMapState() {
        controller.closeBookMap()
        bookMapReturnPage = nil
        bookMapEntries = []
        bookMapTargets = [:]
    }

    private func openBookMap(state: UiState, preserveReturn: Bool) {
        guard let book = bookById[activeBookUiId], let opened = activeOpenedDocument else { return }
        let pages = max(1, opened.pageCount)
        let currentPage = max(1, min(pages, Int(state.i(path: "r.page", default: 1))))
        let isFlow = !opened.isFixedLayout
        let progress = Int(state.i(path: "r.progress", default: 0))
        if !preserveReturn || bookMapReturnPage == nil {
            bookMapReturnPage = currentPage
        }
        let returnPage = bookMapReturnPage ?? currentPage

        func normProgress(_ page: Int) -> Double {
            if let positions { return positions.share(page: page, through: 0) }
            guard pages > 1 else { return 0.0 }
            return Double(max(1, min(pages, page)) - 1) / Double(pages - 1)
        }

        var entries: [SharedBookMapEntry] = []
        let chapters = opened.chapters()
        if !chapters.isEmpty {
            for ch in chapters {
                let p = max(1, min(pages, Int(ch.page)))
                entries.append(SharedBookMapEntry(
                    kind: .section,
                    progress: normProgress(p),
                    page: Int32(p),
                    label: ch.title,
                    endPage: Int32(p)
                ))
            }
        } else if pages > 1 {
            var start = 1
            while start <= pages {
                let end = min(pages, start + 9)
                entries.append(SharedBookMapEntry(
                    kind: .pages,
                    progress: normProgress(start),
                    page: Int32(start),
                    label: "",
                    endPage: Int32(end)
                ))
                start += 10
            }
        }

        // A bookmark or a mark of an EPUB lies inside a chapter, and its row leads there.
        var inside: [(entry: SharedBookMapEntry, target: FlowWebReaderView.Target)] = []
        for number in book.bookmarks.sorted() {
            let place = bookmarkPlace(number, in: book)
            let page = place?.page ?? number
            guard page >= 1, page <= pages else { continue }
            let entry = SharedBookMapEntry(
                kind: .bookmark,
                progress: place.flatMap { positions?.share(page: $0.page, through: $0.at) } ?? normProgress(page),
                page: Int32(page),
                label: "",
                endPage: Int32(page)
            )
            entries.append(entry)
            if let target = bookmarkTarget(number)?.target { inside.append((entry, target)) }
        }

        for row in annotations {
            let p = max(1, min(pages, Int(row.page)))
            let kind: SharedMapMark = row.note.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty ? .highlight : .note
            let label = row.note.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty ? row.quote : row.note
            let target = flowTarget(of: row)
            let entry = SharedBookMapEntry(
                kind: kind,
                progress: target.flatMap { positions?.share(page: p, through: $0.share) } ?? normProgress(p),
                page: Int32(p),
                label: label,
                endPage: Int32(p)
            )
            entries.append(entry)
            if let target { inside.append((entry, target)) }
        }

        if let inkSlots = try? store.database().readerAttachments(bookId: book.id, kind: "ink") {
            for (slot, raw) in inkSlots where slot != "notebook" {
                guard let rawInt = Int(slot), rawInt > 0,
                      !ReaderNotesExporter.decodeInk(raw).isEmpty else { continue }
                let p = max(1, min(pages, Int(UiStateKt.inkSheetPage(sheet: Int32(rawInt)))))
                entries.append(SharedBookMapEntry(
                    kind: .ink,
                    progress: normProgress(p),
                    page: Int32(p),
                    label: "",
                    endPage: Int32(p)
                ))
            }
        }

        entries.sort { a, b in
            if a.page != b.page { return a.page < b.page }
            if a.kind == b.kind { return a.progress < b.progress }
            return a.kind.ordinal < b.kind.ordinal
        }
        bookMapEntries = entries
        bookMapTargets = Dictionary(uniqueKeysWithValues: inside.compactMap { row in
            entries.firstIndex { $0 === row.entry }.map { ($0, row.target) }
        })

        let visitedSet = visitedPagesByBook[book.id] ?? [currentPage]
        let visitedSlots: [KotlinInt] = visitedSet.map { p -> KotlinInt in
            if isFlow {
                let slot = min(99, max(0, ((p - 1) * 100) / pages))
                return KotlinInt(value: Int32(slot))
            }
            return KotlinInt(value: Int32(max(0, p - 1)))
        }

        controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(state: state, updates: [
            "r.menu": false,
            "r.panel": NSNull(),
        ]))
        controller.showBookMap(
            title: book.title.isEmpty ? book.filename : book.title,
            progress: Int32(progress),
            page: Int32(currentPage),
            pages: Int32(pages),
            epub: isFlow,
            canReturn: currentPage != returnPage,
            entries: entries,
            visitedPages: visitedSlots
        )
    }

    private func handleInkGoAction(payload: String, state: UiState) {
        if payload == "notebook" {
            // An old bookmark to the drawing split now opens the book's own notebook beside it.
            controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(state: state, updates: [
                "r.split": "text",
                "r.scrap.highlights": false,
                "r.pen.on": false,
                "r.menu": false,
                "r.panel": NSNull(),
            ]))
            if let db = try? store.database() {
                let nowMs = Int64((Date().timeIntervalSince1970 * 1000.0).rounded())
                let activeId = ensureBookNotebookId(
                    in: db, book: bookById[activeBookUiId], state: controller.currentState(), nowMs: nowMs
                )
                controller.reduceAction(action: "noteOpened:\(activeId)")
                refreshStudyNotebooks(preferredActiveId: activeId)
                openNotebookInMain(activeId, reload: false)
            }
            return
        }
        guard let rawInt = Int32(payload), rawInt > 0 else { return }
        let pages = max(1, state.document.pages)
        let page = max(1, min(pages, UiStateKt.inkSheetPage(sheet: rawInt)))
        jump(to: page, target: flowTarget(ofSheet: rawInt))
        rememberJump(from: state)
        controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(state: controller.currentState(), updates: [
            "r.pdf.layout": "page",
            "r.pdf.zoom": "fit",
            "r.pdf.column": 0,
            "r.pdf.grid": 1,
            "r.pdf.panX": 0.0,
            "r.pdf.panY": 0.0,
            "r.menu": false,
            "r.panel": NSNull(),
        ]))
        persistAndSyncReaderState()
    }

    private func refreshLibrarySearchResults(state: UiState) {
        let query = state.s(path: "q.text", default: "").trimmingCharacters(in: .whitespacesAndNewlines)
        let terms = query.split(whereSeparator: { $0.isWhitespace }).map(String.init).filter { !$0.isEmpty }
        guard let db = try? store.database() else { return }

        let allNotes = (try? db.allAnnotations()) ?? []
        catalogNoteTargets.removeAll()
        var noteResults: [CatalogNoteResult] = []
        for entry in allNotes where !removedBookIds.contains(entry.bookId) {
            guard let uiId = idByBookKey[entry.bookId] else { continue }
            let bookTitle = bookById[uiId]?.title ?? ""
            let haystack = "\(entry.record.quote) \(entry.record.note) \(bookTitle)"
            guard terms.allSatisfy({ haystack.localizedCaseInsensitiveContains($0) }) else { continue }
            let key = "\(uiId):\(entry.record.id)"
            catalogNoteTargets[key] = (uiId, Int(entry.record.page), entry.record.citation)
            noteResults.append(FumihaIosRootKt.makeCatalogNoteResult(
                id: key,
                book: uiId,
                page: entry.record.page > 0 ? KotlinInt(value: Int32(entry.record.page)) : nil,
                kind: entry.record.style,
                quote: entry.record.quote,
                note: entry.record.note
            ))
        }

        let notebooks = (try? db.studyNotebooks(binned: false)) ?? []
        let notebookById = Dictionary(uniqueKeysWithValues: notebooks.map { ($0.id, $0) })
        var notebookHits: [[String: Any]] = []
        var matchedPageNotes = Set<String>()
        let studyPages = (try? db.allStudyPages()) ?? []
        for row in studyPages {
            guard let nb = notebookById[row.notebookId], !row.payload.isEmpty else { continue }
            let page = ScrapbookKt.decodeScrapPage(raw: row.payload)
            for item in page.items {
                let haystack = "\(nb.title) \(item.bookTitle) \(item.text)"
                guard !haystack.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty,
                      terms.allSatisfy({ haystack.localizedCaseInsensitiveContains($0) }) else { continue }
                matchedPageNotes.insert(nb.id)
                notebookHits.append([
                    "noteId": nb.id,
                    "title": nb.title,
                    "scrapPage": Int32(row.page),
                    "itemId": item.id,
                    "snippet": String(item.text.prefix(160)),
                    "bookTitle": item.bookTitle,
                ])
            }
        }
        let entries = (try? db.allStudyEntries()) ?? []
        for item in entries {
            guard let nb = notebookById[item.notebookId], !matchedPageNotes.contains(nb.id) else { continue }
            let snippet = item.body.isEmpty ? item.quote : item.body
            let haystack = "\(nb.title) \(item.bookTitle) \(snippet)"
            guard !haystack.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty,
                  terms.allSatisfy({ haystack.localizedCaseInsensitiveContains($0) }) else { continue }
            notebookHits.append([
                "noteId": nb.id,
                "title": nb.title,
                "scrapPage": 0,
                "itemId": item.id,
                "snippet": String(snippet.prefix(160)),
                "bookTitle": item.bookTitle,
            ])
        }

        controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(state: controller.currentState(), updates: [
            "q.notes": noteResults,
            "q.notesStatus": "",
            "q.notebooks": notebookHits,
        ]))
    }

    private func handleInkMarkAction(command: String, payload: String, state: UiState) -> Bool {
        if command == "inkMarks" {
            guard activeOpenedDocument?.isFixedLayout == true else { return true }
            controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(state: state, updates: [
                "r.menu": false,
                "r.panel": NSNull(),
                "r.pen.on": false,
                "r.tool.mode": "inkMarks",
                "r.tool.text": "",
            ]))
            return true
        }
        if command == "inkMarkTexts" {
            refreshInkMarkTexts(state: state)
            return true
        }
        if command == "inkMarkAt" {
            let parts = payload.split(separator: ":", maxSplits: 1, omittingEmptySubsequences: false)
            guard parts.count == 2, let targetPage = Int(parts[0]), let targetIndex = Int(parts[1]) else { return true }
            // A flowing book names the sheet it was written on, which tells the chapter and the screen.
            if case .flow = activeOpenedDocument {
                handleInkGoAction(payload: "\(targetPage)", state: state)
                return true
            }
            let clampedPage = max(1, min(Int(state.document.pages), targetPage))
            if Int(state.i(path: "r.page", default: 1)) != clampedPage {
                controller.reduceAction(action: "jump:\(clampedPage)")
                persistAndSyncReaderState()
            }
            return handleInkMarkAction(command: "inkMark", payload: "\(targetIndex)", state: controller.currentState())
        }
        guard let idx = Int(payload) else { return true }
        let strokes = state.ink(split: false)
        guard idx >= 0, idx < strokes.count else { return true }
        let stroke = strokes[idx]
        guard ["marker", "underline", "strike"].contains(stroke.kind) else { return true }
        let groupIndices = (UiStateKt.inkMarkGroups(strokes: strokes).first { list in
            list.contains { $0.intValue == idx }
        } ?? [KotlinInt(value: Int32(idx))]).map { Int($0.intValue) }
        guard let normRect = normalizedBoundsForInkStrokes(groupIndices.compactMap { i in
            strokes.indices.contains(i) ? strokes[i] : nil
        }) else { return true }
        let forceOcr = command == "inkMarkOcr"
        let page = Int(state.i(path: "r.page", default: 1))

        controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(state: state, updates: [
            "r.menu": false,
            "r.panel": NSNull(),
            "r.pen.on": false,
            "r.tool.mode": "inkMark",
            "r.tool.inkIndex": Int32(idx),
            "r.tool.inkKind": stroke.kind,
            "r.tool.text": "",
            "r.tool.inkLoading": true,
            "r.tool.inkOcr": forceOcr,
        ]))

        selectionTask?.cancel()
        selectionTask = Task { @MainActor [weak self] in
            guard let self else { return }
            let result = await self.extractPdfText(normalizedTopRect: normRect, page: page, forceOcr: forceOcr)
            let nowState = self.controller.currentState()
            guard nowState.i(path: "r.page", default: 1) == Int32(page),
                  nowState.s(path: "r.tool.mode", default: "") == "inkMark" else { return }
            self.controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(state: nowState, updates: [
                "r.tool.text": String(result.text.prefix(4_000)),
                "r.tool.inkLoading": false,
                "r.tool.inkOcr": result.usedOcr,
            ]))
        }
        return true
    }

    private func normalizedBoundsForInkStrokes(_ group: [DemoStroke]) -> CGRect? {
        let inkW = CGFloat(UiStateKt.READER_INK_WIDTH)
        let inkH = CGFloat(UiStateKt.READER_INK_HEIGHT)
        var minX = CGFloat.greatestFiniteMagnitude
        var maxX = -CGFloat.greatestFiniteMagnitude
        var minY = CGFloat.greatestFiniteMagnitude
        var maxY = -CGFloat.greatestFiniteMagnitude
        for s in group {
            for pt in InkSamplesKt.parseInkSamples(encoded: s.pts) {
                minX = min(minX, CGFloat(pt.x))
                maxX = max(maxX, CGFloat(pt.x))
                minY = min(minY, CGFloat(pt.y))
                maxY = max(maxY, CGFloat(pt.y))
            }
        }
        guard minX <= maxX, minY <= maxY else { return nil }
        return CGRect(
            x: max(0, minX / inkW - 0.01),
            y: max(0, minY / inkH - 0.018),
            width: min(1, max(0.02, (maxX - minX) / inkW + 0.02)),
            height: min(1, max(0.03, (maxY - minY) / inkH + 0.035))
        )
    }

    private func refreshInkMarkTexts(state: UiState) {
        let bookUiId = state.i(path: "r.book", default: 0)
        guard bookUiId > 0, activeOpenedDocument?.isFixedLayout == true else { return }
        let totalPages = max(1, Int(state.document.pages))
        var targets: [(key: String, page: Int, rect: CGRect)] = []
        for page in 1...totalPages {
            let pageInk = state.pageInk(page: Int32(page))
            guard !pageInk.isEmpty else { continue }
            for group in UiStateKt.inkMarkGroups(strokes: pageInk) {
                guard let firstIdx = group.first?.intValue else { continue }
                let groupStrokes = group.compactMap { i -> DemoStroke? in
                    let idx = Int(i.intValue)
                    return pageInk.indices.contains(idx) ? pageInk[idx] : nil
                }
                if let rect = normalizedBoundsForInkStrokes(groupStrokes) {
                    targets.append(("\(page):\(firstIdx)", page, rect))
                }
            }
        }
        inkMarkTextsTask?.cancel()
        pdfTextLayoutPrefetchTask?.cancel()
        pdfTextLayoutCache.removeAll()
        if targets.isEmpty {
            controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(state: state, updates: ["r.inkMarkText": [String: String]()]))
            return
        }
        inkMarkTextsTask = Task { @MainActor [weak self] in
            guard let self else { return }
            var extractedMap: [String: String] = [:]
            for item in targets {
                guard !Task.isCancelled else { return }
                let result = await self.extractPdfText(normalizedTopRect: item.rect, page: item.page, forceOcr: false)
                let cleaned = result.text.trimmingCharacters(in: .whitespacesAndNewlines)
                if !cleaned.isEmpty {
                    extractedMap[item.key] = String(cleaned.prefix(96))
                }
            }
            let nowState = self.controller.currentState()
            guard !Task.isCancelled, nowState.i(path: "r.book", default: 0) == bookUiId else { return }
            self.controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(state: nowState, updates: [
                "r.inkMarkText": extractedMap,
            ]))
        }
    }

    private func handleLassoAndLiveAction(command: String, payload: String, state current: UiState) -> Bool {
        var state = current
        if command != "liveOpen" {
            // The loop has been told what it is for; the note takes it from here.
            state = FumihaIosRootKt.updateFieldsInState(state: state, updates: [InkLassoKt.LASSO_PATH: NSNull()])
            controller.replaceState(next: state)
        }
        let page = max(1, Int(state.i(path: "r.page", default: 1)))
        if command == "lassoRect" {
            let coords = payload.split(separator: ":").compactMap { Double($0) }
            guard coords.count >= 4, activePdfDocument != nil else {
                openLiveNote(mode: "ink", quote: "Kement bölgesi · S. \(page)", page: page, state: state)
                return true
            }
            let inkW = Double(UiStateKt.READER_INK_WIDTH)
            let inkH = Double(UiStateKt.READER_INK_HEIGHT)
            let x1 = max(0, min(1, coords[0] / inkW))
            let y1 = max(0, min(1, coords[1] / inkH))
            let x2 = max(x1, min(1, coords[2] / inkW))
            let y2 = max(y1, min(1, coords[3] / inkH))
            let normRect = CGRect(x: x1, y: y1, width: max(0.01, x2 - x1), height: max(0.01, y2 - y1))
            selectionTask?.cancel()
            selectionTask = Task { @MainActor [weak self] in
                guard let self else { return }
                let extracted = await self.extractPdfText(normalizedTopRect: normRect, page: page, forceOcr: false, inside: true)
                let cleaned = extracted.text.trimmingCharacters(in: .whitespacesAndNewlines)
                self.openLiveNote(
                    mode: cleaned.isEmpty ? "ink" : "text",
                    quote: cleaned.isEmpty ? "Kement bölgesi · S. \(page)" : String(cleaned.prefix(4_000)),
                    page: page,
                    state: self.controller.currentState()
                )
            }
            return true
        }
        if command == "lassoNote" {
            let trimmed = payload.trimmingCharacters(in: .whitespacesAndNewlines)
            openLiveNote(mode: "ink", quote: trimmed.isEmpty ? "Kement bölgesi · S. \(page)" : trimmed, page: page, state: state)
            return true
        }
        let quote = payload.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
            ? state.s(path: "r.tool.text", default: "").trimmingCharacters(in: .whitespacesAndNewlines)
            : payload.trimmingCharacters(in: .whitespacesAndNewlines)
        openLiveNote(mode: "text", quote: quote, page: page, state: state)
        return true
    }

    private func openLiveNote(mode: String, quote: String, page: Int, state: UiState) {
        clearTextSelection()
        let book = bookById[activeBookUiId]
        var next = FumihaIosRootKt.updateFieldsInState(state: state, updates: [
            "r.tool.mode": "",
            "r.tool.id": "",
            "r.tool.text": "",
            "r.sel": NSNull(),
            "r.pen.on": false,
            "r.live": [
                "open": true,
                "mode": mode,
                "quote": quote,
                "text": "",
                "page": Int32(page),
                "location": "",
                "bookId": activeBookUiId,
                "bookTitle": book?.title ?? "",
                "ink": [Any](),
            ],
        ])
        if let db = try? store.database() {
            let nowMs = Int64((Date().timeIntervalSince1970 * 1000.0).rounded())
            let activeId = ensureBookNotebookId(in: db, book: book, state: next, nowMs: nowMs)
            next = FumihaIosRootKt.updateFieldsInState(state: next, updates: ["notes.active": activeId])
            refreshStudyNotebooks(preferredActiveId: activeId)
        }
        controller.replaceState(next: next)
    }

    private func extractPdfText(normalizedTopRect norm: CGRect, page pageNumber: Int, forceOcr: Bool, inside: Bool = false) async -> (text: String, usedOcr: Bool) {
        guard let pdfDoc = activePdfDocument, let pdfPage = pdfDoc.page(at: pageNumber - 1) else {
            return ("", false)
        }
        let crop = pdfPage.bounds(for: .cropBox)
        let transform = pdfPage.transform(for: .cropBox)
        let displayed = crop.applying(transform)
        let displayedRect = CGRect(
            x: displayed.minX + norm.minX * displayed.width,
            y: displayed.maxY - norm.maxY * displayed.height,
            width: max(8, norm.width * displayed.width),
            height: max(10, norm.height * displayed.height)
        )
        let targetRect = displayedRect.applying(transform.inverted()).intersection(crop)
        guard !targetRect.isEmpty else { return ("", false) }

        if !forceOcr, let embedded = pdfPage.selection(for: targetRect)?.string?.trimmingCharacters(in: .whitespacesAndNewlines),
           !embedded.isEmpty {
            return (embedded, false)
        }
        guard let source = pdfTextSource,
              let words = try? await source.read(pageNumber, recognizeIfNeeded: true) else {
            return ("", true)
        }
        let fragments = words.fragments(on: pdfPage)
        let nsText = words.text as NSString
        let hitWords = fragments.compactMap { fragment -> String? in
            let taken = inside
                ? targetRect.contains(CGPoint(x: fragment.rect.midX, y: fragment.rect.midY))
                : fragment.rect.intersects(targetRect)
            guard taken, NSMaxRange(fragment.range) <= nsText.length else { return nil }
            let word = nsText.substring(with: fragment.range).trimmingCharacters(in: .whitespacesAndNewlines)
            return word.isEmpty ? nil : word
        }
        if !hitWords.isEmpty {
            return (hitWords.joined(separator: " "), true)
        }
        return (pdfPage.selection(for: targetRect)?.string?.trimmingCharacters(in: .whitespacesAndNewlines) ?? "", true)
    }

    // MARK: - Translation

    private func handleTranslationAction(command: String, payload: String, state: UiState) -> Bool {
        let currentSrc = state.s(path: "r.translate.src", default: "en")
        let currentDst = state.s(path: "r.translate.dst", default: "tr")

        switch command {
        case "translatePage":
            translateCurrentPage(allowDownload: false)
            return true

        case "translateSelection":
            translateSelectionText(state: state, allowDownload: false)
            return true

        case "translateDownload":
            translateCurrentPage(allowDownload: true, wifiOnly: payload != "any")
            return true

        case "translateSelDownload":
            translateSelectionText(state: state, allowDownload: true, wifiOnly: payload != "any")
            return true

        case "translateSwap":
            controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(state: state, updates: [
                "r.translate.src": currentDst,
                "r.translate.dst": currentSrc,
            ]))
            persistPreferences()
            if state.s(path: "r.tool.mode", default: "") == "translate" {
                translateSelectionText(state: controller.currentState(), allowDownload: false)
            } else if state.s(path: "r.split", default: "") == "translate" {
                translateCurrentPage(allowDownload: false)
            }
            return true

        case "translateLang":
            let parts = payload.split(separator: ":", maxSplits: 1, omittingEmptySubsequences: false)
            guard parts.count == 2 else { return true }
            let side = String(parts[0])
            let code = TranslationLanguagesKt.normalizeTranslationLang(raw: String(parts[1]), fallback: side == "src" ? "en" : "tr")
            let key = side == "src" ? "r.translate.src" : "r.translate.dst"
            controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(state: state, updates: [key: code]))
            persistPreferences()
            if state.s(path: "r.tool.mode", default: "") == "translate" {
                translateSelectionText(state: controller.currentState(), allowDownload: false)
            } else if state.s(path: "r.split", default: "") == "translate" {
                translateCurrentPage(allowDownload: false)
            }
            return true

        case "translatePacks":
            lookForPacks()
            return true

        case "translatePackStop":
            stopTranslation()
            if state.s(path: "r.split", default: "") == "translate",
               ["downloading", "waiting_wifi"].contains(state.s(path: "r.translate.status", default: "")) {
                translateCurrentPage(allowDownload: false)
            }
            return true

        case "translateOpen":
            controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(state: state, updates: [
                "r.translate.arrived": "", "r.tool.text": textAwaitingPack,
            ]))
            if !textAwaitingPack.isEmpty { translateSelectionText(state: controller.currentState(), allowDownload: false) }
            return true

        case "copyTranslation":
            let text = state.s(path: "r.translate.selResult", default: "")
            if !text.isEmpty { UIPasteboard.general.string = text }
            return handleAnnotationAction(command: "dismissTool", payload: "", state: state)

        default:
            return false
        }
    }

    /// Ends the translation under way, and the wait for its language pack with it.
    private func stopTranslation() {
        translateTask?.cancel()
        let state = controller.currentState()
        guard !state.s(path: "r.translate.coming", default: "").isEmpty else { return }
        controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(state: state, updates: ["r.translate.coming": ""]))
    }

    private func lookForPacks() {
        let beside = controller.currentState().s(path: "r.translate.src", default: "en")
        Task { @MainActor [weak self] in
            let packs = await IosTranslator.packStates(beside: beside)
            guard let self else { return }
            self.controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(
                state: self.controller.currentState(), updates: ["r.translate.packs": packs]
            ))
        }
    }

    /// Says in the field named [status] whether the pack comes or waits for Wi-Fi. The system does not tell
    /// which of the two languages it fetches, so the word over the page names none.
    private func packIsComing(status: String, waitingForWifi: Bool) {
        controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(state: controller.currentState(), updates: [
            status: waitingForWifi ? "waiting_wifi" : "downloading",
            "r.translate.coming": "+",
            "r.translate.comingWifi": waitingForWifi,
        ]))
    }

    private func translateCurrentPage(allowDownload: Bool, wifiOnly: Bool = true) {
        let state = controller.currentState()
        let page = Int(state.i(path: "r.page", default: 1))
        let src = state.s(path: "r.translate.src", default: "en")
        let dst = state.s(path: "r.translate.dst", default: "tr")
        translateTask?.cancel()
        controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(state: state, updates: [
            "r.translate.status": allowDownload ? "downloading" : "translating",
            "r.translate.text": "",
            "r.translate.error": "",
            "r.translate.missing": "",
            "r.translate.unsupportedLang": "",
            "r.translate.coming": "",
            "r.translate.arrived": "",
        ]))

        let source = anyTextSource
        translateTask = Task { @MainActor in
            let text: String
            if let source, let words = try? await source.read(page, recognizeIfNeeded: false) {
                text = words.text
            } else {
                text = activeOpenedDocument?.pageText(at: max(0, page - 1)) ?? ""
            }
            guard !Task.isCancelled else { return }
            let result = await translator.translate(
                text: text, sourceCode: src, targetCode: dst, allowDownload: allowDownload, wifiOnly: wifiOnly,
                onWaitingForWifi: { packIsComing(status: "r.translate.status", waitingForWifi: true) },
                onFetching: { packIsComing(status: "r.translate.status", waitingForWifi: false) }
            )
            guard !Task.isCancelled else { return }
            let cur = FumihaIosRootKt.updateFieldsInState(state: controller.currentState(), updates: ["r.translate.coming": ""])
            switch result {
            case .offline:
                controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(state: cur, updates: [
                    "r.translate.status": "offline",
                ]))
                lookForPacks()
            case let .ready(translated):
                controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(state: cur, updates: [
                    "r.translate.status": "ready",
                    "r.translate.text": translated,
                ]))
            case .sameLang:
                controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(state: cur, updates: [
                    "r.translate.status": "same_lang",
                ]))
            case .empty:
                controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(state: cur, updates: [
                    "r.translate.status": "empty",
                ]))
            case let .needModel(pair):
                controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(state: cur, updates: [
                    "r.translate.status": "need_model",
                    "r.translate.missing": pair,
                ]))
            case let .unsupportedLang(lang):
                controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(state: cur, updates: [
                    "r.translate.status": "error",
                    "r.translate.unsupportedLang": Locale.current.localizedString(forLanguageCode: lang) ?? lang,
                ]))
            case let .error(msg):
                controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(state: cur, updates: [
                    "r.translate.status": "error",
                    "r.translate.error": msg,
                ]))
            }
        }
    }

    private func translateSelectionText(state: UiState, allowDownload: Bool, wifiOnly: Bool = true) {
        let text = state.s(path: "r.tool.text", default: "")
        let src = state.s(path: "r.translate.src", default: "en")
        let dst = state.s(path: "r.translate.dst", default: "tr")
        translateTask?.cancel()
        if allowDownload { textAwaitingPack = text }
        controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(state: state, updates: [
            "r.tool.mode": "translate",
            "r.translate.coming": "",
            "r.translate.arrived": "",
            "r.translate.selStatus": allowDownload ? "downloading" : "translating",
            "r.translate.selResult": "",
            "r.translate.selError": "",
            "r.translate.selMissing": "",
        ]))
        translateTask = Task { @MainActor in
            let result = await translator.translate(
                text: text, sourceCode: src, targetCode: dst, allowDownload: allowDownload, wifiOnly: wifiOnly,
                onWaitingForWifi: { packIsComing(status: "r.translate.selStatus", waitingForWifi: true) },
                onFetching: { packIsComing(status: "r.translate.selStatus", waitingForWifi: false) }
            )
            guard !Task.isCancelled else { return }
            let cur = FumihaIosRootKt.updateFieldsInState(state: controller.currentState(), updates: ["r.translate.coming": ""])
            let sheetClosed = cur.s(path: "r.tool.mode", default: "") != "translate"
            switch result {
            case .offline:
                controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(state: cur, updates: [
                    "r.translate.selStatus": "offline",
                ]))
                lookForPacks()
            case let .ready(translated):
                controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(state: cur, updates: [
                    "r.translate.selStatus": "ready",
                    "r.translate.selResult": translated,
                    "r.translate.arrived": allowDownload && sheetClosed ? "+" : "",
                ]))
            case .sameLang:
                controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(state: cur, updates: [
                    "r.translate.selStatus": "same_lang",
                ]))
            case .empty:
                controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(state: cur, updates: [
                    "r.translate.selStatus": "empty",
                ]))
            case let .needModel(pair):
                controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(state: cur, updates: [
                    "r.translate.selStatus": "need_model",
                    "r.translate.selMissing": pair,
                ]))
            case let .unsupportedLang(lang):
                controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(state: cur, updates: [
                    "r.translate.selStatus": "error",
                    "r.translate.selError": String(localized: "\(Locale.current.localizedString(forLanguageCode: lang) ?? lang) cannot be translated on this device."),
                ]))
            case let .error(msg):
                controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(state: cur, updates: [
                    "r.translate.selStatus": "error",
                    "r.translate.selError": msg,
                ]))
            }
        }
    }

    // MARK: - Dictionary

    private func handleDictionaryAction(command: String, payload: String, state: UiState) -> Bool {
        switch command {
        case "importDictionary":
            presentPicker(
                UIDocumentPickerViewController(
                    forOpeningContentTypes: [.zip, .tabSeparatedText, .plainText, .data, .item],
                    asCopy: true
                ),
                allowsMultiple: true,
                mode: .importDictionary
            )
            return true

        case "dictionaryRemoveRequest":
            guard let id = Int64(payload),
                  let source = dictionaryStore.sources().first(where: { $0.id == id })
            else { return true }
            dictionaryPendingRemoval = source
            controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(state: state, updates: [
                "dictionaryPendingRemoval": source,
            ]))
            return true

        case "dictionaryRemoveCancel":
            dictionaryPendingRemoval = nil
            controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(state: state, updates: [
                "dictionaryPendingRemoval": NSNull(),
            ]))
            return true

        case "dictionaryRemoveConfirm":
            if let pending = dictionaryPendingRemoval {
                do {
                    try dictionaryStore.remove(id: pending.id)
                } catch {
                    showMessage(error.localizedDescription)
                    return true
                }
                dictionaryPendingRemoval = nil
                controller.applyDictionarySources(sources: dictionaryStore.sources())
            }
            controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(state: controller.currentState(), updates: [
                "dictionaryPendingRemoval": NSNull(),
                "dictionaryRemoving": false,
                "dictionaryImportStatus": String(localized: "Dictionary removed."),
            ]))
            return true

        case "dictionary", "dictionarySource":
            let term = state.s(path: "r.tool.text", default: "")
            let preferredId: Int64? = command == "dictionarySource" ? Int64(payload) : nil
            let lookup = dictionaryStore.lookup(term: term, letters: pickedLetters(of: term), preferredSourceId: preferredId)
            controller.applyDictionarySources(sources: lookup.sources)
            var updates: [String: Any] = [
                "r.tool.mode": "dictionary",
                "r.tool.definition": lookup.definition,
                "r.tool.sysDictAvailable": lookup.hasSystemDefinition,
            ]
            if let sid = lookup.selectedSourceId {
                updates["r.tool.dictionary"] = sid
            }
            controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(state: controller.currentState(), updates: updates))
            return true

        case "systemDictionary":
            let term = (payload.isEmpty ? state.s(path: "r.tool.text", default: "") : payload)
                .trimmingCharacters(in: .whitespacesAndNewlines)
            guard !term.isEmpty, UIReferenceLibraryViewController.dictionaryHasDefinition(forTerm: term) else {
                showMessage(String(localized: "No iOS dictionary definition was found for this term."))
                return true
            }
            let ref = UIReferenceLibraryViewController(term: term)
            topViewController()?.present(ref, animated: true)
            return true

        default:
            return false
        }
    }

    // MARK: - Calibre OPDS

    private func updateCalibre(
        visible: Bool? = nil,
        address: String? = nil,
        username: String? = nil,
        password: String? = nil,
        feed: CalibreUiFeed? = nil,
        clearFeed: Bool = false,
        busy: Bool? = nil,
        canGoBack: Bool? = nil,
        status: CalibreStatus? = nil,
        detailMessage: String? = nil
    ) {
        let cur = controller.calibreState
        controller.updateCalibreState(next: CalibreDialogState(
            visible: visible ?? cur.visible,
            address: address ?? cur.address,
            username: username ?? cur.username,
            password: password ?? cur.password,
            feed: clearFeed ? nil : (feed ?? cur.feed),
            busy: busy ?? cur.busy,
            canGoBack: canGoBack ?? cur.canGoBack,
            status: status ?? cur.status,
            detailMessage: detailMessage ?? cur.detailMessage
        ))
    }

    private func handleCalibreAction(command: String, payload: String) -> Bool {
        switch command {
        case "openCalibre":
            controller.reduceAction(action: "sheet:")
            updateCalibre(visible: true, status: CalibreStatus.none, detailMessage: "")
            return true

        case "calibreClose":
            calibreTask?.cancel()
            calibreTask = nil
            calibreHistory.removeAll()
            calibreRootURL = nil
            updateCalibre(visible: false, password: "", clearFeed: true, busy: false, canGoBack: false, status: CalibreStatus.none, detailMessage: "")
            return true

        case "calibreConnect":
            let cur = controller.calibreState
            guard let rootURL = try? CalibreClient.validateRootAddress(cur.address) else {
                updateCalibre(status: .invalidAddress, detailMessage: "")
                return true
            }
            calibreHistory.removeAll()
            calibreRootURL = rootURL
            loadCalibreFeed(url: rootURL, rememberAddress: true)
            return true

        case "calibreLoad":
            guard let url = URL(string: payload) else { return true }
            loadCalibreFeed(url: url, rememberAddress: false)
            return true

        case "calibreSearch":
            let cur = controller.calibreState
            guard let feed = cur.feed, let rootURL = calibreRootURL,
                  let searchURL = CalibreClient.searchURL(for: feed, query: payload, rootURL: rootURL)
            else { return true }
            loadCalibreFeed(url: searchURL, rememberAddress: false)
            return true

        case "calibreBack":
            if let prev = calibreHistory.popLast() {
                updateCalibre(feed: prev, canGoBack: !calibreHistory.isEmpty, status: CalibreStatus.none, detailMessage: "")
            } else {
                calibreRootURL = nil
                updateCalibre(clearFeed: true, canGoBack: false, status: CalibreStatus.none, detailMessage: "")
            }
            return true

        case "calibreDownload":
            let parts = payload.split(separator: ":")
            let cur = controller.calibreState
            guard !cur.busy, let root = calibreRootURL, let entries = cur.feed?.entries,
                  parts.count == 2, let row = Int(parts[0]), entries.indices.contains(row),
                  let index = Int(parts[1]), entries[row].downloads.indices.contains(index)
            else { return true }
            let entry = entries[row]
            let download = entry.downloads[index]
            guard let url = URL(string: download.url), CalibreClient.sameOrigin(url, root) else { return true }
            updateCalibre(busy: true, status: CalibreStatus.none, detailMessage: "")
            calibreTask?.cancel()
            calibreTask = Task { @MainActor in
                defer { if !Task.isCancelled { updateCalibre(busy: false) } }
                do {
                    let tempFile = try await CalibreClient.downloadBook(
                        from: url,
                        mime: download.format.mime,
                        fileExtension: download.format.name,
                        suggestedName: entry.title,
                        username: cur.username,
                        password: cur.password
                    )
                    defer { try? FileManager.default.removeItem(at: tempFile.deletingLastPathComponent()) }
                    try Task.checkCancellation()
                    _ = try await store.importBook(from: tempFile)
                    try Task.checkCancellation()
                    updateCalibre(status: .added, detailMessage: "")
                    refreshCatalog()
                } catch CalibreClient.ClientError.authenticationRequired {
                    updateCalibre(status: .authError, detailMessage: "")
                } catch {
                    if !Task.isCancelled && !(error is CancellationError) {
                        updateCalibre(status: .connectionError, detailMessage: "")
                    }
                }
            }
            return true

        default:
            return false
        }
    }

    // MARK: - Shared Notebook Backend

    private final class NotebookBackend: NSObject, FumihaIosNotebookBackend {
        weak var bridge: FumihaIosBridge?
        let customTemplateStore: IosCustomPaperTemplateStore

        init(_ bridge: FumihaIosBridge, customTemplateStore: IosCustomPaperTemplateStore) {
            self.bridge = bridge
            self.customTemplateStore = customTemplateStore
        }

        private struct SendableBox<Value>: @unchecked Sendable {
            let value: Value
        }

        private func onMain<T>(_ work: @MainActor (FumihaIosBridge) throws -> T) rethrows -> T? {
            if Thread.isMainThread {
                return try MainActor.assumeIsolated { [weak bridge] in
                    try bridge.map { SendableBox(value: try work($0)) }
                }?.value
            }
            return try DispatchQueue.main.sync { [weak bridge] in
                try MainActor.assumeIsolated {
                    try bridge.map { SendableBox(value: try work($0)) }
                }
            }?.value
        }

        func loadStudyPages(notebookId: String) -> [IosStudyPageSnapshot] {
            onMain { bridge in
                let rows = (try? bridge.store.database().studyPages(notebookId: notebookId)) ?? []
                return rows.map { IosStudyPageSnapshot(page: Int32($0.page), payload: $0.payload) }
            } ?? []
        }

        func loadAllStudyPages() -> [IosStudyNotebookPagesSnapshot] {
            onMain { bridge in
                let rows = (try? bridge.store.database().allStudyPages()) ?? []
                let grouped = Dictionary(grouping: rows, by: \.notebookId)
                return grouped.map { key, list in
                    IosStudyNotebookPagesSnapshot(
                        notebookId: key,
                        pages: list.map { IosStudyPageSnapshot(page: Int32($0.page), payload: $0.payload) }
                    )
                }
            } ?? []
        }

        func loadLegacyStudyEntries(notebookId: String) -> [IosStudyEntrySnapshot] {
            onMain { bridge in
                let rows = (try? bridge.store.database().studyEntries(notebookId: notebookId)) ?? []
                return rows.map { row in
                    let uiId: KotlinInt? = row.bookId.flatMap { bridge.idByBookKey[$0] }.map { KotlinInt(value: $0) }
                    return IosStudyEntrySnapshot(
                        id: row.id,
                        noteId: row.notebookId,
                        kind: row.kind,
                        body: row.body,
                        quote: row.quote,
                        bookId: uiId,
                        bookKey: row.bookId,
                        bookTitle: row.bookTitle,
                        page: Int32(row.page ?? 0),
                        citation: "",
                        location: row.location ?? "",
                        inkPayload: row.inkPayload ?? ""
                    )
                }
            } ?? []
        }

        func saveStudyPages(notebookId: String, pages: [IosStudyPageSnapshot]) throws {
            let tuples = pages.map { (Int($0.page), $0.payload) }
            try onMain { bridge in
                // The main window never writes a notebook a window owns: the owner has the only
                // writable copy, and a second writer here would quietly drop its strokes.
                assert(!NotebookWindowCoordinator.shared.isOwnedByWindow(notebookId),
                       "main bridge wrote notebook \(notebookId) that a window owns")
                guard !NotebookWindowCoordinator.shared.isOwnedByWindow(notebookId) else { return }
                let nowMs = Int64((Date().timeIntervalSince1970 * 1000.0).rounded())
                // A refused write is thrown so a flush can report it instead of pretending to save.
                try bridge.store.database().saveStudyPages(notebookId: notebookId, pages: tuples, updatedAt: nowMs)
                bridge.refreshBookQuotes()
            }
        }

        func loadNotebookPagePosition(notebookId: String) -> Int32 {
            onMain { bridge in
                Int32(bridge.defaults.integer(forKey: "notes.page.\(notebookId)"))
            } ?? 0
        }

        func saveNotebookPagePosition(notebookId: String, page: Int32) {
            _ = onMain { bridge in
                bridge.defaults.set(Int(page), forKey: "notes.page.\(notebookId)")
            }
        }

        func createNotebook(
            title: String,
            paperTemplate: String,
            cloth: String,
            firstPages: [String],
            landscape: Bool
        ) -> String {
            onMain { bridge in
                bridge.createNotebookFromShared(
                    title: title,
                    paperTemplate: paperTemplate,
                    cloth: cloth,
                    firstPages: firstPages,
                    landscape: landscape
                )
            } ?? ""
        }

        func loadRecentTemplates() -> [String] {
            onMain { bridge in
                bridge.defaults.stringArray(forKey: FumihaIosBridge.recentTemplatesKey) ?? []
            } ?? []
        }

        func saveRecentTemplates(templates: [String]) {
            _ = onMain { bridge in
                bridge.defaults.set(templates, forKey: FumihaIosBridge.recentTemplatesKey)
            }
        }

        func listCustomTemplates() -> [IosCustomTemplateSnapshot] {
            customTemplateStore.list().map {
                IosCustomTemplateSnapshot(id: $0.id, name: $0.name, createdAt: $0.createdAt, forPage: $0.forPage)
            }
        }

        func deleteCustomTemplate(id: String) {
            customTemplateStore.delete(id: id)
        }

        func loadCustomTemplateBytes(id: String, thumbnail: Bool) -> KotlinByteArray? {
            customTemplateStore.imageData(id: id, thumbnail: thumbnail)?.kotlinBytes()
        }

        func requestCustomTemplateImport() {
            _ = onMain { bridge in
                bridge.presentPicker(
                    UIDocumentPickerViewController(forOpeningContentTypes: [.image, .pdf], asCopy: true),
                    allowsMultiple: false,
                    mode: .importCustomTemplate
                )
            }
        }

        func renderPdfTemplateThumbBytes(handle: String, pageIndex: Int32) -> KotlinByteArray? {
            customTemplateStore.renderPdfPageThumbnail(path: handle, pageIndex: Int(pageIndex))?.kotlinBytes()
        }

        func importPdfTemplatePage(handle: String, displayName: String, pageIndex: Int32) -> String? {
            customTemplateStore.importPdfPage(path: handle, displayName: displayName, pageIndex: Int(pageIndex))?.id
        }

        func importPdfPagesAsync(handle: String, displayName: String, observer: IosPdfImportObserver) {
            let storeRef = customTemplateStore
            nonisolated(unsafe) let observer = observer
            DispatchQueue.global(qos: .userInitiated).async {
                let imported = storeRef.importPdfPages(path: handle, displayName: displayName) { done, total in
                    observer.onProgress(done: Int32(done), total: Int32(total))
                }
                let snapshots = imported?.map { item in
                    IosPdfPagePaperSnapshot(templateId: item.template.id, sideways: item.sideways)
                }
                observer.onComplete(pages: snapshots)
            }
        }

        func currentBookHighlights() -> [IosScrapHighlightSnapshot] {
            onMain { bridge in
                guard let book = bridge.bookById[bridge.activeBookUiId] else { return [] }
                return bridge.annotations.compactMap { row in
                    let quote = row.quote.trimmingCharacters(in: .whitespacesAndNewlines)
                    guard !quote.isEmpty else { return nil }
                    let page = max(1, Int(row.keptPage))
                    return IosScrapHighlightSnapshot(
                        id: row.id,
                        text: quote,
                        bookKey: book.id,
                        bookTitle: book.title,
                        page: Int32(page),
                        location: row.citation,
                        pageLabel: "s. \(page)"
                    )
                }
            } ?? []
        }

        func allLibraryHighlights() -> [IosScrapHighlightSnapshot] {
            onMain { bridge in
                guard let db = try? bridge.store.database() else { return [] }
                let all = (try? db.allAnnotations()) ?? []
                return all.compactMap { pair in
                    let quote = pair.record.quote.trimmingCharacters(in: .whitespacesAndNewlines)
                    guard !quote.isEmpty, !bridge.removedBookIds.contains(pair.bookId) else { return nil }
                    let bookTitle = pair.bookId.isEmpty ? "" : (bridge.idByBookKey[pair.bookId].flatMap { bridge.bookById[$0]?.title } ?? "")
                    let page = max(1, Int(pair.record.page))
                    return IosScrapHighlightSnapshot(
                        id: pair.record.id,
                        text: quote,
                        bookKey: pair.bookId,
                        bookTitle: bookTitle,
                        page: Int32(page),
                        location: pair.record.citation,
                        pageLabel: "s. \(page)"
                    )
                }
            } ?? []
        }

        func onScrapQuotePlaced(notebookId: String, pageIndex: Int32, itemId: String) {
            // Toast is already set directly in Kotlin state; nothing additional required here.
        }

        func openScrapSource(bookKey: String, bookTitle: String, page: Int32, location: String) {
            _ = onMain { bridge in
                bridge.openScrapSourceInReader(bookKey: bookKey, bookTitle: bookTitle, page: Int(page), location: location)
            }
        }
    }

    private func createNotebookFromShared(
        title: String,
        paperTemplate: String,
        cloth: String,
        firstPages: [String],
        landscape: Bool
    ) -> String {
        guard let db = try? store.database() else { return "" }
        let nowMs = Int64((Date().timeIntervalSince1970 * 1000.0).rounded())
        let id = "nb-\(nowMs)-\(UUID().uuidString.prefix(4).lowercased())"
        let activeCount = (try? db.studyNotebooks(binned: false).count) ?? 0
        let trimmed = title.trimmingCharacters(in: .whitespacesAndNewlines)
        let cleanTitle: String
        if !trimmed.isEmpty {
            cleanTitle = trimmed
        } else {
            let lang = Bundle.main.preferredLocalizations.first ?? "en"
            if lang.hasPrefix("tr") {
                cleanTitle = "Çalışma Defteri \(activeCount + 1)"
            } else if lang.hasPrefix("ja") {
                cleanTitle = "ノート \(activeCount + 1)"
            } else {
                cleanTitle = "Notebook \(activeCount + 1)"
            }
        }
        let notebook = CatalogStudyNotebook(
            id: id,
            title: cleanTitle,
            template: paperTemplate.isEmpty ? "dot" : paperTemplate,
            bookId: nil,
            updatedAt: nowMs,
            cover: cloth,
            deletedAt: 0
        )
        try? db.saveStudyNotebook(notebook)
        if !firstPages.isEmpty {
            let tuples = firstPages.enumerated().map { ($0.offset, $0.element) }
            try? db.saveStudyPages(notebookId: id, pages: tuples, updatedAt: nowMs)
        } else if landscape {
            let pageZero = ScrapPage(items: [], strokes: [], template: nil, landscape: true).encode()
            try? db.saveStudyPages(notebookId: id, pages: [(0, pageZero)], updatedAt: nowMs)
        }
        defaults.set(0, forKey: "notes.page.\(id)")
        controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(state: controller.currentState(), updates: [
            "notes.template": notebook.template,
            "notes.view": NSNull(),
            "notes.menu": NSNull(),
            "notes.browse": false,
        ]))
        controller.reduceAction(action: "noteOpened:\(id)")
        refreshStudyNotebooks(preferredActiveId: id)
        return id
    }

    #if DEBUG
    /// The notebook UI test's page: a dotted notebook in its temporary store, ready to open.
    func makeNotebookUITestFixture() -> String {
        createNotebookFromShared(title: "UITest Notebook", paperTemplate: "dot", cloth: "", firstPages: [], landscape: false)
    }
    #endif

    private func openScrapSourceInReader(bookKey: String, bookTitle: String = "", page: Int, location: String = "") {
        if let uiId = idByBookKey[bookKey],
           let book = bookById[uiId],
           FileManager.default.fileExists(atPath: store.bookFile(book).path) {
            if uiId != activeBookUiId || controller.currentState().s(path: "screen", default: "") != "reader" {
                openBook(uiId: uiId, initialPage: page, location: location, then: { [weak self] in
                    guard let self, self.activeBookUiId == uiId else { return }
                    self.lightQuote(location, on: page)
                    self.controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(state: self.controller.currentState(), updates: [
                        "r.scrap.full": false,
                    ]))
                    // The book was asked for: its own tab comes to the front, not the notebook's.
                    self.controller.reduceAction(action: "splitTab:book")
                })
                return
            } else if let asked = BookLocator(location), let place = activeFlow?.place(of: asked) {
                jump(to: Int32(place.page), target: flowTarget(of: asked, at: place.at))
                persistAndSyncReaderState()
            } else {
                lightQuote(location, on: page)
                controller.reduceAction(action: "jump:\(page)")
                persistAndSyncReaderState()
            }
            controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(state: controller.currentState(), updates: [
                "r.scrap.full": false,
            ]))
            // The book was asked for: its own tab comes to the front, not the notebook's.
            controller.reduceAction(action: "splitTab:book")
        } else {
            let returnInfo = controller.currentState().value(path: "r.returnNote") as? [String: Any]
            let noteId = (returnInfo?["noteId"] as? String) ?? controller.scrapbookNotebookId()
            let entryId = (returnInfo?["entryId"] as? String) ?? ""
            let scrapPage = (returnInfo?["scrapPage"] as? Int) ?? Int(controller.scrapbookCurrentPageIndex())
            openRelinkDialog(PendingRelink(
                noteId: noteId,
                oldBookKey: bookKey,
                oldBookTitle: bookTitle,
                page: max(1, page),
                entryId: entryId,
                scrapPage: scrapPage,
                location: location
            ))
        }
    }

    private func openRelinkDialog(_ request: PendingRelink) {
        pendingRelink = request
        let needle = request.oldBookTitle.trimmingCharacters(in: .whitespacesAndNewlines)
        let otherBooks = bookById.values.filter { $0.id != request.oldBookKey }
        let matched = otherBooks.filter { candidate in
            needle.isEmpty
                || candidate.title.localizedCaseInsensitiveContains(needle)
                || needle.localizedCaseInsensitiveContains(candidate.title)
        }
        let candidates = (matched.isEmpty ? Array(otherBooks) : matched)
            .sorted { $0.title.localizedStandardCompare($1.title) == .orderedAscending }
            .prefix(12)
        let ids = candidates.map(\.id)
        let titles = candidates.map { $0.title.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty ? $0.filename : $0.title }
        controller.replaceState(next: FumihaIosRootKt.openRelinkInState(
            state: controller.currentState(),
            missingTitle: needle,
            matchIds: ids,
            matchTitles: titles
        ))
    }

    private func relinkToBook(bookKey: String) {
        guard let request = pendingRelink,
              let uiId = idByBookKey[bookKey],
              let chosen = bookById[uiId] else { return }
        pendingRelink = nil
        let resolvedTitle = chosen.title.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty ? chosen.filename : chosen.title
        if let db = try? store.database() {
            if request.scrapPage != nil,
               NotebookWindowCoordinator.shared.perform(request.noteId, .relinkPages(
                   oldKey: request.oldBookKey,
                   newKey: chosen.id,
                   newTitle: resolvedTitle,
                   entryId: request.entryId
               )) {
                return
            }
            if request.scrapPage != nil {
                let pages = (try? db.studyPages(notebookId: request.noteId)) ?? []
                let updated: [(page: Int, payload: String)] = pages.compactMap { row in
                    guard let nextPayload = FumihaIosRootKt.relinkScrapPagesPayload(
                        payload: row.payload,
                        oldKey: request.oldBookKey,
                        newKey: chosen.id,
                        newTitle: resolvedTitle,
                        entryId: request.entryId
                    ) else { return nil }
                    return (page: row.page, payload: nextPayload)
                }
                if !updated.isEmpty {
                    let nowMs = Int64((Date().timeIntervalSince1970 * 1000.0).rounded())
                    try? db.saveStudyPages(notebookId: request.noteId, pages: updated, updatedAt: nowMs)
                }
                controller.relinkScrapBookKey(oldKey: request.oldBookKey, newKey: chosen.id, newTitle: resolvedTitle, entryId: request.entryId)
            }
            try? db.relinkStudyBook(
                oldBookId: request.oldBookKey.isEmpty ? nil : request.oldBookKey,
                newBookId: chosen.id,
                newBookTitle: resolvedTitle,
                oldBookTitle: request.oldBookTitle,
                entryId: request.entryId.isEmpty ? nil : request.entryId
            )
            refreshStudyNotebooks(preferredActiveId: request.noteId)
        }
        _ = handleAnnotationAction(command: "dismissTool", payload: "", state: controller.currentState())
        let noteTitle = controller.currentState().studyNotebooks().first(where: { $0.id == request.noteId })?.title ?? ""
        openBook(uiId: uiId, initialPage: request.page, location: request.location, then: { [weak self] in
            guard let self else { return }
            self.controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(state: self.controller.currentState(), updates: [
                "r.scrap.full": false,
                "r.returnNote": [
                    "noteId": request.noteId,
                    "noteTitle": noteTitle,
                    "page": Int32(request.page),
                    "entryId": request.entryId,
                    "scrapPage": Int32(request.scrapPage ?? 0),
                    "returnToOverlay": false,
                ],
            ]))
            self.showMessage(String(localized: "The source book was linked again."))
        })
    }

    private func loadCalibreFeed(url: URL, rememberAddress: Bool) {
        let cur = controller.calibreState
        guard !cur.busy, let rootURL = calibreRootURL, CalibreClient.sameOrigin(url, rootURL) else { return }
        updateCalibre(busy: true, status: CalibreStatus.none, detailMessage: "")
        calibreTask?.cancel()
        calibreTask = Task { @MainActor in
            defer { if !Task.isCancelled { updateCalibre(busy: false) } }
            do {
                let feed = try await CalibreClient.fetchFeed(
                    url: url,
                    rootURL: rootURL,
                    username: cur.username,
                    password: cur.password
                )
                try Task.checkCancellation()
                if let existing = controller.calibreState.feed {
                    calibreHistory.append(existing)
                }
                if rememberAddress {
                    defaults.set(cur.address.trimmingCharacters(in: .whitespacesAndNewlines), forKey: Self.calibreAddressKey)
                }
                updateCalibre(feed: feed, canGoBack: !calibreHistory.isEmpty, status: CalibreStatus.none, detailMessage: "")
            } catch CalibreClient.ClientError.authenticationRequired {
                updateCalibre(status: .authError, detailMessage: "")
            } catch {
                if !Task.isCancelled && !(error is CancellationError) {
                    updateCalibre(status: .connectionError, detailMessage: "")
                }
            }
        }
    }
}

extension Data {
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

/// Hosts the Compose controller and reports the window's reserved regions to it. A dual-screen
/// phone marks the hinge between its two screens as a division, and a fully covered area as an
/// occlusion; either becomes the fold the layouts read. A device with no such region reports none,
/// which leaves the layout exactly as it was before folds existed.
/// What the reader's keys need before they act: the screen showing, the page read and the quotes
/// the book's notebooks keep for it.
struct ReaderKeyContext {
    var reader = false
    var notes = false
    var page: Int32 = 1
    var quotes: [BookQuote] = []
    var pageKeysFree = false
}

/// The reader's keyboard shortcuts: one key command per row of the shared table, so holding ⌘ on an
/// iPad lists them with their titles, and the same rows answer on a hardware keyboard.
final class ReaderKeyCommands: NSObject {
    /// A row of the shared table, with the key's UIKit input.
    private struct Row {
        let shortcut: ReaderShortcut
        let input: String
        let command: Bool
        let shift: Bool
        let turnsPage: Bool

        /// The title, as the shared table names the shortcut and the localizable strings spell it.
        var title: String {
            switch shortcut.name {
            case "PageNext": return "Next page"
            case "PagePrevious": return "Previous page"
            case "FindInBook": return "Find in book"
            case "NewNote": return "New notebook page"
            case "SplitNotebook": return "Notebook beside the book"
            case "QuotePrevious": return "Previous quote"
            case "QuoteNext": return "Next quote"
            default: return "Reading"
            }
        }
    }

    private let dispatch: (String) -> Void
    private let context: () -> ReaderKeyContext
    private let rows: [Row]

    init(dispatch: @escaping (String) -> Void, context: @escaping () -> ReaderKeyContext) {
        self.dispatch = dispatch
        self.context = context
        rows = ReaderShortcutKt.readerShortcutBindings.compactMap { binding in
            guard let input = ReaderKeyCommands.input(forKey: binding.key.name) else { return nil }
            return Row(
                shortcut: binding.shortcut,
                input: input,
                command: binding.command,
                shift: binding.shift,
                turnsPage: binding.turnsPage
            )
        }
        super.init()
    }

    /// The commands a keyboard shows. The page keys step aside while a text field waits for them.
    func keyCommands() -> [UIKeyCommand] {
        let free = context().pageKeysFree
        let rows = rows.compactMap { row -> UIKeyCommand? in
            if row.turnsPage && !free { return nil }
            var flags: UIKeyModifierFlags = []
            if row.command { flags.insert(.command) }
            if row.shift { flags.insert(.shift) }
            let command = UIKeyCommand(input: row.input, modifierFlags: flags, action: #selector(handleShortcut(_:)))
            command.discoverabilityTitle = NSLocalizedString(row.title, comment: "Reader keyboard shortcut")
            command.wantsPriorityOverSystemBehavior = true
            return command
        }
        // Escape closes what is open and stops there; unlike leaving the reader, it never leaves
        // the book. It answers on every screen, since what is open decides what it closes.
        let escape = UIKeyCommand(input: UIKeyCommand.inputEscape, modifierFlags: [], action: #selector(handleEscape(_:)))
        escape.wantsPriorityOverSystemBehavior = true
        return rows + [escape]
    }

    @objc func handleEscape(_ sender: UIKeyCommand) {
        dispatch("escape")
    }

    /// Runs the shortcut a key command stands for, where its screen is the one showing.
    @objc func handleShortcut(_ sender: UIKeyCommand) {
        let command = sender.modifierFlags.contains(.command)
        let shift = sender.modifierFlags.contains(.shift)
        guard let row = rows.first(where: { $0.input == sender.input && $0.command == command && $0.shift == shift })
        else { return }
        let context = context()
        // A new page is also the notebook's own screen's; every other shortcut is the reader's.
        let allowed = context.reader || (context.notes && row.shortcut.name == "NewNote")
        guard allowed else { return }
        guard let action = ReaderShortcutKt.readerShortcutAction(
            shortcut: row.shortcut,
            page: context.page,
            quotes: context.quotes
        ) else { return }
        dispatch(action)
    }

    private static func input(forKey name: String) -> String? {
        switch name {
        case "Left": return UIKeyCommand.inputLeftArrow
        case "Right": return UIKeyCommand.inputRightArrow
        case "Space": return " "
        case "F": return "f"
        case "N": return "n"
        case "D": return "d"
        case "BracketLeft": return "["
        case "BracketRight": return "]"
        default: return nil
        }
    }
}

final class FumihaWindowHostController: UIViewController {
    private let content: UIViewController
    private weak var controller: FumihaIosController?
    private(set) var shortcuts: ReaderKeyCommands?
    private var edgeBack: EdgeBack?

    init(content: UIViewController, controller: FumihaIosController) {
        self.content = content
        self.controller = controller
        super.init(nibName: nil, bundle: nil)
        shortcuts = ReaderKeyCommands(
            dispatch: { [weak controller] action in controller?.dispatch(action: action) },
            context: { [weak controller] in
                guard let state = controller?.currentState() else { return ReaderKeyContext() }
                let screen = state.s(path: "screen", default: "library")
                return ReaderKeyContext(
                    reader: screen == "reader",
                    notes: screen == "notes",
                    page: state.i(path: "r.page", default: 1),
                    quotes: state.bookQuotes(),
                    pageKeysFree: state.readerPageKeysFree()
                )
            }
        )
    }

    /// For tests: the shortcuts act through the given commands instead of a reader controller.
    init(content: UIViewController, shortcuts: ReaderKeyCommands) {
        self.content = content
        self.controller = nil
        self.shortcuts = shortcuts
        super.init(nibName: nil, bundle: nil)
    }

    @available(*, unavailable)
    required init?(coder: NSCoder) {
        fatalError("init(coder:) has not been implemented")
    }

    /// The reader's shortcuts; holding ⌘ lists them, and each answers only on its own screen.
    override var keyCommands: [UIKeyCommand]? { shortcuts?.keyCommands() }

    override func viewDidLoad() {
        super.viewDidLoad()
        addChild(content)
        content.view.frame = view.bounds
        content.view.autoresizingMask = [.flexibleWidth, .flexibleHeight]
        view.addSubview(content.view)
        content.didMove(toParent: self)
        if let controller {
            let back = EdgeBack(
                canGoBack: { [weak controller] in controller?.canEdgeBack() ?? false },
                moved: { [weak controller] x, y, width in controller?.edgeBackMoved(x: x, y: y, width: width) },
                ended: { [weak controller] x, speed in controller?.edgeBackEnded(x: x, speed: speed) },
                cancelled: { [weak controller] in controller?.edgeBackCancelled() }
            )
            back.attach(to: view)
            edgeBack = back
        }
    }

    override func viewDidLayoutSubviews() {
        super.viewDidLayoutSubviews()
        content.view.frame = view.bounds
        reportReservedRegions()
    }

    private func reportReservedRegions() {
        guard let controller else { return }
        guard #available(iOS 27.1, *) else {
            controller.reportReservedRegion(
                orientation: nil, startDp: 0, endDp: 0,
                separatesWindow: false, occludes: false, halfOpened: false
            )
            return
        }
        let regions = view.reservedRegions(kind: .division) + view.reservedRegions(kind: .occlusion)
        guard let region = regions.first(where: { $0.isActive && spansWindow($0.frame) }) else {
            controller.reportReservedRegion(
                orientation: nil, startDp: 0, endDp: 0,
                separatesWindow: false, occludes: false, halfOpened: false
            )
            return
        }
        // The region's frame is in the view's points, which are the dp Compose measures in.
        let frame = region.frame
        let vertical = frame.height >= frame.width
        // Only a hinge divides the window and makes the phone one that is half-opened. A camera housing
        // or the island is a strip reserved beside the page: taken for a hinge it laid the reader out as
        // a folding phone on a phone that does not fold, its page and its keys in bands of a tabletop.
        let divides = region.kind == .division
        controller.reportReservedRegion(
            orientation: vertical ? "vertical" : "horizontal",
            startDp: Float(vertical ? frame.minX : frame.minY),
            endDp: Float(vertical ? frame.maxX : frame.maxY),
            separatesWindow: divides,
            occludes: region.kind == .occlusion,
            halfOpened: divides
        )
    }

    /// A hinge runs the whole way across the window in one direction, like Android's folding
    /// feature. A camera housing or the island is a small reserved region and is not a fold.
    private func spansWindow(_ frame: CGRect) -> Bool {
        let bounds = view.bounds
        guard bounds.width > 0, bounds.height > 0 else { return false }
        return frame.height >= bounds.height * 0.9 || frame.width >= bounds.width * 0.9
    }
}

/// A swipe in from the left edge of the screen goes back, as the drawn buttons do. Every other
/// gesture waits for this one to fail, so the same swipe does not turn the page as well; a touch that
/// starts anywhere but at the edge fails it at once, and so does one made while nothing is open to
/// go back from. The Pencil never starts it: it writes up to the edge. The screen follows the finger,
/// and whether it goes back is settled when the finger is lifted.
final class EdgeBack: NSObject, UIGestureRecognizerDelegate {
    private let canGoBack: () -> Bool
    private let moved: (Double, Double, Double) -> Void
    private let ended: (Double, Double) -> Void
    private let cancelled: () -> Void

    init(canGoBack: @escaping () -> Bool, moved: @escaping (Double, Double, Double) -> Void,
         ended: @escaping (Double, Double) -> Void, cancelled: @escaping () -> Void) {
        self.canGoBack = canGoBack
        self.moved = moved
        self.ended = ended
        self.cancelled = cancelled
        super.init()
    }

    func attach(to view: UIView) {
        let pan = UIScreenEdgePanGestureRecognizer(target: self, action: #selector(swiped(_:)))
        pan.edges = .left
        pan.allowedTouchTypes = [NSNumber(value: UITouch.TouchType.direct.rawValue)]
        pan.delegate = self
        view.addGestureRecognizer(pan)
    }

    @objc private func swiped(_ pan: UIScreenEdgePanGestureRecognizer) {
        guard let view = pan.view else { return cancelled() }
        let way = pan.translation(in: view)
        switch pan.state {
        case .began, .changed: moved(Double(way.x), Double(way.y), Double(view.bounds.width))
        case .ended: ended(Double(way.x), Double(pan.velocity(in: view).x))
        case .cancelled, .failed: cancelled()
        default: break
        }
    }

    func gestureRecognizerShouldBegin(_ gestureRecognizer: UIGestureRecognizer) -> Bool {
        canGoBack()
    }

    func gestureRecognizer(_ gestureRecognizer: UIGestureRecognizer,
                           shouldBeRequiredToFailBy other: UIGestureRecognizer) -> Bool {
        true
    }
}
