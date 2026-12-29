import Foundation

// Kept in memory only, scoped to one uninterrupted live/replay session.
struct GrindCandidate {
    let id = UUID()
    var weight: Double
    let duration: Double
    let completedNS: Int64

    func match(at uptime: Int64) -> RecordedGrind? {
        let delay = Double(uptime - completedNS) / 1_000_000_000
        guard (0...300).contains(delay) else { return nil }
        return RecordedGrind(id: id, weight: weight, duration: duration, secondsBeforeBrew: delay)
    }
}

extension SecureLinkSession {
    func updateGrindCandidate(_ frame: LinkFrame, reading: LiveReading,
                                      wasGrinding: Bool, wasSettling: Bool) {
        // Never carry a dose across a telemetry gap, sleep, cleaning or a new grind.
        if frame.gap_ns == 0 || frame.gap_ns > 3_500_000_000 ||
            reading.activity == "Cleaning" || reading.activity == "Sleeping" ||
            frame.registers[33] & 0x40 != 0 {
            grindCandidate = nil
            return
        }
        if let candidate = grindCandidate,
           candidate.match(at: frame.uptime_ns) == nil {
            grindCandidate = nil
        }
        if wasGrinding && !grindPreview.capturing &&
            reading.activity == "Idle" && grindPreview.status == "Ended · not saved" {
            let points = grindPreview.points
            // Require a tared scale and a continuous, plausible completed grind.
            // Reject mid-grind attachment, tiny pulses, removal and large scale jumps.
            guard let first = points.first, let last = points.last,
                  let weight = grindPreview.finalWeight, points.count >= 4,
                  (1...180).contains(last.time), abs(first.weight) <= 2,
                  (5...40).contains(weight), weight - first.weight >= 4,
                  zip(points, points.dropFirst()).allSatisfy({ pair in
                      let dt = pair.1.time - pair.0.time
                      let dw = pair.1.weight - pair.0.weight
                      return dt > 0 && dw >= -2 && dw <= max(5, 12 * dt)
                  }) else { return }
            grindCandidate = GrindCandidate(weight: weight, duration: last.time,
                                            completedNS: frame.uptime_ns)
        } else if wasSettling && reading.activity == "Idle",
                  let weight = grindPreview.finalWeight,
                  let candidate = grindCandidate,
                  (5...40).contains(weight), weight >= candidate.weight {
            grindCandidate?.weight = weight
        }
    }
}
