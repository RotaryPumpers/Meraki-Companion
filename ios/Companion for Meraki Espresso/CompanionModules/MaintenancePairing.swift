import Foundation
import Security
import CryptoKit
@preconcurrency import Network

@MainActor enum MaintenancePairing {
    static func read(_ shell: MaintenanceCommanding, host: String) async throws -> SavedPairing {
        let text = try await shell.command("cat /customer/rotarypumpers-beta-recovery/pairing/phone-pairing.json")
        let pair = try PairingImport.decode(Data(text.utf8))
        guard pair.address == nil || pair.address == host else { throw MaintenanceError("Pairing belongs to another machine.") }
        return SavedPairing(address: host, token: pair.token, fingerprint: pair.certificateSHA256)
    }
    static func pinnedWire(_ pair: SavedPairing, port: UInt16) throws -> MaintenanceWire {
        guard pair.valid else { throw MaintenanceError("Invalid phone pairing.") }
        let local = try MaintenanceSupport.localAddress(for: pair.address)
        let tls = NWProtocolTLS.Options()
        let options = tls.securityProtocolOptions
        sec_protocol_options_set_min_tls_protocol_version(options, .TLSv12)
        sec_protocol_options_set_max_tls_protocol_version(options, .TLSv12)
        sec_protocol_options_set_tls_resumption_enabled(options, false)
        sec_protocol_options_set_peer_authentication_required(options, true)
        let pin = pair.fingerprint
        sec_protocol_options_set_verify_block(options, { _, trust, complete in
            let t = sec_trust_copy_ref(trust).takeRetainedValue()
            guard let chain = SecTrustCopyCertificateChain(t) as? [SecCertificate], let leaf = chain.first else {
                complete(false); return
            }
            let hash = SHA256.hash(data: SecCertificateCopyData(leaf) as Data).map { String(format: "%02x", $0) }.joined()
            complete(zip(hash.utf8, pin.utf8).reduce(UInt8(0)) { $0 | ($1.0 ^ $1.1) } == 0)
        }, .main)
        let tcp = NWProtocolTCP.Options()
        tcp.noDelay = true
        let parameters = NWParameters(tls: tls, tcp: tcp)
        parameters.requiredInterfaceType = .wifi
        parameters.requiredLocalEndpoint = .hostPort(host: NWEndpoint.Host(local), port: .any)
        return try MaintenanceWire(host: pair.address, port: port, parameters: parameters)
    }
    // Same RP-STATE/1 probe as Android Build 169. No record entry or settings command.
    static func probe(_ pair: SavedPairing) async throws {
        let wire = try pinnedWire(pair, port: 9443)
        defer { wire.close() }
        try await wire.start()
        try await wire.send(Data("RP-STATE/1 \(pair.token)\n".utf8), seconds: 8)
        let line = try await wire.line(max: 4096, deadline: MaintenanceWire.deadline(8))
        let response = try MaintenanceSupport.json(line)
        guard let ui = response["ui"] as? String, ["stock", "merakiplus", "unknown"].contains(ui),
              let status = response["status"] as? String, !status.isEmpty else {
            throw MaintenanceError("Secure Link status did not verify.")
        }
    }
    static func verify(_ pair: SavedPairing, attempts: Int) async throws {
        for n in 0..<attempts {
            try Task.checkCancellation()
            do { try await probe(pair); return }
            catch { if n + 1 < attempts { try await Task.sleep(nanoseconds: 2_000_000_000) } }
        }
        throw MaintenanceError("The installed Secure Link did not verify. Use Pair this phone; do not reinstall.")
    }
    static func save(_ pair: SavedPairing) throws {
        try PairingStore.save(pair)
        guard let read = try PairingStore.load(), read.address == pair.address,
              read.token == pair.token, read.fingerprint == pair.fingerprint else {
            throw MaintenanceError("Saved pairing could not be confirmed.")
        }
    }
}
