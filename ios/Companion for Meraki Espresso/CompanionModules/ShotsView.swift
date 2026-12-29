import SwiftUI
import Foundation

extension ContentView {
    // MARK: Shots
    var shotsPage: some View {
        CompanionNavigation {
            ScrollView {
                VStack(alignment: .leading, spacing: 15) {
                    header("Shots", subtitle: "Local journal")
                    if !link.liveShots.isEmpty {
                        ShotInsights(shots: link.liveShots, target: selectedRecipe)
                    }
                    recordedShotList
                }.padding(16).frame(maxWidth: 800).frame(maxWidth: .infinity)
            }.background(palette.background).companionHideNavigationBar()
        }
    }

    @ViewBuilder private func journalPreview(_ entry: JournalEntry) -> some View {
        Text(entry.summary).font(.caption).foregroundStyle(palette.accent)
        if !entry.coffee.isEmpty { Text(entry.coffee).font(.subheadline).lineLimit(1) }
        if !entry.notes.isEmpty { Text(entry.notes).font(.caption).foregroundStyle(palette.secondary).lineLimit(2) }
    }

    private var recordedShotList: some View {
        let records = link.liveShots
        return VStack(alignment: .leading, spacing: 15) {
            Text("\(records.count) recorded extraction\(records.count == 1 ? "" : "s")")
                .font(.subheadline).foregroundStyle(palette.secondary)
            if let error = link.recordingError {
                Text(error).font(.caption).foregroundStyle(palette.secondary)
            }
            if records.isEmpty {
                panel {
                    VStack(spacing: 12) {
                        Image(systemName: "chart.xyaxis.line").font(.largeTitle).foregroundStyle(palette.accent)
                        Text("No recorded extractions yet").font(.headline)
                        Button("Open Record") { selectedTab = 0 }.buttonStyle(.borderedProminent)
                    }.frame(maxWidth: .infinity).padding(.vertical, 20)
                }
            }
            ForEach(records) { shot in
                NavigationLink {
                    RecordedShotDetail(session: link, shotID: shot.id, source: shot.source, target: selectedRecipe)
                } label: {
                    panel {
                        HStack {
                            VStack(alignment: .leading, spacing: 5) {
                                Text(shot.journalEntry.title.isEmpty ? "Recorded extraction" : shot.journalEntry.title)
                                    .font(.headline)
                                journalPreview(shot.journalEntry)
                                if let grind = shot.grind, let ratio = shot.measuredRatio {
                                    Text("\(grind.weight.formatted(.number.precision(.fractionLength(1)))) g grind · 1:\(ratio.formatted(.number.precision(.fractionLength(2))))")
                                        .font(.caption).foregroundStyle(palette.secondary)
                                }
                                Text(shot.capturedAt.formatted(date: .abbreviated, time: .shortened))
                                    .font(.caption).foregroundStyle(palette.secondary)
                            }
                            Spacer()
                            VStack(alignment: .trailing, spacing: 4) {
                                Text("\(shot.settledYield.formatted(.number.precision(.fractionLength(1)))) g")
                                    .font(.headline).monospacedDigit()
                                Text("\(shot.duration.formatted(.number.precision(.fractionLength(1)))) s")
                                    .font(.caption).foregroundStyle(palette.secondary)
                            }
                            Image(systemName: "chevron.right").font(.caption).foregroundStyle(palette.secondary)
                        }
                    }
                }.buttonStyle(.plain)
            }
        }
    }
}
