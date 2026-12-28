import AppIntents
import Foundation
import Observation
import UserNotifications
import WidgetKit

/// The saved file, in the folder that the app and its widgets share.
enum Store {
    private static let file: URL = {
        let m = FileManager.default
        let group = Bundle.main.object(forInfoDictionaryKey: "AppGroup") as? String
        let folder = group.flatMap { m.containerURL(forSecurityApplicationGroupIdentifier: $0) } ?? URL.applicationSupportDirectory
        try? m.createDirectory(at: folder, withIntermediateDirectories: true)
        return folder.appendingPathComponent("data.txt")
    }()

    static func load() -> BinData { (try? String(contentsOf: file, encoding: .utf8)).map(BinData.read) ?? BinData() }
    static func save(_ d: BinData) {
        try? Data(d.write(Moment.now.day).utf8).write(to: file, options: .atomic)
        keepOutOfBackups()
    }

    /// Keeps the address out of phone backups. Each save makes a new file, so this is set again every time.
    static func keepOutOfBackups() {
        var f = file, v = URLResourceValues()
        v.isExcludedFromBackup = true
        try? f.setResourceValues(v)
    }
}

/// What someone can say about a collection from the app, a notification or a widget.
enum Mark: String { case putOut, undo, emptied }

/// The app's data while it runs. Every change is saved, then passed on to the reminders and widgets.
@MainActor @Observable final class Repo {
    static let shared = Repo()
    private(set) var data = Store.load()
    @ObservationIgnored private var booking: Task<Void, Never>?

    func change(_ f: (inout BinData) -> Void) {
        f(&data)
        Store.save(data)
        WidgetCenter.shared.reloadAllTimelines()
        bookReminders()
    }

    func mark(_ m: Mark, _ ids: [String]) {
        change {
            switch m {
            case .putOut: $0.out.formUnion(ids)
            case .undo: $0.out.subtract(ids)
            case .emptied: $0.done.formUnion(ids)
            }
        }
        if m != .undo { UNUserNotificationCenter.current().removeAllDeliveredNotifications() }
    }

    func bookReminders() {
        let last = booking, d = data
        booking = Task { await last?.value; await Reminders.book(d) }
    }

    /// Waits until the reminders match the data, so iOS doesn't pause the app halfway through.
    func settled() async { await booking?.value }
}

enum Reminders {
    static let category = "collection"

    /// Replaces every booked notification. iOS holds 64 at most; the weekly update books the later ones.
    static func book(_ d: BinData) async {
        let centre = UNUserNotificationCenter.current()
        centre.removeAllPendingNotificationRequests()
        for r in d.reminders(after: .now).prefix(60) {
            let c = UNMutableNotificationContent()
            c.title = names(r.bins) + " " + whenText(r.bins[0].date, r.at.day)
            c.body = "Put \(them(r.bins)) out by 6:30am."
            c.sound = .default
            c.categoryIdentifier = category
            c.userInfo = ["ids": r.bins.map(\.id)]
            let t = UNCalendarNotificationTrigger(dateMatching: r.at.components, repeats: false)
            try? await centre.add(UNNotificationRequest(identifier: r.key, content: c, trigger: t))
        }
    }
}

/// The widget's button. It carries the collections it was drawn for, so a late tap can't mark a different day.
/// Being a LiveActivityIntent makes iOS run it in the app rather than the widget, so it can change the reminders too.
struct MarkIntent: LiveActivityIntent {
    static let title: LocalizedStringResource = "Update a collection"
    static let isDiscoverable = false

    @Parameter(title: "Change") var mark: String
    @Parameter(title: "Collections") var ids: [String]

    init() {}
    init(_ m: Mark, _ ids: [String]) { mark = m.rawValue; self.ids = ids }

    @MainActor func perform() async throws -> some IntentResult {
        if let m = Mark(rawValue: mark) { Repo.shared.mark(m, ids) }
        await Repo.shared.settled()
        return .result()
    }
}
