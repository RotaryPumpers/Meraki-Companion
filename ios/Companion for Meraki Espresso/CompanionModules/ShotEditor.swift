import SwiftUI

struct JournalCard: View {
    let entry: JournalEntry
    let yield: Double
    let palette: Palette
    let save: (JournalEntry) throws -> Void
    @State private var editing = false

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            HStack {
                Text("Journal").font(.headline)
                Spacer()
                Button { editing = true } label: {
                    Label("Edit shot", systemImage: "pencil").frame(minHeight: 32)
                }.buttonStyle(.bordered).tint(palette.accent)
            }
            Text(entry.summary).foregroundStyle(palette.accent)
            if !entry.coffee.isEmpty { Text(entry.coffee).font(.headline) }
            if !entry.setting.isEmpty { Text("Grind setting · \(entry.setting)") }
            if let dose = entry.dose {
                Text("Basket · \(dose.formatted()) g  ·  1:\((yield / dose).formatted(.number.precision(.fractionLength(2))))")
                    .monospacedDigit()
            }
            if !entry.notes.isEmpty {
                Divider()
                Text(entry.notes).fixedSize(horizontal: false, vertical: true).textSelection(.enabled)
            }
        }
        .font(.subheadline)
        .padding(14).background(palette.card, in: RoundedRectangle(cornerRadius: 18))
        .sheet(isPresented: $editing) {
            ShotEditor(draft: entry, dose: entry.dose.map { String($0) } ?? "", save: save)
                .tint(palette.accent)
        }
    }
}

private struct ShotEditor: View {
    @Environment(\.dismiss) private var dismiss
    @State var draft: JournalEntry
    @State var dose: String
    let save: (JournalEntry) throws -> Void
    @State private var failed = false
    private var invalidDose: Bool {
        !dose.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty && JournalEntry.parseDose(dose) == nil
    }

    var body: some View {
        NavigationView {
            Form {
                Section {
                    TextField("Shot title", text: $draft.title)
                    Picker("Classification", selection: $draft.classification) {
                        ForEach(ShotClassification.allCases, id: \.self) { item in
                            Text(item.rawValue).tag(item)
                        }
                    }.pickerStyle(.menu)
                } footer: {
                    Text("Edits stay on this device. The original measurements and graph are preserved.")
                }
                Section("Rating") {
                    HStack(spacing: 0) {
                        ForEach(1...5, id: \.self) { star in
                            Button {
                                draft.rating = star == draft.rating ? 0 : star
                            } label: {
                                Image(systemName: star <= draft.rating ? "star.fill" : "star")
                                    .font(.system(size: 24)).foregroundStyle(Color.orange)
                                    .frame(width: 44, height: 44).contentShape(Rectangle())
                            }.buttonStyle(.plain)
                            .accessibilityLabel("\(star) of 5 stars")
                            .accessibilityValue(star == draft.rating ? "Selected" : "")
                        }
                    }.frame(maxWidth: .infinity)
                    if draft.rating > 0 {
                        Button("Clear rating") { draft.rating = 0 }
                    }
                }
                Section("Coffee & grind") {
                    TextField("Coffee or blend", text: $draft.coffee)
                    TextField("Grind setting", text: $draft.setting)
                    TextField("Basket dose (g)", text: $dose).keyboardType(.decimalPad)
                    if invalidDose {
                        Text("Enter 0.1–100 g or leave blank.").font(.caption).foregroundStyle(.red)
                    }
                }
                Section("Tasting notes") {
                    TextEditor(text: $draft.notes).frame(minHeight: 110).accessibilityLabel("Tasting notes")
                }
            }
            .navigationTitle("Edit shot").navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Cancel") { dismiss() } }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Save") {
                        var value = draft
                        value.title = value.title.trimmingCharacters(in: .whitespacesAndNewlines)
                        value.dose = JournalEntry.parseDose(dose)
                        do { try save(value); dismiss() } catch { failed = true }
                    }.disabled(invalidDose)
                }
            }
            .alert("Couldn’t save edits", isPresented: $failed) {
                Button("OK", role: .cancel) {}
            } message: { Text("Your saved shot is unchanged. Your edits are still here to retry.") }
        }.navigationViewStyle(.stack)
    }
}
