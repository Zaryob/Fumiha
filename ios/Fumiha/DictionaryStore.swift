import Compression
import CryptoKit
import Foundation
import FumihaKit
import UIKit

/// What was picked in a flowing book ([text]), as the page prints it without furigana ([picked]), and
/// the letters that follow it: the ending of a Japanese word often lies just past the pick.
struct PickedLetters: Sendable, Equatable {
    let text: String
    let picked: String
    let after: String
}

/// Local offline dictionary store supporting UTF-8 TSV files and StarDict (`.ifo` + `.idx` + `.dict`/`.dict.dz` or `.zip`).
final class DictionaryStore: @unchecked Sendable {
    struct StoredSource: Codable, Sendable, Equatable {
        let id: Int64
        let name: String
        let kind: String // "tsv" | "stardict"
        let folder: String
        let entryCount: Int
    }

    struct LookupResult {
        let definition: String
        let sources: [DictionarySource]
        let selectedSourceId: Int64?
        let hasSystemDefinition: Bool
    }

    enum DictError: Error, LocalizedError {
        case unsupportedFormat
        case invalidArchive

        var errorDescription: String? {
            switch self {
            case .unsupportedFormat:
                return "Choose a UTF-8 TSV file or StarDict (.ifo + .idx + .dict/.dict.dz or .zip)."
            case .invalidArchive:
                return "Dictionary archive could not be read."
            }
        }
    }

    private let root: URL
    private let lock = NSLock()
    private var tsvCache: [Int64: [String: String]] = [:]
    private var starDictCache: [Int64: ParsedStarDict] = [:]

    init(root: URL) {
        self.root = root.appendingPathComponent("dictionaries", isDirectory: true)
    }

    private var manifestURL: URL {
        root.appendingPathComponent("manifest.json")
    }

    func sources() -> [DictionarySource] {
        loadStoredSources().map { DictionarySource(id: $0.id, name: $0.name) }
    }

    /// Reads a dictionary in. [progress] hears how far it is, in whole percent, each step once.
    func importFiles(_ urls: [URL], progress: @escaping (Int) -> Void = { _ in }) throws -> DictionarySource {
        let steps = ImportSteps(told: progress)
        guard !urls.isEmpty else { throw DictError.unsupportedFormat }
        try FileManager.default.createDirectory(at: root, withIntermediateDirectories: true)

        var accessed: [URL] = []
        defer {
            for u in accessed { u.stopAccessingSecurityScopedResource() }
        }
        for u in urls {
            if u.startAccessingSecurityScopedResource() {
                accessed.append(u)
            }
        }

        if urls.count == 1 {
            let url = urls[0]
            let ext = url.pathExtension.lowercased()
            if ext == "tsv" || ext == "txt" {
                let raw = try String(contentsOf: url, encoding: .utf8)
                let entries = Self.parseTSV(raw) { steps.reach(0.95 * $0) }
                guard !entries.isEmpty else { throw DictError.unsupportedFormat }
                let title = url.deletingPathExtension().lastPathComponent
                let id = Self.stableId(for: title + "-" + UUID().uuidString)
                let folder = "\(id)"
                let dir = root.appendingPathComponent(folder, isDirectory: true)
                try FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
                try raw.write(to: dir.appendingPathComponent("dict.tsv"), atomically: true, encoding: .utf8)
                let stored = StoredSource(id: id, name: title, kind: "tsv", folder: folder, entryCount: entries.count)
                try appendStoredSource(stored)
                lock.lock()
                tsvCache[id] = entries
                lock.unlock()
                return DictionarySource(id: stored.id, name: stored.name)
            }
            if ext == "zip" {
                return try importStarDictZip(url, steps: steps)
            }
        }

        // Multi-file StarDict (.ifo + .idx + .dict/.dict.dz)
        if urls.contains(where: { $0.pathExtension.lowercased() == "ifo" }) {
            return try importStarDictFiles(urls, steps: steps)
        }
        throw DictError.unsupportedFormat
    }

    func remove(id: Int64) throws {
        try lock.withLock {
            var existing = try readManifest()
            guard let idx = existing.firstIndex(where: { $0.id == id }) else { return }
            let item = existing.remove(at: idx)
            try saveStoredSources(existing)
            tsvCache.removeValue(forKey: id)
            starDictCache.removeValue(forKey: id)
            try? FileManager.default.removeItem(at: root.appendingPathComponent(item.folder, isDirectory: true))
        }
    }

