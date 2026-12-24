import Foundation
import Shared

// Text shared by the observing screens. Times are shown in the site's zone, not the phone's.

extension KotlinInstant {
    var date: Date { Date(timeIntervalSince1970: TimeInterval(toEpochMilliseconds()) / 1000) }
}

/// Formats dates and times in one time zone, the site's.
struct SkyClock {
    let zone: TimeZone

    init(zoneId: String) {
        zone = TimeZone(identifier: zoneId) ?? .current
    }

    /// "8:18 PM"
    func time(_ instant: KotlinInstant) -> String { format(instant, "h:mm a") }

    /// "Wed, Dec 23"
    func day(_ instant: KotlinInstant) -> String { format(instant, "EEE, MMM d") }

    /// "8 PM", for chart labels.
    func hour(_ date: Date) -> String { format(date, "h a") }

    /// "HST"
    func zoneAbbreviation(_ instant: KotlinInstant) -> String { format(instant, "zzz") }

    /// The time shown, with the zone when it differs from the phone's (planning for Mauna Kea
    /// from Seattle).
    func shownTime(_ instant: KotlinInstant) -> String {
        let differs = zone.secondsFromGMT(for: instant.date) != TimeZone.current.secondsFromGMT(for: instant.date)
        return differs ? "\(time(instant)) \(zoneAbbreviation(instant))" : time(instant)
    }

    func format(_ instant: KotlinInstant, _ pattern: String) -> String { format(instant.date, pattern) }

    func format(_ date: Date, _ pattern: String) -> String {
        let formatter = DateFormatter()
        formatter.locale = Locale(identifier: "en_US_POSIX")
        formatter.timeZone = zone
        formatter.dateFormat = pattern
        return formatter.string(from: date)
    }
}

/// "Moon 67% waxing · ↑ 9:16 PM · ↓ 4:02 AM", or up or down all night.
func moonText(_ moon: MoonSummary, _ clock: SkyClock) -> String {
    let percent = Int((moon.phase.illuminatedFraction * 100).rounded())
    let phase = "Moon \(percent)% \(moon.phase.isWaxing ? "waxing" : "waning")"
    var events: [String] = []
    if let rise = moon.riseDuringNight { events.append("↑ \(clock.time(rise))") }
    if let set = moon.setDuringNight { events.append("↓ \(clock.time(set))") }
    if events.isEmpty { events.append(moon.upAtDusk ? "up all night" : "down all night") }
    return ([phase] + events).joined(separator: " · ")
}
