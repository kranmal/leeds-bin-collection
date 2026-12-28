import SwiftUI
import UIKit

extension Color {
    private init(light: UInt32, dark: UInt32) {
        self.init(uiColor: UIColor { UIColor(Color(hex: $0.userInterfaceStyle == .dark ? dark : light)) })
    }

    static let ink = Color(light: 0x15191C, dark: 0xEEF1F2)
    static let paper = Color(light: 0xFFFFFF, dark: 0x181E22)
    static let panel = Color(light: 0xF1F3F3, dark: 0x262E33)
    static let soft = Color(light: 0x586169, dark: 0xA9B3B9)
    static let line = Color(light: 0xDDE1E3, dark: 0x30383D)
    static let problem = Color(light: 0xB3261E, dark: 0xFFB4AB)
    static let accent = Color(light: 0x1B7A43, dark: 0x6CC894)
}
