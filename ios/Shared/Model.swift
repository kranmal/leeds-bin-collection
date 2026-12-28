import Foundation

enum Bin: String, CaseIterable, Comparable {
    case black, green, brown

    var title: String { rawValue.capitalisedFirst + " bin" }
    private var order: Int { Bin.allCases.firstIndex(of: self)! }
    static func < (a: Bin, b: Bin) -> Bool { a.order < b.order }
}

struct Address: Hashable, Identifiable {
    let id: String
    let label: String
}

struct Collection: Hashable, Identifiable {
    let bin: Bin
    let date: Day
    var id: String { "\(bin.rawValue)|\(date.iso)" }
}

/// A notification to book: one time, and every bin that goes out for that collection.
struct Reminder: Equatable {
    let at: Moment
    let key: String
    let bins: [Collection]
}

/// Everything the app remembers. Saved as key=value lines.
struct BinData: Equatable {
    static let deadline = 6 * 60 + 30
    static let morningTime = 6 * 60
    static let reportFrom = 17 * 60

    var home: Address?
    var dates: [Bin: [Day]] = [:]
    var fetched: Day?
    var out: Set<String> = []
    var done: Set<String> = []
    var reported: Set<String> = []
    var evening = true
    var eveningTime = 19 * 60
    var morning = false

    var all: [Collection] {
        dates.flatMap { bin, days in days.map { Collection(bin: bin, date: $0) } }
            .sorted { ($0.date, $0.bin) < ($1.date, $1.bin) }
    }
    var lastDate: Day? { dates.values.joined().max() }

    func upcoming(_ today: Day) -> [Collection] { all.filter { $0.date >= today && !done.contains($0.id) } }

    /// The next collection day: usually one bin, sometimes two.
    func nextDay(_ today: Day) -> [Collection] {
        let u = upcoming(today)
        return u.filter { $0.date == u[0].date }
    }

    /// The latest collection that could have been missed: today after 5pm, or in the last six days.
    func missable(_ now: Moment) -> [Collection] {
        let past = all.filter {
            !done.contains($0.id) && $0.date > now.day - 6 &&
                ($0.date < now.day || $0.date == now.day && now.minute >= BinData.reportFrom)
        }
        return past.filter { $0.date == past.last!.date }
    }

    func isOut(_ day: [Collection]) -> Bool { !day.isEmpty && day.allSatisfy { out.contains($0.id) } }
    func isReported(_ day: [Collection]) -> Bool { !day.isEmpty && day.allSatisfy { reported.contains($0.id) } }

    /// Reminders still to come, soonest first. Bins already out are left out of them.
    func reminders(after now: Moment) -> [Reminder] {
        let days = Dictionary(grouping: upcoming(now.day).filter { !out.contains($0.id) }, by: \.date)
        return days.flatMap { date, bins -> [Reminder] in
            var r: [Reminder] = []
            if evening { r.append(Reminder(at: (date - 1).at(eveningTime), key: date.iso + "|e", bins: bins)) }
            if morning { r.append(Reminder(at: date.at(BinData.morningTime), key: date.iso + "|m", bins: bins)) }
            return r
        }
        .filter { $0.at > now }
        .sorted { $0.at < $1.at }
    }

    /// Nothing ahead means the council's data has a gap: better to keep old dates than lose them.
    static func hasComing(_ fresh: [Bin: [Day]], _ today: Day) -> Bool { fresh.values.joined().contains { $0 >= today } }

    func with(home a: Address, dates fresh: [Bin: [Day]], today: Day) -> BinData {
        let same = home?.id == a.id
        var next = self
        next.home = a
        next.fetched = today
        for b in Bin.allCases {
            // Keep days already gone for the calendar; take everything else fresh.
            let old = same ? (dates[b] ?? []).filter { $0 < today && $0 > today - 60 } : []
            next.dates[b] = Set(old + (fresh[b] ?? [])).sorted()
        }
        if !same { next.out = []; next.done = []; next.reported = [] }
        return next
    }

    func write(_ today: Day) -> String {
        func recent(_ s: Set<String>) -> [String] {
            s.filter { x in x.split(separator: "|").last.flatMap { Day(iso: $0) }.map { $0 > today - 60 } ?? false }.sorted()
        }
        var l: [String] = []
        if let home { l.append("home=\(home.id)|\(home.label)") }
        if let fetched { l.append("fetched=\(fetched.iso)") }
        for b in Bin.allCases { l.append("dates.\(b.rawValue)=" + (dates[b] ?? []).map(\.iso).joined(separator: ",")) }
        l += recent(out).map { "out=" + $0 } + recent(done).map { "done=" + $0 } + recent(reported).map { "reported=" + $0 }
        l += ["evening=\(evening)", "eveningTime=\(eveningTime)", "morning=\(morning)"]
        return l.joined(separator: "\n") + "\n"
    }

    static func read(_ text: String) -> BinData {
        var m: [String: [String]] = [:]
        for line in text.split(whereSeparator: \.isNewline) {
            guard let i = line.firstIndex(of: "=") else { continue }
            m[String(line[..<i]), default: []].append(line[line.index(after: i)...].trimmingCharacters(in: .whitespaces))
        }
        func one(_ k: String) -> String? { m[k]?.first }
        var d = BinData()
        if let h = one("home"), let i = h.firstIndex(of: "|") { d.home = Address(id: String(h[..<i]), label: String(h[h.index(after: i)...])) }
        for b in Bin.allCases { d.dates[b] = (one("dates." + b.rawValue) ?? "").split(separator: ",").compactMap { Day(iso: $0) } }
        d.fetched = one("fetched").flatMap { Day(iso: $0) }
        d.out = Set(m["out"] ?? []); d.done = Set(m["done"] ?? []); d.reported = Set(m["reported"] ?? [])
        d.evening = one("evening") != "false"
        d.eveningTime = one("eveningTime").flatMap { Int($0) }.flatMap { (0..<1440).contains($0) ? $0 : nil } ?? 19 * 60
        d.morning = one("morning") == "true"
        return d
    }
}

/// Widgets change at 5pm, when the question becomes "Emptied yet?", and at midnight.
func nextChange(_ now: Moment) -> Moment {
    now.minute < BinData.reportFrom ? now.day.at(BinData.reportFrom) : (now.day + 1).at(0)
}
