import Foundation
import CryptoKit

// Public verification material for the bundled machine resources.
enum PackageCheck {
    static let display = "434068e7deb042ec6d6b98d004ce83f8dc2a1a178c4df927335c662369346281"
    static let stock = "a73659ce00c36521248fcd73514b3b79e8ba0ec388a04a00f552159ef19e9226"
    static let archive = "9524f8fea3ae17f62300a1cce2cf1f71b9e81f79fef3c6c6edc805df7f2ebfe5"
    static let size = 9195417
    static let manifest = Data(base64Encoded: "ewogICJzY2hlbWEiOiAyLAogICJyZWxlYXNlIjogImJldGEtMC4zLjAiLAogICJkaXNwbGF5X3NoYTI1NnMiOiBbCiAgICAiNDM0MDY4ZTdkZWIwNDJlYzZkNmI5OGQwMDRjZTgzZjhkYzJhMWExNzhjNGRmOTI3MzM1YzY2MjM2OTM0NjI4MSIKICBdLAogICJwcm9maWxlIjogInVzLTExMCIsCiAgIm1jdSI6ICI1LjEuNCIsCiAgImZpbGVzIjogWwogICAgewogICAgICAibmFtZSI6ICJycC1zZWN1cmUtbGluay1hcm12NyIsCiAgICAgICJzaGEyNTYiOiAiZDBmMGZlOTc1YTE1OWY1MjE2N2YzZjYyNjUwZWU5ODc2MTMyN2ZlY2RiNmFiZGJmMGM2NzVlYzhkYjA0MGY1YSIsCiAgICAgICJzaXplIjogNjY4NDc5NgogICAgfSwKICAgIHsKICAgICAgIm5hbWUiOiAicnAtY2FwdHVyZS1hcm12NyIsCiAgICAgICJzaGEyNTYiOiAiNzhjZmY4NDJjODVhNjUzZmQxNzQ5MThiYzQzNTQ0YTM4NTc5MjIwNWY1OTM3M2ViNjE3NjBkN2I2ZGQxYjJmYSIsCiAgICAgICJzaXplIjogNzA1MzIKICAgIH0sCiAgICB7CiAgICAgICJuYW1lIjogInJwLXNldHRpbmdzLXNlcnZpY2UtMDU5LWFybXY3IiwKICAgICAgInNoYTI1NiI6ICJkMGViZjgxZjA0NmYwODc5NmJhMDk4MTJhZWExMjE5ZWEyNzg3ZGExNDBmYzZmYTI3MDc0YmFhMDUyZGNhYmJhIiwKICAgICAgInNpemUiOiA2NTUzNzI0CiAgICB9LAogICAgewogICAgICAibmFtZSI6ICJycC10ZW1wZXJhdHVyZS1jb250cm9sLWFybXY3IiwKICAgICAgInNoYTI1NiI6ICJlMTQ4MzNmYTY1OWU5MTFmYmY5OTM2NWNiZTAwYTIxMjk4ZDAyNDQ5NDI3NWUyZGYyNmZiYWRkZWQ4NzM2ZGZmIiwKICAgICAgInNpemUiOiAxMDU1NDAKICAgIH0sCiAgICB7CiAgICAgICJuYW1lIjogInJwLXlpZWxkLWNvbnRyb2wtMDIxLWFybXY3IiwKICAgICAgInNoYTI1NiI6ICJkMzI3NWJhZDUwMzkzNWJkYWUyMzgyYjc0NjE1MGQyMWY4NTVhYTkwMWNjYWVmODViOTEwNTY2ZTFmZTMwYmNhIiwKICAgICAgInNpemUiOiA5NDk3MgogICAgfSwKICAgIHsKICAgICAgIm5hbWUiOiAicnAtZG9zZS1jb250cm9sLTAzMi1hcm12NyIsCiAgICAgICJzaGEyNTYiOiAiNzVlMDUyYWVjNDY2NzU0OGM3OTViZDdhMGNhODk2OWU0MjMxMzc2NGMyNDQzZjlhOTJkMDliZDA4ZTJiYzQ3MCIsCiAgICAgICJzaXplIjogOTk3OTYKICAgIH0sCiAgICB7CiAgICAgICJuYW1lIjogInJwLWhvbWUtY29udHJvbC0wNDEtYXJtdjciLAogICAgICAic2hhMjU2IjogImJlZDg1Y2I5OThmNDM2Yjc0NWYzMzdkMzBjM2QwNmE4ZGY3MDRmYmQ1OTg3ODk4NDQ3MThlMTcwNTEwMThiNTEiLAogICAgICAic2l6ZSI6IDkzMTQ4CiAgICB9LAogICAgewogICAgICAibmFtZSI6ICJycC1wcmVpbmZ1c2lvbi1jb250cm9sLTAzMC1hcm12NyIsCiAgICAgICJzaGEyNTYiOiAiZTZkNjk2ZWNjYjAwYTRjZjA5NGMwYWYzMjAyMmEzODZiODdiNjcyMmM5NGRkMDllY2VkOWY2YmYyYzA1ZTRmZCIsCiAgICAgICJzaXplIjogOTE4NDgKICAgIH0sCiAgICB7CiAgICAgICJuYW1lIjogInJwLW1haW50ZW5hbmNlLWFybXY3IiwKICAgICAgInNoYTI1NiI6ICJiZGRjMzIxYTEwNjNmYzdlYjExMGIzZGJiZTNiYTVlODRhODM1MWZhODhhNGIxMmYxNDIwNGQ1NDYwMzg3YmQ0IiwKICAgICAgInNpemUiOiA3NzMzMzcyCiAgICB9CiAgXQp9Cg==")!
    static let signature = Data(base64Encoded: "WuGLvxAXaIlhJ1fv5gybSEfG1xmunAgwrz6lb/RVJNyFPNFD5RSyzTj8hxmg3sllQi93B9SmDUA4qnQdKN5sBQ==")!
    private static let publicKey = Data(base64Encoded: "s+m41ypWJUD+QVhNQWSRb/svi31KKGr+4uEg+ikpaqo=")!

