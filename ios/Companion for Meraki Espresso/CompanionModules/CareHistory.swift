import Foundation
import Combine

enum CareJob: String, CaseIterable, Codable, Identifiable {
    case backflush, water, steamWand, grinder, descale

    var id: Self { self }
    var title: String {
        switch self {
        case .backflush: return "Backflush"
        case .water: return "New water batch"
        case .steamWand: return "Steam wand soak"
        case .grinder: return "Clean the grinder"
        case .descale: return "Descale"
        }
    }
    var icon: String {
        switch self {
        case .backflush: return "drop.triangle"
        case .water: return "drop"
        case .steamWand: return "sparkles"
        case .grinder: return "gearshape"
        case .descale: return "water.waves"
        }
    }
    var reminderDays: Int? {
        switch self {
        case .backflush, .water: return 30
        case .steamWand: return 7
        case .grinder: return 14
        case .descale: return nil
        }
    }
}

struct CareLog: Identifiable, Codable, Equatable {
    var id = UUID()
    var job: CareJob
    var date: Date
    var note: String = ""

    func validate() throws {
        guard note.count <= 120, date.timeIntervalSinceReferenceDate.isFinite,
              abs(date.timeIntervalSinceReferenceDate) < 100_000_000_000 else {
            throw HouseholdArchive.Problem.invalid
        }
    }
}

struct CareHistory: Codable, Equatable {
    var entries: [CareLog] = []
    static let filename = "care-history-v1.json"
    static let limit = 8 * 1024 * 1024

    struct Reminder {
        let text: String
        let isDue: Bool
    }

    func history(for job: CareJob) -> [CareLog] {
        entries.filter { $0.job == job }.sorted { $0.date > $1.date }
    }

    func reminder(for job: CareJob, shotDates: [Date], now: Date = Date()) -> Reminder {
        guard let last = history(for: job).first(where: { $0.date <= now }) else {
            return Reminder(text: "Not logged yet", isDue: false)
        }
        guard let interval = job.reminderDays else {
            return Reminder(text: "Last logged \(last.date.formatted(date: .abbreviated, time: .omitted))", isDue: false)
        }
        let remaining = interval - Int(now.timeIntervalSince(last.date) / 86_400)
        if job == .backflush {
            let shots = 60 - shotDates.lazy.filter { $0 > last.date && $0 <= now }.count
            if shots <= 0 || remaining <= 0 { return Reminder(text: "Due now", isDue: true) }
            return Reminder(text: "\(remaining) days or \(shots) shots left", isDue: false)
        }
        if remaining <= 0 { return Reminder(text: "Due now", isDue: true) }
        return Reminder(text: remaining == 1 ? "Due in 1 day" : "Due in \(remaining) days", isDue: false)
    }

    func validate() throws {
        guard entries.count <= 10_000, Set(entries.map(\.id)).count == entries.count else {
            throw HouseholdArchive.Problem.invalid
        }
        for event in entries { try event.validate() }
    }

    func merging(_ other: Self) throws -> Self {
        try other.validate()
        let known = Set(entries.map(\.id))
        let merged = Self(entries: entries + other.entries.filter { !known.contains($0.id) })
        try merged.validate()
        return merged
    }

    static func location() throws -> URL {
        try RecipeLibrary.location().deletingLastPathComponent().appendingPathComponent(filename)
    }

    static func load(from url: URL) throws -> Self {
        let data: Data
        do {
            let handle = try FileHandle(forReadingFrom: url)
            defer { try? handle.close() }
            data = try handle.read(upToCount: limit + 1) ?? Data()
        } catch let error as CocoaError where error.code == .fileNoSuchFile || error.code == .fileReadNoSuchFile {
            return Self()
        }
        guard data.count <= limit else { throw HouseholdArchive.Problem.tooLarge }
        let history = try JSONDecoder().decode(Self.self, from: data)
        try history.validate()
        return history
    }

    func save(to url: URL) throws {
        try validate()
        let data = try JSONEncoder().encode(self)
        guard data.count <= Self.limit else { throw HouseholdArchive.Problem.tooLarge }
        try data.write(to: url, options: [.atomic, .completeFileProtection])
    }
}

@MainActor final class CareJournal: ObservableObject {
    @Published private(set) var history = CareHistory()
    @Published private(set) var ready = false
    @Published private(set) var error: String?

    func load() {
        guard !ready else { return }
        do {
            history = try CareHistory.load(from: CareHistory.location())
            ready = true
            error = nil
        } catch {
            self.error = "Care history could not be read. Check the device’s storage and try again."
        }
    }

    func save(_ log: CareLog, replacing original: CareLog?) throws {
        guard log.date <= Date() else { throw HouseholdArchive.Problem.invalid }
        var updated = history
        if let original {
            guard original.id == log.id, let index = updated.entries.firstIndex(of: original) else {
                throw HouseholdArchive.Problem.changed
            }
            updated.entries[index] = log
        } else {
            updated.entries.append(log)
        }
        try commit(updated)
    }

    func remove(_ original: CareLog) throws {
        var updated = history
        guard let index = updated.entries.firstIndex(of: original) else { throw HouseholdArchive.Problem.changed }
        updated.entries.remove(at: index)
        try commit(updated)
    }

    func didImport(_ imported: CareHistory) {
        history = imported
    }

    private func commit(_ updated: CareHistory) throws {
        let url = try CareHistory.location()
        guard ready, try CareHistory.load(from: url) == history else { throw HouseholdArchive.Problem.changed }
        try updated.save(to: url)
        history = updated
    }
}
