import Foundation
import Network
import Observation

/// Finding an address and its dates, and updating them.
@MainActor @Observable final class SetupModel {
    var postcode = "" {
        didSet {
            let t = String(postcode.uppercased().prefix(10))
            if t != postcode { postcode = t }
            if t != oldValue { problem = nil }
        }
    }
    private(set) var addresses: [Address] = []
    private(set) var chosen: Address?
    private(set) var dates: [Bin: [Day]]?
    private(set) var busy: String?
    private(set) var progress = 0.0
    private(set) var problem: String?
    var askMobile = false
    /// Showing the address screen over the app, to change address.
    var changing = false
    private(set) var updating: Double?
    private(set) var updateNote: String?

    @ObservationIgnored private var job: Task<Void, Never>?
    @ObservationIgnored private var mobileOk = false
    @ObservationIgnored private var pending: (() -> Void)?
    @ObservationIgnored private let network = NWPathMonitor()

    init() { network.start(queue: .main) }

    /// Mobile data can cost money, so ask once before a big download.
    private func whenAllowed(_ go: @escaping () -> Void) {
        let p = network.currentPath
        if p.status == .satisfied, p.isExpensive || p.isConstrained, !mobileOk { pending = go; askMobile = true } else { go() }
    }

    func answerMobile(_ yes: Bool) {
        let go = pending
        pending = nil
        askMobile = false
        if yes { mobileOk = true; go?() }
    }

    private func explain(_ e: Error) -> String {
        e is URLError ? "Couldn’t get the council’s bin data. Check your connection and try again." : "Something went wrong: \(e.localizedDescription)"
    }

    private func work<T>(_ label: String, _ block: @escaping (@escaping Lookup.Progress) async throws -> T, done: @escaping (T) -> Void) {
        job?.cancel()
        busy = label; progress = 0; problem = nil
        job = Task {
            do {
                let r = try await block { p in Task { @MainActor in self.progress = p } }
                if Task.isCancelled { return }
                busy = nil
                done(r)
            } catch {
                if Task.isCancelled || error is CancellationError { return }
                busy = nil
                chosen = nil
                problem = explain(error)
            }
        }
    }

    func find() {
        guard let pc = Lookup.postcode(postcode) else { problem = "Enter a full postcode, such as LS1 1UR."; return }
        whenAllowed { [self] in
            postcode = pc
            work("Finding addresses in \(pc)") { [mobileOk] in try await Lookup.find(pc, expensive: mobileOk, progress: $0) } done: { [self] list in
                if list.isEmpty { problem = "No addresses found for \(pc). Check the postcode and try again." } else { addresses = list }
            }
        }
    }

    func choose(_ a: Address) {
        whenAllowed { [self] in
            chosen = a; dates = nil
            work("Getting your bin dates") { [mobileOk] in try await Lookup.dates(a.id, expensive: mobileOk, progress: $0) } done: { [self] d in
                if BinData.hasComing(d, Moment.now.day) { dates = d } else {
                    chosen = nil
                    problem = "The council’s data has no coming dates for that address."
                }
            }
        }
    }

    func back() {
        job?.cancel()
        busy = nil; problem = nil
        if chosen != nil { chosen = nil; dates = nil } else { addresses = [] }
    }

    /// Closes the address screen, keeping the address there was before.
    func close() {
        job?.cancel()
        busy = nil; problem = nil; chosen = nil; dates = nil; addresses = []; postcode = ""
        changing = false
    }

    func save() {
        guard let a = chosen, let d = dates else { return }
        Repo.shared.change { $0 = $0.with(home: a, dates: d, today: Moment.now.day) }
        Weekly.schedule()
        updateNote = nil
        close()
    }

    func update() {
        guard let home = Repo.shared.data.home, updating == nil else { return }
        whenAllowed { [self] in
            updating = 0; updateNote = nil
            Task {
                do {
                    let d = try await Lookup.dates(home.id, expensive: mobileOk) { p in Task { @MainActor in if self.updating != nil { self.updating = p } } }
                    let today = Moment.now.day
                    if !BinData.hasComing(d, today) {
                        updateNote = "The council has no coming dates for your address, so the old ones were kept."
                    } else if Repo.shared.data.home == home {
                        Repo.shared.change { $0 = $0.with(home: home, dates: d, today: today) }
                        updateNote = "Your dates are up to date."
                    }
                } catch { updateNote = explain(error) }
                updating = nil
            }
        }
    }
}
