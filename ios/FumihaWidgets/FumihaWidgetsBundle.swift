import SwiftUI
import UIKit
import WidgetKit

// MARK: - Palette matching Fumiha E-Ink UI

private enum WidgetTheme {
    static let paper = Color(red: 0.969, green: 0.961, blue: 0.941) // #F7F5F0
    static let paperLift = Color(red: 0.937, green: 0.925, blue: 0.898) // #EFECE5
    static let ink = Color(red: 0.118, green: 0.114, blue: 0.106) // #1E1D1B
    static let inkSecondary = Color(red: 0.42, green: 0.40, blue: 0.37)
    static let hairline = Color(red: 0.80, green: 0.78, blue: 0.74)
}

// MARK: - Timeline

struct FumihaWidgetEntry: TimelineEntry {
    let date: Date
    let snapshot: FumihaWidgetSnapshot
}

struct FumihaWidgetProvider: TimelineProvider {
    func placeholder(in context: Context) -> FumihaWidgetEntry {
        FumihaWidgetEntry(date: Date(), snapshot: Self.sampleSnapshot)
    }

    func getSnapshot(in context: Context, completion: @escaping (FumihaWidgetEntry) -> Void) {
        let loaded = WidgetSnapshotStore.loadSnapshot() ?? Self.sampleSnapshot
        completion(FumihaWidgetEntry(date: Date(), snapshot: loaded))
    }

    func getTimeline(in context: Context, completion: @escaping (Timeline<FumihaWidgetEntry>) -> Void) {
        let loaded = WidgetSnapshotStore.loadSnapshot() ?? FumihaWidgetSnapshot(updatedAt: Date(), books: [], notebooks: [])
        let nextRefresh = Calendar.current.date(byAdding: .minute, value: 30, to: Date()) ?? Date().addingTimeInterval(1800)
        completion(Timeline(entries: [FumihaWidgetEntry(date: Date(), snapshot: loaded)], policy: .after(nextRefresh)))
    }

    private static let sampleSnapshot = FumihaWidgetSnapshot(
        updatedAt: Date(),
        books: [
            WidgetBookItem(id: "sample-1", title: "Saatleri Ayarlama Enstitüsü", author: "Ahmet Hamdi Tanpınar", progress: 42, format: "EPUB", coverFilename: nil),
            WidgetBookItem(id: "sample-2", title: "Huzur", author: "Ahmet Hamdi Tanpınar", progress: 18, format: "PDF", coverFilename: nil),
            WidgetBookItem(id: "sample-3", title: "Kürk Mantolu Madonna", author: "Sabahattin Ali", progress: 75, format: "PDF", coverFilename: nil),
        ],
        notebooks: [
            WidgetNotebookItem(id: "nb-sample-1", title: "Okuma Notları", pageCount: 4, updatedAtMs: Int64(Date().timeIntervalSince1970 * 1000), template: "dot", thumbFilename: nil),
            WidgetNotebookItem(id: "nb-sample-2", title: "Alıntılar", pageCount: 2, updatedAtMs: Int64(Date().timeIntervalSince1970 * 1000), template: "ruled", thumbFilename: nil),
        ]
    )
}

// MARK: - Helpers

private func fumihaURL(_ raw: String) -> URL {
    URL(string: raw) ?? URL(string: "fumiha://library")!
}

private func bookDeepLink(_ id: String) -> URL {
    var comps = URLComponents()
    comps.scheme = "fumiha"
    comps.host = "open"
    comps.queryItems = [URLQueryItem(name: "bookId", value: id)]
    return comps.url ?? fumihaURL("fumiha://library")
}

private func notebookDeepLink(_ id: String) -> URL {
    var comps = URLComponents()
    comps.scheme = "fumiha"
    comps.host = "notes"
    comps.queryItems = [URLQueryItem(name: "id", value: id)]
    return comps.url ?? fumihaURL("fumiha://notes")
}

private func loadWidgetUIImage(filename: String?) -> UIImage? {
    guard let url = WidgetSnapshotStore.imageURL(filename: filename),
          let data = try? Data(contentsOf: url) else { return nil }
    return UIImage(data: data)
}

private func relativeUpdatedLabel(ms: Int64) -> String {
    guard ms > 0 else { return "" }
    let date = Date(timeIntervalSince1970: TimeInterval(ms) / 1000.0)
    let formatter = RelativeDateTimeFormatter()
    formatter.unitsStyle = .short
    return formatter.localizedString(for: date, relativeTo: Date())
}

private func pageCountLabel(_ count: Int) -> String {
    if count == 1 {
        return String(localized: "1 page")
    }
    return String(format: NSLocalizedString("%lld pages", comment: ""), Int64(count))
}

