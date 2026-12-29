import Foundation

// Only explicitly chosen portable data. Never copy the app container, pairing or logs.
struct HouseholdArchive: Codable {
    var format = "Companion-Household-1"
    let library: RecipeLibrary?
    let shots: [RecordedShot]
    var care: CareHistory? = nil
    static let limit = 32 * 1024 * 1024

    enum Problem: LocalizedError {
        case invalid, tooLarge, changed, incomplete, rollback
        var errorDescription: String? {
            switch self {
            case .invalid: return "This file is damaged or uses an unsupported Companion format."
            case .tooLarge: return "The 32 MB transfer limit was exceeded. Try exporting recipes or shots separately."
            case .changed: return "Local data changed. Review the file again before importing."
            case .incomplete: return "Some journal files could not be read. Check your journal before transferring."
            case .rollback: return "Import stopped and Care history could not be restored. Keep the original backup and review local data before trying again."
            }
        }
    }

    func validate() throws {
        guard format == "Companion-Household-1", library != nil || !shots.isEmpty || care != nil,
              Set(shots.map(\.id)).count == shots.count else { throw Problem.invalid }
        try library?.validate()
        try care?.validate()
        for shot in shots {
            guard shot.source == .live, (1...1000).contains(shot.points.count),
                  (0...5).contains(shot.journalEntry.rating),
                  abs(shot.capturedAt.timeIntervalSince1970) < 100_000_000_000,
                  abs(shot.settledYield) < 100_000,
                  shot.points.allSatisfy({ (0...86_400).contains($0.time) && abs($0.weight) < 100_000 && abs($0.flow) < 100_000 }),
                  zip(shot.points, shot.points.dropFirst()).allSatisfy({ $0.time < $1.time }),
                  try JSONEncoder().encode(shot).count <= 1_048_576 else { throw Problem.invalid }
        }
    }

    func data() throws -> Data {
        try validate()
        let encoded = try JSONEncoder().encode(self)
        guard encoded.count <= Self.limit else { throw Problem.tooLarge }
        return encoded
    }

    static func read(_ data: Data) throws -> Self {
        guard data.count <= limit else { throw Problem.tooLarge }
        let archive = try JSONDecoder().decode(Self.self, from: data)
        try archive.validate()
        return archive
    }

    static func csv(_ shots: [RecordedShot]) -> Data {
        let date = ISO8601DateFormatter()
        var result = "id,date_utc,classification,rating,yield_g,time_s,grind_g,avg_g_s,peak_g_s,first_rise_s\r\n"
        func value(_ number: Double?) -> String { number.map { String($0) } ?? "" }
        for shot in shots where shot.source == .live {
            let stats = ExtractionStatistics(shot: shot)
            let fields = [shot.id.uuidString, date.string(from: shot.capturedAt),
                shot.journalEntry.classification.rawValue, String(shot.journalEntry.rating),
                value(shot.settledYield), value(shot.duration), value(shot.grind?.weight),
                value(stats.averageFlow), value(stats.peakFlow), value(stats.firstIncrease)]
            result += fields.joined(separator: ",") + "\r\n"
        }
        return Data(result.utf8)
    }
}

struct ImportPlan: Identifiable {
    let id = UUID()
    let prior: RecipeLibrary
    let proposed: RecipeLibrary
    let priorCare: CareHistory?
    let proposedCare: CareHistory?
    let additions: [RecordedShot]
    let oldIDs: Set<UUID>
    let fresh: Bool
    let summary: String