    @MainActor
    func lookup(term: String, letters: PickedLetters? = nil, preferredSourceId: Int64?) -> LookupResult {
        let clean = Self.normalizeLookupTerm(term)
        let stored = loadStoredSources()
        let publicSources = stored.map { DictionarySource(id: $0.id, name: $0.name) }
        let sysAvailable = !clean.isEmpty && UIReferenceLibraryViewController.dictionaryHasDefinition(forTerm: clean)

        guard !clean.isEmpty else {
            return LookupResult(
                definition: "",
                sources: publicSources,
                selectedSourceId: preferredSourceId ?? publicSources.first?.id,
                hasSystemDefinition: sysAvailable
            )
        }

        var ordered = stored
        if let preferredSourceId, let idx = ordered.firstIndex(where: { $0.id == preferredSourceId }) {
            let chosen = ordered.remove(at: idx)
            ordered.insert(chosen, at: 0)
        }

        for word in Self.lookupTerms(clean, letters: letters, whole: false) {
            for src in ordered {
                if let hit = lookupInSource(src, term: word) {
                    return LookupResult(
                        definition: hit,
                        sources: publicSources,
                        selectedSourceId: src.id,
                        hasSystemDefinition: sysAvailable
                    )
                }
            }
        }

        let fallbackDef = sysAvailable
            ? String(localized: "No match in your own dictionaries. The iOS Dictionary button below shows the system's definition.")
            : (stored.isEmpty ? "" : String(localized: "No entry was found for “\(clean)”."))
        return LookupResult(
            definition: fallbackDef,
            sources: publicSources,
            selectedSourceId: preferredSourceId ?? publicSources.first?.id,
            hasSystemDefinition: sysAvailable
        )
    }

    /// The first meaning of [word] in the dictionaries here, the preferred one asked first, and the
    /// name of the one that has it. Reads files, so it is not for the main thread.
    func firstMeaning(of word: String, letters: PickedLetters? = nil, preferredSourceId: Int64?) -> (text: String, source: String)? {
        let term = Self.normalizeLookupTerm(word)
        guard !term.isEmpty else { return nil }
        let stored = loadStoredSources()
        let ordered = stored.filter { $0.id == preferredSourceId } + stored.filter { $0.id != preferredSourceId }
        for word in Self.lookupTerms(term, letters: letters, whole: true) {
            for source in ordered {
                guard let entry = lookupInSource(source, term: word) else { continue }
                let text = DictionaryMarkupKt.firstMeaning(word: word, definition: entry)
                if !text.isEmpty { return (text, source.name) }
            }
        }
        return nil
    }

    /// The words [term] is looked up as, the likeliest first. A Japanese word is looked for by its
    /// dictionary form too; with [whole] it is not taken for a shorter word it starts with.
    static func lookupTerms(_ term: String, letters: PickedLetters?, whole: Bool) -> [String] {
        let picked = (letters?.picked).map { String($0.drop { !$0.isLetter && !$0.isNumber }) } ?? term
        let forms = JapaneseWordsKt.japaneseTerms(picked: picked, after: letters?.after ?? "", whole: whole)
        let all = whole ? [term] + forms : forms + [term]
        return all.enumerated().filter { all.firstIndex(of: $1) == $0 }.map(\.element)
    }

    // MARK: - Storage

    private func loadStoredSources() -> [StoredSource] {
        (try? readManifest()) ?? []
    }

    private func readManifest() throws -> [StoredSource] {
        guard FileManager.default.fileExists(atPath: manifestURL.path) else { return [] }
        let list = try JSONDecoder().decode([StoredSource].self, from: Data(contentsOf: manifestURL))
        guard list.allSatisfy({ $0.folder == String($0.id) }) else { throw DictError.invalidArchive }
        return list
    }

    private func saveStoredSources(_ list: [StoredSource]) throws {
        try JSONEncoder().encode(list).write(to: manifestURL, options: .atomic)
    }

    private func appendStoredSource(_ item: StoredSource) throws {
        do {
            try lock.withLock {
                var list = try readManifest()
                list.append(item)
                try saveStoredSources(list)
            }
        } catch {
            try? FileManager.default.removeItem(at: root.appendingPathComponent(item.folder, isDirectory: true))
            throw error
        }
    }

    // MARK: - Lookup

