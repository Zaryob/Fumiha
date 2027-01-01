import SwiftUI
import UIKit
@preconcurrency import FumihaKit

/// The role a scene plays. The first scene is the main one and owns everything; every further
/// scene is a notebook window, which owns one notebook and nothing else.
enum FumihaSceneRole {
    case main
    case notebook
}

/// Which scene is the main one. Held in memory for the life of the process: when the main window
/// closes the next scene made is the main one again, and a notebook window keeps saving meanwhile.
@MainActor
final class SceneRoleRegistry {
    static let shared = SceneRoleRegistry()

    private var mainSceneID: String?
    private var roles: [String: FumihaSceneRole] = [:]
    private var observing = false

    private init() {}

    func startObserving() {
        guard !observing else { return }
        observing = true
        NotificationCenter.default.addObserver(
            forName: UIScene.didDisconnectNotification,
            object: nil,
            queue: .main
        ) { [weak self] note in
            // The scene itself is told of here, not its session.
            guard let scene = note.object as? UIScene else { return }
            let id = scene.session.persistentIdentifier
            Task { @MainActor in
                self?.disconnect(id)
            }
        }
    }

    func role(for scene: UIWindowScene) -> FumihaSceneRole {
        let id = scene.session.persistentIdentifier
        if let role = roles[id] { return role }
        // A restored notebook window comes back as one, whatever order the scenes are restored in.
        if scene.session.stateRestorationActivity?.activityType == NotebookWindowBridge.activityType {
            roles[id] = .notebook
            return .notebook
        }
        if mainSceneID == nil {
            mainSceneID = id
            roles[id] = .main
            return .main
        }
        roles[id] = .notebook
        return .notebook
    }

    #if DEBUG
    func resetForTesting() {
        mainSceneID = nil
        roles.removeAll()
    }
    #endif

    func disconnect(_ sessionID: String) {
        if mainSceneID == sessionID { mainSceneID = nil }
        roles.removeValue(forKey: sessionID)
        Task { @MainActor in
            await NotebookWindowCoordinator.shared.sceneDisconnected(sessionID)
        }
    }

    /// Brings the library's window forward, or makes one where none is left.
    func showMainScene() {
        let scene = mainScene()
        guard scene != nil || UIApplication.shared.supportsMultipleScenes else { return }
        UIApplication.shared.requestSceneSessionActivation(scene?.session, userActivity: nil, options: nil, errorHandler: nil)
    }

    func mainScene() -> UIWindowScene? {
        guard let mainSceneID else { return nil }
        return UIApplication.shared.connectedScenes
            .compactMap { $0 as? UIWindowScene }
            .first { $0.session.persistentIdentifier == mainSceneID }
    }
}

/// Reports the window scene a SwiftUI view is in, once its view is in a window.
private struct SceneSessionReader: UIViewControllerRepresentable {
    let onScene: (UIWindowScene) -> Void

    func makeUIViewController(context: Context) -> ReaderController {
        let controller = ReaderController()
        controller.onScene = onScene
        return controller
    }

    func updateUIViewController(_ controller: ReaderController, context: Context) {
        controller.onScene = onScene
    }

    final class ReaderController: UIViewController {
        var onScene: ((UIWindowScene) -> Void)?

        override func viewDidAppear(_ animated: Bool) {
            super.viewDidAppear(animated)
            guard let scene = view.window?.windowScene else { return }
            SceneRoleRegistry.shared.startObserving()
            onScene?(scene)
        }
    }
}

/// The root of one scene: the main app as it was, or a window that shows one notebook.
struct FumihaSceneRoot: View {
    let bridge: FumihaIosBridge
    @State private var role: FumihaSceneRole?
    @State private weak var own: UIWindowScene?
    /// Whether what lies under the clock is dark. The scene is dark then, which is what turns the
    /// clock and the signs beside it white; what the app draws stays light.
    @State private var lightStatusText = false

