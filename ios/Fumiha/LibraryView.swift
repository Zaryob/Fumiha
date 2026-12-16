import FumihaKit
import SwiftUI
import UIKit
import UniformTypeIdentifiers

private enum LibraryShelfFilter: Hashable {
    case all
    case favorites
    case shelf(Int64)
}

private struct BackupDocument: FileDocument, Sendable {
    static let readableContentTypes: [UTType] = [.json]

    let data: Data

    init(json: String) {
        self.data = Data(json.utf8)
    }

    init(configuration: ReadConfiguration) throws {
        self.data = configuration.file.regularFileContents ?? Data()
    }

    func fileWrapper(configuration: WriteConfiguration) throws -> FileWrapper {
        FileWrapper(regularFileWithContents: data)
    }
}

struct LibraryView: View {
    let store: BookStore

    @State private var books: [Book] = []
    @State private var shelves: [CatalogShelf] = []
    @State private var selectedBook: Book?
    @State private var showPDFImporter = false
    @State private var showBackupExporter = false
    @State private var showBackupImporter = false
    @State private var backupDocument: BackupDocument?
    @State private var showNewShelfPrompt = false
    @State private var newShelfName = ""
    @State private var isListLayout = false
    @State private var isLoading = true
    @State private var searchQuery = ""
    @State private var sortOrder: FumihaKit.SortOrder = .opened
    @State private var shelfFilter: LibraryShelfFilter = .all
    @State private var alertTitle = String(localized: "Could not open book")
    @State private var alertMessage: String?

    init(store: BookStore = BookStore()) {
        self.store = store
    }

    private let columns = [
        GridItem(.adaptive(minimum: 140, maximum: 190), spacing: 20, alignment: .top),
    ]

    private var filteredBooks: [Book] {
        let byFilter = books.filter { book in
            switch shelfFilter {
            case .all:
                return true
            case .favorites:
                return book.favorite
            case .shelf(let id):
                return book.shelfId == id
            }
        }
        let shared = byFilter.map { $0.toSharedBook() }
        let matched = LibraryModelsKt.matching(shared, query: searchQuery, format: nil, order: sortOrder)
        let byId = Dictionary(uniqueKeysWithValues: byFilter.map { ($0.id, $0) })
        return matched.compactMap { byId[$0.id] }
    }

    var body: some View {
        NavigationStack {
            ZStack {
                Color.paper.ignoresSafeArea()
                if isLoading && books.isEmpty {
                    ProgressView()
                        .tint(.ink)
                } else if books.isEmpty {
                    emptyState
                } else {
                    VStack(spacing: 0) {
                        if !shelves.isEmpty || books.contains(where: \.favorite) {
                            shelfStrip
                        }
                        if filteredBooks.isEmpty {
                            noMatchesState
                        } else if isListLayout {
                            listContent
                        } else {
                            gridContent
                        }
                    }
                }
            }
            .navigationTitle(Text("Library"))
            .searchable(text: $searchQuery, prompt: Text("Search title, author, tag"))
            .toolbar {
                ToolbarItemGroup(placement: .topBarTrailing) {
                    if !books.isEmpty {
                        sortMenu
                        Button {
                            isListLayout.toggle()
                        } label: {
                            Image(systemName: isListLayout ? "square.grid.2x2" : "list.bullet")
                        }
                        .accessibilityLabel(isListLayout ? Text("Show covers") : Text("Show list"))
                    }
                    moreMenu
                    Button {
                        showPDFImporter = true
                    } label: {
                        Image(systemName: "plus")
                    }
                    .accessibilityLabel(Text("Add PDF"))
                }
            }
            .fileImporter(
                isPresented: $showPDFImporter,
                allowedContentTypes: [.pdf],
                allowsMultipleSelection: true
            ) { result in
                handlePDFImport(result)
            }
            .fileExporter(
                isPresented: $showBackupExporter,
                document: backupDocument,
                contentType: .json,
                defaultFilename: "fumiha-backup"
            ) { result in
                if case .failure(let error) = result {
                    presentAlert(title: String(localized: "Backup failed"), message: error.localizedDescription)
                }
            }
            .fileImporter(
                isPresented: $showBackupImporter,
                allowedContentTypes: [.json],
                allowsMultipleSelection: false
            ) { result in
                handleBackupRestore(result)
            }
            .fullScreenCover(item: $selectedBook) { book in
                ReaderView(book: book, store: store) { updated in
                    if let index = books.firstIndex(where: { $0.id == updated.id }) {
                        books[index] = updated
                    }
                }
            }
            .alert(Text("New shelf"), isPresented: $showNewShelfPrompt) {
                TextField(String(localized: "Shelf name"), text: $newShelfName)
                Button("Create") { createNewShelf() }
                Button("Cancel", role: .cancel) { newShelfName = "" }
            }
            .alert(alertTitle, isPresented: Binding(
                get: { alertMessage != nil },
                set: { if !$0 { alertMessage = nil } }
            )) {
                Button("OK", role: .cancel) { alertMessage = nil }
            } message: {
                Text(alertMessage ?? "")
            }
            .task {
                await reloadCatalog()
            }
        }
        .foregroundStyle(Color.ink)
    }

