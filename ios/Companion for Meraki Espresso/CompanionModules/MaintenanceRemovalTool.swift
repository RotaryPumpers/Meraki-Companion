import Foundation
import OSLog
import zlib

@MainActor final class MaintenanceRemovalTool {
    private static let transferLog = Logger(subsystem: "com.rotarypumpers.Companion", category: "TransferProbe")
    static let path = "/tmp/rp-service-return-armv7"
    private static let allowed = Set([
        "89441c6c770b36b66eff5a757e5e92b76fb1590c4d78e749f0e9ce56edf115a6",
        "0279b8401fc5c6680860702be55953715eb553a111f8589afecdf535c2fef22d",
        "1a5b7451737675af1ae8195ff4f19b26d219a0d3869e122b4e2b86c85346e03b",
        "4204d1ade8e8c2970402bff7908928284ae0b0ffe2ab56deebbe6db0e91530eb",
        "05beae61d40173045e02f6d3fba6e3c433deaad62c5f8c183d056188fd7ec233",
        MaintenanceSupport.returnSHA])
    let shell: MaintenanceShell
    let host: String
    let clean: Bool
    private var staged = false
    private init(shell: MaintenanceShell, host: String, clean: Bool) { self.shell = shell; self.host = host; self.clean = clean }
    static func open(host: String, clean: Bool) async throws -> MaintenanceRemovalTool {
        let shell = try await MaintenanceShell.open(host)
        do {
            guard try await shell.command("id -u\nuname -m",seconds:10) == "0\narmv7l" else { throw MaintenanceError("Unsupported machine shell.") }
            return MaintenanceRemovalTool(shell:shell,host:host,clean:clean)
        } catch { shell.close(); throw error }
    }
    func close() { shell.close() }
    func identity() async throws -> MaintenanceIdentity { try await MaintenanceIdentity.read(shell) }

    static func transferOnly(host: String, includeInstall: Bool, progress: (Int, Int, Int) -> Void) async throws {
        let tool = try MaintenanceSupport.verifiedTool("service-return-armv7", size: 7471264, sha: MaintenanceSupport.returnSHA)
        let install = includeInstall ? try MaintenanceSupport.installResources() : [:]
        let files = install.merging(["/probe": tool]) { _, probe in probe }
        let paths = transferProbePaths(install)
        let probes = try paths.map { path in
            guard let data = files[path] else { throw MaintenanceError("A transfer test asset is missing.") }
            return (path: path, size: data.count, sha: PackageCheck.digest(data))
        }
        let machine = try await open(host: host, clean: false)
        defer { machine.close() }
        let local = try MaintenanceSupport.localAddress(for: host)
        var senderProcessed: Bool?
        let server = try MaintenanceListener.assetServer(local: local, peer: host, files: files, resumable: true) {
            senderProcessed = $0
        }
        defer { server.close() }
        let base = try await server.start(local: local)
        for pass in 1...3 {
            for (index, probe) in probes.enumerated() {
                try Task.checkCancellation()
                progress(pass, index + 1, probes.count)
                senderProcessed = nil
                do {
                    try await transferProbe(machine.shell, url: base + probe.path, size: probe.size, sha: probe.sha)
                } catch let error as MaintenanceError {
                    let sender: String
                    switch senderProcessed {
                    case .none: sender = "The iPhone did not accept a request for this file."
                    case .some(false): sender = "The iPhone accepted the request, but TCP did not finish processing the send."
                    case .some(true): sender = "The iPhone handed the response to TCP."
                    }
                    throw MaintenanceError("Transfer test \(pass) of 3 failed at \(probe.path). \(error.message) \(sender)")
                }
            }
        }
        try Task.checkCancellation()
    }

    static func transferProbePaths(_ install: [String: Data]) -> [String] {
        let first = ["/probe", "/installer", "/payload/release.json", "/payload/release.sig"]
        return ["/probe"] + first.dropFirst().filter { install[$0] != nil }
            + install.keys.filter { !first.contains($0) }.sorted()
    }

