import SwiftUI

// MARK: Next

struct NextScreen: View {
    let data: BinData
    let now: Moment
    let update: () -> Void
    let updating: Double?
    let note: String?
    let toMissed: () -> Void
    @ScaledMetric(relativeTo: .largeTitle) private var big = 46.0

    var body: some View {
        let day = data.nextDay(now.day)
        if day.isEmpty {
            Page {
                Title("No dates left")
                Text("Your saved dates have run out. Connect to Wi-Fi and update them.").padding(.bottom, 16)
                UpdateButton(title: "Update dates", updating: updating, note: note, update: update)
            }
        } else {
            ScrollView {
                VStack(spacing: 0) { hero(day); below(day) }
            }
            .background(Color.paper)
        }
    }

    private func evening(_ day: [Collection]) -> Bool { day[0].date == now.day && now.minute >= BinData.reportFrom }

    private func line(_ day: [Collection]) -> String {
        if evening(day) { return data.isReported(day) ? "Reported as missed" : "Has it been emptied?" }
        return data.isOut(day) ? "Out on the kerb and ready" : "Out by 6:30am, " + day[0].date.text(.short)
    }

    private func hero(_ day: [Collection]) -> some View {
        let c = day[0].bin.colours, out = data.isOut(day)
        return VStack(alignment: .leading, spacing: 0) {
            VStack(alignment: .leading, spacing: 0) {
                Text(data.home?.label.firstLine ?? "")
                Text(names(day) + "\n" + whenText(day[0].date, now.day)).font(.system(size: big, weight: .bold).width(.condensed))
                    .padding(.top, 4).accessibilityAddTraits(.isHeader)
                Text(line(day)).font(.headline).padding(.top, 8)
            }
            .foregroundStyle(.white).padding(.horizontal, 24).padding(.top, 16)
            ZStack(alignment: .bottom) {
                Terrace(c.deep, at: now)
                GeometryReader { g in
                    HStack(alignment: .bottom, spacing: 0) {
                        ForEach(day.dropFirst()) { BinPicture($0.bin, height: 132) }
                        BinPicture(day[0].bin, height: day.count > 1 ? 158 : 189)
                    }
                    .fixedSize()
                    .alignmentGuide(.leading) { d in -(g.size.width - d.width) * (out ? 0.225 : 0.9) }
                    .frame(width: g.size.width, height: g.size.height - 8, alignment: Alignment(horizontal: .leading, vertical: .bottom))
                    .animation(.spring(duration: 0.6), value: out)
                }
            }
            .frame(height: 224).clipped()
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .background { c.field.padding(.top, -1000) }
    }

    @ViewBuilder private func below(_ day: [Collection]) -> some View {
        let c = day[0].bin.colours, ids = day.map(\.id), repo = Repo.shared
        VStack(alignment: .leading, spacing: 0) {
            if evening(day) {
                if data.isReported(day) { Note("Leave your bin out for the crew. The council usually aims to return within 48 hours, but it can take up to 6 days.") }
                HStack(spacing: 10) {
                    Big("Yes, emptied", c.field) { repo.mark(.emptied, ids) }
                    if !data.isReported(day) { Big("No, missed", action: toMissed) }
                }
            } else if data.isOut(day) {
                Big("It’s out. Undo", icon: "checkmark") { repo.mark(.undo, ids) }
            } else {
                Big("I’ve put \(them(day)) out", icon: "checkmark", c.field) { repo.mark(.putOut, ids) }
            }
            ForEach(data.upcoming(now.day).dropFirst(day.count).prefix(4)) { BinRow($0) }.padding(.top, 8)
        }
        .padding(20)
        .sensoryFeedback(.success, trigger: data.isOut(day)) { _, out in out }
    }
}

struct UpdateButton: View {
    let title: String
    let updating: Double?
    let note: String?
    let update: () -> Void

    var body: some View {
        if let updating { ProgressView(value: updating).padding(.vertical, 25).accessibilityLabel("Updating dates") } else { Big(title, action: update) }
        if let note {
            Text(note).padding(.top, 8).onChange(of: note, initial: true) { AccessibilityNotification.Announcement(note).post() }
        }
    }
}

// MARK: Calendar

struct CalendarScreen: View {
    let data: BinData
    let today: Day
    @State private var shift = 0

