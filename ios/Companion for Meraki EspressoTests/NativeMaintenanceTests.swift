import XCTest
import Foundation
@preconcurrency import Network
import zlib
@testable import Companion_for_Meraki_Espresso

final class NativeMaintenanceTests: XCTestCase {
    @MainActor func testRecipeApplyRequestsAndVerifiesAllThreeSettings() throws {
        let target = try RecipeMachineSettings(recipe: Recipe.examples[0])
        XCTAssertEqual(target.temperature, 93)
        XCTAssertEqual(target.doseRaw, 180)
        XCTAssertEqual(target.yieldRaw, 360)
        XCTAssertEqual(RecipeSetting.allCases, [.temperature, .yield, .dose])
        for field in RecipeSetting.allCases {
            let pending = PendingRecipeSetting(id: UUID().uuidString.lowercased(), epoch: String(repeating: "a", count: 32),
                                               fingerprint: String(repeating: "b", count: 64), field: field, expected: target)
            let request = pending.request()
            XCTAssertEqual(request["type"] as? String, "set_" + field.rawValue)
            let base = Set(["id", "epoch", "type"])
            let values: Set<String>
            switch field {
            case .temperature: values = ["celsius"]; XCTAssertEqual(request["celsius"] as? Int, 93)
            case .yield: values = ["grams"]; XCTAssertEqual(request["grams"] as? Int, 36)
            case .dose:
                values = ["dose_raw", "return_home"]
                XCTAssertEqual(request["dose_raw"] as? Int, 180)
                XCTAssertEqual(request["return_home"] as? Bool, true)
            }
            XCTAssertEqual(Set(request.keys), base.union(values))
            XCTAssertEqual(Set(pending.request(readOnly: true).keys), base)
            XCTAssertEqual(pending.request(readOnly: true)["type"] as? String, "get_result")
            func reply(status: String = "verified", id: String? = nil, dose: Int = 180, home: Bool = true) -> String {
                """
                {"type":"result","status":"\(status)","id":"\(id ?? pending.id)","celsius":93,"dose_raw":\(dose),"yield_raw":360,"home_verified":\(home)}
                """
            }
            XCTAssertNoThrow(try pending.verify(reply()))
            XCTAssertNoThrow(try pending.verify(reply(status: "unchanged")))
            XCTAssertThrowsError(try pending.verify(reply(status: "pending")))
            XCTAssertThrowsError(try pending.verify(reply(id: UUID().uuidString)))
            XCTAssertThrowsError(try pending.verify(reply(dose: 181)))
            if field == .dose { XCTAssertThrowsError(try pending.verify(reply(home: false))) }
        }
    }

    @MainActor func testRecipeApplyRejectsTargetsOutsideTheMachineContract() throws {
        var recipe = Recipe.examples[0]
        recipe.yield = 36.5
        XCTAssertThrowsError(try RecipeMachineSettings(recipe: recipe))
        recipe.yield = 36
        recipe.dose = 31
        XCTAssertThrowsError(try RecipeMachineSettings(recipe: recipe))
        recipe.dose = 18.25
        XCTAssertThrowsError(try RecipeMachineSettings(recipe: recipe))
        recipe.dose = 18.2
        recipe.temperature = 97
        XCTAssertThrowsError(try RecipeMachineSettings(recipe: recipe))
        recipe.temperature = 96
        XCTAssertEqual(try RecipeMachineSettings(recipe: recipe).doseRaw, 182)
    }

    @MainActor func testBundledResourcesMatchSignedManifest() throws {
        let files = try MaintenanceSupport.installResources()
        XCTAssertEqual(files.count, 11)
        XCTAssertEqual(files["/installer"]?.count, 7602336)
        XCTAssertEqual(PackageCheck.digest(try XCTUnwrap(files["/installer"])), MaintenanceSupport.installerSHA)
        XCTAssertEqual(try MaintenanceSupport.verifiedTool("service-return-armv7", size:7471264,sha:MaintenanceSupport.returnSHA).count,7471264)
    }

    @MainActor func testIdleAndElectricalGuard() throws {
        func trace(busy: Bool = false, voltage: Int = 120, count: Int = 10) throws -> String {
            var lines = [String]()
            func json(_ object: [String:Any]) throws -> String { String(decoding:try JSONSerialization.data(withJSONObject:object),as:UTF8.self) }
            lines.append(try json(["type":"metadata","display_sha256":PackageCheck.display,"pid":123]))
            for i in 0..<count {
                var registers = [Int](repeating:0,count:112)
                registers[80] = 0x3556; registers[81] = 0x312e; registers[82] = 0x342e
                registers[67] = 120; registers[49] = voltage; registers[61] = 60
                if busy && i == 4 { registers[52] = 1 }
                lines.append(try json(["type":"sample","seq":i,"registers":registers]))
            }
            lines.append("RP_IDLE_RC=0")
            return lines.joined(separator:"\n")
        }
        XCTAssertTrue(try MaintenanceChecks.samples(trace(),pid:"123").supported)
        XCTAssertThrowsError(try MaintenanceChecks.samples(trace(busy:true),pid:"123"))
        XCTAssertThrowsError(try MaintenanceChecks.samples(trace(voltage:220),pid:"123"))
        XCTAssertThrowsError(try MaintenanceChecks.samples(trace(count:9),pid:"123"))
        XCTAssertThrowsError(try MaintenanceChecks.samples(trace(),pid:"124"))
    }

