import SwiftUI

/// The app's night palette, matching Android's: near-white text on black, for legibility outdoors
/// at night. Text sizes are the system's text styles, so they follow the phone's text size setting.
enum SkyColors {
    static let rising = Color(red: 0x5F / 255, green: 0xD4 / 255, blue: 0x7A / 255)
    static let setting = Color(red: 1, green: 0xA0 / 255, blue: 0x40 / 255)
    /// Altitude chart: the object in warm orange, the Moon in cool blue.
    static let objectTrack = Color(red: 1, green: 0xA0 / 255, blue: 0x40 / 255)
    /// A variable star's predicted maximum or minimum, in the light-curve blue of its picture.
    static let predictedEvent = Color(red: 0x7F / 255, green: 0xD4 / 255, blue: 1)
    static let moonTrack = Color(red: 0x90 / 255, green: 0xB8 / 255, blue: 0xE0 / 255)
    /// Altitude chart: the light shade over the time outside astronomical night.
    static let twilight = Color.white.opacity(0.10)
    static let accent = Color(red: 0x9C / 255, green: 0xC9 / 255, blue: 1)
    /// Text on an accent-filled button: dark navy, as Material's on-primary on Android, since white on the light accent is hard to read.
    static let onAccent = Color(red: 0x00 / 255, green: 0x32 / 255, blue: 0x58 / 255)
}