    var body: some View {
        ZStack {
            Color(uiColor: .systemBackground).ignoresSafeArea()
            switch role {
            case .main:
                FumihaComposeView(bridge: bridge)
                    // Without this the system makes a new window for every file opened from outside.
                    .handlesExternalEvents(preferring: ["*"], allowing: ["*"])
                    .background { DeviceTranslationHost(translator: bridge.translator) }
            case .notebook:
                NotebookWindowSceneView(store: bridge.store, customTemplates: bridge.customTemplateStore)
                    // A file or a link opened from outside belongs to the library's window, not to this one.
                    .handlesExternalEvents(preferring: [], allowing: [])
            case nil:
                EmptyView()
            }
            SceneSessionReader { scene in
                own = scene
                if role == nil {
                    role = SceneRoleRegistry.shared.role(for: scene)
                }
            }
            .frame(width: 0, height: 0)
        }
        .ignoresSafeArea()
        .onOpenURL { url in
            bridge.handleIncomingURL(url)
            // The system may still hand it to a notebook's window it had put away; the book opens in the library's.
            Task { @MainActor in
                try? await Task.sleep(for: .milliseconds(300))
                guard role == .notebook else { return }
                SceneRoleRegistry.shared.showMainScene()
                // A window made only for that file holds no notebook, and none is left behind.
                if let session = own?.session, SceneRoleRegistry.shared.mainScene() != nil,
                   !NotebookWindowCoordinator.shared.holdsNotebook(sceneSessionID: session.persistentIdentifier) {
                    UIApplication.shared.requestSceneSessionDestruction(session, options: nil, errorHandler: nil)
                }
            }
        }
        .preferredColorScheme(lightStatusText ? .dark : .light)
        .onReceive(NotificationCenter.default.publisher(for: Notification.Name("FumihaStatusText"))) { note in
            if role == .main { lightStatusText = note.userInfo?["light"] as? Bool ?? false }
        }
        .onReceive(NotificationCenter.default.publisher(for: UIApplication.didEnterBackgroundNotification)) { _ in
            Task { @MainActor in
                await NotebookWindowCoordinator.shared.appDidEnterBackground()
            }
        }
    }
}

/// The SwiftUI wrapper around a notebook window's controller.
private struct NotebookWindowSceneView: UIViewControllerRepresentable {
    let store: BookStore
    let customTemplates: IosCustomPaperTemplateStore

    func makeUIViewController(context: Context) -> NotebookWindowSceneController {
        NotebookWindowSceneController(store: store, customTemplates: customTemplates)
    }

    func updateUIViewController(_ controller: NotebookWindowSceneController, context: Context) {}
}

/// Builds a notebook window once its scene is known, and tears it down with the scene.
final class NotebookWindowSceneController: UIViewController {
    private let store: BookStore
    private let customTemplates: IosCustomPaperTemplateStore
    private var bridge: NotebookWindowBridge?
    private var compose: UIViewController?

    init(store: BookStore, customTemplates: IosCustomPaperTemplateStore) {
        self.store = store
        self.customTemplates = customTemplates
        super.init(nibName: nil, bundle: nil)
    }

    @available(*, unavailable)
    required init?(coder: NSCoder) {
        fatalError("init(coder:) has not been implemented")
    }

    override func viewDidAppear(_ animated: Bool) {
        super.viewDidAppear(animated)
        guard bridge == nil, let scene = view.window?.windowScene else { return }
        let restoredId = scene.session.stateRestorationActivity.flatMap { activity -> String? in
            guard activity.activityType == NotebookWindowBridge.activityType else { return nil }
            return activity.userInfo?["notebookId"] as? String
        }
        let window = NotebookWindowBridge(
            store: store,
            customTemplates: customTemplates,
            restoredNotebookId: restoredId
        )
        window.attach(scene: scene)
        bridge = window
        let content = window.makeViewController()
        compose = content
        addChild(content)
        content.view.frame = view.bounds
        content.view.autoresizingMask = [.flexibleWidth, .flexibleHeight]
        view.addSubview(content.view)
        content.didMove(toParent: self)
        window.start()
    }
}

/// One notebook in a window of its own. It is the notebook's owner for the life of the window: it
/// saves its pages and nothing else. It never writes preferences, positions, bookmarks, widgets,
/// watch, audio or sync state, and never migrates, imports books or cleans the library; the main
/// bridge does those once per process.
@MainActor
final class NotebookWindowBridge: NSObject, NotebookWindowSession, UIDocumentPickerDelegate {
    static let activityType = "io.github.zaryob.fumiha.notebook-window"

