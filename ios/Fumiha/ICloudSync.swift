import Foundation
import FumihaKit

/// Sync through the user's own iCloud: one file in Fumiha's iCloud container, holding the same
/// SyncState as the Google Drive copy on Android, merged the same way (mergeSync in the data module).
/// Fumiha keeps no account and runs no server. Without the iCloud container the build offers none.
final class ICloudSync: @unchecked Sendable {
    static let containerIdentifier = "iCloud.io.github.zaryob.fumiha"
    private static let fileName = "fumiha-sync.json"
    private let defaults: UserDefaults
    private let fixedRemote: URL?
    private let fixedSupport: URL?

    /// In the app, the user's iCloud and the app's own settings. A test gives a file to stand for
    /// the iCloud copy, a folder for what this device keeps, and settings of its own.
    init(remote: URL? = nil, support: URL? = nil, defaults: UserDefaults = .standard) {
        fixedRemote = remote
        fixedSupport = support
        self.defaults = defaults
        available = remote != nil
    }

    private var supportDirectory: URL {
        let dir = fixedSupport ?? FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask)[0]
            .appendingPathComponent("Sync", isDirectory: true)
        try? FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
        return dir
    }
    private var baseURL: URL { supportDirectory.appendingPathComponent("icloud-base.json") }

    /// Whether this build and this device can reach iCloud: signed in, with the container granted.
    /// Known after `probe()`, which is slow and runs off the main thread.
    private(set) var available = false

    func probe() {
        available = fixedRemote != nil || (FileManager.default.ubiquityIdentityToken != nil && remoteURL() != nil)
    }
    var enabled: Bool {
        get { defaults.bool(forKey: "sync.icloud.on") && available }
        set { defaults.set(newValue, forKey: "sync.icloud.on") }
    }
    var lastSync: Date? {
        let seconds = defaults.double(forKey: "sync.icloud.last")
        return seconds > 0 ? Date(timeIntervalSince1970: seconds) : nil
    }

    /// The file in iCloud, outside Documents so it does not show in the Files app. Slow on first call.
    private func remoteURL() -> URL? {
        if let fixedRemote { return fixedRemote }
        guard let container = FileManager.default.url(forUbiquityContainerIdentifier: Self.containerIdentifier) else {
            return nil
        }
        let dir = container.appendingPathComponent("Sync", isDirectory: true)
        try? FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
        return dir.appendingPathComponent(Self.fileName)
    }

    /// A sync that has written iCloud and waits for this device to take `merged`; see `accept`.
    struct Pending {
        let merged: SyncState
        /// Whether it brought this device anything another cloud may not have yet.
        let brought: Bool
        fileprivate let json: String
    }

    /// Merges `local` with the iCloud copy and writes the result back. This device takes
    /// `merged` and then calls `accept`; until it does, the next sync does not count on it. A copy
    /// that is there but cannot be read (not downloaded yet, or written by a newer version) stops
    /// the sync with an error and nothing is written. Call off the main thread.
    func sync(local: SyncState, held: Set<String>? = nil) throws -> Pending {
        guard let url = remoteURL() else { throw CocoaError(.fileNoSuchFile) }
        try? FileManager.default.startDownloadingUbiquitousItem(at: url)
        // A copy iCloud knows of but has not brought down yet is not "no copy".
        let status = try? url.resourceValues(forKeys: [.isUbiquitousItemKey, .ubiquitousItemDownloadingStatusKey])
        if status?.isUbiquitousItem == true, status?.ubiquitousItemDownloadingStatus != .current {
            throw CocoaError(.fileReadUnknown)
        }
        let coordinator = NSFileCoordinator()
        var texts: [String] = []
        var readError: Error?
        var coordinationError: NSError?
        coordinator.coordinate(readingItemAt: url, options: [], error: &coordinationError) { readURL in
            guard FileManager.default.fileExists(atPath: readURL.path) else { return }
            do { texts.append(try String(contentsOf: readURL, encoding: .utf8)) } catch { readError = error }
        }
        if let coordinationError { throw coordinationError }
        if let readError { throw readError }
        // Two devices that wrote at once leave versions side by side; all of them are joined.
        let conflicts = texts.isEmpty ? [] : (NSFileVersion.unresolvedConflictVersionsOfItem(at: url) ?? [])
        for version in conflicts {
            texts.append(try String(contentsOf: version.url, encoding: .utf8))
        }
        // Earlier versions kept a copy of the state before each sync that nothing ever read.
        try? FileManager.default.removeItem(at: supportDirectory.appendingPathComponent("before-last-sync.json"))
        let base = try? String(contentsOf: baseURL, encoding: .utf8)
        let plan = try LibrarySyncKt.planSync(local: local, remotes: texts, base: base, held: held)
        let json = plan.merged.toJson()
        if plan.write {
            var writeError: Error?
            coordinator.coordinate(writingItemAt: url, options: .forReplacing, error: &coordinationError) { writeURL in
                do { try json.write(to: writeURL, atomically: true, encoding: .utf8) } catch { writeError = error }
            }
            if let coordinationError { throw coordinationError }
            if let writeError { throw writeError }
            if !conflicts.isEmpty {
                for version in conflicts { version.isResolved = true }
                try? NSFileVersion.removeOtherVersionsOfItem(at: url)
            }
        }
        return Pending(merged: plan.merged, brought: plan.brought, json: json)
    }

    /// Records that this device now holds what `pending` wrote, so the next sync knows what was
    /// removed since. Call only once the merged state is taken in full.
    func accept(_ pending: Pending) throws {
        guard enabled else { return }
        try pending.json.write(to: baseURL, atomically: true, encoding: .utf8)
        defaults.set(Date().timeIntervalSince1970, forKey: "sync.icloud.last")
    }

    /// Deletes the iCloud copy and stops syncing; what is on this device stays.
    func turnOffAndDelete() {
        enabled = false
        defaults.removeObject(forKey: "sync.icloud.last")
        try? FileManager.default.removeItem(at: baseURL)
        guard let url = remoteURL() else { return }
        var error: NSError?
        NSFileCoordinator().coordinate(writingItemAt: url, options: .forDeleting, error: &error) { deleteURL in
            try? FileManager.default.removeItem(at: deleteURL)
        }
    }
}
