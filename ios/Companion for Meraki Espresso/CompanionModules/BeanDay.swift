import Foundation

struct BeanDay: Codable, Equatable, Comparable {
    let year: Int
    let month: Int
    let day: Int

    static var localCalendar: Calendar { Calendar(identifier: .gregorian) }
    private static var utcCalendar: Calendar {
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = TimeZone(secondsFromGMT: 0)!
        return calendar
    }

    var isValid: Bool { date(in: Self.utcCalendar) != nil }

    init(_ date: Date, calendar: Calendar = Self.localCalendar) {
        let parts = calendar.dateComponents([.year, .month, .day], from: date)
        year = parts.year ?? 0
        month = parts.month ?? 0
        day = parts.day ?? 0
    }

    func date(in calendar: Calendar = Self.localCalendar) -> Date? {
        guard (1...9999).contains(year), let date = calendar.date(from: DateComponents(year: year, month: month, day: day)),
              Self(date, calendar: calendar) == self else { return nil }
        return date
    }

    func daysSince(on today: Date, calendar: Calendar = Self.localCalendar) -> Int? {
        let utc = Self.utcCalendar
        guard let start = date(in: utc), let end = Self(today, calendar: calendar).date(in: utc) else { return nil }
        let days = utc.dateComponents([.day], from: start, to: end).day
        return days.flatMap { $0 >= 0 ? $0 : nil }
    }

    func roastAgeText(on today: Date) -> String? {
        guard let days = daysSince(on: today) else { return nil }
        switch days {
        case 0: return "Roasted today"
        case 1: return "1 day since roast"
        default: return "\(days) days since roast"
        }
    }

    static func < (lhs: Self, rhs: Self) -> Bool {
        (lhs.year, lhs.month, lhs.day) < (rhs.year, rhs.month, rhs.day)
    }
}

struct BagDates: Codable, Equatable {
    var roastedOn: BeanDay?
    var openedOn: BeanDay?

    var isEmpty: Bool { roastedOn == nil && openedOn == nil }

    var valid: Bool {
        if roastedOn?.isValid == false || openedOn?.isValid == false { return false }
        if let roastedOn, let openedOn { return roastedOn <= openedOn }
        return true
    }
}