    let store: BookStore
    private let customTemplates: IosCustomPaperTemplateStore
    private let coordinator = NotebookWindowCoordinator.shared
    private(set) var controller: FumihaIosController!
    private weak var scene: UIWindowScene?
    private(set) var sceneSessionID: String?
    private var ownedNotebookId: String?
    private var lastPageIndex = 0
    private var started = false
    private var compose: UIViewController?
    /// Whether the window asked to close: a deleted notebook takes its window with it.
    private(set) var closeRequested = false
    #if DEBUG
    /// Tests count the times this window was asked to come forward.
    private(set) var bringToFrontCount = 0
    /// Tests say whether both windows are seen side by side; a simulator scene has no frame.
    fileprivate var bothWindowsVisibleForTesting: Bool?
    /// Tests make the store refuse a page write, as a full disk does.
    var failPageWritesForTesting = false
    #endif

    var notebookId: String? { ownedNotebookId }

    private let restoredNotebookId: String?

    init(store: BookStore, customTemplates: IosCustomPaperTemplateStore, restoredNotebookId: String?) {
        self.store = store
        self.customTemplates = customTemplates
        self.restoredNotebookId = restoredNotebookId
        super.init()
        let platform = NotebookWindowPlatform()
        controller = FumihaIosController(platform: platform)
        platform.bridge = self
        controller.attachNotebookBackend(backend: NotebookWindowBackend(self, customTemplates: customTemplates))
    }

    func attach(scene: UIWindowScene) {
        self.scene = scene
        sceneSessionID = scene.session.persistentIdentifier
        coordinator.track(self)
        if let id = ownedNotebookId { setRestorationActivity(id) }
    }

    /// Loads the notebook list and shows the restored notebook, the one reserved for this window,
    /// or the chooser.
    func start() {
        guard !started else { return }
        started = true
        reloadState()
        // Taking a notebook means the main window saves and lets go first, so it is not done inline.
        if let restored = restoredNotebookId, notebookExists(restored) {
            Task { @MainActor [weak self] in
                _ = await self?.chooseNotebook(restored)
            }
        } else if let waiting = coordinator.takeWaitingNotebook() {
            Task { @MainActor [weak self] in
                _ = await self?.chooseNotebook(waiting)
            }
        }
        // Otherwise the chooser stays: a "+" window always asks which notebook to open.
    }

    /// Takes the notebook for this window. False when another window already has it, or when the
    /// main window could not save what it was still holding; this window then keeps asking.
    @discardableResult
    func chooseNotebook(_ id: String) async -> Bool {
        guard notebookExists(id) else { return false }
        guard await coordinator.claimForWindow(id, by: self) else { return false }
        ownedNotebookId = id
        controller.openNotebookWindow(notebookId: id)
        lastPageIndex = Int(controller.notebookWindowPageIndex())
        reloadState()
        setRestorationActivity(id)
        // A quote or note the main window made while this scene was being made lands here now.
        for write in coordinator.takePendingWrites(id) {
            _ = performNotebookWrite(write)
        }
        return true
    }

    // MARK: - NotebookWindowSession

