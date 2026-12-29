import SwiftUI
import UniformTypeIdentifiers

private struct CopyDocument: FileDocument {
    static var readableContentTypes: [UTType] { [.json] }
    let data: Data
    init(data: Data) { self.data = data }
    init(configuration: ReadConfiguration) throws {
        guard let value = configuration.file.regularFileContents else { throw RecoveryVault.Failure.invalid }
        data = value
    }
    func fileWrapper(configuration: WriteConfiguration) throws -> FileWrapper {
        FileWrapper(regularFileWithContents: data)
    }
}

struct RecoveryView: View {
    @ObservedObject var session: SecureLinkSession
    @State private var copies: [RecoveryVault.Copy] = []
    @State private var message: String?
    @State private var package = false
    @State private var choosing = false
    @State private var exporting = false
    @State private var exportName = ""
    @State private var document: CopyDocument?
    @State private var packageResult: String?
    private let referenceOK = PackageCheck.trusted()

    var body: some View {
        Form {
            Section {
                Button("Back up my shots and recipes") {
                    do {
                        guard !session.active, session.journalsLoaded, session.recordingError == nil,
                              session.pendingShot == nil else { throw HouseholdArchive.Problem.incomplete }
                        let recipes = try RecipeLibrary.load(from: RecipeLibrary.location())
                        let data = try HouseholdArchive(library: recipes, shots: session.liveShots).data()
                        try RecoveryVault.local().save(data, kind: .journal)
                        message = "Saved and checked \(session.liveShots.count) live shots, \(recipes.all.count) recipes and \(recipes.beans.count) beans."
                        reload()
                    } catch { message = error.localizedDescription }
                }
                Button("Import original startup backup") { package = false; choosing = true }
                if let message { Text(message).font(.callout) }
            } header: { Text("Recovery backups") } footer: {
                Text("The first option saves your journal, recipes and bean photos on this device. Pairing stays in Keychain. The second accepts an original startup JSON backup from Android. Native installation saves the original startup before staging.")
            }
            Section {
                if copies.isEmpty { Text("No recovery copies on this device.").foregroundStyle(.secondary) }
                ForEach(copies) { item in
                    VStack(alignment: .leading, spacing: 6) {
                        Text(item.kind == .startup ? "Original startup" : "Shots and recipes").font(.headline)
                        Text(item.date.formatted(date: .abbreviated, time: .standard)).font(.caption)
                        Button("Verify and save to Files") {
                            do {
                                document = CopyDocument(data: try RecoveryVault.local().read(item))
                                let description = item.kind == .startup ? "Meraki-Original-Startup-Backup" : "Companion-Shots-and-Recipes-Backup"
                                exportName = ExportFilename.dated(description, at: item.date)
                                exporting = true
                            } catch { message = error.localizedDescription }
                        }.buttonStyle(.borderless)
                    }
                }
            } header: { Text("Private copies") } footer: {
                Text("Exported files are unencrypted. Keep them private. To recover missing shots or recipes, save a copy to Files, then choose Care → Backup & household sharing → Import. Restoring machine software is unavailable.")
            }
            Section {
                Label(referenceOK ? "Signed file list verified" : "File list rejected",
                      systemImage: referenceOK ? "checkmark.shield" : "exclamationmark.triangle")
                Text("Android Build 169 · Beta 0.3.0 · 9 files").font(.caption)
                Button("Check a machine package ZIP") { package = true; choosing = true }
                    .disabled(!referenceOK)
                Text(packageResult ?? "No ZIP checked in this session.").font(.callout)
            } header: { Text("Package verification") } footer: {
                Text("Checks the exact Android machine package without unpacking or running it. A match does not establish compatibility with your machine.")
            }
        }
        .navigationTitle("Recovery & checks").navigationBarTitleDisplayMode(.inline)
        .onAppear { reload() }
        .fileExporter(isPresented: $exporting, document: document, contentType: .json, defaultFilename: exportName) { result in
            document = nil
            switch result {
            case .success: message = "Verified and saved to Files."
            case .failure: message = "Export did not finish. Your private copy is still available."
            }
        }
        .fileImporter(isPresented: $choosing, allowedContentTypes: package ? [.zip] : [.json]) { result in
            do {
                let url = try result.get()
                let scoped = url.startAccessingSecurityScopedResource()
                defer { if scoped { url.stopAccessingSecurityScopedResource() } }
                let file = try FileHandle(forReadingFrom: url)
                defer { try? file.close() }
                let limit = package ? PackageCheck.size : 65536
                let data = try file.read(upToCount: limit + 1) ?? Data()
                guard data.count <= limit, try file.read(upToCount: 1)?.isEmpty != false else { throw RecoveryVault.Failure.invalid }
                if package {
                    packageResult = PackageCheck.matches(data) ? "Verified. Exact match for Beta 0.3.0." : "Rejected. Package differs from the approved ZIP."
                } else {
                    try RecoveryVault.local().save(data, kind: .startup)
                    message = "Original startup backup verified and saved. Machine ownership cannot be checked from this file."
                    reload()
                }
            } catch {
                if package { packageResult = "Package could not be verified." }
                else { message = "Startup backup could not be verified or saved. Existing copies are unchanged." }
            }
        }
    }

    private func reload() {
        do { copies = try RecoveryVault.local().copies() }
        catch { message = "Unlock your device to check saved backups." }
    }
}

struct PracticeView: View {
    @State private var run = InstallPractice(.normal)
    var body: some View {
        Form {
            Section {
                Label("Simulation only", systemImage: "eye")
                Text("No connection to a machine. No software will be installed.")
            }
            Section {
                Picker("Scenario", selection: Binding(get: { run.scenario }, set: { run = InstallPractice($0) })) {
                    ForEach(InstallPractice.Scenario.allCases, id: \.self) { Text($0.rawValue).tag($0) }
                }.pickerStyle(.menu)
                Text(run.stage.rawValue).font(.headline)
                Text(run.detail)
                if !run.ended {
                    Button(run.stage == .start ? "Start simulation" : "Next step") { run.advance() }
                }
                if run.stage != .start { Button("Reset simulation") { run = InstallPractice(run.scenario) } }
            } footer: { Text("The rehearsal uses the signed release list and a temporary practice file. Check an actual ZIP separately in Recovery & checks.") }
        }.navigationTitle("Installation simulation").navigationBarTitleDisplayMode(.inline)
    }
}
