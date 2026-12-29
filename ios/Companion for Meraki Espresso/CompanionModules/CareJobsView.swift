import SwiftUI

struct CareJobsView: View {
    @ObservedObject var journal: CareJournal
    let shotDates: [Date]
    @State private var logging: CareJob?
    @State private var showingHistory: CareJob?
    @State private var undo: CareLog?
    @State private var message: String?

    var body: some View {
        VStack(alignment: .leading, spacing: 12) {
            Text("Care jobs").font(.headline)
            if journal.ready {
                TimelineView(.periodic(from: .now, by: 60)) { context in
                    VStack(alignment: .leading, spacing: 12) {
                        ForEach(CareJob.allCases) { job in
                            if job != .backflush { Divider() }
                            row(job, now: context.date)
                        }
                    }
                }
                if let undo {
                    HStack {
                        Text("\(undo.job.title) logged")
                        Spacer()
                        Button("Undo") {
                            do { try journal.remove(undo); self.undo = nil }
                            catch { message = error.localizedDescription }
                        }.accessibilityLabel("Undo " + undo.job.title + " log")
                    }.font(.subheadline)
                }
            } else if let error = journal.error {
                Text(error).font(.footnote)
                Button("Retry") { journal.load() }
            }
            if let message { Text(message).font(.footnote) }
        }
        .padding().frame(maxWidth: .infinity, alignment: .leading)
        .background(Color.secondary.opacity(0.08), in: RoundedRectangle(cornerRadius: 14))
        .sheet(item: $logging) { job in
            CareLogEditor(job: job, original: nil) { log in
                try journal.save(log, replacing: nil)
                message = nil
                undo = log
            }
        }
        .sheet(item: $showingHistory) { job in
            CareJobHistory(job: job, journal: journal)
        }
    }

    private func row(_ job: CareJob, now: Date) -> some View {
        let reminder = journal.history.reminder(for: job, shotDates: shotDates, now: now)
        return VStack(alignment: .leading, spacing: 8) {
            Label {
                VStack(alignment: .leading, spacing: 3) {
                    Text(job.title).font(.subheadline.weight(.semibold))
                    Text(reminder.text).font(.footnote)
                        .foregroundStyle(reminder.isDue ? Color.accentColor : Color.secondary)
                }
            } icon: {
                Image(systemName: reminder.isDue ? "exclamationmark.circle.fill" : job.icon)
                    .foregroundStyle(reminder.isDue ? Color.accentColor : Color.secondary)
            }
            HStack {
                Button("Log") { logging = job }
                    .accessibilityLabel("Log " + job.title)
                Button("History") { showingHistory = job }
                    .accessibilityLabel(job.title + " history")
            }.buttonStyle(.bordered).controlSize(.small)
        }
    }
}

private struct CareJobHistory: View {
    let job: CareJob
    @ObservedObject var journal: CareJournal
    @Environment(\.dismiss) private var dismiss
    @State private var editing: CareLog?
    @State private var deleting: CareLog?
    @State private var error: String?

    var body: some View {
        NavigationView {
            List {
                let records = journal.history.history(for: job)
                if records.isEmpty { Text("No logs yet.").foregroundStyle(.secondary) }
                ForEach(records) { log in
                    VStack(alignment: .leading, spacing: 8) {
                        Text(log.date.formatted(date: .abbreviated, time: .shortened)).font(.headline)
                        if !log.note.isEmpty { Text(log.note) }
                        HStack {
                            Button("Edit") { editing = log }
                            Button("Delete", role: .destructive) { deleting = log }
                        }.buttonStyle(.bordered).controlSize(.small)
                    }.padding(.vertical, 4)
                }
                if let error { Text(error).font(.footnote) }
            }
            .navigationTitle(job.title + " history").navigationBarTitleDisplayMode(.inline)
            .toolbar { ToolbarItem(placement: .confirmationAction) { Button("Done") { dismiss() } } }
        }
        .navigationViewStyle(.stack)
        .sheet(item: $editing) { log in
            CareLogEditor(job: job, original: log) { next in try journal.save(next, replacing: log) }
        }
        .alert("Delete this Care log?", isPresented: Binding(get: { deleting != nil }, set: { if !$0 { deleting = nil } }),
               presenting: deleting) { log in
            Button("Delete", role: .destructive) {
                do { try journal.remove(log); error = nil }
                catch { self.error = error.localizedDescription }
            }
            Button("Cancel", role: .cancel) {}
        } message: { _ in Text("The reminder will recalculate from the remaining logs.") }
    }
}

private struct CareLogEditor: View {
    let original: CareLog?
    let save: (CareLog) throws -> Void
    @Environment(\.dismiss) private var dismiss
    @State private var draft: CareLog
    @State private var error: String?

    init(job: CareJob, original: CareLog?, save: @escaping (CareLog) throws -> Void) {
        self.original = original
        self.save = save
        _draft = State(initialValue: original ?? CareLog(job: job, date: Date()))
    }

    var body: some View {
        NavigationView {
            Form {
                if original != nil {
                    Picker("Care job", selection: $draft.job) {
                        ForEach(CareJob.allCases) { job in Text(job.title).tag(job) }
                    }
                }
                DatePicker("Completed", selection: $draft.date, in: ...Date())
                TextField("Note (optional)", text: $draft.note)
                if draft.note.count > 120 { Text("Use up to 120 characters.").foregroundStyle(.secondary) }
                if let error { Text(error).font(.footnote) }
            }
            .navigationTitle(original == nil ? "Log " + draft.job.title : "Edit Care log")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Cancel") { dismiss() } }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Save") {
                        do {
                            draft.note = draft.note.trimmingCharacters(in: .whitespacesAndNewlines)
                            try save(draft)
                            dismiss()
                        } catch { self.error = error.localizedDescription }
                    }.disabled(draft.note.count > 120 || draft.date > Date())
                }
            }
        }.navigationViewStyle(.stack)
    }
}
