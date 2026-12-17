import Foundation
#if canImport(WidgetKit)
import WidgetKit
#endif

struct WatchReaderState: Codable, Sendable, Equatable {
    let inReader: Bool
    let title: String
    let page: Int
    let pages: Int
    let progress: Int
    let canPrev: Bool
    let canNext: Bool
    let todayMinutes: Int
    let todayPages: Int
    let dailyGoalMinutes: Int
    let weekMinutes: Int
    let streakDays: Int
    let updatedAt: TimeInterval

    static let defaultDailyGoalMinutes = 30

    static let empty = WatchReaderState(
        inReader: false,
        title: "",
        page: 1,
        pages: 0,
        progress: 0,
        canPrev: false,
        canNext: false,
        todayMinutes: 0,
        todayPages: 0,
        dailyGoalMinutes: defaultDailyGoalMinutes,
        weekMinutes: 0,
        streakDays: 0,
        updatedAt: 0
    )

    func effectiveToday(now: Date = Date(), calendar: Calendar = .current) -> (minutes: Int, pages: Int) {
        if updatedAt > 0 && !calendar.isDate(Date(timeIntervalSince1970: updatedAt), inSameDayAs: now) {
            return (0, 0)
        }
        return (max(0, todayMinutes), max(0, todayPages))
    }

    func goalFraction(now: Date = Date(), calendar: Calendar = .current) -> Double {
        let today = effectiveToday(now: now, calendar: calendar)
        return min(1.0, max(0.0, Double(today.minutes) / Double(max(1, dailyGoalMinutes))))
    }

    func goalPercent(now: Date = Date(), calendar: Calendar = .current) -> Int {
        Int((goalFraction(now: now, calendar: calendar) * 100.0).rounded())
    }

    func withDailyGoal(_ minutes: Int) -> WatchReaderState {
        let clamped = min(240, max(5, minutes))
        return WatchReaderState(
            inReader: inReader,
            title: title,
            page: page,
            pages: pages,
            progress: progress,
            canPrev: canPrev,
            canNext: canNext,
            todayMinutes: todayMinutes,
            todayPages: todayPages,
            dailyGoalMinutes: clamped,
            weekMinutes: weekMinutes,
            streakDays: streakDays,
            updatedAt: updatedAt
        )
    }

    nonisolated static func parse(from dictionary: [String: Any]) -> WatchReaderState? {
        guard dictionary["inReader"] != nil || dictionary["todayMinutes"] != nil else { return nil }
        let inReader = (dictionary["inReader"] as? Bool) ?? false
        let title = (dictionary["title"] as? String) ?? ""
        let page = (dictionary["page"] as? NSNumber)?.intValue ?? 1
        let pages = (dictionary["pages"] as? NSNumber)?.intValue ?? 0
        let progress = (dictionary["progress"] as? NSNumber)?.intValue ?? 0
        let canPrev = (dictionary["canPrev"] as? Bool) ?? (inReader && page > 1)
        let canNext = (dictionary["canNext"] as? Bool) ?? (inReader && (pages <= 0 || page < pages))
        let todayMinutes = max(0, (dictionary["todayMinutes"] as? NSNumber)?.intValue ?? 0)
        let todayPages = max(0, (dictionary["todayPages"] as? NSNumber)?.intValue ?? 0)
        let rawGoal = (dictionary["dailyGoalMinutes"] as? NSNumber)?.intValue ?? defaultDailyGoalMinutes
        let dailyGoalMinutes = min(240, max(5, rawGoal > 0 ? rawGoal : defaultDailyGoalMinutes))
        let weekMinutes = max(0, (dictionary["weekMinutes"] as? NSNumber)?.intValue ?? 0)
        let streakDays = max(0, (dictionary["streakDays"] as? NSNumber)?.intValue ?? 0)
        let updatedAt = (dictionary["updatedAt"] as? NSNumber)?.doubleValue ?? Date().timeIntervalSince1970
        return WatchReaderState(
            inReader: inReader,
            title: title,
            page: page,
            pages: pages,
            progress: progress,
            canPrev: canPrev,
            canNext: canNext,
            todayMinutes: todayMinutes,
            todayPages: todayPages,
            dailyGoalMinutes: dailyGoalMinutes,
            weekMinutes: weekMinutes,
            streakDays: streakDays,
            updatedAt: updatedAt
        )
    }
}

enum WatchStatsStore {
    static let appGroupID = "group.io.github.zaryob.fumiha"
    private static let stateKey = "fumiha.watch.state.v1"
    private static let goalKey = "fumiha.watch.dailyGoalMinutes.v1"

    static func defaults() -> UserDefaults {
        UserDefaults(suiteName: appGroupID) ?? .standard
    }

    static func savedDailyGoalMinutes() -> Int {
        let val = defaults().integer(forKey: goalKey)
        if val <= 0 { return WatchReaderState.defaultDailyGoalMinutes }
        return min(240, max(5, val))
    }

    static func loadState() -> WatchReaderState {
        let prefs = defaults()
        if let data = prefs.data(forKey: stateKey),
           let decoded = try? JSONDecoder().decode(WatchReaderState.self, from: data) {
            return decoded
        }
        return WatchReaderState.empty.withDailyGoal(savedDailyGoalMinutes())
    }

    static func saveState(_ state: WatchReaderState, reloadWidgets: Bool = true) {
        let prefs = defaults()
        let clampedGoal = min(240, max(5, state.dailyGoalMinutes))
        prefs.set(clampedGoal, forKey: goalKey)
        if let data = try? JSONEncoder().encode(state.withDailyGoal(clampedGoal)) {
            prefs.set(data, forKey: stateKey)
        }
        if reloadWidgets {
            #if canImport(WidgetKit)
            WidgetCenter.shared.reloadAllTimelines()
            #endif
        }
    }

    @discardableResult
    static func saveDailyGoalMinutes(_ minutes: Int) -> WatchReaderState {
        let clamped = min(240, max(5, minutes))
        let updated = loadState().withDailyGoal(clamped)
        saveState(updated, reloadWidgets: true)
        return updated
    }
}
