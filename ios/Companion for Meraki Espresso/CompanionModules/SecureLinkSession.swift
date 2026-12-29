import Foundation
import Combine
@preconcurrency import Network
import Security
import CryptoKit

@MainActor
final class SecureLinkSession: ObservableObject {
    @Published var active = false
    @Published var maintenanceBusy = false
    @Published var verifiedTransferHost: String?
    @Published var verifiedInstallTransferHost: String?
    @Published var liveMode = false
    @Published var replayMode = false
    var replayTask: Task<Void, Never>?
    @Published var preview = LiveFlowPreview()
    @Published var grindPreview = LiveFlowPreview(grind: true)
    @Published var showGrind = false
    @Published var status = "Disconnected"
    @Published var reading: LiveReading?
    @Published private(set) var recipeMachineSettings: RecipeMachineSettings?
    @Published var build: String?
    @Published private(set) var machineCheck = MachineCheck()
    @Published var accepted = 0
    @Published var liveShots: [RecordedShot] = []
    @Published var replayShots: [RecordedShot] = []
    @Published var recordingMessage: String?
    @Published var recordingError: String?
    var journalsLoaded = false
    @Published var dashboardRecordedShot: RecordedShot?
    var pendingShot: PendingShot?
    var grindCandidate: GrindCandidate?
    var replayTitle: String?

    var connection: NWConnection?
    var sessionID = UUID()
    private let callbacks = DispatchQueue(label: "Companion.SecureLink.callbacks")
    private var timing = TimingLog()
    private var deadline: Task<Void, Never>?
    private var pending = Data()
    private var expected = 0
    private var previous: Int64?
    private var metadataAccepted = false
    private var authenticationSent = false
    let diagnostics: () throws -> LinkDiagnostics
    init(diagnostics: @escaping () throws -> LinkDiagnostics = LinkDiagnostics.local) {
        self.diagnostics = diagnostics
    }
    private var log: FileHandle?
    private var written = 0
    private let logLimit = 512 * 1024

    @Published var historyWarning: String?
    var credentials: (address: String, token: String, fingerprint: String)?
    var policy = RetryPolicy()
    var retryTask: Task<Void, Never>?
    var reconnecting: Bool { active && !replayMode && policy.attempt > 0 && reading == nil }

    func connect(address: String, token: String, fingerprint: String) {
        guard connection == nil, !replayMode else { return }
        guard privateLANAddress(address) else {
            status = "Enter the machine's private LAN IPv4 address."
            return
        }
        guard validHex(token), validHex(fingerprint) else {
            status = "Pairing token and certificate fingerprint must each contain 64 lowercase hex characters."
            return
        }
        guard let port = NWEndpoint.Port(rawValue: 9443) else { return }

        let pinBytes = Array(fingerprint.utf8)
        var expectedPin = [UInt8]()
        for index in stride(from: 0, to: pinBytes.count, by: 2) {
            guard let value = UInt8(String(decoding: pinBytes[index...index+1], as: UTF8.self), radix: 16) else {
                status = "Invalid certificate fingerprint."
                return
            }
            expectedPin.append(value)
        }
        credentials = (address, token, fingerprint)
        let pin = Data(expectedPin)
        let tls = NWProtocolTLS.Options()
        let security = tls.securityProtocolOptions
        sec_protocol_options_set_min_tls_protocol_version(security, .TLSv12)
        sec_protocol_options_set_max_tls_protocol_version(security, .TLSv12)
        sec_protocol_options_set_tls_resumption_enabled(security, false)
        sec_protocol_options_set_peer_authentication_required(security, true)
        // Deliberately match the installed service's exact DER leaf pin, not a
        // system CA or hostname exception. No pin, no successful handshake.
        sec_protocol_options_set_verify_block(security, { _, trust, complete in
            let secTrust = sec_trust_copy_ref(trust).takeRetainedValue()
            guard let chain = SecTrustCopyCertificateChain(secTrust) as? [SecCertificate],
                  let leaf = chain.first else {
                complete(false)
                return
            }
            let actual = Data(SHA256.hash(data: SecCertificateCopyData(leaf) as Data))
            guard actual.count == pin.count else {
                complete(false)
                return
            }
            let diff = zip(actual, pin).reduce(UInt8(0)) { result, pair in
                result | (pair.0 ^ pair.1)
            }
            complete(diff == 0)
        }, .main)
        let tcp = NWProtocolTCP.Options()
        tcp.noDelay = true
        let parameters = NWParameters(tls: tls, tcp: tcp)
        let link = NWConnection(host: NWEndpoint.Host(address), port: port, using: parameters)
        let id = UUID()
        sessionID = id
        connection = link
        pending.removeAll()
        expected = 0
        previous = nil
        metadataAccepted = false
        authenticationSent = false
        accepted = 0
        timing = TimingLog()
        written = 0
        pendingShot = nil
        grindCandidate = nil
        replayTitle = nil
        recordingMessage = nil
        reading = nil
        recipeMachineSettings = nil
        machineCheck = MachineCheck()
        build = nil
        dashboardRecordedShot = nil
        preview = LiveFlowPreview()
        grindPreview = LiveFlowPreview(grind: true)
        showGrind = false
        liveMode = true
        active = true
        status = "Connecting securely…"
        event(policy.attempt == 0 ? "Connecting" : "Reconnecting (attempt \(policy.attempt))")
        armTimeout(id, seconds: 20)
        link.stateUpdateHandler = { @Sendable [weak self] state in
            Task { @MainActor [weak self] in
                guard let self, self.current(id) else { return }
                switch state {
                case .ready:
                    guard !self.authenticationSent else {
                        self.finish("Connection state changed. Reconnect manually.")
                        return
                    }
                    self.authenticationSent = true
                    self.status = "Authenticating…"
                    // Network reports ready only after the pinned TLS handshake.
                    self.sendLine("RP/1 \(token)\n", id: id)
                case .waiting(let error):
                    self.event("Waiting for network · " + error.diagnosticCode)
                    self.status = "Waiting for network access or machine…"
                case .failed(let error):
                    self.finish("Connection failed · " + error.diagnosticCode, transient: error.retryable)
                case .cancelled:
                    self.finish("Connection cancelled", transient: true)
                default:
                    break
                }
            }
        }
        link.start(queue: callbacks)
    }

