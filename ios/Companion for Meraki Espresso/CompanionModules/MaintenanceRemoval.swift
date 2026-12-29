import Foundation

struct RemovalState: Codable {
    enum Phase: String, Codable { case preparing, restart1, finishing, restart2, verifying }
    let host, hardware: String
    var boot: String
    var finishBoot: String?
    var phase: Phase
    let backup: RemovalReceipt
    let clean: Bool
    private static var file: URL { get throws { try MaintenanceSupport.privateFolder().appendingPathComponent("removal.pending") } }
    static func load() throws -> Self? {
        let url = try file
        guard FileManager.default.fileExists(atPath:url.path) else { return nil }
        let state = try JSONDecoder().decode(Self.self, from:Data(contentsOf:url))
        guard privateLANAddress(state.host) else { throw MaintenanceError("Invalid saved removal address.") }
        _ = try MaintenanceIdentity.parse(state.hardware+" "+state.boot)
        if let finish = state.finishBoot { _ = try MaintenanceIdentity.parse(state.hardware+" "+finish) }
        return state
    }
    func save() throws { try MaintenanceSupport.privateWrite(JSONEncoder().encode(self),to:Self.file) }
    static func clear() throws { try FileManager.default.removeItem(at:file) }
}

@MainActor enum MaintenanceRemoval {
    static func checked(_ result: [String: Any], _ action: String) throws {
        guard result["type"] as? String == "service_return_result",
              result["version"] as? String == MaintenanceSupport.returnVersion,
              result["action"] as? String == action, result["status"] as? String == "verified",
              result["factory_reset_performed"] as? Bool == false,
              (result["restart_required"] as? Bool ?? false) == (action == "prepare" || action == "finish")
        else { throw MaintenanceError("Machine did not verify removal step: "+action+".") }
    }
    private static func plan(_ machine: MaintenanceRemovalTool) async throws -> String {
        let result = try await machine.action("plan")
        guard result["type"] as? String == "service_return_plan", result["version"] as? String == MaintenanceSupport.returnVersion,
              let phase = result["phase"] as? String else { throw MaintenanceError("Unrecognized machine removal plan.") }
        return phase
    }
    static func same(_ state: RemovalState, _ identity: MaintenanceIdentity) throws {
        guard state.hardware == identity.hardware else { throw MaintenanceError("A different machine answered. Removal halted.") }
    }
    static func run(host: String, clean: Bool, progress: (String) -> Void) async throws {
        var state: RemovalState
        if let saved = try RemovalState.load() {
            guard saved.host == host, saved.clean == clean else { throw MaintenanceError("Resume the saved machine and original removal choice.") }
            try saved.backup.verify()
            state = saved
        } else {
            progress("Checking machine and removal plan")
            let machine = try await MaintenanceRemovalTool.open(host:host,clean:clean)
            defer { machine.close() }
            let id = try await machine.identity()
            try checked(await machine.action("clear-abandoned"),"clear-abandoned")
            guard try await plan(machine) == "not_prepared" else { throw MaintenanceError("Existing removal requires its original recovery record.") }
            progress("Saving and verifying encrypted recovery backup")
            let backup = try await machine.backup()
            state = RemovalState(host:host,hardware:id.hardware,boot:id.boot,finishBoot:nil,phase:.preparing,backup:backup,clean:clean)
            try state.save()
            progress("Selecting original Meraki startup")
            try checked(await machine.action("prepare"),"prepare")
            state.phase = .restart1
            try state.save()
        }
        while true {
            try Task.checkCancellation()
            switch state.phase {
            case .preparing:
                let m = try await MaintenanceRemovalTool.open(host:host,clean:clean)
                defer { m.close() }
                try same(state,await m.identity())
                let p = try await plan(m)
                if p == "not_prepared" || p == "intent" { try checked(await m.action("prepare"),"prepare") }
                else if p != "prepared" { throw MaintenanceError("Unrecognized prepare phase.") }
                state.phase = .restart1
            case .restart1:
                progress("Restart 1 of 2: turn Meraki off and on. Waiting for a different boot.")
                state.boot = try await wait(host:host,state:state,baseline:state.boot)
                state.phase = .finishing
            case .finishing:
                progress("Removing verified inactive Companion files")
                let m = try await MaintenanceRemovalTool.open(host:host,clean:clean)
                defer { m.close() }
                let identity = try await m.identity()
                try same(state,identity)
                if try await plan(m) != "not_prepared" { try checked(await m.action("finish"),"finish") }
                state.finishBoot = identity.boot
                state.phase = .restart2
            case .restart2:
                guard let baseline = state.finishBoot else { throw MaintenanceError("Cleanup boot identity unavailable.") }
                progress("Restart 2 of 2: turn Meraki off and on again. Waiting for a different boot.")
                state.boot = try await wait(host:host,state:state,baseline:baseline)
                state.phase = .verifying
            case .verifying:
                progress("Verifying stock startup and no active Companion services")
                let m = try await MaintenanceRemovalTool.open(host:host,clean:clean)
                defer { m.close() }
                try same(state,await m.identity())
                try checked(await m.action("verify"),"verify")
                if clean, let pair = try PairingStore.load(), pair.address == host { try PairingStore.forget() }
                try MaintenanceInstaller.clearAfterRemoval(host:host,hardware:state.hardware)
                try RemovalState.clear()
                progress("Removed. Original Meraki startup verified. Journal and private backup retained.")
                return
            }
            try state.save()
        }
    }
    private static func wait(host: String, state: RemovalState, baseline: String) async throws -> String {
        let end = MaintenanceWire.deadline(300)
        while DispatchTime.now().uptimeNanoseconds < end {
            try Task.checkCancellation()
            var id: MaintenanceIdentity?
            if let m = try? await MaintenanceRemovalTool.open(host:host,clean:state.clean) {
                id = try? await m.identity()
                m.close()
            }
            if let id { try same(state,id); if id.boot != baseline { return id.boot } }
            try await Task.sleep(nanoseconds:4_000_000_000)
        }
        throw MaintenanceError("Restart not verified within five minutes. Reopen Remove Companion to resume; do not start over.")
    }
}
