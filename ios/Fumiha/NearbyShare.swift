import CryptoKit
import Foundation
import FumihaKit
import MultipeerConnectivity
import Network
import NetworkExtension

/// A book sent straight from one device to another on the same Wi-Fi; it never goes through a server.
/// The same exchange as Android's NearbyShare.kt: the sender listens, announces itself by Bonjour as
/// `_fumiha._tcp` and shows a code of a fumiha://receive link with its address, port, service name
/// and a key made for this one sending; the book comes in frames sealed with AES-256-GCM under it.
/// The receiver opens with `greeting`; the sender answers with `saltSize` random bytes, and every frame
/// after is sealed under a key of this connection alone (`sessionKey`), so no two connections ever
/// seal under the same key and nonce.
/// Frames: a 4-byte length, then ciphertext and tag; the nonce is 4 zero bytes and the frame's number.
/// The first frame is the header (JSON), the rest the file, and an empty one ends it.
enum NearbyShare {
    static let serviceType = "_fumiha._tcp"
    /// The second form: the first sealed every connection under the code's key itself.
    static let greeting = Data("FUMIHA2\n".utf8)
    static let saltSize = 16

    /// The key of one connection: HKDF-SHA256 of the code's key with the sender's salt.
    static func sessionKey(_ key: SymmetricKey, salt: Data) -> SymmetricKey {
        HKDF<SHA256>.deriveKey(inputKeyMaterial: key, salt: salt, info: Data("fumiha nearby".utf8), outputByteCount: 32)
    }
    static let chunk = 64 * 1024

    struct Link {
        let host: String
        let port: UInt16
        let key: SymmetricKey
        let service: String
        /// The sender's own hotspot, when it was on no Wi-Fi (an Android phone).
        let wifi: String
        let passphrase: String
        /// Whether the sender also offers the book over Multipeer (an iPhone or iPad).
        let multipeer: Bool
        /// The sender's own name for itself; empty from a build that was not told it.
        let device: String

        init?(url: URL) {
            guard url.scheme?.lowercased() == "fumiha", url.host?.lowercased() == "receive",
                  let items = URLComponents(url: url, resolvingAgainstBaseURL: false)?.queryItems else { return nil }
            func value(_ name: String) -> String? { items.first { $0.name == name }?.value }
            guard let host = value("h"), let port = value("p").flatMap(UInt16.init),
                  let raw = value("k"), let keyData = Data(base64URL: raw), keyData.count == 32 else { return nil }
            self.host = host
            self.port = port
            self.key = SymmetricKey(data: keyData)
            self.service = value("s") ?? ""
            self.wifi = value("w") ?? ""
            self.passphrase = value("x") ?? ""
            self.multipeer = value("m") == "1"
            // The name is the other side's word: one line of it, and no longer than a name is.
            self.device = String((value("d") ?? "").split(whereSeparator: \.isNewline).first ?? "")
                .trimmingCharacters(in: .whitespaces).prefix(40).description
        }
    }

    /// The link a sender shows as a code. [device] is its own name for itself, which the taker is
    /// shown with the question; a build that does not know the field passes it over.
    static func link(host: String, port: UInt16, key: SymmetricKey, service: String, device: String = "") -> String {
        let raw = key.withUnsafeBytes { Data($0) }.base64URLEncoded()
        let name = service.addingPercentEncoding(withAllowedCharacters: .urlQueryAllowed) ?? service
        // A name may hold the signs that part a link's fields, so all but letters and digits are written out.
        var plain = CharacterSet.alphanumerics
        plain.insert(charactersIn: "-._~")
        let named = device.trimmingCharacters(in: .whitespacesAndNewlines).addingPercentEncoding(withAllowedCharacters: plain) ?? ""
        return "fumiha://receive?h=\(host)&p=\(port)&k=\(raw)&s=\(name)" + (named.isEmpty ? "" : "&d=\(named)") + "&m=1"
    }

    static let multipeerType = "fumiha-mc"