    var body: some View {
        let month = Month(today) + shift
        let shown = data.all.filter { Month($0.date) == month }
        let byDay = Dictionary(grouping: shown, by: \.date)
        Page {
            HStack {
                arrow("chevron.left", "Previous month", shift > -2) { shift -= 1 }
                Text(month.first.text(.month)).font(.title.bold().width(.condensed)).frame(maxWidth: .infinity).accessibilityAddTraits(.isHeader)
                arrow("chevron.right", "Next month", shift < 12) { shift += 1 }
            }
            .padding(.vertical, 14)
            LazyVGrid(columns: Array(repeating: GridItem(.flexible(), spacing: 4), count: 7), spacing: 4) {
                ForEach(["Mo", "Tu", "We", "Th", "Fr", "Sa", "Su"], id: \.self) { Text($0).font(.subheadline).foregroundStyle(Color.soft).accessibilityHidden(true) }
                ForEach(0..<month.first.weekday, id: \.self) { i in Color.clear.id("gap\(i)").accessibilityHidden(true) }
                ForEach(0..<month.length, id: \.self) { n in cell(month.first + n, (byDay[month.first + n] ?? []).map(\.bin)) }
            }
            .padding(.bottom, 12)
            ForEach(shown) { BinRow($0) }
            if let last = data.lastDate, month >= Month(last) { Note("The council’s data runs to \(last.text(.long)) so far. Later dates are added as they’re published.") }
        }
    }

    private func arrow(_ icon: String, _ label: String, _ on: Bool, _ go: @escaping () -> Void) -> some View {
        Button(action: go) { Image(systemName: icon).fontWeight(.semibold).frame(width: 48, height: 48).background(Color.panel, in: .circle) }
            .buttonStyle(.plain).disabled(!on).opacity(on ? 1 : 0.4).accessibilityLabel(label)
    }

    private func cell(_ d: Day, _ bins: [Bin]) -> some View {
        Text("\(d.dayOfMonth)").fontWeight(bins.isEmpty ? .regular : .bold).foregroundStyle(bins.isEmpty ? Color.ink : .white)
            .frame(maxWidth: .infinity, minHeight: 44)
            // Two bins on one day share it half and half.
            .background { HStack(spacing: 0) { ForEach(bins, id: \.self) { $0.colours.field } } }
            .clipShape(.rect(cornerRadius: 10))
            .overlay { if d == today { RoundedRectangle(cornerRadius: 10).strokeBorder(Color.ink, lineWidth: 2) } }
            .accessibilityElement(children: .ignore)
            .accessibilityLabel(([d.text(.long)] + (d == today ? ["today"] : []) + bins.map(\.title)).joined(separator: ", "))
    }
}

// MARK: Sort

private struct Item: Identifiable {
    let id: String
    let bin: Bin?
    let note: String
    init(_ name: String, _ bin: Bin?, _ note: String) { id = name; self.bin = bin; self.note = note }

    static let all = [
        Item("Cardboard", .green, "Clean and dry."), Item("Paper", .green, "Not shredded paper."), Item("Glass bottles and jars", .green, "Not drinking glasses."),
        Item("Drinks cans and food tins", .green, "Clean and dry."), Item("Foil and foil trays", .green, "Clean and dry."), Item("Plastic bottles, pots and tubs", .green, "Not black plastic."),
        Item("Cling film and plastic bags", .green, "Clean and dry."), Item("Juice cartons", .green, "Clean and dry."), Item("Aerosols", .green, "Clean and dry."),
        Item("Grass cuttings", .brown, "Loose, not in plastic bags."), Item("Leaves and hedge clippings", .brown, "Loose, not in plastic bags."),
        Item("Twigs and small branches", .brown, "Up to 3cm thick."), Item("Windfall fruit", .brown, "Loose, not in plastic bags."),
        Item("Polystyrene", .black, "Keep it out of the green bin."), Item("Black plastic trays", .black, "Keep them out of the green bin."),
        Item("Food waste", .black, "Brown bin if you’re in the Wetherby area food trial."),
        Item("Batteries", nil, "Not collected in the black bin."), Item("Paint", nil, "Not collected in the black bin."), Item("Rubble and bricks", nil, "Not collected in the black bin."),
        Item("Unused medicine", nil, "Return it to a community pharmacy."), Item("Small electricals", nil, "Not in the green bin."),
    ]
}

struct SortScreen: View {
    @State private var search = ""