    func performNotebookWrite(_ write: NotebookWrite) -> Bool {
        guard let id = ownedNotebookId else { return false }
        switch write {
        case let .quote(quote):
            // The quote is staged in this window's notebook. The window only comes forward when it
            // is not already side by side with the book: taking the person away from the book would
            // hide the page they were reading.
            if !controller.scrapbookLoaded() || controller.scrapbookNotebookId() != id {
                controller.openNotebookWindow(notebookId: id)
            }
            controller.stageScrapQuote(
                id: quote.id,
                text: quote.text,
                bookKey: quote.bookKey,
                bookTitle: quote.bookTitle,
                page: quote.page,
                location: quote.location,
                pageLabel: quote.pageLabel
            )
            if !bothWindowsVisible() { bringToFront() }
            return true

        case let .addEntry(row, sketchInk):
            guard let db = try? store.database() else { return true }
            let nowMs = Int64((Date().timeIntervalSince1970 * 1000).rounded())
            // What this window is still holding goes to the store first: the sketch becomes a page
            // of its own, and nothing still wet may land on top of it afterwards.
            controller.flushScrapbook()
            try? db.saveStudyEntry(row)
            if let sketchInk {
                let stored = (try? db.studyPages(notebookId: id)) ?? []
                let afterStored = (stored.map(\.page).max() ?? -1) + 1
                let index = max(afterStored, Int(controller.scrapbookPageCount()))
                let lastPayload = stored.first { $0.page == afterStored - 1 }?.payload ?? ""
                let payload = NotebookCompatKt.sketchPagePayload(inkPayload: sketchInk, lastPagePayload: lastPayload)
                try? db.saveStudyPage(CatalogStudyPage(notebookId: id, page: index, payload: payload, updatedAt: nowMs))
                // Joins the window's writer, then loads every page including the new one.
                controller.openNotebookWindow(notebookId: id)
            }
            reloadState()
            return true

        case let .updateEntry(row):
            try? store.database().saveStudyEntry(row)
            reloadState()
            return true

        case let .deleteEntry(entryId, _):
            try? store.database().deleteStudyEntry(id: entryId)
            reloadState()
            return true

        case let .reorderEntries(_, orderedIds):
            try? store.database().reorderStudyEntries(notebookId: id, orderedIds: orderedIds)
            reloadState()
            return true

        case let .rename(title):
            guard let db = try? store.database() else { return true }
            let nowMs = Int64((Date().timeIntervalSince1970 * 1000).rounded())
            try? db.renameStudyNotebook(id: id, title: title, updatedAt: nowMs)
            reloadState()
            return true

        case let .template(template):
            guard let db = try? store.database() else { return true }
            let nowMs = Int64((Date().timeIntervalSince1970 * 1000).rounded())
            controller.reduceAction(action: "noteTemplate:\(template)")
            try? db.updateStudyNotebookTemplate(id: id, template: template, updatedAt: nowMs)
            reloadState()
            return true

        case let .cover(cover):
            guard let db = try? store.database() else { return true }
            let nowMs = Int64((Date().timeIntervalSince1970 * 1000).rounded())
            try? db.updateStudyNotebookCover(id: id, cover: cover, updatedAt: nowMs)
            reloadState()
            return true

        case let .relinkPages(oldKey, newKey, newTitle, entryId):
            guard let db = try? store.database() else { return true }
            let nowMs = Int64((Date().timeIntervalSince1970 * 1000).rounded())
            // What is in this window's memory goes to the store first, so the relink is applied to
            // it rather than to an older copy the window would later write over.
            controller.flushScrapbook()
            let pages = (try? db.studyPages(notebookId: id)) ?? []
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
                try? db.saveStudyPages(notebookId: id, pages: updated, updatedAt: nowMs)
            }
            controller.openNotebookWindow(notebookId: id)
            reloadState()
            return true
        }
    }

    func notebookDeleted(_ id: String) {
        guard ownedNotebookId == id else { return }
        // Deleted means deleted: the window's unsaved ink must not bring the notebook back.
        controller.forgetNotebookWindowNotebook()
        ownedNotebookId = nil
        closeWindow()
    }

    func notebookRestored(_ id: String) {
        reloadState()
    }

    func flushAndWait() async -> Bool {
        guard controller != nil else { return true }
        let saved: Bool = await withCheckedContinuation { continuation in
            controller.awaitNotebookWindowWrites { error in
                continuation.resume(returning: error == nil)
            }
        }
        lastPageIndex = Int(controller.notebookWindowPageIndex())
        return saved
    }

    func reloadFromStore() async {
        guard let id = ownedNotebookId else {
            reloadState()
            return
        }
        if !notebookExists(id) {
            notebookDeleted(id)
            return
        }
        // A stroke drawn while the sync read the store is saved first, so the reload cannot drop it.
        // If that save fails, reloading would drop the stroke: say so and keep the page as it is.
        guard await flushAndWait() else {
            reportSaveFailure()
            return
        }
        controller.openNotebookWindow(notebookId: id)
        reloadState()
    }

    func bringToFront() {
        #if DEBUG
        bringToFrontCount += 1
        #endif
        guard let scene else { return }
        UIApplication.shared.requestSceneSessionActivation(scene.session, userActivity: nil, options: nil, errorHandler: nil)
    }

    /// Whether the main window and this window are both on screen, side by side. Bringing this one
    /// forward then would take the person away from the book they are reading.
    func bothWindowsVisible() -> Bool {
        #if DEBUG
        if let override = bothWindowsVisibleForTesting { return override }
        #endif
        guard let mainScene = SceneRoleRegistry.shared.mainScene(), let scene, mainScene !== scene,
              let mainFrame = Self.sceneFrame(mainScene), let frame = Self.sceneFrame(scene) else { return false }
        let overlap = mainFrame.intersection(frame)
        guard !overlap.isNull, overlap.width > 0, overlap.height > 0 else { return true }
        // One window covering the other is not "both visible"; two partial frames are.
        let covered = (overlap.width * overlap.height) / max(1, frame.width * frame.height)
        return covered < 0.9
    }

    private static func sceneFrame(_ scene: UIWindowScene) -> CGRect? {
        guard let window = scene.windows.first(where: \.isKeyWindow) ?? scene.windows.first else { return nil }
        return window.convert(window.bounds, to: nil)
    }

    /// Says, in this window, that the last save failed: the page stays here rather than changing hands.
    func reportSaveFailure() {
        let alert = UIAlertController(
            title: String(localized: "Notebook"),
            message: String(localized: "The notebook page could not be saved."),
            preferredStyle: .alert
        )
        alert.addAction(UIAlertAction(title: String(localized: "OK"), style: .default))
        present(alert)
    }

    func releaseOwnership() {
        guard let id = ownedNotebookId else { return }
        ownedNotebookId = nil
        controller.closeNotebookWindow()
        coordinator.release(id, by: self)
    }

    func closeWindow() {
        closeRequested = true
        guard let scene else { return }
        UIApplication.shared.requestSceneSessionDestruction(scene.session, options: nil, errorHandler: nil)
    }

    #if DEBUG
    /// Tests drive a window without a scene; the life-cycle calls are the same ones a scene makes.
    func setSceneSessionIDForTesting(_ id: String) {
        sceneSessionID = id
        NotebookWindowCoordinator.shared.track(self)
    }

    /// Tests decide whether the two windows are seen side by side; a simulator scene has no frame.
    func setBothWindowsVisibleForTesting(_ visible: Bool) {
        bothWindowsVisibleForTesting = visible
    }

    /// The screenshots need a stroke on the notebook window's own page.
    func drawShotStroke() {
        controller.scrapbookCommitPenStroke(
            tool: "pen",
            width: 3,
            color: "#1E1D1B",
            pointsFlat: [60, 200, 180, 260, 300, 190, 420, 250],
            flush: true
        )
        controller.scrapbookAddText(x: 120, y: 120, text: "Pencerede yazıldı", flush: true)
    }
    #endif

    // MARK: - Presentation and small reports

    /// A picker or sheet this window asks for appears over this window, never over the main one.
    func present(_ controller: UIViewController) {
        guard let compose else { return }
        var top = compose
        while let presented = top.presentedViewController { top = presented }
        top.present(controller, animated: true)
    }

    func presentTemplateImport() {
        let picker = UIDocumentPickerViewController(forOpeningContentTypes: [.image, .pdf], asCopy: true)
        picker.delegate = self
        picker.allowsMultipleSelection = false
        present(picker)
    }

    func documentPicker(_ controller: UIDocumentPickerViewController, didPickDocumentsAt urls: [URL]) {
        guard let url = urls.first else { return }
        let scoped = url.startAccessingSecurityScopedResource()
        defer { if scoped { url.stopAccessingSecurityScopedResource() } }
        switch customTemplates.inspectOrImport(url: url) {
        case let .imported(template):
            self.controller.notifyCustomTemplateImported(templateId: template.id)
        case let .needsPdfPageChoice(path, displayName, pageCount):
            self.controller.notifyPendingPdfTemplate(handle: path, displayName: displayName, pageCount: Int32(pageCount))
        case .failed:
            break
        }
    }

    var exportFormat: String {
        let format = controller.currentState().s(path: "opt.exp", default: "pdf")
        return ["pdf", "md", "txt"].contains(format) ? format : "pdf"
    }

    func lastPageIndexForWindow() -> Int { lastPageIndex }

    func rememberPage(_ page: Int) { lastPageIndex = page }

    // MARK: - State

    func makeViewController() -> UIViewController {
        let content = controller.makeNotebookWindowViewController()
        compose = content
        return content
    }

    func reloadState() {
        guard let db = try? store.database() else { return }
        let now = Int64((Date().timeIntervalSince1970 * 1000).rounded())
        let activeRows = (try? db.studyNotebooks(binned: false)) ?? []
        // The main window takes the ones whose days are over out of the store; here they are only not shown.
        let binnedRows = NotebookBin.kept((try? db.studyNotebooks(binned: true)) ?? [], now: now)
        let snapshots = (activeRows + binnedRows).map { row in
            IosStudyNotebookSnapshot(
                id: row.id,
                title: row.title,
                template: row.template,
                count: 0,
                book: 0,
                bookTitle: "",
                updatedAt: row.updatedAt,
                cover: row.cover,
                deletedAt: row.deletedAt
            )
        }
        let entries = ((try? db.studyEntries(notebookId: ownedNotebookId ?? "")) ?? []).map { row in
            IosStudyEntrySnapshot(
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
                inkPayload: row.inkPayload ?? ""
            )
        }
        controller.applyNotebookWindowState(
            notebooks: snapshots,
            entries: entries,
            activeId: ownedNotebookId ?? ""
        )
    }

    private func notebookExists(_ id: String) -> Bool {
        guard !id.isEmpty, let db = try? store.database() else { return false }
        let rows = ((try? db.studyNotebooks(binned: false)) ?? []) + ((try? db.studyNotebooks(binned: true)) ?? [])
        return rows.contains { $0.id == id && $0.deletedAt == 0 }
    }

    private func setRestorationActivity(_ id: String) {
        guard let scene else { return }
        let activity = NSUserActivity(activityType: Self.activityType)
        activity.title = String(localized: "Notebook")
        activity.userInfo = ["notebookId": id]
        activity.targetContentIdentifier = "notebook:\(id)"
        activity.isEligibleForHandoff = false
        activity.isEligibleForSearch = false
        activity.isEligibleForPrediction = false
        scene.session.stateRestorationActivity = activity
    }

    /// The main bridge keeps notebook page positions as preferences; this window only reports them.
    func reportPosition() {
        guard let id = ownedNotebookId else { return }
        lastPageIndex = Int(controller.notebookWindowPageIndex())
        coordinator.mainBridge()?.rememberNotebookPage(id, page: lastPageIndex)
    }
}

