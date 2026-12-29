import SwiftUI
import Foundation

extension ContentView {
    var careShotDates: [Date] { link.liveShots.map(\.capturedAt) }
    var careDueCount: Int {
        let dates = careShotDates
        return CareJob.allCases.filter { careJournal.history.reminder(for: $0, shotDates: dates).isDue }.count
    }

    var carePage: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 15) {
                header("Care", subtitle: link.replayMode ? "Machine health — recorded readings" : (link.liveMode ? (hasLiveReading ? "Machine health — live readings" : "Machine health — disconnected") : "Machine health — simulated readings"))
                Button {
                    linkSheet = .setup
                } label: {
                    Label("Machine setup", systemImage: "wifi").frame(maxWidth: .infinity, minHeight: 34)
                }.buttonStyle(.borderedProminent).disabled(running || link.replayMode)
                panel {
                    VStack(alignment: .leading, spacing: 16) {
                        Text("Temperatures").font(.headline)
                        careRow("Brew boiler", value: link.liveMode ? formattedReading(link.reading?.brewBoiler, unit: "°C") : "93.0°C", icon: "thermometer.medium")
                        Divider()
                        careRow("Group head", value: link.liveMode ? formattedReading(link.reading?.groupHead, unit: "°C") : "92.1°C", icon: "thermometer.medium")
                        Divider()
                        careRow("Steam boiler", value: link.liveMode ? formattedReading(link.reading?.steamBoiler, unit: "°C") : "130.0°C", icon: "thermometer.high")
                    }
                }
                CareJobsView(journal: careJournal, shotDates: careShotDates)
                Text(link.replayMode ? "Temperatures are recorded display readings." : (link.liveMode ? "Temperatures come from the machine display." : "Temperatures are simulated."))
                    .font(.caption).foregroundStyle(palette.secondary)
                TransferPanel(session: link, library: $library, care: careJournal, ready: recipesReady && !running)
                DiagnosticsCard(session: link)
                Text(verbatim: CompanionRelease.label + (CompanionCompatibility.forceLegacy ? " · Legacy UI test" : ""))
                    .font(.caption).foregroundStyle(palette.secondary)
            }.padding(16).frame(maxWidth: 800).frame(maxWidth: .infinity)
        }.background(palette.background)
    }
}
