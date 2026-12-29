import Foundation
import OSLog

struct MaintenanceElectrical: Equatable {
    let controller: String
    let factory, frequency, minimum, maximum: Int
    var supported: Bool {
        controller == "V5.1.4" && [50, 60].contains(frequency) && minimum <= maximum &&
        ((factory == 120 && minimum >= 85 && maximum <= 135) || (factory == 220 && minimum >= 198 && maximum <= 254))
    }
    var summary: String { "Controller \(controller) · \(factory) V · \(minimum)–\(maximum) V / \(frequency) Hz" }
}

struct MaintenanceIdentity: Equatable {
    let hardware: String
    let boot: String
    static func parse(_ text: String) throws -> Self {
        let fields = text.split(whereSeparator: { $0.isWhitespace }).map(String.init)
        guard fields.count == 2, MaintenanceSupport.match(fields[0], "[0-9a-f]{2}(?::[0-9a-f]{2}){5}"),
              MaintenanceSupport.match(fields[1], "[0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12}") else {
            throw MaintenanceError("Machine or boot identity unavailable.")
        }
        return Self(hardware: fields[0], boot: fields[1])
    }
    @MainActor static func read(_ shell: MaintenanceCommanding) async throws -> Self {
        try parse(await shell.command("cat /sys/class/net/wlan0/address\ncat /proc/sys/kernel/random/boot_id", seconds: 10))
    }
}

struct MaintenancePreflight: Equatable {
    let identity: MaintenanceIdentity
    let display, startup, pid: String
    let electrical: MaintenanceElectrical
}

@MainActor enum MaintenanceChecks {
    private static let transferLog = Logger(subsystem: "com.rotarypumpers.Companion", category: "MachineAssetTransfer")
    static func stock(_ shell: MaintenanceCommanding) async throws -> (String, String, String) {
        let discover = #"for attempt in 1 2 3 4; do roots=''; for d in /proc/[0-9]*; do p=${d##*/}; x=$(readlink "$d/exe" 2>/dev/null); case "$x" in /customer/demo_v9|/new_customer/demo_v9) ;; *) continue;; esac; t=$(awk '/^Tgid:/{print $2}' "$d/status" 2>/dev/null); q=$(awk '/^PPid:/{print $2}' "$d/status" 2>/dev/null); [ "$t" = "$p" ] && [ -n "$q" ] || continue; px=$(readlink /proc/$q/exe 2>/dev/null); case "$px" in /customer/demo_v9|/new_customer/demo_v9) continue;; esac; roots="$roots $p"; done; set -- $roots; if [ "$#" -eq 1 ]; then echo "$1"; break; fi; if [ "$attempt" -eq 4 ]; then echo none; else sleep 1; fi; done"#
        let raw = try await shell.command("id -u\nuname -m\n" + discover)
        let values = raw.split(whereSeparator: { $0.isWhitespace }).map(String.init)
        guard values.count == 3, values[0] == "0", values[1] == "armv7l",
              MaintenanceSupport.match(values[2], "[0-9]{1,8}") else {
            throw MaintenanceError("Expected the supported stock display and root shell. Nothing installed.")
        }
        let pid = values[2], path = "/proc/" + pid + "/exe"
        let display = try MaintenanceSupport.hashLine(await shell.command("sha256sum " + path), path: path)
        let startup = try MaintenanceSupport.hashLine(await shell.command("sha256sum /customer/demo.sh"), path: "/customer/demo.sh")
        guard display == PackageCheck.display, startup == PackageCheck.stock else {
            throw MaintenanceError("Unsupported display or modified startup. Use existing pairing or recovery instead.")
        }
        return (display, startup, pid)
    }

    static let downloadDeadline = 145

    // The file stays in the caller's private temporary location between attempts.
    // A 30-second watchdog bounds each wget even on BusyBox builds that only
    // apply -T to some stages of the request.
    static func downloadAttempts(path: String, url: String, size: Int, stderr: String) -> String {
        """
        n=0
        for attempt in 1 2 3 4; do
            resume=
            if [ "$n" -gt 0 ] && [ "$n" -lt \(size) ]; then resume=-c; fi
            wget $resume -T 25 -O \(path) \(url) 2>\(stderr) & p=$!
            (sleep 30 & delay=$!; trap 'kill "$delay" 2>/dev/null; exit 0' TERM; wait "$delay" && kill "$p") </dev/null >/dev/null 2>&1 & w=$!
            wait "$p"; rc=$?
            kill "$w" 2>/dev/null
            wait "$w" 2>/dev/null
            n=0; [ ! -f \(path) ] || n=$(wc -c < \(path))
            if [ "$rc" -eq 0 ] && [ "$n" -eq \(size) ]; then break; fi
            if [ "$attempt" -lt 4 ]; then sleep 1; fi
        done
        """
    }

