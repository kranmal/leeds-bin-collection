import SwiftUI

struct Title: View {
    let text: String
    init(_ s: String) { text = s }
    var body: some View {
        Text(text).font(.title.bold().width(.condensed)).padding(.top, 20).padding(.bottom, 12).accessibilityAddTraits(.isHeader)
    }
}

struct Note: View {
    let text: String
    init(_ s: String) { text = s }
    var body: some View {
        Text(text).padding(16).frame(maxWidth: .infinity, alignment: .leading)
            .background(Color.panel, in: .rect(cornerRadius: 14)).padding(.vertical, 12)
    }
}

/// A wide button: filled with a bin's colour for the main action, or grey for a lesser one.
struct Big: View {
    let text: String
    var icon: String?
    var colour: Color?
    let action: () -> Void

    init(_ text: String, icon: String? = nil, _ colour: Color? = nil, action: @escaping () -> Void) {
        self.text = text; self.icon = icon; self.colour = colour; self.action = action
    }

    var body: some View {
        Button(action: action) {
            HStack(spacing: 8) { if let icon { Image(systemName: icon) }; Text(text) }
                .font(.headline).multilineTextAlignment(.center)
                .padding(.horizontal, 12).padding(.vertical, 8).frame(maxWidth: .infinity, minHeight: 54)
                .foregroundStyle(colour == nil ? Color.ink : .white)
                .background(colour ?? .panel, in: .rect(cornerRadius: 14))
                .contentShape(.rect)
        }
        .buttonStyle(.plain)
    }
}

struct TextLink: View {
    let text: String
    let action: () -> Void
    init(_ s: String, action: @escaping () -> Void) { text = s; self.action = action }
    var body: some View {
        Button(action: action) { Text(text).fontWeight(.medium).frame(minHeight: 48).contentShape(.rect) }
            .buttonStyle(.plain).foregroundStyle(Color.accent)
    }
}

struct Line: View { var body: some View { Color.line.frame(height: 1) } }

struct BinRow: View {
    let bin: Bin?
    let title: String
    let sub: String
    init(_ bin: Bin?, _ title: String, _ sub: String) { self.bin = bin; self.title = title; self.sub = sub }
    init(_ c: Collection) { self.init(c.bin, c.bin.title, c.date.text(.long)) }

    var body: some View {
        VStack(spacing: 0) {
            HStack(spacing: 0) {
                Group { if let bin { BinPicture(bin, height: 43) } else { Image(systemName: "nosign").font(.title2) } }
                    .frame(width: 30, height: 43).padding(.trailing, 14)
                VStack(alignment: .leading, spacing: 2) {
                    Text(title).fontWeight(.semibold)
                    Text(sub).foregroundStyle(Color.soft)
                }
                Spacer(minLength: 0)
            }
            .padding(.vertical, 10)
            Line()
        }
        .accessibilityElement(children: .combine)
    }
}

struct Field: View {
    let label: String
    @Binding var text: String
    var body: some View {
        TextField(label, text: $text, prompt: Text(label).foregroundStyle(Color.soft))
            .padding(.horizontal, 16).frame(minHeight: 54)
            .background(Color.panel, in: .rect(cornerRadius: 14))
            .autocorrectionDisabled().submitLabel(.search)
    }
}

/// A scrolling page with the usual margins.
struct Page<Content: View>: View {
    @ViewBuilder let content: Content
    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 0) { content }
                .frame(maxWidth: .infinity, alignment: .leading).padding(.horizontal, 20).padding(.bottom, 24)
        }
        .background(Color.paper)
    }
}
