import Foundation
@preconcurrency import Network

// All connection state is MainActor-isolated. Socket operations are asynchronous,
// bounded and restricted to the selected Wi-Fi interface.
@MainActor
final class MaintenanceWire {
    nonisolated static let ioQueue = DispatchQueue(label: "Companion.MaintenanceIO", qos: .userInitiated)
    private let connection: NWConnection
    private var state: NWConnection.State = .setup
    private var buffer = Data()
    private var eof = false
    static func parameters(local: String) -> NWParameters {
        let p = NWParameters.tcp
        p.requiredInterfaceType = .wifi
        p.requiredLocalEndpoint = .hostPort(host: NWEndpoint.Host(local), port: .any)
        return p
    }
    init(host: String, port: UInt16, parameters: NWParameters) throws {
        guard let endpointPort = NWEndpoint.Port(rawValue: port) else { throw MaintenanceError("Invalid port.") }
        connection = NWConnection(host: NWEndpoint.Host(host), port: endpointPort, using: parameters)
    }
    init(accepted: NWConnection) { connection = accepted }

    func start() async throws {
        connection.stateUpdateHandler = { [weak self] value in
            Task { @MainActor in self?.state = value }
        }
        connection.start(queue: Self.ioQueue)
        let limit = DispatchTime.now().uptimeNanoseconds + 8_000_000_000
        while DispatchTime.now().uptimeNanoseconds < limit {
            switch state {
            case .ready: return
            case .failed, .cancelled: throw MaintenanceError("Machine connection unavailable.")
            default: try await Task.sleep(nanoseconds: 50_000_000)
            }
        }
        close()
        throw MaintenanceError("Machine connection timed out.")
    }
    func close() { connection.cancel() }

    // Each operation has one completion gate. A timeout closes the connection;
    // no partially received shell response can be reused.
    private func bounded<T>(_ seconds: Int, operation: (@escaping @Sendable (Result<T, Error>) -> Void) -> Void) async throws -> T {
        try Task.checkCancellation()
        let gate = WireGate<T>()
        return try await withTaskCancellationHandler(operation: {
            try await withCheckedThrowingContinuation { (continuation: CheckedContinuation<T, Error>) in
                gate.continuation = continuation
                gate.timer = Task { @MainActor [weak self] in
                    do { try await Task.sleep(nanoseconds: UInt64(seconds) * 1_000_000_000) }
                    catch { return }
                    if gate.finish(.failure(MaintenanceError("Machine transfer timed out."))) { self?.close() }
                }
                operation { result in Task { @MainActor in gate.finish(result) } }
            }
        }, onCancel: { [weak self] in
            Task { @MainActor in
                if gate.finish(.failure(CancellationError())) { self?.close() }
            }
        })
    }
    func send(_ bytes: Data, seconds: Int = 60, final: Bool = false) async throws {
        let _: Void = try await bounded(seconds) { done in
            connection.send(content: bytes, contentContext: final ? .finalMessage : .defaultMessage,
                            isComplete: true, completion: .contentProcessed { error in
                if error != nil { done(.failure(MaintenanceError("Machine transfer failed."))) }
                else { done(.success(())) }
            })
        }
    }
    func sendAsset(header: Data, body: Data, seconds: Int) async throws {
        // Keep small responses such as release.json in a single send. The
        // extra copy stays bounded while large assets retain the batched path.
        if body.count <= 65_536 {
            var response = header
            response.append(body)
            try await send(response, seconds: seconds, final: true)
            return
        }
        let _: Void = try await bounded(seconds) { done in
            // Submit both parts before waiting for a callback, without copying the
            // payload into a second buffer just to prepend the response headers.
            connection.batch {
                connection.send(content: header, contentContext: .finalMessage, isComplete: false,
                                completion: .contentProcessed { error in
                    if error != nil { done(.failure(MaintenanceError("Asset header could not be sent."))) }
                })
                connection.send(content: body, contentContext: .finalMessage, isComplete: true,
                                completion: .contentProcessed { error in
                    if error != nil { done(.failure(MaintenanceError("Asset body could not be sent."))) }
                    else { done(.success(())) }
                })
            }
        }
    }
    func chunk(seconds: Int) async throws -> Data {
        let deadline = Self.deadline(seconds)
        while !eof {
            let result: WireChunk = try await bounded(Self.remaining(deadline)) { done in
                connection.receive(minimumIncompleteLength: 1, maximumLength: 65536) { data, _, ended, error in
                    if error != nil { done(.failure(MaintenanceError("Machine connection lost."))) }
                    else { done(.success(WireChunk(data: data ?? Data(), ended: ended))) }
                }
            }
            eof = result.ended
            if !result.data.isEmpty { return result.data }
        }
        return Data()
    }
    func waitForPeerClose(deadline: UInt64) async throws {
        while !eof { _ = try await chunk(seconds: Self.remaining(deadline)) }
    }
    func exact(_ size: Int, deadline: UInt64) async throws -> Data {
        guard size >= 0, size <= 65536 else { throw MaintenanceError("Invalid transfer size.") }
        while buffer.count < size {
            let next = try await chunk(seconds: Self.remaining(deadline))
            guard !next.isEmpty else { throw MaintenanceError("Transfer ended early.") }
            buffer.append(next)
        }
        let data = Data(buffer.prefix(size))
        buffer.removeFirst(size)
        return data
    }
    func line(max: Int, deadline: UInt64) async throws -> String {
        while true {
            if let newline = buffer.firstIndex(of: 10) {
                let count = buffer.distance(from: buffer.startIndex, to: newline)
                guard count <= max else { throw MaintenanceError("Oversized response line.") }
                let data = Data(buffer.prefix(count))
                buffer.removeFirst(count + 1)
                guard let text = String(data: data, encoding: .utf8) else { throw MaintenanceError("Invalid response text.") }
                return text.hasSuffix("\r") ? String(text.dropLast()) : text
            }
            guard buffer.count <= max else { throw MaintenanceError("Oversized response line.") }
            let next = try await chunk(seconds: Self.remaining(deadline))
            guard !next.isEmpty else { throw MaintenanceError("Transfer ended early.") }
            buffer.append(next)
        }
    }
    static func deadline(_ seconds: Int) -> UInt64 { DispatchTime.now().uptimeNanoseconds + UInt64(seconds) * 1_000_000_000 }
    static func remaining(_ deadline: UInt64) throws -> Int {
        let now = DispatchTime.now().uptimeNanoseconds
        guard deadline > now else { throw MaintenanceError("Machine response timed out.") }
        return max(1, Int((deadline - now + 999_999_999) / 1_000_000_000))
    }
}

private struct WireChunk: Sendable { let data: Data; let ended: Bool }
@MainActor private final class WireGate<T> {
    var continuation: CheckedContinuation<T, Error>?
    var timer: Task<Void, Never>?
    @discardableResult
    func finish(_ result: Result<T, Error>) -> Bool {
        guard let continuation else { return false }
        self.continuation = nil
        timer?.cancel()
        timer = nil
        continuation.resume(with: result)
        return true
    }
}
