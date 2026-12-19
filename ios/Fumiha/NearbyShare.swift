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
        }
    }

    static func link(host: String, port: UInt16, key: SymmetricKey, service: String) -> String {
        let raw = key.withUnsafeBytes { Data($0) }.base64URLEncoded()
        let name = service.addingPercentEncoding(withAllowedCharacters: .urlQueryAllowed) ?? service
        return "fumiha://receive?h=\(host)&p=\(port)&k=\(raw)&s=\(name)&m=1"
    }

    static let multipeerType = "fumiha-mc"

    /// What a receiver shows the sender over Multipeer to prove it saw the code.
    static func multipeerToken(_ key: SymmetricKey) -> Data {
        Data(HMAC<SHA256>.authenticationCode(for: Data("multipeer".utf8), using: key)).prefix(16)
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

        init(fileURL: URL, header: [String: Any], onSent: @escaping @Sendable () -> Void) {
            self.fileURL = fileURL
            self.header = (try? JSONSerialization.data(withJSONObject: header)) ?? Data("{}".utf8)
            self.onSent = onSent
        }

        private var multipeer: MultipeerSender?

        /// Starts listening; `ready` gets the link to show, or nil when it cannot offer the book.
        /// On no Wi-Fi the book is still offered over Multipeer, which another iPhone or iPad can take.
        func start(ready: @escaping @Sendable (String?) -> Void) {
            let multipeer = MultipeerSender(service: service, token: NearbyShare.multipeerToken(key),
                                            fileURL: fileURL, header: header, onSent: onSent)
            self.multipeer = multipeer
            let host = NearbyShare.wifiAddress() ?? "none"
            guard let listener = try? NWListener(using: .tcp, on: .any) else {
                ready(nil)
                return
            }
            self.listener = listener
            listener.service = NWListener.Service(name: service, type: NearbyShare.serviceType)
            let answered = ResumeOnce()
            listener.stateUpdateHandler = { [service, key] state in
                switch state {
                case .ready:
                    guard answered.take() else { return }
                    ready(listener.port.map { NearbyShare.link(host: host, port: $0.rawValue, key: key, service: service) })
                case .failed:
                    guard answered.take() else { return }
                    ready(nil)
                default:
                    break
                }
            }
            listener.newConnectionHandler = { [weak self] connection in self?.serve(connection) }
            listener.start(queue: queue)
        }

        func stop() {
            listener?.cancel()
            listener = nil
            multipeer?.stop()
            multipeer = nil
        }

        private func serve(_ connection: NWConnection) {
            connection.start(queue: queue)
            connection.receive(minimumIncompleteLength: NearbyShare.greeting.count, maximumLength: NearbyShare.greeting.count) {
                [self] data, _, _, error in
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

/// Offers the book over Multipeer to an iPhone or iPad that read the code; the session is encrypted
/// and only a peer showing the code's token is let in.
private final class MultipeerSender: NSObject, MCNearbyServiceAdvertiserDelegate, MCSessionDelegate, @unchecked Sendable {
    private let peer: MCPeerID
    private let session: MCSession
    private let advertiser: MCNearbyServiceAdvertiser
    private let token: Data
    private let fileURL: URL
    private let name: String
    private let onSent: @Sendable () -> Void

    init(service: String, token: Data, fileURL: URL, header: Data, onSent: @escaping @Sendable () -> Void) {
        peer = MCPeerID(displayName: service)
        session = MCSession(peer: peer, securityIdentity: nil, encryptionPreference: .required)
        advertiser = MCNearbyServiceAdvertiser(peer: peer, discoveryInfo: nil, serviceType: NearbyShare.multipeerType)
        self.token = token
        self.fileURL = fileURL
        self.name = header.base64URLEncoded()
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
        session.sendResource(at: fileURL, withName: name, toPeer: peerID) { [onSent] error in
            if error == nil { onSent() }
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
        guard error == nil, let localURL, let headerData = Data(base64URL: resourceName),
              let header = try? JSONSerialization.jsonObject(with: headerData) as? [String: Any] else {
            return finish(.failure(error ?? CocoaError(.fileReadCorruptFile)))
        }
        let rawName = (header["name"] as? String) ?? "Book"
        let name = String(rawName.map { $0 == "/" || $0 == "\\" || $0.isNewline ? " " : $0 }.prefix(140))
        do {
            let folder = FileManager.default.temporaryDirectory.appendingPathComponent("nearby-\(UUID().uuidString)", isDirectory: true)
            try FileManager.default.createDirectory(at: folder, withIntermediateDirectories: true)
            let file = folder.appendingPathComponent(name.isEmpty ? "Book" : name)
            try FileManager.default.moveItem(at: localURL, to: file)
            finish(.success((headerData, file)))
        } catch {
            finish(.failure(error))
        }
    }

    func session(_ session: MCSession, peer peerID: MCPeerID, didChange state: MCSessionState) {}
    func session(_ session: MCSession, didReceive data: Data, fromPeer peerID: MCPeerID) {}
    func session(_ session: MCSession, didReceive stream: InputStream, withName streamName: String, fromPeer peerID: MCPeerID) {}
    func session(_ session: MCSession, didStartReceivingResourceWithName resourceName: String, fromPeer peerID: MCPeerID, with progress: Progress) {}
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
