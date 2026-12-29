import SwiftUI
import Foundation

struct RecipeDraft: Identifiable {
    let recipe: Recipe
    let details: RecipeDetails
    var id: Int { recipe.id }
}

extension ContentView {
    private var recipesLocked: Bool { running || link.active || !recipesReady }

    func loadRecipes() {
        guard !recipesReady else { return }
        do {
            library = try RecipeLibrary.load(from: RecipeLibrary.location())
            recipesReady = true
        } catch { recipeError = RecipeLibrary.Failure.unavailable.localizedDescription }
    }

    private func changeRecipe(_ change: RecipeLibrary.Change) throws {
        guard !recipesLocked else { throw RecipeLibrary.Failure.unavailable }
        let previous = selectedRecipe
        var next = library
        try next.apply(change, to: RecipeLibrary.location())
        library = next
        let selecting: Bool
        if case .select = change { selecting = true } else { selecting = false }
        if previous != next.selected || selecting {
            samples = []
            elapsed = 0
            currentWeight = 0
            currentFlow = 0
            lastShotSaved = false
        }
    }

    private func newRecipeDraft(from base: Recipe, copy: Bool) -> RecipeDraft {
        let recipe = Recipe(id: library.nextID, name: copy ? String(base.name.prefix(33)) + " copy" : "",
                             dose: base.dose, yield: base.yield, temperature: base.temperature, duration: base.duration,
                             earlySeconds: base.earlySeconds, lateSeconds: base.lateSeconds)
        return RecipeDraft(recipe: recipe, details: copy ? library.details(base.id) : RecipeDetails())
    }

    var recipesPage: some View {
        ScrollView {
            LazyVStack(alignment: .leading, spacing: 15) {
                header("Recipes", subtitle: "Save recipes and apply targets to your Meraki")
                Button { recipeDraft = newRecipeDraft(from: selectedRecipe, copy: false) } label: {
                    Label("New recipe", systemImage: "plus").frame(maxWidth: .infinity, minHeight: 34)
                }.buttonStyle(.borderedProminent).disabled(recipesLocked)
                Button { showingBeans = true } label: {
                    Label("Bean library (\(library.beans.count))", systemImage: "bag")
                        .frame(maxWidth: .infinity, minHeight: 32)
                }.buttonStyle(.bordered).disabled(recipesLocked)
                if !recipesReady {
                    Text("Saved recipes unavailable. The original file is preserved.").font(.caption)
                    Button("Retry") { loadRecipes() }
                } else if running || link.active {
                    Text("Stop the simulation or disconnect before changing recipes.").font(.caption)
                }
                Text(library.all.isEmpty ? "No saved recipes. Record uses an unsaved 18 g in, 36 g out target until you create a recipe." : "Tap a recipe to use it. Duplicate starts a new copy.")
                    .font(.caption).foregroundStyle(palette.secondary)
                if !library.custom.isEmpty {
                    Text("My recipes").font(.headline)
                    ForEach(library.custom) { recipe in recipeRow(recipe, custom: true) }
                }
                if !library.originals.isEmpty {
                    Text("Originals").font(.headline)
                    ForEach(library.originals) { recipe in recipeRow(recipe, custom: false) }
                }
            }.padding(16).frame(maxWidth: 800).frame(maxWidth: .infinity)
        }.background(palette.background)
        .sheet(item: $recipeDraft) { draft in
            RecipeEditor(recipe: draft.recipe, isNew: draft.id == library.nextID, details: draft.details,
                         library: $library, commit: changeRecipe)
                .tint(palette.accent)
        }
        .sheet(item: $applyingRecipe) { recipe in
            RecipeApplyView(recipe: recipe, session: link) {
                try changeRecipe(.select(recipe.id))
            }.tint(palette.accent)
        }
        .sheet(isPresented: $showingBeans, onDismiss: {
            if let next = recipeAfterBeanLibrary {
                recipeAfterBeanLibrary = nil
                recipeDraft = next
            }
        }) {
            BeanLibraryView(library: $library, commit: changeRecipe) { bean, existing in
                let draft = existing.map { RecipeDraft(recipe: $0, details: library.details($0.id)) }
                    ?? newRecipeDraft(from: selectedRecipe, copy: false)
                var details = draft.details
                details.beanID = bean.id
                recipeAfterBeanLibrary = RecipeDraft(recipe: draft.recipe, details: details)
                showingBeans = false
            }.tint(palette.accent)
        }
        .alert("Restore original?", isPresented: Binding(get: { resettingRecipe != nil },
                set: { if !$0 { resettingRecipe = nil } }), presenting: resettingRecipe) { item in
            Button("Restore", role: .destructive) {
                do { try changeRecipe(.reset(item.id)) } catch { recipeError = error.localizedDescription }
            }
            Button("Cancel", role: .cancel) {}
        } message: { item in
            Text("Restore \(Recipe.examples[item.id].name)? This clears this recipe’s edits, including its bag dates.")
        }
        .alert("Delete recipe?", isPresented: Binding(get: { deletingRecipe != nil },
                set: { if !$0 { deletingRecipe = nil } }), presenting: deletingRecipe) { item in
            Button("Delete", role: .destructive) {
                do { try changeRecipe(.remove(item.id)) } catch { recipeError = error.localizedDescription }
            }
            Button("Cancel", role: .cancel) {}
        } message: { item in
            Text(library.deletionMessage(item.id))
        }
        .alert("Recipes", isPresented: Binding(get: { recipeError != nil },
               set: { if !$0 { recipeError = nil } })) { Button("OK") {} }
            message: { Text(recipeError ?? "") }
    }

