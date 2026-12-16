import FumihaKit
import PDFKit
import UIKit
import XCTest
@testable import Fumiha

final class FumihaTests: XCTestCase {
    private var tempRoot: URL!
    private var store: BookStore!

    override func setUpWithError() throws {
        try super.setUpWithError()
        tempRoot = FileManager.default.temporaryDirectory
            .appending(path: "FumihaTests-\(UUID().uuidString)", directoryHint: .isDirectory)
        try FileManager.default.createDirectory(at: tempRoot, withIntermediateDirectories: true)
        store = BookStore(root: tempRoot.appending(path: "Books", directoryHint: .isDirectory))
    }

    override func tearDownWithError() throws {
        if let tempRoot {
            try? FileManager.default.removeItem(at: tempRoot)
        }
        try super.tearDownWithError()
    }

    func testImportPDFStoresBookCoverAndMetadata() async throws {
        let source = try makeSamplePDF(
            named: "sample-note.pdf",
            pageCount: 3,
            title: "Kanso Notes",
            author: "Fumiha"
        )

        let imported = try await store.importPDF(from: source)

        XCTAssertEqual(imported.title, "Kanso Notes")
        XCTAssertEqual(imported.author, "Fumiha")
        XCTAssertEqual(imported.pages, 3)
        XCTAssertEqual(imported.page, 1)
        XCTAssertTrue(imported.bookmarks.isEmpty)
        XCTAssertTrue(FileManager.default.fileExists(atPath: store.pdf(imported).path))
        XCTAssertTrue(FileManager.default.fileExists(atPath: store.cover(imported).path))

        let listed = try await store.books()
        XCTAssertEqual(listed, [imported])
    }

    func testReimportingRenamedPDFPreservesPlaceAndBookmarks() async throws {
        let firstURL = try makeSamplePDF(named: "first-name.pdf", pageCount: 4, title: nil, author: nil)
        var book = try await store.importPDF(from: firstURL)
        XCTAssertEqual(book.title, "first name")

        book.page = 3
        book.bookmarks = [2, 4]
        try store.save(book)

        let renamedURL = tempRoot.appending(path: "renamed-copy.pdf")
        try FileManager.default.copyItem(at: firstURL, to: renamedURL)

        let reimported = try await store.importPDF(from: renamedURL)
        XCTAssertEqual(reimported.id, book.id)
        XCTAssertEqual(reimported.page, 3)
        XCTAssertEqual(reimported.bookmarks, [2, 4])
    }

    func testInvalidAndCorruptFilesAreRejected() async throws {
        let textURL = tempRoot.appending(path: "notes.txt")
        try Data("hello".utf8).write(to: textURL)

        do {
            _ = try await store.importPDF(from: textURL)
            XCTFail("Expected non-PDF to fail")
        } catch let error as BookError {
            XCTAssertEqual(error, .invalidPDF)
        }

        let fakePDFURL = tempRoot.appending(path: "broken.pdf")
        try Data("not really a pdf".utf8).write(to: fakePDFURL)

        do {
            _ = try await store.importPDF(from: fakePDFURL)
            XCTFail("Expected corrupt PDF to fail")
        } catch let error as BookError {
            XCTAssertEqual(error, .invalidPDF)
        }

        let validPDF = try makeSamplePDF(named: "valid.pdf", pageCount: 2, title: "Valid", author: nil)
        let imported = try await store.importPDF(from: validPDF)

        let corruptDir = store.root.appending(path: "corrupt-entry", directoryHint: .isDirectory)
        try FileManager.default.createDirectory(at: corruptDir, withIntermediateDirectories: true)
        try Data("{bad json".utf8).write(to: corruptDir.appending(path: "book.json"))

        let books = try await store.books()
        XCTAssertEqual(books.map(\.id), [imported.id])
    }

    func testSaveSortOrderAndRemoveBook() async throws {
        let firstURL = try makeSamplePDF(named: "alpha.pdf", pageCount: 2, title: "Alpha", author: nil)
        let secondURL = try makeSamplePDF(named: "beta.pdf", pageCount: 2, title: "Beta", author: nil)

        var first = try await store.importPDF(from: firstURL)
        let second = try await store.importPDF(from: secondURL)

        first.lastOpened = second.lastOpened.addingTimeInterval(60)
        first.page = 2
        try store.save(first)

        let sorted = try await store.books()
        XCTAssertEqual(sorted.map(\.id), [first.id, second.id])

        try store.remove(first)
        let remaining = try await store.books()
        XCTAssertEqual(remaining.map(\.id), [second.id])
    }

    func testFumihaKitFormatDetection() {
        XCTAssertEqual(BookFormat.companion.detect(name: "book.pdf", mime: ""), .pdf)
        XCTAssertEqual(BookFormat.companion.detect(name: "book.epub", mime: ""), .epub)
        XCTAssertEqual(BookFormat.companion.detect(name: "comic.cbz", mime: ""), .cbz)
        XCTAssertEqual(BookFormat.companion.detect(name: "comic.cbr", mime: ""), .cbr)
        XCTAssertEqual(BookFormat.companion.detect(name: "plain.txt", mime: ""), .txt)
        XCTAssertEqual(BookFormat.companion.detect(name: "story.fb2", mime: ""), .fb2)
        XCTAssertEqual(BookFormat.companion.detect(name: "story.fb2.zip", mime: ""), .fb2)
        XCTAssertEqual(BookFormat.companion.detect(name: "kindle.mobi", mime: ""), .mobi)
        XCTAssertEqual(BookFormat.companion.detect(name: "scan.djvu", mime: ""), .djvu)
    }

