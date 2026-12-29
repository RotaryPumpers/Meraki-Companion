import Foundation
import Security

// One opt-in, device-local record. No cloud synchronization, logs or preferences.
struct SavedPairing: Codable {
    let address: String
    let token: String
    let fingerprint: String

    var valid: Bool {
        privateLANAddress(address) && validHex(token) && validHex(fingerprint)
    }
}

enum PairingStore {
    enum StoreError: Error {
        case invalid
        case keychain(OSStatus)
    }

    private static var query: [String: Any] {
        [kSecClass as String: kSecClassGenericPassword,
         kSecAttrService as String: "com.rotarypumpers.companion.secure-link",
         kSecAttrAccount as String: "verified-pairing-v1",
         kSecAttrSynchronizable as String: false]
    }

    static func load() throws -> SavedPairing? {
        var request = query
        request[kSecReturnData as String] = true
        request[kSecMatchLimit as String] = kSecMatchLimitOne
        var result: CFTypeRef?
        let status = SecItemCopyMatching(request as CFDictionary, &result)
        if status == errSecItemNotFound { return nil }
        guard status == errSecSuccess else { throw StoreError.keychain(status) }
        guard let data = result as? Data, data.count <= 8192,
              let saved = try? JSONDecoder().decode(SavedPairing.self, from: data),
              saved.valid else { throw StoreError.invalid }
        return saved
    }

    static func save(_ pairing: SavedPairing) throws {
        guard pairing.valid else { throw StoreError.invalid }
        let data = try JSONEncoder().encode(pairing)
        let attributes: [String: Any] = [
            kSecValueData as String: data,
            kSecAttrAccessible as String: kSecAttrAccessibleWhenUnlockedThisDeviceOnly
        ]
        let updated = SecItemUpdate(query as CFDictionary, attributes as CFDictionary)
        if updated == errSecSuccess { return }
        guard updated == errSecItemNotFound else { throw StoreError.keychain(updated) }
        var item = query
        for (key, value) in attributes { item[key] = value }
        let added = SecItemAdd(item as CFDictionary, nil)
        guard added == errSecSuccess else { throw StoreError.keychain(added) }
    }

    static func forget() throws {
        let status = SecItemDelete(query as CFDictionary)
        guard status == errSecSuccess || status == errSecItemNotFound else {
            throw StoreError.keychain(status)
        }
    }
}

enum PairingImport {
    enum ImportError: Error { case invalid }
    static let limit = 8192

    static func decode(_ data: Data) throws -> SecureLinkPairing {
        guard !data.isEmpty, data.count <= limit,
              let pairing = try? JSONDecoder().decode(SecureLinkPairing.self, from: data),
              pairing.valid else { throw ImportError.invalid }
        if let address = pairing.address, !privateLANAddress(address) {
            throw ImportError.invalid
        }
        return pairing
    }

    static func read(_ url: URL) throws -> SecureLinkPairing {
        let handle = try FileHandle(forReadingFrom: url)
        defer { try? handle.close() }
        var data = Data()
        while data.count <= limit {
            guard let chunk = try handle.read(upToCount: limit + 1 - data.count),
                  !chunk.isEmpty else { break }
            data.append(chunk)
        }
        return try decode(data)
    }
}
