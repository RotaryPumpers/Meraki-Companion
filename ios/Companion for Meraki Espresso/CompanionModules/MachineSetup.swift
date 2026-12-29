import Combine
import SwiftUI
import Network

@MainActor
final class SetupWiFi: ObservableObject {
    @Published var connected: Bool?
    private let monitor = NWPathMonitor(requiredInterfaceType: .wifi)
    init() {
        monitor.pathUpdateHandler = { [weak self] path in
            let ready = path.status == .satisfied && path.usesInterfaceType(.wifi)
            Task { @MainActor in self?.connected = ready }
        }
        monitor.start(queue: DispatchQueue(label: "Companion.SetupWiFi"))
    }
    deinit { monitor.cancel() }
}

// This view deliberately has no machine connection or access to saved pairing.
struct SetupPreview: View {
    let removal: Bool
    @State private var index = 0
    @State private var clean = false
    private var steps: [(String, String)] {
        if removal {
            return [
                ("Choose what to keep", "Both choices keep your shots, recipes and private backups. Removing Secure Link affects every device using this machine."),
                ("Check a recovery backup", "The app would verify a private backup before changing the machine."),
                ("First restart", "The original startup would be selected. The app would wait for the same machine to restart."),
                ("Second restart", clean ? "The app would remove recovery files and machine pairing, then wait for a second restart." : "The app would keep recovery files and pairing, then wait for a second restart."),
                ("Verify removal", "After verifying the original startup, the app would finish removal. This preview has changed nothing.")
            ]
        }
        return [
            ("Choose your machine", "Your device and espresso machine would need to be on the same home Wi-Fi."),
            ("Check compatibility", "The app would check your machine and ask permission before running any tests on it."),
            ("Protect the original setup", "The app would explain the risks and verify a private recovery backup before installation."),
            ("Install Secure Link", "The app would follow installation progress with the machine idle and the app open."),
            ("Verify pairing", "A live reading would confirm the connection before pairing is saved. This preview has changed nothing.")
        ]
    }
    var body: some View {
        Form {
            Section {
                Label("Practice only", systemImage: "eye").font(.headline)
                Text("No machine connection or changes. Leave your machine as it is.")
            }
            Section {
                ProgressView(value: Double(index + 1), total: Double(steps.count))
                Text(steps[index].0).font(.headline)
                Text(steps[index].1)
                if removal && index == 0 {
                    Picker("Practice choice", selection: $clean) {
                        Text("Keep recovery and pairing").tag(false)
                        Text("Remove recovery and pairing").tag(true)
                    }.pickerStyle(.inline)
                }
            } header: { Text("Step \(index + 1) of \(steps.count)") }
            Section {
                Button(index == steps.count - 1 ? "Start preview again" : "Next practice step") {
                    index = (index + 1) % steps.count
                }
                if index > 0 { Button("Previous step") { index -= 1 } }
            }
        }.navigationTitle(removal ? "Removal preview" : "Install preview").navigationBarTitleDisplayMode(.inline)
    }
}

struct MachineCheckSection: View {
    @ObservedObject var session: SecureLinkSession
    let ready: Bool
    let wifi: Bool
    let start: () -> Void

    var body: some View {
        Section {
            if session.active && !session.replayMode {
                if let reading = session.reading, let display = session.machineCheck.display {
                    Label("Secure Link verified", systemImage: "checkmark.shield.fill").foregroundStyle(.green)
                    if let host = session.credentials?.address {
                        CompanionLabeledContent("Machine", value: host)
                    }
                    CompanionLabeledContent("Display", value: display)
                    CompanionLabeledContent("Recording", value: "Supported")
                    TimelineView(.periodic(from: .now, by: 1)) { tick in
                        if tick.date.timeIntervalSince(reading.receivedAt) > 3.5 {
                            Text("Waiting for fresh readings…")
                        } else {
                            summary(session.machineCheck)
                        }
                    }
                } else {
                    Text(session.status)
                }
                Button("Disconnect") { session.stop() }
            } else {
                Button { start() } label: { Label("Check machine", systemImage: "checkmark.shield") }
                    .disabled(!ready || !wifi || session.replayMode)
                if !ready {
                    Text("Load your pairing file or scan a pairing code below, then check your machine.")
                } else if !wifi {
                    Text("Join the same Wi-Fi as the machine first.")
                } else {
                    Text("Leave the machine idle for about five seconds. This starts a read-only connection and leaves it open for Record.")
                }
                if session.status != "Disconnected" && session.status != "Disconnected manually" {
                    Text(session.status).font(.caption).foregroundStyle(.secondary)
                }
            }
        } header: {
            Text("Machine identification")
        } footer: {
            Text("For machines with Secure Link already installed. This check cannot verify original startup files or authorize installation.")
        }
    }

    @ViewBuilder private func summary(_ check: MachineCheck) -> some View {
        VStack(alignment: .leading, spacing: 10) {
            if check.result == .sampling {
                ProgressView(value: Double(check.count), total: 10)
            }
            if check.count == 10 {
                CompanionLabeledContent("Controller", value: check.controllerVersion ?? "Unknown")
                CompanionLabeledContent("Factory setting", value: check.factory.map { "\($0) V" } ?? "Unknown")
                CompanionLabeledContent("Frequency", value: check.frequency.map { "\($0) Hz" } ?? "Unknown")
                if let volts = check.voltage {
                    CompanionLabeledContent("Measured", value: volts.lowerBound == volts.upperBound ?
                        "\(volts.lowerBound) V" : "\(volts.lowerBound)–\(volts.upperBound) V")
                } else { CompanionLabeledContent("Measured", value: "Unknown") }
            }
            Text(check.explanation).font(.subheadline)
        }
    }
}