    var body: some View {
        let q = search.trimmingCharacters(in: .whitespaces)
        let hits = Item.all.filter { q.isEmpty || $0.id.localizedCaseInsensitiveContains(q) }
        Page {
            Title("Which bin?")
            Field(label: "Search for an item", text: $search).padding(.bottom, 8)
            ForEach(hits) { BinRow($0.bin, $0.id, ($0.bin?.title ?? "No wheelie bin") + ". " + $0.note) }
            if hits.isEmpty { Note("Nothing found for “\(q)”. Try a simpler word, such as “glass”.") }
        }
        .scrollDismissesKeyboard(.immediately)
    }
}

// MARK: Missed

struct MissedScreen: View {
    let data: BinData
    let now: Moment
    @Environment(\.openURL) private var open

    var body: some View {
        let past = data.missable(now), ids = past.map(\.id), repo = Repo.shared
        Page {
            Title("Missed bin")
            if past.isEmpty {
                let next = data.nextDay(now.day)
                ForEach(next) { BinRow($0) }
                Note(next.first?.date == now.day ? "Crews may still be on their way. You can report a missed bin after 5pm today." : "Nothing to report. You can report a missed bin after 5pm on collection day.")
            } else {
                ForEach(past) { BinRow($0) }
                if data.isReported(past) {
                    Note("Marked as reported. Leave your bin out. The council usually aims to return within 48 hours, but it can take up to 6 days.")
                    Big("It’s been emptied", past[0].bin.colours.field) { repo.mark(.emptied, ids) }.padding(.bottom, 10)
                    Big("I haven’t reported it") { repo.change { $0.reported.subtract(ids) } }
                } else {
                    Note("Look for a tag on the handle first. Crews leave one if the bin was too full, too heavy or had the wrong things in it.")
                    Big("Report on leeds.gov.uk", past[0].bin.colours.field) { open(missedForm); repo.change { $0.reported.formUnion(ids) } }.padding(.bottom, 10)
                    Big("It was emptied") { repo.mark(.emptied, ids) }
                }
            }
        }
    }
}

// MARK: Reminders and address

struct SettingsScreen: View {
    let data: BinData
    let canNotify: Bool
    let model: SetupModel
    let allowNotify: () -> Void

    var body: some View {
        Page {
            Title("Reminders")
            if !canNotify, data.evening || data.morning {
                Note("Notifications are off for this app, so reminders can’t appear.")
                Big("Turn on notifications", Bin.green.colours.field, action: allowNotify)
            }
            toggle("Night before", "Time to put the bin out", \.evening)
            if data.evening {
                Text("Evening reminder time").fontWeight(.semibold).padding(.top, 12).padding(.bottom, 6)
                HStack(spacing: 6) { ForEach(17...21, id: \.self) { time($0) } }.padding(.bottom, 12)
                Line()
            }
            toggle("Collection morning", "At 6am, only if it isn’t out", \.morning)
            Title("Home screen")
            Text("Add a widget").fontWeight(.semibold)
            Text("Touch and hold your home screen, tap Edit, then Add Widget, and search for Leeds Bins. The medium and large sizes have a button.").foregroundStyle(Color.soft).padding(.top, 4)
            Title("Your address")
            Text(data.home?.label ?? "")
            Text("Dates last updated \(data.fetched?.text(.long) ?? "never"). They update weekly on Wi-Fi.").foregroundStyle(Color.soft).padding(.top, 4).padding(.bottom, 12)
            UpdateButton(title: "Update dates now", updating: model.updating, note: model.updateNote, update: model.update)
            Big("Change address") { model.changing = true }.padding(.top, 10)
            Text("Contains public sector information licensed under the Open Government Licence v3.0. This is an unofficial app.").foregroundStyle(Color.soft).padding(.vertical, 16)
        }
    }

    private func toggle(_ title: String, _ sub: String, _ key: WritableKeyPath<BinData, Bool>) -> some View {
        VStack(spacing: 0) {
            Toggle(isOn: Binding(get: { data[keyPath: key] }, set: { v in Repo.shared.change { $0[keyPath: key] = v } })) {
                Text(title).fontWeight(.semibold)
                Text(sub).font(.body).foregroundStyle(Color.soft)
            }
            .tint(Bin.green.colours.field).padding(.vertical, 12)
            Line()
        }
    }

    private func time(_ hour: Int) -> some View {
        let on = data.eveningTime == hour * 60
        return Button { Repo.shared.change { $0.eveningTime = hour * 60 } } label: {
            Text("\(hour - 12)pm").foregroundStyle(on ? .white : Color.ink).frame(maxWidth: .infinity, minHeight: 48)
                .background(on ? Bin.green.colours.field : .panel, in: .rect(cornerRadius: 10)).contentShape(.rect)
        }
        .buttonStyle(.plain).accessibilityAddTraits(on ? .isSelected : [])
    }
}
