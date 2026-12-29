import Foundation

extension DiagnosticSnapshot {
    // Only typed measurements, locally generated events and partial curves.
    // Never copy the application support directory, defaults or Keychain.
    nonisolated func export(in parent: URL) throws -> URL {
        let fm = FileManager.default
        let root = parent.appendingPathComponent(UUID().uuidString, isDirectory: true)
        let stage = root.appendingPathComponent("Companion", isDirectory: true)
        let release = [CompanionRelease.version, CompanionRelease.build].compactMap { $0 }
        let archive = root.appendingPathComponent((["Companion-Diagnostics"] + release).joined(separator: "-") + ".zip")
        try fm.createDirectory(at: stage, withIntermediateDirectories: true)
        do {
            let encoder = JSONEncoder()
            let clock = Date.ISO8601FormatStyle(includingFractionalSeconds: true)
            encoder.dateEncodingStrategy = .custom { date, output in
                var value = output.singleValueContainer()
                try value.encode(clock.format(date))
            }
            try encoder.encode(timings).write(to: stage.appendingPathComponent("timing.json"))
            try encoder.encode(stalls).write(to: stage.appendingPathComponent("stalls.json"))
            try encoder.encode(events).write(to: stage.appendingPathComponent("connections.json"))
            try encoder.encode(traces).write(to: stage.appendingPathComponent("interrupted.json"))
            for (n, batch) in readings.enumerated() {
                try encoder.encode(batch).write(to: stage.appendingPathComponent("readings-\(n + 1).json"))
            }
            let info = """
            Companion \(CompanionRelease.label) · Diagnostics
            Timing begins with 0.5.8. Optional machine timings in timing.json from 0.5.9:
            delivery_queue_ns is the machine delivery queue delay in nanoseconds.
            previous_ack_wait_ns is the machine wait for the preceding ACK in nanoseconds.
            Missing fields indicate unavailable measurements. Each row identifies a session and sample sequence.
            Times are UTC with milliseconds. Durations use monotonic clocks.
            Arrival is the callback containing the final byte of a line. Buffered lines may share a callback.
            receiveWaitMs covers the last receive request. callbackToDecodeMs includes queueing.
            excessGapMs = callback interval minus machine sample interval, not absolute network latency.
            writeMs and syncMs time the diagnostic append and flush. receiptToAckMs includes processing.
            ackCompletionMs measures local send completion only. Missing values mean unobserved.
            Stalls require >=1000 ms excess. near38Seconds flags another stall 37–39 s earlier
            in the same session by source uptime. A match does not establish a cause.
            Live timeout 10 s. Stalls do not change recording or retry decisions.
            Weights in g, elapsed times in s, temperatures in °C.
            Reading files are ordered segments. Sequence resets indicate new sessions.
            Interrupted traces are partial observations, not completed shots.
            Unreadable readings omitted: \(skipped)
            """
            try info.write(to: stage.appendingPathComponent("README.txt"), atomically: true, encoding: .utf8)
            var error: NSError?
            var failure: Error?
            NSFileCoordinator().coordinate(readingItemAt: stage, options: .forUploading, error: &error) { zip in
                do { try fm.copyItem(at: zip, to: archive) }
                catch { failure = error }
            }
            if let error { throw error }
            if let failure { throw failure }
            guard try Data(contentsOf: archive, options: .mappedIfSafe).prefix(4) == Data([80,75,3,4]) else {
                throw CocoaError(.fileReadCorruptFile)
            }
            try fm.removeItem(at: stage)
            return archive
        } catch {
            try? fm.removeItem(at: root)
            throw error
        }
    }
}
