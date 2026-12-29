import Foundation

// Local, sanitized recorder frames. The replay file is explicitly supplied by
// the owner; no network, credentials, ACKs or live diagnostic logs. Test records stay separate.
struct ReplayArchive: Decodable {
    let format: String
    let sessions: [ReplaySession]

    static func load() throws -> ReplayArchive {
        let directory = try FileManager.default.url(for: .applicationSupportDirectory,
                                                     in: .userDomainMask, appropriateFor: nil, create: false)
        let url = directory.appendingPathComponent("replay-fixtures-v1.json")
        let attributes = try FileManager.default.attributesOfItem(atPath: url.path)
        guard let size = attributes[.size] as? NSNumber,
              size.intValue > 0, size.intValue <= 4 * 1024 * 1024 else {
            throw CocoaError(.fileReadCorruptFile)
        }
        let archive = try JSONDecoder().decode(ReplayArchive.self, from: Data(contentsOf: url))
        let ids = Set(archive.sessions.map { $0.id })
        guard archive.format == "meraki-offline-replay-v1",
              !archive.sessions.isEmpty, archive.sessions.count <= 20,
              ids.count == archive.sessions.count,
              archive.sessions.allSatisfy({ $0.valid }) else {
            throw CocoaError(.fileReadCorruptFile)
        }
        return archive
    }
}

struct ReplaySession: Decodable, Identifiable {
    let id: String
    let title: String
    let frames: [LinkFrame]
    var duration: Double { Double(frames.last?.uptime_ns ?? 0) / 1_000_000_000 }

    var valid: Bool {
        guard !frames.isEmpty, frames.count <= 5000, frames[0].uptime_ns == 0,
              duration <= 1800, !title.isEmpty, title.count <= 100 else { return false }
        var previous: Int64?
        for (index, frame) in frames.enumerated() {
            guard frame.valid(expected: index, previous: previous) else { return false }
            previous = frame.uptime_ns
        }
        return true
    }
}