    /// What a receiver shows the sender over Multipeer to prove it saw the code.
    static func multipeerToken(_ key: SymmetricKey) -> Data {
        Data(HMAC<SHA256>.authenticationCode(for: Data("multipeer".utf8), using: key)).prefix(16)
    }

    /// Writes the book as it goes over Multipeer: the salt, then the same sealed frames as over
    /// Wi-Fi, the header first and an empty one last. Only a device that saw the code can make or
    /// read it, so neither the Multipeer session nor the token that opens it has to be trusted.
    static func sealFile(_ source: URL, header: Data, key: SymmetricKey, to target: URL) throws {
        var salt = Data(count: saltSize)
        guard salt.withUnsafeMutableBytes({ SecRandomCopyBytes(kSecRandomDefault, saltSize, $0.baseAddress!) }) == errSecSuccess else {
            throw CocoaError(.fileWriteUnknown)
        }
        let sealer = Sealer(key: sessionKey(key, salt: salt))
        FileManager.default.createFile(atPath: target.path, contents: nil)
        let input = try FileHandle(forReadingFrom: source)
        defer { try? input.close() }
        let output = try FileHandle(forWritingTo: target)
        defer { try? output.close() }
        try output.write(contentsOf: salt)
        try output.write(contentsOf: try sealer.seal(header))
        while true {
            let piece = try input.read(upToCount: chunk) ?? Data()
            try output.write(contentsOf: try sealer.seal(piece))
            if piece.isEmpty { break }
        }
    }

    /// Reads what `sealFile` wrote into a folder of its own; throws when it was made without the
    /// code's key, was changed on the way, or is not as long as its header says.
    static func openSealedFile(_ sealed: URL, key: SymmetricKey) throws -> (header: Data, file: URL) {
        let input = try FileHandle(forReadingFrom: sealed)
        defer { try? input.close() }
        func read(_ count: Int) throws -> Data {
            guard let data = try input.read(upToCount: count), data.count == count else { throw CocoaError(.fileReadCorruptFile) }
            return data
        }
        let sealer = Sealer(key: sessionKey(key, salt: try read(saltSize)))
        func frame() throws -> Data {
            let length = try read(4).withUnsafeBytes { $0.loadUnaligned(as: UInt32.self).bigEndian }
            guard length >= 16, length <= UInt32(chunk + 16) else { throw CocoaError(.fileReadCorruptFile) }
            return try sealer.open(try read(Int(length)))
        }
        let headerData = try frame()
        let header = (try? JSONSerialization.jsonObject(with: headerData) as? [String: Any]) ?? [:]
        let size = (header["size"] as? NSNumber)?.int64Value ?? -1
        guard size <= NearbyAddressKt.NEARBY_BOOK_LIMIT_BYTES else { throw CocoaError(.fileReadTooLarge) }
        let limit = size >= 0 ? size : NearbyAddressKt.NEARBY_BOOK_LIMIT_BYTES
        let rawName = (header["name"] as? String) ?? "Book"
        let name = String(rawName.map { $0 == "/" || $0 == "\\" || $0.isNewline ? " " : $0 }.prefix(140))
        let folder = FileManager.default.temporaryDirectory.appendingPathComponent("nearby-\(UUID().uuidString)", isDirectory: true)
        try FileManager.default.createDirectory(at: folder, withIntermediateDirectories: true)
        let file = folder.appendingPathComponent(name.isEmpty ? "Book" : name)
        do {
            FileManager.default.createFile(atPath: file.path, contents: nil)
            let output = try FileHandle(forWritingTo: file)
            defer { try? output.close() }
            var total: Int64 = 0
            while true {
                let piece = try frame()
                if piece.isEmpty { break }
                total += Int64(piece.count)
                guard total <= limit else { throw CocoaError(.fileReadTooLarge) }
                try output.write(contentsOf: piece)
            }
            if size >= 0, size != total { throw CocoaError(.fileReadCorruptFile) }
        } catch {
            try? FileManager.default.removeItem(at: folder)
            throw error
        }
        return (headerData, file)
    }

