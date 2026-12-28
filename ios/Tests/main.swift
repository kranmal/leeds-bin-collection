import Foundation

// Checks the app's logic on a Mac, without Xcode or a phone: see test.sh.

var failures = 0, checks = 0
func equal<T: Equatable>(_ a: T, _ b: T, line: Int = #line) {
    checks += 1
    if a != b { failures += 1; print("FAILED main.swift:\(line)\n  expected \(a)\n  got      \(b)") }
}
func d(_ s: String) -> Day { Day(iso: s)! }
func t(_ s: String) -> Moment { // "2026-12-27T19:00"
    let p = s.split(separator: "T"), c = p[1].split(separator: ":").map { Int($0)! }
    return d(String(p[0])).at(c[0] * 60 + c[1])
}

let home = Address(id: "1", label: "14 Sample Terrace, Leeds")
let data = BinData().with(home: home, dates: [.black: [d("2026-12-28"), d("2027-01-10")], .brown: [d("2026-12-28")], .green: [d("2027-01-04")]], today: d("2026-12-25"))
let both = data.nextDay(d("2026-12-27"))
let ids = Set(both.map(\.id))

// Dates
equal(0, Day(1970, 1, 1)!.number)
equal("2024-02-29", (d("2024-02-28") + 1).iso)
equal(nil, Day(2026, 2, 29)); equal(nil, Day(iso: "x")); equal(nil, Day(iso: "2026-13-01"))
equal([0, 6], [d("2026-12-28").weekday, d("2027-01-10").weekday])
equal([31, 28, 29], [Month(d("2026-12-28")).length, Month(d("2027-02-10")).length, Month(d("2028-02-10")).length])
equal("2027-01-01", (Month(d("2026-12-28")) + 1).first.iso)
equal(t("2026-07-05T09:41"), Moment(t("2026-07-05T09:41").date))

// Postcodes
equal("LS1 1UR", Lookup.postcode(" ls11ur"))
equal("LS1 1UR", Lookup.postcode("Ls1  1ur "))
equal("LS10 1AB", Lookup.postcode("ls101ab"))
equal(nil, Lookup.postcode("LS1")); equal(nil, Lookup.postcode(""))

// Words
let sun = d("2026-12-27")
equal([Bin.black, .brown], both.map(\.bin))
equal("Black and brown bins", names(both)); equal("Black bin", names([both[0]]))
equal([], BinData().nextDay(sun))
equal(["today", "tomorrow", "Saturday", "Sun 3 Jan"], [0, 1, 6, 7].map { whenText(sun + $0, sun) })
equal(["Tomorrow, Mon 28 Dec", "Friday, 1 Jan", "Sun 10 Jan"], ["2026-12-28", "2027-01-01", "2027-01-10"].map { dayText(d($0), sun) })

// Reminders
var r = data.reminders(after: t("2026-12-25T10:00"))
equal([t("2026-12-27T19:00"), t("2027-01-03T19:00"), t("2027-01-09T19:00")], r.map(\.at))
equal(both, r[0].bins)
equal(3, data.reminders(after: t("2026-12-27T18:59")).count)
equal(2, data.reminders(after: t("2026-12-27T19:00")).count)
var x = data; x.morning = true
equal(t("2026-12-28T06:00"), x.reminders(after: t("2026-12-27T19:00"))[0].at)
x = data; x.out = ids
equal(t("2027-01-03T19:00"), x.reminders(after: t("2026-12-27T18:00"))[0].at)
x = data; x.out = [both[0].id]
equal([both[1]], x.reminders(after: t("2026-12-27T18:00"))[0].bins)
x = data; x.evening = false
equal([], x.reminders(after: t("2026-12-25T10:00")))

// Missed only after five
equal(0, data.missable(t("2026-12-28T16:59")).count)
equal(2, data.missable(t("2026-12-28T17:00")).count)
equal(2, data.missable(t("2026-12-30T09:00")).count)
equal(0, data.missable(t("2027-01-03T09:00")).count)
x = data; x.done = ids
equal(0, x.missable(t("2026-12-28T18:00")).count)
equal(.green, x.nextDay(d("2026-12-28"))[0].bin)