    static func digest(_ data: Data) -> String {
        SHA256.hash(data: data).map { String(format: "%02x", $0) }.joined()
    }

    private struct Index: Decodable {
        struct Item: Decodable { let name: String; let size: Int; let sha256: String }
        let schema: Int
        let release, profile, mcu: String
        let display_sha256s: [String]
        let files: [Item]
    }

    static func trusted(_ data: Data = manifest, proof: Data = signature) -> Bool {
        guard let key = try? Curve25519.Signing.PublicKey(rawRepresentation: publicKey),
              key.isValidSignature(proof, for: data),
              let index = try? JSONDecoder().decode(Index.self, from: data),
              index.schema == 2, index.release == "beta-0.3.0", index.profile == "us-110",
              index.mcu == "5.1.4", index.display_sha256s == [display],
              index.files.count == 9, Set(index.files.map(\.name)).count == 9,
              index.files.allSatisfy({ $0.size > 0 && validHex($0.sha256) && !$0.name.contains("/") })
        else { return false }
        return true
    }

    // Accept only the exact complete archive checked against Build 167.
    static func matches(_ data: Data) -> Bool {
        data.count == size && digest(data) == archive && trusted()
    }
}

struct StartupCopy: Codable {
    let schema: Int
    let display, startup_sha256, startup_base64: String
    let saved_at: Int64

    static func verified(_ data: Data) throws -> Data {
        guard data.count <= 65536, let copy = try? JSONDecoder().decode(Self.self, from: data),
              copy.schema == 1, copy.saved_at > 0, copy.display == PackageCheck.display,
              copy.startup_sha256 == PackageCheck.stock,
              let content = Data(base64Encoded: copy.startup_base64), (1...32768).contains(content.count),
              PackageCheck.digest(content) == PackageCheck.stock else { throw RecoveryVault.Failure.invalid }
        // Discard any unrelated fields before private storage.
        return try JSONEncoder().encode(copy)
    }
}

