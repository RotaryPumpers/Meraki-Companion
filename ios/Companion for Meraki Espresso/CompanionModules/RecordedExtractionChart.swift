import SwiftUI
import Charts

struct RecordedExtractionChart: View {
    let points: [RecordedPoint]
    let mode: PlotMode
    let dark: Bool
    @ViewBuilder var body: some View {
        if #available(iOS 16.0, *), !CompanionCompatibility.forceLegacy {
            NativeRecordedExtractionChart(points: points, mode: mode, dark: dark)
        } else {
            LegacyRecordedExtractionChart(points: points, mode: mode, dark: dark)
        }
    }
}

@available(iOS 16.0, *)
private struct NativeRecordedExtractionChart: View {
    let points: [RecordedPoint]
    let mode: PlotMode
    let dark: Bool
    private var palette: Palette { Palette(dark: dark) }
    var body: some View {
        Chart {
            ForEach(points) { point in
                LineMark(x: .value("Seconds", point.time),
                         y: .value(mode.rawValue, mode == .weight ? point.weight : point.flow))
                    .foregroundStyle(palette.weight)
            }
        }
        .chartXAxisLabel("Seconds")
        .chartYAxisLabel(mode == .weight ? "g" : "g/s")
    }
}
