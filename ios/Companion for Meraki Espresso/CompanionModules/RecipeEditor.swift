import SwiftUI

struct RecipeEditor: View {
    @Environment(\.dismiss) private var dismiss
    @State private var draft: Recipe
    @State private var dose: String
    @State private var output: String
    @State private var error: String?
    let isNew: Bool
    @State private var details: RecipeDetails
    @State private var confirmingDelete = false
    @State private var addingBean = false
    @State private var skippedBeanPrompt = false
    @Binding var library: RecipeLibrary
    let commit: (RecipeLibrary.Change) throws -> Void

    init(recipe: Recipe, isNew: Bool, details: RecipeDetails, library: Binding<RecipeLibrary>,
         commit: @escaping (RecipeLibrary.Change) throws -> Void) {
        _draft = State(initialValue: recipe)
        _dose = State(initialValue: String(recipe.dose))
        _output = State(initialValue: String(recipe.yield))
        self.isNew = isNew
        self.commit = commit
        _library = library
        _details = State(initialValue: details)
    }

    private var target: Recipe {
        var value = draft
        value.dose = Recipe.grams(dose) ?? 0
        value.yield = Recipe.grams(output) ?? 0
        return value
    }

    private var choosingBeanForNewRecipe: Bool { isNew && details.beanID == nil && !skippedBeanPrompt }
    private var bagDates: BagDates { library.bagDates(for: details) }

    private var editableBagDates: Binding<BagDates> {
        Binding(get: { bagDates }, set: { dates in
            details.bagDates = dates.isEmpty && details.beanID == nil ? nil : dates
        })
    }

    private func gramsField(_ title: String, _ value: Binding<String>) -> some View {
        HStack {
            Text(title)
            Spacer()
            TextField("Grams", text: value).keyboardType(.decimalPad)
                .multilineTextAlignment(.trailing).frame(width: 84).accessibilityLabel(title)
            Text("g").foregroundStyle(.secondary)
        }
    }

    var body: some View {
        NavigationView {
            Form {
                Section {
                    TextField("Recipe name", text: $draft.name)
                    if draft.name.count > 40 { Text("Use up to 40 characters.").foregroundStyle(.red) }
                } footer: {
                    Text(isNew ? "Saving sets this as your target on this device." : "Saved shots retain their original measurements.")
                }
                Section {
                    if !library.beans.isEmpty {
                        Picker(choosingBeanForNewRecipe ? "Use an existing bean" : "Bean", selection: $details.beanID) {
                            Text("None").tag(nil as UUID?)
                            ForEach(library.beans) { bean in Text(bean.label).tag(Optional(bean.id)) }
                        }.pickerStyle(.menu)
                    }
                    Button { addingBean = true } label: { Label("Add bean to library", systemImage: "plus") }
                    if choosingBeanForNewRecipe {
                        Button("Skip for now") { skippedBeanPrompt = true }
                    }
                    BagPhotoField(photo: $details.photo, inherited: library.bean(details.beanID)?.photo)
                } header: { Text(choosingBeanForNewRecipe ? "Use a bean for this recipe?" : "Coffee") } footer: {
                    Text("New beans are saved separately. A photo added here belongs to this recipe.")
                }
                Section {
                    BagDateFields(dates: editableBagDates)
                    BeanAgeNote(day: bagDates.roastedOn)
                    if details.beanID != nil, details.bagDates != nil {
                        Button("Use bean’s dates") { details.bagDates = nil }
                    }
                } header: { Text("Bag dates") } footer: {
                    Text("Dates entered here apply to this recipe.")
                }
                Section {
                    TextField("Dial position, e.g. 4.5", text: $details.grind)
                        .accessibilityLabel("Grinder setting")
                    if details.grind.count > 60 { Text("Use up to 60 characters.").foregroundStyle(.red) }
                } header: { Text("Grinder setting · optional") } footer: {
                    Text("Record the mark on your grind dial so you can repeat it. Adjust the grinder by hand.")
                }
                Section {
                    gramsField("Dose", $dose)
                    gramsField("Yield", $output)
                    if (5...40).contains(target.dose) && (5...150).contains(target.yield) {
                        HStack { Text("Brew ratio"); Spacer(); Text(target.ratioText).bold() }
                    } else {
                        Text("Use 5–40 g in and 5–150 g out, with up to one decimal place.").foregroundStyle(.red)
                    }
                } header: { Text("Weight targets") }
                Section {
                    Stepper("Brew \(draft.temperature) °C", value: $draft.temperature, in: 80...100)
                    Stepper("Time \(Int(draft.duration)) s", value: Binding(get: { draft.duration }, set: { seconds in
                        draft.duration = seconds
                        if (draft.earlySeconds ?? 2) > Int(seconds) { draft.earlySeconds = Int(seconds) }
                    }), in: 10...120, step: 1)
                    Stepper("Early  \(draft.earlySeconds ?? 2) s", value: Binding(
                        get: { draft.earlySeconds ?? 2 }, set: { draft.earlySeconds = $0 }), in: 0...Int(draft.duration))
                    Stepper("Late  \(draft.lateSeconds ?? 2) s", value: Binding(
                        get: { draft.lateSeconds ?? 2 }, set: { draft.lateSeconds = $0 }), in: 0...120)
                    Button("Reset to ±2 seconds") { draft.earlySeconds = nil; draft.lateSeconds = nil }
                    Text("Target window \(Int(draft.minimum))–\(Int(draft.maximum)) s").foregroundStyle(.secondary)
                } footer: { Text("These targets guide Record and simulation. Use Apply Recipe in Recipes to send supported settings to your Meraki.") }
                if !isNew {
                    Section {
                        Button("Delete recipe", role: .destructive) { confirmingDelete = true }
                    }
                }
            }
            .navigationTitle(isNew ? "New recipe" : "Edit recipe").navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Cancel") { dismiss() } }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Save") {
                        do { try commit(.edit(target, details)); dismiss() }
                        catch { self.error = error.localizedDescription }
                    }.disabled(!target.validTarget || details.grind.count > 60 || !bagDates.valid)
                }
            }
            .sheet(isPresented: $addingBean) {
                BeanEditor(draft: Bean(), existing: false) { bean in
                    try commit(.saveBean(bean))
                    details.beanID = bean.id
                }
            }
            .alert("Delete recipe?", isPresented: $confirmingDelete) {
                Button("Delete", role: .destructive) {
                    do { try commit(.remove(draft.id)); dismiss() }
                    catch { self.error = error.localizedDescription }
                }
                Button("Cancel", role: .cancel) {}
            } message: { Text(library.deletionMessage(draft.id)) }
            .alert("Couldn’t update recipe", isPresented: Binding(get: { error != nil },
                   set: { if !$0 { error = nil } })) { Button("OK") {} } message: { Text(error ?? "") }
        }.navigationViewStyle(.stack)
    }
}
