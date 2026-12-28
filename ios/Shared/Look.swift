import SwiftUI

extension Color {
    init(hex: UInt32) {
        self.init(.sRGB, red: Double(hex >> 16 & 255) / 255, green: Double(hex >> 8 & 255) / 255, blue: Double(hex & 255) / 255)
    }
}

/// The colours of one bin: `field` fills backgrounds, `deep` is the ground, and the rest draw the bin itself.
struct BinColours {
    let field, deep, front, shade, light: Color
    init(_ field: UInt32, _ deep: UInt32, _ front: UInt32, _ shade: UInt32, _ light: UInt32) {
        self.field = Color(hex: field); self.deep = Color(hex: deep); self.front = Color(hex: front)
        self.shade = Color(hex: shade); self.light = Color(hex: light)
    }
}

extension Bin {
    var colours: BinColours {
        switch self {
        case .green: BinColours(0x1B7A43, 0x0E4F2A, 0x23935A, 0x13623A, 0x6CC894)
        case .black: BinColours(0x444C53, 0x1B1F23, 0x30363B, 0x16191C, 0x78828A)
        case .brown: BinColours(0x8A5530, 0x55301A, 0x79482A, 0x4B2A16, 0xC08A61)
        }
    }
}

extension Path {
    /// Reads the simple drawing commands used below: M, L, H, V, Q and Z, all with absolute positions.
    init(drawing s: String) {
        self.init()
        var at = CGPoint.zero
        for part in s.matches(of: #/([MLHVQZ])([^MLHVQZ]*)/#) {
            let n = part.2.split(separator: " ").compactMap { Double($0) }
            switch part.1 {
            case "M": at = CGPoint(x: n[0], y: n[1]); move(to: at)
            case "L": at = CGPoint(x: n[0], y: n[1]); addLine(to: at)
            case "H": at.x = n[0]; addLine(to: at)
            case "V": at.y = n[0]; addLine(to: at)
            case "Q": at = CGPoint(x: n[2], y: n[3]); addQuadCurve(to: at, control: CGPoint(x: n[0], y: n[1]))
            default: closeSubpath()
            }
        }
    }
}

/// A wheelie bin, drawn on a 120 by 172 grid.
struct BinPicture: View {
    let colours: BinColours
    let height: CGFloat

    init(_ bin: Bin, height: CGFloat) { colours = bin.colours; self.height = height }
    init(_ colours: BinColours, height: CGFloat) { self.colours = colours; self.height = height }

    private static let shadow = Path(drawing: "M30 164H112L100 171H36Z")
    private static let handle = Path(drawing: "M38 5H82Q88 5 88 11V19H32V11Q32 5 38 5Z")
    private static let front = Path(drawing: "M18 38H102L92 157Q91 163 85 163H35Q29 163 28 157Z")
    private static let side = Path(drawing: "M76 38H102L92 157Q91 163 85 163H70Z")
    private static let under = Path(drawing: "M18 38H102L101 47H19Z")
    private static let lid = Path(drawing: "M9 27Q11 13 25 12H95Q109 13 111 27V35Q111 40 106 40H14Q9 40 9 35Z")
    private static let lidSide = Path(drawing: "M80 12H95Q109 13 111 27V35Q111 40 106 40H84Z")
    private static let glint = Path(drawing: "M15 25Q18 17 27 17H78")
    private static let edge = Path(drawing: "M25 54L33 150")

    var body: some View {
        Canvas { g, size in
            g.scaleBy(x: size.width / 120, y: size.height / 172)
            g.fill(Self.shadow, with: .color(.black.opacity(0.3)))
            for x in [33.0, 87.0] { g.fill(Path(ellipseIn: CGRect(x: x - 9, y: 147, width: 18, height: 22)), with: .color(Color(hex: 0x0C0E0F))) }
            g.fill(Self.handle, with: .color(colours.shade))
            g.fill(Self.front, with: .color(colours.front))
            g.fill(Self.side, with: .color(colours.shade))
            g.fill(Self.under, with: .color(.black.opacity(0.27)))
            g.fill(Self.lid, with: .color(colours.front))
            g.fill(Self.lidSide, with: .color(colours.shade))
            g.stroke(Self.glint, with: .color(colours.light), style: StrokeStyle(lineWidth: 3, lineCap: .round))
            g.stroke(Self.edge, with: .color(colours.light.opacity(0.7)), style: StrokeStyle(lineWidth: 2.5, lineCap: .round))
        }
        .frame(width: height * 120 / 172, height: height)
        .accessibilityHidden(true)
    }
}

/// A row of terraced houses along a pavement. The windows are lit in the evening and early morning.
struct Terrace: View {
    let ground: Color
    let lit: Bool

    init(_ ground: Color, at now: Moment) { self.ground = ground; lit = now.minute < 8 * 60 || now.minute >= 16 * 60 }

    private static let house: [(CGRect, Double)] = [
        (CGRect(x: 70, y: 6, width: 18, height: 22), 0.2), (CGRect(x: 67, y: 2, width: 24, height: 6), 0.3),
        (CGRect(x: 0, y: 28, width: 100, height: 36), 0.3), (CGRect(x: 0, y: 64, width: 100, height: 116), 0.19),
        (CGRect(x: 62, y: 126, width: 22, height: 54), 0.27),
    ]
    private static let windows = [
        CGRect(x: 14, y: 80, width: 12, height: 28), CGRect(x: 28, y: 80, width: 12, height: 28),
        CGRect(x: 58, y: 80, width: 12, height: 28), CGRect(x: 72, y: 80, width: 12, height: 28),
        CGRect(x: 14, y: 126, width: 15, height: 32), CGRect(x: 31, y: 126, width: 15, height: 32),
    ]

    var body: some View {
        Canvas { g, size in
            let k = size.height / 212, width = size.width / k
            g.scaleBy(x: k, y: k)
            let glass = lit ? Color(hex: 0xFFE6A3).opacity(0.8) : .white.opacity(0.25)
            for x in stride(from: 0.0, to: width, by: 100) {
                for (r, dark) in Self.house { g.fill(Path(r.offsetBy(dx: x, dy: 0)), with: .color(.black.opacity(dark))) }
                for r in Self.windows { g.fill(Path(r.offsetBy(dx: x, dy: 0)), with: .color(glass)) }
            }
            g.fill(Path(CGRect(x: 0, y: 180, width: width, height: 32)), with: .color(ground))
            g.fill(Path(CGRect(x: 0, y: 180, width: width, height: 4)), with: .color(.white.opacity(0.2)))
        }
        .accessibilityHidden(true)
    }
}
