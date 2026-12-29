import Foundation
import CryptoKit
import Security
import Darwin

struct MaintenanceError: LocalizedError {
    let message: String
    init(_ message: String) { self.message = message }
    var errorDescription: String? { message }
}

enum MaintenanceSupport {
    static let installerSHA = "584491abafee1708640551c91a1f9ed062f309f6de5a8daca37636008d6dd24e"
    static let returnSHA = "76392298f62ccc7024f95bd62d62e75938b5afeedc3ac0ab33d498c4c99ff168"
    static let captureSHA = "78cff842c85a653fd174918bc43544a385792205f59373eb61760d7b6dd1b2fa"
    static let returnVersion = "0.4.6-service-return-beta52-r7"
    static func nonce() -> String { UUID().uuidString.replacingOccurrences(of: "-", with: "").lowercased() }
    static func match(_ value: String, _ pattern: String) -> Bool {
        value.range(of: "^(?:" + pattern + ")$", options: .regularExpression) != nil
    }
    static func json(_ value: String) throws -> [String: Any] {
        guard let result = try JSONSerialization.jsonObject(with: Data(value.utf8)) as? [String: Any]
        else { throw MaintenanceError("Invalid machine response.") }
        return result
    }
    static func hashLine(_ value: String, path: String) throws -> String {
        guard value.hasSuffix("  " + path), let first = value.split(separator: " ").first,
              validHex(String(first)), value == String(first) + "  " + path
        else { throw MaintenanceError("Machine checksum could not be verified.") }
        return String(first)
    }
    static func resource(_ name: String) throws -> Data {
        guard let url = Bundle.main.url(forResource: name, withExtension: "rpdata", subdirectory: "MachineResources")
                ?? Bundle.main.url(forResource: name, withExtension: "rpdata")
        else { throw MaintenanceError("Bundled machine software is missing.") }
        return try Data(contentsOf: url, options: .mappedIfSafe)
    }
    static func verifiedTool(_ name: String, size: Int, sha: String) throws -> Data {
        let data = try resource(name)
        guard data.count == size, PackageCheck.digest(data) == sha
        else { throw MaintenanceError("Bundled utility checksum failed.") }
        return data
    }
    static func installResources() throws -> [String: Data] {
        let manifest = try resource("release.json"), signature = try resource("release.sig")
        guard manifest == PackageCheck.manifest, signature == PackageCheck.signature,
              PackageCheck.trusted(manifest, proof: signature),
              let index = try JSONSerialization.jsonObject(with: manifest) as? [String: Any],
              let files = index["files"] as? [[String: Any]], files.count == 9
        else { throw MaintenanceError("Signed machine package could not be verified.") }
        var result = ["/payload/release.json": manifest]
        for item in files {
            guard let name = item["name"] as? String, match(name, "rp-[a-z0-9-]+"),
                  let size = item["size"] as? Int, let sha = item["sha256"] as? String, validHex(sha)
            else { throw MaintenanceError("Invalid signed payload entry.") }
            result["/payload/" + name] = try verifiedTool(name, size: size, sha: sha)
        }
        result["/installer"] = try verifiedTool("installer-armv7", size: 7602336, sha: installerSHA)
        return result
    }

    // Use only the Wi-Fi IPv4 interface on the same subnet; do not route setup over cellular/VPN.
    static func localAddress(for peer: String) throws -> String {
        guard privateLANAddress(peer) else { throw MaintenanceError("Enter a private LAN IPv4 address.") }
        var head: UnsafeMutablePointer<ifaddrs>?
        guard getifaddrs(&head) == 0, let first = head else { throw MaintenanceError("Wi-Fi is unavailable.") }
        defer { freeifaddrs(first) }
        var cursor: UnsafeMutablePointer<ifaddrs>? = first
        var remote = in_addr()
        guard peer.withCString({ inet_pton(AF_INET, $0, &remote) }) == 1 else { throw MaintenanceError("Invalid address.") }
        while let ptr = cursor {
            let item = ptr.pointee
            cursor = item.ifa_next
            guard String(cString: item.ifa_name) == "en0", let addr = item.ifa_addr, let mask = item.ifa_netmask,
                  Int32(addr.pointee.sa_family) == AF_INET, Int32(mask.pointee.sa_family) == AF_INET
            else { continue }
            let local = addr.withMemoryRebound(to: sockaddr_in.self, capacity: 1) { $0.pointee.sin_addr }
            let bits = mask.withMemoryRebound(to: sockaddr_in.self, capacity: 1) { $0.pointee.sin_addr.s_addr }
            guard bits != 0, (local.s_addr & bits) == (remote.s_addr & bits),
                  local.s_addr != remote.s_addr,
                  (remote.s_addr & ~bits) != 0, (remote.s_addr & ~bits) != ~bits else { continue }
            var copy = local
            var buf = [CChar](repeating: 0, count: Int(INET_ADDRSTRLEN))
            guard inet_ntop(AF_INET, &copy, &buf, socklen_t(INET_ADDRSTRLEN)) != nil else { continue }
            let address = String(cString: buf)
            if privateLANAddress(address) { return address }
        }
        throw MaintenanceError("Join the same trusted Wi-Fi subnet as the Meraki.")
    }

    static func privateFolder() throws -> URL {
        let root = try RecoveryVault.local().folder.appendingPathComponent("MachineMaintenance", isDirectory: true)
        try FileManager.default.createDirectory(at: root, withIntermediateDirectories: true)
        var values = URLResourceValues()
        values.isExcludedFromBackup = true
        var path = root
        try path.setResourceValues(values)
        return root
    }
    static func privateWrite(_ data: Data, to url: URL) throws {
        try data.write(to: url, options: [.atomic, .completeFileProtection])
        guard try Data(contentsOf: url) == data else { throw MaintenanceError("Private recovery write could not be verified.") }
    }
}
