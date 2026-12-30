import Foundation
import UIKit
@preconcurrency import FumihaKit

/// A quote the book sends into a notebook. Passed to the window that owns the notebook so the
/// quote lands in the pages that window is holding, not in a second copy of them.
struct NotebookQuote {
    let id: String
    let text: String
    let bookKey: String
    let bookTitle: String
    let page: Int32
    let location: String
    let pageLabel: String
}

/// Everything the main bridge writes into a notebook by itself. Each case is handed to the notebook
/// window that owns the notebook; when no window owns it the main bridge does the write itself.
enum NotebookWrite {
    case addEntry(CatalogStudyEntry, sketchInk: String?)
    case updateEntry(CatalogStudyEntry)
    case deleteEntry(id: String, notebookId: String)
    case reorderEntries(notebookId: String, orderedIds: [String])
    case rename(title: String)
    case template(String)
    case cover(String)
    case relinkPages(oldKey: String, newKey: String, newTitle: String, entryId: String?)
    case quote(NotebookQuote)
}

/// One window that shows a notebook. Its Swift object (NotebookWindowBridge) is the session; tests
/// give the coordinator their own session and drive the same calls.
@MainActor
protocol NotebookWindowSession: AnyObject {
    /// The notebook this window owns, nil while a window made by "+" still asks which one.
    var notebookId: String? { get }
    /// The UIWindowScene session's identifier, so a disconnect can release this session's notebook.
    var sceneSessionID: String? { get }
    /// Applies a write the main bridge would otherwise have made, and returns whether it did.
    func performNotebookWrite(_ write: NotebookWrite) -> Bool
    /// The notebook was deleted or purged elsewhere: close without saving what is unsaved.
    func notebookDeleted(_ id: String)
    /// The notebook changed in the store (restored, renamed from the library): reload the title.
    func notebookRestored(_ id: String)
    /// Saves everything this window holds and waits for the store to have it. False when the store
    /// refused the write, in which case the notebook must not change hands.
    func flushAndWait() async -> Bool
    /// Reloads the window's notebook from the store after a sync, backup or restore.
    func reloadFromStore() async
    /// Brings this window to the front.
    func bringToFront()
    /// Gives the notebook up; it can then be opened in the main window.
    func releaseOwnership()
    /// Closes this window's scene, after the notebook went back to the main window or was deleted.
    func closeWindow()
    /// Says, in this window, that the notebook page could not be saved.
    func reportSaveFailure()
    /// Tells the main bridge the page this window is on, at the moment the notebook goes back to
    /// it: a position is a preference and this window writes none.
    func reportPosition()
}

/// The one owner per notebook, held in memory and never in the database: a lock left in the store
/// would stay behind after a crash. One instance per process, shared by the main bridge and every
/// notebook window, so two windows can never hold the same notebook at once.
@MainActor
final class NotebookWindowCoordinator {
    static let shared = NotebookWindowCoordinator()

    /// The main bridge, weak: a notebook window keeps saving even when the main window is gone.
    private weak var main: FumihaIosBridge?

    /// Every live notebook window, owned or still asking which notebook to show.
    private var sessions: [ObjectIdentifier: NotebookWindowSession] = [:]
    private var owners: [String: NotebookWindowSession] = [:]
    /// A notebook the main window asked a new scene for, before that scene exists. It counts as
    /// taken meanwhile, so the main window cannot open it again in the gap.
    private var reservations: [String: Date] = [:]
    /// Notebooks waiting for the next new scene, oldest first. A scene created by the system's "+"
    /// or by "Open in a New Window" takes one; a scene with no waiter asks which notebook to open.
    private var waiting: [String] = []
    /// Writes the main window made into a notebook while its window was still being made. They go
    /// to the window when it claims the notebook, or back to the main window if it never comes.
    private var pendingWrites: [String: [NotebookWrite]] = [:]

    private init() {}

    func registerMain(_ bridge: FumihaIosBridge) {
        main = bridge
    }

    /// A window announces itself when its scene appears, owned or not, so the app's going to the
    /// background can reach it even after its notebook was released.
    func track(_ session: NotebookWindowSession) {
        sessions[ObjectIdentifier(session)] = session
    }

    func untrack(_ session: NotebookWindowSession) {
        sessions.removeValue(forKey: ObjectIdentifier(session))
    }

    func mainBridge() -> FumihaIosBridge? { main }

    func owner(_ notebookId: String) -> NotebookWindowSession? {
        owners[notebookId]
    }

    /// Whether a notebook is held by a window, or a window is being made for it right now.
    func isTaken(_ notebookId: String) -> Bool {
        owners[notebookId] != nil || reservations[notebookId] != nil
    }

    func isOwnedByWindow(_ notebookId: String) -> Bool {
        owners[notebookId] != nil
    }

    /// Reserves a notebook for a window about to be made. False when another window holds it or
    /// another scene is already being made for it; the caller brings that window forward instead.
    func reserve(_ notebookId: String) -> Bool {
        guard !isTaken(notebookId) else {
            owners[notebookId]?.bringToFront()
            return false
        }
        reservations[notebookId] = Date()
        if !waiting.contains(notebookId) { waiting.append(notebookId) }
        main?.notebookOwnershipChanged()
        return true
    }

    func releaseReservation(_ notebookId: String) {
        reservations.removeValue(forKey: notebookId)
        waiting.removeAll { $0 == notebookId }
        let writes = pendingWrites.removeValue(forKey: notebookId) ?? []
        main?.notebookOwnershipChanged()
        // The window never came: the main window does what it was holding for it.
        if !writes.isEmpty { main?.applyNotebookWrites(notebookId, writes) }
    }

