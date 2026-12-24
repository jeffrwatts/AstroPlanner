import Charts
import Shared
import SwiftUI

/// One object for one night: its picture, what and where it is, and how it moves through the
/// night against the Moon (ADR 0016). Matches the Android screen over the same shared ViewModel.
struct ObjectDetailsView: View {
    let objectId: String
    let openedAtMillis: Int64
    let open: (Route) -> Void
    let onRemoved: () -> Void

    @State private var scope = ScreenScope()
    @State private var state: ObjectDetailsUiState?
    @State private var confirmingRemove = false
    @State private var chartFullScreen = false

    var body: some View {
        let viewModel = scope.viewModels.objectDetails(objectId: objectId, openedAtEpochMillis: openedAtMillis)
        Group {
            if let state {
                if state.notFound {
                    Text("This object is no longer in the catalog.").font(.body).padding(24)
                } else {
                    content(state)
                }
            } else {
                ProgressView()
            }
        }
        .navigationTitle(state?.name ?? "")
        .navigationBarTitleDisplayMode(.inline)
        .toolbar {
            if state?.isCustom == true {
                ToolbarItem(placement: .topBarTrailing) {
                    Button { confirmingRemove = true } label: { Image(systemName: "trash") }
                        .accessibilityLabel("Remove from my objects")
                }
            }
        }
        .confirmationDialog("Remove \(state?.name ?? "") from your objects?", isPresented: $confirmingRemove, titleVisibility: .visible) {
            Button("Remove", role: .destructive) {
                viewModel.remove()
                onRemoved()
            }
        }
        .fullScreenCover(isPresented: $chartFullScreen) {
            if let state, let night = state.night, let zoneId = state.timeZoneId {
                FullScreenChart(name: state.name, night: night, clock: SkyClock(zoneId: zoneId), shownTime: state.time)
            }
        }
        .task {
            for await uiState in viewModel.uiState {
                state = uiState
            }
        }
    }

    private func content(_ state: ObjectDetailsUiState) -> some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 0) {
                DetailsPicture(state: state)
                    .frame(maxWidth: .infinity)
                    .aspectRatio(16 / 9, contentMode: .fit)
                Identity(state: state, open: open).padding(.horizontal, 16).padding(.top, 10)
                if let night = state.night, let zoneId = state.timeZoneId {
                    Divider().padding(.horizontal, 16).padding(.vertical, 8)
                    NightSection(name: state.name, night: night, clock: SkyClock(zoneId: zoneId), shownTime: state.time, onExpand: { chartFullScreen = true })
                        .padding(.horizontal, 16)
                        .padding(.bottom, 16)
                } else if state.needsLocation {
                    Text("No position yet. Allow location access, or choose a saved site.").font(.body).padding(16)
                }
            }
        }
    }
}

/// The owner's photo, else the survey picture (on black, credited once it shows), else the drawn
/// picture for the type; the Moon shows its phase for the night.
private struct DetailsPicture: View {
    let state: ObjectDetailsUiState
    @State private var surveyLoaded = false

    var body: some View {
        let fallback = Image(defaultPictureName(kind: state.kind, deepSkyType: state.deepSkyType)).resizable().scaledToFit().padding(.vertical, 12)
        if state.kind == .moon, let phase = state.night?.moon.phase {
            MoonPhaseView(phase: phase).padding(.vertical, 24).frame(maxWidth: .infinity, maxHeight: .infinity)
        } else if let url = state.imageUrl, state.imageIsSurvey {
            ZStack(alignment: .bottomTrailing) {
                Color.black
                RemoteImage(url: url, contentMode: .fit, onLoaded: { _ in surveyLoaded = true }) { fallback }
                    .frame(maxWidth: .infinity, maxHeight: .infinity)
                if surveyLoaded {
                    Text("Digitized Sky Survey (STScI)").font(.caption2).foregroundStyle(.white.opacity(0.75)).padding(8)
                }
            }
        } else if let url = state.imageUrl {
            RemoteImage(url: url, contentMode: .fit) { fallback }
                .accessibilityLabel("Photo of \(state.name)")
        } else {
            fallback
        }
    }
}

/// What the object is and where it is.
private struct Identity: View {
    let state: ObjectDetailsUiState
    let open: (Route) -> Void

