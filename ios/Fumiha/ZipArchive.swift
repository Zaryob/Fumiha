import Compression
import Foundation

/// Minimal ZIP archive reader powered by Apple's `Compression` framework (no third-party packages).
/// Supports stored (method 0) and raw-deflate (method 8) entries used by EPUB, CBZ, FB2.zip, etc.
struct ZipArchive {
    struct Entry: Sendable {
        let name: String
        let compressionMethod: UInt16
        let compressedSize: Int
        let uncompressedSize: Int
        let crc32: UInt32
        let localHeaderOffset: Int
    }

    enum ZipError: Error, LocalizedError {
        case invalidArchive
        case unsupportedMethod(UInt16, String)
        case decompressionFailed(String)
        case entryTooLarge(String)

        var errorDescription: String? {
            switch self {
            case .invalidArchive:
                return "Invalid or corrupt ZIP archive"
            case let .unsupportedMethod(method, name):
                return "Unsupported ZIP compression method \(method) for \(name)"
            case let .decompressionFailed(name):
                return "Failed to decompress ZIP entry \(name)"
            case let .entryTooLarge(name):
                return "ZIP entry \(name) is larger than the archive says, or than this app will open"
            }
        }
    }

    let data: Data
    let entries: [Entry]
    private let entriesByNormalizedName: [String: Entry]

    init(url: URL) throws {
        try self.init(data: Data(contentsOf: url, options: .mappedIfSafe))
    }

    init(data: Data) throws {
        self.data = data
        let parsed = try Self.parseCentralDirectory(from: data)
        self.entries = parsed
        var lookup: [String: Entry] = [:]
        lookup.reserveCapacity(parsed.count)
        for entry in parsed {
            lookup[Self.normalizePath(entry.name)] = entry
        }
        self.entriesByNormalizedName = lookup
    }

    func entry(named path: String) -> Entry? {
        if let exact = entries.first(where: { $0.name == path }) {
            return exact
        }
        let normalized = Self.normalizePath(path)
        if let match = entriesByNormalizedName[normalized] {
            return match
        }
        let lower = normalized.lowercased()
        return entries.first { Self.normalizePath($0.name).lowercased() == lower }
    }

    func extractData(named path: String) throws -> Data? {
        guard let entry = entry(named: path) else { return nil }
        return try extractData(for: entry)
    }

    func extractString(named path: String, encoding: String.Encoding = .utf8) throws -> String? {
        guard let bytes = try extractData(named: path) else { return nil }
        return String(data: bytes, encoding: encoding) ?? String(decoding: bytes, as: UTF8.self)
    }

    func extractData(for entry: Entry) throws -> Data {
        let offset = entry.localHeaderOffset
        guard offset >= 0, offset + 30 <= data.count else {
            throw ZipError.invalidArchive
        }
        guard data.readUInt32LE(at: offset) == 0x0403_4b50 else {
            throw ZipError.invalidArchive
        }
        let fileNameLen = Int(data.readUInt16LE(at: offset + 26))
        let extraLen = Int(data.readUInt16LE(at: offset + 28))
        let payloadStart = offset + 30 + fileNameLen + extraLen
        let payloadEnd = payloadStart + entry.compressedSize
        guard payloadStart >= 0, payloadEnd <= data.count else {
            throw ZipError.invalidArchive
        }
        let compressed = data.subdata(in: payloadStart..<payloadEnd)
        switch entry.compressionMethod {
        case 0:
            return compressed
        case 8:
            return try Self.inflateRawDeflate(
                compressed,
                expectedSize: entry.uncompressedSize,
                entryName: entry.name
            )
        default:
            throw ZipError.unsupportedMethod(entry.compressionMethod, entry.name)
        }
    }