    @MainActor func testInstallerPlanFailsClosed() throws {
        let good: [String:Any] = ["release":"beta-0.3.0","supported_profile":"120-or-220","operator_confirmed_mcu_required":"5.1.4",
            "storage_headroom_ok":true,"memory_headroom_ok":true,"install_preflight":["ready":true,"kind":"fresh"],
            "state":"not installed or recovery unavailable","detail":"lstat /customer/rotarypumpers-beta-recovery: no such file or directory"]
        XCTAssertNoThrow(try MaintenanceChecks.requirePlan(good))
        var bad = good; bad["transaction_pending"] = true
        XCTAssertThrowsError(try MaintenanceChecks.requirePlan(bad))
        bad = good; bad["memory_headroom_ok"] = false
        XCTAssertThrowsError(try MaintenanceChecks.requirePlan(bad))
        bad = good; bad["install_preflight"] = ["ready":true,"kind":"unknown"]
        XCTAssertThrowsError(try MaintenanceChecks.requirePlan(bad))
    }

    @MainActor func testRemovalReceiptAndResultGuards() throws {
        let good: [String:Any] = ["type":"service_return_result","version":MaintenanceSupport.returnVersion,
            "action":"prepare","status":"verified","factory_reset_performed":false,"restart_required":true]
        XCTAssertNoThrow(try MaintenanceRemoval.checked(good,"prepare"))
        var bad = good; bad["factory_reset_performed"] = true
        XCTAssertThrowsError(try MaintenanceRemoval.checked(bad,"prepare"))
        bad = good; bad["restart_required"] = false
        XCTAssertThrowsError(try MaintenanceRemoval.checked(bad,"prepare"))
        XCTAssertThrowsError(try MaintenanceRemoval.checked(good,"verify"))
        let identity = try MaintenanceIdentity.parse("00:00:5e:00:53:01 00000000-0000-4000-8000-000000000001")
        let state = RemovalState(host:"192.0.2.2",hardware:identity.hardware,boot:identity.boot,finishBoot:nil,phase:.restart1,
            backup:RemovalReceipt(filename:"invalid",sha:"invalid"),clean:false)
        XCTAssertNoThrow(try MaintenanceRemoval.same(state,identity))
        XCTAssertThrowsError(try MaintenanceRemoval.same(state,MaintenanceIdentity(hardware:"00:00:5e:00:53:02",boot:identity.boot)))
        XCTAssertThrowsError(try state.backup.verify())
    }