    static func fetch(_ shell: MaintenanceCommanding, path: String, url: String, size: Int, sha: String) async throws {
        guard MaintenanceSupport.match(path, "/tmp/[A-Za-z0-9/-]+"), !path.contains(".."),
              MaintenanceSupport.match(url, "http://[0-9.]+:[0-9]+/[A-Za-z0-9./-]+"),
              !url.contains(".."), size > 0, validHex(sha) else { throw MaintenanceError("Invalid transfer endpoint.") }
        let asset = String(url.split(separator: "/").last ?? "package")
        let download = downloadAttempts(path: path, url: url, size: size, stderr: "/dev/null")
        let line = try await shell.command("""
        (
        \(download)
        printf 'RP_FETCH %s %s %s\\n' "$rc" "$n" "$attempt"
        ) 2>/dev/null
        """, seconds: downloadDeadline)
        let parts = line.split(whereSeparator: \.isWhitespace)
        guard parts.count == 4, parts[0] == "RP_FETCH", let rc = Int(parts[1]),
              let received = Int(parts[2]), let attempts = Int(parts[3]), (1...4).contains(attempts) else {
            throw MaintenanceError("Transfer size could not be verified.")
        }
        transferLog.notice("Download \(asset, privacy: .public): \(received) of \(size) bytes, exit \(rc), attempts \(attempts)")
        guard rc == 0, received == size else {
            throw MaintenanceError("Download of \(asset) failed after \(attempts) attempts (\(received) of \(size) bytes, exit \(rc)).")
        }
        guard try MaintenanceSupport.hashLine(await shell.command("sha256sum " + path), path: path) == sha else {
            throw MaintenanceError("The downloaded \(asset) checksum did not match.")
        }
    }

    static func verifyIdle(_ shell: MaintenanceCommanding, capture: String, base: String, pid: String) async throws -> MaintenanceElectrical {
        try await fetch(shell, path: capture, url: base + "/payload/rp-capture-armv7", size: 70532, sha: MaintenanceSupport.captureSHA)
        guard try await shell.command("chmod 700 " + capture + " && echo RP_CHMOD_OK") == "RP_CHMOD_OK" else {
            throw MaintenanceError("Temporary recorder could not be prepared.")
        }
        let command = "\(capture) \(pid) 500 10 2>&1 & p=$!; " +
            #"(sleep 25; kill "$p" 2>/dev/null) & w=$!; wait "$p"; rc=$?; kill "$w" 2>/dev/null; wait "$w" 2>/dev/null; printf '\nRP_IDLE_RC=%s\n' "$rc""#
        return try samples(await shell.command(command, seconds: 50), pid: pid)
    }

    static func samples(_ output: String, pid: String) throws -> MaintenanceElectrical {
        var metadata = false, done = false
        var values: [(String, Int, Int, Int)] = []
        for raw in output.split(separator: "\n") {
            let line = raw.trimmingCharacters(in: .whitespacesAndNewlines)
            if line == "RP_IDLE_RC=0" { done = true; continue }
            guard line.hasPrefix("{") else { continue }
            let row = try MaintenanceSupport.json(line)
            if row["type"] as? String == "metadata" {
                guard !metadata, values.isEmpty,
                      row["display_sha256"] as? String == PackageCheck.display,
                      String(describing: row["pid"] ?? "") == pid else { throw MaintenanceError("Recorder identity mismatch.") }
                metadata = true
            } else if row["type"] as? String == "sample" {
                guard metadata, let r = row["registers"] as? [Int], r.count == 112,
                      r.allSatisfy({ (0...65535).contains($0) }), row["seq"] as? Int == values.count,
                      let version = MachineCheck.controller(r), (1...300).contains(r[49]) else {
                    throw MaintenanceError("Invalid stock idle sample.")
                }
                guard [6, 16, 22, 24, 52].allSatisfy({ r[$0] == 0 }), r[33] & 0x5240 == 0 else {
                    throw MaintenanceError("Machine is active. Leave it idle.")
                }
                values.append((version, r[67], r[61], r[49]))
            }
        }
        guard metadata, done, values.count == 10, let first = values.first,
              values.allSatisfy({ $0.0 == first.0 && $0.1 == first.1 && $0.2 == first.2 }),
              let low = values.map({ $0.3 }).min(), let high = values.map({ $0.3 }).max()
        else { throw MaintenanceError("Ten consistent idle readings could not be verified.") }
        let result = MaintenanceElectrical(controller: first.0, factory: first.1, frequency: first.2, minimum: low, maximum: high)
        guard result.supported else { throw MaintenanceError("Unsupported controller or electrical readings. Nothing installed.") }
        return result
    }

    static func requirePlan(_ plan: [String: Any]) throws {
        guard plan["release"] as? String == "beta-0.3.0", plan["supported_profile"] as? String == "120-or-220",
              plan["operator_confirmed_mcu_required"] as? String == "5.1.4",
              plan["storage_headroom_ok"] as? Bool == true, plan["memory_headroom_ok"] as? Bool == true,
              (plan["preflight_error"] as? String ?? "") == "", (plan["startup_error"] as? String ?? "") == "",
              (plan["transaction_pending"] as? Bool ?? false) == false, (plan["staging_pending"] as? Bool ?? false) == false,
              let ready = plan["install_preflight"] as? [String: Any], ready["ready"] as? Bool == true else {
            throw MaintenanceError("Machine install plan did not confirm readiness, storage, memory and startup.")
        }
        let kind = ready["kind"] as? String, state = plan["state"] as? String
        let fresh = kind == "fresh" && state == "not installed or recovery unavailable" &&
            plan["detail"] as? String == "lstat /customer/rotarypumpers-beta-recovery: no such file or directory"
        let retained = kind == "retained" && (state == "installed" || state == "uninstalled")
        guard fresh || retained else { throw MaintenanceError("Unrecognized recovery state. Nothing installed.") }
    }

    static func requireAction(_ output: String, action: String) throws {
        let result = try MaintenanceSupport.json(output)
        guard result["action"] as? String == action, result["result"] as? String == "verified",
              result["machine_settings_modified"] as? Bool == false, result["running_services_changed"] as? Bool == false,
              result["reboot_performed"] as? Bool == false else { throw MaintenanceError("Installer step was not verified.") }
    }
}