    /// The device's IPv4 address on Wi-Fi, or nil when it is on none.
    static func wifiAddress() -> String? {
        var pointer: UnsafeMutablePointer<ifaddrs>?
        guard getifaddrs(&pointer) == 0, let first = pointer else { return nil }
        defer { freeifaddrs(pointer) }
        for entry in sequence(first: first, next: { $0.pointee.ifa_next }) {
            let interface = entry.pointee
            guard let address = interface.ifa_addr, address.pointee.sa_family == UInt8(AF_INET),
                  String(cString: interface.ifa_name) == "en0" else { continue }
            var host = [CChar](repeating: 0, count: Int(NI_MAXHOST))
            if getnameinfo(address, socklen_t(address.pointee.sa_len), &host, socklen_t(host.count), nil, 0, NI_NUMERICHOST) == 0 {
                return String(cString: host)
            }
        }
        return nil
    }

    final class Sealer {
        private let key: SymmetricKey
        private var counter: UInt64 = 0

        init(key: SymmetricKey) { self.key = key }

        private func nextNonce() throws -> AES.GCM.Nonce {
            var bytes = Data(count: 4)
            withUnsafeBytes(of: counter.bigEndian) { bytes.append(contentsOf: $0) }
            counter += 1
            return try AES.GCM.Nonce(data: bytes)
        }

        func seal(_ plain: Data) throws -> Data {
            let box = try AES.GCM.seal(plain, using: key, nonce: nextNonce())
            let body = box.ciphertext + box.tag
            var length = UInt32(body.count).bigEndian
            return Data(bytes: &length, count: 4) + body
        }

        func open(_ body: Data) throws -> Data {
            guard body.count >= 16 else { throw CocoaError(.fileReadCorruptFile) }
            let box = try AES.GCM.SealedBox(nonce: nextNonce(), ciphertext: body.prefix(body.count - 16), tag: body.suffix(16))
            return try AES.GCM.open(box, using: key)
        }
    }

    /// Offers one book to every device that reads the code, until `stop()`.
    final class Sender: @unchecked Sendable {
        private let key = SymmetricKey(size: .bits256)
        private let service = "Fumiha-" + (0..<3).map { _ in String(format: "%02x", UInt8.random(in: 0...255)) }.joined()
        private let queue = DispatchQueue(label: "nearby-send")
        private var listener: NWListener?
        private let fileURL: URL
        private let header: Data
        private let onSent: @Sendable () -> Void
        /// This device's name, shown to whoever reads the code.
        private let device: String

        init(fileURL: URL, header: [String: Any], device: String = "", onSent: @escaping @Sendable () -> Void) {
            self.device = device
            self.fileURL = fileURL
            self.header = (try? JSONSerialization.data(withJSONObject: header)) ?? Data("{}".utf8)
            self.onSent = onSent
        }

        private var multipeer: MultipeerSender?

        /// Starts listening; `ready` gets the link to show, or nil when it cannot offer the book.
        /// On no Wi-Fi the book is still offered over Multipeer, which another iPhone or iPad can take.
        func start(ready: @escaping @Sendable (String?) -> Void) {
            let multipeer = MultipeerSender(service: service, key: key, fileURL: fileURL, header: header, onSent: onSent)
            self.multipeer = multipeer
            let host = NearbyShare.wifiAddress() ?? "none"
            guard let listener = try? NWListener(using: .tcp, on: .any) else {
                ready(nil)
                return
            }
            self.listener = listener
            listener.service = NWListener.Service(name: service, type: NearbyShare.serviceType)
            let answered = ResumeOnce()
            listener.stateUpdateHandler = { [service, key, device] state in
                switch state {
                case .ready:
                    guard answered.take() else { return }
                    ready(listener.port.map { NearbyShare.link(host: host, port: $0.rawValue, key: key, service: service, device: device) })
                case .failed:
                    guard answered.take() else { return }
                    ready(nil)
                default:
                    break
                }
            }
            listener.newConnectionHandler = { [weak self] connection in
                guard let self else { return connection.cancel() }
                // A handful of devices read one code; more connections than that at once are not readers.
                guard self.clients.enter() else { return connection.cancel() }
                self.serve(connection)
            }
            listener.start(queue: queue)
        }

