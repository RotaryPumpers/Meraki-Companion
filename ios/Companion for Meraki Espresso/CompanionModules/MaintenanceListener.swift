import Foundation
import OSLog
@preconcurrency import Network

// Only the selected peer and exact resource paths can be served.
@MainActor final class MaintenanceListener {
    private static let transferLog = Logger(subsystem: "com.rotarypumpers.Companion", category: "AssetSender")
    private let listener: NWListener
    private let peer: String
    private var state: NWListener.State = .setup
    private var clients: [UUID: MaintenanceWire] = [:]
    private var tasks: [UUID: Task<Void, Never>] = [:]
    private let handler: (MaintenanceWire) async throws -> Void
    private var closed = false

    init(local: String, peer: String, parameters: NWParameters? = nil,
         handler: @escaping (MaintenanceWire) async throws -> Void) throws {
        self.peer = peer
        self.handler = handler
        listener = try NWListener(using: parameters ?? MaintenanceWire.parameters(local: local))
    }
    func start(local: String) async throws -> String {
        listener.stateUpdateHandler = { [weak self] value in Task { @MainActor in self?.state = value } }
        listener.newConnectionHandler = { [weak self] connection in
            Task { @MainActor in
                guard let self else { connection.cancel(); return }
                self.accept(connection)
            }
        }
        listener.start(queue: MaintenanceWire.ioQueue)
        let limit = MaintenanceWire.deadline(8)
        while DispatchTime.now().uptimeNanoseconds < limit {
            switch state {
            case .ready:
                if let port = listener.port { return "http://\(local):\(port.rawValue)" }
            case .failed, .cancelled: throw MaintenanceError("Private transfer listener failed.")
            default: break
            }
            try await Task.sleep(nanoseconds: 50_000_000)
        }
        close()
        throw MaintenanceError("Private transfer listener timed out.")
    }
    private func accept(_ connection: NWConnection) {
        guard !closed, clients.count < 2, case let .hostPort(host, _) = connection.endpoint,
              Self.isExpectedPeer(host, address: peer) else { connection.cancel(); return }
        let id = UUID(), wire = MaintenanceWire(accepted: connection)
        clients[id] = wire
        tasks[id] = Task { @MainActor [weak self] in
            guard let self else { wire.close(); return }
            defer { wire.close(); self.clients.removeValue(forKey: id); self.tasks.removeValue(forKey: id) }
            do { try await wire.start(); try await self.handler(wire) } catch { /* do not log peer data */ }
        }
    }
    nonisolated static func isExpectedPeer(_ host: NWEndpoint.Host, address: String) -> Bool {
        guard let expected = IPv4Address(address) else { return false }
        switch host {
        case .ipv4(let candidate): return candidate == expected
        case .ipv6(let candidate):
            // A dual-stack listener can represent an IPv4 peer as ::ffff:a.b.c.d.
            let bytes = candidate.rawValue
            return bytes.prefix(12) == Data([0,0,0,0,0,0,0,0,0,0,255,255]) &&
                bytes.suffix(4) == expected.rawValue
        default: return false
        }
    }
    func close() {
        closed = true
        listener.cancel()
        for wire in clients.values { wire.close() }
        for task in tasks.values { task.cancel() }
        clients.removeAll()
        tasks.removeAll()
    }
    static func headers(_ wire: MaintenanceWire, deadline: UInt64) async throws -> (String, [String: String]) {
        let first = try await wire.line(max: 1024, deadline: deadline)
        var values: [String: String] = [:], total = first.utf8.count
        while true {
            let line = try await wire.line(max: 8192, deadline: deadline)
            if line.isEmpty { return (first, values) }
            total += line.utf8.count
            guard total <= 16384, values.count < 40, let i = line.firstIndex(of: ":") else { throw MaintenanceError("Invalid request headers.") }
            let name = line[..<i].lowercased()
            guard values[name] == nil else { throw MaintenanceError("Duplicate request header.") }
            values[name] = line[line.index(after: i)...].trimmingCharacters(in: .whitespaces)
        }
    }
    nonisolated static func resumeOffset(_ range: String, size: Int) -> Int? {
        guard range.hasPrefix("bytes="), range.hasSuffix("-") else { return nil }
        let digits = range.dropFirst(6).dropLast()
        guard !digits.isEmpty, digits.utf8.allSatisfy({ (48...57).contains($0) }),
              let offset = Int(digits), offset < size else { return nil }
        return offset
    }
    static func assetServer(local: String, peer: String, files: [String: Data], resumable: Bool = false,
                            parameters: NWParameters? = nil, activity: ((Bool) -> Void)? = nil) throws -> MaintenanceListener {
        try MaintenanceListener(local: local, peer: peer, parameters: parameters) { wire in
            let (line, fieldsByName) = try await headers(wire, deadline: MaintenanceWire.deadline(20))
            let fields = line.split(separator: " ")
            guard fields.count == 3, fields[0] == "GET", ["HTTP/1.0", "HTTP/1.1"].contains(String(fields[2])),
                  let data = files[String(fields[1])] else {
                try await wire.send(Data("HTTP/1.0 404 Not Found\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".utf8), final: true)
                return
            }
            var offset = 0
            var status = "200 OK"
            var rangeHeaders = resumable ? "Accept-Ranges: bytes\r\n" : ""
            if resumable, let range = fieldsByName["range"] {
                guard let start = resumeOffset(range, size: data.count) else {
                    try await wire.send(Data("HTTP/1.0 416 Range Not Satisfiable\r\nContent-Range: bytes */\(data.count)\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".utf8), final: true)
                    return
                }
                offset = start
                status = "206 Partial Content"
                rangeHeaders += "Content-Range: bytes \(start)-\(data.count-1)/\(data.count)\r\n"
            }
            let length = data.count - offset
            let header = Data("HTTP/1.0 \(status)\r\nContent-Type: application/octet-stream\r\nContent-Length: \(length)\r\n\(rangeHeaders)Connection: close\r\n\r\n".utf8)
            let resource = String(fields[1])
            activity?(false)
            transferLog.notice("Submitting asset response \(resource, privacy: .public): \(length) bytes, offset \(offset)")
            do {
                try await wire.sendAsset(header:header, body:data.dropFirst(offset), seconds:90)
                activity?(true)
                transferLog.notice("Asset response processed by TCP: \(length) bytes")
                // Content processing is not peer receipt. Allow the downloader
                // to consume the response and close before cancelling the socket.
                try await wire.waitForPeerClose(deadline: MaintenanceWire.deadline(90))
            } catch {
                if !Task.isCancelled { transferLog.error("Asset connection ended before peer close") }
                throw error
            }
        }
    }
}
