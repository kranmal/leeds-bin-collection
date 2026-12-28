import BackgroundTasks
import SwiftUI
import UserNotifications

@main struct LeedsBinsApp: App {
    @UIApplicationDelegateAdaptor private var delegate: AppDelegate
    @Environment(\.scenePhase) private var phase

    var body: some Scene {
        WindowGroup { RootView() }
            .onChange(of: phase) { _, p in
                if p == .background { Weekly.schedule() }
            }
    }
}

final class AppDelegate: NSObject, UIApplicationDelegate, UNUserNotificationCenterDelegate {
    func application(_ app: UIApplication, didFinishLaunchingWithOptions o: [UIApplication.LaunchOptionsKey: Any]? = nil) -> Bool {
        let centre = UNUserNotificationCenter.current()
        centre.delegate = self
        let out = UNNotificationAction(identifier: Mark.putOut.rawValue, title: "I’ve put it out")
        centre.setNotificationCategories([UNNotificationCategory(identifier: Reminders.category, actions: [out], intentIdentifiers: [])])
        Store.keepOutOfBackups()
        Weekly.register()
        return true
    }

    func userNotificationCenter(_ c: UNUserNotificationCenter, willPresent n: UNNotification) async -> UNNotificationPresentationOptions {
        [.banner, .list, .sound]
    }

    func userNotificationCenter(_ c: UNUserNotificationCenter, didReceive r: UNNotificationResponse) async {
        guard let m = Mark(rawValue: r.actionIdentifier), let ids = r.notification.request.content.userInfo["ids"] as? [String] else { return }
        await MainActor.run { Repo.shared.mark(m, ids) }
        await Repo.shared.settled()
    }
}

/// Fetches fresh dates once a week, never on mobile data. iOS chooses the moment, usually while the phone charges.
@MainActor enum Weekly {
    private static let id = "weekly"
    private static var running = false

    static func register() {
        BGTaskScheduler.shared.register(forTaskWithIdentifier: id, using: .main) { task in
            MainActor.assumeIsolated {
                let work = Task {
                    await run()
                    schedule()
                    task.setTaskCompleted(success: !Task.isCancelled)
                }
                task.expirationHandler = { work.cancel() }
            }
        }
    }

    static func schedule() {
        let d = Repo.shared.data
        guard d.home != nil, let fetched = d.fetched else { return }
        let r = BGProcessingTaskRequest(identifier: id)
        r.requiresNetworkConnectivity = true
        // After a failed try, wait a few hours.
        r.earliestBeginDate = max((fetched + 7).at(0).date, Date(timeIntervalSinceNow: 4 * 3600))
        try? BGTaskScheduler.shared.submit(r)
    }

    /// Also called when the app opens, in case iOS hasn't found a moment.
    static func run() async {
        let d = Repo.shared.data
        guard !running, let home = d.home, let fetched = d.fetched, Moment.now.day >= fetched + 7 else { return }
        running = true
        defer { running = false }
        guard let fresh = try? await Lookup.dates(home.id, expensive: false) else { return }
        let today = Moment.now.day
        guard BinData.hasComing(fresh, today), Repo.shared.data.home == home else { return }
        Repo.shared.change { $0 = $0.with(home: home, dates: fresh, today: today) }
        await Repo.shared.settled()
    }
}
