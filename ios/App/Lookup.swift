import Foundation

/// Leeds City Council's open bin data (Open Government Licence v3).
/// Both files are read as a stream and filtered here, so the postcode never leaves the phone.
enum Lookup {
    struct Failure: LocalizedError {
        let errorDescription: String?
        init(_ s: String) { errorDescription = s }
    }

    typealias Progress = @Sendable (Double) -> Void
    private static let base = URL(string: "https://opendata.leeds.gov.uk/downloads/bins/")!

    /// "ls11ur" -> "LS1 1UR"; nil if it isn't a full postcode.
    static func postcode(_ s: String) -> String? {
        let t = s.uppercased().filter { $0.isASCII && ($0.isLetter || $0.isNumber) }
        guard t.wholeMatch(of: #/[A-Z]{1,2}[0-9][A-Z0-9]?[0-9][A-Z]{2}/#) != nil else { return nil }
        return t.dropLast(3) + " " + t.suffix(3)
    }

    static func find(_ postcode: String, expensive: Bool, progress: @escaping Progress = { _ in }) async throws -> [Address] {
        let hits = try await lines(of: "dm_premises.csv", expensive: expensive, progress: progress, matching: .suffix(Array(postcode.utf8)))
        return addresses(hits, postcode)
    }

    static func dates(_ id: String, expensive: Bool, progress: @escaping Progress = { _ in }) async throws -> [Bin: [Day]] {
        dates(try await lines(of: "dm_jobs.csv", expensive: expensive, progress: progress, matching: .prefix(Array("\(id),".utf8))))
    }

    static func addresses(_ lines: [String], _ postcode: String) -> [Address] {
        var found: [String: Address] = [:]
        for line in lines {
            let f = line.split(separator: ",", omittingEmptySubsequences: false)
                .map { $0.trimmingCharacters(in: CharacterSet(charactersIn: "\" ")) }
            guard f.count >= 7, f.last == postcode else { continue }
            let home = f[1..<4].filter { !$0.isEmpty }.joined(separator: " ")
            let rest = f[4..<(f.count - 1)].filter { !$0.isEmpty }
            found[f[0]] = Address(id: f[0], label: ([home] + rest).map(nice).joined(separator: ", "))
        }
        // Numeric order puts 9 before 10.
        return found.values.sorted {
            let c = $0.label.compare($1.label, options: .numeric)
            return c == .orderedSame ? $0.id < $1.id : c == .orderedAscending
        }
    }

    static func dates(_ lines: [String]) -> [Bin: [Day]] {
        var r: [Bin: Set<Day>] = [:]
        for line in lines {
            let f = line.split(separator: ",", omittingEmptySubsequences: false).map { $0.trimmingCharacters(in: .whitespaces) }
            guard f.count >= 3, let bin = Bin(rawValue: f[1].lowercased()) else { continue }
            let p = f[2].split(separator: "/").compactMap { Int($0) } // dd/mm/yy
            if p.count == 3, let day = Day(2000 + p[2], p[1], p[0]) { r[bin, default: []].insert(day) }
        }
        return r.mapValues { $0.sorted() }
    }

    /// "14A SAMPLE TERRACE" -> "14A Sample Terrace"
    static func nice(_ s: String) -> String {
        var c = Array(s.lowercased())
        for i in c.indices where c[i].isLetter {
            let before = i > 0 ? c[i - 1] : " "
            let ends = i + 1 == c.count || !(c[i + 1].isLetter || c[i + 1].isNumber)
            if before.isWhitespace || "-(/".contains(before) || before.isNumber && ends { c[i] = Character(c[i].uppercased()) }
        }
        return String(c)
    }

    private static func lines(of file: String, expensive: Bool, progress: @escaping Progress, matching match: LineFilter.Match) async throws -> [String] {
        var r = URLRequest(url: base.appendingPathComponent(file), cachePolicy: .reloadIgnoringLocalCacheData, timeoutInterval: 30)
        r.setValue("BinDayApp/1.0", forHTTPHeaderField: "User-Agent")
        r.setValue("identity", forHTTPHeaderField: "Accept-Encoding") // keeps Content-Length meaningful
        r.allowsExpensiveNetworkAccess = expensive
        r.allowsConstrainedNetworkAccess = expensive
        return try await Download(LineFilter(match), progress).run(r)
    }
}

/// Splits a stream of bytes into lines and keeps only the ones that match.
struct LineFilter {
    enum Match { case prefix([UInt8]), suffix([UInt8]) }