    private func current(_ id: UUID) -> Bool {
        active && id == sessionID && connection != nil
    }

    private func armTimeout(_ id: UUID, seconds: Int = 20) {
        deadline?.cancel()
        deadline = Task { [weak self] in
            do { try await Task.sleep(nanoseconds: UInt64(seconds) * 1_000_000_000) }
            catch { return }
            guard let self, self.current(id), !Task.isCancelled else { return }
            self.finish("Connection timed out. Check that the machine is awake and no other client is recording.", transient: true)
        }
    }

    private func sendLine(_ line: String, id: UUID) {
        guard current(id), let connection else { return }
        armTimeout(id, seconds: metadataAccepted ? TimingLog.liveTimeout : 20)
        let isAck = metadataAccepted
        if isAck { timing.sending() }
        connection.send(content: Data(line.utf8), completion: .contentProcessed { @Sendable [weak self] error in
            let completion = DispatchTime.now().uptimeNanoseconds
            Task { @MainActor [weak self] in
                guard let self, self.current(id) else { return }
                if isAck { self.timing.completed(at: completion, success: error == nil) }
                if let error {
                    self.finish("Send failed · " + error.diagnosticCode, transient: error.retryable)
                } else {
                    self.readLine(id)
                }
            }
        })
    }

    private func readLine(_ id: UUID) {
        guard current(id), let connection else { return }
        if let newline = pending.firstIndex(of: 10) {
            let line = Data(pending[..<newline])
            pending.removeSubrange(...newline)
            guard line.count <= 4096, line.first == 123 else {
                finish("Unexpected Secure Link response.")
                return
            }
            acceptLine(line, id: id)
            return
        }
        guard pending.count <= 4096 else {
            finish("Secure Link response exceeded the size limit.")
            return
        }
        let request = LinkInstant()
        connection.receive(minimumIncompleteLength: 1, maximumLength: 4097) { @Sendable [weak self] data, _, complete, error in
            let arrival = LinkInstant()
            Task { @MainActor [weak self] in
                guard let self, self.current(id) else { return }
                if let error {
                    self.finish("Receive failed · " + error.diagnosticCode, transient: error.retryable)
                    return
                }
                if let data, !data.isEmpty {
                    self.timing.received(at: arrival, request: request)
                    self.pending.append(data)
                    self.readLine(id)
                } else if complete {
                    self.finish("Machine closed the connection. Check pairing or another active recorder.", transient: self.metadataAccepted)
                } else {
                    self.readLine(id)
                }
            }
        }
    }

