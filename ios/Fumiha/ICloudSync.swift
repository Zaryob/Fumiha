import Foundation
import FumihaKit

/// Sync through the user's own iCloud: one file in Fumiha's iCloud container, holding the same
/// SyncState as the Google Drive copy on Android, merged the same way (mergeSync in the data module).
/// Fumiha keeps no account and runs no server. Without the iCloud container the build offers none.
final class ICloudSync: @unchecked Sendable {
    static let containerIdentifier = "iCloud.io.github.zaryob.fumiha"
    private static let fileName = "fumiha-sync.json"
    private let defaults = UserDefaults.standard

    private var supportDirectory: URL {
        let dir = FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask)[0]
            .appendingPathComponent("Sync", isDirectory: true)
        try? FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
        return dir
    }
    private var baseURL: URL { supportDirectory.appendingPathComponent("icloud-base.json") }
    private var beforeURL: URL { supportDirectory.appendingPathComponent("before-last-sync.json") }

    /// Whether this build and this device can reach iCloud: signed in, with the container granted.
    /// Known after `probe()`, which is slow and runs off the main thread.
    private(set) var available = false

    func probe() {
        available = FileManager.default.ubiquityIdentityToken != nil && remoteURL() != nil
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
        guard let container = FileManager.default.url(forUbiquityContainerIdentifier: Self.containerIdentifier) else {
            return nil
        }
        let dir = container.appendingPathComponent("Sync", isDirectory: true)
        try? FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
        return dir.appendingPathComponent(Self.fileName)
    }

    /// Merges `local` with the iCloud copy, writes the result back and returns it. Call off the main thread.
    func sync(local: SyncState) throws -> SyncState {
        guard let url = remoteURL() else { throw CocoaError(.fileNoSuchFile) }
        try? FileManager.default.startDownloadingUbiquitousItem(at: url)
        let coordinator = NSFileCoordinator()
        var remoteText: String?
        var coordinationError: NSError?
        coordinator.coordinate(readingItemAt: url, options: [], error: &coordinationError) { readURL in
            remoteText = try? String(contentsOf: readURL, encoding: .utf8)
        }
        if let coordinationError { throw coordinationError }
        let remote = remoteText.flatMap { SyncState.companion.fromJson(raw: $0) }
        let base = (try? String(contentsOf: baseURL, encoding: .utf8)).flatMap { SyncState.companion.fromJson(raw: $0) }
        let merged = remote.map { LibrarySyncKt.mergeSync(local: local, remote: $0, base: base) } ?? local
        let json = merged.toJson()
        if remote == nil || merged != remote {
            var writeError: Error?
            coordinator.coordinate(writingItemAt: url, options: .forReplacing, error: &coordinationError) { writeURL in
                do { try json.write(to: writeURL, atomically: true, encoding: .utf8) } catch { writeError = error }
            }
            if let coordinationError { throw coordinationError }
            if let writeError { throw writeError }
        }
        try local.toJson().write(to: beforeURL, atomically: true, encoding: .utf8)
        try json.write(to: baseURL, atomically: true, encoding: .utf8)
        defaults.set(Date().timeIntervalSince1970, forKey: "sync.icloud.last")
        return merged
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