    /// What a newly appearing notebook window should show: a notebook reserved for it, or none.
    func takeWaitingNotebook() -> String? {
        while let id = waiting.first {
            waiting.removeFirst()
            if owners[id] == nil { return id }
        }
        return nil
    }

    /// Makes `session` the notebook's only owner. False when another window already owns it.
    func claim(_ notebookId: String, by session: NotebookWindowSession) -> Bool {
        if let existing = owners[notebookId], existing !== session {
            existing.bringToFront()
            return false
        }
        owners[notebookId] = session
        reservations.removeValue(forKey: notebookId)
        waiting.removeAll { $0 == notebookId }
        main?.notebookOwnershipChanged()
        return true
    }

    /// Every way a window gets a notebook comes through here: the main window saves what it holds
    /// and lets go first, then the window claims, then it loads from the store.
    func claimForWindow(_ notebookId: String, by session: NotebookWindowSession) async -> Bool {
        if let existing = owners[notebookId], existing !== session {
            existing.bringToFront()
            return false
        }
        if let main, !(await main.releaseNotebookForWindow(notebookId)) {
            // The last save failed: the notebook cannot change hands. The window stays asking.
            session.reportSaveFailure()
            releaseReservation(notebookId)
            return false
        }
        return claim(notebookId, by: session)
    }

    /// The writes held while the window was being made. The window takes them once it has loaded.
    func takePendingWrites(_ notebookId: String) -> [NotebookWrite] {
        pendingWrites.removeValue(forKey: notebookId) ?? []
    }

    func release(_ notebookId: String, by session: NotebookWindowSession) {
        guard owners[notebookId] === session else { return }
        owners.removeValue(forKey: notebookId)
        main?.notebookOwnershipChanged()
    }

    /// Hands a write into a notebook to the window that owns it, if any. Returns true when it was
    /// applied there; false means no window owns the notebook and the caller writes it itself.
    /// A write made while that notebook's window is still being made waits for the claim.
    func perform(_ notebookId: String, _ write: NotebookWrite) -> Bool {
        if let session = owners[notebookId] { return session.performNotebookWrite(write) }
        guard reservations[notebookId] != nil else { return false }
        pendingWrites[notebookId, default: []].append(write)
        return true
    }

    /// A notebook was deleted: its window closes without flushing (unsaved ink is not resurrected),
    /// and the main bridge may show the list without it.
    func notebookDeleted(_ notebookId: String) {
        if let session = owners[notebookId] {
            owners.removeValue(forKey: notebookId)
            session.notebookDeleted(notebookId)
        }
        reservations.removeValue(forKey: notebookId)
        waiting.removeAll { $0 == notebookId }
        pendingWrites.removeValue(forKey: notebookId)
        main?.notebookOwnershipChanged()
    }

    /// A notebook came back from the bin: a window that owns it refreshes its title and entries.
    func notebookRestored(_ notebookId: String) {
        owners[notebookId]?.notebookRestored(notebookId)
    }

    /// "Bring It Back Here": the owning window saves, gives the notebook up and closes; only then
    /// does the main window open it from the store. The order is what keeps the strokes.
    func bringToMain(_ notebookId: String) async {
        guard let session = owners[notebookId] else {
            main?.adoptNotebookFromWindow(notebookId)
            return
        }
        // Twice: a stroke drawn while the first save ran goes out with the second.
        guard await session.flushAndWait(), await session.flushAndWait() else {
            // A failed save must not be followed by a store read from another window.
            session.reportSaveFailure()
            return
        }
        session.reportPosition()
        session.releaseOwnership()
        main?.adoptNotebookFromWindow(notebookId)
        session.closeWindow()
    }

    func liveSessions() -> [NotebookWindowSession] {
        Array(sessions.values)
    }

    /// Saves every window's notebook before the store is read for a sync, a backup or an export.
    func flushAll() async {
        for session in uniqueSessions() {
            _ = await session.flushAndWait()
        }
    }

    /// Reloads every window's notebook after a sync, a restore or an import changed the store.
    func reloadAll() async {
        for session in uniqueSessions() {
            await session.reloadFromStore()
        }
    }

    /// Whether the window of this scene shows a notebook, and not the list to choose one from.
    func holdsNotebook(sceneSessionID: String) -> Bool {
        uniqueSessions().contains { $0.sceneSessionID == sceneSessionID && $0.notebookId != nil }
    }

    /// A window's scene went away: save, give the notebook up and stop counting it.
    func sceneDisconnected(_ sessionID: String) async {
        for session in uniqueSessions() where session.sceneSessionID == sessionID {
            _ = await session.flushAndWait()
            // The scene is gone: the window forgets its notebook too, so a late async write cannot
            // land after the notebook's next owner has it.
            session.releaseOwnership()
            untrack(session)
        }
    }

    /// Every window whose scene is still connected saves when the app goes to the background. The
    /// notebook stays with its window: a gap in ownership has no use, and the main window's
    /// background sync must not be able to open the notebook during it.
    func appDidEnterBackground() async {
        for session in uniqueSessions() {
            _ = await session.flushAndWait()
        }
    }

    #if DEBUG
    func drawInShotWindows() {
        for session in liveSessions() {
            (session as? NotebookWindowBridge)?.drawShotStroke()
        }
    }
    #endif

    func resetForTesting() {
        sessions.removeAll()
        owners.removeAll()
        reservations.removeAll()
        waiting.removeAll()
        pendingWrites.removeAll()
        main = nil
    }

    private func uniqueSessions() -> [NotebookWindowSession] {
        Array(sessions.values)
    }
}
