import FumihaKit
import PDFKit
import SwiftUI
import UIKit

struct ReaderView: View {
    @State private var book: Book
    let store: BookStore
    let onUpdate: (Book) -> Void

    @Environment(\.dismiss) private var dismiss
    @State private var document: PDFDocument?
    @State private var currentPage: Int
    @State private var sliderPage: Double
    @State private var isScrubbing = false
    @State private var showChrome = false
    @State private var showBookmarks = false

    init(book: Book, store: BookStore, onUpdate: @escaping (Book) -> Void) {
        _book = State(initialValue: book)
        self.store = store
        self.onUpdate = onUpdate
        let clamped = max(1, min(book.page, book.pages))
        _currentPage = State(initialValue: clamped)
        _sliderPage = State(initialValue: Double(clamped))
    }

    private var isBookmarked: Bool {
        book.bookmarks.contains(currentPage)
    }

    var body: some View {
        ZStack {
            Color.paper.ignoresSafeArea()

            if let document {
                PDFPageCanvas(
                    document: document,
                    page: $currentPage,
                    onTapZone: handleTapZone
                )
                .ignoresSafeArea()
            } else {
                unreadableView
            }

            if showChrome {
                chromeOverlay
            }
        }
        .foregroundStyle(Color.ink)
        .statusBarHidden(!showChrome)
        .onAppear {
            if document == nil {
                document = PDFDocument(url: store.pdf(book))
            }
        }
        .onChange(of: currentPage) { _, newPage in
            if !isScrubbing {
                sliderPage = Double(newPage)
            }
            persist(page: newPage)
        }
        .sheet(isPresented: $showBookmarks) {
            BookmarksSheet(
                bookmarks: book.bookmarks.sorted(),
                currentPage: currentPage,
                onSelect: { page in
                    goToPage(page)
                    showBookmarks = false
                },
                onDelete: { page in
                    var updated = book
                    updated.bookmarks.remove(page)
                    saveBook(updated)
                }
            )
            .presentationDetents([.medium, .large])
        }
    }

    private var unreadableView: some View {
        VStack(spacing: 16) {
            Text("The book could not be opened.")
                .font(.headline)
            Button {
                dismiss()
            } label: {
                Text("Library")
                    .padding(.horizontal, 18)
                    .padding(.vertical, 10)
                    .overlay(
                        RoundedRectangle(cornerRadius: 6)
                            .stroke(Color.ink, lineWidth: 1)
                    )
            }
            .buttonStyle(.plain)
        }
        .padding(32)
    }

    private var chromeOverlay: some View {
        VStack(spacing: 0) {
            topBar
            Spacer(minLength: 0)
            bottomBar
        }
    }

    private var topBar: some View {
        VStack(spacing: 0) {
            HStack(spacing: 12) {
                Button {
                    dismiss()
                } label: {
                    HStack(spacing: 4) {
                        Image(systemName: "chevron.backward")
                        Text("Library")
                    }
                    .font(.body.weight(.medium))
                    .frame(minHeight: 44)
                }
                .buttonStyle(.plain)

                Spacer(minLength: 8)

                Text(book.title)
                    .font(.subheadline.weight(.semibold))
                    .lineLimit(1)

                Spacer(minLength: 8)

                Button {
                    toggleBookmark()
                } label: {
                    Image(systemName: isBookmarked ? "bookmark.fill" : "bookmark")
                        .frame(minWidth: 44, minHeight: 44)
                }
                .buttonStyle(.plain)
                .accessibilityLabel(isBookmarked ? Text("Remove bookmark") : Text("Add bookmark"))

                Button {
                    showBookmarks = true
                } label: {
                    Image(systemName: "list.bullet")
                        .frame(minWidth: 44, minHeight: 44)
                }
                .buttonStyle(.plain)
                .accessibilityLabel(Text("Bookmarks"))
            }
            .padding(.horizontal, 16)
            .padding(.vertical, 6)
            .background(Color.paper)

            Rectangle()
                .fill(Color.ink.opacity(0.22))
                .frame(height: 1)
        }
    }

    private var bottomBar: some View {
        VStack(spacing: 0) {
            Rectangle()
                .fill(Color.ink.opacity(0.22))
                .frame(height: 1)

            VStack(spacing: 10) {
                if book.pages > 1 {
                    Slider(
                        value: $sliderPage,
                        in: 1...Double(book.pages),
                        step: 1
                    ) { editing in
                        isScrubbing = editing
                        if !editing {
                            goToPage(Int(sliderPage.rounded()))
                        }
                    }
                    .tint(.ink)
                }

                HStack {
                    Button {
                        goToPage(currentPage - 1)
                    } label: {
                        Image(systemName: "chevron.left")
                            .frame(minWidth: 44, minHeight: 44)
                    }
                    .buttonStyle(.plain)
                    .disabled(currentPage <= 1)
                    .opacity(currentPage <= 1 ? 0.35 : 1)
                    .accessibilityLabel(Text("Previous page"))

                    Spacer()

                    Text("\(currentPage) / \(book.pages)")
                        .font(.subheadline.monospacedDigit())

                    Spacer()

                    Button {
                        goToPage(currentPage + 1)
                    } label: {
                        Image(systemName: "chevron.right")
                            .frame(minWidth: 44, minHeight: 44)
                    }
                    .buttonStyle(.plain)
                    .disabled(currentPage >= book.pages)
                    .opacity(currentPage >= book.pages ? 0.35 : 1)
                    .accessibilityLabel(Text("Next page"))
                }
            }
            .padding(.horizontal, 16)
            .padding(.vertical, 8)
            .background(Color.paper)
        }
    }

