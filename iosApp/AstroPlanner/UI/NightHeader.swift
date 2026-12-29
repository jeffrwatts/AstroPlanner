import Shared
import SwiftUI

/// The events the date, time and Moon header sends up; the same on Sky, Photometry and Plan.
struct NightHeaderActions {
    let shiftNights: (Int32) -> Void
    let scrubNight: (Float) -> Void
    let showTonight: () -> Void
    let returnToNow: () -> Void
}

/// Where and when, the same on every planning tab: the observing site ([SiteLine]), ◀ date ▶ with a
/// Tonight / Live / Now button, the Moon for the night, and at night or while planning, the
/// dusk-to-dawn slider with the time shown. Site and time are app-wide.
struct NightHeader: View {
    let view: NightView
    let zoneId: String
    let actions: NightHeaderActions
    let onPickDate: () -> Void
    /// Opens Tools › Sites from the site sheet; nil leaves the site line out.
    var openSites: (() -> Void)? = nil

    private var clock: SkyClock { SkyClock(zoneId: zoneId) }

    var body: some View {
        let time = view.time
        VStack(alignment: .leading, spacing: 6) {
            if let openSites { SiteLine(openSites: openSites) }
            HStack {
                Button { actions.shiftNights(-1) } label: { Image(systemName: "chevron.left").frame(minWidth: 44, minHeight: 44) }
                    .accessibilityLabel("Previous night")
                Button(action: onPickDate) {
                    Text(dayText(view.eveningDate(zone: Kotlinx_datetimeTimeZone.companion.of(zoneId: zoneId)))).font(.headline).frame(maxWidth: .infinity, minHeight: 44)
                }
                .foregroundStyle(.primary)
                .accessibilityHint("Pick a date")
                Button { actions.shiftNights(1) } label: { Image(systemName: "chevron.right").frame(minWidth: 44, minHeight: 44) }
                    .accessibilityLabel("Next night")
                modeButton
            }
            HStack(spacing: 8) {
                MoonPhaseView(phase: view.moon.phase).frame(width: 22, height: 22)
                Text(moonText(view.moon, clock)).font(.body)
            }
            if let night = view.night {
                if view.nightProgress != nil || !view.isLive {
                    HStack(spacing: 8) {
                        Text(clock.time(night.darkStart)).font(.caption).foregroundStyle(.secondary)
                        Slider(
                            value: Binding(
                                get: { Double(view.nightProgress?.floatValue ?? 0) },
                                set: { actions.scrubNight(Float($0)) }
                            )
                        )
                        .accessibilityValue(clock.shownTime(time))
                        Text(clock.time(night.darkEnd)).font(.caption).foregroundStyle(.secondary)
                        Text(clock.shownTime(time)).font(.headline).monospacedDigit().lineLimit(1)
                    }
                }
            } else {
                Text("No astronomical darkness").font(.body)
            }
        }
        .padding(.horizontal, 16)
        .padding(.bottom, 8)
    }

    @ViewBuilder
    private var modeButton: some View {
        if !view.isLive {
            Button("Now") { actions.returnToNow() }.buttonStyle(.bordered)
        } else if view.nightProgress != nil {
            Button("Live") {}.buttonStyle(.borderedProminent).allowsHitTesting(false)
        } else if view.night != nil {
            Button("Tonight") { actions.showTonight() }.buttonStyle(.bordered)
        }
    }

    private func dayText(_ date: Kotlinx_datetimeLocalDate) -> String {
        var components = DateComponents()
        components.year = Int(date.year)
        components.month = Int(date.month.ordinal) + 1
        components.day = Int(date.day)
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = clock.zone
        guard let day = calendar.date(from: components) else { return "" }
        return clock.format(day, "EEE, MMM d")
    }
}

/// Picks the evening of a night to plan.
struct NightDatePicker: View {
    let zoneId: String
    let onSelect: (Kotlinx_datetimeLocalDate) -> Void
    @State private var date: Date
    @Environment(\.dismiss) private var dismiss

    init(initial: Kotlinx_datetimeLocalDate, zoneId: String, onSelect: @escaping (Kotlinx_datetimeLocalDate) -> Void) {
        self.zoneId = zoneId
        self.onSelect = onSelect
        var components = DateComponents()
        components.year = Int(initial.year)
        components.month = Int(initial.month.ordinal) + 1
        components.day = Int(initial.day)
        _date = State(initialValue: Calendar.current.date(from: components) ?? Date())
    }

    var body: some View {
        NavigationStack {
            DatePicker("Night of", selection: $date, displayedComponents: .date)
                .datePickerStyle(.graphical)
                .padding()
                .toolbar {
                    ToolbarItem(placement: .cancellationAction) { Button("Cancel") { dismiss() } }
                    ToolbarItem(placement: .confirmationAction) {
                        Button("Save") {
                            let c = Calendar.current.dateComponents([.year, .month, .day], from: date)
                            onSelect(Kotlinx_datetimeLocalDate(year: Int32(c.year ?? 2000), month: Int32(c.month ?? 1), day: Int32(c.day ?? 1)))
                            dismiss()
                        }
                    }
                }
        }
    }
}

/// "Alt 34° ▲", the marker green when rising and orange when setting.
struct AltitudeLabel: View {
    let position: AstroSkyPosition

    var body: some View {
        let rising = position.isRising
        let degrees = Int(position.altitudeDegrees.rounded())
        return (Text("Alt \(degrees)°").font(.headline) + Text(rising ? " ▲" : " ▼").font(.headline).foregroundColor(rising ? SkyColors.rising : SkyColors.setting))
            .accessibilityLabel("Altitude \(degrees)°, \(rising ? "rising" : "setting")")
    }
}

/// "Az 282° WNW"
struct AzimuthLabel: View {
    let position: AstroSkyPosition

    var body: some View {
        let azimuth = position.azimuthDegrees
        return Text("Az \(DirectionsKt.wholeAzimuth(azimuthDegrees: azimuth))° \(DirectionsKt.compassPoint(azimuthDegrees: azimuth))").font(.subheadline)
    }
}
