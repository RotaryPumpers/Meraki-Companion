import SwiftUI

struct BeanLibraryView: View {
    @Environment(\.dismiss) private var dismiss
    @Binding var library: RecipeLibrary
    let commit: (RecipeLibrary.Change) throws -> Void
    let useInRecipe: (Bean, Recipe?) -> Void
    @State private var draft: Bean?
    @State private var newBeanID: UUID?
    @State private var deleting: Bean?
    @State private var error: String?

    var body: some View {
        NavigationView {
            List {
                Button { draft = Bean() } label: { Label("Add bean", systemImage: "plus") }
                if let bean = library.bean(newBeanID) {
                    Section {
                        Button("Create a recipe with this bean") { useInRecipe(bean, nil) }
                        if !library.all.isEmpty {
                            Menu("Use in an existing recipe") {
                                ForEach(library.all) { recipe in
                                    Button(recipe.name) { useInRecipe(bean, recipe) }
                                }
                            }
                        }
                        Button("Not now", role: .cancel) { newBeanID = nil }
                    } header: {
                        Text("Use \(bean.name) in a recipe?")
                    }
                }
                if library.beans.isEmpty {
                    Text("Save a bag here, then choose it when editing a recipe. Its photo can be shared across recipes.")
                        .foregroundStyle(.secondary)
                }
                ForEach(library.beans) { bean in
                    Button { draft = bean } label: {
                        HStack(spacing: 12) {
                            BagThumbnail(data: bean.photo)
                            VStack(alignment: .leading, spacing: 4) {
                                Text(bean.name).font(.headline)
                                if !bean.roaster.isEmpty { Text(bean.roaster).font(.subheadline) }
                                Text([bean.origin, bean.roast, "\(library.uses(bean.id)) recipes"]
                                    .filter { !$0.isEmpty }.joined(separator: " · "))
                                    .font(.caption).foregroundStyle(.secondary)
                                BeanAgeNote(day: bean.roastedOn)
                                if let opened = bean.openedOn?.date() {
                                    Text("Opened \(opened.formatted(date: .abbreviated, time: .omitted))")
                                        .font(.caption).foregroundStyle(.secondary)
                                }
                            }
                            Spacer()
                            Image(systemName: "pencil").foregroundStyle(.secondary)
                        }.contentShape(Rectangle())
                    }.buttonStyle(.plain)
                    .swipeActions {
                        Button("Delete", role: .destructive) { deleting = bean }
                    }
                }
            }
            .navigationTitle("Bean library").navigationBarTitleDisplayMode(.inline)
            .toolbar { ToolbarItem(placement: .confirmationAction) { Button("Done") { dismiss() } } }
            .sheet(item: $draft) { bean in
                let existing = library.bean(bean.id) != nil
                BeanEditor(draft: bean, existing: existing) { saved in
                    try commit(.saveBean(saved))
                    if !existing { newBeanID = saved.id }
                }
            }
            .alert("Delete bean?", isPresented: Binding(get: { deleting != nil },
                set: { if !$0 { deleting = nil } }), presenting: deleting) { bean in
                Button("Delete", role: .destructive) {
                    do {
                        try commit(.removeBean(bean.id))
                        if newBeanID == bean.id { newBeanID = nil }
                    } catch { self.error = error.localizedDescription }
                }
                Button("Cancel", role: .cancel) {}
            } message: { bean in Text("Remove “\(bean.name)” and its bag photo from this device?") }
            .alert("Couldn’t delete bean", isPresented: Binding(get: { error != nil },
                set: { if !$0 { error = nil } })) { Button("OK") {} } message: { Text(error ?? "") }
        }.navigationViewStyle(.stack)
    }
}

struct BeanEditor: View {
    @Environment(\.dismiss) private var dismiss
    @State var draft: Bean
    let existing: Bool
    let save: (Bean) throws -> Void
    @State private var error: String?
    var body: some View {
        NavigationView {
            Form {
                Section {
                    BagPhotoField(photo: $draft.photo)
                    TextField("Bean name (required)", text: $draft.name)
                    TextField("Roaster", text: $draft.roaster)
                    TextField("Origin", text: $draft.origin)
                    TextField("Roast level", text: $draft.roast)
                } footer: {
                    if existing { Text("Changes apply to every recipe using this bean.") }
                }
                Section("Bag dates") {
                    BagDateFields(dates: $draft.bagDates)
                }
                Section {
                    TextEditor(text: $draft.notes).frame(minHeight: 80).accessibilityLabel("Tasting notes")
                } header: { Text("Tasting notes") } footer: {
                    Text("Up to 80 characters per field and 500 for notes.")
                        .foregroundColor(draft.valid ? .secondary : .primary)
                }
            }
            .navigationTitle(existing ? "Edit bean" : "Add bean").navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Cancel") { dismiss() } }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Save") {
                        do { try save(draft); dismiss() } catch { self.error = error.localizedDescription }
                    }.disabled(!draft.valid)
                }
            }
            .alert("Couldn’t save bean", isPresented: Binding(get: { error != nil },
                set: { if !$0 { error = nil } })) { Button("OK") {} } message: { Text(error ?? "") }
        }.navigationViewStyle(.stack)
    }

}

struct BeanAgeNote: View {
    let day: BeanDay?

    var body: some View {
        if let day {
            TimelineView(.everyMinute) { context in
                if let age = day.roastAgeText(on: context.date) {
                    Text(age).font(.caption).foregroundStyle(.secondary)
                }
            }
        }
    }
}