    private func handleTapZone(xFraction: Float, yFraction: Float) {
        let zones = TouchZonesKt.touchZonePreset(preset: "classic", leftHand: false, custom: [])
        let index = Int(TouchZonesKt.touchZoneIndex(xFraction: xFraction, yFraction: yFraction))
        guard zones.indices.contains(index) else { return }
        switch zones[index] {
        case "prev":
            goToPage(currentPage - 1)
        case "next":
            goToPage(currentPage + 1)
        case "menu":
            showChrome.toggle()
        default:
            break
        }
    }

    private func goToPage(_ target: Int) {
        let clamped = max(1, min(target, book.pages))
        guard clamped != currentPage else { return }
        currentPage = clamped
    }

    private func toggleBookmark() {
        var updated = book
        if updated.bookmarks.contains(currentPage) {
            updated.bookmarks.remove(currentPage)
        } else {
            updated.bookmarks.insert(currentPage)
        }
        saveBook(updated)
    }

    private func persist(page: Int) {
        guard book.page != page else { return }
        var updated = book
        updated.page = page
        updated.lastOpened = Date()
        saveBook(updated)
    }

    private func saveBook(_ updated: Book) {
        book = updated
        try? store.save(updated)
        onUpdate(updated)
    }
}

private struct BookmarksSheet: View {
    let bookmarks: [Int]
    let currentPage: Int
    let onSelect: (Int) -> Void
    let onDelete: (Int) -> Void
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        NavigationStack {
            ZStack {
                Color.paper.ignoresSafeArea()
                if bookmarks.isEmpty {
                    Text("No bookmarks yet")
                        .font(.subheadline)
                        .foregroundStyle(Color.ink.opacity(0.68))
                        .padding(32)
                } else {
                    List {
                        ForEach(bookmarks, id: \.self) { page in
                            Button {
                                onSelect(page)
                            } label: {
                                HStack {
                                    Text(String(format: String(localized: "Page %lld"), page))
                                        .font(.body.monospacedDigit())
                                    Spacer()
                                    if page == currentPage {
                                        Image(systemName: "checkmark")
                                            .font(.caption.weight(.semibold))
                                    }
                                }
                                .contentShape(Rectangle())
                            }
                            .buttonStyle(.plain)
                            .listRowBackground(Color.paper)
                        }
                        .onDelete { offsets in
                            for index in offsets {
                                onDelete(bookmarks[index])
                            }
                        }
                    }
                    .listStyle(.plain)
                    .scrollContentBackground(.hidden)
                }
            }
            .foregroundStyle(Color.ink)
            .navigationTitle(Text("Bookmarks"))
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .topBarTrailing) {
                    Button("Done") { dismiss() }
                }
            }
        }
    }
}

private struct PDFPageCanvas: UIViewRepresentable {
    let document: PDFDocument
    @Binding var page: Int
    let onTapZone: (Float, Float) -> Void

    func makeCoordinator() -> Coordinator {
        Coordinator(page: $page, onTapZone: onTapZone)
    }

    func makeUIView(context: Context) -> PDFView {
        let pdfView = PDFView()
        pdfView.displayMode = .singlePage
        pdfView.displayDirection = .horizontal
        pdfView.usePageViewController(true)
        pdfView.autoScales = true
        pdfView.displaysPageBreaks = false
        pdfView.backgroundColor = UIColor(Color.paper)
        pdfView.document = document

        if let target = document.page(at: max(0, page - 1)) {
            pdfView.go(to: target)
        }

        let tap = UITapGestureRecognizer(target: context.coordinator, action: #selector(Coordinator.handleTap(_:)))
        tap.cancelsTouchesInView = false
        pdfView.addGestureRecognizer(tap)

        context.coordinator.observe(pdfView)
        return pdfView
    }

    func updateUIView(_ pdfView: PDFView, context: Context) {
        context.coordinator.onTapZone = onTapZone
        if pdfView.document !== document {
            pdfView.document = document
        }
        let targetIndex = max(0, min(page - 1, document.pageCount - 1))
        if let current = pdfView.currentPage, document.index(for: current) == targetIndex {
            return
        }
        if let target = document.page(at: targetIndex) {
            pdfView.go(to: target)
        }
    }

    @MainActor
    final class Coordinator: NSObject {
        @Binding var page: Int
        var onTapZone: (Float, Float) -> Void
        private nonisolated(unsafe) var observer: NSObjectProtocol?

        init(page: Binding<Int>, onTapZone: @escaping (Float, Float) -> Void) {
            _page = page
            self.onTapZone = onTapZone
        }

        func observe(_ pdfView: PDFView) {
            observer = NotificationCenter.default.addObserver(
                forName: .PDFViewPageChanged,
                object: pdfView,
                queue: .main
            ) { [weak self, weak pdfView] _ in
                MainActor.assumeIsolated {
                    guard let self,
                          let pdfView,
                          let doc = pdfView.document,
                          let current = pdfView.currentPage else { return }
                    let oneBased = doc.index(for: current) + 1
                    if self.page != oneBased {
                        self.page = oneBased
                    }
                }
            }
        }

        @objc func handleTap(_ recognizer: UITapGestureRecognizer) {
            guard recognizer.state == .ended,
                  let view = recognizer.view,
                  view.bounds.width > 0,
                  view.bounds.height > 0 else { return }
            let location = recognizer.location(in: view)
            let xFraction = Float(location.x / view.bounds.width)
            let yFraction = Float(location.y / view.bounds.height)
            onTapZone(xFraction, yFraction)
        }

        deinit {
            if let observer {
                NotificationCenter.default.removeObserver(observer)
            }
        }
    }
}
