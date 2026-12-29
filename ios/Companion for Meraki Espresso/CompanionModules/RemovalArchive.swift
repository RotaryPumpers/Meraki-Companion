import Foundation
import CryptoKit
import zlib

enum RemovalArchive {
    static let limit = 96 * 1024 * 1024
    private struct Index: Decodable {
        struct Entry: Decodable { let Path, Kind: String; let Size: Int?; let SHA, Target: String? }
        let schema: Int
        let files: [Entry]
    }
    static func verify(_ url: URL) throws {
        let compressed = try FileHandle(forReadingFrom: url)
        defer { try? compressed.close() }
        guard try compressed.read(upToCount: 2) == Data([0x1f,0x8b]) else { throw MaintenanceError("Not a gzip recovery archive.") }
        guard let gz = gzopen(url.path, "rb") else { throw MaintenanceError("Cannot open recovery archive.") }
        defer { gzclose(gz) }
        var expanded = 0
        func read(_ n: Int) throws -> Data {
            guard n >= 0, n <= 2 * 1024 * 1024 else { throw MaintenanceError("Invalid recovery archive length.") }
            expanded += n
            guard expanded <= limit + 8 * 1024 * 1024 else { throw MaintenanceError("Recovery archive too large.") }
            var bytes = [UInt8](repeating: 0, count: n)
            var offset = 0
            while offset < n {
                let got = bytes.withUnsafeMutableBytes { raw in gzread(gz, raw.baseAddress!.advanced(by: offset), UInt32(n-offset)) }
                guard got > 0 else { throw MaintenanceError("Recovery archive truncated.") }
                offset += Int(got)
            }
            return Data(bytes)
        }
        func string(_ h: Data, _ off: Int, _ count: Int) -> String {
            String(decoding: h[off..<(off+count)].prefix(while: { $0 != 0 }), as: UTF8.self)
        }
        func octal(_ h: Data, _ off: Int, _ n: Int) throws -> Int {
            let s = string(h, off, n).trimmingCharacters(in: .whitespaces)
            guard let value = Int(s.isEmpty ? "0" : s, radix: 8), value >= 0 else { throw MaintenanceError("Invalid tar header.") }
            return value
        }
        var expected: [String: Index.Entry]?
        var seen = Set<String>(), total = 0
        while true {
            let h = try read(512)
            if h.allSatisfy({ $0 == 0 }) { break }
            let sum = h.enumerated().reduce(0) { $0 + ((148..<156).contains($1.offset) ? 32 : Int($1.element)) }
            guard try sum == octal(h, 148, 8) else { throw MaintenanceError("Recovery tar checksum failed.") }
            let prefix = string(h, 345, 155)
            var name = (prefix.isEmpty ? "" : prefix + "/") + string(h, 0, 100)
            while name.hasSuffix("/") { name.removeLast() }
            guard !name.isEmpty, !name.hasPrefix("/"), !name.contains(".."), seen.insert(name).inserted, seen.count <= 5000 else { throw MaintenanceError("Invalid recovery path.") }
            let size = try octal(h, 124, 12), type = h[156]
            guard size <= limit, total <= limit-size else { throw MaintenanceError("Recovery size exceeded.") }
            total += size
            if expected == nil {
                guard name == "recovery-manifest.json", size <= 2 * 1024 * 1024, [0,48].contains(type) else { throw MaintenanceError("Missing recovery manifest.") }
                let index = try JSONDecoder().decode(Index.self, from: read(size))
                guard index.schema == 1, !index.files.isEmpty, index.files.count <= 4999 else { throw MaintenanceError("Invalid recovery manifest.") }
                var entries: [String: Index.Entry] = [:]
                for entry in index.files {
                    guard entries.updateValue(entry, forKey: entry.Path) == nil else { throw MaintenanceError("Duplicate recovery entry.") }
                }
                expected = entries
            } else {
                guard let entry = expected?.removeValue(forKey: name) else { throw MaintenanceError("Unexpected recovery entry.") }
                switch entry.Kind {
                case "file":
                    guard [0,48].contains(type), entry.Size == size else { throw MaintenanceError("Recovery file length mismatch.") }
                    var left = size, hash = SHA256()
                    while left > 0 {
                        let data = try read(min(32768,left)); hash.update(data: data); left -= data.count
                    }
                    guard hash.finalize().map({ String(format:"%02x",$0) }).joined() == entry.SHA else { throw MaintenanceError("Recovery file checksum mismatch.") }
                case "dir": guard type == 53, size == 0 else { throw MaintenanceError("Invalid recovery directory.") }
                case "link": guard type == 50, size == 0, string(h,157,100) == entry.Target else { throw MaintenanceError("Invalid recovery link.") }
                default: throw MaintenanceError("Unsupported recovery entry.")
                }
            }
            _ = try read((512-size%512)%512)
        }
        guard let expected, expected.isEmpty else { throw MaintenanceError("Incomplete recovery archive.") }
        // Consume the gzip trailer, bounded, including tar zero padding.
        var bytes = [UInt8](repeating: 0, count: 8192)
        while true {
            let n = bytes.withUnsafeMutableBytes { gzread(gz, $0.baseAddress!, 8192) }
            guard n >= 0 else { throw MaintenanceError("Recovery gzip checksum mismatch.") }
            if n == 0 { break }
            expanded += Int(n)
            guard expanded <= limit + 8 * 1024 * 1024, bytes.prefix(Int(n)).allSatisfy({ $0 == 0 }) else { throw MaintenanceError("Unexpected archive trailer.") }
        }
        var errorCode: Int32 = 0
        _ = gzerror(gz, &errorCode)
        guard gzeof(gz) != 0, errorCode == Z_OK || errorCode == Z_STREAM_END else { throw MaintenanceError("Incomplete gzip trailer.") }
    }
    static func hash(_ url: URL) throws -> String {
        let handle = try FileHandle(forReadingFrom: url)
        defer { try? handle.close() }
        var hash = SHA256(), size = 0
        while let data = try handle.read(upToCount: 32768), !data.isEmpty {
            size += data.count
            guard size <= limit else { throw MaintenanceError("Backup too large.") }
            hash.update(data: data)
        }
        return hash.finalize().map { String(format: "%02x", $0) }.joined()
    }
}
