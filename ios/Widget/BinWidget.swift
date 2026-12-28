import SwiftUI
import WidgetKit

@main struct BinWidget: Widget {
    var body: some WidgetConfiguration {
        StaticConfiguration(kind: "bins", provider: Provider()) { Card(data: $0.data, now: Moment($0.date)) }
            .configurationDisplayName("Next bin")
            .description("Your next collection. Larger sizes add a button and the dates after it.")
            .supportedFamilies([.systemSmall, .systemMedium, .systemLarge])
            .contentMarginsDisabled()
    }
}

struct Entry: TimelineEntry {
    let date: Date
    let data: BinData
}

struct Provider: TimelineProvider {
    /// Shown in the widget picker before an address is set.
    private static var sample: BinData {
        let t = Moment.now.day
        return BinData().with(home: Address(id: "", label: ""), dates: [.black: [t + 8, t + 22], .green: [t + 1, t + 15], .brown: [t + 5]], today: t)
    }

    func placeholder(in context: Context) -> Entry { Entry(date: .now, data: Self.sample) }

    func getSnapshot(in context: Context, completion: @escaping (Entry) -> Void) {
        let d = Store.load()
        completion(Entry(date: .now, data: context.isPreview && d.home == nil ? Self.sample : d))
    }

    /// A week of changes in advance, two a day. Any change in the app draws them again.
    func getTimeline(in context: Context, completion: @escaping (Timeline<Entry>) -> Void) {
        let d = Store.load()
        var entries = [Entry(date: .now, data: d)], at = Moment.now
        for _ in 0..<14 { at = nextChange(at); entries.append(Entry(date: at.date, data: d)) }
        completion(Timeline(entries: entries, policy: .atEnd))
    }
}

struct Card: View {
    let data: BinData
    let now: Moment
    @Environment(\.widgetFamily) private var family
    @Environment(\.widgetRenderingMode) private var mode

    private var day: [Collection] { data.nextDay(now.day) }
    private var colours: BinColours { (day.first?.bin ?? .green).colours }

    var body: some View {
        if family == .systemLarge {
            VStack(spacing: 0) {
                card.background { scene }.frame(height: 164).clipped()
                VStack(spacing: 0) {
                    ForEach(data.upcoming(now.day).dropFirst(day.count).prefix(4)) { c in
                        HStack(spacing: 12) {
                            BinPicture(c.bin, height: 32)
                            Text(c.bin.title).fontWeight(.semibold).foregroundStyle(Color.ink)
                            Spacer()
                            Text(c.date.text(.short)).foregroundStyle(Color.soft)
                        }
                        .frame(maxHeight: .infinity)
                        .accessibilityElement(children: .combine)
                    }
                }
                .font(.subheadline).padding(.horizontal, 18).padding(.vertical, 8)
                .frame(maxHeight: .infinity, alignment: .top)
            }
            .containerBackground(Color.paper, for: .widget)
        } else {
            card.containerBackground(for: .widget) { scene }
        }
    }

    private var scene: some View {
        ZStack(alignment: .bottom) {
            colours.field
            Terrace(colours.deep, at: now).frame(height: 78)
        }
    }

    private var evening: Bool { day.first?.date == now.day && now.minute >= BinData.reportFrom }

    private var title: String {
        if day.isEmpty { return data.home == nil ? "Leeds Bin Collection" : "No dates left" }
        let n = names(day)
        return n.hasSuffix(" bins") ? String(n.dropLast(5)) : n // two bins are named without "bins", to fit
    }

    private var line: String {
        guard let date = day.first?.date else { return data.home == nil ? "Tap to set up" : "Tap to update" }
        if evening { return data.isReported(day) ? "Reported as missed" : "Emptied yet?" }
        if data.isOut(day) { return "Out for " + whenText(date, now.day) }
        return family == .systemSmall ? whenText(date, now.day).capitalisedFirst : dayText(date, now.day)
    }

    private var card: some View {
        ZStack(alignment: .topLeading) {
            HStack(alignment: .bottom, spacing: 2) {
                ForEach(day.dropFirst()) { BinPicture($0.bin, height: 66) }
                BinPicture(day.first?.bin ?? .green, height: day.count > 1 ? 74 : 84)
            }
            .padding(.trailing, 14).padding(.bottom, 5)
            .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .bottomTrailing)
            VStack(alignment: .leading, spacing: 2) {
                Text(title).font(.title2.bold().width(.condensed)).lineLimit(family == .systemSmall ? 2 : 1)
                Text(line).font(.subheadline.weight(.medium)).lineLimit(1)
                if family != .systemSmall, !day.isEmpty { Spacer(minLength: 4); button }
            }
            .minimumScaleFactor(0.7).foregroundStyle(.white).padding(16)
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity)
    }

    private var button: some View {
        let out = data.isOut(day), quiet = out && !evening || mode != .fullColor
        return Button(intent: MarkIntent(evening ? .emptied : out ? .undo : .putOut, day.map(\.id))) {
            Text(evening ? "Yes, emptied" : out ? "Undo" : "I’ve put \(them(day)) out")
                .font(.subheadline.bold()).lineLimit(1)
                .foregroundStyle(quiet ? .white : Color(hex: 0x15191C))
                .padding(.horizontal, 16).frame(height: 44)
                .background(quiet ? Color.black.opacity(0.8) : .white, in: .rect(cornerRadius: 12))
        }
        .buttonStyle(.plain)
    }
}