    static func createStoredArchive(entries: [(name: String, data: Data)]) -> Data {
        var output = Data()
        var centralDirectory = Data()
        var localOffsets: [UInt32] = []
        localOffsets.reserveCapacity(entries.count)

        for item in entries {
            let nameData = Data(item.name.utf8)
            let crc = crc32(of: item.data)
            let size = UInt32(item.data.count)
            let localOffset = UInt32(output.count)
            localOffsets.append(localOffset)

            // Local file header
            output.appendUInt32LE(0x0403_4b50)
            output.appendUInt16LE(20) // version needed
            output.appendUInt16LE(0x0800) // UTF-8
            output.appendUInt16LE(0) // stored
            output.appendUInt16LE(0) // time
            output.appendUInt16LE(0) // date
            output.appendUInt32LE(crc)
            output.appendUInt32LE(size)
            output.appendUInt32LE(size)
            output.appendUInt16LE(UInt16(nameData.count))
            output.appendUInt16LE(0) // extra length
            output.append(nameData)
            output.append(item.data)

            // Central directory header
            centralDirectory.appendUInt32LE(0x0201_4b50)
            centralDirectory.appendUInt16LE(20) // version made by
            centralDirectory.appendUInt16LE(20) // version needed
            centralDirectory.appendUInt16LE(0x0800) // UTF-8
            centralDirectory.appendUInt16LE(0) // stored
            centralDirectory.appendUInt16LE(0) // time
            centralDirectory.appendUInt16LE(0) // date
            centralDirectory.appendUInt32LE(crc)
            centralDirectory.appendUInt32LE(size)
            centralDirectory.appendUInt32LE(size)
            centralDirectory.appendUInt16LE(UInt16(nameData.count))
            centralDirectory.appendUInt16LE(0) // extra length
            centralDirectory.appendUInt16LE(0) // comment length
            centralDirectory.appendUInt16LE(0) // disk start
            centralDirectory.appendUInt16LE(0) // internal attrs
            centralDirectory.appendUInt32LE(0) // external attrs
            centralDirectory.appendUInt32LE(localOffset)
            centralDirectory.append(nameData)
        }

        let cdOffset = UInt32(output.count)
        let cdSize = UInt32(centralDirectory.count)
        output.append(centralDirectory)

        // End of central directory
        output.appendUInt32LE(0x0605_4b50)
        output.appendUInt16LE(0) // disk number
        output.appendUInt16LE(0) // cd start disk
        output.appendUInt16LE(UInt16(entries.count))
        output.appendUInt16LE(UInt16(entries.count))
        output.appendUInt32LE(cdSize)
        output.appendUInt32LE(cdOffset)
        output.appendUInt16LE(0) // comment length
        return output
    }

    private static func normalizePath(_ path: String) -> String {
        var trimmed = path.replacingOccurrences(of: "\\", with: "/")
        while trimmed.hasPrefix("./") {
            trimmed.removeFirst(2)
        }
        while trimmed.hasPrefix("/") {
            trimmed.removeFirst()
        }
        return trimmed
    }

    private static func parseCentralDirectory(from data: Data) throws -> [Entry] {
        guard data.count >= 22 else { throw ZipError.invalidArchive }
        let searchStart = max(0, data.count - 65_557)
        var eocdOffset: Int?
        var idx = data.count - 22
        while idx >= searchStart {
            if data.readUInt32LE(at: idx) == 0x0605_4b50 {
                let commentLen = Int(data.readUInt16LE(at: idx + 20))
                if idx + 22 + commentLen == data.count {
                    eocdOffset = idx
                    break
                }
            }
            idx -= 1
        }
        guard let eocd = eocdOffset else {
            throw ZipError.invalidArchive
        }
        let totalEntries = Int(data.readUInt16LE(at: eocd + 10))
        let cdSize = Int(data.readUInt32LE(at: eocd + 12))
        let cdOffset = Int(data.readUInt32LE(at: eocd + 16))
        guard cdOffset >= 0, cdOffset + cdSize <= data.count else {
            throw ZipError.invalidArchive
        }

        var cursor = cdOffset
        var entries: [Entry] = []
        entries.reserveCapacity(totalEntries)
        while cursor + 46 <= cdOffset + cdSize && entries.count < totalEntries {
            guard data.readUInt32LE(at: cursor) == 0x0201_4b50 else {
                throw ZipError.invalidArchive
            }
            let flags = data.readUInt16LE(at: cursor + 8)
            let method = data.readUInt16LE(at: cursor + 10)
            let crc = data.readUInt32LE(at: cursor + 16)
            let compressedSize = Int(data.readUInt32LE(at: cursor + 20))
            let uncompressedSize = Int(data.readUInt32LE(at: cursor + 24))
            let fileNameLen = Int(data.readUInt16LE(at: cursor + 28))
            let extraLen = Int(data.readUInt16LE(at: cursor + 30))
            let commentLen = Int(data.readUInt16LE(at: cursor + 32))
            let localOffset = Int(data.readUInt32LE(at: cursor + 42))

            let nameStart = cursor + 46
            let nameEnd = nameStart + fileNameLen
            guard nameEnd + extraLen + commentLen <= cdOffset + cdSize else {
                throw ZipError.invalidArchive
            }
            let nameData = data.subdata(in: nameStart..<nameEnd)
            let encoding: String.Encoding = (flags & 0x0800) != 0 ? .utf8 : .isoLatin1
            let name = String(data: nameData, encoding: encoding)
                ?? String(decoding: nameData, as: UTF8.self)

            if !name.hasSuffix("/") {
                entries.append(
                    Entry(
                        name: name,
                        compressionMethod: method,
                        compressedSize: compressedSize,
                        uncompressedSize: uncompressedSize,
                        crc32: crc,
                        localHeaderOffset: localOffset
                    )
                )
            }
            cursor = nameEnd + extraLen + commentLen
        }
        return entries
    }