struct RecoveryVault {
    enum Failure: LocalizedError {
        case invalid, damaged
        var errorDescription: String? {
            switch self {
            case .invalid: return "This file does not match a supported backup. Existing copies were kept."
            case .damaged: return "The copy failed verification. It cannot be used."
            }
        }
    }
    enum Kind: String { case journal, startup }
    struct Copy: Identifiable {
        let url: URL
        let kind: Kind
        let date: Date
        var id: URL { url }
    }
    let folder: URL
    static func local() throws -> Self {
        Self(folder: try RecipeLibrary.location().deletingLastPathComponent()
            .appendingPathComponent("Recovery-v1", isDirectory: true))
    }
    private func check(_ data: Data, kind: Kind) throws {
        switch kind {
        case .journal:
            guard try HouseholdArchive.read(data).library != nil else { throw Failure.invalid }
        case .startup: _ = try StartupCopy.verified(data)
        }
    }
    func copies() throws -> [Copy] {
        let fm = FileManager.default
        guard fm.fileExists(atPath: folder.path) else { return [] }
        return try fm.contentsOfDirectory(at: folder, includingPropertiesForKeys: [.creationDateKey])
            .compactMap { url -> Copy? in
                guard let kind = Kind(rawValue: url.pathExtension) else { return nil }
                return Copy(url: url, kind: kind, date: try url.resourceValues(forKeys:[.creationDateKey]).creationDate ?? .distantPast)
            }.sorted { $0.date > $1.date }
    }
    func read(_ copy: Copy) throws -> Data {
        let info = try copy.url.resourceValues(forKeys: [.fileSizeKey, .isRegularFileKey, .isSymbolicLinkKey])
        guard info.isRegularFile == true, info.isSymbolicLink != true, let length = info.fileSize,
              length <= (copy.kind == .startup ? 65536 : HouseholdArchive.limit) else { throw Failure.damaged }
        let data = try Data(contentsOf: copy.url)
        guard copy.url.deletingPathExtension().lastPathComponent.hasSuffix("-" + PackageCheck.digest(data))
        else { throw Failure.damaged }
        try check(data, kind: copy.kind)
        return data
    }
    @discardableResult func save(_ input: Data, kind: Kind) throws -> Copy {
        let data = kind == .startup ? try StartupCopy.verified(input) : input
        try check(data, kind: kind)
        let fm = FileManager.default
        try fm.createDirectory(at: folder, withIntermediateDirectories: true)
        let name = UUID().uuidString + "-" + PackageCheck.digest(data)
        let url = folder.appendingPathComponent(name).appendingPathExtension(kind.rawValue)
        let copy = Copy(url: url, kind: kind, date: Date())
        var options: Data.WritingOptions = .atomic
        #if os(iOS)
        options.insert(.completeFileProtection)
        #endif
        try data.write(to: url, options: options)
        do {
            guard try read(copy) == data else { throw Failure.damaged }
            return copy
        } catch {
            try? fm.removeItem(at: url)
            throw error
        }
    }
}

// Offline rehearsal. It can only touch a throwaway fixture in a unique temporary folder.
struct InstallPractice {
    enum Scenario: String, CaseIterable {
        case normal = "Normal run", busy = "Machine busy", incompatible = "Unsupported display"
        case badPackage = "Damaged package", badBackup = "Damaged backup", lost = "Wi-Fi lost"
    }
    enum Stage: String {
        case start = "Ready to practice", checked = "Sample machine checked", verified = "Package details verified"
        case backedUp = "Practice backup verified", staged = "Simulated installation", complete = "Practice complete"
        case stopped = "Practice stopped"
    }
    private(set) var stage: Stage = .start
    private(set) var detail = "This uses a fictional machine and sample data."
    var ended: Bool { stage == .complete || stage == .stopped }
    private(set) var scenario: Scenario
    init(_ scenario: Scenario) { self.scenario = scenario }
    private mutating func stop(_ message: String) { stage = .stopped; detail = message }
    mutating func advance() {
        switch stage {
        case .start:
            if scenario == .busy { stop("The example machine is busy. Wait until it is idle."); return }
            if scenario == .incompatible { stop("The example display is unsupported. No installation."); return }
            stage = .checked
            detail = "The example uses display 1.1.1-70, controller V5.1.4 and the 120 V profile."
        case .checked:
            var data = PackageCheck.manifest
            if scenario == .badPackage { data.append(0) }
            guard PackageCheck.trusted(data) else { stop("Package details could not be verified."); return }
            stage = .verified
            detail = "The signed list of nine files passed. The next step tests a temporary sample backup."
        case .verified:
            let fm = FileManager.default
            let folder = fm.temporaryDirectory.appendingPathComponent(UUID().uuidString)
            do {
                try fm.createDirectory(at: folder, withIntermediateDirectories: false)
                defer { try? fm.removeItem(at: folder) }
                let file = folder.appendingPathComponent("sample")
                let sample = Data("Companion practice data only".utf8)
                let hash = PackageCheck.digest(sample)
                try sample.write(to: file, options: .atomic)
                if scenario == .badBackup { try Data([0]).write(to: file) }
                guard try PackageCheck.digest(Data(contentsOf: file)) == hash else {
                    stop("The practice backup changed. Installation blocked."); return
                }
                stage = .backedUp
                detail = "The sample was saved, checked and discarded. No machine backup was created."
            } catch { stop("The practice backup could not be saved and checked.") }
        case .backedUp:
            stage = .staged
            detail = "Simulated only. Next, check the example connection."
        case .staged:
            if scenario == .lost { stop("Connection lost. Check installation status before trying again. No automatic retry."); return }
            stage = .complete
            detail = "The example finished. No machine software or pairing was changed."
        case .complete, .stopped: break
        }
    }
}