    private var sortMenu: some View {
        Menu {
            sortButton(.opened, title: "Recently opened")
            sortButton(.title, title: "Title A–Z")
            sortButton(.titleDesc, title: "Title Z–A")
            sortButton(.author, title: "Author A–Z")
            sortButton(.added, title: "Recently added")
            sortButton(.sizeDesc, title: "Largest first")
        } label: {
            Image(systemName: "arrow.up.arrow.down")
        }
        .accessibilityLabel(Text("Sort books"))
    }

    private func sortButton(_ order: FumihaKit.SortOrder, title: LocalizedStringKey) -> some View {
        Button {
            sortOrder = order
        } label: {
            if sortOrder == order {
                Label(title, systemImage: "checkmark")
            } else {
                Text(title)
            }
        }
    }

    private var moreMenu: some View {
        Menu {
            Button {
                newShelfName = ""
                showNewShelfPrompt = true
            } label: {
                Label("New shelf", systemImage: "folder.badge.plus")
            }
            if !books.isEmpty {
                Divider()
                Button {
                    startBackupExport()
                } label: {
                    Label("Export backup", systemImage: "square.and.arrow.up")
                }
            }
            Button {
                showBackupImporter = true
            } label: {
                Label("Restore backup", systemImage: "arrow.clockwise.doc")
            }
        } label: {
            Image(systemName: "ellipsis.circle")
        }
        .accessibilityLabel(Text("Library options"))
    }