    static func transferProbe(_ shell: MaintenanceCommanding, url: String, size: Int, sha: String) async throws {
        guard MaintenanceSupport.match(url, "http://[0-9.]+:[0-9]+/(probe|installer|payload/(release[.]json|release[.]sig|rp-[a-z0-9-]+))"),
              size > 0, validHex(sha) else {
            throw MaintenanceError("Invalid transfer probe.")
        }
        let dir = "/tmp/rp-transfer-probe-" + MaintenanceSupport.nonce()
        let file = dir + "/tool"
        // The probe never chmods or executes the downloaded tool. The exit trap
        // removes only the nonce-named probe files even if wget or hashing fails.
        let command = """
        (
        umask 077
        mkdir -m 700 \(dir) || { echo RP_PROBE_TEMP_FAILED; exit 1; }
        trap 'rm -f \(file) \(dir)/wget.log; rmdir \(dir)' 0
        trap 'exit 1' HUP INT TERM
        \(MaintenanceChecks.downloadAttempts(path: file, url: url, size: size, stderr: dir + "/wget.log"))
        if [ "$rc" -ne 0 ]; then
            reason=unknown
            if [ "$rc" -ge 128 ]; then reason=deadline
            elif grep -qi 'refused' \(dir)/wget.log; then reason=refused
            elif grep -qi 'reset by peer' \(dir)/wget.log; then reason=reset
            elif grep -Eqi 'timed out|timeout' \(dir)/wget.log; then reason=timeout
            elif grep -Eqi 'no route|unreachable' \(dir)/wget.log; then reason=unreachable
            elif grep -qi 'server returned error' \(dir)/wget.log; then reason=http
            fi
            printf 'RP_PROBE_DOWNLOAD_FAILED %s %s %s %s\\n' "$rc" "$n" "$reason" "$attempt"
            exit 1
        fi
        [ "$(wc -c < \(file))" -eq \(size) ] || { echo RP_PROBE_SIZE_FAILED; exit 1; }
        h=$(sha256sum < \(file)) || exit 1
        [ "${h%% *}" = \(sha) ] || { echo RP_PROBE_HASH_FAILED; exit 1; }
        rm -f \(file) \(dir)/wget.log && rmdir \(dir) || { echo RP_PROBE_CLEANUP_FAILED; exit 1; }
        trap - 0
        [ ! -e \(dir) ] && [ ! -L \(dir) ] || { echo RP_PROBE_CLEANUP_FAILED; exit 1; }
        printf 'RP_PROBE_OK %s\\n' "$attempt"
        ) 2>/dev/null
        """
        let result = try await shell.command(command, seconds: MaintenanceChecks.downloadDeadline)
        switch result {
        case "RP_PROBE_SIZE_FAILED": throw MaintenanceError("The received size did not match.")
        case "RP_PROBE_HASH_FAILED": throw MaintenanceError("The received SHA-256 did not match.")
        case "RP_PROBE_CLEANUP_FAILED": throw MaintenanceError("Temporary-file deletion was not verified.")
        default:
            let parts = result.split(whereSeparator: \.isWhitespace)
            if parts.count == 2, parts[0] == "RP_PROBE_OK", let attempts = Int(parts[1]), (1...4).contains(attempts) {
                transferLog.notice("Verified and deleted probe after \(attempts) download attempts")
                return
            }
            if parts.count == 5, parts[0] == "RP_PROBE_DOWNLOAD_FAILED", let code = Int(parts[1]), let bytes = Int(parts[2]),
               let attempts = Int(parts[4]), (1...4).contains(attempts) {
                let reasons = ["deadline":"transfer deadline reached","refused":"connection refused",
                               "reset":"connection reset","timeout":"network read timed out","unreachable":"host unreachable",
                               "http":"HTTP error"]
                let reason = reasons[String(parts[3])] ?? "download stopped"
                throw MaintenanceError("Meraki downloader: \(reason), exit \(code), \(bytes) of \(size) bytes after \(attempts) attempts.")
            }
            throw MaintenanceError("The machine did not confirm a successful transfer and cleanup.")
        }
    }

