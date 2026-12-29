import SwiftUI
import UIKit

struct RecipeApplyView: View {
    let recipe: Recipe
    @ObservedObject var session: SecureLinkSession
    let selectRecipe: () throws -> Void

    @Environment(\.dismiss) private var dismiss
    @Environment(\.scenePhase) private var scenePhase
    @State private var pair: SavedPairing?
    @State private var target: RecipeMachineSettings?
    @State private var preview: RecipeMachineSettings?
    @State private var pending: PendingRecipeSetting?
    @State private var checking: RecipeSetting?
    @State private var confirmed: [RecipeSetting] = []
    @State private var task: Task<Void, Never>?
    @State private var message: String?
    @State private var completed = false
    @State private var showRecoveryReview = false
    @State private var manualReviewAvailable = false

    private var current: RecipeMachineSettings? {
        pair.flatMap { session.readyRecipeSettings(for: $0) }
    }

    var body: some View {
        NavigationView {
            Form {
                if let pending {
                    Section("Previous Apply") {
                        Text("\(pending.field.label) needs verification.")
                        Button("Check saved result") { checkResult(pending) }
                            .disabled(task != nil || pair == nil || session.maintenanceBusy)
                        if manualReviewAvailable {
                            Button("I checked the settings on the Meraki") { showRecoveryReview = true }
                                .disabled(task != nil || current == nil)
                        }
                    }
                } else if let target {
                    Section(recipe.name) {
                        ForEach(RecipeSetting.allCases, id: \.self) { field in
                            VStack(alignment: .leading, spacing: 4) {
                                Text(field.label).font(.headline)
                                HStack {
                                    if let preview {
                                        Text(field.formatted(preview[field]))
                                        Image(systemName: "arrow.right").accessibilityLabel("to")
                                    }
                                    Text(field.formatted(target[field]))
                                    Spacer()
                                    if confirmed.contains(field) {
                                        Label("Verified", systemImage: "checkmark.circle.fill")
                                    } else if checking == field {
                                        ProgressView().accessibilityLabel("Verifying")
                                    }
                                }
                            }
                        }
                    }
                    if !completed && task == nil {
                        Section {
                            if let preview, current == preview {
                                Button("Apply to Meraki") { apply(target, from: preview) }.buttonStyle(.borderedProminent)
                                Text("Leave the Meraki idle on its Home screen. Secure Link pauses while settings are applied.")
                            } else if current != nil {
                                Button("Preview current settings") { preview = current; message = nil }
                            } else {
                                Text("Wait for verified idle readings to preview the current settings.")
                            }
                        }
                    }
                }
                if pair != nil, !session.active, task == nil, !completed {
                    Section {
                        Button("Connect Secure Link") { connect() }.disabled(session.maintenanceBusy)
                    }
                }
                if task != nil || message != nil {
                    Section("Status") {
                        if let message { Text(message) }
                        if task != nil { ProgressView() }
                    }
                }
            }
            .navigationTitle("Apply Recipe")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Done") { dismiss() }.disabled(task != nil)
                }
            }
        }
        .navigationViewStyle(.stack)
        .interactiveDismissDisabled(task != nil)
        .onAppear { prepare() }
        .onChange(of: scenePhase) { phase in if phase != .active { task?.cancel() } }
        .onDisappear { task?.cancel() }
        .confirmationDialog("Clear the saved Apply result?", isPresented: $showRecoveryReview) {
            Button("Clear result and preview again") { clearReviewedResult() }
            Button("Cancel", role: .cancel) {}
        } message: {
            Text("Use this after checking the Meraki’s displayed settings. To make any further changes, review and confirm a new preview.")
        }
    }

    private func prepare() {
        do {
            pending = try PendingRecipeSetting.load()
            pair = try PairingStore.load()
            if pair == nil { message = "Save your Meraki pairing in Secure Link before applying recipes." }
            target = try RecipeMachineSettings(recipe: recipe)
            preview = current
        } catch { message = error.localizedDescription }
    }

    private func connect() {
        guard scenePhase == .active, let pair else { return }
        session.start(address: pair.address, token: pair.token, fingerprint: pair.fingerprint)
    }

    private func apply(_ target: RecipeMachineSettings, from preview: RecipeMachineSettings) {
        guard scenePhase == .active, task == nil, let pair, current == preview else {
            message = "The live settings changed. Preview the Meraki again."
            return
        }
        confirmed = []
        session.maintenanceBusy = true
        session.stop()
        let wasAwake = UIApplication.shared.isIdleTimerDisabled
        UIApplication.shared.isIdleTimerDisabled = true
        task = Task { @MainActor in
            defer {
                checking = nil
                UIApplication.shared.isIdleTimerDisabled = wasAwake
                session.maintenanceBusy = false
                task = nil
                if completed && scenePhase == .active && !Task.isCancelled { connect() }
            }
            do {
                try await RecipeApply.apply(target, from: preview, pair: pair) { field in
                    checking = field
                    message = "Checking \(field.label.lowercased()) on the Meraki…"
                } verified: { field in
                    confirmed.append(field)
                }
                completed = true
                message = "The Meraki verified all three settings."
                do { try selectRecipe() }
                catch { message = "The Meraki verified all three settings. The recipe selection could not be saved on this device." }
            } catch {
                pending = try? PendingRecipeSetting.load()
                self.preview = nil
                let detail = error is CancellationError ? "Apply paused." : error.localizedDescription
                message = "\(confirmed.count) of 3 settings verified. \(detail)"
            }
        }
    }

    private func checkResult(_ pending: PendingRecipeSetting) {
        guard scenePhase == .active, task == nil, !session.maintenanceBusy, let pair else { return }
        session.maintenanceBusy = true
        task = Task { @MainActor in
            defer { session.maintenanceBusy = false; task = nil }
            do {
                try await RecipeApply.check(pending, pair: pair)
                self.pending = nil
                manualReviewAvailable = false
                preview = nil
                message = "\(pending.field.label) was verified. Preview current settings before applying again."
            } catch {
                manualReviewAvailable = true
                message = error.localizedDescription
            }
        }
    }

    private func clearReviewedResult() {
        guard task == nil, current != nil else { return }
        do {
            try PendingRecipeSetting.clear()
            pending = nil
            manualReviewAvailable = false
            preview = current
            message = nil
        } catch { message = error.localizedDescription }
    }
}
