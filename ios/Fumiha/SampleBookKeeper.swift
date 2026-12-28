import Foundation
import FumihaKit

/// The guided tour's sample book in the library: how it comes in, and what is said of it there.
extension FumihaIosBridge {
    /// Puts the sample book at `path` in the library with its marks, and its quote in a notebook. One that
    /// is there already is left as the reader has it, but for the mark made in this walk through the tour.
    func keepSampleBook(path: String, sample: SampleBook) {
        let file = URL(fileURLWithPath: path)
        Task { @MainActor in
            defer { try? FileManager.default.removeItem(at: file.deletingLastPathComponent()) }
            do {
                let db = try store.database()
                let now = Int64((Date().timeIntervalSince1970 * 1000.0).rounded())
                let current = try await store.books().first { SampleBookKt.isSampleBook(filename: $0.filename) }
                let book: Book
                if let current { book = current } else { book = try await store.importBook(from: file) }
                for (slot, payload) in current == nil ? sample.marks(now: now) : sample.ownMark(now: now) {
                    try db.saveReaderAttachment(bookId: book.id, kind: "annotation", slot: slot, payload: payload)
                }
                let notebook = current == nil ? try keepSampleQuote(sample, of: book, in: db, now: now) : nil
                refreshCatalog()
                if let notebook, let owner = NotebookWindowCoordinator.shared.owner(notebook) { await owner.reloadFromStore() }
                refreshStudyNotebooks()
                // The library's page may be showing the book already.
                if let shown = bookById.first(where: { $0.value.id == book.id })?.key, let shelf = sampleShelf(bookId: shown) {
                    controller.replaceState(next: FumihaIosRootKt.updateFieldsInState(
                        state: controller.currentState(), updates: ["lib.sample": shelf]))
                }
            } catch {
                showMessage(error.localizedDescription)
            }
        }
    }

    /// The notebook the quote went into, or nil when one of the notebooks has it already.
    private func keepSampleQuote(_ sample: SampleBook, of book: Book, in db: CatalogDatabase, now: Int64) throws -> String? {
        let notebooks = try db.studyNotebooks().map(\.id)
        let pages = try db.allStudyPages().filter { notebooks.contains($0.notebookId) }
        guard !pages.contains(where: { $0.payload.contains(SampleBookKt.SAMPLE_QUOTE) }) else { return nil }
        let written = Set(pages.map(\.notebookId)).union(try db.allStudyEntries().map(\.notebookId))
        let notebook: String
        if let empty = SampleBookKt.sampleNotebookAmong(notebooks: notebooks, written: written) {
            notebook = empty
        } else {
            notebook = "\(SampleBookKt.SAMPLE_NOTEBOOK)-\(now)"
            try db.saveStudyNotebook(CatalogStudyNotebook(
                id: notebook, title: notebooks.isEmpty ? sample.onlyNotebook : sample.notebook, template: "dot",
                bookId: nil, updatedAt: now, cover: "", deletedAt: 0
            ))
        }
        try db.saveStudyPages(notebookId: notebook, pages: [(0, sample.quotePage(bookId: book.id))], updatedAt: now)
        return notebook
    }

    /// What is marked in the sample book `bookId` and quoted from it, as the library's page says it.
    func sampleShelf(bookId: Int32) -> SampleShelf? {
        guard let book = bookById[bookId], let db = try? store.database(),
              let marks = try? db.readerAttachments(bookId: book.id, kind: "annotation"),
              let notebooks = try? db.studyNotebooks().map(\.id), let pages = try? db.allStudyPages() else { return nil }
        return SampleBookKt.sampleShelf(
            marks: Array(marks.values),
            pages: pages.filter { notebooks.contains($0.notebookId) }
                .map { KotlinPair(first: $0.notebookId as NSString, second: $0.payload as NSString) }
        )
    }
}
