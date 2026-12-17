import SwiftUI
import WidgetKit

struct FumihaWatchWidgetEntry: TimelineEntry {
    let date: Date
    let state: WatchReaderState
}

struct FumihaWatchTimelineProvider: TimelineProvider {
    func placeholder(in context: Context) -> FumihaWatchWidgetEntry {
        FumihaWatchWidgetEntry(date: Date(), state: Self.sampleState)
    }

    func getSnapshot(in context: Context, completion: @escaping (FumihaWatchWidgetEntry) -> Void) {
        let loaded = WatchStatsStore.loadState()
        let resolved = (context.isPreview && loaded.updatedAt == 0) ? Self.sampleState : loaded
        completion(FumihaWatchWidgetEntry(date: Date(), state: resolved))
    }

    func getTimeline(in context: Context, completion: @escaping (Timeline<FumihaWatchWidgetEntry>) -> Void) {
        let now = Date()
        let loaded = WatchStatsStore.loadState()
        let thirtyMin = Calendar.current.date(byAdding: .minute, value: 30, to: now) ?? now.addingTimeInterval(1800)
        let tomorrowStart = Calendar.current.nextDate(
            after: now,
            matching: DateComponents(hour: 0, minute: 0, second: 5),
            matchingPolicy: .nextTime
        ) ?? thirtyMin
        let nextRefresh = min(thirtyMin, tomorrowStart)
        completion(Timeline(entries: [FumihaWatchWidgetEntry(date: now, state: loaded)], policy: .after(nextRefresh)))
    }

    private static let sampleState = WatchReaderState(
        inReader: true,
        title: "Saatleri Ayarlama Enstitüsü",
        page: 42,
        pages: 280,
        progress: 15,
        canPrev: true,
        canNext: true,
        todayMinutes: 18,
        todayPages: 14,
        dailyGoalMinutes: 30,
        weekMinutes: 145,
        streakDays: 4,
        updatedAt: Date().timeIntervalSince1970
    )
}

struct FumihaWatchReadingWidgetView: View {
    @Environment(\.widgetFamily) private var family
    let entry: FumihaWatchWidgetEntry

    var body: some View {
        let today = entry.state.effectiveToday(now: entry.date)
        let fraction = entry.state.goalFraction(now: entry.date)
        let percent = entry.state.goalPercent(now: entry.date)
        let minUnit = String(localized: "m")
        let pageUnit = String(localized: "p.")

        Group {
            switch family {
            case .accessoryCircular:
                Gauge(value: fraction) {
                    Image(systemName: "book.closed")
                } currentValueLabel: {
                    Text("\(today.minutes)")
                        .font(.system(.title3, design: .rounded).bold())
                }
                .gaugeStyle(.accessoryCircular)
                .widgetLabel {
                    Text("\(today.minutes)/\(entry.state.dailyGoalMinutes)\(minUnit)")
                }

            case .accessoryRectangular:
                VStack(alignment: .leading, spacing: 4) {
                    HStack(spacing: 4) {
                        Image(systemName: "book.closed")
                            .font(.caption2)
                        Text(entry.state.title.isEmpty ? "Fumiha" : entry.state.title)
                            .font(.caption.weight(.semibold))
                            .lineLimit(1)
                        Spacer(minLength: 2)
                        Text("\(percent)%")
                            .font(.system(.caption2, design: .monospaced).bold())
                    }

                    Gauge(value: fraction) {
                        EmptyView()
                    }
                    .gaugeStyle(.accessoryLinear)

                    HStack(spacing: 4) {
                        Text("\(today.minutes)/\(entry.state.dailyGoalMinutes) \(minUnit) · \(today.pages) \(pageUnit)")
                            .font(.system(.caption2, design: .monospaced))
                            .lineLimit(1)
                        Spacer(minLength: 2)
                        if entry.state.pages > 0 {
                            Text("\(entry.state.page)/\(entry.state.pages)")
                                .font(.system(.caption2, design: .monospaced))
                                .foregroundStyle(.secondary)
                                .lineLimit(1)
                        }
                    }
                }
                .frame(maxWidth: .infinity, alignment: .leading)

            case .accessoryCorner:
                Text("\(today.minutes)\(minUnit)")
                    .font(.system(.title3, design: .rounded).bold())
                    .widgetCurvesContent()
                    .widgetLabel {
                        Gauge(value: fraction) {
                            Text("\(today.pages)\(pageUnit)")
                        }
                    }

            case .accessoryInline:
                Label(
                    "\(today.minutes)/\(entry.state.dailyGoalMinutes) \(minUnit) · \(today.pages) \(pageUnit)",
                    systemImage: "book.closed"
                )

            @unknown default:
                Text("\(today.minutes)/\(entry.state.dailyGoalMinutes) \(minUnit)")
            }
        }
        .containerBackground(.fill.tertiary, for: .widget)
    }
}

struct FumihaWatchReadingWidget: Widget {
    let kind = "FumihaWatchReadingWidget"

    var body: some WidgetConfiguration {
        StaticConfiguration(kind: kind, provider: FumihaWatchTimelineProvider()) { entry in
            FumihaWatchReadingWidgetView(entry: entry)
        }
        .configurationDisplayName("Reading Goal")
        .description("Track today's reading minutes, daily goal, and pages on your Watch.")
        .supportedFamilies([.accessoryCircular, .accessoryRectangular, .accessoryCorner, .accessoryInline])
    }
}

@main
struct FumihaWatchWidgetsBundle: WidgetBundle {
    var body: some Widget {
        FumihaWatchReadingWidget()
    }
}
