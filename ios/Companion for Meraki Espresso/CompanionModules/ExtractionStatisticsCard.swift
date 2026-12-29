import SwiftUI
import Foundation

struct ExtractionStatisticsCard: View {
    let statistics: ExtractionStatistics
    let palette: Palette
    @Environment(\.dynamicTypeSize) private var dynamicTypeSize

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            Text("Cup flow statistics").font(.headline)
            LazyVGrid(columns: [GridItem(.adaptive(minimum: dynamicTypeSize.isAccessibilitySize ? 240 : 100), spacing: 8)], spacing: 8) {
                tile("Avg. cup flow", value: statistics.averageFlow, unit: "g/s", digits: 2)
                tile("Peak cup flow", value: statistics.peakFlow, unit: "g/s", digits: 2)
                tile("First 0.5 g rise", value: statistics.firstIncrease, unit: "s", digits: 1)
            }
            Text("Average uses net cup gain over the observed extraction time. Peak is the highest sampled cup-flow rate. First rise is the first sample at least 0.5 g above the starting weight.")
                .font(.caption).foregroundStyle(palette.secondary)
        }
    }

    private func tile(_ label: String, value: Double?, unit: String, digits: Int) -> some View {
        VStack(spacing: 5) {
            Text(label).font(.caption).foregroundStyle(palette.secondary)
                .multilineTextAlignment(.center).fixedSize(horizontal: false, vertical: true)
            Text(value.map { $0.formatted(.number.precision(.fractionLength(digits))) + " " + unit } ?? "—")
                .font(.subheadline.weight(.semibold)).monospacedDigit()
                .lineLimit(1).minimumScaleFactor(0.7)
        }
        .frame(maxWidth: .infinity).padding(8)
        .background(palette.soft, in: RoundedRectangle(cornerRadius: 10))
    }
}