/// The window's platform: it answers only the actions this pane can produce and never reaches the
/// main bridge, whose state belongs to another window.
private final class NotebookWindowPlatform: NSObject, FumihaIosPlatform {
    weak var bridge: NotebookWindowBridge?

    func handleAction(action: String, state: UiState) -> Bool {
        MainActor.assumeIsolated { [weak bridge] in
            guard let bridge else { return false }
            if action.hasPrefix("windowOpen:") {
                let id = String(action.dropFirst("windowOpen:".count))
                Task { @MainActor in
                    _ = await bridge.chooseNotebook(id)
                }
                return true
            }
            switch action {
            case "exportStudyNote":
                NotebookWindowExport.export(bridge: bridge)
                return true
            default:
                return false
            }
        }
    }

    func createReaderPageView(bookId: Int32, page: Int32) -> UIView { UIView() }
    func updateReaderPageView(view: UIView, state: UiState) {}
    func whenPageStands(view: UIView, done: @escaping () -> Void) { done() }
    func readerPageDrawn(view: UIView, done: @escaping () -> Void) { done() }
    func pdfPreview(view: UIView, page: Int32, done: @escaping (UIImage?) -> Void) { done(nil) }
    func createTourPageView() -> UIView { UIView() }
    func keepSampleBook(path: String, sample: SampleBook) {}
    func sampleShelf(bookId: Int32) -> SampleShelf? { nil }
    func updateTourPageView(
        view: UIView, state: UiState, key: String, html: String,
        selected: String, marked: String, markStyle: String, spoken: String
    ) {}
    func createComparisonPageView() -> UIView { UIView() }
    func updateComparisonPageView(view: UIView, bookId: Int32, page: Int32, background: String) {}
    func loadCoverBytes(bookId: Int32) -> KotlinByteArray? { nil }
    func loadProfilePhotoBytes(name: String) -> KotlinByteArray? { nil }
    func loadPageThumbnailBytes(bookId: Int32, page: Int32) -> KotlinByteArray? { nil }
    func currentPdfTextLayout(bookId: Int32, page: Int32) -> IosPdfTextLayoutSnapshot? { nil }
    func loadPdfFigureBytes(page: Int32, left: Float, top: Float, right: Float, bottom: Float) -> KotlinByteArray? { nil }
}

