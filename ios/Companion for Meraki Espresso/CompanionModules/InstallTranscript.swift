import Foundation

@MainActor
final class InstallTranscript {
    let machinePath: String
    let phoneURL: URL
    private var copied = 0

    init(directory: String) throws {
        let name = String(directory.split(separator: "/").last ?? "")
        guard directory == "/tmp/" + name, MaintenanceSupport.match(name, "rp-phone-log-[0-9a-f]{32}") else {
            throw MaintenanceError("Invalid installer transcript directory.")
        }
        machinePath = directory + "/installer.log"
        phoneURL = try MaintenanceSupport.privateFolder().appendingPathComponent(name + "-installer.log")
        try MaintenanceSupport.privateWrite(Data(), to: phoneURL)
    }

    func run(_ step: String, command: String, shell: MaintenanceCommanding, seconds: Int = 1500) async throws -> String {
        let boundary = "RP_INSTALL_" + MaintenanceSupport.nonce()
        let begin = "[\(step)] \(boundary)"
        let end = "\(boundary) exit="
        let previous = copied
        let body = """
        umask 077
        printf '\\n%s\\n' '\(begin)' >> \(machinePath)
        (\(command)) >> \(machinePath) 2>&1
        rc=$?
        printf '\\n%s%s\\n' '\(end)' "$rc" >> \(machinePath)
        printf '%s%s\\n' '\(end)' "$rc"
        """
        let reply: String
        do {
            reply = try await shell.command(body, seconds: seconds)
        } catch {
            try? await capture(shell)
            throw error
        }
        try await capture(shell)
        guard reply.hasPrefix(end), let status = Int(reply.dropFirst(end.count)) else {
            throw MaintenanceError("Installer \(step) exit status was not confirmed.")
        }
        let file = try FileHandle(forReadingFrom: phoneURL)
        defer { try? file.close() }
        try file.seek(toOffset: UInt64(previous))
        let text = String(decoding: try file.readToEnd() ?? Data(), as: UTF8.self)
        guard let first = text.range(of: begin + "\n"),
              let last = text.range(of: "\n" + end, range: first.upperBound..<text.endIndex) else {
            throw MaintenanceError("Installer \(step) transcript was incomplete.")
        }
        let output = text[first.upperBound..<last.lowerBound].trimmingCharacters(in: .whitespacesAndNewlines)
        guard status == 0 else {
            let refusalPrefix = "RP_BETA_INSTALL_STOP"
            if let refusal = output.split(separator: "\n").last(where: {
                $0.hasPrefix(refusalPrefix + ": ") || $0.hasPrefix(refusalPrefix + " ")
            }) {
                let reason = refusal.dropFirst(refusalPrefix.count).drop(while: { $0 == ":" || $0.isWhitespace }).prefix(240)
                throw MaintenanceError("Installer \(step) failed (exit \(status)): \(reason)")
            }
            throw MaintenanceError("Installer \(step) failed (exit \(status)). See the saved installer transcript.")
        }
        return output
    }

    func capture(_ shell: MaintenanceCommanding) async throws {
        let size = try await shell.command("if [ ! -L \(machinePath) ] && [ -f \(machinePath) ]; then wc -c < \(machinePath); else echo 0; fi", seconds: 10)
        guard let length = Int(size.trimmingCharacters(in: .whitespacesAndNewlines)), length >= copied else {
            throw MaintenanceError("Installer transcript length was not verified.")
        }
        let file = try FileHandle(forWritingTo: phoneURL)
        defer { try? file.close() }
        try file.seek(toOffset: UInt64(copied))
        let block = 3072
        while copied < length {
            let encoded = try await shell.command("dd if=\(machinePath) bs=\(block) skip=\(copied / block) count=1 2>/dev/null | base64", seconds: 15)
            guard let bytes = Data(base64Encoded: encoded.filter { !$0.isWhitespace }) else {
                throw MaintenanceError("Installer transcript chunk was not verified.")
            }
            let start = copied % block
            let count = min(block - start, length - copied)
            guard bytes.count >= start + count else { throw MaintenanceError("Installer transcript was truncated.") }
            try file.write(contentsOf: bytes.dropFirst(start).prefix(count))
            copied += count
        }
        try file.synchronize()
    }
}
