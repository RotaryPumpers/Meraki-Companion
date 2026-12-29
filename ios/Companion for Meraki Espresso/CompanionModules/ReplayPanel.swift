import SwiftUI
import Foundation

struct ReplayPanel: View {
    @Environment(\.dismiss) private var dismiss
    @ObservedObject var session: SecureLinkSession
    @State private var archive: ReplayArchive?
    @State private var selectedID = ""
    @State private var speed = 8
    @State private var error: String?

    var body: some View {
        CompanionNavigation {
            Form {
                Section {
                    if let archive {
                        Picker("Recorded session", selection: $selectedID) {
                            ForEach(archive.sessions) { fixture in
                                Text(fixture.title).tag(fixture.id)
                            }
                        }
                        Picker("Playback speed", selection: $speed) {
                            Text("1×").tag(1)
                            Text("4×").tag(4)
                            Text("8×").tag(8)
                        }.pickerStyle(.segmented)
                        if let fixture = archive.sessions.first(where: { $0.id == selectedID }) {
                            CompanionLabeledContent("Samples", value: String(fixture.frames.count))
                            CompanionLabeledContent("Recorded duration", value: "\(Int(fixture.duration)) s")
                            CompanionLabeledContent("Approx. playback", value: "\(Int(ceil(fixture.duration / Double(speed)))) s")
                            Button("Start replay") {
                                if session.startReplay(fixture, speed: speed) { dismiss() }
                            }.companionSemibold().disabled(session.active)
                        }
                    } else {
                        Text(error ?? "Loading recordings…").foregroundStyle(.secondary)
                        Button("Reload recordings") { load() }
                    }
                } header: {
                    Text("Real Meraki recordings")
                } footer: {
                    Text("Offline playback uses the same grind and extraction detection as Secure Link. Speed changes playback only, not recorded timing. No connection to the Meraki. Playback stays separate from the live shot journal.")
                }
            }
            .navigationTitle("Session Replay")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .confirmationAction) { Button("Done") { dismiss() } }
            }
            .onAppear { load() }
        }
    }

    private func load() {
        do {
            let data = try ReplayArchive.load()
            archive = data
            selectedID = data.sessions.first?.id ?? ""
            error = nil
        } catch {
            archive = nil
            self.error = "Recorded sessions could not be loaded. Check the simulator replay file."
        }
    }
}