        func stop() {
            listener?.cancel()
            listener = nil
            multipeer?.stop()
            multipeer = nil
        }

        private let clients = ClientCount(limit: 4)

        private func serve(_ connection: NWConnection) {
            let left = ResumeOnce()
            connection.stateUpdateHandler = { [clients] state in
                switch state {
                case .cancelled, .failed:
                    if left.take() { clients.leave() }
                default:
                    break
                }
            }
            connection.start(queue: queue)
            // One that connects and says nothing is not kept open for ever.
            let greeted = ResumeOnce()
            queue.asyncAfter(deadline: .now() + 10) { if greeted.take() { connection.cancel() } }
            connection.receive(minimumIncompleteLength: NearbyShare.greeting.count, maximumLength: NearbyShare.greeting.count) {
                [self] data, _, _, error in
                guard greeted.take() else { return }
                guard error == nil, data == NearbyShare.greeting, let file = try? FileHandle(forReadingFrom: fileURL) else {
                    connection.cancel()
                    return
                }
                var salt = Data(count: NearbyShare.saltSize)
                guard salt.withUnsafeMutableBytes({ SecRandomCopyBytes(kSecRandomDefault, NearbyShare.saltSize, $0.baseAddress!) }) == errSecSuccess else {
                    connection.cancel()
                    return
                }
                let sealer = Sealer(key: NearbyShare.sessionKey(key, salt: salt))
                func finish(_ ok: Bool) {
                    try? file.close()
                    if ok { onSent() }
                    connection.cancel()
                }
                func send(_ frame: Data, then next: @escaping () -> Void) {
                    connection.send(content: frame, completion: .contentProcessed { error in
                        if error == nil { next() } else { finish(false) }
                    })
                }
                func pump() {
                    let piece: Data = (try? file.read(upToCount: NearbyShare.chunk)).flatMap { $0 } ?? Data()
                    guard let frame = try? sealer.seal(piece) else { return finish(false) }
                    if piece.isEmpty {
                        send(frame) { finish(true) }
                    } else {
                        send(frame) { pump() }
                    }
                }
                guard let first = try? sealer.seal(header) else { return finish(false) }
                send(salt) { send(first) { pump() } }
            }
        }
    }

    /// Takes a book from the device whose code was read; returns the header and the received file.
    static func receive(_ link: Link) async throws -> (header: [String: Any], file: URL) {
        let connection = try await connect(link)
        defer { connection.cancel() }
        try await connection.sendAsync(NearbyShare.greeting)
        let salt = try await connection.receiveExactly(NearbyShare.saltSize)
        let sealer = Sealer(key: NearbyShare.sessionKey(link.key, salt: salt))
        func frame() async throws -> Data {
            let length = try await connection.receiveExactly(4).withUnsafeBytes { $0.load(as: UInt32.self).bigEndian }
            guard length >= 16, length <= UInt32(NearbyShare.chunk + 16) else { throw CocoaError(.fileReadCorruptFile) }
            return try sealer.open(try await connection.receiveExactly(Int(length)))
        }
        let header = try JSONSerialization.jsonObject(with: try await frame()) as? [String: Any] ?? [:]
        let rawName = (header["name"] as? String) ?? "Book"
        let name = String(rawName.map { $0 == "/" || $0 == "\\" || $0.isNewline ? " " : $0 }).prefix(140)
        let folder = FileManager.default.temporaryDirectory.appendingPathComponent("nearby-\(UUID().uuidString)", isDirectory: true)
        try FileManager.default.createDirectory(at: folder, withIntermediateDirectories: true)
        let file = folder.appendingPathComponent(String(name).isEmpty ? "Book" : String(name))
        // A book that does not come whole leaves nothing behind.
        var whole = false
        defer { if !whole { try? FileManager.default.removeItem(at: folder) } }
        FileManager.default.createFile(atPath: file.path, contents: nil)
        let handle = try FileHandle(forWritingTo: file)
        defer { try? handle.close() }
        // It stops at the size the sender gave, and at the limit whatever it gave, so nothing can
        // fill the storage.
        let size = (header["size"] as? NSNumber)?.int64Value ?? -1
        guard size <= NearbyAddressKt.NEARBY_BOOK_LIMIT_BYTES else { throw CocoaError(.fileReadTooLarge) }
        let limit = size >= 0 ? size : NearbyAddressKt.NEARBY_BOOK_LIMIT_BYTES
        var total: Int64 = 0
        while true {
            let piece = try await frame()
            if piece.isEmpty { break }
            total += Int64(piece.count)
            guard total <= limit else { throw CocoaError(.fileReadTooLarge) }
            try handle.write(contentsOf: piece)
        }
        if size >= 0, size != total {
            throw CocoaError(.fileReadCorruptFile)
        }
        whole = true
        return (header, file)
    }

