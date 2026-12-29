import Foundation
import XCTest
@testable import Companion_for_Meraki_Espresso

final class BeanDateTests: XCTestCase {
    @MainActor func testRoastAgeUsesCalendarDaysAcrossDaylightSaving() throws {
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = try XCTUnwrap(TimeZone(identifier: "America/Los_Angeles"))
        let roast = try XCTUnwrap(calendar.date(from: DateComponents(year: 2026, month: 3, day: 7, hour: 19)))
        let next = try XCTUnwrap(calendar.date(from: DateComponents(year: 2026, month: 3, day: 8, hour: 1)))
        let later = try XCTUnwrap(calendar.date(from: DateComponents(year: 2026, month: 3, day: 24, hour: 0)))
        let recorded = BeanDay(roast, calendar: calendar)

        XCTAssertEqual(recorded.daysSince(on: roast, calendar: calendar), 0)
        XCTAssertEqual(recorded.daysSince(on: next, calendar: calendar), 1)
        XCTAssertEqual(recorded.daysSince(on: later, calendar: calendar), 17)
        let moved = try JSONDecoder().decode(BeanDay.self, from: JSONEncoder().encode(recorded))
        XCTAssertEqual(moved, recorded)
    }

    @MainActor func testOlderBeanDecodesAndImportFillsDatesWithoutReplacingLocalOnes() throws {
        var bean = Bean(name: "House")
        let before = try JSONEncoder().encode(bean)
        let decoded = try JSONDecoder().decode(Bean.self, from: before)
        XCTAssertNil(decoded.roastedOn)
        XCTAssertNil(decoded.openedOn)
        let date = Date(timeIntervalSince1970: 1_700_000_000)
        bean.roastedOn = BeanDay(date)
        let local = try RecipeLibrary().applying(.saveBean(bean))

        var incoming = bean
        incoming.roastedOn = BeanDay(date.addingTimeInterval(-86_400))
        incoming.openedOn = BeanDay(date.addingTimeInterval(86_400))
        var incomingLibrary = try RecipeLibrary().applying(.saveBean(incoming))
        let recipe = Recipe(id: incomingLibrary.nextID, name: "Imported espresso", dose: 18, yield: 36,
                            temperature: 93, duration: 30)
        incomingLibrary = try incomingLibrary.applying(.edit(recipe, RecipeDetails(beanID: bean.id)))

        let archive = HouseholdArchive(library: incomingLibrary, shots: [])
        let plan = try ImportPlan(HouseholdArchive.read(archive.data()), local: local, current: [], fresh: false)
        let restored = try XCTUnwrap(plan.proposed.bean(bean.id))
        XCTAssertEqual(restored.roastedOn, bean.roastedOn)
        XCTAssertEqual(restored.openedOn, incoming.openedOn)
        let added = try XCTUnwrap(plan.proposed.custom.first)
        XCTAssertEqual(plan.proposed.details(added.id).beanID, bean.id)
        incoming.openedOn = BeanDay(date.addingTimeInterval(-3 * 86_400))
        XCTAssertFalse(incoming.valid)
    }

    @MainActor func testRecipeOnlyBagDatesSurviveBackupAndCanBeEditedAndCleared() throws {
        let library = RecipeLibrary()
        let recipe = Recipe.examples[0]
        let roast = Date(timeIntervalSince1970: 1_700_000_000)
        let dates = BagDates(roastedOn: BeanDay(roast), openedOn: BeanDay(roast.addingTimeInterval(86_400)))
        let updated = try library.applying(.edit(recipe, RecipeDetails(bagDates: dates)))
        let archive = try HouseholdArchive.read(HouseholdArchive(library: updated, shots: []).data())
        let restored = try XCTUnwrap(archive.library)
        XCTAssertNil(restored.details(recipe.id).beanID)
        XCTAssertEqual(restored.bagDates(for: restored.details(recipe.id)), dates)

        let edit = BagDates(roastedOn: dates.roastedOn, openedOn: BeanDay(roast.addingTimeInterval(2 * 86_400)))
        let revised = try restored.applying(.edit(recipe, RecipeDetails(bagDates: edit)))
        let kept = try ImportPlan(archive, local: revised, current: [], fresh: false).proposed
        XCTAssertEqual(kept.details(recipe.id).bagDates, edit)
        let filled = try ImportPlan(archive, local: library, current: [], fresh: false).proposed
        XCTAssertEqual(filled.details(recipe.id).bagDates, dates)
        let cleared = try revised.applying(.edit(recipe, RecipeDetails()))
        XCTAssertEqual(cleared.bagDates(for: cleared.details(recipe.id)), BagDates())
    }

    @MainActor func testRecipeCanInheritBeanDatesOrUseItsOwn() throws {
        var bean = Bean(name: "Shared bag")
        bean.roastedOn = BeanDay(Date(timeIntervalSince1970: 1_700_000_000))
        let library = try RecipeLibrary().applying(.saveBean(bean))
        var details = RecipeDetails(beanID: bean.id)
        XCTAssertEqual(library.bagDates(for: details), bean.bagDates)
        details.bagDates = BagDates(openedOn: BeanDay(Date(timeIntervalSince1970: 1_701_000_000)))
        XCTAssertEqual(library.bagDates(for: details), details.bagDates)
        XCTAssertNil(library.bagDates(for: details).roastedOn)
    }
}
