import Foundation

extension Recipe {
    static func grams(_ input: String) -> Double? {
        let text = input.trimmingCharacters(in: .whitespacesAndNewlines).replacingOccurrences(of: ",", with: ".")
        let parts = text.split(separator: ".", omittingEmptySubsequences: false)
        guard parts.count <= 2, parts.count == 1 || parts[1].count <= 1,
              text.allSatisfy({ $0.isNumber || $0 == "." }) else { return nil }
        return Double(text)
    }
    var clockLimit: Double { max(40, ceil(maximum / 10) * 10) }
    var ratioText: String { "1:" + (yield / dose).formatted(.number.precision(.fractionLength(2))) }

    var validTarget: Bool {
        !name.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty && name.count <= 40 &&
        (5...40).contains(dose) && (5...150).contains(yield) &&
        (80...100).contains(temperature) && (10...120).contains(duration) && duration.rounded() == duration &&
        (0...Int(duration)).contains(earlySeconds ?? 2) && (0...120).contains(lateSeconds ?? 2)
    }
}

struct Bean: Codable, Equatable, Identifiable {
    var id = UUID()
    var name = ""
    var roaster = ""
    var origin = ""
    var roast = ""
    var notes = ""
    var photo: Data?
    var roastedOn: BeanDay?
    var openedOn: BeanDay?

    var bagDates: BagDates {
        get { BagDates(roastedOn: roastedOn, openedOn: openedOn) }
        set { roastedOn = newValue.roastedOn; openedOn = newValue.openedOn }
    }
    var datesValid: Bool { bagDates.valid }

    var valid: Bool {
        !name.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty &&
        [name, roaster, origin, roast].allSatisfy { $0.count <= 80 } &&
        notes.count <= 500 && (photo?.count ?? 0) <= 250_000 && datesValid
    }
    var label: String { [name, roaster].filter { !$0.isEmpty }.joined(separator: " · ") }
}

// Keep images and personal notes out of shot snapshots and diagnostic exports.
struct RecipeDetails: Codable, Equatable {
    var beanID: UUID?
    var grind = ""
    var photo: Data?
    var bagDates: BagDates?
}

struct RecipeLibrary: Codable, Equatable {
    private(set) var custom: [Recipe] = []
    private(set) var selectedID = Recipe.examples[0].id
    private(set) var nextID = 3
    // Absent in the 0.5.10 library. No rewrite is needed on launch.
    private var overrides: [Int: Recipe]?
    private var extras: [Int: RecipeDetails]?
    private var bags: [Bean]?
    var beans: [Bean] { bags ?? [] }
    private var removedOriginals: Set<Int>?
    private var templates: [Recipe] { Recipe.examples.filter { removedOriginals?.contains($0.id) != true } }
    var originals: [Recipe] { templates.map { overrides?[$0.id] ?? $0 } }
    // Record still needs numeric targets when the user deletes the last recipe.
    private static let unsaved = Recipe(id: -1, name: "Unsaved target", dose: 18, yield: 36, temperature: 93, duration: 30)
    private func replacement(for id: Int) -> Recipe? {
        (originals + custom).first { $0.id != id }
    }
    func deletionMessage(_ id: Int) -> String {
        guard let recipe = all.first(where: { $0.id == id }) else { return "" }
        var message = "Delete “\(recipe.name)”? Saved shots and beans will stay on this device."
        if selectedID == id {
            if let next = replacement(for: id) { message += " “\(next.name)” will become the target." }
            else { message += " Record will use an unsaved 18 g in, 36 g out target." }
        }
        return message
    }
    var all: [Recipe] { custom + originals }
    func details(_ id: Int) -> RecipeDetails { extras?[id] ?? RecipeDetails() }
    func bean(_ id: UUID?) -> Bean? { beans.first { $0.id == id } }
    func bagDates(for details: RecipeDetails) -> BagDates {
        details.bagDates ?? bean(details.beanID)?.bagDates ?? BagDates()
    }
    func image(_ id: Int) -> Data? { details(id).photo ?? bean(details(id).beanID)?.photo }
    func modified(_ id: Int) -> Bool { overrides?[id] != nil || extras?[id] != nil }
    func uses(_ id: UUID) -> Int { all.filter { details($0.id).beanID == id }.count }

    private var validLinks: Bool {
        (removedOriginals ?? []).isSubset(of: Recipe.examples.indices) &&
        (all.isEmpty ? selectedID == Self.unsaved.id : all.contains { $0.id == selectedID }) &&
        beans.allSatisfy(\.valid) && Set(beans.map(\.id)).count == beans.count &&
        (overrides ?? [:]).allSatisfy { key, value in
            templates.contains { $0.id == key } && value.id == key && value.validTarget
        } && (extras ?? [:]).allSatisfy { key, value in
            all.contains { $0.id == key } && value.grind.count <= 60 &&
            (value.photo?.count ?? 0) <= 250_000 && value.bagDates?.valid != false &&
            (value.beanID == nil || bean(value.beanID) != nil)
        }
    }
    var selected: Recipe { all.first { $0.id == selectedID } ?? Self.unsaved }