    private func lookupInSource(_ source: StoredSource, term: String) -> String? {
        let candidates = Self.termVariants(term)
        let dir = root.appendingPathComponent(source.folder, isDirectory: true)
        if source.kind == "tsv" {
            let map: [String: String] = {
                lock.lock()
                if let cached = tsvCache[source.id] {
                    lock.unlock()
                    return cached
                }
                lock.unlock()
                let file = dir.appendingPathComponent("dict.tsv")
                let parsed = (try? String(contentsOf: file, encoding: .utf8)).map { Self.parseTSV($0) } ?? [:]
                lock.lock()
                tsvCache[source.id] = parsed
                lock.unlock()
                return parsed
            }()
            for c in candidates {
                if let def = map[c] { return def }
            }
            return nil
        }
        if source.kind == "stardict" {
            let dict: ParsedStarDict? = {
                lock.lock()
                if let cached = starDictCache[source.id] {
                    lock.unlock()
                    return cached
                }
                lock.unlock()
                let parsed = try? ParsedStarDict.load(from: dir)
                if let parsed {
                    lock.lock()
                    starDictCache[source.id] = parsed
                    lock.unlock()
                }
                return parsed
            }()
            if let dict {
                for c in candidates {
                    if let def = dict.lookup(c) { return def }
                }
            }
        }
        return nil
    }

    // MARK: - Parsers

    static func parseTSV(_ raw: String, read: @escaping (Double) -> Void = { _ in }) -> [String: String] {
        var out: [String: String] = [:]
        let total = Double(max(1, raw.utf8.count))
        var done = 0
        raw.enumerateLines { line, _ in
            done += line.utf8.count + 1
            read(min(1, Double(done) / total))
            let trimmed = line.trimmingCharacters(in: .whitespacesAndNewlines)
            guard !trimmed.isEmpty, !trimmed.hasPrefix("#") else { return }
            guard let tab = trimmed.firstIndex(of: "\t") else { return }
            let word = String(trimmed[..<tab]).trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
            let def = String(trimmed[trimmed.index(after: tab)...])
                .replacingOccurrences(of: "\\n", with: "\n")
                .trimmingCharacters(in: .whitespacesAndNewlines)
            if !word.isEmpty && !def.isEmpty {
                out[word] = def
            }
        }
        return out
    }

    private func importStarDictZip(_ zipURL: URL, steps: ImportSteps) throws -> DictionarySource {
        let archive = try ZipArchive(url: zipURL)
        guard let ifoEntry = archive.entries.first(where: { $0.name.lowercased().hasSuffix(".ifo") }),
              let idxEntry = archive.entries.first(where: { $0.name.lowercased().hasSuffix(".idx") || $0.name.lowercased().hasSuffix(".idx.gz") }),
              let dictEntry = archive.entries.first(where: { $0.name.lowercased().hasSuffix(".dict") || $0.name.lowercased().hasSuffix(".dict.dz") })
        else {
            throw DictError.invalidArchive
        }
        let ifoData = try archive.extractData(for: ifoEntry)
        let idxRaw = try archive.extractData(for: idxEntry)
        steps.reach(0.05)
        let dictRaw = try archive.extractData(for: dictEntry)
        steps.reach(0.15)
        let idxData = idxEntry.name.lowercased().hasSuffix(".gz") ? try Self.gunzip(idxRaw) : idxRaw
        let dictData = dictEntry.name.lowercased().hasSuffix(".dz") ? try Self.gunzip(dictRaw) { steps.reach(0.15 + 0.25 * $0) } : dictRaw
        return try saveStarDict(
            ifoData: ifoData,
            idxData: idxData,
            dictData: dictData,
            fallbackName: zipURL.deletingPathExtension().lastPathComponent,
            steps: steps
        )
    }

    private func importStarDictFiles(_ urls: [URL], steps: ImportSteps) throws -> DictionarySource {
        guard let ifoURL = urls.first(where: { $0.pathExtension.lowercased() == "ifo" }),
              let idxURL = urls.first(where: { $0.lastPathComponent.lowercased().hasSuffix(".idx") || $0.lastPathComponent.lowercased().hasSuffix(".idx.gz") }),
              let dictURL = urls.first(where: { $0.lastPathComponent.lowercased().hasSuffix(".dict") || $0.lastPathComponent.lowercased().hasSuffix(".dict.dz") })
        else {
            throw DictError.unsupportedFormat
        }
        let ifoData = try Data(contentsOf: ifoURL)
        let idxRaw = try Data(contentsOf: idxURL)
        let dictRaw = try Data(contentsOf: dictURL)
        steps.reach(0.15)
        let idxData = idxURL.lastPathComponent.lowercased().hasSuffix(".gz") ? try Self.gunzip(idxRaw) : idxRaw
        let dictData = dictURL.lastPathComponent.lowercased().hasSuffix(".dz") ? try Self.gunzip(dictRaw) { steps.reach(0.15 + 0.25 * $0) } : dictRaw
        return try saveStarDict(
            ifoData: ifoData,
            idxData: idxData,
            dictData: dictData,
            fallbackName: ifoURL.deletingPathExtension().lastPathComponent,
            steps: steps
        )
    }

