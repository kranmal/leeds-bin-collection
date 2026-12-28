import Foundation

enum DateStyle: String {
    case long = "EEEE d MMMM"
    case short = "EEE d MMM"
    case month = "MMMM yyyy"
    case date = "d MMM"
    case weekday = "EEEE"
}

extension Day {
    private static let formats: [DateStyle: DateFormatter] = {
        var all: [DateStyle: DateFormatter] = [:]
        for s in [DateStyle.long, .short, .month, .date, .weekday] {
            let f = DateFormatter()
            f.locale = Locale(identifier: "en_GB")
            f.calendar = Calendar(identifier: .gregorian)
            f.timeZone = TimeZone(identifier: "UTC")
            f.dateFormat = s.rawValue
            all[s] = f
        }
        return all
    }()

    func text(_ style: DateStyle) -> String { Day.formats[style]!.string(from: utcDate) }
}

extension String {
    var capitalisedFirst: String { prefix(1).uppercased() + dropFirst() }
    /// The first line of an address: everything before the first comma.
    var firstLine: String { String(prefix { $0 != "," }) }
}

func names(_ day: [Collection]) -> String {
    guard day.count > 1 else { return day.first?.bin.title ?? "" }
    return (day.dropLast().map(\.bin.rawValue).joined(separator: ", ") + " and " + day.last!.bin.rawValue + " bins").capitalisedFirst
}

/// "it" for one bin, "them" for more.
func them(_ day: [Collection]) -> String { day.count > 1 ? "them" : "it" }

func whenText(_ d: Day, _ today: Day) -> String {
    switch d.number - today.number {
    case 0: "today"
    case 1: "tomorrow"
    case 2...6: d.text(.weekday)
    default: d.text(.short)
    }
}

/// The day and its date, such as "Tomorrow, Mon 28 Dec" or "Monday, 4 Jan".
func dayText(_ d: Day, _ today: Day) -> String {
    switch d.number - today.number {
    case 0...1: whenText(d, today).capitalisedFirst + ", " + d.text(.short)
    case 2...6: d.text(.weekday) + ", " + d.text(.date)
    default: d.text(.short)
    }
}
