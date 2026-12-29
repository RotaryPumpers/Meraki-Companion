import Foundation

@MainActor
protocol MaintenanceCommanding {
    func command(_ body: String, seconds: Int) async throws -> String
}
extension MaintenanceCommanding {
    func command(_ body: String) async throws -> String { try await command(body, seconds: 180) }
}

// A temporary machine shell on the trusted LAN; no login attempts, arbitrary
// user commands, controller serial access or credential logging.
@MainActor final class MaintenanceShell: MaintenanceCommanding {
    private let wire: MaintenanceWire
    private var telnetState = 0
    private var verb: UInt8 = 0
    private var tail = Data()
    private init(_ wire: MaintenanceWire) { self.wire = wire }
    static func open(_ host: String) async throws -> MaintenanceShell {
        let local = try MaintenanceSupport.localAddress(for: host)
        let wire = try MaintenanceWire(host: host, port: 23, parameters: MaintenanceWire.parameters(local: local))
        let shell = MaintenanceShell(wire)
        do {
            try await wire.start()
            _ = try await shell.response(begin: nil, end: nil, seconds: 8)
            return shell
        } catch { wire.close(); throw error }
    }
    func close() { wire.close() }
    func command(_ body: String, seconds: Int) async throws -> String {
        guard body.utf8.count <= 4000, body.utf8.allSatisfy({ $0 == 10 || (32...126).contains($0) })
        else { throw MaintenanceError("Invalid fixed setup command.") }
        let tag = "RP_SETUP_" + MaintenanceSupport.nonce()
        let start = tag + "_BEGIN", end = tag + "_END"
        let text = "{ printf '\\n%s\\n' '\(start)';\n" + body + "\nprintf '\\n%s\\n' '\(end)';\n}\r\n"
        do {
            try await wire.send(Data(text.utf8))
            return try await response(begin: start, end: end, seconds: seconds)
        } catch { close(); throw error }
    }
    private func response(begin: String?, end: String?, seconds: Int) async throws -> String {
        var data = tail
        tail.removeAll()
        let deadline = MaintenanceWire.deadline(seconds)
        while data.count <= 65536 {
            let text = String(decoding: data, as: UTF8.self)
            if let begin, let end, let a = text.range(of: "\n" + begin + "\n"),
               let b = text.range(of: "\n" + end + "\n", range: a.upperBound..<text.endIndex) {
                tail = Data(text[b.upperBound...].utf8)
                return text[a.upperBound..<b.lowerBound].trimmingCharacters(in: .whitespacesAndNewlines)
            } else if begin == nil,
                      text.range(of: "(?s)(?:^|\\n)[^\\n]{0,80}#\\s*$", options: .regularExpression) != nil {
                return text
            }
            let bytes = try await wire.chunk(seconds: MaintenanceWire.remaining(deadline))
            guard !bytes.isEmpty else { throw MaintenanceError("Machine shell closed.") }
            var reply = Data()
            for c in bytes {
                switch telnetState {
                case 1:
                    if c == 255 { data.append(c); telnetState = 0 }
                    else if c == 250 { telnetState = 3 }
                    else if (251...254).contains(c) { verb = c; telnetState = 2 }
                    else { telnetState = 0 }
                case 2:
                    if verb == 253 || verb == 251 { reply.append(contentsOf: [255, verb == 253 ? 252 : 254, c]) }
                    telnetState = 0
                case 3: if c == 255 { telnetState = 4 }
                case 4: telnetState = c == 240 ? 0 : 3
                default:
                    if c == 255 { telnetState = 1 }
                    else if c == 13 { data.append(10) }
                    else if c == 10 { if data.last != 10 { data.append(10) } }
                    else if c != 0 { data.append(c) }
                }
            }
            if !reply.isEmpty { try await wire.send(reply) }
        }
        throw MaintenanceError("Machine shell response exceeds its safe limit.")
    }
}