    private func saveStarDict(ifoData: Data, idxData: Data, dictData: Data, fallbackName: String, steps: ImportSteps) throws -> DictionarySource {
        let info = ParsedStarDict.parseIfo(ifoData)
        let parsed = try ParsedStarDict(ifo: info, idxData: idxData, dictData: dictData) { steps.reach(0.4 + 0.55 * $0) }
        let title = info.bookName.isEmpty ? fallbackName : info.bookName
        let id = Self.stableId(for: title + "-" + UUID().uuidString)
        let folder = "\(id)"
        let dir = root.appendingPathComponent(folder, isDirectory: true)
        try FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
        try ifoData.write(to: dir.appendingPathComponent("book.ifo"))
        try idxData.write(to: dir.appendingPathComponent("book.idx"))
        try dictData.write(to: dir.appendingPathComponent("book.dict"))
        let stored = StoredSource(id: id, name: title, kind: "stardict", folder: folder, entryCount: parsed.entryCount)
        try appendStoredSource(stored)
        lock.lock()
        starDictCache[id] = parsed
        lock.unlock()
        return DictionarySource(id: stored.id, name: stored.name)
    }

    static func normalizeLookupTerm(_ raw: String) -> String {
        raw.trimmingCharacters(in: .whitespacesAndNewlines.union(.punctuationCharacters)).lowercased()
    }

    private static func termVariants(_ word: String) -> [String] {
        var list = [word]
        if word.hasSuffix("s") && word.count > 2 { list.append(String(word.dropLast())) }
        if word.hasSuffix("ed") && word.count > 3 { list.append(String(word.dropLast(2))) }
        if word.hasSuffix("ing") && word.count > 4 { list.append(String(word.dropLast(3))) }
        return list
    }

    private static func stableId(for input: String) -> Int64 {
        let digest = SHA256.hash(data: Data(input.utf8))
        var val: UInt64 = 0
        for byte in digest.prefix(8) {
            val = (val << 8) | UInt64(byte)
        }
        return Int64(max(1, val & 0x7FFF_FFFF_FFFF_FFFF))
    }

    static func gunzip(_ data: Data, read: (Double) -> Void = { _ in }) throws -> Data {
        guard data.count > 10, data[0] == 0x1F, data[1] == 0x8B else { return data }
        var pos = 10
        let flg = data[3]
        if (flg & 0x04) != 0, pos + 2 <= data.count {
            let xlen = Int(data[pos]) | (Int(data[pos + 1]) << 8)
            pos += 2 + xlen
        }
        if (flg & 0x08) != 0 {
            while pos < data.count && data[pos] != 0 { pos += 1 }
            pos += 1
        }
        if (flg & 0x10) != 0 {
            while pos < data.count && data[pos] != 0 { pos += 1 }
            pos += 1
        }
        if (flg & 0x02) != 0 { pos += 2 }
        guard pos < data.count - 8 else { throw DictError.invalidArchive }
        let deflatePayload = data.subdata(in: pos..<(data.count - 8))
        let dummy = UnsafeMutablePointer<UInt8>.allocate(capacity: 1)
        defer { dummy.deallocate() }
        var stream = compression_stream(dst_ptr: dummy, dst_size: 0, src_ptr: UnsafePointer(dummy), src_size: 0, state: nil)
        guard compression_stream_init(&stream, COMPRESSION_STREAM_DECODE, COMPRESSION_ZLIB) == COMPRESSION_STATUS_OK else {
            throw DictError.invalidArchive
        }
        defer { compression_stream_destroy(&stream) }
        let chunkSize = 65_536
        let dst = UnsafeMutablePointer<UInt8>.allocate(capacity: chunkSize)
        defer { dst.deallocate() }
        var out = Data()
        let ok: Bool = deflatePayload.withUnsafeBytes { raw in
            guard let base = raw.bindMemory(to: UInt8.self).baseAddress else { return false }
            stream.src_ptr = base
            stream.src_size = deflatePayload.count
            while true {
                stream.dst_ptr = dst
                stream.dst_size = chunkSize
                let st = compression_stream_process(&stream, Int32(COMPRESSION_STREAM_FINALIZE.rawValue))
                let produced = chunkSize - stream.dst_size
                guard out.count + produced <= 256 * 1024 * 1024 else { return false }
                if produced > 0 { out.append(dst, count: produced) }
                read(1 - Double(stream.src_size) / Double(max(1, deflatePayload.count)))
                if st == COMPRESSION_STATUS_END { return true }
                if st == COMPRESSION_STATUS_ERROR || (stream.src_size == 0 && produced == 0) { return false }
            }
        }
        guard ok else { throw DictError.invalidArchive }
        return out
    }
}