    /// Takes the book by whichever way the sender offers: its address, its Bonjour name, its own
    /// hotspot, or Multipeer between an iPhone and an iPad.
    static func receiveAny(_ link: Link) async throws -> (header: [String: Any], file: URL) {
        if link.host != "none", let received = try? await receive(link) { return received }
        if link.multipeer, let received = try? await MultipeerReceiver(link: link).receive() { return received }
        if !link.wifi.isEmpty {
            // Joining another's network needs the Hotspot Configuration capability.
            let configuration = NEHotspotConfiguration(ssid: link.wifi, passphrase: link.passphrase, isWEP: false)
            configuration.joinOnce = true
            try await NEHotspotConfigurationManager.shared.apply(configuration)
            defer { NEHotspotConfigurationManager.shared.removeConfiguration(forSSID: link.wifi) }
            return try await receive(link)
        }
        throw CocoaError(.fileNoSuchFile)
    }

    static func receiveAnyFile(_ link: Link) async throws -> URL {
        try await receiveAny(link).file
    }

    private static func connect(_ link: Link) async throws -> NWConnection {
        if let port = NWEndpoint.Port(rawValue: link.port),
           let direct = try? await NWConnection(host: NWEndpoint.Host(link.host), port: port, using: .tcp).ready(timeout: 5) {
            return direct
        }
        guard !link.service.isEmpty else { throw CocoaError(.fileNoSuchFile) }
        // The sender's address changed since the code was shown: find it by its Bonjour name.
        let endpoint = NWEndpoint.service(name: link.service, type: serviceType, domain: "local.", interface: nil)
        return try await NWConnection(to: endpoint, using: .tcp).ready(timeout: 8)
    }
}

/// Offers the book over Multipeer to an iPhone or iPad that read the code. A peer showing the code's
/// token is let in, but the token is no secret once shown: what keeps the book private, and what the
/// receiver knows the sender by, is that the book goes sealed under the code's key (`sealFile`).
private final class MultipeerSender: NSObject, MCNearbyServiceAdvertiserDelegate, MCSessionDelegate, @unchecked Sendable {
    private let peer: MCPeerID
    private let session: MCSession
    private let advertiser: MCNearbyServiceAdvertiser
    private let token: Data
    private let key: SymmetricKey
    private let fileURL: URL
    private let header: Data
    private let onSent: @Sendable () -> Void

    init(service: String, key: SymmetricKey, fileURL: URL, header: Data, onSent: @escaping @Sendable () -> Void) {
        peer = MCPeerID(displayName: service)
        session = MCSession(peer: peer, securityIdentity: nil, encryptionPreference: .required)
        advertiser = MCNearbyServiceAdvertiser(peer: peer, discoveryInfo: nil, serviceType: NearbyShare.multipeerType)
        self.token = NearbyShare.multipeerToken(key)
        self.key = key
        self.fileURL = fileURL
        self.header = header
        self.onSent = onSent
        super.init()
        session.delegate = self
        advertiser.delegate = self
        advertiser.startAdvertisingPeer()
    }

