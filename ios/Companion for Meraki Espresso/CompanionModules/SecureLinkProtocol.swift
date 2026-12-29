import Foundation

// MARK: Secure Link — Alpha 0.5.3, connection and read-only telemetry only
// Wire contract verified against RotaryPumpers/Meraki-Companion-Home-Assistant:
// meraki_companion/rootfs/app/meraki_bridge/protocol.py and monitor.py.
// No installer, settings commands, firmware changes or machine operations.

struct SecureLinkPairing: Decodable {
    let wireProtocol: String
    let port: Int
    let certificateSHA256: String
    let token: String
    let address: String?
    enum CodingKeys: String, CodingKey {
        case wireProtocol = "protocol", port
        case certificateSHA256 = "certificate_sha256", token, address
    }

    private enum Extra: String, CodingKey {
        case host, privateKey = "private_key_pem", certificate = "certificate_pem"
    }

    init(from decoder: Decoder) throws {
        let values = try decoder.container(keyedBy: CodingKeys.self)
        let extra = try decoder.container(keyedBy: Extra.self)
        let host = try extra.decodeIfPresent(String.self, forKey: .host)
        let ip = try values.decodeIfPresent(String.self, forKey: .address)
        guard !extra.contains(.privateKey), !extra.contains(.certificate),
              host == nil || ip == nil || host == ip else { throw CocoaError(.fileReadCorruptFile) }
        address = ip ?? host
        if let address, !privateLANAddress(address) { throw CocoaError(.fileReadCorruptFile) }
        wireProtocol = try values.decode(String.self, forKey: .wireProtocol)
        port = try values.decode(Int.self, forKey: .port)
        certificateSHA256 = try values.decode(String.self, forKey: .certificateSHA256).lowercased()
        token = try values.decode(String.self, forKey: .token)
    }

    static func scanned(_ text: String) throws -> Self {
        guard text.utf8.count <= 2048 else { throw CocoaError(.fileReadCorruptFile) }
        let pair = try JSONDecoder().decode(Self.self, from: Data(text.utf8))
        guard pair.valid else { throw CocoaError(.fileReadCorruptFile) }
        return pair
    }

    var valid: Bool {
        wireProtocol == "rp-secure-stream-v1" && port == 9443 &&
        validHex(token) && validHex(certificateSHA256)
    }
}

func validHex(_ value: String) -> Bool {
    value.utf8.count == 64 && value.utf8.allSatisfy { (48...57).contains($0) || (97...102).contains($0) }
}

func privateLANAddress(_ value: String) -> Bool {
    let parts = value.split(separator: ".", omittingEmptySubsequences: false)
    guard parts.count == 4 else { return false }
    let numbers = parts.compactMap { part -> Int? in
        guard !part.isEmpty, part.utf8.allSatisfy({ (48...57).contains($0) }),
              let number = Int(part), (0...255).contains(number),
              String(number) == String(part) else { return nil }
        return number
    }
    guard numbers.count == 4 else { return false }
    return numbers[0] == 10 ||
        (numbers[0] == 172 && (16...31).contains(numbers[1])) ||
        (numbers[0] == 192 && numbers[1] == 168)
}

struct LinkMetadata: Decodable {
    let type: String
    let format: String
    let stream_protocol: Int
    let register_count: Int
    let period_ms: Int
    let source: String
    let sensor_synchronous: Bool
    let display_sha256: String
    let display_build: String?

    var supportedBuild: String? {
        guard type == "metadata", format == "rp-display-cache-v1",
              stream_protocol == 2, register_count == 112, period_ms == 500,
              source == "display_cache", !sensor_synchronous else { return nil }
        let builds = [
            "df0c10a7c72a710ff5fb703c39e97a47e69f4fc2032e0fb6be54000784665473": "1.1.1-69",
            "434068e7deb042ec6d6b98d004ce83f8dc2a1a178c4df927335c662369346281": "1.1.1-70"
        ]
        guard let build = builds[display_sha256],
              display_build == nil || display_build == build else { return nil }
        return build
    }
}

struct LinkFrame: Decodable {
    let type: String
    let seq: Int
    let uptime_ns: Int64
    let gap_ns: Int64
    let read_duration_ns: Int64
    let registers: [Int]
    let preferences: [Int]
    var delivery_queue_ns: Int64? = nil
    var previous_ack_wait_ns: Int64? = nil

    func valid(expected: Int, previous: Int64?) -> Bool {
        guard type == "sample", seq == expected,
              uptime_ns >= 0, gap_ns >= 0,
              (0...1_000_000_000).contains(read_duration_ns),
              registers.count == 112, preferences.count == 13,
              registers.allSatisfy({ (0...65535).contains($0) }),
              preferences.allSatisfy({ (0...255).contains($0) }) else { return false }
        if let previous {
            guard uptime_ns > previous, gap_ns == uptime_ns - previous else { return false }
        } else {
            guard gap_ns == 0 else { return false }
        }
        let brew = registers[22] == 1 || registers[33] & 0x1000 != 0
        return registers[22] <= 1 && registers[41] <= 1800 && registers[42] <= 1600 &&
            !(brew && registers[16] != 0)
    }
}


extension LinkFrame {
    // Advisory timing fields must never make a valid sample fail validation.
    private enum Keys: CodingKey {
        case type, seq, uptime_ns, gap_ns, read_duration_ns, registers, preferences
        case delivery_queue_ns, previous_ack_wait_ns
    }

    init(from decoder: Decoder) throws {
        let fields = try decoder.container(keyedBy: Keys.self)
        func duration(_ key: Keys) -> Int64? {
            guard let value = try? fields.decode(Int64.self, forKey: key), value >= 0 else { return nil }
            return value
        }
        self.init(type: try fields.decode(String.self, forKey: .type),
                  seq: try fields.decode(Int.self, forKey: .seq),
                  uptime_ns: try fields.decode(Int64.self, forKey: .uptime_ns),
                  gap_ns: try fields.decode(Int64.self, forKey: .gap_ns),
                  read_duration_ns: try fields.decode(Int64.self, forKey: .read_duration_ns),
                  registers: try fields.decode([Int].self, forKey: .registers),
                  preferences: try fields.decode([Int].self, forKey: .preferences),
                  delivery_queue_ns: duration(.delivery_queue_ns),
                  previous_ack_wait_ns: duration(.previous_ack_wait_ns))
    }
}

enum PairingCheck {
    static func canSave(request: UUID?, session: UUID, active: Bool, live: Bool, replay: Bool) -> Bool {
        request == session && active && live && !replay
    }
}
