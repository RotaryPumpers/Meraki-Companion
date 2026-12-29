import Foundation

// Only interpreted measurements are retained. Raw registers, device identifiers,
// pairing credentials and the network address never enter the diagnostic log.
nonisolated struct LiveReading: Codable {
    let sequence: Int
    let uptimeSeconds: Double
    let receivedAt: Date
    let cupWeight: Double
    let grindWeight: Double
    let brewBoiler: Double
    let groupHead: Double
    let steamBoiler: Double
    let activity: String
    let waterRate: Double?
    let noWaterFlow: Bool

    init(frame: LinkFrame, receivedAt: Date = Date()) {
        let r = frame.registers
        func signed(_ raw: Int) -> Double { Double(raw >= 32768 ? raw - 65536 : raw) }
        let brewing = r[22] == 1 || r[33] & 0x1000 != 0
        sequence = frame.seq
        uptimeSeconds = Double(frame.uptime_ns) / 1_000_000_000
        self.receivedAt = receivedAt
        cupWeight = signed(r[39]) / 10
        grindWeight = signed(r[38]) / 10
        brewBoiler = Double(r[41]) / 10
        groupHead = Double(r[42]) / 10
        steamBoiler = Double(r[47]) / 10
        if r[20] != 0 { activity = "Cleaning" }
        else if r[33] & 0x40 != 0 { activity = "Grinding" }
        else if brewing { activity = "Brew / group flow" }
        else if r[33] == 779 { activity = "Hot water" }
        else if r[24] == 1 || r[33] & 0x4000 != 0 { activity = "Steaming" }
        else if r[1] == 1 { activity = "Sleeping" }
        else { activity = "Idle" }
        // The display may hold the last meter value after the valve shuts.
        waterRate = (brewing || r[33] == 779) ? Double(r[52]) / 100 : nil
        noWaterFlow = r[35] & 0x8000 != 0
    }
}