    func stop() {
        advertiser.stopAdvertisingPeer()
        session.disconnect()
    }

    func advertiser(_ advertiser: MCNearbyServiceAdvertiser, didReceiveInvitationFromPeer peerID: MCPeerID,
                    withContext context: Data?, invitationHandler: @escaping (Bool, MCSession?) -> Void) {
        invitationHandler(context == token, context == token ? session : nil)
    }

    func session(_ session: MCSession, peer peerID: MCPeerID, didChange state: MCSessionState) {
        guard state == .connected else { return }
        // Sealed afresh for each peer, off the session's own queue: a large book takes a moment.
        DispatchQueue.global(qos: .userInitiated).async { [self] in
            let sealed = FileManager.default.temporaryDirectory.appendingPathComponent("sealed-\(UUID().uuidString)")
            do {
                try NearbyShare.sealFile(fileURL, header: header, key: key, to: sealed)
            } catch {
                try? FileManager.default.removeItem(at: sealed)
                return
            }
            session.sendResource(at: sealed, withName: "book", toPeer: peerID) { [onSent] error in
                try? FileManager.default.removeItem(at: sealed)
                if error == nil { onSent() }
            }
        }
    }

    func session(_ session: MCSession, didReceive data: Data, fromPeer peerID: MCPeerID) {}
    func session(_ session: MCSession, didReceive stream: InputStream, withName streamName: String, fromPeer peerID: MCPeerID) {}
    func session(_ session: MCSession, didStartReceivingResourceWithName resourceName: String, fromPeer peerID: MCPeerID, with progress: Progress) {}
    func session(_ session: MCSession, didFinishReceivingResourceWithName resourceName: String, fromPeer peerID: MCPeerID, at localURL: URL?, withError error: Error?) {}
}

/// Takes the book over Multipeer from the iPhone or iPad whose code was read.
private final class MultipeerReceiver: NSObject, MCNearbyServiceBrowserDelegate, MCSessionDelegate, @unchecked Sendable {
    private let link: NearbyShare.Link
    private let peer = MCPeerID(displayName: "Fumiha-" + String(UInt32.random(in: 0...UInt32.max), radix: 16))
    private lazy var session = MCSession(peer: peer, securityIdentity: nil, encryptionPreference: .required)
    private lazy var browser = MCNearbyServiceBrowser(peer: peer, serviceType: NearbyShare.multipeerType)
    private var continuation: CheckedContinuation<(header: Data, file: URL), Error>?
    private let once = ResumeOnce()

    init(link: NearbyShare.Link) { self.link = link }

    func receive() async throws -> (header: [String: Any], file: URL) {
        defer {
            browser.stopBrowsingForPeers()
            session.disconnect()
        }
        let received: (header: Data, file: URL) = try await withCheckedThrowingContinuation { continuation in
            self.continuation = continuation
            session.delegate = self
            browser.delegate = self
            browser.startBrowsingForPeers()
            DispatchQueue.global().asyncAfter(deadline: .now() + 60) { [self] in
                finish(.failure(CocoaError(.fileReadUnknown)))
            }
        }
        let header = (try? JSONSerialization.jsonObject(with: received.header) as? [String: Any]) ?? [:]
        return (header, received.file)
    }

    private func finish(_ result: Result<(header: Data, file: URL), Error>) {
        guard once.take() else { return }
        continuation?.resume(with: result)
    }

    func browser(_ browser: MCNearbyServiceBrowser, foundPeer peerID: MCPeerID, withDiscoveryInfo info: [String: String]?) {
        guard peerID.displayName == link.service else { return }
        browser.invitePeer(peerID, to: session, withContext: NearbyShare.multipeerToken(link.key), timeout: 30)
    }