    func testFumihaKitTouchZones() {
        let rightHand = TouchZonesKt.touchZonePreset(preset: "classic", leftHand: false, custom: [])
        let leftIndex = Int(TouchZonesKt.touchZoneIndex(xFraction: 0.1, yFraction: 0.5))
        let centerIndex = Int(TouchZonesKt.touchZoneIndex(xFraction: 0.5, yFraction: 0.5))
        let rightIndex = Int(TouchZonesKt.touchZoneIndex(xFraction: 0.9, yFraction: 0.5))

        XCTAssertEqual(rightHand[leftIndex], "prev")
        XCTAssertEqual(rightHand[centerIndex], "menu")
        XCTAssertEqual(rightHand[rightIndex], "next")

        let leftHand = TouchZonesKt.touchZonePreset(preset: "classic", leftHand: true, custom: [])
        XCTAssertEqual(leftHand[leftIndex], "next")
        XCTAssertEqual(leftHand[centerIndex], "menu")
        XCTAssertEqual(leftHand[rightIndex], "prev")
    }

    func testFumihaKitInkSampleRoundTrip() {
        let samples = [
            InkSample(x: 120, y: 240, pressure: KotlinFloat(value: 0.5), tiltX: KotlinInt(value: 10), tiltY: KotlinInt(value: -15)),
            InkSample(x: 140, y: 260, pressure: KotlinFloat(value: 0.75), tiltX: nil, tiltY: nil),
        ]

        let encoded = InkSamplesKt.encodeInkSamples(points: samples)
        let decoded = InkSamplesKt.parseInkSamples(encoded: encoded)

        XCTAssertEqual(decoded.count, 2)
        XCTAssertEqual(decoded[0].x, 120, accuracy: 0.5)
        XCTAssertEqual(decoded[0].y, 240, accuracy: 0.5)
        XCTAssertEqual(decoded[0].pressure?.floatValue ?? 0, 0.5, accuracy: 0.01)
        XCTAssertEqual(decoded[0].tiltX?.intValue, 10)
        XCTAssertEqual(decoded[0].tiltY?.intValue, -15)
        XCTAssertEqual(decoded[1].x, 140, accuracy: 0.5)
        XCTAssertNil(decoded[1].tiltX)
    }

    func testFumihaKitLibraryModels() {
        XCTAssertEqual(
            LibraryModelsKt.resolveBookTitle(title: "untitled", filename: "Design_Patterns-Paper.pdf"),
            "Design Patterns Paper"
        )
        XCTAssertEqual(
            LibraryModelsKt.titleFromFilename(filename: "Her Şey Ne Anlama Geliyor -- Thomas Nagel -- c0b11ce6101fbc3ab5490fdbc1190bb5 -- Anna’s Archive.pdf"),
            "Her Şey Ne Anlama Geliyor"
        )
        XCTAssertEqual(LibraryModelsKt.cleanMetadataText(text: "Aþkýn Metafiziði"), "Aşkın Metafiziği")

        let sharedBooks = [
            FumihaKit.Book(
                id: "1",
                filename: "kanso.pdf",
                format: .pdf,
                title: "Kanso",
                author: "Suleyman",
                pages: KotlinInt(value: 10),
                size: 1200,
                modified: 1,
                added: 1,
                opened: nil,
                favorite: false,
                progress: nil,
                shelfId: nil,
                locations: [],
                series: "Notes",
                seriesIndex: 1,
                tags: ["e-ink"]
            ),
            FumihaKit.Book(
                id: "2",
                filename: "alpha.epub",
                format: .epub,
                title: "Alpha",
                author: "Ada",
                pages: nil,
                size: 500,
                modified: 2,
                added: 2,
                opened: nil,
                favorite: false,
                progress: nil,
                shelfId: nil,
                locations: [],
                series: "",
                seriesIndex: 0,
                tags: []
            ),
        ]
        let filtered = LibraryModelsKt.matching(sharedBooks, query: "e-ink", format: .pdf, order: .title)
        XCTAssertEqual(filtered.map(\.id), ["1"])

        let sorted = LibraryModelsKt.matching(sharedBooks, query: "", format: nil, order: .title)
        XCTAssertEqual(sorted.map(\.id), ["2", "1"])
    }

    private func makeSamplePDF(
        named filename: String,
        pageCount: Int,
        title: String?,
        author: String?
    ) throws -> URL {
        let url = tempRoot.appending(path: filename)
        var info: [String: Any] = [:]
        if let title { info[kCGPDFContextTitle as String] = title }
        if let author { info[kCGPDFContextAuthor as String] = author }

        let format = UIGraphicsPDFRendererFormat()
        format.documentInfo = info

        let bounds = CGRect(x: 0, y: 0, width: 300, height: 420)
        let renderer = UIGraphicsPDFRenderer(bounds: bounds, format: format)
        try renderer.writePDF(to: url) { context in
            for page in 1...pageCount {
                context.beginPage()
                let text = "Page \(page)" as NSString
                text.draw(at: CGPoint(x: 32, y: 32), withAttributes: [
                    .font: UIFont.systemFont(ofSize: 18),
                ])
            }
        }
        return url
    }
}
