import Foundation

@MainActor enum MaintenanceInstaller {
    private static var marker: URL { get throws { try MaintenanceSupport.privateFolder().appendingPathComponent("install.pending") } }
    static func pending() throws -> Bool { try FileManager.default.fileExists(atPath: marker.path) }

    private static func verifiedPending(host: String, hardware: String) throws -> Data? {
        guard try pending() else { return nil }
        let data = try Data(contentsOf: marker)
        guard let record = try JSONSerialization.jsonObject(with: data) as? [String: String],
              record["host"] == host, record["hardware"] == hardware,
              let backup = record["backup"],
              MaintenanceSupport.match(backup, "[0-9a-fA-F-]{36}-[0-9a-f]{64}[.]startup") else {
            throw MaintenanceError("The pending install could not be matched to this machine and its backup.")
        }
        let vault = try RecoveryVault.local()
        let copy = RecoveryVault.Copy(url:vault.folder.appendingPathComponent(backup),kind:.startup,date:.distantPast)
        _ = try vault.read(copy)
        return data
    }

    static func check(host: String) async throws -> MaintenancePreflight {
        guard try RemovalState.load() == nil else { throw MaintenanceError("Removal is pending. Resume removal first.") }
        let local = try MaintenanceSupport.localAddress(for: host)
        let files = try MaintenanceSupport.installResources()
        let server = try MaintenanceListener.assetServer(local: local, peer: host, files: files, resumable: true)
        defer { server.close() }
        let base = try await server.start(local: local)
        let shell = try await MaintenanceShell.open(host)
        defer { shell.close() }
        let id = try await MaintenanceIdentity.read(shell)
        let (display, startup, pid) = try await MaintenanceChecks.stock(shell)
        _ = try verifiedPending(host:host,hardware:id.hardware)
        let dir = "/tmp/rp-phone-" + MaintenanceSupport.nonce()
        guard try await shell.command("mkdir -m 700 " + dir + " && echo OK") == "OK" else { throw MaintenanceError("Temporary staging unavailable.") }
        do {
            let electrical = try await MaintenanceChecks.verifyIdle(shell, capture: dir + "/idle", base: base, pid: pid)
            _ = try await shell.command("rm -f " + dir + "/idle; rmdir " + dir)
            return MaintenancePreflight(identity: id, display: display, startup: startup, pid: pid, electrical: electrical)
        } catch {
            _ = try? await shell.command("rm -f " + dir + "/idle; rmdir " + dir)
            throw error
        }
    }
    static func install(host: String, prior: MaintenancePreflight, progress: (String) -> Void) async throws -> SavedPairing {
        guard try RemovalState.load() == nil else { throw MaintenanceError("Removal is pending. Resume removal first.") }
        let local = try MaintenanceSupport.localAddress(for: host)
        let server = try MaintenanceListener.assetServer(local: local, peer: host, files: MaintenanceSupport.installResources(), resumable:true)
        defer { server.close() }
        let base = try await server.start(local: local)
        let shell = try await MaintenanceShell.open(host)
        defer { shell.close() }
        progress("Rechecking machine identity")
        let identity = try await MaintenanceIdentity.read(shell)
        let (display, startup, pid) = try await MaintenanceChecks.stock(shell)
        guard identity == prior.identity, display == prior.display, startup == prior.startup,
              try await shell.command("pidof rp-settings-service-059-armv7 rp-secure-link-armv7 || true").isEmpty
        else { throw MaintenanceError("Machine changed or Companion is already running. Recheck compatibility.") }
        let previousAttempt = try verifiedPending(host:host,hardware:identity.hardware)
        let detach = try await shell.command("if command -v setsid >/dev/null 2>&1; then echo setsid; elif command -v nohup >/dev/null 2>&1; then echo nohup; else echo unavailable; fi")
        guard ["setsid", "nohup"].contains(detach) else { throw MaintenanceError("Cannot safely launch machine service.") }
        progress("Verifying original startup backup")
        let original = try await shell.command("base64 /customer/demo.sh").filter { !$0.isWhitespace }
        let copy = StartupCopy(schema: 1, display: display, startup_sha256: startup, startup_base64: original,
                               saved_at: Int64(Date().timeIntervalSince1970 * 1000))
        let backup = try RecoveryVault.local().save(JSONEncoder().encode(copy), kind: .startup)
        let nonce = MaintenanceSupport.nonce()
        let tool = "/tmp/rp-phone-" + nonce, capture = tool + "-idle"
        let dir = "/tmp/rp-phone-log-" + nonce
        guard try await shell.command("mkdir -m 700 " + dir + " && echo OK") == "OK" else { throw MaintenanceError("Temporary staging unavailable.") }
        guard try await shell.command("(umask 077; set -C; : > " + tool + " && : > " + capture + ") && echo OK") == "OK" else {
            throw MaintenanceError("Could not reserve private installer and idle recorder files.")
        }
        let transcript = try InstallTranscript(directory: dir)
        func action(_ step: String, extra: String = "") async throws {
            let output = try await transcript.run(step, command: tool + " --" + step + extra, shell: shell)
            do { try MaintenanceChecks.requireAction(output, action: step) }
            catch { throw MaintenanceError("Installer \(step) result was not verified. See the saved installer transcript.") }
        }
        func recoverTranscript() async {
            do { try await transcript.capture(shell); return } catch {}
            guard !Task.isCancelled, let connection = try? await MaintenanceShell.open(host) else { return }
            defer { connection.close() }
            guard let current = try? await MaintenanceIdentity.read(connection), current.hardware == identity.hardware else { return }
            try? await transcript.capture(connection)
        }
        var staged = false, activated = false, starting = false
        do {
            progress("Checking idle state and electrical compatibility")
            let current = try await MaintenanceChecks.verifyIdle(shell, capture: capture, base: base, pid: pid)
            guard current.controller == prior.electrical.controller, current.factory == prior.electrical.factory,
                  current.frequency == prior.electrical.frequency else { throw MaintenanceError("Electrical profile changed; recheck.") }
            progress("Transferring and verifying signed installer")
            try await MaintenanceChecks.fetch(shell, path:tool, url:base + "/installer", size:7602336,
                                              sha:MaintenanceSupport.installerSHA)
            guard try await shell.command("chmod 700 " + tool + " && echo OK") == "OK",
                  try await transcript.run("self-test", command: tool + " --self-test", shell: shell) ==
                "RP_BETA_INSTALL_SELF_TEST_OK version=0.2.4 device_access=no cold_switch=yes" else { throw MaintenanceError("Installer self-test failed.") }
            try MaintenanceChecks.requirePlan(MaintenanceSupport.json(await transcript.run("plan", command:tool + " --plan",shell:shell)))
            guard try verifiedPending(host:host,hardware:identity.hardware) == previousAttempt else {
                throw MaintenanceError("The pending installation changed. Recheck compatibility.")
            }
            if let previousAttempt {
                let saved = try MaintenanceSupport.privateFolder().appendingPathComponent("install-" + MaintenanceSupport.nonce() + ".previous")
                try MaintenanceSupport.privateWrite(previousAttempt,to:saved)
            }
            let record = try JSONSerialization.data(withJSONObject: ["host":host,"hardware":identity.hardware,
                "backup":backup.url.lastPathComponent,"transcript":transcript.phoneURL.lastPathComponent,
                "machineTranscript":transcript.machinePath])
            try MaintenanceSupport.privateWrite(record, to: marker)
            staged = true
            progress("Staging machine software")
            try await action("stage", extra: " --source " + base + "/payload --machine-profile 120-or-220 --mcu-version 5.1.4 --electrical-capture " + capture)
            let pair = try await MaintenancePairing.read(shell, host: host)
            progress("Selecting and starting Secure Link")
            try await action("activate")
            activated = true
            starting = true
            _ = try await shell.command(detach + " /bin/sh /customer/rotarypumpers-beta/current/service.sh </dev/null >/dev/null 2>&1 &")
            progress("Verifying and saving phone pairing")
            try await MaintenancePairing.verify(pair, attempts: 15)
            try MaintenancePairing.save(pair)
            progress("Confirming startup")
            do { try await action("confirm-live") }
            catch {
                let status = try MaintenanceSupport.json(await transcript.run("status", command:tool + " --status",shell:shell))
                guard status["state"] as? String == "installed", status["selected_release"] as? String == "beta-0.3.0",
                      status["startup_selected"] as? String == "companion", status["startup_confirmed"] as? Bool == true,
                      status["payload_verified"] as? Bool == true, status["pairing_verified"] as? Bool == true,
                      status["transaction_pending"] as? Bool == false, status["staging_pending"] as? Bool == false
                else { throw MaintenanceError("Startup confirmation unavailable. Do not reinstall.") }
                try await MaintenancePairing.probe(pair)
            }
            try FileManager.default.removeItem(at: marker)
            _ = try? await shell.command("rm -f " + tool + " " + capture)
            return pair
        } catch {
            let detail = (error as? MaintenanceError)?.message ?? "Installer operation could not be confirmed."
            await recoverTranscript()
            if staged && !starting && !Task.isCancelled {
                do {
                    try await action(activated ? "abort-first-install" : "abort-prepared")
                    try FileManager.default.removeItem(at: marker)
                } catch {
                    await recoverTranscript()
                    throw MaintenanceError("\(detail) Recovery unconfirmed. Keep the backup and installer transcript.")
                }
                _ = try? await shell.command("rm -f " + tool + " " + capture)
                throw MaintenanceError("\(detail) Stock startup restored. Installer transcript retained.")
            }
            if staged { throw MaintenanceError("\(detail) Installation confirmation incomplete. Keep the backup and installer transcript.") }
            _ = try? await shell.command("rm -f " + tool + " " + capture)
            throw error
        }
    }
    static func pair(host: String) async throws -> SavedPairing {
        guard try RemovalState.load() == nil else { throw MaintenanceError("Removal is pending.") }
        let shell = try await MaintenanceShell.open(host)
        defer { shell.close() }
        guard try await shell.command("id -u") == "0" else { throw MaintenanceError("Machine shell not available.") }
        let pair = try await MaintenancePairing.read(shell, host: host)
        try await MaintenancePairing.verify(pair, attempts: 5)
        try MaintenancePairing.save(pair)
        return pair
    }
    static func clearAfterRemoval(host: String, hardware: String) throws {
        guard try pending() else { return }
        let data = try Data(contentsOf: marker)
        guard let obj = try JSONSerialization.jsonObject(with: data) as? [String: String],
              obj["host"] == host, obj["hardware"] == hardware else { return }
        try FileManager.default.removeItem(at: marker)
    }
}