private func notebookDetailLabel(_ notebook: WidgetNotebookItem) -> String {
    let rel = relativeUpdatedLabel(ms: notebook.updatedAtMs)
    return [pageCountLabel(notebook.pageCount), rel].filter { !$0.isEmpty }.joined(separator: " · ")
}

// MARK: - Shared Views

private struct CoverThumbView: View {
    let book: WidgetBookItem
    let width: CGFloat
    let height: CGFloat

    var body: some View {
        if let image = loadWidgetUIImage(filename: book.coverFilename) {
            Image(uiImage: image)
                .resizable()
                .aspectRatio(contentMode: .fit)
                .frame(width: width, height: height)
        } else {
            ZStack {
                Rectangle()
                    .fill(WidgetTheme.paperLift)
                    .overlay(Rectangle().stroke(WidgetTheme.ink, lineWidth: 1))
                Text(book.title)
                    .font(.system(size: 9, weight: .semibold, design: .serif))
                    .foregroundStyle(WidgetTheme.ink)
                    .multilineTextAlignment(.center)
                    .lineLimit(3)
                    .padding(4)
            }
            .frame(width: width, height: height)
        }
    }
}

private struct NotebookThumbView: View {
    let notebook: WidgetNotebookItem
    let width: CGFloat
    let height: CGFloat

    var body: some View {
        if let image = loadWidgetUIImage(filename: notebook.thumbFilename) {
            Image(uiImage: image)
                .resizable()
                .aspectRatio(contentMode: .fit)
                .frame(width: width, height: height)
        } else {
            Rectangle()
                .fill(Color.white)
                .overlay(Rectangle().stroke(WidgetTheme.ink, lineWidth: 1))
                .frame(width: width, height: height)
        }
    }
}

private struct WidgetSectionHeader: View {
    let title: String
    let destination: URL
    var trailingURL: URL? = nil
    var trailingSystemImage: String? = nil

    var body: some View {
        HStack(spacing: 6) {
            Link(destination: destination) {
                Text(title)
                    .font(.system(size: 13, weight: .bold, design: .serif))
                    .foregroundStyle(WidgetTheme.ink)
                    .lineLimit(1)
            }
            Spacer(minLength: 4)
            if let trailingURL, let trailingSystemImage {
                Link(destination: trailingURL) {
                    Image(systemName: trailingSystemImage)
                        .font(.system(size: 11, weight: .bold))
                        .foregroundStyle(WidgetTheme.ink)
                        .frame(width: 24, height: 24)
                        .overlay(Rectangle().stroke(WidgetTheme.ink, lineWidth: 1))
                }
            }
        }
    }
}

// MARK: - 1. Library Recent Books Widget

struct FumihaLibraryWidgetView: View {
    @Environment(\.widgetFamily) private var family
    let entry: FumihaWidgetEntry

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            WidgetSectionHeader(
                title: String(localized: "Library"),
                destination: fumihaURL("fumiha://library")
            )
            if entry.snapshot.books.isEmpty {
                Spacer()
                Link(destination: fumihaURL("fumiha://library")) {
                    Text(String(localized: "Add a book to begin reading."))
                        .font(.system(size: 12))
                        .foregroundStyle(WidgetTheme.inkSecondary)
                }
                Spacer()
            } else {
                switch family {
                case .systemSmall:
                    smallBody
                case .systemMedium:
                    mediumBody
                default:
                    largeBody
                }
            }
        }
        .padding(14)
        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
        .containerBackground(WidgetTheme.paper, for: .widget)
    }

    private var smallBody: some View {
        let book = entry.snapshot.books[0]
        return Link(destination: bookDeepLink(book.id)) {
            HStack(spacing: 8) {
                CoverThumbView(book: book, width: 52, height: 76)
                VStack(alignment: .leading, spacing: 4) {
                    Text(book.title)
                        .font(.system(size: 12, weight: .semibold, design: .serif))
                        .foregroundStyle(WidgetTheme.ink)
                        .lineLimit(4)
                        .minimumScaleFactor(0.85)
                    Spacer(minLength: 0)
                    Text(book.progress > 0 ? "%\(book.progress)" : book.format)
                        .font(.system(size: 10, weight: .medium))
                        .foregroundStyle(WidgetTheme.inkSecondary)
                }
            }
            .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .leading)
        }
    }

    private var mediumBody: some View {
        HStack(spacing: 10) {
            ForEach(Array(entry.snapshot.books.prefix(4))) { book in
                Link(destination: bookDeepLink(book.id)) {
                    VStack(alignment: .leading, spacing: 4) {
                        CoverThumbView(book: book, width: 54, height: 76)
                        Text(book.title)
                            .font(.system(size: 10, weight: .medium, design: .serif))
                            .foregroundStyle(WidgetTheme.ink)
                            .lineLimit(1)
                    }
                    .frame(maxWidth: .infinity, alignment: .leading)
                }
            }
        }
    }

    private var largeBody: some View {
        VStack(spacing: 8) {
            ForEach(Array(entry.snapshot.books.prefix(4))) { book in
                Link(destination: bookDeepLink(book.id)) {
                    HStack(spacing: 10) {
                        CoverThumbView(book: book, width: 38, height: 54)
                        VStack(alignment: .leading, spacing: 2) {
                            Text(book.title)
                                .font(.system(size: 13, weight: .semibold, design: .serif))
                                .foregroundStyle(WidgetTheme.ink)
                                .lineLimit(1)
                            let detail = [book.author, book.progress > 0 ? "%\(book.progress)" : book.format]
                                .filter { !$0.isEmpty }
                                .joined(separator: " · ")
                            Text(detail)
                                .font(.system(size: 11))
                                .foregroundStyle(WidgetTheme.inkSecondary)
                                .lineLimit(1)
                        }
                        Spacer(minLength: 0)
                    }
                }
                if book.id != entry.snapshot.books.prefix(4).last?.id {
                    Rectangle().fill(WidgetTheme.hairline).frame(height: 0.75)
                }
            }
            Spacer(minLength: 0)
        }
    }
}