    init(_ archive: HouseholdArchive, local: RecipeLibrary, current: [RecordedShot], fresh: Bool, localCare: CareHistory? = nil) throws {
        try archive.validate()
        prior = local
        self.fresh = fresh
        let known = Set(current.map(\.id))
        oldIDs = known
        additions = archive.shots.filter { !known.contains($0.id) }
        var merged = local
        var descriptions = ["\(additions.count) new shots · \(archive.shots.count - additions.count) existing IDs skipped"]
        if let incoming = archive.library {
            if fresh && local == RecipeLibrary() {
                merged = incoming
                descriptions.append("Restore \(incoming.all.count) recipes, \(incoming.beans.count) beans and the saved target on this new library.")
            } else {
                var conflicts = 0
                var datedBags = 0
                var datedRecipes = 0
                var linked = [UUID:UUID]()
                for bag in incoming.beans {
                    if let match = merged.bean(bag.id) {
                        var comparable = bag
                        comparable.roastedOn = match.roastedOn
                        comparable.openedOn = match.openedOn
                        guard comparable == match else { conflicts += 1; continue }
                        linked[bag.id] = bag.id
                        var updated = match
                        updated.roastedOn = match.roastedOn ?? bag.roastedOn
                        updated.openedOn = match.openedOn ?? bag.openedOn
                        if updated != match && updated.datesValid {
                            merged = try merged.applying(.saveBean(updated))
                            datedBags += 1
                        }
                    } else {
                        do {
                            merged = try merged.applying(.saveBean(bag))
                            linked[bag.id] = bag.id
                        } catch RecipeLibrary.Failure.duplicateBean { conflicts += 1 }
                    }
                }
                for item in incoming.all {
                    if Recipe.examples.indices.contains(item.id) && !incoming.modified(item.id) { continue }
                    let details = incoming.details(item.id)
                    if let id = details.beanID, linked[id] == nil { conflicts += 1; continue }
                    if details.bagDates != nil, let match = merged.all.first(where: { $0 == item }) {
                        var withoutDates = details
                        withoutDates.bagDates = nil
                        if merged.details(match.id) == withoutDates {
                            merged = try merged.applying(.edit(match, details))
                            datedRecipes += 1
                            continue
                        }
                    }
                    let copy = Recipe(id: merged.nextID, name: item.name, dose: item.dose, yield: item.yield,
                                      temperature: item.temperature, duration: item.duration,
                                      earlySeconds: item.earlySeconds, lateSeconds: item.lateSeconds)
                    do { merged = try merged.applying(.edit(copy, details)) }
                    catch RecipeLibrary.Failure.duplicate { conflicts += 1 }
                }
                if !local.all.isEmpty { merged = try merged.applying(.select(local.selectedID)) }
                descriptions.append("\(merged.custom.count - local.custom.count) new recipes · \(merged.beans.count - local.beans.count) new beans · \(conflicts) matching or conflicting items skipped")
                if datedBags > 0 { descriptions.append("Filled missing dates on \(datedBags) saved bags.") }
                if datedRecipes > 0 { descriptions.append("Filled missing bag dates on \(datedRecipes) recipes.") }
            }
        }
        proposed = merged
        if let incoming = archive.care {
            guard let localCare else { throw HouseholdArchive.Problem.incomplete }
            let merged = try localCare.merging(incoming)
            let added = merged.entries.count - localCare.entries.count
            priorCare = localCare
            proposedCare = merged
            descriptions.append("\(added) new Care logs · \(incoming.entries.count - added) existing IDs skipped")
        } else {
            priorCare = nil
            proposedCare = nil
        }
        summary = descriptions.joined(separator: "\n") + "\nLocal values take priority. Deletions are never copied."
    }

    func commit(root: URL, current: [RecordedShot]) throws {
        let file = root.appendingPathComponent("recipes-v1.json")
        let directory = root.appendingPathComponent("live-shots-v1")
        let careFile = root.appendingPathComponent(CareHistory.filename)
        let fm = FileManager.default
        guard Set(current.map(\.id)) == oldIDs, fresh == !fm.fileExists(atPath: file.path),
              try RecipeLibrary.load(from: file) == prior else { throw HouseholdArchive.Problem.changed }
        if let priorCare, try CareHistory.load(from: careFile) != priorCare { throw HouseholdArchive.Problem.changed }
        try proposed.validate()
        try fm.createDirectory(at: directory, withIntermediateDirectories: true)
        var created: [URL] = []
        var previousCareData: Data?
        var changedCare = false
        do {
            for shot in additions {
                let url = directory.appendingPathComponent(shot.id.uuidString + ".json")
                let data = try JSONEncoder().encode(shot)
                try data.write(to: url, options: .withoutOverwriting)
                created.append(url)
                guard try Data(contentsOf: url) == data else { throw HouseholdArchive.Problem.invalid }
            }
            if let proposedCare, proposedCare != priorCare {
                if fm.fileExists(atPath: careFile.path) { previousCareData = try Data(contentsOf: careFile) }
                try proposedCare.save(to: careFile)
                changedCare = true
            }
            if proposed != prior {
                try JSONEncoder().encode(proposed).write(to: file, options: .atomic)
            }
        } catch {
            for url in created { try? fm.removeItem(at: url) }
            if changedCare {
                do {
                    if let previousCareData {
                        try previousCareData.write(to: careFile, options: [.atomic, .completeFileProtection])
                    } else {
                        try fm.removeItem(at: careFile)
                    }
                } catch { throw HouseholdArchive.Problem.rollback }
            }
            throw error
        }
    }
}
