import SwiftUI
import UIKit

struct MaintenanceView: View {
    enum Mode { case install, removal, pair }
    @ObservedObject var session: SecureLinkSession
    @Binding var address: String
    @Binding var token: String
    @Binding var fingerprint: String
    let mode: Mode
    @Environment(\.scenePhase) private var scenePhase
    @State private var trusted = false
    @State private var clean = false
    @State private var confirm220 = false
    @State private var preflight: MaintenancePreflight?
    @State private var checkedHost = ""
    @State private var pending: RemovalState?
    @State private var message = ""
    @State private var task: Task<Void, Never>?
    @State private var ask = false
    @State private var blocked = false
    @State private var completed = false
    private var host: String { address.trimmingCharacters(in:.whitespacesAndNewlines) }
    private var title: String { mode == .install ? "Install Companion" : mode == .removal ? "Remove Companion" : "Pair this phone" }
    private var busy: Bool { task != nil }
    private var transferReady: Bool { trusted && privateLANAddress(host) && !busy && !completed && !session.active && !session.replayMode }
    private var ready: Bool { transferReady && !blocked }
    private var transfersPassed: Bool {
        (mode == .install ? session.verifiedInstallTransferHost : session.verifiedTransferHost) == host
    }
    var body: some View {
        Form {
            Section("Machine") {
                TextField("Machine IP address",text:$address).keyboardType(.decimalPad)
                    .autocorrectionDisabled().textInputAutocapitalization(.never)
                    .disabled(busy || pending != nil || completed)
                Toggle("This is my machine on trusted home Wi-Fi",isOn:$trusted).disabled(busy)
                Text("Disconnect all other recorders and leave the machine idle. Keep Companion open on this screen, including during each Meraki restart. Setup uses the machine's existing local maintenance shell; that shell is not encrypted. Never use a public or shared network.").font(.footnote)
            }
            #if COMPANION_MACHINE_MAINTENANCE && !targetEnvironment(simulator)
            if mode != .pair {
                Section("Transfer test") {
                    Button("Run 3 transfer checks") { launch(checkOnly:false, transferOnly:true) }.disabled(!transferReady)
                    Text(transfersPassed ? "Passed 3 of 3. Each copy was verified and deleted." :
                         mode == .install
                         ? "Each check downloads the verifier, installer and full signed package into temporary files, verifies them and deletes them."
                         : "Pass 3 transfers before resuming removal. The test writes only temporary files and deletes each copy.")
                        .font(.footnote).foregroundStyle(.secondary)
                }
            }
            if mode == .install {
                Section("Compatibility") {
                    Button("Check compatibility") { launch(checkOnly:true) }.disabled(!ready)
                    if let prior = preflight, checkedHost == host {
                        Label("Supported stock display",systemImage:"checkmark.shield")
                        Text(prior.electrical.summary)
                        if prior.electrical.factory == 220 {
                            Toggle("I understand 220 V has not been physically tested on iOS",isOn:$confirm220)
                        }
                        Button("Install Secure Link") { ask = true }
                            .disabled(!ready || !transfersPassed || (prior.electrical.factory == 220 && !confirm220))
                    }
                }
            } else if mode == .removal {
                Section("Removal choice") {
                    Picker("Recovery",selection:$clean) {
                        Text("Keep recovery and pairing").tag(false)
                        Text("Remove recovery and pairing").tag(true)
                    }.pickerStyle(.inline).disabled(busy || pending != nil)
                    Text("Both choices preserve this phone's journal and private backup. Removal affects every Companion connection on this machine. Two manual power cycles are required.")
                    Button(pending == nil ? "Remove Secure Link" : "Resume removal",role:.destructive) { ask = true }
                        .disabled(!ready || !transfersPassed)
                }
            } else {
                Section {
                    Text("Reads existing pairing from the machine, verifies its certificate and saves it on this phone. Does not reinstall or confirm an interrupted startup.")
                    Button("Verify and save pairing") { ask = true }.disabled(!ready)
                }
            }
            #else
            Section {
                Text("Machine changes are disabled in this validation build. No live shell connection will be made.")
                if mode == .install { NavigationLink("Installation simulation") { PracticeView() } }
                if mode == .removal { NavigationLink("Removal preview") { SetupPreview(removal:true) } }
            }
            #endif
            Section("Status") {
                if busy { ProgressView() }
                Text(message.isEmpty ? "Ready" : message)
                if busy {
                    Text("Companion keeps the iPhone awake during this step. Keep this screen open and leave the iPhone unlocked.")
                        .font(.footnote).foregroundStyle(.secondary)
                    Button("Stop waiting",role:.cancel) { task?.cancel() }
                }
            }
        }
        .navigationTitle(title).navigationBarTitleDisplayMode(.inline)
        .navigationBarBackButtonHidden(busy)
        .interactiveDismissDisabled(busy)
        .confirmationDialog(title, isPresented:$ask,titleVisibility:.visible) {
            Button(mode == .removal ? "Confirm removal" : mode == .install ? "Confirm installation" : "Confirm pairing",role:mode == .removal ? .destructive : nil) { launch(checkOnly:false) }
            Button("Cancel",role:.cancel) {}
        } message: {
            Text(mode == .removal ? "Do not operate the espresso machine during removal. Follow the two restart prompts. If interrupted, resume the original choice." :
                 mode == .install ? "This changes machine startup and installs the verified Companion services. The original startup and phone journal will be backed up first." :
                 "This replaces the saved pairing on this phone after verification.")
        }
        .onAppear {
            do {
                pending = try RemovalState.load()
                if let pending {
                    if mode == .removal { address = pending.host; clean = pending.clean; message = "Saved removal · \(pending.phase.rawValue). Resume the original operation." }
                    else { blocked = true; message = "Removal pending. Reopen Remove Companion." }
                } else if mode == .install, try MaintenanceInstaller.pending() {
                    message = "Saved installation attempt. Check compatibility and the saved backup before retrying."
                }
            } catch { blocked = true; message = "Saved recovery state could not be read. No automatic operation." }
        }
        .onChange(of:address) { _ in preflight = nil; confirm220 = false }
        .onChange(of:scenePhase) { phase in if phase != .active { task?.cancel() } }
        .onDisappear { task?.cancel() }
    }
    @MainActor private func launch(checkOnly: Bool, transferOnly: Bool = false) {
        #if COMPANION_MACHINE_MAINTENANCE && !targetEnvironment(simulator)
        guard (transferOnly ? transferReady : ready), scenePhase == .active else { return }
        let selected = host
        if !transferOnly, !checkOnly, mode != .pair, !transfersPassed { return }
        if !transferOnly, !checkOnly, mode == .install {
            guard let prior = preflight, checkedHost == selected, prior.electrical.factory != 220 || confirm220 else { return }
        }
        session.maintenanceBusy = true
        let previous = UIApplication.shared.isIdleTimerDisabled
        // Keep the screen awake through the entire task, including either machine restart.
        UIApplication.shared.isIdleTimerDisabled = true
        if transferOnly {
            session.verifiedTransferHost = nil
            if mode == .install { session.verifiedInstallTransferHost = nil }
        }
        message = transferOnly ? "Preparing transfer-only test" : checkOnly ? "Checking compatibility" : "Verifying local journal backup"
        task = Task { @MainActor in
            defer { task = nil; session.maintenanceBusy = false; UIApplication.shared.isIdleTimerDisabled = previous }
            do {
                if transferOnly {
                    try await MaintenanceRemovalTool.transferOnly(host:selected, includeInstall:mode == .install) { pass, file, total in
                        message = "Transfer check \(pass) of 3, file \(file) of \(total). Keep Companion open."
                    }
                    session.verifiedTransferHost = selected
                    if mode == .install { session.verifiedInstallTransferHost = selected }
                    message = "Passed 3 of 3. Each copy matched the checksum and was deleted."
                } else if checkOnly {
                    preflight = try await MaintenanceInstaller.check(host:selected)
                    checkedHost = selected
                    message = "Compatibility verified. Review the readings before installing."
                } else {
                    guard session.journalsLoaded, session.recordingError == nil, session.pendingShot == nil else { throw MaintenanceError("Resolve unfinished journal data before proceeding.") }
                    let library = try RecipeLibrary.load(from:RecipeLibrary.location())
                    let data = try HouseholdArchive(library:library,shots:session.liveShots).data()
                    try RecoveryVault.local().save(data,kind:.journal)
                    if mode == .removal {
                        try await MaintenanceRemoval.run(host:selected,clean:clean) { message = $0 }
                        if clean && address == selected { token = ""; fingerprint = "" }
                    } else {
                        let pair: SavedPairing
                        if mode == .install, let prior = preflight { pair = try await MaintenanceInstaller.install(host:selected,prior:prior) { message = $0 } }
                        else { pair = try await MaintenanceInstaller.pair(host:selected) }
                        address = pair.address; token = pair.token; fingerprint = pair.fingerprint
                        message = mode == .install ? "Installation and pairing verified. Return to Secure Link to connect read-only." : "Pairing verified and saved. Return to Secure Link to connect read-only."
                    }
                    completed = true
                }
            } catch {
                if mode != .pair, !checkOnly {
                    session.verifiedTransferHost = nil
                    if mode == .install { session.verifiedInstallTransferHost = nil }
                }
                if let e = error as? MaintenanceError { message = e.message }
                else { message = "Operation stopped or verification failed. Keep the app's backup; check saved recovery before retrying." }
                preflight = nil
                do {
                    pending = try RemovalState.load()
                    if mode == .install, try MaintenanceInstaller.pending() { blocked = true }
                } catch { blocked = true }
                if Task.isCancelled, transferOnly {
                    message = "Transfer test interrupted. Run all three checks again before proceeding."
                } else if Task.isCancelled {
                    if mode == .removal, pending != nil, !blocked {
                        message = "Removal paused at the saved step. Tap Resume removal, then keep Companion open and the iPhone unlocked."
                    } else if !blocked {
                        message = "Operation interrupted. Keep Companion open and the iPhone unlocked for the whole operation."
                    }
                }
            }
        }
        #endif
    }
}