/// The window's notebook backend. Every page write is checked against ownership, so a window that
/// has given its notebook up can never write over what its next owner saves.
private final class NotebookWindowBackend: NSObject, FumihaIosNotebookBackend {
    private weak var bridge: NotebookWindowBridge?
    private let customTemplates: IosCustomPaperTemplateStore

    init(_ bridge: NotebookWindowBridge, customTemplates: IosCustomPaperTemplateStore) {
        self.bridge = bridge
        self.customTemplates = customTemplates
    }

    private struct SendableBox<Value>: @unchecked Sendable {
        let value: Value
    }

    private func onMain<T>(_ work: @MainActor (NotebookWindowBridge) throws -> T) rethrows -> T? {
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
            ((try? bridge.store.database().studyPages(notebookId: notebookId)) ?? []).map {
                IosStudyPageSnapshot(page: Int32($0.page), payload: $0.payload)
            }
        } ?? []
    }

    func loadAllStudyPages() -> [IosStudyNotebookPagesSnapshot] {
        onMain { bridge in
            let rows = (try? bridge.store.database().allStudyPages()) ?? []
            return Dictionary(grouping: rows, by: \.notebookId).map { key, list in
                IosStudyNotebookPagesSnapshot(
                    notebookId: key,
                    pages: list.map { IosStudyPageSnapshot(page: Int32($0.page), payload: $0.payload) }
                )
            }
        } ?? []
    }

    func loadLegacyStudyEntries(notebookId: String) -> [IosStudyEntrySnapshot] {
        onMain { bridge in
            ((try? bridge.store.database().studyEntries(notebookId: notebookId)) ?? []).map { row in
                IosStudyEntrySnapshot(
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
                    inkPayload: row.inkPayload ?? ""
                )
            }
        } ?? []
    }

    func saveStudyPages(notebookId: String, pages: [IosStudyPageSnapshot]) throws {
        let tuples = pages.map { (Int($0.page), $0.payload) }
        try onMain { bridge in
            // Only the owner writes a notebook's pages; a released window stays still.
            guard let owned = bridge.notebookId, owned == notebookId else { return }
            #if DEBUG
            if bridge.failPageWritesForTesting {
                throw NSError(domain: "Fumiha.NotebookWindow", code: 1)
            }
            #endif
            let nowMs = Int64((Date().timeIntervalSince1970 * 1000).rounded())
            // A failure here is thrown, not swallowed: the flush that follows must be able to say
            // the page was not saved, and the notebook must not change hands.
            try bridge.store.database().saveStudyPages(notebookId: notebookId, pages: tuples, updatedAt: nowMs)
        }
    }

    func loadNotebookPagePosition(notebookId: String) -> Int32 {
        onMain { bridge in Int32(bridge.lastPageIndexForWindow()) } ?? 0
    }

    func saveNotebookPagePosition(notebookId: String, page: Int32) {
        // A position stays in this window's memory; the main bridge writes the preference when the
        // window closes, so a notebook window writes none of its own.
        _ = onMain { bridge in bridge.rememberPage(Int(page)) }
    }

    func createNotebook(
        title: String,
        paperTemplate: String,
        cloth: String,
        firstPages: [String],
        landscape: Bool
    ) -> String {
        // A notebook window shows one notebook and makes none. The chooser has no "new".
        ""
    }

    func loadRecentTemplates() -> [String] { [] }
    func saveRecentTemplates(templates: [String]) {}

    func listCustomTemplates() -> [IosCustomTemplateSnapshot] {
        customTemplates.list().map {
            IosCustomTemplateSnapshot(id: $0.id, name: $0.name, createdAt: $0.createdAt, forPage: $0.forPage)
        }
    }

    func deleteCustomTemplate(id: String) {
        // Deleting a template clears a file, which the main bridge owns even from this window.
        _ = onMain { _ in
            NotebookWindowCoordinator.shared.mainBridge()?.deleteCustomTemplateFromWindow(id: id)
        }
    }

    func loadCustomTemplateBytes(id: String, thumbnail: Bool) -> KotlinByteArray? {
        customTemplates.imageData(id: id, thumbnail: thumbnail)?.kotlinBytes()
    }

    func requestCustomTemplateImport() {
        _ = onMain { bridge in bridge.presentTemplateImport() }
    }

    func renderPdfTemplateThumbBytes(handle: String, pageIndex: Int32) -> KotlinByteArray? {
        customTemplates.renderPdfPageThumbnail(path: handle, pageIndex: Int(pageIndex))?.kotlinBytes()
    }

    func importPdfTemplatePage(handle: String, displayName: String, pageIndex: Int32) -> String? {
        customTemplates.importPdfPage(path: handle, displayName: displayName, pageIndex: Int(pageIndex))?.id
    }

    func importPdfPagesAsync(handle: String, displayName: String, observer: IosPdfImportObserver) {
        let storeRef = customTemplates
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

    func currentBookHighlights() -> [IosScrapHighlightSnapshot] { [] }
    func allLibraryHighlights() -> [IosScrapHighlightSnapshot] { [] }

    func onScrapQuotePlaced(notebookId: String, pageIndex: Int32, itemId: String) {}

    func openScrapSource(bookKey: String, bookTitle: String, page: Int32, location: String) {
        // A quote's book opens in the main window, which owns the reader; this window never does.
        _ = onMain { _ in
            NotebookWindowCoordinator.shared.mainBridge()?.openScrapSourceFromNotebookWindow(
                bookKey: bookKey, bookTitle: bookTitle, page: Int(page), location: location
            )
        }
    }
}