    var body: some View {
        VStack(alignment: .leading, spacing: 4) {
            if state.isCustom {
                Text("My object").font(.subheadline.weight(.semibold)).foregroundStyle(SkyColors.accent)
            }
            let identity = [state.designation ?? state.catalogId, state.description_].compactMap { $0 }.joined(separator: " · ")
            if !identity.isEmpty {
                Text(identity).font(.headline).foregroundStyle(.secondary)
            }
            if let c = state.coordinates {
                let ra = CoordinatesKt.formatRightAscension(hours: c.rightAscensionHours)
                let dec = CoordinatesKt.formatDeclination(degrees: c.declinationDegrees)
                Text("RA \(ra) · Dec \(dec)\(c.isJ2000 ? "" : " (now)")").font(.body)
            }
            // Survey images exist for catalog objects; the Moon and planets move against them.
            if let catalogId = state.catalogId {
                Button("Field of view") { open(.fieldOfView(objectId: catalogId)) }
                    .buttonStyle(.bordered)
                    .padding(.top, 6)
            }
            // Only Jupiter has a moons and Red Spot planner.
            if state.isJupiter, let time = state.time {
                Button("Moons and Red Spot") { open(.jupiter(openedAtMillis: time.toEpochMilliseconds())) }
                    .buttonStyle(.bordered)
                    .padding(.top, 6)
            }
            // Opens in the browser: how others have photographed it.
            if let link = state.astroBinUrl.flatMap(URL.init(string:)) {
                Link("See on AstroBin", destination: link)
                    .buttonStyle(.bordered)
                    .padding(.top, 6)
            }
        }
    }
}

/// The night: dark hours, Moon, transit, and the altitude chart of the object and the Moon.
private struct NightSection: View {
    let name: String
    let night: ObjectNight
    let clock: SkyClock
    let shownTime: KotlinInstant?
    let onExpand: () -> Void

    var body: some View {
        VStack(alignment: .leading, spacing: 4) {
            if let dark = night.night {
                Text("Night of \(clock.day(dark.darkStart))").font(.headline)
                Text("Dark \(clock.time(dark.darkStart)) – \(clock.time(dark.darkEnd))").font(.body)
            } else {
                Text("No astronomical darkness").font(.headline)
            }
            HStack(spacing: 8) {
                MoonPhaseView(phase: night.moon.phase).frame(width: 20, height: 20)
                Text(moonText(night.moon, clock)).font(.body)
            }
            Text("Transit \(clock.time(night.transit)) (alt \(Int(night.transitAltitudeDegrees.rounded()))°)").font(.body)
            ZStack(alignment: .topTrailing) {
                NightAltitudeChart(night: night, clock: clock, shownTime: shownTime, showEvents: false)
                    .frame(height: 280)
                    .accessibilityLabel("Altitude of \(name) and the Moon through the night")
                Button(action: onExpand) { Image(systemName: "arrow.up.left.and.arrow.down.right").frame(minWidth: 44, minHeight: 44) }
                    .accessibilityLabel("Show the chart full screen")
            }
            .padding(.top, 6)
            Legend(name: name)
        }
    }
}

private struct Legend: View {
    let name: String

    var body: some View {
        VStack(alignment: .leading, spacing: 4) {
            item(SkyColors.objectTrack, name)
            item(SkyColors.moonTrack, "Moon")
        }
    }

    private func item(_ color: Color, _ label: String) -> some View {
        HStack(spacing: 8) {
            Rectangle().fill(color).frame(width: 20, height: 4)
            Text(label).font(.subheadline)
        }
    }
}

/// The chart filling the screen, turned sideways if the phone is, with the minimum altitude and
/// the night's crossings marked.
private struct FullScreenChart: View {
    let name: String
    let night: ObjectNight
    let clock: SkyClock
    let shownTime: KotlinInstant?
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        NavigationStack {
            VStack(alignment: .leading) {
                NightAltitudeChart(night: night, clock: clock, shownTime: shownTime, showEvents: true)
                Legend(name: name)
            }
            .padding()
            .navigationTitle(name)
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button { dismiss() } label: { Image(systemName: "xmark") }.accessibilityLabel("Close full-screen chart")
                }
            }
        }
        // Landscape, like Android: the night reads better wide.
        .landscapeWhileShown()
    }
}

