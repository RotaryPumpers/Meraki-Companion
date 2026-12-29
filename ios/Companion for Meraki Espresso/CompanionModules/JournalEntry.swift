import Foundation

enum ShotClassification: String, Codable, CaseIterable {
    case needsReview = "Needs review"
    case espresso = "Espresso"
    case failed = "Failed shot"
    case dialIn = "Dial-in"
    case flush = "Flush"
    case notEspresso = "Not espresso"

    var review: ShotReview {
        switch self {
        case .needsReview: return .needsReview
        case .espresso, .failed, .dialIn: return .espresso
        case .flush, .notEspresso: return .notEspresso
        }
    }
}

struct JournalEntry: Codable, Equatable {
    var title = ""
    var coffee = ""
    var setting = ""
    var dose: Double?
    var classification: ShotClassification = .needsReview
    var rating = 0
    var notes = ""

    var summary: String {
        classification.rawValue + ((1...5).contains(rating) ? " · " + String(repeating: "★", count: rating) : "")
    }

    static func parseDose(_ text: String) -> Double? {
        let value = text.trimmingCharacters(in: .whitespacesAndNewlines).replacingOccurrences(of: ",", with: ".")
        guard value.allSatisfy({ $0.isNumber || $0 == "." }),
              let grams = Double(value), (0.1...100).contains(grams) else { return nil }
        return grams
    }
}

extension RecordedShot {
    var journalEntry: JournalEntry {
        entry ?? JournalEntry(classification: ShotClassification(rawValue: review.rawValue) ?? .needsReview)
    }
}

extension DemoShot {
    static func edit(_ shots: inout [DemoShot], id: UUID, entry: JournalEntry, url: URL) throws {
        guard let index = shots.firstIndex(where: { $0.id == id }) else { throw CocoaError(.fileNoSuchFile) }
        var updated = shots
        updated[index].entry = entry
        try JSONEncoder().encode(updated).write(to: url, options: .atomic)
        shots = updated
    }
}
