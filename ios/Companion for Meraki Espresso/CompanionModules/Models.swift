import Foundation

nonisolated enum CompanionRelease {
    static var version: String? { Bundle.main.object(forInfoDictionaryKey: "CFBundleShortVersionString") as? String }
    static var build: String? { Bundle.main.object(forInfoDictionaryKey: "CFBundleVersion") as? String }
    static var label: String {
        guard let version else { return "Alpha" }
        return "Alpha \(version)" + (build.map { " (build \($0))" } ?? "")
    }
}

struct Recipe: Identifiable, Codable, Equatable {
    let id: Int
    var name: String
    var dose: Double
    var yield: Double
    var temperature: Int
    var duration: Double
    var earlySeconds: Int?
    var lateSeconds: Int?
    var minimum: Double { duration - Double(earlySeconds ?? 2) }
    var maximum: Double { duration + Double(lateSeconds ?? 2) }
    static let examples = [
        Recipe(id: 0, name: "House Espresso", dose: 18, yield: 36, temperature: 93, duration: 30),
        Recipe(id: 1, name: "Morning Espresso", dose: 18, yield: 40, temperature: 92, duration: 32),
        Recipe(id: 2, name: "Short Espresso", dose: 19, yield: 30, temperature: 94, duration: 27)
    ]
}

nonisolated struct Sample: Identifiable, Codable, Equatable {
    let time: Double
    let weight: Double
    let flow: Double
    var id: Double { time }
}

struct DemoShot: Identifiable, Codable {
    var id = UUID()
    var entry: JournalEntry? = nil
    let date: Date
    let recipe: Recipe
    let samples: [Sample]
    var yield: Double { samples.last?.weight ?? 0 }
    var duration: Double { samples.last?.time ?? 0 }
}

// Separate from the v1 simulated journal. A recorded group-flow event is
// not automatically asserted to be espresso; the owner can review it later.
enum ShotSource: String, Codable {
    case live, replay
}

enum ShotReview: String, Codable, CaseIterable, Hashable {
    case needsReview = "Needs review"
    case espresso = "Espresso"
    case notEspresso = "Not espresso"
}

struct RecordedPoint: Codable, Identifiable {
    let time: Double
    let weight: Double
    let flow: Double
    let brewBoiler: Double
    let groupHead: Double
    let steamBoiler: Double
    let waterRate: Double?
    let noWaterFlow: Bool
    var id: Double { time }

    init(point: Sample, reading: LiveReading) {
        time = point.time
        weight = point.weight
        flow = point.flow
        brewBoiler = reading.brewBoiler
        groupHead = reading.groupHead
        steamBoiler = reading.steamBoiler
        waterRate = reading.waterRate
        noWaterFlow = reading.noWaterFlow
    }
}

// A measured grinder-scale event, not proof of the dose transferred to the basket.
struct RecordedGrind: Codable {
    let id: UUID
    let weight: Double
    let duration: Double
    let secondsBeforeBrew: Double
}

struct RecordedShot: Identifiable, Codable {
    let id: UUID
    let source: ShotSource
    let capturedAt: Date
    let replayTitle: String?
    let points: [RecordedPoint]
    let settledYield: Double
    // Optional for backwards compatibility with Alpha 0.5.0 JSON.
    var grind: RecordedGrind? = nil
    var review: ShotReview = .needsReview
    var entry: JournalEntry? = nil
    var measuredRatio: Double? {
        guard let grind, grind.weight > 0 else { return nil }
        return settledYield / grind.weight
    }
    var duration: Double { points.last?.time ?? 0 }
}

enum PlotMode: String, CaseIterable, Identifiable {
    case weight = "Weight", flow = "Cup flow"
    var id: String { rawValue }
}