struct FumihaLibraryWidget: Widget {
    let kind = "FumihaLibraryWidget"

    var body: some WidgetConfiguration {
        StaticConfiguration(kind: kind, provider: FumihaWidgetProvider()) { entry in
            FumihaLibraryWidgetView(entry: entry)
        }
        .configurationDisplayName("Library")
        .description("Jump back into your recently opened and added books.")
        .supportedFamilies([.systemSmall, .systemMedium, .systemLarge])
        // The cards keep their own margin; with the system\'s added to it a small one had room for half a word.
        .contentMarginsDisabled()
    }
}

// MARK: - 2. Notebooks Widget

struct FumihaNotebooksWidgetView: View {
    @Environment(\.widgetFamily) private var family
    let entry: FumihaWidgetEntry

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            WidgetSectionHeader(
                title: String(localized: "Notebooks"),
                destination: fumihaURL("fumiha://notes"),
                trailingURL: fumihaURL("fumiha://notes/new"),
                trailingSystemImage: "plus"
            )
            if entry.snapshot.notebooks.isEmpty {
                Spacer()
                Link(destination: fumihaURL("fumiha://notes/new")) {
                    Text(String(localized: "New notebook"))
                        .font(.system(size: 12, weight: .medium))
                        .foregroundStyle(WidgetTheme.ink)
                        .lineLimit(2)
                        .minimumScaleFactor(0.85)
                        .padding(.horizontal, 10)
                        .padding(.vertical, 6)
                        .overlay(Rectangle().stroke(WidgetTheme.ink, lineWidth: 1))
                }
                Spacer()
            } else if family == .systemMedium {
                HStack(spacing: 10) {
                    ForEach(Array(entry.snapshot.notebooks.prefix(3))) { nb in
                        Link(destination: notebookDeepLink(nb.id)) {
                            VStack(alignment: .leading, spacing: 4) {
                                NotebookThumbView(notebook: nb, width: 54, height: 74)
                                Text(nb.title)
                                    .font(.system(size: 10, weight: .medium, design: .serif))
                                    .foregroundStyle(WidgetTheme.ink)
                                    .lineLimit(1)
                            }
                            .frame(maxWidth: .infinity, alignment: .leading)
                        }
                    }
                }
            } else {
                let count = family == .systemSmall ? 1 : 4
                VStack(spacing: 8) {
                    ForEach(Array(entry.snapshot.notebooks.prefix(count))) { nb in
                        Link(destination: notebookDeepLink(nb.id)) {
                            HStack(spacing: 10) {
                                NotebookThumbView(notebook: nb, width: family == .systemSmall ? 46 : 38, height: family == .systemSmall ? 64 : 52)
                                VStack(alignment: .leading, spacing: 2) {
                                    Text(nb.title)
                                        .font(.system(size: family == .systemSmall ? 12 : 13, weight: .semibold, design: .serif))
                                        .foregroundStyle(WidgetTheme.ink)
                                        .lineLimit(family == .systemSmall ? 2 : 1)
                                        .minimumScaleFactor(0.85)
                                    Text(notebookDetailLabel(nb))
                                        .font(.system(size: 10))
                                        .foregroundStyle(WidgetTheme.inkSecondary)
                                        .lineLimit(1)
                                }
                                Spacer(minLength: 0)
                            }
                        }
                        if nb.id != entry.snapshot.notebooks.prefix(count).last?.id {
                            Rectangle().fill(WidgetTheme.hairline).frame(height: 0.75)
                        }
                    }
                    Spacer(minLength: 0)
                }
            }
        }
        .padding(14)
        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
        .containerBackground(WidgetTheme.paper, for: .widget)
    }
}

