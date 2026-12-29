import SwiftUI
import Foundation

// iOS 15-compatible rendering. Coordinates are measured in seconds and
// the original weight/flow units; neither data nor journals are modified.
struct LegacyExtractionPlot: View {
    let points: [Sample]
    let recipe: Recipe
    let mode: PlotMode
    let dark: Bool
    let live: Bool
    let grind: Bool
    let replay: Bool

    var body: some View {
        let target = grind ? recipe.dose : recipe.yield
        let baseUpper = mode == .weight ? max(grind ? 22 : 45, target + 5) : 3.0
        let values = points.map { mode == .weight ? $0.weight : $0.flow }
        let upper = live ? max(baseUpper, (values.max() ?? 0) * 1.05) : baseUpper
        let lower = live && mode == .weight ? min(0, values.min() ?? 0) : 0
        let end = live ? max(grind ? 20 : recipe.clockLimit, ceil((points.last?.time ?? 0) / 10) * 10) : recipe.clockLimit
        let step = end > 80 ? 30.0 : end > 40 ? 20.0 : 10.0
        LegacyLinePlot(points: points, mode: mode, dark: dark, lower: lower, upper: upper,
                       end: end, step: step, target: mode == .weight ? target : nil,
                       window: grind ? nil : (recipe.minimum...recipe.maximum),
                       label: (replay ? "Recorded replay " : (live ? "Live preview " : "Simulated ")) + (mode == .weight ? "weight chart" : "cup flow chart"))
    }
}

struct LegacyRecordedExtractionChart: View {
    let points: [RecordedPoint]
    let mode: PlotMode
    let dark: Bool
    var body: some View {
        let samples = points.map { Sample(time: $0.time, weight: $0.weight, flow: $0.flow) }
        let values = samples.map { mode == .weight ? $0.weight : $0.flow }
        let lower = min(0, values.min() ?? 0)
        let measuredUpper = max(lower + 1, (values.max() ?? 0) * 1.05)
        let quantum = mode == .weight ? 10.0 : 1.0
        let upper = max(quantum, ceil(measuredUpper / quantum) * quantum)
        let end = max(10, ceil((samples.last?.time ?? 0) / 10) * 10)
        let step = end > 80 ? 30.0 : end > 40 ? 20.0 : 10.0
        LegacyLinePlot(points: samples, mode: mode, dark: dark, lower: lower, upper: upper,
                       end: end, step: step, target: nil, window: nil,
                       label: mode == .weight ? "Recorded weight chart" : "Recorded cup flow chart")
    }
}

private struct LegacyLinePlot: View {
    let points: [Sample]
    let mode: PlotMode
    let dark: Bool
    let lower: Double
    let upper: Double
    let end: Double
    let step: Double
    let target: Double?
    let window: ClosedRange<Double>?
    let label: String
    private var palette: Palette { Palette(dark: dark) }

