import Foundation

// Continuous activity preview only. A brew preview may include a flush.
// No classification or journal writes. Timing uses validated machine uptime.
struct LiveFlowPreview {
    var grind = false
    var finalWeight: Double?
    private var settleStartNS: Int64?
    var settling: Bool { settleStartNS != nil }
    var points: [Sample] = []
    var flow: Double?
    var capturing = false
    var status = "Waiting"
    private var previousNS: Int64?
    private var previousIdle = false
    private var startNS: Int64?

    init(grind: Bool = false) { self.grind = grind }

    mutating func endReplay() {
        if capturing { status = "Interrupted · not saved" }
        capturing = false
        flow = nil
        startNS = nil
        settleStartNS = nil
    }

    mutating func accept(_ frame: LinkFrame, reading: LiveReading) {
        let r = frame.registers
        let brewing = r[22] == 1 || (r[33] & 0x1000) != 0
        let grinding = (r[33] & 0x40) != 0
        let active = grind ? grinding : brewing
        let other = r[20] != 0 || (grind ? brewing : grinding) ||
            r[24] == 1 || (r[33] & 0x4000) != 0 || r[33] == 779 || r[1] == 1
        let measured = grind ? reading.grindWeight : reading.cupWeight
        let idle = !active && !other
        let continuous = previousNS != nil && frame.gap_ns > 0 && frame.gap_ns <= 3_500_000_000
        defer {
            previousNS = frame.uptime_ns
            previousIdle = idle
        }
        if !continuous {
            settleStartNS = nil
            if active && !other { finalWeight = nil }
            if capturing { status = "Gap · not saved"; capturing = false; startNS = nil }
            flow = nil
            if active && !other && status != "Gap · not saved" {
                points.removeAll()
                finalWeight = nil
                status = grind ? "Awaiting next grind" : "Awaiting next flow"
            }
            return
        }
        if other {
            settleStartNS = nil
            if capturing { status = "Interrupted · not saved" }
            capturing = false
            startNS = nil
            flow = nil
            return
        }
        if !active {
            if capturing {
                status = "Ended · not saved"
                // Freeze the observed positive end weight; allow a short,
                // bounded settling period for residual grounds/drips.
                if let last = points.last, last.weight >= 0 {
                    finalWeight = last.weight
                    settleStartNS = frame.uptime_ns
                }
            }
            capturing = false
            startNS = nil
            flow = nil
            if let settleStart = settleStartNS, let final = finalWeight, let last = points.last {
                if frame.uptime_ns - settleStart <= 2_000_000_000 && measured >= final - 0.5 && measured <= last.weight + 3 {
                    finalWeight = max(final, measured)
                } else {
                    // Container removal, tare or expiry ends settling.
                    settleStartNS = nil
                }
            }
            if points.isEmpty { status = "Waiting" }
            return
        }
        settleStartNS = nil
        if !capturing && previousIdle {
            points = []
            finalWeight = nil
            flow = nil
            startNS = frame.uptime_ns
            capturing = true
            status = "Preview · not saved"
        }
        guard capturing, let startNS else {
            finalWeight = nil
            flow = nil
            if status != "Gap · not saved" && status != "Preview limit" && status != "Interrupted · not saved" {
                points.removeAll()
                status = grind ? "Awaiting next grind" : "Awaiting next flow"
            }
            return
        }
        let t = Double(frame.uptime_ns - startNS) / 1_000_000_000
        guard t <= 180, points.count < 1000 else {
            capturing = false
            self.startNS = nil
            flow = nil
            status = "Preview limit"
            return
        }
        if let last = points.last, t > last.time {
            flow = max(0, (measured - last.weight) / (t - last.time))
        } else {
            flow = nil
        }
        points.append(Sample(time: t, weight: measured, flow: flow ?? 0))
    }
}

