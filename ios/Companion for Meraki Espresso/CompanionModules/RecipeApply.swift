import Foundation

struct RecipeMachineSettings: Codable, Equatable {
    var temperature: Int
    var yieldRaw: Int
    var doseRaw: Int

    var valid: Bool { (85...96).contains(temperature) && (100...990).contains(yieldRaw) && (10...309).contains(doseRaw) }

    init?(frame: LinkFrame) {
        let words = frame.registers
        guard words.count == 112, words[11].isMultiple(of: 10) else { return nil }
        temperature = words[11] / 10 + 5
        yieldRaw = words[23]
        doseRaw = words[4]
        guard valid else { return nil }
    }

    init(recipe: Recipe) throws {
        let dose = recipe.dose * 10
        guard (85...96).contains(recipe.temperature),
              recipe.yield.isFinite, (10...99).contains(recipe.yield), recipe.yield.rounded() == recipe.yield,
              dose.isFinite, (1...30.9).contains(recipe.dose), abs(dose - dose.rounded()) < 0.0000001 else {
            throw MaintenanceError("Use 85–96 °C, 10–99 g yield in whole grams, and 1.0–30.9 g dose in 0.1 g steps to apply this recipe.")
        }
        temperature = recipe.temperature
        yieldRaw = Int(recipe.yield) * 10
        doseRaw = Int(dose.rounded())
    }

    subscript(field: RecipeSetting) -> Int {
        get {
            switch field {
            case .temperature: return temperature
            case .yield: return yieldRaw
            case .dose: return doseRaw
            }
        }
        set {
            switch field {
            case .temperature: temperature = newValue
            case .yield: yieldRaw = newValue
            case .dose: doseRaw = newValue
            }
        }
    }
}

// Android applies dose last so the settings service can verify the return to Home.
enum RecipeSetting: String, CaseIterable, Codable {
    case temperature, yield, dose

    var label: String {
        switch self {
        case .temperature: return "Brew temperature"
        case .yield: return "Yield"
        case .dose: return "Dose"
        }
    }
    func formatted(_ value: Int) -> String {
        if self == .temperature { return "\(value) °C" }
        return (Double(value) / 10).formatted(.number.precision(.fractionLength(1))) + " g"
    }
}

struct PendingRecipeSetting: Codable {
    let id: String
    let epoch: String
    let fingerprint: String
    let field: RecipeSetting
    let expected: RecipeMachineSettings

    private static var file: URL {
        get throws { try MaintenanceSupport.privateFolder().appendingPathComponent("recipe-apply.pending") }
    }

    static func load() throws -> Self? {
        let url = try file
        guard FileManager.default.fileExists(atPath: url.path) else { return nil }
        return try JSONDecoder().decode(Self.self, from: Data(contentsOf: url))
    }

    func save() throws {
        try MaintenanceSupport.privateWrite(JSONEncoder().encode(self), to: Self.file)
    }

    static func clear() throws { try FileManager.default.removeItem(at: file) }

    func request(readOnly: Bool = false) -> [String: Any] {
        var body: [String: Any] = ["id": id, "epoch": epoch, "type": readOnly ? "get_result" : "set_" + field.rawValue]
        guard !readOnly else { return body }
        switch field {
        case .temperature: body["celsius"] = expected.temperature
        case .yield: body["grams"] = expected.yieldRaw / 10
        case .dose:
            body["dose_raw"] = expected.doseRaw
            body["return_home"] = true
        }
        return body
    }

    func verify(_ line: String) throws {
        struct Result: Decodable {
            let type: String
            let id: String
            let status: String
            let celsius: Int?
            let dose_raw: Int?
            let yield_raw: Int?
            let home_verified: Bool?
        }
        let result = try JSONDecoder().decode(Result.self, from: Data(line.utf8))
        guard result.type == "result", result.id == id else {
            throw MaintenanceError("The Meraki response did not match this request.")
        }
        switch result.status {
        case "verified", "unchanged": break
        case "pending", "busy": throw MaintenanceError("The Meraki is still busy. Check the result again shortly.")
        case "rejected": throw MaintenanceError("The Meraki declined this setting. Check that it is idle on its Home screen.")
        default: throw MaintenanceError("The Meraki could not confirm this setting. Check the machine before applying again.")
        }
        guard result.celsius == expected.temperature, result.yield_raw == expected.yieldRaw,
              result.dose_raw == expected.doseRaw, field != .dose || result.home_verified == true else {
            throw MaintenanceError("The Meraki did not verify the expected settings and screen.")
        }
    }
}

