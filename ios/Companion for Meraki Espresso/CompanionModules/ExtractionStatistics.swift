import Foundation

// Presentation-only calculation. No new stored fields or journal migration.
// Mean uses net cup gain across the observed active interval, including
// pre-infusion. Settled yield may include residual drips after that interval.
struct ExtractionStatistics {
    let averageFlow: Double?
    let peakFlow: Double?
    let firstIncrease: Double?

    init(samples: [Sample], settledYield: Double) {
        guard let first = samples.first, let last = samples.last,
              samples.count >= 2, first.time.isFinite, last.time.isFinite,
              last.time > first.time, first.weight.isFinite,
              settledYield.isFinite, settledYield >= first.weight,
              samples.allSatisfy({ $0.time.isFinite && $0.weight.isFinite && $0.flow.isFinite }),
              zip(samples, samples.dropFirst()).allSatisfy({ $0.0.time < $0.1.time }) else {
            averageFlow = nil
            peakFlow = nil
            firstIncrease = nil
            return
        }
        averageFlow = (settledYield - first.weight) / (last.time - first.time)
        peakFlow = samples.dropFirst().map { max(0, $0.flow) }.max()
        // A 0.5 g rise above the initial scale reading reduces idle-scale noise.
        // Sample time, not an interpolated estimate of liquid reaching the cup.
        firstIncrease = samples.dropFirst().first { $0.weight - first.weight >= 0.5 }
            .map { $0.time - first.time }
    }

    init(shot: RecordedShot) {
        self.init(samples: shot.points.map { Sample(time: $0.time, weight: $0.weight, flow: $0.flow) },
                  settledYield: shot.settledYield)
    }
}

struct JournalStatistics {
    let count: Int
    let meanTime: Double?
    let meanYield: Double?
    let inWindow: Int

    init(_ shots: [RecordedShot], target: Recipe) {
        let eligible = shots.filter { $0.source == .live && $0.journalEntry.classification == .espresso }
        count = eligible.count
        meanTime = eligible.isEmpty ? nil : eligible.map(\.duration).reduce(0,+) / Double(eligible.count)
        meanYield = eligible.isEmpty ? nil : eligible.map(\.settledYield).reduce(0,+) / Double(eligible.count)
        inWindow = eligible.filter { (target.minimum...target.maximum).contains($0.duration) }.count
    }
}

extension Recipe {
    func timeAssessment(_ seconds: Double) -> String {
        if seconds < minimum { return (minimum - seconds).formatted(.number.precision(.fractionLength(1))) + " s early" }
        if seconds > maximum { return (seconds - maximum).formatted(.number.precision(.fractionLength(1))) + " s late" }
        return "In window"
    }
}
