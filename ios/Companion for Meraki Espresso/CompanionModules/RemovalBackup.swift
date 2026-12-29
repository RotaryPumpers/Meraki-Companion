import Foundation
import Security
import CryptoKit

struct RemovalReceipt: Codable {
    let filename, sha: String
    func verify() throws {
        guard MaintenanceSupport.match(filename, "removal-[0-9a-f]{32}[.]tar[.]gz"), validHex(sha) else { throw MaintenanceError("Invalid backup receipt.") }
        let url = try MaintenanceSupport.privateFolder().appendingPathComponent(filename)
        guard try RemovalArchive.hash(url) == sha else { throw MaintenanceError("Recovery backup checksum changed.") }
        try RemovalArchive.verify(url)
    }
}

@MainActor final class RemovalBackup {
    private let key: SecKey
    private let secret: Data
    let publicKey, pin, token: String
    private var listener: MaintenanceListener?
    private var authenticated = false
    private var receipt: RemovalReceipt?
    private var failed = false
    init() throws {
        let attributes = [kSecAttrKeyType as String: kSecAttrKeyTypeRSA, kSecAttrKeySizeInBits as String: 2048] as [String: Any]
        guard let key = SecKeyCreateRandomKey(attributes as CFDictionary,nil),
              let pub = SecKeyCopyPublicKey(key), let raw = SecKeyCopyExternalRepresentation(pub,nil) as Data?
        else { throw MaintenanceError("Cannot create private backup key.") }
        self.key = key
        var bytes = [UInt8](repeating: 0, count: 32)
        guard SecRandomCopyBytes(kSecRandomDefault, bytes.count, &bytes) == errSecSuccess else { throw MaintenanceError("Cannot create transfer token.") }
        secret = Data(bytes)
        token = bytes.map { String(format:"%02x",$0) }.joined()
        let alg = Data([0x30,0x0d,0x06,0x09,0x2a,0x86,0x48,0x86,0xf7,0x0d,0x01,0x01,0x01,0x05,0x00])
        let der = Self.der(0x30, alg + Self.der(0x03, Data([0])+raw))
        publicKey = der.base64EncodedString()
        pin = PackageCheck.digest(der)
    }
    private static func der(_ tag: UInt8, _ data: Data) -> Data {
        let n = data.count
        return Data(n < 128 ? [tag,UInt8(n)] : n < 256 ? [tag,0x81,UInt8(n)] : [tag,0x82,UInt8(n>>8),UInt8(n&255)]) + data
    }
    func start(local: String, host: String) async throws -> String {
        let server = try MaintenanceListener(local: local, peer: host) { [weak self] wire in
            guard let self else { return }
            do { try await self.receive(wire) } catch { if self.authenticated { self.failed = true }; throw error }
        }
        listener = server
        return try await server.start(local: local) + "/backup"
    }
    func close() { listener?.close() }
    private func receive(_ wire: MaintenanceWire) async throws {
        guard !authenticated else { return }
        let deadline = MaintenanceWire.deadline(1200)
        let (request, headers) = try await MaintenanceListener.headers(wire, deadline: deadline)
        guard request == "POST /backup HTTP/1.1", let n = Int(headers["x-rp-bytes"] ?? ""), (1...RemovalArchive.limit).contains(n),
              headers["transfer-encoding"] == nil, let wrapped = headers["x-rp-key"], wrapped.count <= 1024,
              let tag = headers["x-rp-auth"], validHex(tag) else { throw MaintenanceError("Invalid backup request.") }
        let mac = HMAC<SHA256>.authenticationCode(for: Data("rp-backup-v1\n\(wrapped)\n\(n)".utf8), using: SymmetricKey(data: secret))
        let expected = mac.map { String(format:"%02x",$0) }.joined()
        guard zip(expected.utf8,tag.utf8).reduce(UInt8(0), { $0 | ($1.0 ^ $1.1) }) == 0, !authenticated else { throw MaintenanceError("Backup authentication failed.") }
        authenticated = true
        guard headers["content-length"] == String(n + ((n+32767)/32768)*16),
              let encrypted = Data(base64Encoded: wrapped),
              let aes = SecKeyCreateDecryptedData(key,.rsaEncryptionOAEPSHA256,encrypted as CFData,nil) as Data?, aes.count == 32
        else { throw MaintenanceError("Backup encryption verification failed.") }
        let folder = try MaintenanceSupport.privateFolder()
        let name = "removal-" + MaintenanceSupport.nonce() + ".tar.gz"
        let target = folder.appendingPathComponent(name), temp = folder.appendingPathComponent(name+".partial")
        try Data().write(to: temp, options: [.atomic,.completeFileProtection])
        defer { try? FileManager.default.removeItem(at: temp) }
        let file = try FileHandle(forWritingTo: temp)
        defer { try? file.close() }
        let symmetric = SymmetricKey(data:aes)
        var left = n, index: UInt64 = 0
        while left > 0 {
            let count = min(left,32768)
            let block = try await wire.exact(count+16, deadline: deadline)
            var be = index.bigEndian
            let nonce = Data(repeating: 0,count:4) + withUnsafeBytes(of:&be) { Data($0) }
            let box = try AES.GCM.SealedBox(nonce: AES.GCM.Nonce(data:nonce),ciphertext:block.prefix(count),tag:block.suffix(16))
            let plain = try AES.GCM.open(box,using:symmetric)
            try file.write(contentsOf:plain)
            left -= plain.count
            index += 1
        }
        try file.synchronize()
        try file.close()
        try RemovalArchive.verify(temp)
        let sha = try RemovalArchive.hash(temp)
        try FileManager.default.moveItem(at:temp,to:target)
        let result = RemovalReceipt(filename:name,sha:sha)
        try result.verify()
        let body = "{\"verified\":true,\"sha256\":\"\(sha)\"}"
        try await wire.send(Data("HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nContent-Length: \(body.utf8.count)\r\nConnection: close\r\n\r\n\(body)".utf8), final:true)
        receipt = result
        _ = try? await wire.chunk(seconds:5)
    }
    func verified(_ output: String) async throws -> RemovalReceipt {
        for _ in 0..<150 {
            if failed { break }
            if let receipt {
                guard output.contains("RP_PRIVATE_BACKUP_VERIFIED sha256=" + receipt.sha + " machine_files_modified=no") else { break }
                return receipt
            }
            try await Task.sleep(nanoseconds:100_000_000)
        }
        throw MaintenanceError("Private encrypted recovery backup could not be verified. Removal has not been authorized.")
    }
}
