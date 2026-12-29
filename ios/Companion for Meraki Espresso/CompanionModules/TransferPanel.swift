import SwiftUI
import UniformTypeIdentifiers

struct TransferPanel: View {
    @ObservedObject var session: SecureLinkSession
    @Binding var library: RecipeLibrary
    @ObservedObject var care: CareJournal
    let ready: Bool
    @State private var importing = false
    @State private var plan: ImportPlan?
    @State private var share: ExportFile?
    @State private var folder: URL?
    @State private var message: String?
    private struct ExportFile: Identifiable {
        let id = UUID()
        let url: URL
    }
    private var available: Bool { ready && !session.active && session.pendingShot == nil }
    private var complete: Bool { session.journalsLoaded && session.recordingError == nil }

    var body: some View {
        DisclosureGroup("Backup & household sharing") {
            VStack(alignment: .leading, spacing: 12) {
                Text("Save a JSON backup to Files or send it by AirDrop. On the receiving device, save to Files and choose Import below.")
                Text("Files are unencrypted. Full backups include live shots, journal notes, recipes, beans, bag photos and Care history. Pairing, diagnostics and test data stay on this device.")
                    .foregroundStyle(.secondary)
                Text("Imports add missing items and fill missing bag dates. Matching shot IDs, duplicate names and conflicts keep local values. A fresh recipe library restores the saved selection.")
                    .foregroundStyle(.secondary)
                if !available { Text("Stop recording and simulation, disconnect and load your recipes first.") }
                if !complete { Text("Journal unavailable. Only recipe export is available.") }
                Group {
                    Button("Back up shots, recipes and Care") { export(recipes: true, shots: true) }
                        .disabled(!complete || !care.ready)
                    Button("Share recipes and beans") { export(recipes: true, shots: false) }
                    Button("Share live shots") { export(recipes: false, shots: true) }
                        .disabled(!complete || session.liveShots.isEmpty)
                    Button("Export shot statistics (CSV)") { export(recipes: false, shots: true, csv: true) }
                        .disabled(!complete || session.liveShots.isEmpty)
                    Button("Import or restore from Files") { importing = true }
                        .disabled(!complete)
                }.buttonStyle(.bordered).disabled(!available)
                if let message { Text(message).font(.callout) }
            }.font(.subheadline).frame(maxWidth: .infinity, alignment: .leading).padding(.top, 10)
        }
        .padding().background(Color.secondary.opacity(0.08), in: RoundedRectangle(cornerRadius: 14))
        .sheet(item: $share, onDismiss: {
            if let folder { try? FileManager.default.removeItem(at: folder) }
            folder = nil
        }) { file in DiagnosticShare(url: file.url) }
        .fileImporter(isPresented: $importing, allowedContentTypes: [.json]) { result in
            do {
                let url = try result.get()
                let scoped = url.startAccessingSecurityScopedResource()
                defer { if scoped { url.stopAccessingSecurityScopedResource() } }
                let handle = try FileHandle(forReadingFrom: url)
                defer { try? handle.close() }
                let archive = try HouseholdArchive.read(handle.read(upToCount: HouseholdArchive.limit + 1) ?? Data())
                let file = try RecipeLibrary.location()
                plan = try ImportPlan(archive, local: library, current: session.liveShots,
                                      fresh: !FileManager.default.fileExists(atPath: file.path),
                                      localCare: care.ready ? care.history : nil)
            } catch { message = error.localizedDescription }
        }
        .alert("Review import", isPresented: Binding(get: { plan != nil },
            set: { if !$0 { plan = nil } }), presenting: plan) { review in
            Button("Import") {
                do {
                    guard available, complete, review.prior == library else { throw HouseholdArchive.Problem.changed }
                    if let priorCare = review.priorCare, !care.ready || priorCare != care.history {
                        throw HouseholdArchive.Problem.changed
                    }
                    try review.commit(root: RecipeLibrary.location().deletingLastPathComponent(), current: session.liveShots)
                    library = review.proposed
                    if let imported = review.proposedCare { care.didImport(imported) }
                    session.liveShots = (session.liveShots + review.additions).sorted { $0.capturedAt > $1.capturedAt }
                    message = "Import complete. " + review.summary
                } catch { message = error.localizedDescription }
            }
            Button("Cancel", role: .cancel) {}
        } message: { review in Text(review.summary) }
    }

    private func export(recipes: Bool, shots: Bool, csv: Bool = false) {
        guard available, !shots || complete, !(recipes && shots) || care.ready else { return }
        let fm = FileManager.default
        let temp = fm.temporaryDirectory.appendingPathComponent(UUID().uuidString)
        do {
            let archive = HouseholdArchive(library: recipes ? library : nil, shots: shots ? session.liveShots : [],
                                           care: recipes && shots ? care.history : nil)
            let data = csv ? HouseholdArchive.csv(session.liveShots) : try archive.data()
            let description = recipes && shots ? "Companion-Shots-Recipes-and-Care-Backup"
                : recipes ? "Companion-Recipes-and-Beans" : "Companion-Live-Shots"
            let name = csv ? "Companion-Shot-statistics.csv" : ExportFilename.dated(description) + ".json"
            let url = temp.appendingPathComponent(name)
            try fm.createDirectory(at: temp, withIntermediateDirectories: true)
            try data.write(to: url, options: [.atomic, .completeFileProtection])
            folder = temp
            message = nil
            share = ExportFile(url: url)
        } catch {
            try? fm.removeItem(at: temp)
            message = error.localizedDescription
        }
    }
}
