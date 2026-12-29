import Foundation

// Store only a local copy identifier. A pending check never authorizes a retry.
struct SetupRecovery {
    let vault: RecoveryVault
    private var marker: URL { vault.folder.appendingPathComponent("pairing-v1.pending") }

    func pending() throws -> RecoveryVault.Copy? {
        let name: String
        do { name = try String(contentsOf: marker, encoding: .utf8) }
        catch let error as CocoaError where error.code == .fileReadNoSuchFile { return nil }
        guard let copy = try vault.copies().first(where: {
            $0.kind == .journal && $0.url.lastPathComponent == name
        }) else { throw RecoveryVault.Failure.damaged }
        _ = try vault.read(copy)
        return copy
    }

    func prepare(_ archive: Data) throws -> String {
        if let prior = try? pending(), try vault.read(prior) == archive {
            return prior.url.lastPathComponent
        }
        let copy = try vault.save(archive, kind: .journal)
        let name = copy.url.lastPathComponent
        var options: Data.WritingOptions = .atomic
        #if os(iOS)
        options.insert(.completeFileProtection)
        #endif
        try Data(name.utf8).write(to: marker, options: options)
        try verify(name)
        return name
    }

    func verify(_ name: String) throws {
        guard try pending()?.url.lastPathComponent == name else { throw RecoveryVault.Failure.damaged }
    }

    func finish(_ name: String) throws {
        try verify(name)
        try FileManager.default.removeItem(at: marker)
    }
}