    /// The largest single entry that is unpacked; a book's chapters and pictures are far smaller.
    static let entryLimit = 512 * 1024 * 1024

    private static func inflateRawDeflate(
        _ compressed: Data,
        expectedSize: Int,
        entryName: String
    ) throws -> Data {
        if compressed.isEmpty {
            return Data()
        }
        let dummyPtr = UnsafeMutablePointer<UInt8>.allocate(capacity: 1)
        defer { dummyPtr.deallocate() }
        var stream = compression_stream(
            dst_ptr: dummyPtr,
            dst_size: 0,
            src_ptr: UnsafePointer(dummyPtr),
            src_size: 0,
            state: nil
        )
        guard compression_stream_init(&stream, COMPRESSION_STREAM_DECODE, COMPRESSION_ZLIB) == COMPRESSION_STATUS_OK else {
            throw ZipError.decompressionFailed(entryName)
        }
        defer { compression_stream_destroy(&stream) }

        // The size comes from the file and cannot be trusted with memory: a few bytes can claim
        // gigabytes, and a small entry can unpack without end. Nothing larger than the limit is
        // opened, room is set aside only up to a modest size, and unpacking stops where the entry
        // said it would end.
        guard expectedSize <= entryLimit else { throw ZipError.entryTooLarge(entryName) }
        let limit = expectedSize > 0 ? expectedSize : entryLimit
        var overran = false
        let chunkSize = max(4096, min(65_536, max(expectedSize, 4096)))
        var output = Data()
        if expectedSize > 0 {
            output.reserveCapacity(min(expectedSize, 8 * 1024 * 1024))
        }
        let dstBuffer = UnsafeMutablePointer<UInt8>.allocate(capacity: chunkSize)
        defer { dstBuffer.deallocate() }

        let status: compression_status = compressed.withUnsafeBytes { rawBuffer in
            guard let srcBase = rawBuffer.bindMemory(to: UInt8.self).baseAddress else {
                return COMPRESSION_STATUS_ERROR
            }
            stream.src_ptr = srcBase
            stream.src_size = compressed.count

            while true {
                stream.dst_ptr = dstBuffer
                stream.dst_size = chunkSize
                let step = compression_stream_process(&stream, Int32(COMPRESSION_STREAM_FINALIZE.rawValue))
                let produced = chunkSize - stream.dst_size
                if produced > 0 {
                    output.append(dstBuffer, count: produced)
                }
                if output.count > limit {
                    overran = true
                    return COMPRESSION_STATUS_ERROR
                }
                if step == COMPRESSION_STATUS_END {
                    return COMPRESSION_STATUS_END
                }
                if step == COMPRESSION_STATUS_ERROR {
                    return COMPRESSION_STATUS_ERROR
                }
                if stream.src_size == 0 && produced == 0 {
                    return COMPRESSION_STATUS_ERROR
                }
            }
        }
        if overran { throw ZipError.entryTooLarge(entryName) }
        guard status == COMPRESSION_STATUS_END else {
            throw ZipError.decompressionFailed(entryName)
        }
        return output
    }

    private static func crc32(of data: Data) -> UInt32 {
        var crc: UInt32 = 0xFFFF_FFFF
        for byte in data {
            crc ^= UInt32(byte)
            for _ in 0..<8 {
                if (crc & 1) != 0 {
                    crc = (crc >> 1) ^ 0xEDB8_8320
                } else {
                    crc >>= 1
                }
            }
        }
        return crc ^ 0xFFFF_FFFF
    }
}

private extension Data {
    func readUInt16LE(at offset: Int) -> UInt16 {
        UInt16(self[offset]) | (UInt16(self[offset + 1]) << 8)
    }

    func readUInt32LE(at offset: Int) -> UInt32 {
        UInt32(self[offset])
            | (UInt32(self[offset + 1]) << 8)
            | (UInt32(self[offset + 2]) << 16)
            | (UInt32(self[offset + 3]) << 24)
    }

    mutating func appendUInt16LE(_ value: UInt16) {
        append(UInt8(value & 0xFF))
        append(UInt8((value >> 8) & 0xFF))
    }

    mutating func appendUInt32LE(_ value: UInt32) {
        append(UInt8(value & 0xFF))
        append(UInt8((value >> 8) & 0xFF))
        append(UInt8((value >> 16) & 0xFF))
        append(UInt8((value >> 24) & 0xFF))
    }
}