    func browser(_ browser: MCNearbyServiceBrowser, lostPeer peerID: MCPeerID) {}

    func session(_ session: MCSession, didFinishReceivingResourceWithName resourceName: String, fromPeer peerID: MCPeerID,
                 at localURL: URL?, withError error: Error?) {
        guard error == nil, let localURL else {
            return finish(.failure(error ?? CocoaError(.fileReadCorruptFile)))
        }
        // Whoever answered to the sender's name, only the device that showed the code could have
        // sealed this: a file that does not open under the code's key is not the book.
        do {
            finish(.success(try NearbyShare.openSealedFile(localURL, key: link.key)))
        } catch {
            finish(.failure(error))
        }
    }

    func session(_ session: MCSession, peer peerID: MCPeerID, didChange state: MCSessionState) {}
    func session(_ session: MCSession, didReceive data: Data, fromPeer peerID: MCPeerID) {}
    func session(_ session: MCSession, didReceive stream: InputStream, withName streamName: String, fromPeer peerID: MCPeerID) {}
    func session(_ session: MCSession, didStartReceivingResourceWithName resourceName: String, fromPeer peerID: MCPeerID, with progress: Progress) {}
}

/// How many devices are being served at once, and no more than a limit.
private final class ClientCount: @unchecked Sendable {
    private let limit: Int
    private var count = 0
    private let lock = NSLock()
    init(limit: Int) { self.limit = limit }
    func enter() -> Bool {
        lock.lock()
        defer { lock.unlock() }
        if count >= limit { return false }
        count += 1
        return true
    }
    func leave() {
        lock.lock()
        count = max(0, count - 1)
        lock.unlock()
    }
}

private final class ResumeOnce: @unchecked Sendable {
    private var done = false
    private let lock = NSLock()
    func take() -> Bool {
        lock.lock()
        defer { lock.unlock() }
        if done { return false }
        done = true
        return true
    }
}

private extension NWConnection {
    func ready(timeout: TimeInterval) async throws -> NWConnection {
        let once = ResumeOnce()
        return try await withCheckedThrowingContinuation { continuation in
            stateUpdateHandler = { [self] state in
                switch state {
                case .ready:
                    if once.take() { continuation.resume(returning: self) }
                case .failed(let error), .waiting(let error):
                    if once.take() {
                        cancel()
                        continuation.resume(throwing: error)
                    }
                default:
                    break
                }
            }
            start(queue: .global(qos: .userInitiated))
            DispatchQueue.global().asyncAfter(deadline: .now() + timeout) { [self] in
                if once.take() {
                    cancel()
                    continuation.resume(throwing: CocoaError(.fileReadUnknown))
                }
            }
        }
    }

    func sendAsync(_ data: Data) async throws {
        try await withCheckedThrowingContinuation { (continuation: CheckedContinuation<Void, Error>) in
            send(content: data, completion: .contentProcessed { error in
                if let error { continuation.resume(throwing: error) } else { continuation.resume() }
            })
        }
    }

    func receiveExactly(_ count: Int) async throws -> Data {
        try await withCheckedThrowingContinuation { continuation in
            receive(minimumIncompleteLength: count, maximumLength: count) { data, _, complete, error in
                if let error {
                    continuation.resume(throwing: error)
                } else if let data, data.count == count {
                    continuation.resume(returning: data)
                } else {
                    continuation.resume(throwing: CocoaError(complete ? .fileReadCorruptFile : .fileReadUnknown))
                }
            }
        }
    }
}

extension Data {
    init?(base64URL: String) {
        var text = base64URL.replacingOccurrences(of: "-", with: "+").replacingOccurrences(of: "_", with: "/")
        while text.count % 4 != 0 { text += "=" }
        self.init(base64Encoded: text)
    }

    func base64URLEncoded() -> String {
        base64EncodedString().replacingOccurrences(of: "+", with: "-").replacingOccurrences(of: "/", with: "_")
            .replacingOccurrences(of: "=", with: "")
    }
}