    private func acceptLine(_ line: Data, id: UUID) {
        guard current(id) else { return }
        let decodeTick = DispatchTime.now().uptimeNanoseconds
        let decoder = JSONDecoder()
        if !metadataAccepted {
            guard let metadata = try? decoder.decode(LinkMetadata.self, from: line),
                  let supported = metadata.supportedBuild else {
                finish("Unsupported recorder response or display version. No samples were accepted.")
                return
            }
            do { log = try diagnostics().openSegment() }
            catch {
                finish("Unable to create the private diagnostic log.")
                return
            }
            timing.consumedMetadata()
            metadataAccepted = true
            build = supported
            event("Paired")
            status = "Paired — waiting for first reading"
            armTimeout(id, seconds: TimingLog.liveTimeout)
            readLine(id)
            return
        }
        guard let frame = try? decoder.decode(LinkFrame.self, from: line),
              frame.valid(expected: expected, previous: previous) else {
            finish("Invalid or out-of-sequence telemetry. Connection stopped.")
            return
        }
        var row = timing.begin(frame, session: id, decodeTick: decodeTick)
        let sample = LiveReading(frame: frame, receivedAt: row.receivedAt)
        do {
            var record = try timing.line()
            record.append(try JSONEncoder().encode(sample))
            record.append(10)
            guard record.count <= logLimit else { throw CocoaError(.fileWriteUnknown) }
            // Leave room for the final ACK timing at disconnect.
            if written + record.count + 1024 > logLimit {
                try log?.close()
                log = try diagnostics().openSegment()
                row.rotated = true
                written = 0
            }
            guard let log else { throw CocoaError(.fileWriteUnknown) }
            let write = LinkInstant()
            try log.write(contentsOf: record)
            let sync = LinkInstant()
            row.writeMs = write.elapsed(to: sync.tick)
            try log.synchronize()
            row.syncMs = sync.elapsed()
            timing.stored(row)
            written += record.count
        } catch {
            finish("Could not save the diagnostic reading. No ACK was sent.")
            return
        }
        // The verified client acknowledges a sample only after it has been stored.
        if frame.gap_ns > 3_500_000_000 { event("Telemetry gap over 3.5 seconds") }
        ingest(frame, reading: sample)
        previous = frame.uptime_ns
        expected += 1
        accepted = expected
        policy.accepted(accepted)
        if accepted == 1 { event(policy.attempt == 0 ? "Receiving readings" : "Reconnected") }
        status = "LIVE • Read only"
        sendLine("ACK \(frame.seq)\n", id: id)
        if current(id) {
            machineCheck.observe(frame, display: build, activity: sample.activity)
            let settings = RecipeMachineSettings(frame: frame)
            if recipeMachineSettings != settings { recipeMachineSettings = settings }
        }
    }

    func readyRecipeSettings(for pair: SavedPairing) -> RecipeMachineSettings? {
        guard active, !replayMode, !maintenanceBusy, pendingShot == nil, let credentials, let reading,
              credentials.address == pair.address, credentials.fingerprint == pair.fingerprint, credentials.token == pair.token,
              (0..<3).contains(Date().timeIntervalSince(reading.receivedAt)),
              machineCheck.result == .matches || machineCheck.result == .untested220 else { return nil }
        return recipeMachineSettings
    }

    func stop(background: Bool = false) {
        guard active else { return }
        if replayMode { endReplay("Replay stopped") }
        else { finish(background ? "Stopped in background" : "Disconnected manually") }
    }
    func useSimulation() {
        guard !active else { return }
        liveMode = false
        replayMode = false
        reading = nil
        accepted = 0
        status = "Disconnected"
        pendingShot = nil
        grindCandidate = nil
        recordingMessage = nil
        dashboardRecordedShot = nil
        preview = LiveFlowPreview()
        grindPreview = LiveFlowPreview(grind: true)
        showGrind = false
    }

    func finish(_ message: String, transient: Bool = false) {
        event(message)
        sessionID = UUID() // Ignore late callbacks from the old connection.
        closePendingShot()
        grindCandidate = nil
        deadline?.cancel()
        deadline = nil
        let old = connection
        connection = nil
        old?.stateUpdateHandler = nil
        old?.cancel()
        if let log {
            do {
                let last = try timing.line()
                if !last.isEmpty { try log.write(contentsOf: last) }
                try log.close()
            } catch { historyWarning = "Final timing record may be incomplete." }
        }
        timing = TimingLog()
        log = nil
        pending.removeAll()
        machineCheck = MachineCheck()
        build = nil
        reading = nil // Never display stale values as live.
        dashboardRecordedShot = nil
        preview = LiveFlowPreview()
        grindPreview = LiveFlowPreview(grind: true)
        showGrind = false
        retryOrStop(message, transient: transient)
    }
}