// Saving keeps everything
x = data; x.out = [both[0].id]; x.done = [both[1].id]; x.reported = [both[0].id]; x.morning = true; x.evening = false; x.eveningTime = 20 * 60
equal(x, BinData.read(x.write(d("2026-12-25"))))
equal([], BinData.read(x.write(d("2027-06-01"))).out)
equal(nil, BinData.read("rubbish\nhome=\ndates.black=x\neveningTime=9999").home)
equal(19 * 60, BinData.read("eveningTime=9999").eveningTime)

// An update drops old future dates but keeps ticks
x = data; x.out = [both[0].id]
x = x.with(home: home, dates: [.black: [d("2027-01-11")]], today: d("2026-12-29"))
equal([d("2026-12-28"), d("2027-01-11")], x.dates[.black])
equal([both[0].id], x.out)
equal([], x.with(home: Address(id: "2", label: "x"), dates: [:], today: d("2026-12-29")).out)
equal(false, BinData.hasComing([.black: [d("2026-12-28")]], d("2026-12-29")))

// Widgets change at five and at midnight
equal(t("2026-12-28T00:00"), nextChange(t("2026-12-27T19:00")))
equal(t("2026-12-28T17:00"), nextChange(t("2026-12-28T00:00")))

// The council's files, made up here, cut into pieces of every size
let premises = "7,\0,10,SAMPLE STREET,\0,LEEDS,LS1 1UR\r\n8,\0,9A,SAMPLE STREET,\0,LEEDS,LS1 1UR\r\n9,FLAT 2,ST-JOHN'S HOUSE,X ROAD,OTLEY,LEEDS,LS1 1UR\r\n6,\0,1,OTHER ROAD,\0,LEEDS,LS1 1UQ"
let jobs = "7,BLACK,28/12/26\r\n77,GREEN,01/01/27\r\n7,GREEN,04/01/27\r\n7,GREEN,04/01/27\r\n7,PINK,05/01/27\r\n7,BROWN,31/02/27\r\n17,BLACK,02/01/27\r\n7,BLACK,10/01/27"
func filter(_ s: String, _ m: LineFilter.Match, _ size: Int) throws -> [String] {
    var f = LineFilter(m); let b = Array(s.utf8)
    for i in stride(from: 0, to: b.count, by: size) { try b[i..<min(i + size, b.count)].withUnsafeBytes { try f.add($0) } }
    f.finish(); return f.hits
}
for size in 1...200 {
    equal(["9A Sample Street, Leeds", "10 Sample Street, Leeds", "Flat 2 St-John's House X Road, Otley, Leeds"], Lookup.addresses(try filter(premises, .suffix(Array("LS1 1UR".utf8)), size), "LS1 1UR").map(\.label))
    equal([.black: [d("2026-12-28"), d("2027-01-10")], .green: [d("2027-01-04")]], Lookup.dates(try filter(jobs, .prefix(Array("7,".utf8)), size)))
}
checks += 1
do { _ = try filter(String(repeating: "x", count: 70_000), .prefix([1]), 1000); failures += 1; print("FAILED a file with no lines should be refused") } catch {}

// The council's live files, about 170 MB, only when asked: LIVE_POSTCODE="LS1 1UR"
if let q = ProcessInfo.processInfo.environment["LIVE_POSTCODE"], let pc = Lookup.postcode(q) {
    let began = Date()
    let list = try await Lookup.find(pc, expensive: true)
    print("LIVE \(list.count) addresses at \(pc)")
    if let a = list.first {
        let found = try await Lookup.dates(a.id, expensive: true)
        for b in Bin.allCases { print("LIVE \(b.rawValue): " + (found[b] ?? []).map(\.iso).joined(separator: " ")) }
        checks += 1
        if !BinData.hasComing(found, Moment.now.day) { failures += 1; print("FAILED no coming dates for that address") }
    }
    print("LIVE took \(Int(Date().timeIntervalSince(began))) seconds")
}

print(failures == 0 ? "All \(checks) checks passed." : "\(failures) of \(checks) checks failed.")
exit(failures == 0 ? 0 : 1)
