import Foundation

// Durations use monotonic time. Wall time is only for matching events in exports.
nonisolated struct LinkInstant {
    let wall: Date
    let tick: UInt64

    init(wall: Date = Date(), tick: UInt64 = DispatchTime.now().uptimeNanoseconds) {
        self.wall = wall
        self.tick = tick
    }

    func elapsed(to end: UInt64 = DispatchTime.now().uptimeNanoseconds) -> Double {
        Double(end >= tick ? end - tick : 0) / 1_000_000
    }
}

nonisolated struct SampleTiming: Codable {
    let session: UUID
    let sequence: Int
    let receivedAt: Date
    let sourceUptimeMs: Double
    let sourceGapMs: Double
    let sourceReadMs: Double
    let delivery_queue_ns: Int64?
    let previous_ack_wait_ns: Int64?
    let arrivalGapMs: Double?
    let excessGapMs: Double?
    let receiveWaitMs: Double
    let callbackToDecodeMs: Double
    let buffered: Bool
    var writeMs: Double?
    var syncMs: Double?
    var rotated = false
    var receiptToAckMs: Double?
    var ackCompletionMs: Double?
    var ackSucceeded: Bool?

    init(session: UUID, frame: LinkFrame, arrival: LinkInstant, previous: LinkInstant?,
         waitMs: Double, decodeTick: UInt64, buffered: Bool) {
        self.session = session
        sequence = frame.seq
        receivedAt = arrival.wall
        sourceUptimeMs = Double(frame.uptime_ns) / 1e6
        sourceGapMs = Double(frame.gap_ns) / 1e6
        delivery_queue_ns = frame.delivery_queue_ns
        previous_ack_wait_ns = frame.previous_ack_wait_ns
        sourceReadMs = Double(frame.read_duration_ns) / 1e6
        let gap = previous?.elapsed(to: arrival.tick)
        arrivalGapMs = gap
        let source = sourceGapMs
        excessGapMs = gap.map { $0 - source }
        receiveWaitMs = waitMs
        callbackToDecodeMs = arrival.elapsed(to: decodeTick)
        self.buffered = buffered
    }
}

// The next durable sample carries the previous ACK result. This avoids
// introducing a second synchronous disk flush into the live protocol.
nonisolated struct TimingLog {
    static let liveTimeout = 10
    private var previous: LinkInstant?
    private var pending: SampleTiming?
    private var arrival: LinkInstant?
    private var sent: LinkInstant?
    private var waitMs = 0.0
    private var buffered = false

    mutating func received(at instant: LinkInstant, request: LinkInstant) {
        arrival = instant
        waitMs = request.elapsed(to: instant.tick)
        buffered = false
    }

    mutating func consumedMetadata() { buffered = true }

    mutating func begin(_ frame: LinkFrame, session: UUID, decodeTick: UInt64) -> SampleTiming {
        let instant = arrival ?? LinkInstant()
        let row = SampleTiming(session: session, frame: frame, arrival: instant,
            previous: previous, waitMs: buffered ? 0 : waitMs, decodeTick: decodeTick, buffered: buffered)
        previous = instant
        buffered = true
        return row
    }

    mutating func stored(_ row: SampleTiming) {
        pending = row
        sent = nil
    }

    mutating func sending(at now: LinkInstant = LinkInstant()) {
        sent = now
        pending?.receiptToAckMs = previous?.elapsed(to: now.tick)
    }

    mutating func completed(at tick: UInt64, success: Bool) {
        pending?.ackCompletionMs = sent?.elapsed(to: tick)
        pending?.ackSucceeded = success
    }

    func line() throws -> Data {
        guard let pending else { return Data() }
        var line = try JSONEncoder().encode(pending)
        line.append(10)
        return line
    }
}

nonisolated struct DeliveryStall: Codable {
    let session: UUID
    let sequence: Int
    let receivedAt: Date
    let arrivalGapMs: Double
    let sourceGapMs: Double
    let excessGapMs: Double
    let sincePreviousStallMs: Double?
    let near38Seconds: Bool

    static func detect(_ rows: [SampleTiming]) -> [Self] {
        var result = [Self]()
        var recent = [Double]()
        var session: UUID?
        for row in rows {
            if session != row.session {
                recent.removeAll()
                session = row.session
            }
            guard let gap = row.arrivalGapMs, let excess = row.excessGapMs, excess >= 1000 else { continue }
            let time = row.sourceUptimeMs
            let interval = recent.last.map { time - $0 }
            recent.removeAll { time - $0 > 39_000 }
            let match = recent.contains { abs(time - $0 - 38_000) <= 1000 }
            result.append(Self(session: row.session, sequence: row.sequence, receivedAt: row.receivedAt,
                arrivalGapMs: gap, sourceGapMs: row.sourceGapMs, excessGapMs: excess,
                sincePreviousStallMs: interval, near38Seconds: match))
            recent.append(time)
        }
        return result
    }
}
