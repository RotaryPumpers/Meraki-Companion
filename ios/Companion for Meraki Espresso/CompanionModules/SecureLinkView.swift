import SwiftUI
import Foundation
import UIKit
import UniformTypeIdentifiers

struct SecureLinkView: View {
    @Environment(\.dismiss) private var dismiss
    @ObservedObject var session: SecureLinkSession
    @Binding var address: String
    @Binding var token: String
    @Binding var fingerprint: String
    var guided = false
    @StateObject private var wifi = SetupWiFi()
    @State private var checkpoint: String?
    @State private var recoveryNote: String?
    @State private var scanning = false
    @State private var confirmReplacement = false
    @State private var savingSession: UUID?
    @State private var inputMessage: String?
    @State private var showImporter = false
    @State private var savedPairingExists = false
    @State private var storageMessage: String?
    @State private var showForgetConfirmation = false

    var body: some View {
        CompanionNavigation {
            Form {
                if guided { introduction }
                if guided && session.active {
                    Section("Connection") {
                        Text(session.status)
                        if let storageMessage { Text(storageMessage) }
                        if savingSession != nil { Text("Waiting for the first verified reading…") }
                    }
                }
                Section {
                    TextField("Machine IP address", text: $address)
                        .keyboardType(.decimalPad)
                        .textInputAutocapitalization(.never)
                        .autocorrectionDisabled()
                        .disabled(session.active)
                    if !guided { manualFields }
                    Button { scanning = true } label: {
                        Label("Scan pairing QR code", systemImage: "qrcode.viewfinder")
                    }.disabled(session.active)
                    Button("Load pairing file") { showImporter = true }
                        .disabled(session.active)
                    #if targetEnvironment(simulator)
                    Button("Load simulator pairing file") { loadSimulatorPairing() }
                        .disabled(session.active)
                    #endif
                    Button("Paste pairing JSON") { pastePairing() }
                        .disabled(session.active)
                    if guided {
                        DisclosureGroup("Enter pairing details manually") { manualFields }
                    }
                    if let inputMessage {
                        Text(inputMessage).font(.caption)
                    }
                    if guided && !session.active {
                        Button("Connect and save pairing") {
                            do {
                                if try PairingStore.load() != nil { confirmReplacement = true }
                                else { beginPairing() }
                            } catch { inputMessage = "Unlock this device to check the saved pairing first." }
                        }.disabled(wifi.connected != true || !candidate.valid)
                    }
                    Button(session.active ? "Disconnect" : "Connect read-only") {
                        inputMessage = nil
                        if session.active { savingSession = nil; session.stop() }
                        else {
                            session.start(address: address.trimmingCharacters(in: .whitespacesAndNewlines),
                                          token: token.trimmingCharacters(in: .whitespacesAndNewlines),
                                          fingerprint: fingerprint.trimmingCharacters(in: .whitespacesAndNewlines))
                        }
                    }
                    .companionSemibold()
                } header: {
                    Text(guided ? "Pair with an existing machine" : "Machine connection")
                } footer: {
                    if guided {
                        Text("Connect and save waits for a verified live reading. Connect read-only leaves your saved pairing alone.")
                    } else {
                        Text("Use an existing Companion installation on your own machine. Disconnect other recorders first. Pairing stays in memory unless you explicitly save it to this device’s Keychain. The last verified IP address is remembered locally. Close this sheet to see the live dashboard; Disconnect stops listening.")
                    }
                }

                Section {
                    if savedPairingExists {
                        Label("Pairing saved on this device", systemImage: "lock.shield")
                            .foregroundStyle(Color.green)
                        Button("Use saved pairing") { restoreSavedPairing(force: true) }
                            .disabled(session.active)
                    }
                    Button(savedPairingExists ? "Update saved pairing" : "Remember verified pairing") {
                        saveVerifiedPairing()
                    }
                    .disabled(!session.active || session.reading == nil || session.replayMode)
                    Button("Forget saved pairing", role: .destructive) {
                        showForgetConfirmation = true
                    }
                    .disabled(session.active)
                    if let storageMessage {
                        Text(storageMessage).font(.caption).foregroundStyle(.secondary)
                    }
                } header: {
                    Text("Saved pairing")
                } footer: {
                    Text("Connect successfully before saving. Saved credentials stay on this device; after a live network interruption the app retries up to three times while open. Disconnect cancels retries. Disconnect before forgetting.")
                }
                
                Section("Connection") {
                    Label(session.status, systemImage: session.reading == nil ? "link" : "checkmark.shield")
                        .foregroundStyle(session.reading == nil ? Color.primary : Color.green)
                    if let build = session.build { CompanionLabeledContent("Display", value: build) }
                    CompanionLabeledContent("Validated readings", value: String(session.accepted))
                }

                Section {
                    if let r = session.reading {
                        CompanionLabeledContent("Activity", value: r.activity)
                        CompanionLabeledContent("Cup weight", value: units(r.cupWeight, "g"))
                        CompanionLabeledContent("Grind weight", value: units(r.grindWeight, "g"))
                        CompanionLabeledContent("Brew boiler", value: units(r.brewBoiler, "°C"))
                        CompanionLabeledContent("Group head", value: units(r.groupHead, "°C"))
                        CompanionLabeledContent("Steam boiler", value: units(r.steamBoiler, "°C"))
                        CompanionLabeledContent("Water in", value: r.waterRate.map { units($0, "ml/s", digits: 2) } ?? "—")
                        CompanionLabeledContent("No water flow flag", value: r.noWaterFlow ? "Reported" : "Not reported")
                    } else {
                        Text("No live readings").foregroundStyle(.secondary)
                    }
                } header: {
                    Text("Live machine readings")
                } footer: {
                    Text("Live display-cache measurements; not synchronized sensors or a puck temperature. Qualifying continuous extractions are recorded locally for owner review.")
                }
            }
            .navigationTitle(guided ? "Machine setup" : "Secure Link")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .confirmationAction) {
                    Button("Done") { dismiss() }.disabled(savingSession != nil || session.maintenanceBusy)
                }
            }

        }
        .interactiveDismissDisabled(savingSession != nil || session.maintenanceBusy)
        .fullScreenCover(isPresented: $scanning) {
            PairingScanner { value in
                scanning = false
                guard let value, !session.active else { return }
                do { applyPairing(try SecureLinkPairing.scanned(value)) }
                catch { inputMessage = "That isn’t a valid Companion pairing code. Your saved pairing is unchanged." }
            }
        }
        .confirmationDialog("Replace saved pairing after verification?", isPresented: $confirmReplacement, titleVisibility: .visible) {
            Button("Verify and replace") { beginPairing() }
            Button("Cancel", role: .cancel) {}
        }
        .companionOnChange(of: session.reading != nil) { ready in
            guard PairingCheck.canSave(request: savingSession, session: session.sessionID,
                                       active: session.active, live: ready, replay: session.replayMode) else { return }
            savingSession = nil
            guard let checkpoint else { return }
            saveVerifiedPairing(protectedBy: checkpoint)
        }
        .companionOnChange(of: session.active) { active in
            if !active && guided { checkInterruptedSetup() }
            if !active && savingSession != nil {
                savingSession = nil
                storageMessage = "Pairing was not saved. Check Wi-Fi and the machine address."
            }
        }
        .fileImporter(isPresented: $showImporter, allowedContentTypes: [.json]) { result in
            importPairing(result)
        }
        .confirmationDialog("Forget saved Secure Link pairing?", isPresented: $showForgetConfirmation, titleVisibility: .visible) {
            Button("Forget pairing", role: .destructive) { forgetPairing() }
            Button("Cancel", role: .cancel) { }
        }
         .onAppear {
            restoreSavedPairing(force: false)
            if guided { checkInterruptedSetup() }
        }
    }

    @ViewBuilder private var manualFields: some View {
        SecureField("Pairing token", text: $token)
            .textInputAutocapitalization(.never)
            .autocorrectionDisabled()
            .disabled(session.active)
        SecureField("Certificate SHA-256", text: $fingerprint)
            .textInputAutocapitalization(.never)
            .autocorrectionDisabled()
            .disabled(session.active)
    }

    private var introduction: some View {
        Group {
            if let recoveryNote {
                Section("Pairing recovery") {
                    Text(recoveryNote)
                    if savedPairingExists && !session.active {
                        Button("Load saved pairing") { restoreSavedPairing(force: true) }
                    }
                }
            }
            Section("On this device") {
                if let connected = wifi.connected {
                    Label(connected ? "Wi-Fi connected" : "Join your home Wi-Fi in Settings", systemImage: connected ? "wifi" : "wifi.slash")
                } else { Text("Checking Wi-Fi…") }
                if savedPairingExists { Label("Pairing saved on this device", systemImage: "lock.shield") }
                if !savedPairingExists {
                    Text("First time on this device?").font(.headline)
                    Text("Install Secure Link on your machine or pair with an existing installation below.")
                    Text("1. Join the machine’s Wi-Fi network and disconnect other recorders.")
                    Text("2. Scan the pairing code or load your pairing file below.")
                    Text("3. Tap Connect and save pairing. Companion backs up your shots and recipes before it checks the connection.")
                } else {
                    Text("Use the same Wi-Fi as your machine. Disconnect any other recorder first.").font(.subheadline)
                }
            }
            MachineCheckSection(session: session, ready: candidate.valid, wifi: wifi.connected == true) {
                let pair = candidate
                guard !session.active, !session.replayMode, pair.valid, wifi.connected == true else { return }
                savingSession = nil
                inputMessage = nil
                storageMessage = nil
                session.start(address: pair.address, token: pair.token, fingerprint: pair.fingerprint)
            }
            Section {
                NavigationLink("Recovery & checks") { RecoveryView(session: session) }
                NavigationLink("Installation simulation") { PracticeView() }
                NavigationLink("Install Companion") {
                    MaintenanceView(session: session, address: $address, token: $token, fingerprint: $fingerprint, mode: .install)
                }
                NavigationLink("Pair this phone") {
                    MaintenanceView(session: session, address: $address, token: $token, fingerprint: $fingerprint, mode: .pair)
                }
                NavigationLink("Remove Companion") {
                    MaintenanceView(session: session, address: $address, token: $token, fingerprint: $fingerprint, mode: .removal)
                }
            } footer: { Text("Disconnect to use setup or recovery tools. Machine changes require explicit confirmation.") }
            .disabled(session.active || session.maintenanceBusy || session.replayMode)
        }
    }

    private var candidate: SavedPairing {
        SavedPairing(address: address.trimmingCharacters(in: .whitespacesAndNewlines),
                     token: token.trimmingCharacters(in: .whitespacesAndNewlines),
                     fingerprint: fingerprint.trimmingCharacters(in: .whitespacesAndNewlines))
    }

    private func checkInterruptedSetup() {
        do {
            let copy = try SetupRecovery(vault: RecoveryVault.local()).pending()
            recoveryNote = copy == nil ? nil : "Setup stopped before confirmation. Your backup passed verification. Check Saved pairing before trying again. No automatic retry will run when you reopen setup."
        } catch {
            recoveryNote = "Couldn’t verify the setup backup. Unlock this device and check Recovery & checks. Connect and save will require a verified copy."
        }
    }

    private func beginPairing() {
        let pair = candidate
        guard pair.valid, !session.active, !session.replayMode, wifi.connected == true else { return }
        inputMessage = nil
        storageMessage = nil
        do {
            guard session.journalsLoaded, session.recordingError == nil, session.pendingShot == nil else {
                inputMessage = "Wait for the journal to load and resolve any unfinished shot before pairing."
                return
            }
            let recipes = try RecipeLibrary.load(from: RecipeLibrary.location())
            let data = try HouseholdArchive(library: recipes, shots: session.liveShots).data()
            checkpoint = try SetupRecovery(vault: RecoveryVault.local()).prepare(data)
            recoveryNote = nil
            storageMessage = "Shots and recipes backed up and verified."
        } catch {
            inputMessage = "Couldn’t verify a backup. Check storage and Recovery & checks. Pairing hasn’t changed."
            return
        }
        session.start(address: pair.address, token: pair.token, fingerprint: pair.fingerprint)
        if session.active { savingSession = session.sessionID } else { checkInterruptedSetup() }
    }

    private func importPairing(_ result: Result<URL, Error>) {
        guard !session.active else { return }
        do {
            let url = try result.get()
            let scoped = url.startAccessingSecurityScopedResource()
            defer { if scoped { url.stopAccessingSecurityScopedResource() } }
            applyPairing(try PairingImport.read(url))
        } catch {
            inputMessage = "Unable to import pairing. Choose a valid Secure Link JSON file."
        }
    }

    #if targetEnvironment(simulator)
    private func loadSimulatorPairing() {
        // Simulator testing only: the owner places a temporary private copy here
        // using the simulator container path. Never open files outside the sandbox.
        let url = FileManager.default.temporaryDirectory
            .appendingPathComponent("secure-link-pairing.json", isDirectory: false)
        do {
            let pair = try PairingImport.read(url)
            // Remove only our own simulator staging copy.
            try FileManager.default.removeItem(at: url)
            applyPairing(pair)
        } catch {
            inputMessage = "Could not load or remove the temporary pairing file. Check the simulator file path."
        }
    }

    #endif

    private func pastePairing() {
        guard !session.active,
              let text = UIPasteboard.general.string, text.utf8.count <= PairingImport.limit,
              let data = text.data(using: .utf8),
              let pair = try? PairingImport.decode(data) else {
            inputMessage = "Clipboard does not contain a valid Secure Link pairing JSON."
            return
        }
        applyPairing(pair)
    }

    private func applyPairing(_ pair: SecureLinkPairing) {
        guard !session.active else { return }
        storageMessage = nil
        token = pair.token
        fingerprint = pair.certificateSHA256
        address = pair.address ?? ""
        inputMessage = privateLANAddress(address) ? "Pairing and address loaded. Ready to connect." : "Pairing loaded. Enter the machine IP address."
    }

    private func restoreSavedPairing(force: Bool) {
        guard !session.active else { return }
        do {
            guard let saved = try PairingStore.load() else {
                savedPairingExists = false
                if force { storageMessage = "No saved pairing." }
                return
            }
            savedPairingExists = true
            if force || (token.isEmpty && fingerprint.isEmpty) {
                address = saved.address
                token = saved.token
                fingerprint = saved.fingerprint
                inputMessage = "Saved pairing loaded. Tap Connect read-only."
                storageMessage = nil
            }
        } catch {
            storageMessage = "Saved pairing could not be read. You can still import and connect manually."
        }
    }

    private func saveVerifiedPairing(protectedBy name: String? = nil) {
        guard session.active, session.reading != nil, !session.replayMode else { return }
        guard let verified = session.credentials else { return }
        let pair = SavedPairing(address: verified.address, token: verified.token, fingerprint: verified.fingerprint)
        do {
            if let name {
                do { try SetupRecovery(vault: RecoveryVault.local()).verify(name) }
                catch {
                    storageMessage = "Backup verification failed. Pairing unchanged. Disconnect and retry setup."
                    return
                }
            }
            try PairingStore.save(pair)
            guard let saved = try PairingStore.load(), saved.address == pair.address,
                  saved.token == pair.token, saved.fingerprint == pair.fingerprint else {
                storageMessage = "Could not confirm the saved pairing. Check Saved pairing before continuing."
                return
            }
            savedPairingExists = true
            storageMessage = "Verified pairing saved in this device’s Keychain."
            if let name {
                do {
                    try SetupRecovery(vault: RecoveryVault.local()).finish(name)
                    checkpoint = nil
                    recoveryNote = nil
                } catch {
                    storageMessage = "Pairing saved. Couldn’t clear the recovery reminder. Check Saved pairing before retrying."
                }
            }
        } catch {
            storageMessage = "Could not save to Keychain. Your current connection is unaffected."
        }
    }

    private func forgetPairing() {
        guard !session.active else { return }
        do {
            try PairingStore.forget()
            savedPairingExists = false
            token = ""
            fingerprint = ""
            storageMessage = "Saved pairing removed. Import a new pairing file to reconnect."
        } catch {
            storageMessage = "Could not remove saved pairing. Try again."
        }
    }

    private func units(_ value: Double, _ unit: String, digits: Int = 1) -> String {
        "\(value.formatted(.number.precision(.fractionLength(digits)))) \(unit)"
    }
}