    enum Change {
        case save(Recipe), select(Int), remove(Int)
        case edit(Recipe, RecipeDetails), reset(Int)
        case saveBean(Bean), removeBean(UUID)
    }

    enum Failure: LocalizedError {
        case invalid, duplicate, unavailable, inUse, duplicateBean
        var errorDescription: String? {
            switch self {
            case .inUse: return "Unlink this bean from its recipes before deleting it."
            case .duplicateBean: return "This bean and roaster are already in your library."
            case .invalid: return "Check the recipe name and target values."
            case .duplicate: return "That name is already in use. Choose another recipe name."
            case .unavailable: return "The recipe library could not be read. Saved files are unchanged."
            }
        }
    }

    static func location() throws -> URL {
        try FileManager.default.url(for: .applicationSupportDirectory, in: .userDomainMask,
                                    appropriateFor: nil, create: true).appendingPathComponent("recipes-v1.json")
    }

    static func load(from url: URL) throws -> Self {
        let data: Data
        do { data = try Data(contentsOf: url) }
        catch let error as CocoaError where error.code == .fileReadNoSuchFile { return Self() }
        let result = try JSONDecoder().decode(Self.self, from: data)
        try result.validate()
        return result
    }

    func validate() throws {
        let result = self
        guard result.validLinks, result.nextID >= 3, result.nextID < Int.max,
              result.custom.allSatisfy({ $0.id >= 3 && $0.id < result.nextID && $0.validTarget }),
              Set(result.all.map(\.id)).count == result.all.count,
              result.selected.id == result.selectedID else { throw Failure.unavailable }
    }

    // Commit the selection and its targets together, then publish to the dashboard.
    mutating func apply(_ change: Change, to url: URL) throws {
        let updated = try applying(change)
        try JSONEncoder().encode(updated).write(to: url, options: .atomic)
        self = updated
    }

    func applying(_ change: Change) throws -> Self {
        var updated = self
        switch change {
        case .save(var recipe), .edit(var recipe, _):
            if case .edit(_, var info) = change {
                info.grind = info.grind.trimmingCharacters(in: .whitespacesAndNewlines)
                var values = extras ?? [:]
                values[recipe.id] = info == RecipeDetails() ? nil : info
                updated.extras = values.isEmpty ? nil : values
            }
            recipe.name = recipe.name.trimmingCharacters(in: .whitespacesAndNewlines)
            guard recipe.validTarget else { throw Failure.invalid }
            guard !(all + templates).contains(where: { $0.id != recipe.id && $0.name.caseInsensitiveCompare(recipe.name) == .orderedSame })
            else { throw Failure.duplicate }
            if Recipe.examples.indices.contains(recipe.id) {
                guard case .edit = change, templates.contains(where: { $0.id == recipe.id }) else { throw Failure.invalid }
                var values = overrides ?? [:]
                values[recipe.id] = recipe == Recipe.examples[recipe.id] ? nil : recipe
                updated.overrides = values.isEmpty ? nil : values
            } else if let index = custom.firstIndex(where: { $0.id == recipe.id }) {
                updated.custom[index] = recipe
            } else {
                guard recipe.id == nextID, nextID < Int.max - 1 else { throw Failure.invalid }
                updated.nextID += 1
                updated.custom.insert(recipe, at: 0)
                updated.selectedID = recipe.id
            }
        case .reset(let id):
            guard templates.contains(where: { $0.id == id }) else { throw Failure.invalid }
            updated.overrides?[id] = nil
            updated.extras?[id] = nil
        case .saveBean(var bag):
            bag.name = bag.name.trimmingCharacters(in: .whitespacesAndNewlines)
            bag.roaster = bag.roaster.trimmingCharacters(in: .whitespacesAndNewlines)
            guard !beans.contains(where: { $0.id != bag.id &&
                $0.name.caseInsensitiveCompare(bag.name) == .orderedSame &&
                $0.roaster.caseInsensitiveCompare(bag.roaster) == .orderedSame })
            else { throw Failure.duplicateBean }
            var list = beans
            if let index = list.firstIndex(where: { $0.id == bag.id }) { list[index] = bag }
            else { list.insert(bag, at: 0) }
            updated.bags = list
        case .removeBean(let id):
            guard bean(id) != nil else { throw Failure.invalid }
            guard uses(id) == 0 else { throw Failure.inUse }
            updated.bags = beans.filter { $0.id != id }
        case .select(let id):
            guard all.contains(where: { $0.id == id }) else { throw Failure.invalid }
            updated.selectedID = id
        case .remove(let id):
            guard all.contains(where: { $0.id == id }) else { throw Failure.invalid }
            if Recipe.examples.indices.contains(id) {
                updated.removedOriginals = (removedOriginals ?? []).union([id])
                updated.overrides?[id] = nil
            } else {
                updated.custom.removeAll { $0.id == id }
            }
            updated.extras?[id] = nil
            if id == selectedID { updated.selectedID = replacement(for: id)?.id ?? Self.unsaved.id }
        }
        guard updated.validLinks else { throw Failure.invalid }
        return updated
    }
}