    private var shelfStrip: some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: 8) {
                shelfChip(filter: .all, title: String(localized: "All books"))
                shelfChip(filter: .favorites, title: String(localized: "Favorites"))
                ForEach(shelves) { shelf in
                    shelfChip(filter: .shelf(shelf.id), title: shelf.name)
                        .contextMenu {
                            Button(role: .destructive) {
                                deleteShelf(shelf)
                            } label: {
                                Label("Delete shelf", systemImage: "trash")
                            }
                        }
                }
            }
            .padding(.horizontal, 20)
            .padding(.vertical, 10)
        }
    }

    private func shelfChip(filter: LibraryShelfFilter, title: String) -> some View {
        let selected = shelfFilter == filter
        return Button {
            shelfFilter = filter
        } label: {
            Text(title)
                .font(.caption.weight(selected ? .semibold : .regular))
                .padding(.horizontal, 12)
                .padding(.vertical, 7)
                .overlay(
                    RoundedRectangle(cornerRadius: 4)
                        .stroke(selected ? Color.ink : Color.ink.opacity(0.28), lineWidth: selected ? 1.5 : 1)
                )
        }
        .buttonStyle(.plain)
    }

    private var emptyState: some View {
        VStack(spacing: 16) {
            Text("No books yet")
                .font(.title3.weight(.semibold))
            Text("Import a PDF to begin reading.")
                .font(.subheadline)
                .foregroundStyle(Color.ink.opacity(0.68))
                .multilineTextAlignment(.center)
            Button {
                showPDFImporter = true
            } label: {
                Label("Add PDF", systemImage: "plus")
                    .font(.body.weight(.medium))
                    .padding(.horizontal, 18)
                    .padding(.vertical, 12)
                    .overlay(
                        RoundedRectangle(cornerRadius: 6)
                            .stroke(Color.ink, lineWidth: 1)
                    )
            }
            .buttonStyle(.plain)
            .padding(.top, 4)
        }
        .padding(32)
    }

    private var noMatchesState: some View {
        VStack(spacing: 12) {
            Spacer()
            Text("No matching books")
                .font(.headline)
            Button("Reset filters") {
                searchQuery = ""
                shelfFilter = .all
            }
            .buttonStyle(.plain)
            .padding(.horizontal, 14)
            .padding(.vertical, 8)
            .overlay(
                RoundedRectangle(cornerRadius: 6)
                    .stroke(Color.ink.opacity(0.45), lineWidth: 1)
            )
            Spacer()
        }
        .padding(32)
    }

    private var gridContent: some View {
        ScrollView {
            LazyVGrid(columns: columns, alignment: .leading, spacing: 24) {
                ForEach(filteredBooks) { book in
                    Button {
                        open(book)
                    } label: {
                        VStack(alignment: .leading, spacing: 8) {
                            CoverThumbnail(url: store.cover(book), title: book.title)
                                .aspectRatio(5 / 7, contentMode: .fit)
                            HStack(alignment: .top, spacing: 4) {
                                Text(book.title)
                                    .font(.subheadline.weight(.medium))
                                    .lineLimit(2)
                                    .multilineTextAlignment(.leading)
                                if book.favorite {
                                    Image(systemName: "star.fill")
                                        .font(.caption2)
                                        .padding(.top, 3)
                                }
                            }
                            if let author = book.author {
                                Text(author)
                                    .font(.caption)
                                    .foregroundStyle(Color.ink.opacity(0.68))
                                    .lineLimit(1)
                            }
                            Text("\(book.page) / \(book.pages)")
                                .font(.caption2.monospacedDigit())
                                .foregroundStyle(Color.ink.opacity(0.62))
                        }
                        .frame(maxWidth: .infinity, alignment: .leading)
                    }
                    .buttonStyle(.plain)
                    .contextMenu {
                        bookContextMenu(for: book)
                    }
                }
            }
            .padding(20)
        }
    }

    private var listContent: some View {
        List {
            ForEach(filteredBooks) { book in
                Button {
                    open(book)
                } label: {
                    HStack(spacing: 14) {
                        CoverThumbnail(url: store.cover(book), title: book.title)
                            .frame(width: 44, height: 62)
                        VStack(alignment: .leading, spacing: 4) {
                            HStack(spacing: 5) {
                                Text(book.title)
                                    .font(.body.weight(.medium))
                                    .lineLimit(2)
                                if book.favorite {
                                    Image(systemName: "star.fill")
                                        .font(.caption2)
                                }
                            }
                            HStack(spacing: 6) {
                                if let author = book.author {
                                    Text(author)
                                        .lineLimit(1)
                                    Text("·")
                                }
                                Text("\(book.page) / \(book.pages)")
                                    .monospacedDigit()
                            }
                            .font(.caption)
                            .foregroundStyle(Color.ink.opacity(0.68))
                        }
                        Spacer(minLength: 0)
                    }
                    .padding(.vertical, 4)
                    .contentShape(Rectangle())
                }
                .buttonStyle(.plain)
                .listRowBackground(Color.paper)
                .contextMenu {
                    bookContextMenu(for: book)
                }
            }
            .onDelete(perform: deleteBooks)
        }
        .listStyle(.plain)
        .scrollContentBackground(.hidden)
        .background(Color.paper)
    }

    @ViewBuilder
    private func bookContextMenu(for book: Book) -> some View {
        Button {
            open(book)
        } label: {
            Label("Open", systemImage: "book")
        }
        Button {
            toggleFavorite(book)
        } label: {
            Label(
                book.favorite ? "Remove from favorites" : "Add to favorites",
                systemImage: book.favorite ? "star.slash" : "star"
            )
        }
        if !shelves.isEmpty {
            Menu {
                Button {
                    assignShelf(book, shelfId: nil)
                } label: {
                    if book.shelfId == nil {
                        Label("No shelf", systemImage: "checkmark")
                    } else {
                        Text("No shelf")
                    }
                }
                ForEach(shelves) { shelf in
                    Button {
                        assignShelf(book, shelfId: shelf.id)
                    } label: {
                        if book.shelfId == shelf.id {
                            Label(shelf.name, systemImage: "checkmark")
                        } else {
                            Text(shelf.name)
                        }
                    }
                }
            } label: {
                Label("Shelf", systemImage: "books.vertical")
            }
        }
        Button(role: .destructive) {
            remove(book)
        } label: {
            Label("Delete", systemImage: "trash")
        }
    }

    private func reloadCatalog() async {
        defer { isLoading = false }
        do {
            books = try await store.books()
            shelves = try store.shelves()
        } catch {
            presentAlert(title: String(localized: "Could not open book"), message: error.localizedDescription)
        }
    }

    private func handlePDFImport(_ result: Result<[URL], Error>) {
        switch result {
        case .failure(let error):
            presentAlert(title: String(localized: "Could not open book"), message: error.localizedDescription)
        case .success(let urls):
            guard !urls.isEmpty else { return }
            Task {
                var firstError: Error?
                for url in urls {
                    do {
                        _ = try await store.importPDF(from: url)
                    } catch {
                        if firstError == nil { firstError = error }
                    }
                }
                await reloadCatalog()
                if let firstError {
                    presentAlert(title: String(localized: "Could not open book"), message: firstError.localizedDescription)
                }
            }
        }
    }

    private func startBackupExport() {
        do {
            let json = try store.exportBackupJSON()
            backupDocument = BackupDocument(json: json)
            showBackupExporter = true
        } catch {
            presentAlert(title: String(localized: "Backup failed"), message: error.localizedDescription)
        }
    }

    private func handleBackupRestore(_ result: Result<[URL], Error>) {
        switch result {
        case .failure(let error):
            presentAlert(title: String(localized: "Restore failed"), message: error.localizedDescription)
        case .success(let urls):
            guard let url = urls.first else { return }
            Task {
                do {
                    let scoped = url.startAccessingSecurityScopedResource()
                    defer { if scoped { url.stopAccessingSecurityScopedResource() } }
                    let raw = try String(contentsOf: url, encoding: .utf8)
                    let summary = try store.restoreBackupJSON(raw)
                    await reloadCatalog()
                    presentAlert(
                        title: String(localized: "Backup restored"),
                        message: String(
                            format: String(localized: "Matched %lld books, %lld unmatched."),
                            Int(summary.matched),
                            Int(summary.unmatched)
                        )
                    )
                } catch {
                    presentAlert(title: String(localized: "Restore failed"), message: error.localizedDescription)
                }
            }
        }
    }

    private func createNewShelf() {
        let name = newShelfName
        newShelfName = ""
        do {
            let shelf = try store.createShelf(name: name)
            shelves = try store.shelves()
            shelfFilter = .shelf(shelf.id)
        } catch {
            presentAlert(title: String(localized: "Could not create shelf"), message: error.localizedDescription)
        }
    }

    private func deleteShelf(_ shelf: CatalogShelf) {
        do {
            try store.deleteShelf(id: shelf.id)
            if shelfFilter == .shelf(shelf.id) {
                shelfFilter = .all
            }
            Task { await reloadCatalog() }
        } catch {
            presentAlert(title: String(localized: "Could not update shelf"), message: error.localizedDescription)
        }
    }

    private func toggleFavorite(_ book: Book) {
        do {
            let next = !book.favorite
            try store.setFavorite(book, favorite: next)
            if let index = books.firstIndex(where: { $0.id == book.id }) {
                books[index].favorite = next
            }
        } catch {
            presentAlert(title: String(localized: "Could not update book"), message: error.localizedDescription)
        }
    }

    private func assignShelf(_ book: Book, shelfId: Int64?) {
        do {
            try store.assignShelf(bookId: book.id, shelfId: shelfId)
            if let index = books.firstIndex(where: { $0.id == book.id }) {
                books[index].shelfId = shelfId
            }
        } catch {
            presentAlert(title: String(localized: "Could not update shelf"), message: error.localizedDescription)
        }
    }

    private func open(_ book: Book) {
        var updated = book
        updated.lastOpened = Date()
        do {
            try store.save(updated)
            if let index = books.firstIndex(where: { $0.id == updated.id }) {
                books[index] = updated
            }
        } catch {
            presentAlert(title: String(localized: "Could not open book"), message: error.localizedDescription)
        }
        selectedBook = updated
    }

    private func deleteBooks(at offsets: IndexSet) {
        let current = filteredBooks
        for index in offsets where current.indices.contains(index) {
            remove(current[index])
        }
    }

    private func remove(_ book: Book) {
        do {
            try store.remove(book)
            books.removeAll { $0.id == book.id }
        } catch {
            presentAlert(title: String(localized: "Could not update book"), message: error.localizedDescription)
        }
    }

    private func presentAlert(title: String, message: String) {
        alertTitle = title
        alertMessage = message
    }
}

private struct CoverThumbnail: View {
    let url: URL
    let title: String

    var body: some View {
        Group {
            if let image = UIImage(contentsOfFile: url.path) {
                Image(uiImage: image)
                    .resizable()
                    .scaledToFill()
            } else {
                ZStack(alignment: .topLeading) {
                    Color.paper
                    Text(title)
                        .font(.caption.weight(.medium))
                        .foregroundStyle(Color.ink)
                        .lineLimit(4)
                        .padding(10)
                }
            }
        }
        .clipped()
        .overlay(
            Rectangle()
                .stroke(Color.ink.opacity(0.24), lineWidth: 1)
        )
    }
}
