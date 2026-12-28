import SwiftUI
import UserNotifications

enum TabName: Hashable { case next, calendar, sort, missed, reminders }

struct RootView: View {
    @State private var model = SetupModel()
    @State private var tab = TabName.next
    @State private var now = Moment.now
    @State private var canNotify = true
    @Environment(\.scenePhase) private var phase

    private var data: BinData { Repo.shared.data }

    var body: some View {
        Group {
            if data.home == nil || model.changing { SetupScreen(model: model, current: data.home, saved: askToNotify) } else { tabs }
        }
        .foregroundStyle(Color.ink).tint(.accent)
        .alert("Use mobile data?", isPresented: $model.askMobile) {
            Button("Use mobile data") { model.answerMobile(true) }
            Button("Wait for Wi-Fi", role: .cancel) { model.answerMobile(false) }
        } message: { Text("The council’s list of bin dates is about 150MB. You may want to wait for Wi-Fi.") }
        .onChange(of: model.busy != nil || model.updating != nil) { _, on in UIApplication.shared.isIdleTimerDisabled = on }
        .task {
            while !Task.isCancelled { try? await Task.sleep(for: .seconds(15)); now = .now }
        }
        .onChange(of: phase, initial: true) { _, p in
            guard p == .active else { return }
            now = .now
            if data.home != nil { Repo.shared.bookReminders() }
            Task { await checkNotify() }
            Task { await Weekly.run() }
        }
    }

    private var tabs: some View {
        TabView(selection: $tab) {
            Tab("Next", systemImage: "trash", value: .next) { NextScreen(data: data, now: now, update: model.update, updating: model.updating, note: model.updateNote) { tab = .missed } }
            Tab("Calendar", systemImage: "calendar", value: .calendar) { CalendarScreen(data: data, today: now.day) }
            Tab("Sort", systemImage: "arrow.3.trianglepath", value: .sort) { SortScreen() }
            Tab("Missed", systemImage: "exclamationmark.circle", value: .missed) { MissedScreen(data: data, now: now) }
            Tab("Reminders", systemImage: "bell", value: .reminders) { SettingsScreen(data: data, canNotify: canNotify, model: model, allowNotify: allowNotify) }
        }
    }

    private func checkNotify() async {
        let s = await UNUserNotificationCenter.current().notificationSettings().authorizationStatus
        canNotify = s == .authorized || s == .provisional || s == .ephemeral
    }

    private func askToNotify() {
        Task {
            _ = try? await UNUserNotificationCenter.current().requestAuthorization(options: [.alert, .sound])
            await checkNotify()
            Repo.shared.bookReminders()
        }
    }

    /// iOS asks its own question only once. After that, only the Settings app can change the answer.
    private func allowNotify() {
        Task {
            if await UNUserNotificationCenter.current().notificationSettings().authorizationStatus == .notDetermined { askToNotify() } else if let u = URL(string: UIApplication.openNotificationSettingsURLString) { await UIApplication.shared.open(u) }
        }
    }
}
