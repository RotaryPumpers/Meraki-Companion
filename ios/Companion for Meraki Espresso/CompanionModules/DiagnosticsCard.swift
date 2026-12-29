import SwiftUI
import UIKit

struct DiagnosticsCard: View {
    @ObservedObject var session: SecureLinkSession
    @State private var showing = false

    var body: some View {
        VStack(alignment: .leading, spacing: 10) {
            Label("Secure Link diagnostics", systemImage: "waveform.path.ecg").font(.headline)
            if let warning = session.historyWarning { Text(warning).foregroundStyle(.orange) }
            Text(session.active ? "Disconnect or finish replay to review and export." :
                "Review connection history and partial recordings. Export a private ZIP to Files or AirDrop.")
                .font(.subheadline).foregroundStyle(.secondary)
            Button("History & Export Diagnostics") { showing = true }
                .disabled(session.active)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding()
        .background(Color.secondary.opacity(0.1), in: RoundedRectangle(cornerRadius: 18))
        .sheet(isPresented: $showing) { DiagnosticReview() }
    }
}

private struct DiagnosticReview: View {
    @Environment(\.dismiss) private var dismiss
    @State private var snapshot: DiagnosticSnapshot?
    @State private var failed = false
    @State private var exporting = false
    @State private var share: SharedArchive?
    @State private var temporaryFolder: URL?

    var body: some View {
        CompanionNavigation {
            List {
                if let data = snapshot {
                    Section {
                        Button {
                            export(data)
                        } label: {
                            Label(exporting ? "Preparing ZIP…" : "Export Diagnostics",
                                  systemImage: "square.and.arrow.up")
                        }.disabled(exporting)
                        Text("\(data.readings.reduce(0) { $0 + $1.count }) readings · \(data.events.count) events")
                        if !data.timings.isEmpty {
                            Text("\(data.stalls.count) delivery stalls · \(data.stalls.filter { $0.near38Seconds }.count) near 38 s apart")
                                .font(.subheadline)
                            Text("A stall adds at least one second beyond the machine’s sample interval. The ZIP includes detailed timings.")
                                .font(.footnote).foregroundStyle(.secondary)
                        }
                        if data.skipped > 0 { Text("\(data.skipped) unreadable samples skipped.") }
                    } footer: {
                        Text("Includes times, measurements, partial curves and connection events. Excludes pairing, addresses and the shot journal. Keeps 300 events and 24 recent log segments, plus any older 0.5.6 logs.")
                    }
                    Section("Interrupted recordings") {
                        if data.traces.isEmpty { Text("No partial recordings found.") }
                        ForEach(data.traces.reversed()) { trace in
                            NavigationLink(destination: TraceDetail(trace: trace)) {
                                VStack(alignment: .leading) {
                                    Text(trace.activity).font(.headline)
                                    Text(trace.date.formatted(date: .abbreviated, time: .standard))
                                    Text("Partial · \(trace.points.count) readings").foregroundStyle(.secondary)
                                }.font(.subheadline)
                            }
                        }
                    }
                    Section("Connection history") {
                        if data.events.isEmpty { Text("Event history starts with Alpha 0.5.7.") }
                        ForEach(data.events.reversed()) { event in
                            VStack(alignment: .leading, spacing: 4) {
                                Text(event.message).font(.headline)
                                Text(event.date.formatted(date: .abbreviated, time: .standard))
                                Text("\(event.readings) readings · \(event.activity ?? "No activity recorded")")
                                if let gap = event.secondsSinceReading {
                                    Text("Last reading \(gap, specifier: "%.1f") s earlier")
                                }
                            }.font(.subheadline)
                        }
                    }
                } else if failed {
                    Text("Could not read diagnostics. Original files have been preserved.")
                } else { ProgressView("Loading diagnostics…") }
            }
            .navigationTitle("Diagnostics")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .confirmationAction) {
                    Button("Done") { dismiss() }.disabled(exporting)
                }
            }
        }
        .interactiveDismissDisabled(exporting)
        .task {
            do {
                snapshot = try await Task.detached(priority: .userInitiated) {
                    try DiagnosticSnapshot(store: LinkDiagnostics.local())
                }.value
            } catch { failed = true }
        }
        .alert("Could not create ZIP", isPresented: Binding(
            get: { failed && snapshot != nil }, set: { failed = $0 })) { Button("OK") {} }
        .sheet(item: $share, onDismiss: {
            if let temporaryFolder { try? FileManager.default.removeItem(at: temporaryFolder) }
            temporaryFolder = nil
        }) { archive in
            DiagnosticShare(url: archive.url)
        }
    }

    private func export(_ data: DiagnosticSnapshot) {
        exporting = true
        Task {
            defer { exporting = false }
            do {
                let url = try await Task.detached(priority: .userInitiated) {
                    try data.export(in: FileManager.default.temporaryDirectory)
                }.value
                temporaryFolder = url.deletingLastPathComponent()
                share = SharedArchive(url: url)
            } catch { failed = true }
        }
    }
}

private struct TraceDetail: View {
    let trace: RecoveredTrace
    @Environment(\.colorScheme) private var scheme
    var body: some View {
        List {
            Section("Interrupted · \(trace.activity)") {
                Text(trace.date.formatted(date: .abbreviated, time: .standard))
                Text(trace.reason)
                if let last = trace.points.last {
                    Text("Last observed weight   \(last.weight, specifier: "%.1f") g")
                    Text("Observed time   \(last.time, specifier: "%.1f") s")
                }
                Text("Partial data only. Missing intervals are excluded from the curve and this entry is separate from Shots.")
                    .font(.footnote).foregroundStyle(.secondary)
                if trace.points.count > 1 {
                    RecoveredPlot(points: trace.points, dark: scheme == .dark)
                        .frame(height: 200)
                }
            }
        }.navigationTitle("Partial recording")
    }
}

private struct SharedArchive: Identifiable {
    let id = UUID()
    let url: URL
}

struct DiagnosticShare: UIViewControllerRepresentable {
    let url: URL
    func makeUIViewController(context: Context) -> UIActivityViewController {
        UIActivityViewController(activityItems: [url], applicationActivities: nil)
    }
    func updateUIViewController(_ controller: UIActivityViewController, context: Context) {}
}
