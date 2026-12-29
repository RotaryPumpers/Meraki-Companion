import SwiftUI
import Foundation

struct SimulatedShotDetail: View {
    @State var shot: DemoShot
    let save: (JournalEntry) throws -> Void
    let palette: Palette
    @State private var mode: PlotMode = .weight

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 16) {
                Text(shot.entry.flatMap { $0.title.isEmpty ? nil : $0.title } ?? shot.recipe.name).font(.title2.weight(.semibold))
                Text("Simulation · not a live extraction")
                    .font(.subheadline).foregroundStyle(palette.secondary)
                Text(shot.date.formatted(date: .abbreviated, time: .shortened))
                    .font(.caption).foregroundStyle(palette.secondary)
                HStack {
                    metric("Simulated yield", "\(shot.yield.formatted(.number.precision(.fractionLength(1)))) g")
                    metric("Duration", "\(shot.duration.formatted(.number.precision(.fractionLength(1)))) s")
                }
                JournalCard(entry: shot.entry ?? JournalEntry(), yield: shot.yield, palette: palette) { entry in
                    try save(entry)
                    shot.entry = entry
                }
                ExtractionStatisticsCard(statistics: ExtractionStatistics(samples: shot.samples, settledYield: shot.yield), palette: palette)
                Text("Recipe targets · " + shot.recipe.name).font(.headline)
                HStack {
                    metric("Dose", "\(shot.recipe.dose.formatted(.number.precision(.fractionLength(1)))) g")
                    metric("Yield", "\(shot.recipe.yield.formatted(.number.precision(.fractionLength(1)))) g")
                }
                HStack {
                    metric("Brew temperature", "\(shot.recipe.temperature) °C")
                    metric("Target time", "\(Int(shot.recipe.minimum))–\(Int(shot.recipe.maximum)) s")
                }
                if shot.recipe.dose > 0 {
                    metric("Simulated ratio (recipe dose)", "1:\((shot.yield / shot.recipe.dose).formatted(.number.precision(.fractionLength(2))))")
                }
                Picker("Graph", selection: $mode) {
                    ForEach(PlotMode.allCases) { item in Text(item.rawValue).tag(item) }
                }.pickerStyle(.segmented)
                ExtractionPlot(points: shot.samples, recipe: shot.recipe, mode: mode, dark: palette.dark)
                    .equatable().frame(height: 220)
                Text("Recipe settings and modeled samples only. No machine measurements were captured.")
                    .font(.caption).foregroundStyle(palette.secondary)
            }
            .foregroundStyle(palette.text)
            .padding(16).frame(maxWidth: 800).frame(maxWidth: .infinity)
        }
        .background(palette.background)
        .navigationTitle("Shot details")
        .navigationBarTitleDisplayMode(.inline)
        .companionShowLegacyNavigationBar()
    }

    private func metric(_ title: String, _ value: String) -> some View {
        VStack(spacing: 5) {
            Text(title).font(.caption).foregroundStyle(palette.secondary)
                .multilineTextAlignment(.center).fixedSize(horizontal: false, vertical: true)
            Text(value).font(.headline).monospacedDigit().lineLimit(1).minimumScaleFactor(0.7)
        }
        .frame(maxWidth: .infinity).padding(10)
        .background(palette.soft, in: RoundedRectangle(cornerRadius: 10))
    }
}
