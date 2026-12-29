import SwiftUI
import Foundation

struct RecordedShotDetail: View {
    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.dynamicTypeSize) private var dynamicTypeSize
    @ObservedObject var session: SecureLinkSession
    let shotID: UUID
    let source: ShotSource
    let target: Recipe
    @State private var mode: PlotMode = .weight
    private var palette: Palette { Palette(dark: colorScheme == .dark) }

    var body: some View {
        let records = source == .live ? session.liveShots : session.replayShots
        ScrollView {
            if let shot = records.first(where: { $0.id == shotID }) {
                VStack(alignment: .leading, spacing: 16) {
                    Text(shot.journalEntry.title.isEmpty ? (source == .replay ? (shot.replayTitle ?? "Replay test") : "Recorded extraction") : shot.journalEntry.title)
                        .font(.title2.weight(.semibold))
                    Text(source == .replay ? "Offline replay test · not a live shot" : "Recorded extraction · Live")
                        .foregroundStyle(palette.secondary)
                    Text((source == .replay ? "Tested " : "") + shot.capturedAt.formatted(date: .abbreviated, time: .shortened))
                        .font(.caption).foregroundStyle(palette.secondary)
                    HStack {
                        detailMetric("Settled yield", "\(shot.settledYield.formatted(.number.precision(.fractionLength(1)))) g")
                        detailMetric("Observed time", "\(shot.duration.formatted(.number.precision(.fractionLength(1)))) s")
                    }
                    if source == .live {
                        VStack(alignment: .leading, spacing: 7) {
                            Text("Against current target · \(target.name)").font(.headline)
                            Text("\(target.timeAssessment(shot.duration)) · \(Int(target.minimum))–\(Int(target.maximum)) s")
                            let difference = shot.settledYield - target.yield
                            Text("Yield \(difference, specifier: "%+.1f") g vs \(target.yield, specifier: "%.1f") g target")
                            Text("This comparison uses today’s selection. The recipe used at extraction is unknown.")
                                .font(.caption).foregroundStyle(palette.secondary)
                        }.frame(maxWidth: .infinity, alignment: .leading).padding(12)
                            .background(palette.soft, in: RoundedRectangle(cornerRadius: 12))
                    }
                    JournalCard(entry: shot.journalEntry, yield: shot.settledYield, palette: palette) { entry in
                        try session.editShot(shot.id, source: source, entry: entry)
                    }
                    ExtractionStatisticsCard(statistics: ExtractionStatistics(shot: shot), palette: palette)
                    if let grind = shot.grind, let ratio = shot.measuredRatio {
                        Text("Associated grind").font(.headline)
                        LazyVGrid(columns: detailColumns, spacing: 8) {
                            detailMetric("Grind weight", "\(grind.weight.formatted(.number.precision(.fractionLength(1)))) g")
                            detailMetric("Grind time", "\(grind.duration.formatted(.number.precision(.fractionLength(1)))) s")
                            detailMetric("Scale ratio", "1:\(ratio.formatted(.number.precision(.fractionLength(2))))")
                        }
                        Text("Grind ended \(grind.secondsBeforeBrew.formatted(.number.precision(.fractionLength(1)))) s before brewing. Ratio uses grinder-scale weight; transferred basket dose is not independently measured.")
                            .font(.caption).foregroundStyle(palette.secondary)
                    } else {
                        Text("No associated grind · ratio unavailable")
                            .font(.caption).foregroundStyle(palette.secondary)
                    }
                    Picker("Graph", selection: $mode) {
                        ForEach(PlotMode.allCases) { item in Text(item.rawValue).tag(item) }
                    }.pickerStyle(.segmented)
                    RecordedExtractionChart(points: shot.points, mode: mode, dark: palette.dark)
                        .frame(height: 240)
                    if let first = shot.points.first {
                        Text("Temperatures at start").font(.headline)
                        LazyVGrid(columns: detailColumns, spacing: 8) {
                            detailMetric("Brew boiler", "\(first.brewBoiler.formatted(.number.precision(.fractionLength(1)))) °C")
                            detailMetric("Group head", "\(first.groupHead.formatted(.number.precision(.fractionLength(1)))) °C")
                            detailMetric("Steam boiler", "\(first.steamBoiler.formatted(.number.precision(.fractionLength(1)))) °C")
                        }
                    }
                    if source == .live {
                        Menu {
                            ForEach(ShotClassification.allCases, id: \.self) { review in
                                Button(review.rawValue) {
                                    var entry = shot.journalEntry
                                    entry.classification = review
                                    do { try session.editShot(shot.id, source: source, entry: entry) }
                                    catch { session.recordingError = "Could not save this review. Prior record preserved." }
                                }
                            }
                        } label: {
                            Label("Review extraction", systemImage: "checkmark.circle")
                        }.buttonStyle(.borderedProminent)
                    }
                    if let error = session.recordingError {
                        Text(error).font(.caption).foregroundStyle(.secondary)
                    }
                    Text("Recorded display-cache values. Duration is the observed active sample span; settled yield may include residual drips after the final plotted point.")
                        .font(.caption).foregroundStyle(palette.secondary)
                }
                .padding(16).frame(maxWidth: 800).frame(maxWidth: .infinity)
            } else {
                Text("Record unavailable").foregroundStyle(.secondary)
            }
        }
        .background(palette.background)
        .navigationTitle("Shot details")
        .navigationBarTitleDisplayMode(.inline)
        .companionShowLegacyNavigationBar()
    }

    private var detailColumns: [GridItem] {
        [GridItem(.adaptive(minimum: dynamicTypeSize.isAccessibilitySize ? 240 : 100), spacing: 8)]
    }

    private func detailMetric(_ label: String, _ value: String) -> some View {
        VStack(spacing: 5) {
            Text(label).font(.caption).foregroundStyle(palette.secondary)
                .multilineTextAlignment(.center).fixedSize(horizontal: false, vertical: true)
            Text(value).font(.headline).monospacedDigit().minimumScaleFactor(0.7).lineLimit(1)
        }.frame(maxWidth: .infinity).padding(10)
            .background(palette.soft, in: RoundedRectangle(cornerRadius: 10))
    }
}

