import Foundation

/// A calendar date with no time zone, such as 28 December 2026.
struct Day: Hashable, Comparable {
    let number: Int // days since 1 January 1970

    private static let utc: Calendar = {
        var c = Calendar(identifier: .gregorian)
        c.timeZone = TimeZone(identifier: "UTC")!
        return c
    }()

    init(number: Int) { self.number = number }

    /// Nil if there is no such date.
    init?(_ year: Int, _ month: Int, _ day: Int) {
        guard let d = Day.utc.date(from: DateComponents(year: year, month: month, day: day)) else { return nil }
        let back = Day.utc.dateComponents([.year, .month, .day], from: d)
        guard back.year == year, back.month == month, back.day == day else { return nil }
        number = Int((d.timeIntervalSince1970 / 86_400).rounded(.down))
    }

    /// Reads "2026-12-28".
    init?(iso: some StringProtocol) {
        let p = iso.split(separator: "-", omittingEmptySubsequences: false)
        guard p.count == 3, p[0].count == 4, let y = Int(p[0]), let m = Int(p[1]), let d = Int(p[2]) else { return nil }
        self.init(y, m, d)
    }

    var utcDate: Date { Date(timeIntervalSince1970: Double(number) * 86_400) }
    private var parts: DateComponents { Day.utc.dateComponents([.year, .month, .day], from: utcDate) }
    var year: Int { parts.year! }
    var month: Int { parts.month! }
    var dayOfMonth: Int { parts.day! }
    var iso: String { String(format: "%04d-%02d-%02d", year, month, dayOfMonth) }
    /// Monday is 0 and Sunday is 6. 1 January 1970 was a Thursday.
    var weekday: Int { ((number + 3) % 7 + 7) % 7 }

    static func < (a: Day, b: Day) -> Bool { a.number < b.number }
    static func + (d: Day, n: Int) -> Day { Day(number: d.number + n) }
    static func - (d: Day, n: Int) -> Day { Day(number: d.number - n) }

    func at(_ minute: Int) -> Moment { Moment(day: self, minute: minute) }
}

/// A date and a time on the clock, to the minute. Minutes are counted from midnight.
struct Moment: Hashable, Comparable {
    var day: Day
    var minute: Int

    static func < (a: Moment, b: Moment) -> Bool { (a.day.number, a.minute) < (b.day.number, b.minute) }

    private static var clock: Calendar {
        var c = Calendar(identifier: .gregorian)
        c.timeZone = .current
        return c
    }

    init(day: Day, minute: Int) { self.day = day; self.minute = minute }

    init(_ date: Date) {
        let c = Moment.clock.dateComponents([.year, .month, .day, .hour, .minute], from: date)
        day = Day(c.year!, c.month!, c.day!)!
        minute = c.hour! * 60 + c.minute!
    }

    static var now: Moment { Moment(Date()) }

    var components: DateComponents {
        DateComponents(year: day.year, month: day.month, day: day.dayOfMonth, hour: minute / 60, minute: minute % 60)
    }
    var date: Date { Moment.clock.date(from: components) ?? day.utcDate }
}

/// One month of the calendar.
struct Month: Equatable, Comparable {
    let index: Int // months since year 0

    init(_ d: Day) { index = d.year * 12 + d.month - 1 }
    private init(index: Int) { self.index = index }

    static func + (m: Month, n: Int) -> Month { Month(index: m.index + n) }
    static func < (a: Month, b: Month) -> Bool { a.index < b.index }

    var first: Day { Day(index / 12, index % 12 + 1, 1)! }
    var length: Int { (self + 1).first.number - first.number }
}