/// How far an import is, told in whole percent: only forwards, and each percent once.
private final class ImportSteps {
    private let told: (Int) -> Void
    private var last = 0

    init(told: @escaping (Int) -> Void) {
        self.told = told
    }

    func reach(_ share: Double) {
        let percent = Int(share * 100)
        guard percent > last else { return }
        last = percent
        told(percent)
    }
}

private final class ParsedStarDict {
    struct IfoInfo {
        var bookName: String = ""
        var offsetBits: Int = 32
    }

    private let entries: [String: (offset: Int, length: Int)]
    private let dictData: Data

    var entryCount: Int { entries.count }

    static func parseIfo(_ data: Data) -> IfoInfo {
        let text = String(data: data, encoding: .utf8) ?? String(decoding: data, as: UTF8.self)
        var info = IfoInfo()
        text.enumerateLines { line, _ in
            if line.hasPrefix("bookname=") {
                info.bookName = String(line.dropFirst("bookname=".count)).trimmingCharacters(in: .whitespacesAndNewlines)
            } else if line.hasPrefix("idxoffsetbits="),
                      let bits = Int(line.dropFirst("idxoffsetbits=".count).trimmingCharacters(in: .whitespacesAndNewlines))
            {
                info.offsetBits = bits
            }
        }
        return info
    }

    static func load(from dir: URL) throws -> ParsedStarDict {
        let ifoData = try Data(contentsOf: dir.appendingPathComponent("book.ifo"))
        let idxData = try Data(contentsOf: dir.appendingPathComponent("book.idx"))
        let dictData = try Data(contentsOf: dir.appendingPathComponent("book.dict"))
        return try ParsedStarDict(ifo: parseIfo(ifoData), idxData: idxData, dictData: dictData)
    }

    init(ifo: IfoInfo, idxData: Data, dictData: Data, read: (Double) -> Void = { _ in }) throws {
        self.dictData = dictData
        var parsed: [String: (offset: Int, length: Int)] = [:]
        var pos = 0
        let offBytes = ifo.offsetBits == 64 ? 8 : 4
        while pos < idxData.count {
            guard let nul = idxData[pos...].firstIndex(of: 0) else { throw DictionaryStore.DictError.invalidArchive }
            let wordData = idxData.subdata(in: pos..<nul)
            let word = (String(data: wordData, encoding: .utf8) ?? String(decoding: wordData, as: UTF8.self)).lowercased()
            let metaPos = nul + 1
            guard metaPos + offBytes + 4 <= idxData.count else { throw DictionaryStore.DictError.invalidArchive }
            let offset: Int
            if offBytes == 8 {
                var v: UInt64 = 0
                for i in 0..<8 { v = (v << 8) | UInt64(idxData[metaPos + i]) }
                guard let start = Int(exactly: v) else { throw DictionaryStore.DictError.invalidArchive }
                offset = start
            } else {
                var v: UInt32 = 0
                for i in 0..<4 { v = (v << 8) | UInt32(idxData[metaPos + i]) }
                offset = Int(v)
            }
            var sizeVal: UInt32 = 0
            for i in 0..<4 { sizeVal = (sizeVal << 8) | UInt32(idxData[metaPos + offBytes + i]) }
            guard offset <= dictData.count, Int(sizeVal) <= dictData.count - offset else {
                throw DictionaryStore.DictError.invalidArchive
            }
            if !word.isEmpty {
                parsed[word] = (offset, Int(sizeVal))
            }
            pos = metaPos + offBytes + 4
            read(Double(pos) / Double(idxData.count))
        }
        guard !parsed.isEmpty else { throw DictionaryStore.DictError.invalidArchive }
        self.entries = parsed
    }

    func lookup(_ word: String) -> String? {
        guard let loc = entries[word.lowercased()],
              loc.offset >= 0, loc.length > 0, loc.offset + loc.length <= dictData.count
        else { return nil }
        let slice = dictData.subdata(in: loc.offset..<(loc.offset + loc.length))
        return String(data: slice, encoding: .utf8) ?? String(decoding: slice, as: UTF8.self)
    }
}