struct FumihaNotebooksWidget: Widget {
    let kind = "FumihaNotebooksWidget"

    var body: some WidgetConfiguration {
        StaticConfiguration(kind: kind, provider: FumihaWidgetProvider()) { entry in
            FumihaNotebooksWidgetView(entry: entry)
        }
        .configurationDisplayName("Notebooks")
        .description("Open your study notebooks or start a new page right away.")
        .supportedFamilies([.systemSmall, .systemMedium, .systemLarge])
        // The cards keep their own margin; with the system\'s added to it a small one had room for half a word.
        .contentMarginsDisabled()
    }
}

// MARK: - 3. Combined Library + Notebooks Desk Widget

struct FumihaDeskWidgetView: View {
    let entry: FumihaWidgetEntry

    var body: some View {
        VStack(alignment: .leading, spacing: 10) {
            WidgetSectionHeader(title: String(localized: "Library"), destination: fumihaURL("fumiha://library"))
            if entry.snapshot.books.isEmpty {
                Text(String(localized: "No books yet"))
                    .font(.system(size: 11))
                    .foregroundStyle(WidgetTheme.inkSecondary)
            } else {
                HStack(spacing: 10) {
                    ForEach(Array(entry.snapshot.books.prefix(4))) { book in
                        Link(destination: bookDeepLink(book.id)) {
                            VStack(alignment: .leading, spacing: 3) {
                                CoverThumbView(book: book, width: 58, height: 82)
                                Text(book.title)
                                    .font(.system(size: 10, weight: .medium, design: .serif))
                                    .foregroundStyle(WidgetTheme.ink)
                                    .lineLimit(1)
                            }
                            .frame(maxWidth: .infinity, alignment: .leading)
                        }
                    }
                }
            }

            Rectangle().fill(WidgetTheme.ink).frame(height: 1)

            WidgetSectionHeader(
                title: String(localized: "Notebooks"),
                destination: fumihaURL("fumiha://notes"),
                trailingURL: fumihaURL("fumiha://notes/new"),
                trailingSystemImage: "plus"
            )
            if entry.snapshot.notebooks.isEmpty {
                Text(String(localized: "No notebooks yet"))
                    .font(.system(size: 11))
                    .foregroundStyle(WidgetTheme.inkSecondary)
            } else {
                VStack(spacing: 6) {
                    ForEach(Array(entry.snapshot.notebooks.prefix(2))) { nb in
                        Link(destination: notebookDeepLink(nb.id)) {
                            HStack(spacing: 10) {
                                NotebookThumbView(notebook: nb, width: 32, height: 44)
                                VStack(alignment: .leading, spacing: 2) {
                                    Text(nb.title)
                                        .font(.system(size: 12, weight: .semibold, design: .serif))
                                        .foregroundStyle(WidgetTheme.ink)
                                        .lineLimit(1)
                                    Text(notebookDetailLabel(nb))
                                        .font(.system(size: 10))
                                        .foregroundStyle(WidgetTheme.inkSecondary)
                                        .lineLimit(1)
                                }
                                Spacer(minLength: 0)
                            }
                        }
                    }
                }
            }
            Spacer(minLength: 0)
        }
        .padding(14)
        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
        .containerBackground(WidgetTheme.paper, for: .widget)
    }
}

struct FumihaDeskWidget: Widget {
    let kind = "FumihaDeskWidget"

    var body: some WidgetConfiguration {
        StaticConfiguration(kind: kind, provider: FumihaWidgetProvider()) { entry in
            FumihaDeskWidgetView(entry: entry)
        }
        .configurationDisplayName("Library & Notebooks")
        .description("See your recent books and study notebooks at a glance.")
        .supportedFamilies([.systemLarge])
        // The cards keep their own margin; with the system\'s added to it a small one had room for half a word.
        .contentMarginsDisabled()
    }
}

@main
struct FumihaWidgetsBundle: WidgetBundle {
    var body: some Widget {
        FumihaLibraryWidget()
        FumihaNotebooksWidget()
        FumihaDeskWidget()
    }
}