    var body: some View {
        Canvas { context, size in
            let compact = size.height < 130
            let phone = size.width < 360 && (target != nil || window != nil)
            let right: CGFloat = phone ? 24 : 14
            let left: CGFloat = phone ? 34 : (compact ? 29 : 38)
            let top: CGFloat = compact ? 9 : 12
            let bottom: CGFloat = compact || phone ? 22 : 38
            let plot = CGRect(x: left, y: top, width: max(0, size.width - left - right), height: max(0, size.height - top - bottom))
            guard plot.width > 5, plot.height > 5, lower.isFinite, upper.isFinite,
                  upper > lower, end.isFinite, end > 0, step > 0,
                  end / step <= 100 else { return }

            func x(_ value: Double) -> CGFloat { plot.minX + CGFloat(value / end) * plot.width }
            func y(_ value: Double) -> CGFloat { plot.maxY - CGFloat((value - lower) / (upper - lower)) * plot.height }
            var clipped = context
            clipped.clip(to: Path(plot))

            if let window {
                let left = max(0, window.lowerBound)
                let right = min(end, window.upperBound)
                if right > left {
                    clipped.fill(Path(CGRect(x: x(left), y: plot.minY, width: x(right) - x(left), height: plot.height)),
                                 with: .color(sage.opacity(0.18)))
                }
            }
            let divisions = compact ? 2 : 4
            for i in 0...divisions {
                let value = lower + (upper - lower) * Double(i) / Double(divisions)
                var grid = Path()
                grid.move(to: CGPoint(x: plot.minX, y: y(value)))
                grid.addLine(to: CGPoint(x: plot.maxX, y: y(value)))
                context.stroke(grid, with: .color(palette.line), lineWidth: 1)
                context.draw(Text(value.formatted(.number.precision(.fractionLength(mode == .weight ? 0 : 1))))
                    .font(.caption2).foregroundColor(palette.secondary),
                             at: CGPoint(x: plot.minX - 4, y: y(value)), anchor: .trailing)
            }
            for value in stride(from: 0.0, through: end, by: compact && size.width < 250 ? step * 2 : step) {
                var grid = Path()
                grid.move(to: CGPoint(x: x(value), y: plot.minY))
                grid.addLine(to: CGPoint(x: x(value), y: plot.maxY))
                context.stroke(grid, with: .color(palette.line), lineWidth: 1)
                context.draw(Text(value.formatted(.number.precision(.fractionLength(0))))
                    .font(.caption2).foregroundColor(palette.secondary),
                             at: CGPoint(x: x(value), y: plot.maxY + 3), anchor: .top)
            }
            if let target, target.isFinite {
                var rule = Path()
                rule.move(to: CGPoint(x: plot.minX, y: y(target)))
                rule.addLine(to: CGPoint(x: plot.maxX, y: y(target)))
                clipped.stroke(rule, with: .color(palette.accent.opacity(0.55)),
                               style: StrokeStyle(lineWidth: 1, dash: [4, 4]))
            }
            var curve = Path()
            var started = false
            for point in points {
                let value = mode == .weight ? point.weight : point.flow
                guard point.time.isFinite, value.isFinite else { started = false; continue }
                let location = CGPoint(x: x(point.time), y: y(value))
                if started { curve.addLine(to: location) }
                else { curve.move(to: location); started = true }
            }
            clipped.stroke(curve, with: .color(palette.weight), style: StrokeStyle(lineWidth: 2.5, lineCap: .round, lineJoin: .round))
            // In compact plots use the free corner below the y-axis for units.
            context.draw(Text(mode == .weight ? "g" : "g/s").font(.caption2).foregroundColor(palette.secondary),
                         at: CGPoint(x: 2, y: phone ? plot.maxY + 3 : (compact ? size.height : 1)), anchor: compact && !phone ? .bottomLeading : .topLeading)
            if phone {
                context.draw(Text("s").font(.caption2).foregroundColor(palette.secondary),
                             at: CGPoint(x: size.width - 2, y: plot.maxY + 3), anchor: .topTrailing)
            } else if !compact {
                context.draw(Text("Seconds").font(.caption2).foregroundColor(palette.secondary),
                             at: CGPoint(x: plot.maxX, y: size.height), anchor: .bottomTrailing)
            } else {
                context.draw(Text("s").font(.caption2).foregroundColor(palette.secondary),
                             at: CGPoint(x: size.width, y: size.height), anchor: .bottomTrailing)
            }
        }
        .accessibilityLabel(label)
        .accessibilityValue(points.last.map {
            "\(($0.time).formatted(.number.precision(.fractionLength(1)))) seconds, \((mode == .weight ? $0.weight : $0.flow).formatted(.number.precision(.fractionLength(1)))) \(mode == .weight ? "grams" : "grams per second")"
        } ?? "No samples")
    }
}

struct RecoveredPlot: View {
    let points: [Sample]
    let dark: Bool
    var body: some View {
        let weights = points.map { $0.weight }
        let end = max(1, ceil(points.last?.time ?? 0))
        LegacyLinePlot(points: points, mode: .weight, dark: dark,
                       lower: min(0, weights.min() ?? 0), upper: max(1, (weights.max() ?? 0) * 1.05),
                       end: end, step: ceil(end / 5), target: nil, window: nil,
                       label: "Partial weight over observed time")
    }
}