@MainActor enum RecipeApply {
    static func apply(_ target: RecipeMachineSettings, from start: RecipeMachineSettings, pair: SavedPairing,
                      checking: (RecipeSetting) -> Void, verified: (RecipeSetting) -> Void) async throws {
        guard target.valid, start.valid, target.yieldRaw.isMultiple(of: 10), try PendingRecipeSetting.load() == nil else {
            throw MaintenanceError("Check the previous Apply result before starting another.")
        }
        var expected = start
        var originalEpoch: String?
        for field in RecipeSetting.allCases {
            try Task.checkCancellation()
            checking(field)
            let (wire, epoch) = try await open(pair)
            defer { wire.close() }
            guard originalEpoch == nil || originalEpoch == epoch else {
                throw MaintenanceError("The Meraki settings service restarted during Apply. Review the machine settings.")
            }
            originalEpoch = epoch
            expected[field] = target[field]
            let pending = PendingRecipeSetting(id: UUID().uuidString.lowercased(), epoch: epoch, fingerprint: pair.fingerprint,
                                               field: field, expected: expected)
            try Task.checkCancellation()
            try pending.save()
            try await exchange(pending, over: wire)
            try PendingRecipeSetting.clear()
            verified(field)
        }
    }

    static func check(_ pending: PendingRecipeSetting, pair: SavedPairing) async throws {
        guard pending.fingerprint == pair.fingerprint, pending.expected.valid,
              UUID(uuidString: pending.id)?.uuidString.lowercased() == pending.id else {
            throw MaintenanceError("This result belongs to a different pairing or could not be read.")
        }
        let (wire, epoch) = try await open(pair)
        defer { wire.close() }
        guard pending.epoch == epoch else { throw MaintenanceError("The Meraki settings service restarted. Check the machine settings.") }
        try await exchange(pending, over: wire, readOnly: true)
        try PendingRecipeSetting.clear()
    }

    private static func exchange(_ pending: PendingRecipeSetting, over wire: MaintenanceWire, readOnly: Bool = false) async throws {
        var body = try JSONSerialization.data(withJSONObject: pending.request(readOnly: readOnly))
        guard body.count < 512 else { throw MaintenanceError("Invalid settings request.") }
        body.append(10)
        try await wire.send(body, seconds: 8)
        let seconds = readOnly ? 8 : (pending.field == .temperature ? 75 : 195)
        try pending.verify(await wire.line(max: 4096, deadline: MaintenanceWire.deadline(seconds)))
    }

    private static func open(_ pair: SavedPairing) async throws -> (MaintenanceWire, String) {
        let wire = try MaintenancePairing.pinnedWire(pair, port: 9444)
        do {
            try await wire.start()
            try await wire.send(Data("RP-TEMP/1 \(pair.token)\n".utf8), seconds: 8)
            let line = try await wire.line(max: 4096, deadline: MaintenanceWire.deadline(8))
            return (wire, try checkCapabilities(line))
        } catch {
            wire.close()
            throw error
        }
    }

    static func checkCapabilities(_ line: String) throws -> String {
        let caps = try MaintenanceSupport.json(line)
        let required = ["temperature", "yield", "dose", "preserve_dose_yield", "preserve_temperature_dose",
                        "preserve_temperature_yield", "recipe_return_home", "navigation_ready_guard"]
        guard caps["type"] as? String == "capabilities", caps["protocol"] as? String == "rp-temperature-v1",
              required.allSatisfy({ caps[$0] as? Bool == true }),
              caps["min_c"] as? Int == 85, caps["max_c"] as? Int == 96,
              caps["min_g"] as? Int == 10, caps["max_g"] as? Int == 99,
              caps["min_dose_raw"] as? Int == 10, caps["max_dose_raw"] as? Int == 309,
              let epoch = caps["epoch"] as? String, MaintenanceSupport.match(epoch, "[0-9a-f]{32}") else {
            throw MaintenanceError("The Meraki settings service does not support all three recipe controls.")
        }
        return epoch
    }
}