    @MainActor func testRemovalToolCompressionPreservesOriginalBinary() throws {
        let original = try MaintenanceSupport.verifiedTool("service-return-armv7", size: 7471264, sha: MaintenanceSupport.returnSHA)
        let compressed = try MaintenanceRemovalTool.compressedTool(original)
        XCTAssertLessThan(compressed.count, original.count / 2)
        let file = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString)
        defer { try? FileManager.default.removeItem(at: file) }
        try compressed.write(to: file)
        let gzip = try XCTUnwrap(gzopen(file.path, "rb"))
        defer { gzclose(gzip) }
        var bytes = [UInt8](repeating: 0, count: original.count + 1)
        let size = bytes.withUnsafeMutableBytes { gzread(gzip, $0.baseAddress, UInt32($0.count)) }
        XCTAssertEqual(Int(size), original.count)
        XCTAssertEqual(PackageCheck.digest(Data(bytes.prefix(original.count))), MaintenanceSupport.returnSHA)
        XCTAssertNotEqual(gzeof(gzip), 0)
    }

    @MainActor func testRemovalTransferResumesPartialDownloadAndChecksDigest() async throws {
        let path = "/tmp/removal/download"
        let url = "http://192.0.2.2:1234/return"
        let digest = String(repeating: "a", count: 64)
        let shell = TransferShell(["RP_FETCH 0 10 2", digest + "  " + path])
        try await MaintenanceChecks.fetch(shell, path: path, url: url, size: 10, sha: digest)
        XCTAssertEqual(shell.commands.count, 2)
        XCTAssertTrue(shell.commands[0].contains("for attempt in 1 2 3 4"))
        XCTAssertTrue(shell.commands[0].contains("resume=-c"))
        XCTAssertTrue(shell.commands[0].contains("sleep 1"))
        XCTAssertEqual(shell.commands.last, "sha256sum " + path)

        let stalled = TransferShell(["RP_FETCH 1 0 4"])
        do {
            try await MaintenanceChecks.fetch(stalled, path: path, url: url, size: 10, sha: digest)
            XCTFail("A stalled download should be refused.")
        } catch {
            XCTAssertEqual(stalled.commands.count, 1)
        }
        let corrupt = TransferShell(["RP_FETCH 0 10 1", String(repeating: "b", count: 64) + "  " + path])
        do {
            try await MaintenanceChecks.fetch(corrupt, path: path, url: url, size: 10, sha: digest)
            XCTFail("A changed download should be refused.")
        } catch {
            XCTAssertEqual(corrupt.commands.last, "sha256sum " + path)
        }
    }

    func testRemovalTransferOnlyAcceptsOpenEndedByteRanges() {
        XCTAssertEqual(MaintenanceListener.resumeOffset("bytes=4-", size: 10), 4)
        for range in ["bytes=10-", "bytes=-4", "bytes=1-4", "bytes=1-,4-", "bytes=-1-", "bytes=+1-"] {
            XCTAssertNil(MaintenanceListener.resumeOffset(range, size: 10))
        }
    }

    func testAssetListenerAcceptsOnlySelectedIPv4Peer() {
        let expected = "192.0.2.2"
        XCTAssertTrue(MaintenanceListener.isExpectedPeer(.ipv4(IPv4Address(expected)!), address: expected))
        XCTAssertTrue(MaintenanceListener.isExpectedPeer(.ipv6(IPv6Address("::ffff:192.0.2.2")!), address: expected))
        XCTAssertFalse(MaintenanceListener.isExpectedPeer(.ipv6(IPv6Address("::ffff:192.0.2.3")!), address: expected))
        XCTAssertFalse(MaintenanceListener.isExpectedPeer(.ipv6(IPv6Address("2001:db8::1")!), address: expected))
    }

    @MainActor func testTransferProbeRequiresVerifiedDeletion() async throws {
        let url = "http://192.0.2.2:1234/probe"
        let digest = MaintenanceSupport.returnSHA
        let shell = TransferShell(["RP_PROBE_OK 1"])
        try await MaintenanceRemovalTool.transferProbe(shell, url: url, size: 7471264, sha: digest)
        let command = try XCTUnwrap(shell.commands.first)
        XCTAssertTrue(command.contains("mkdir -m 700 /tmp/rp-transfer-probe-"))
        XCTAssertTrue(command.contains("sha256sum < /tmp/rp-transfer-probe-"))
        XCTAssertTrue(command.contains("rm -f /tmp/rp-transfer-probe-"))
        XCTAssertTrue(command.contains("[ ! -e /tmp/rp-transfer-probe-"))
        XCTAssertFalse(command.contains("chmod"))
        XCTAssertFalse(command.contains("/customer/"))
        for failure in ["RP_PROBE_SIZE_FAILED", "RP_PROBE_HASH_FAILED", "RP_PROBE_CLEANUP_FAILED"] {
            do {
                try await MaintenanceRemovalTool.transferProbe(TransferShell([failure]), url: url, size: 7471264, sha: digest)
                XCTFail("The transfer probe accepted \(failure).")
            } catch is MaintenanceError {}
        }
    }

    @MainActor func testInstallTransferProbeCoversExactSignedPackagePaths() async throws {
        let assets = try MaintenanceSupport.installResources()
        let paths = MaintenanceRemovalTool.transferProbePaths(assets)
        XCTAssertEqual(Array(paths.prefix(4)), ["/probe", "/installer", "/payload/release.json", "/payload/release.sig"])
        XCTAssertEqual(paths.count, 13)
        XCTAssertEqual(Set(paths.dropFirst()), Set(assets.keys))
        XCTAssertEqual(MaintenanceRemovalTool.transferProbePaths([:]), ["/probe"])
        for path in paths.dropFirst() {
            let file = try XCTUnwrap(assets[path])
            let digest = PackageCheck.digest(file)
            let shell = TransferShell(["RP_PROBE_OK 1"])
            try await MaintenanceRemovalTool.transferProbe(shell, url:"http://192.0.2.2:1234" + path, size:file.count, sha:digest)
            let command = try XCTUnwrap(shell.commands.first)
            XCTAssertTrue(command.contains(path))
            XCTAssertTrue(command.contains(digest))
            XCTAssertTrue(command.contains("-eq \(file.count)"))
            XCTAssertFalse(command.contains("/customer/"))
            XCTAssertFalse(command.contains("--stage"))
        }
    }

    @MainActor func testAssetSenderDeliversThreeFullPackages() async throws {
        let tool = try MaintenanceSupport.verifiedTool("service-return-armv7", size: 7471264, sha: MaintenanceSupport.returnSHA)
        var files = try MaintenanceSupport.installResources()
        let paths = MaintenanceRemovalTool.transferProbePaths(files)
        files["/probe"] = tool
        let local = "127.0.0.1"
        let parameters = NWParameters.tcp
        parameters.requiredInterfaceType = .loopback
        parameters.requiredLocalEndpoint = .hostPort(host: NWEndpoint.Host(local), port: .any)
        let listener = try MaintenanceListener.assetServer(local: local, peer: local, files: files, resumable: true, parameters: parameters)
        defer { listener.close() }
        let base = try await listener.start(local: local)
        let configuration = URLSessionConfiguration.ephemeral
        configuration.timeoutIntervalForRequest = 20
        let session = URLSession(configuration: configuration)
        defer { session.invalidateAndCancel() }
        for _ in 1...3 {
            for path in paths {
                let url = try XCTUnwrap(URL(string: base + path))
                let expected = try XCTUnwrap(files[path])
                let (received, response) = try await session.data(from: url)
                XCTAssertEqual((response as? HTTPURLResponse)?.statusCode, 200, path)
                XCTAssertEqual(received.count, expected.count, path)
                XCTAssertEqual(PackageCheck.digest(received), PackageCheck.digest(expected), path)
            }
        }
    }

    @MainActor func testAssetSenderFinishesAfterClientHalfClosesItsRequest() async throws {
        let tool = try MaintenanceSupport.verifiedTool("service-return-armv7", size:7471264, sha:MaintenanceSupport.returnSHA)
        let local = "127.0.0.1"
        let parameters = NWParameters.tcp
        parameters.requiredInterfaceType = .loopback
        parameters.requiredLocalEndpoint = .hostPort(host:NWEndpoint.Host(local), port:.any)
        let listener = try MaintenanceListener.assetServer(local:local, peer:local, files:["/probe":tool], parameters:parameters)
        defer { listener.close() }
        let base = try await listener.start(local:local)
        let port = try XCTUnwrap(URL(string:base)?.port.flatMap(UInt16.init(exactly:)))
        let client = try MaintenanceWire(host:local, port:port, parameters:.tcp)
        defer { client.close() }
        try await client.start()
        try await client.send(Data("GET /probe HTTP/1.0\r\nHost: 127.0.0.1\r\n\r\n".utf8), final:true)
        let deadline = MaintenanceWire.deadline(20)
        var response = Data()
        while true {
            let chunk = try await client.chunk(seconds:MaintenanceWire.remaining(deadline))
            if chunk.isEmpty { break }
            response.append(chunk)
            try await Task.sleep(nanoseconds:1_000_000)
        }
        let boundary = try XCTUnwrap(response.range(of:Data([13,10,13,10])))
        XCTAssertEqual(response.suffix(from:boundary.upperBound), tool)
    }
    @MainActor func testArchiveChecks() throws {
        let fixture = try XCTUnwrap(Data(base64Encoded: "H4sIAAAAAAACA+3Vz0vDMBQH8P4pJWed+dWk8+ZN8CJ4FA9JmtCMtYWkE3Xsfzcd4mEXL24gfj+X914SeJDwSPJuevXp/XowYww+z6tNnsbqV9FCSXmMxWmkXDTf+XGdcUF5VdPqAnZ5Nqm0r/6nPcmu94MhtzW7qkmIW59L/rwnj2buS0ZcuaFp8Omm88O0yj0pxx7i2C17y/GlfoofvtRcLfn93bJlleOaWeuCMKKRoZUqhNZor6x0upFtWHNutBI26JbSzongnGVU+3YtfcPI4eVQwbmdvu45evw0/1Twk/lnVDHM/yWE6OY4jWZbp6+foA7xbd4lj9kAAAAAAAAAAAAAAAAAAAAA+As+AcJp9EkAKAAA"))
        let url = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString)
        defer { try? FileManager.default.removeItem(at: url) }
        try fixture.write(to:url)
        XCTAssertNoThrow(try RemovalArchive.verify(url))
        try Data(fixture.dropLast(8)).write(to:url)
        XCTAssertThrowsError(try RemovalArchive.verify(url))
    }
}

@MainActor private final class TransferShell: MaintenanceCommanding {
    private var responses: [String]
    private(set) var commands: [String] = []

    init(_ responses: [String]) { self.responses = responses }

    func command(_ body: String, seconds: Int) async throws -> String {
        commands.append(body)
        return try XCTUnwrap(responses.isEmpty ? nil : responses.removeFirst())
    }
}
