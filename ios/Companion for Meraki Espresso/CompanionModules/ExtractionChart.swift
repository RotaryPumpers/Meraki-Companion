import SwiftUI
import Charts
import Foundation

struct ExtractionPlot: View, Equatable {
    let points: [Sample]
    let recipe: Recipe
    let mode: PlotMode
    let dark: Bool
    var live: Bool = false
    var grind: Bool = false
    var replay: Bool = false

    @ViewBuilder var body: some View {
        if #available(iOS 16.0, *), !CompanionCompatibility.forceLegacy {
            NativeExtractionPlot(points: points, recipe: recipe, mode: mode, dark: dark,
                                 live: live, grind: grind, replay: replay)
        } else {
            LegacyExtractionPlot(points: points, recipe: recipe, mode: mode, dark: dark,
                                 live: live, grind: grind, replay: replay)
        }
    }
}

@available(iOS 16.0, *)
private struct NativeExtractionPlot: View {
    let points: [Sample]
    let recipe: Recipe
    let mode: PlotMode
    let dark: Bool
    var live: Bool = false
    var grind: Bool = false
    var replay: Bool = false
    private var palette: Palette { Palette(dark: dark) }
    var body: some View {
        let target = grind ? recipe.dose : recipe.yield
        let baseUpper = mode == .weight ? max(grind ? 22 : 45, target + 5) : 3.0
        let values = points.map { mode == .weight ? $0.weight : $0.flow }
        let upper = live ? max(baseUpper, (values.max() ?? 0) * 1.05) : baseUpper
        let lower = live && mode == .weight ? min(0, values.min() ?? 0) : 0
        let end = live ? max(grind ? 20 : recipe.clockLimit, ceil((points.last?.time ?? 0) / 10) * 10) : recipe.clockLimit
        let step = end > 80 ? 30.0 : end > 40 ? 20.0 : 10.0
        return Chart {
            if !grind {
                RectangleMark(xStart: .value("Window start", recipe.minimum), xEnd: .value("Window end", recipe.maximum),
                              yStart: .value("Minimum", lower), yEnd: .value("Maximum", upper))
                    .foregroundStyle(sage.opacity(0.18))
            }
            if mode == .weight {
                RuleMark(y: .value("Target weight", target))
                    .foregroundStyle(palette.accent.opacity(0.55)).lineStyle(StrokeStyle(lineWidth: 1, dash: [4, 4]))
            }
            ForEach(points) { point in
                LineMark(x: .value("Seconds", point.time), y: .value(mode.rawValue, mode == .weight ? point.weight : point.flow))
                    .foregroundStyle(palette.weight).lineStyle(StrokeStyle(lineWidth: 2.5, lineCap: .round))
            }
        }
        .chartXScale(domain: 0.0...end)
        .chartYScale(domain: lower...upper)
        .chartXAxisLabel("Seconds", alignment: .trailing)
        .chartYAxisLabel(mode == .weight ? "g" : "g/s")
        .chartXAxis { AxisMarks(values: Array(stride(from: 0.0, through: end, by: step))) }
        .chartYAxis { AxisMarks(position: .leading) }
        .accessibilityLabel((replay ? "Recorded replay " : (live ? "Live preview " : "Simulated ")) + (mode == .weight ? "weight chart" : "cup flow chart"))
    }

}

