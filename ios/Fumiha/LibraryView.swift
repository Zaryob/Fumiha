import SwiftUI
import UIKit
import UniformTypeIdentifiers

struct LibraryView: View {
    let store: BookStore

    @State private var books: [Book] = []
    @State private var selectedBook: Book?
    @State private var showImporter = false
    @State private var isListLayout = false
    @State private var isLoading = true
    @State private var errorMessage: String?

    init(store: BookStore = BookStore()) {
        self.store = store
    }

    private let columns = [
        GridItem(.adaptive(minimum: 140, maximum: 190), spacing: 20, alignment: .top),
    ]

    var body: some View {
        NavigationStack {
            ZStack {
                Color.paper.ignoresSafeArea()
                if isLoading && books.isEmpty {
                    ProgressView()
                        .tint(.ink)
                } else if books.isEmpty {
                    emptyState
                } else if isListLayout {
                    listContent
                } else {
                    gridContent
                }
            }
            .navigationTitle(Text("Library"))
            .toolbar {
                ToolbarItemGroup(placement: .topBarTrailing) {
                    if !books.isEmpty {
                        Button {
                            isListLayout.toggle()
                        } label: {
                            Image(systemName: isListLayout ? "square.grid.2x2" : "list.bullet")
                        }
                        .accessibilityLabel(isListLayout ? Text("Show covers") : Text("Show list"))
                    }
                    Button {
                        showImporter = true
                    } label: {
                        Image(systemName: "plus")
                    }
                    .accessibilityLabel(Text("Add PDF"))
                }
            }
            .fileImporter(
                isPresented: $showImporter,
                allowedContentTypes: [.pdf],
                allowsMultipleSelection: true
            ) { result in
                handleImport(result)
            }
            .fullScreenCover(item: $selectedBook) { book in
                ReaderView(book: book, store: store) { updated in
                    if let index = books.firstIndex(where: { $0.id == updated.id }) {
                        books[index] = updated
                    }
                    books.sort { $0.lastOpened > $1.lastOpened }
                }
            }
            .alert(Text("Could not open book"), isPresented: Binding(
                get: { errorMessage != nil },
                set: { if !$0 { errorMessage = nil } }
            )) {
                Button("OK", role: .cancel) { errorMessage = nil }
            } message: {
                Text(errorMessage ?? "")
            }
            .task {
                await reloadBooks()
            }
        }
        .foregroundStyle(Color.ink)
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
                showImporter = true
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

    private var gridContent: some View {
        ScrollView {
            LazyVGrid(columns: columns, alignment: .leading, spacing: 24) {
                ForEach(books) { book in
                    Button {
                        open(book)
                    } label: {
                        VStack(alignment: .leading, spacing: 8) {
                            CoverThumbnail(url: store.cover(book), title: book.title)
                                .aspectRatio(5 / 7, contentMode: .fit)
                            Text(book.title)
                                .font(.subheadline.weight(.medium))
                                .lineLimit(2)
                                .multilineTextAlignment(.leading)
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
            ForEach(books) { book in
                Button {
                    open(book)
                } label: {
                    HStack(spacing: 14) {
                        CoverThumbnail(url: store.cover(book), title: book.title)
                            .frame(width: 44, height: 62)
                        VStack(alignment: .leading, spacing: 4) {
                            Text(book.title)
                                .font(.body.weight(.medium))
                                .lineLimit(2)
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
        Button(role: .destructive) {
            remove(book)
        } label: {
            Label("Delete", systemImage: "trash")
        }
    }

    private func reloadBooks() async {
        defer { isLoading = false }
        do {
            books = try await store.books()
        } catch {
            errorMessage = error.localizedDescription
        }
    }

    private func handleImport(_ result: Result<[URL], Error>) {
        switch result {
        case .failure(let error):
            errorMessage = error.localizedDescription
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
                await reloadBooks()
                if let firstError {
                    errorMessage = firstError.localizedDescription
                }
            }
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
            books.sort { $0.lastOpened > $1.lastOpened }
        } catch {
            errorMessage = error.localizedDescription
        }
        selectedBook = updated
    }

    private func deleteBooks(at offsets: IndexSet) {
        for index in offsets {
            remove(books[index])
        }
    }

    private func remove(_ book: Book) {
        do {
            try store.remove(book)
            books.removeAll { $0.id == book.id }
        } catch {
            errorMessage = error.localizedDescription
        }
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
