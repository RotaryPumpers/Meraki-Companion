import Foundation

// Display identity is verified by LinkMetadata before samples reach this check.
// Retain only ten interpreted idle samples in memory, never credentials or raw frames.
struct MachineCheck {
    enum Result: Equatable {
        case waiting, busy, sampling, unavailable, mismatch, matches, untested220
    }
    private struct Idle {
        let controller: String?
        let factory: Int
        let volts: Int
        let hz: Int
    }
    private var samples: [Idle] = []
    private(set) var display: String?
    private(set) var busy = false
    private var previous: Int?
    var count: Int { samples.count }

    static func controller(_ words: [Int]) -> String? {
        guard words.count == 112 else { return nil }
        var bytes: [UInt8] = []
        for n in words[80...82] {
            guard let word = UInt16(exactly: n) else { return nil }
            bytes.append(UInt8(truncatingIfNeeded: word))
            bytes.append(UInt8(word >> 8))
        }
        guard bytes[0] == 86, bytes[2] == 46, bytes[4] == 46,
              [1,3,5].allSatisfy({ (48...57).contains(bytes[$0]) }) else { return nil }
        return String(decoding: bytes, as: UTF8.self)
    }

    mutating func observe(_ frame: LinkFrame, display build: String?, activity: String) {
        let r = frame.registers
        guard let build, ["1.1.1-69","1.1.1-70"].contains(build),
              frame.type == "sample", r.count == 112 else { self = Self(); return }
        if display != build || previous != frame.seq &- 1 || frame.gap_ns > 3_500_000_000 {
            samples.removeAll(keepingCapacity: true)
        }
        display = build
        previous = frame.seq
        busy = activity != "Idle" || [6,16,20,22,24,52].contains { r[$0] != 0 } || r[33] & 0x5240 != 0
        guard !busy else { samples.removeAll(keepingCapacity: true); return }
        if samples.count == 10 { samples.removeFirst() }
        samples.append(Idle(controller: Self.controller(r), factory: r[67], volts: r[49], hz: r[61]))
    }

    private func consistent<T: Equatable>(_ key: KeyPath<Idle,T>) -> T? {
        guard count == 10, let first = samples.first?[keyPath: key],
              samples.allSatisfy({ $0[keyPath: key] == first }) else { return nil }
        return first
    }
    var controllerVersion: String? { consistent(\.controller) ?? nil }
    var factory: Int? { consistent(\.factory).flatMap { $0 > 0 ? $0 : nil } }
    var frequency: Int? { consistent(\.hz).flatMap { $0 > 0 ? $0 : nil } }
    var voltage: ClosedRange<Int>? {
        let values = samples.map(\.volts)
        guard count == 10, let low = values.min(), let high = values.max(),
              low > 0, high <= 300 else { return nil }
        return low...high
    }

    var result: Result {
        guard let display else { return .waiting }
        if busy { return .busy }
        if count < 10 { return .sampling }
        guard let controllerVersion, let factory, let frequency, let voltage else { return .unavailable }
        guard display == "1.1.1-70", controllerVersion == "V5.1.4",
              [50,60].contains(frequency) else { return .mismatch }
        if factory == 120 && voltage.lowerBound >= 85 && voltage.upperBound <= 135 { return .matches }
        if factory == 220 && voltage.lowerBound >= 198 && voltage.upperBound <= 254 { return .untested220 }
        return .mismatch
    }

    var explanation: String {
        switch result {
        case .waiting: return "Waiting for a verified live reading."
        case .busy: return "Waiting for the machine to be idle."
        case .sampling: return "Checking idle readings (\(count) of 10)…"
        case .unavailable: return "Some readings are missing or inconsistent. Leave the machine idle and check again."
        case .matches: return "Display, controller and power readings match the setup requirements."
        case .untested220: return "220 V readings match the test range. Installation remains unverified on 220 V machines."
        case .mismatch:
            if display != "1.1.1-70" { return "This display supports recording. Setup requires display 1.1.1-70." }
            if controllerVersion != "V5.1.4" { return "This controller differs from the required V5.1.4." }
            return "The reported power settings or readings differ from the supported setup profile."
        }
    }
}