    private func recipeRow(_ recipe: Recipe, custom: Bool) -> some View {
        let selected = recipe.id == selectedRecipe.id
        let details = library.details(recipe.id)
        let bean = library.bean(details.beanID)
        let bagDates = library.bagDates(for: details)
        return panel {
            VStack(alignment: .leading, spacing: 8) {
                Button {
                    do { try changeRecipe(.select(recipe.id)); selectedTab = 0 }
                    catch { recipeError = error.localizedDescription }
                } label: {
                    VStack(alignment: .leading, spacing: 9) {
                        HStack {
                            if let data = library.image(recipe.id) { BagThumbnail(data: data, size: 46) }
                            Image(systemName: selected ? "checkmark.circle.fill" : "cup.and.saucer")
                                .foregroundStyle(palette.accent)
                            Text(recipe.name).font(.headline).multilineTextAlignment(.leading)
                            Spacer()
                            Image(systemName: "chevron.right").font(.caption).foregroundStyle(palette.secondary)
                        }
                        if bean != nil || !details.grind.isEmpty {
                            Text([bean?.label ?? "", details.grind.isEmpty ? "" : "Grind \(details.grind)"]
                                .filter { !$0.isEmpty }.joined(separator: " · "))
                                .font(.subheadline).multilineTextAlignment(.leading).foregroundStyle(palette.secondary)
                        }
                        BeanAgeNote(day: bagDates.roastedOn)
                        if let opened = bagDates.openedOn?.date() {
                            Text("Opened \(opened.formatted(date: .abbreviated, time: .omitted))")
                                .font(.caption).foregroundStyle(palette.secondary)
                        }
                        HStack(spacing: 6) {
                            recipeMetric("Dose", "\(recipe.dose.formatted()) g")
                            recipeMetric("Yield", "\(recipe.yield.formatted()) g")
                            recipeMetric("Ratio", recipe.ratioText)
                        }
                        Text("\(recipe.temperature) °C  ·  \(Int(recipe.duration)) s  ·  Window \(Int(recipe.minimum))–\(Int(recipe.maximum)) s")
                            .font(.caption).foregroundStyle(palette.secondary)
                    }.contentShape(Rectangle())
                }.buttonStyle(.plain).accessibilityHint("Use as target and open Record").disabled(recipesLocked)
                Divider()
                #if COMPANION_MACHINE_MAINTENANCE && !targetEnvironment(simulator)
                Button {
                    applyingRecipe = recipe
                } label: {
                    Label("Apply Recipe", systemImage: "checkmark.circle")
                }.buttonStyle(.bordered).disabled(running || link.replayMode || link.maintenanceBusy || !recipesReady)
                #endif
                HStack {
                    Button("Edit") {
                        recipeDraft = RecipeDraft(recipe: recipe, details: details)
                    }
                    Button("Duplicate") { recipeDraft = newRecipeDraft(from: recipe, copy: true) }
                    Spacer()
                    Button("Delete", role: .destructive) { deletingRecipe = recipe }
                        .accessibilityLabel("Delete " + recipe.name)
                }.font(.subheadline).buttonStyle(.bordered).controlSize(.small).disabled(recipesLocked)
                if !custom && library.modified(recipe.id) {
                    Button { resettingRecipe = recipe } label: {
                        Label("Restore original", systemImage: "arrow.counterclockwise")
                    }.disabled(recipesLocked)
                }
            }
        }
    }
}
