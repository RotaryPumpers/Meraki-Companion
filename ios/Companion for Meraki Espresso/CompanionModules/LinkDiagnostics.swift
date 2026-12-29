import Foundation

nonisolated struct LinkEvent: Codable, Identifiable {
    let id: UUID
    let date: Date
    let session: UUID
    let message: String
    let readings: Int
    let activity: String?
    let secondsSinceReading: Double?
}

nonisolated struct RetryPolicy {
    private(set) var attempt = 0
    private var established = false

    mutating func accepted(_ count: Int) {
        established = true
        if count >= 30 { attempt = 0 }
    }

    mutating func next(transient: Bool) -> Int? {
        guard transient, established, attempt < 3 else { return nil }
        defer { attempt += 1 }
        return [2, 5, 10][attempt]
    }
}

// One segment series per authenticated session. A new connection never truncates
// a previous trace, including either of the two pre-0.5.7 diagnostic files.
nonisolated struct LinkDiagnostics {
    let base: URL
    var folder: URL { base.appendingPathComponent("LinkHistory-v1", isDirectory: true) }
    var eventsURL: URL { folder.appendingPathComponent("events.json") }

    static func local() throws -> Self {
        Self(base: try FileManager.default.url(for: .applicationSupportDirectory,
              in: .userDomainMask, appropriateFor: nil, create: true))
    }

    func prepare() throws {
        try FileManager.default.createDirectory(at: folder, withIntermediateDirectories: true)
    }

    func events() throws -> [LinkEvent] {
        guard FileManager.default.fileExists(atPath: eventsURL.path) else { return [] }
        return try JSONDecoder().decode([LinkEvent].self, from: Data(contentsOf: eventsURL))
    }

    func append(_ event: LinkEvent) throws {
        try prepare()
        var list = try events()
        list.append(event)
        try JSONEncoder().encode(Array(list.suffix(300))).write(to: eventsURL, options: .atomic)
    }

    func segments() throws -> [URL] {
        try prepare()
        return try FileManager.default.contentsOfDirectory(at: folder, includingPropertiesForKeys: nil)
            .filter { $0.pathExtension == "ndjson" && Int($0.deletingPathExtension().lastPathComponent) != nil }
            .sorted { $0.lastPathComponent < $1.lastPathComponent }
    }

    func openSegment() throws -> FileHandle {
        let files = try segments()
        let last = files.last.flatMap { Int($0.deletingPathExtension().lastPathComponent) } ?? 0
        let url = folder.appendingPathComponent(String(format: "%016ld.ndjson", last + 1))
        try Data().write(to: url, options: .withoutOverwriting)
        try FileManager.default.setAttributes([.posixPermissions: 0o600], ofItemAtPath: url.path)
        let handle = try FileHandle(forWritingTo: url)
        for old in files.dropLast(23) { try FileManager.default.removeItem(at: old) }
        return handle
    }
}

nonisolated struct RecoveredTrace: Codable, Identifiable {
    let id: UUID
    let date: Date
    let activity: String
    let reason: String
    let points: [Sample]
}

// Rebuild from acknowledged readings after a disconnect or app restart.
// Never merge across a gap, session reset, or a missing start.
nonisolated struct TraceReader {
    var traces: [RecoveredTrace] = []
    private var previous: LiveReading?
    private var first: LiveReading?
    private var points: [Sample] = []
    private var missingStart = false

    mutating func consume(_ r: LiveReading) {
        if let p = previous, r.sequence != p.sequence + 1 ||
            r.uptimeSeconds <= p.uptimeSeconds || r.uptimeSeconds - p.uptimeSeconds > 3.5 {
            boundary("Reading gap or new session")
        }
        if let start = first, start.activity != r.activity {
            if r.activity != "Idle" { boundary("Activity changed") }
            else if missingStart { boundary("Start missing") }
            else { clear() }
        }
        defer { previous = r }
        guard r.activity == "Grinding" || r.activity == "Brew / group flow" else { return }
        if first == nil {
            missingStart = previous?.activity != "Idle"
            first = r
        }
        let t = r.uptimeSeconds - (first?.uptimeSeconds ?? r.uptimeSeconds)
        let weight = r.activity == "Grinding" ? r.grindWeight : r.cupWeight
        let flow = points.last.map { max(0, (weight - $0.weight) / (t - $0.time)) } ?? 0
        points.append(Sample(time: t, weight: weight, flow: flow))
    }

    private mutating func clear() {
        first = nil
        points = []
        previous = nil
    }

    mutating func boundary(_ reason: String = "End of available readings") {
        if let first {
            traces.append(RecoveredTrace(id: UUID(), date: first.receivedAt,
                activity: first.activity, reason: reason, points: points))
        }
        clear()
    }
}

nonisolated struct DiagnosticSnapshot {
    let events: [LinkEvent]
    let traces: [RecoveredTrace]
    let readings: [[LiveReading]]
    let skipped: Int
    let timings: [SampleTiming]
    let stalls: [DeliveryStall]

    init(store: LinkDiagnostics) throws {
        events = try store.events()
        var reader = TraceReader()
        var batches = [[LiveReading]]()
        var timingRows = [SampleTiming]()
        var bad = 0
        let legacy = ["previous", "v1"].map {
            store.base.appendingPathComponent("secure-link-diagnostic-\($0).ndjson")
        }
        let decoder = JSONDecoder()
        let activities = ["Cleaning","Grinding","Brew / group flow","Hot water","Steaming","Sleeping","Idle"]
        for url in legacy + (try store.segments()) {
            guard FileManager.default.fileExists(atPath: url.path) else { continue }
            if legacy.contains(url) { reader.boundary() }
            var batch = [LiveReading]()
            for line in try Data(contentsOf: url).split(separator: 10) {
                let bytes = Data(line)
                if let row = try? decoder.decode(SampleTiming.self, from: bytes) {
                    timingRows.append(row)
                    continue
                }
                guard let r = try? decoder.decode(LiveReading.self, from: bytes),
                      activities.contains(r.activity), r.sequence >= 0, r.sequence < Int.max else {
                    bad += 1
                    reader.boundary("Unreadable sample")
                    continue
                }
                reader.consume(r)
                batch.append(r)
            }
            if !batch.isEmpty { batches.append(batch) }
            if legacy.contains(url) { reader.boundary() }
        }
        reader.boundary()
        readings = batches
        traces = reader.traces
        timings = timingRows
        stalls = DeliveryStall.detect(timingRows)
        skipped = bad
    }
}