/// Altitude across the night: the object in orange, the Moon in blue, time on the x axis in the
/// site's zone, −90° to 90° with the horizon drawn heavier and the area below it shaded, and a
/// line at the time shown. With [showEvents], the minimum imaging altitude and the meridian and
/// minimum-altitude crossings are marked with their times.
struct NightAltitudeChart: View {
    let night: ObjectNight
    let clock: SkyClock
    let shownTime: KotlinInstant?
    let showEvents: Bool

    private struct Point: Identifiable {
        let id: Int
        let date: Date
        let altitude: Double
        let series: String
    }

    var body: some View {
        let samples = night.samples
        let points = samples.enumerated().flatMap { i, s in
            [Point(id: 2 * i, date: s.time.date, altitude: s.objectAltitudeDegrees, series: "Object"),
             Point(id: 2 * i + 1, date: s.time.date, altitude: s.moonAltitudeDegrees, series: "Moon")]
        }
        let start = night.chartStart.date
        let end = night.chartEnd.date
        Chart {
            RectangleMark(xStart: .value("Start", start), xEnd: .value("End", end), yStart: .value("Horizon", 0), yEnd: .value("Bottom", -90))
                .foregroundStyle(.white.opacity(0.06))
            RuleMark(y: .value("Horizon", 0)).foregroundStyle(.white.opacity(0.6)).lineStyle(StrokeStyle(lineWidth: 1.5))
            ForEach(points) { p in
                LineMark(x: .value("Time", p.date), y: .value("Altitude", p.altitude), series: .value("Series", p.series))
                    .foregroundStyle(p.series == "Object" ? SkyColors.objectTrack : SkyColors.moonTrack)
                    .lineStyle(StrokeStyle(lineWidth: p.series == "Object" ? 3 : 2))
            }
            if showEvents {
                RuleMark(y: .value("Minimum", night.minimumAltitudeDegrees))
                    .foregroundStyle(.white.opacity(0.45))
                    .lineStyle(StrokeStyle(lineWidth: 1, dash: [8, 5]))
                    .annotation(position: .top, alignment: .trailing) {
                        Text("Min \(Int(night.minimumAltitudeDegrees))°").font(.caption2).foregroundStyle(.secondary)
                    }
                if let transit = night.transitInChart {
                    RuleMark(x: .value("Transit", transit.date))
                        .foregroundStyle(.white.opacity(0.4))
                        .lineStyle(StrokeStyle(lineWidth: 1, dash: [2, 4]))
                        .annotation(position: .top) { Text("Meridian \(clock.time(transit))").font(.caption2) }
                }
                ForEach(Array(night.minimumAltitudeCrossings.enumerated()), id: \.offset) { _, crossing in
                    RuleMark(x: .value("Crossing", crossing.time.date))
                        .foregroundStyle(.white.opacity(0.4))
                        .lineStyle(StrokeStyle(lineWidth: 1, dash: [2, 4]))
                        .annotation(position: .bottom) { Text(clock.time(crossing.time)).font(.caption2) }
                }
            }
            if let shownTime, shownTime.date >= start, shownTime.date <= end {
                RuleMark(x: .value("Shown", shownTime.date))
                    .foregroundStyle(.white.opacity(0.7))
                    .lineStyle(StrokeStyle(lineWidth: 1.5, dash: [6, 4]))
            }
        }
        .chartXScale(domain: start...end)
        .chartYScale(domain: -90...90)
        .chartYAxis {
            AxisMarks(position: .leading, values: [-90, -60, -30, 0, 30, 60, 90]) { value in
                AxisGridLine().foregroundStyle(.white.opacity(0.2))
                AxisValueLabel { Text("\(value.as(Int.self) ?? 0)°") }
            }
        }
        .chartXAxis {
            AxisMarks(values: .stride(by: .hour, count: hourStep(start, end))) { value in
                AxisGridLine().foregroundStyle(.white.opacity(0.12))
                AxisValueLabel { if let date = value.as(Date.self) { Text(clock.hour(date)) } }
            }
        }
        .chartLegend(.hidden)
    }

    /// Every hour if there is room for the labels, else every 2 or 3 hours.
    private func hourStep(_ start: Date, _ end: Date) -> Int {
        let hours = end.timeIntervalSince(start) / 3600
        return hours > 10 ? 2 : 1
    }
}