    private func inspect(_ path: String) async throws -> String? {
        let out = try await shell.command("if [ -L \(path) ]; then echo UNSAFE; elif [ -f \(path) ]; then sha256sum < \(path); elif [ -e \(path) ]; then echo UNSAFE; else echo ABSENT; fi")
        if out == "ABSENT" { return nil }
        guard let hash = out.split(whereSeparator: { $0.isWhitespace }).first, validHex(String(hash)) else { throw MaintenanceError("Unrecognized temporary removal utility retained.") }
        return String(hash)
    }
    private func guardPath(_ p: String, sha: String?) -> String {
        if let sha { return "[ ! -L \(p) ] && [ -f \(p) ] && { h=$(sha256sum < \(p)) && [ \"$(echo \"$h\" | cut -d' ' -f1)\" = \"\(sha)\" ]; }" }
        return "[ ! -L \(p) ] && [ ! -e \(p) ]"
    }
    private var notRunning: String {
        "{ command -v readlink >/dev/null 2>&1 && { busy=0; for e in /proc/[0-9]*/exe; do [ \"$(readlink \"$e\" 2>/dev/null)\" = \"\(Self.path)\" ] && busy=1; done; [ \"$busy\" = 0 ]; }; }"
    }
    private func selfTest(_ p: String) async throws {
        let result = try await shell.command(p + " --self-test 2>&1")
        guard MaintenanceSupport.match(result,"RP_SERVICE_RETURN_SELF_TEST_OK version=0[.]4[.]6-service-return-beta52-r7 device_access=no catalog_paths=[0-9]+") else { throw MaintenanceError("Removal utility self-test failed.") }
    }
    static func compressedTool(_ tool: Data) throws -> Data {
        var stream = z_stream()
        guard deflateInit2_(&stream, Z_DEFAULT_COMPRESSION, Z_DEFLATED, MAX_WBITS + 16, 8,
                            Z_DEFAULT_STRATEGY, zlibVersion(), Int32(MemoryLayout<z_stream>.size)) == Z_OK else {
            throw MaintenanceError("Could not compress the verified removal utility.")
        }
        defer { deflateEnd(&stream) }
        let capacity = Int(deflateBound(&stream, uLong(tool.count)))
        var compressed = Data(count: capacity)
        let result = tool.withUnsafeBytes { input in
            compressed.withUnsafeMutableBytes { output in
                stream.next_in = UnsafeMutablePointer(mutating: input.bindMemory(to: Bytef.self).baseAddress)
                stream.avail_in = uInt(tool.count)
                stream.next_out = output.bindMemory(to: Bytef.self).baseAddress
                stream.avail_out = uInt(capacity)
                return deflate(&stream, Z_FINISH)
            }
        }
        guard result == Z_STREAM_END else { throw MaintenanceError("Could not compress the verified removal utility.") }
        return compressed.prefix(Int(stream.total_out))
    }
    func stage() async throws {
        if staged { return }
        let memory = try await shell.command("cat /proc/meminfo")
        var values: [String: Int] = [:]
        for line in memory.split(separator:"\n") {
            let fields = line.split(whereSeparator: { $0.isWhitespace })
            if fields.count >= 2, let n = Int(fields[1]), n >= 0, n < 1_000_000_000 { values[String(fields[0])] = n }
        }
        guard (values["MemAvailable:"] ?? ((values["MemFree:"] ?? 0)+(values["Buffers:"] ?? 0))) >= 20480 else { throw MaintenanceError("Insufficient machine memory for removal.") }
        let path = Self.path, sha = MaintenanceSupport.returnSHA
        let old = try await inspect(path)
        guard old == nil || Self.allowed.contains(old!) else { throw MaintenanceError("Unrecognized removal tool retained.") }
        guard try await shell.command("if " + notRunning + "; then echo OK; else echo BUSY; fi") == "OK" else { throw MaintenanceError("Removal utility already running.") }
        if old == sha { try await selfTest(path); staged = true; return }
        let data = try MaintenanceSupport.verifiedTool("service-return-armv7",size:7471264,sha:sha)
        let gzip = try await shell.command("if command -v gzip >/dev/null 2>&1; then echo YES; else echo NO; fi") == "YES"
        let payload = gzip ? try Self.compressedTool(data) : data
        let local = try MaintenanceSupport.localAddress(for:host)
        let server = try MaintenanceListener.assetServer(local:local,peer:host,files:["/return":payload],resumable:true)
        defer { server.close() }
        let base = try await server.start(local:local)
        let dir = path+"-stage-"+MaintenanceSupport.nonce(), temp = dir+"/tool"
        let download = gzip ? dir+"/download" : temp
        guard try await shell.command("mkdir -m 700 "+dir+" && echo OK") == "OK" else { throw MaintenanceError("Temporary staging unavailable.") }
        do {
            try await MaintenanceChecks.fetch(shell,path:download,url:base+"/return",size:payload.count,
                                              sha:gzip ? PackageCheck.digest(payload) : sha)
            if gzip {
                guard try await shell.command("gzip -dc < "+download+" > "+temp+" && echo OK") == "OK",
                      try await inspect(temp) == sha else { throw MaintenanceError("Expanded removal utility checksum failed.") }
                _ = try await shell.command("rm -f "+download)
            }
            guard try await shell.command("chmod 700 "+temp+" && echo OK") == "OK" else { throw MaintenanceError("Cannot prepare removal utility.") }
            try await selfTest(temp)
            guard try await shell.command("if "+guardPath(temp,sha:sha)+" && "+guardPath(path,sha:old)+" && "+notRunning+"; then mv -f "+temp+" "+path+" && echo OK; else echo CHANGED; fi") == "OK",
                  try await inspect(path) == sha else { throw MaintenanceError("Temporary utility changed; retained.") }
            _ = try await shell.command("rmdir "+dir)
            staged = true
        } catch {
            _ = try? await shell.command("if [ ! -L "+dir+" ] && [ -d "+dir+" ]; then rm -f "+temp+" "+dir+"/download; rmdir "+dir+"; fi")
            throw error
        }
    }
    func action(_ action: String) async throws -> [String: Any] {
        guard ["clear-abandoned","plan","prepare","finish","verify"].contains(action) else { throw MaintenanceError("Invalid removal action.") }
        try await stage()
        let retention = !clean || action == "clear-abandoned" ? " --keep-recovery" : ""
        let out = try await shell.command(Self.path+retention+" --action "+action+(action == "verify" ? " --remove-tool" : "")+" 2>&1",seconds:1500)
        guard let last = out.split(separator:"\n").last else { throw MaintenanceError("Removal utility did not return a verified result.") }
        return try MaintenanceSupport.json(String(last))
    }
    func backup() async throws -> RemovalReceipt {
        try await stage()
        let receiver = try RemovalBackup()
        defer { receiver.close() }
        let url = try await receiver.start(local:MaintenanceSupport.localAddress(for:host),host:host)
        let command = Self.path+" --keep-recovery --action backup --backup-url "+url+" --backup-pin "+receiver.pin+" --backup-token "+receiver.token+" --backup-key "+receiver.publicKey+" 2>&1"
        let out = try await shell.command(command,seconds:1500)
        guard let last = out.split(separator:"\n").last else { throw MaintenanceError("Backup confirmation unavailable.") }
        let result = try MaintenanceSupport.json(String(last))
        guard result["status"] as? String == "verified", result["action"] as? String == "backup" else { throw MaintenanceError("Machine backup not verified.") }
        return try await receiver.verified(out)
    }
}
