import SwiftUI

let checker = URL(string: "https://www.leeds.gov.uk/bins-and-recycling/check-your-bin-day")!
let missedForm = URL(string: "https://services.leeds.gov.uk/MissedCollection")!

struct SetupScreen: View {
    @Bindable var model: SetupModel
    let current: Address?
    let saved: () -> Void
    @Environment(\.openURL) private var open

    var body: some View {
        Page {
            if let chosen = model.chosen, let dates = model.dates { preview(chosen, dates) }
            else if let busy = model.busy { working(busy) }
            else if !model.addresses.isEmpty { choose }
            else { start }
        }
        .scrollDismissesKeyboard(.interactively)
    }

    @ViewBuilder private var start: some View {
        HStack(spacing: 10) { ForEach(Bin.allCases, id: \.self) { BinPicture($0, height: 80) } }.padding(.top, 24)
        Title("When are your bins?")
        Text("Enter your postcode, then choose your address. Dates come from Leeds City Council’s open data, and your postcode stays on this phone.")
        Field(label: "Postcode", text: $model.postcode)
            .textInputAutocapitalization(.characters).keyboardType(.asciiCapable).textContentType(.postalCode)
            .onSubmit(model.find).padding(.vertical, 16)
        problem
        Big("Find address", Bin.green.colours.field, action: model.find)
        if let current { TextLink("Keep \(current.label.firstLine)", action: model.close) }
        TextLink("Open the council’s bin day checker") { open(checker) }
        Text("This is an unofficial app. It isn’t made by the council.").foregroundStyle(Color.soft).padding(.vertical, 8)
    }

    @ViewBuilder private func working(_ label: String) -> some View {
        Title(label)
        if let c = model.chosen { Text(c.label).padding(.bottom, 12) }
        ProgressView(value: model.progress).padding(.vertical, 12).accessibilityLabel(label)
        Text(model.chosen != nil ? "This is a big file, so it can take a minute or two. Keep the app open." : "This takes a few seconds.").foregroundStyle(Color.soft)
        TextLink("Cancel", action: model.back)
    }

    @ViewBuilder private var choose: some View {
        Title("Choose your address")
        problem
        LazyVStack(spacing: 0) {
            ForEach(model.addresses) { a in
                Button { model.choose(a) } label: {
                    Text(a.label).multilineTextAlignment(.leading).padding(.vertical, 16)
                        .frame(maxWidth: .infinity, minHeight: 56, alignment: .leading).contentShape(.rect)
                }
                .buttonStyle(.plain)
                Line()
            }
        }
        TextLink("Change postcode", action: model.back)
    }

    @ViewBuilder private func preview(_ a: Address, _ dates: [Bin: [Day]]) -> some View {
        let today = Moment.now.day
        let next = dates.compactMap { b, d in d.first { $0 >= today }.map { Collection(bin: b, date: $0) } }.sorted { ($0.date, $0.bin) < ($1.date, $1.bin) }
        Title("Your bin days")
        Text(a.label).padding(.bottom, 8)
        ForEach(next) { BinRow($0) }
        if !next.contains(where: { $0.bin == .brown }) { Note("No brown bin dates are listed at the moment. They’ll appear here when the council adds them.") }
        Big("Save", Bin.green.colours.field) { model.save(); saved() }.padding(.top, 16)
        TextLink("Choose a different address", action: model.back)
    }

    @ViewBuilder private var problem: some View {
        if let p = model.problem {
            Text(p).foregroundStyle(Color.problem).padding(.bottom, 12)
                .onChange(of: p, initial: true) { AccessibilityNotification.Announcement(p).post() }
        }
    }
}