/// Export from a notebook window: the window flushes its own notebook first, so the file holds the
/// stroke that is still wet, and the picker appears in this window, not in the main one.
@MainActor
enum NotebookWindowExport {
    static func export(bridge: NotebookWindowBridge) {
        guard let id = bridge.notebookId,
              let db = try? bridge.store.database(),
              let notebook = ((try? db.studyNotebooks(binned: false)) ?? []).first(where: { $0.id == id })
        else { return }
        bridge.controller.flushScrapbook()
        if bridge.exportFormat == "pdf" {
            exportPdf(bridge: bridge, notebook: notebook)
            return
        }
        var views = bridge.controller.currentScrapExportViews(notebookId: id)
        if views.isEmpty, let legacy = try? db.studyEntries(notebookId: id) {
            views = legacy.map { row in
                let strokes = UiStateKt.decodeStudyInk(raw: row.inkPayload ?? "")
                return StudyEntryView(
                    id: row.id, noteId: row.notebookId, kind: row.kind, body: row.body, quote: row.quote,
                    bookId: nil, bookKey: row.bookId, bookTitle: row.bookTitle, page: Int32(row.page ?? 0),
                    citation: "", location: row.location ?? "", hasInk: !strokes.isEmpty, inkStrokes: strokes
                )
            }
        }
        guard !views.isEmpty else { return }
        let format = bridge.exportFormat
        let filename = ReaderNotesExporter.studyNotebookFilename(title: notebook.title, format: format)
        let tempURL = FileManager.default.temporaryDirectory
            .appendingPathComponent("export-\(UUID().uuidString)")
            .appendingPathComponent(filename)
        do {
            try FileManager.default.createDirectory(at: tempURL.deletingLastPathComponent(), withIntermediateDirectories: true)
            try ReaderNotesExporter.writeStudyNotebookText(
                to: tempURL, format: format, title: notebook.title, entries: views
            )
            let picker = UIDocumentPickerViewController(forExporting: [tempURL], asCopy: true)
            bridge.present(picker)
        } catch {
            try? FileManager.default.removeItem(at: tempURL.deletingLastPathComponent())
        }
    }
    private static func exportPdf(bridge: NotebookWindowBridge, notebook: CatalogStudyNotebook) {
        guard bridge.controller.notebookHasPages(notebookId: notebook.id) else { return }
        let folder = FileManager.default.temporaryDirectory.appendingPathComponent("export-\(UUID().uuidString)")
        let file = folder.appendingPathComponent(ReaderNotesExporter.studyNotebookFilename(title: notebook.title, format: "pdf"))
        guard (try? FileManager.default.createDirectory(at: folder, withIntermediateDirectories: true)) != nil else { return }
        bridge.controller.exportNotebookPdf(notebookId: notebook.id, path: file.path) { [weak bridge] written in
            MainActor.assumeIsolated {
                guard written.boolValue, let bridge else {
                    try? FileManager.default.removeItem(at: folder)
                    return
                }
                bridge.present(UIDocumentPickerViewController(forExporting: [file], asCopy: true))
            }
        }
    }
}
