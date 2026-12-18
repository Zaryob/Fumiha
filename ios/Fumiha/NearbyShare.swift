import CryptoKit
import Foundation
import Network

/// A book sent straight from one device to another on the same Wi-Fi; it never goes through a server.
/// The same exchange as Android's NearbyShare.kt: the sender listens, announces itself by Bonjour as
/// `_fumiha._tcp` and shows a code of a fumiha://receive link with its address, port, service name
/// and a key made for this one sending; the book comes in frames sealed with AES-256-GCM under it.
/// Frames: a 4-byte length, then ciphertext and tag; the nonce is 4 zero bytes and the frame's number.
/// The first frame is the header (JSON), the rest the file, and an empty one ends it.
enum NearbyShare {
    static let serviceType = "_fumiha._tcp"
    static let greeting = Data("FUMIHA1\n".utf8)
    static let chunk = 64 * 1024

    struct Link {
        let host: String
        let port: UInt16
        let key: SymmetricKey
        let service: String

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
        }
    }

    static func link(host: String, port: UInt16, key: SymmetricKey, service: String) -> String {
        let raw = key.withUnsafeBytes { Data($0) }.base64URLEncoded()
        let name = service.addingPercentEncoding(withAllowedCharacters: .urlQueryAllowed) ?? service
        return "fumiha://receive?h=\(host)&p=\(port)&k=\(raw)&s=\(name)"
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

        /// Starts listening; `ready` gets the link to show, or nil when there is no Wi-Fi.
        func start(ready: @escaping @Sendable (String?) -> Void) {
            guard let host = NearbyShare.wifiAddress(), let listener = try? NWListener(using: .tcp, on: .any) else {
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
        }

        private func serve(_ connection: NWConnection) {
            connection.start(queue: queue)
            connection.receive(minimumIncompleteLength: NearbyShare.greeting.count, maximumLength: NearbyShare.greeting.count) {
                [self] data, _, _, error in
                guard error == nil, data == NearbyShare.greeting, let file = try? FileHandle(forReadingFrom: fileURL) else {
                    connection.cancel()
                    return
                }
                let sealer = Sealer(key: key)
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
                send(first) { pump() }
            }
        }
    }

    /// Takes a book from the device whose code was read; returns the header and the received file.
    static func receive(_ link: Link) async throws -> (header: [String: Any], file: URL) {
        let connection = try await connect(link)
        defer { connection.cancel() }
        try await connection.sendAsync(NearbyShare.greeting)
        let sealer = Sealer(key: link.key)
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
        var total: Int64 = 0
        while true {
            let piece = try await frame()
            if piece.isEmpty { break }
            try handle.write(contentsOf: piece)
            total += Int64(piece.count)
        }
        if let size = (header["size"] as? NSNumber)?.int64Value, size >= 0, size != total {
            throw CocoaError(.fileReadCorruptFile)
        }
        return (header, file)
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
