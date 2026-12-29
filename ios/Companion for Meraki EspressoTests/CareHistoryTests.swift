import Foundation
import XCTest
@testable import Companion_for_Meraki_Espresso

final class CareHistoryTests: XCTestCase {
    @MainActor func testCareUsesDatesAndBackflushShotCount() {
        let now = Date(timeIntervalSince1970: 1_800_000_000)
        let last = now.addingTimeInterval(-86_400)
        let shotDates = (1...60).map { now.addingTimeInterval(-Double($0)) }
        var history = CareHistory(entries: [
            CareLog(job: .backflush, date: last),
            CareLog(job: .water, date: now.addingTimeInterval(-30 * 86_400)),
            CareLog(job: .steamWand, date: now.addingTimeInterval(-7 * 86_400)),
            CareLog(job: .grinder, date: now.addingTimeInterval(-13 * 86_400)),
            CareLog(job: .descale, date: now.addingTimeInterval(-365 * 86_400)),
        ])
        XCTAssertFalse(history.reminder(for: .backflush, shotDates: Array(shotDates.dropFirst()), now: now).isDue)
        XCTAssertTrue(history.reminder(for: .backflush, shotDates: shotDates, now: now).isDue)
        XCTAssertTrue(history.reminder(for: .water, shotDates: [], now: now).isDue)
        XCTAssertTrue(history.reminder(for: .steamWand, shotDates: [], now: now).isDue)
        XCTAssertFalse(history.reminder(for: .grinder, shotDates: [], now: now).isDue)
        XCTAssertFalse(history.reminder(for: .descale, shotDates: [], now: now).isDue)
        history.entries[0].date = now
        XCTAssertFalse(history.reminder(for: .backflush, shotDates: shotDates, now: now).isDue)
        history.entries[1].job = .descale
        XCTAssertEqual(history.reminder(for: .water, shotDates: [], now: now).text, "Not logged yet")
    }

    @MainActor func testHouseholdBackupRestoresCareAndKeepsLocalCorrections() throws {
        let root = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString, isDirectory: true)
        try FileManager.default.createDirectory(at: root, withIntermediateDirectories: false)
        defer { try? FileManager.default.removeItem(at: root) }
        let file = root.appendingPathComponent(CareHistory.filename)
        XCTAssertEqual(try CareHistory.load(from: file), CareHistory())
        let localEntry = CareLog(job: .water, date: Date(timeIntervalSince1970: 1_700_000_000), note: "Local correction")
        var outdated = localEntry
        outdated.note = "From backup"
        let new = CareLog(job: .grinder, date: localEntry.date, note: "Brush")
        let localCare = CareHistory(entries: [localEntry])
        try localCare.save(to: file)
        let archive = HouseholdArchive(library: nil, shots: [], care: CareHistory(entries: [outdated, new]))
        let decoded = try HouseholdArchive.read(archive.data())
        let plan = try ImportPlan(decoded, local: RecipeLibrary(), current: [], fresh: true, localCare: localCare)
        try plan.commit(root: root, current: [])
        XCTAssertEqual(try CareHistory.load(from: file).entries, [localEntry, new])
        XCTAssertThrowsError(try plan.commit(root: root, current: []))
    }

    @MainActor func testPreviousHouseholdBackupsStillDecode() throws {
        let legacy = HouseholdArchive(library: RecipeLibrary(), shots: [])
        let data = try legacy.data()
        let object = try XCTUnwrap(JSONSerialization.jsonObject(with: data) as? [String: Any])
        XCTAssertNil(object["care"])
        XCTAssertNil(try HouseholdArchive.read(data).care)
    }
}