    private let match: Match
    private var carry: [UInt8] = []
    private(set) var hits: [String] = []

    init(_ m: Match) { match = m }

    mutating func add(_ bytes: UnsafeRawBufferPointer) throws {
        guard let base = bytes.baseAddress else { return }
        var start = 0
        while start < bytes.count {
            guard let nl = memchr(base + start, 10, bytes.count - start) else {
                carry.append(contentsOf: bytes[start...])
                if carry.count > 1 << 16 { throw Lookup.Failure("The council’s file isn’t in the expected format.") }
                return
            }
            let end = UnsafeRawPointer(nl) - base
            if carry.isEmpty { check(UnsafeRawBufferPointer(rebasing: bytes[start..<end])) } else {
                carry.append(contentsOf: bytes[start..<end])
                flush()
            }
            start = end + 1
        }
    }

    mutating func finish() { if !carry.isEmpty { flush() } }

    private mutating func flush() {
        let line = carry
        carry.removeAll(keepingCapacity: true)
        line.withUnsafeBytes { check($0) }
    }

    private mutating func check(_ line: UnsafeRawBufferPointer) {
        var n = line.count
        while n > 0, line[n - 1] == 13 || line[n - 1] == 0 { n -= 1 }
        let hit: Bool
        switch match {
        case .prefix(let p): hit = n > p.count && p.withUnsafeBytes { memcmp(line.baseAddress!, $0.baseAddress!, p.count) == 0 }
        case .suffix(let p): hit = n > p.count && p.withUnsafeBytes { memcmp(line.baseAddress! + (n - p.count), $0.baseAddress!, p.count) == 0 }
        }
        // Empty fields in the file hold null bytes.
        if hit { hits.append(String(decoding: line[0..<n].filter { $0 != 0 && $0 != 13 }, as: UTF8.self)) }
    }
}

/// One download, handed to the filter as it arrives and never stored. URLSession calls it on one queue at a time.
private final class Download: NSObject, URLSessionDataDelegate, @unchecked Sendable {
    private var filter: LineFilter
    private let progress: Lookup.Progress
    private var done: CheckedContinuation<[String], Error>?
    private var total: Int64 = 0
    private var got: Int64 = 0
    private var shown: Int64 = -1
    private var problem: Error?

    init(_ f: LineFilter, _ p: @escaping Lookup.Progress) { filter = f; progress = p }

    func run(_ r: URLRequest) async throws -> [String] {
        let session = URLSession(configuration: .ephemeral, delegate: self, delegateQueue: nil)
        let task = session.dataTask(with: r)
        defer { session.finishTasksAndInvalidate() }
        return try await withTaskCancellationHandler {
            try await withCheckedThrowingContinuation { done = $0; task.resume() }
        } onCancel: { task.cancel() }
    }

    func urlSession(_ s: URLSession, dataTask: URLSessionDataTask, didReceive r: URLResponse, completionHandler ok: @escaping (URLSession.ResponseDisposition) -> Void) {
        let code = (r as? HTTPURLResponse)?.statusCode ?? 0
        guard code == 200 else { problem = URLError(.badServerResponse); ok(.cancel); return }
        total = r.expectedContentLength
        ok(.allow)
    }

    func urlSession(_ s: URLSession, dataTask: URLSessionDataTask, didReceive data: Data) {
        guard problem == nil else { return }
        got += Int64(data.count)
        do {
            for part in data.regions { try part.withUnsafeBytes { try filter.add($0) } }
        } catch { problem = error; dataTask.cancel(); return }
        guard total > 0 else { return }
        let percent = got * 100 / total
        if percent != shown { shown = percent; progress(Double(percent) / 100) }
    }

    func urlSession(_ s: URLSession, task: URLSessionTask, didCompleteWithError error: Error?) {
        filter.finish()
        if let e = problem ?? error {
            done?.resume(throwing: (e as? URLError)?.code == .cancelled ? CancellationError() : e)
        } else if total > 0, got != total {
            // A dropped connection can look like a normal end: never accept part of a schedule.
            done?.resume(throwing: URLError(.networkConnectionLost))
        } else { done?.resume(returning: filter.hits) }
        done = nil
    }
}
