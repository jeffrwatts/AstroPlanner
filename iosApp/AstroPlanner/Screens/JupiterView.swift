import Shared
import SwiftUI

/// Jupiter's moons, their shadows and the Great Red Spot at a chosen time, with the night's events
/// (ADR 0019). Matches Android over the shared JupiterViewModel; the moon-label placement is the
/// shared MoonLabelLayout.
struct JupiterView: View {
    let openedAtMillis: Int64

    @State private var scope = ScreenScope()
    @State private var state: JupiterUiState?
    /// Half the width shown, in Jupiter radii; kept here, as Android keeps it in the screen.
    @State private var halfExtent: Double = 2

    var body: some View {
        let viewModel = scope.viewModels.jupiter(openedAtEpochMillis: openedAtMillis)
        Group {
            if let state {
                if state.needsLocation {
                    Text("AstroPlanner doesn’t know where you are yet. Allow location access, or choose a place, in Tools › Sites.").padding(16)
                } else if let view = state.view, let zoneId = state.timeZoneId {
                    let clock = SkyClock(zoneId: zoneId)
                    VStack(spacing: 0) {
                        TimeControls(state: state, clock: clock, viewModel: viewModel)
                        Divider()
                        List {
                            JupiterPicture(state: state, view: view, halfExtent: $halfExtent)
                                .aspectRatio(1, contentMode: .fit)
                                .listRowInsets(EdgeInsets())
                            Conditions(state: state)
                            Section {
                                if state.events.isEmpty {
                                    Text("Nothing happens during this period.")
                                }
                                ForEach(Array(state.events.enumerated()), id: \.offset) { _, item in
                                    Button { viewModel.goTo(time: item.event.time) } label: {
                                        HStack(alignment: .firstTextBaseline, spacing: 12) {
                                            Text(clock.time(item.event.time)).font(.headline).frame(width: 96, alignment: .leading)
                                            Text(eventText(item.event)).font(.body)
                                        }
                                        .foregroundStyle(item.isBelowMinimumAltitude ? Color.secondary.opacity(0.6) : Color.primary)
                                        .frame(minHeight: 44)
                                    }
                                    .accessibilityHint("Show this time")
                                }
                            } header: {
                                Text("Events this night").font(.headline).foregroundStyle(.primary).textCase(nil)
                            }
                        }
                        .listStyle(.plain)
                    }
                }
            } else {
                ProgressView()
            }
        }
        .navigationTitle("Jupiter")
        .navigationBarTitleDisplayMode(.inline)
        .task {
            for await uiState in viewModel.uiState {
                state = uiState
            }
        }
    }
}

/// ◀ date ▶ and Now, then the dusk-to-dawn slider: the same controls as Sky Tonight.
private struct TimeControls: View {
    let state: JupiterUiState
    let clock: SkyClock
    let viewModel: JupiterViewModel

    var body: some View {
        if let time = state.time {
            VStack(alignment: .leading, spacing: 6) {
                HStack {
                    Button { viewModel.shiftNights(nights: -1) } label: { Image(systemName: "chevron.left").frame(minWidth: 44, minHeight: 44) }
                        .accessibilityLabel("Previous night")
                    Text(clock.day(state.night?.darkStart ?? time)).font(.headline).frame(maxWidth: .infinity)
                    Button { viewModel.shiftNights(nights: 1) } label: { Image(systemName: "chevron.right").frame(minWidth: 44, minHeight: 44) }
                        .accessibilityLabel("Next night")
                    if state.isLive {
                        Button("Live") {}.buttonStyle(.borderedProminent).allowsHitTesting(false)
                    } else {
                        Button("Now") { viewModel.returnToNow() }.buttonStyle(.bordered)
                    }
                }
                Text("\(clock.time(time)) \(clock.zoneAbbreviation(time))").font(.headline)
                if let night = state.night {
                    HStack(spacing: 8) {
                        Text(clock.time(night.darkStart)).font(.caption).foregroundStyle(.secondary)
                        Slider(value: Binding(get: { Double(state.nightProgress?.floatValue ?? 0) },
                                              set: { viewModel.scrubNight(fraction: Float($0)) }))
                            .accessibilityValue(clock.time(time))
                        Text(clock.time(night.darkEnd)).font(.caption).foregroundStyle(.secondary)
                    }
                } else {
                    Text("No astronomical darkness")
                }
            }
            .padding(.horizontal, 16)
            .padding(.bottom, 8)
        }
    }
}

/// Jupiter and its moons, north up and east on the left, with zoom buttons and pinch to zoom.
private struct JupiterPicture: View {
    let state: JupiterUiState
    let view: AstroJupiterView
    @Binding var halfExtent: Double
    @State private var lastPinch: CGFloat = 1

    var body: some View {
        ZStack(alignment: .bottomTrailing) {
            Canvas { context, size in
                let daylight = Double(state.daylight)
                context.fill(Path(CGRect(origin: .zero, size: size)), with: .color(mix(.black, daylightSky, daylight)))
                let pixelsPerRadius = size.width / (2 * halfExtent)
                let centre = CGPoint(x: size.width / 2, y: size.height / 2)
                drawJupiter(context, state, view, centre, pixelsPerRadius, dim: state.isJupiterBelowHorizon ? 0.35 : 1)
                drawMoons(context, size, view, centre, pixelsPerRadius)
                context.draw(Text("N").font(.headline).foregroundColor(compassColor), at: CGPoint(x: size.width / 2, y: 14))
                context.draw(Text("E").font(.headline).foregroundColor(compassColor), at: CGPoint(x: 14, y: size.height / 2))
            }
            .gesture(MagnifyGesture()
                .onChanged { value in
                    zoom(by: value.magnification / lastPinch)
                    lastPinch = value.magnification
                }
                .onEnded { _ in lastPinch = 1 })
            .accessibilityLabel("Jupiter with its moons and their shadows. North is up and east is on the left. Pinch to zoom.")
            HStack(spacing: 8) {
                Button { zoom(by: 1 / 1.5) } label: { Text("−").font(.title).frame(width: 44, height: 36) }
                    .accessibilityLabel("Zoom out")
                Button { zoom(by: 1.5) } label: { Text("+").font(.title).frame(width: 44, height: 36) }
                    .accessibilityLabel("Zoom in")
            }
            .buttonStyle(.bordered)
            .padding(8)
        }
    }

    /// Smallest: the disk fills the width; largest: Callisto's whole orbit (26.4 radii).
    private func zoom(by factor: Double) {
        halfExtent = min(max(halfExtent / factor, 1.05), 28)
    }
}

private let daylightSky = Color(red: 0x8E / 255, green: 0xC9 / 255, blue: 0xF0 / 255)
private let compassColor = Color(red: 1, green: 0xD2 / 255, blue: 0x7F / 255)
private let redSpotColor = Color(red: 0xD9 / 255, green: 0x60 / 255, blue: 0x2F / 255)
/// Jupiter's polar radius over its equatorial radius (`Jupiter.POLAR_TO_EQUATORIAL_RATIO` in :astro).
private let polarRatio = 0.93513

/// Cloud bands as fractions of the polar radius: south edge, north edge, colour.
private let bands: [(Double, Double, Color)] = [
    (-0.62, -0.40, Color(red: 0xB9 / 255, green: 0x8B / 255, blue: 0x60 / 255)),
    (0.18, 0.40, Color(red: 0xB9 / 255, green: 0x8B / 255, blue: 0x60 / 255)),
    (-0.95, -0.78, Color(red: 0xA7 / 255, green: 0x85 / 255, blue: 0x66 / 255)),
    (0.70, 0.95, Color(red: 0xA7 / 255, green: 0x85 / 255, blue: 0x66 / 255)),
    (0.46, 0.54, Color(red: 0xC5 / 255, green: 0x9A / 255, blue: 0x74 / 255)),
    (-0.76, -0.68, Color(red: 0xC5 / 255, green: 0x9A / 255, blue: 0x74 / 255)),
]

private func mix(_ a: Color, _ b: Color, _ t: Double) -> Color {
    let ra = UIColor(a).cgColor.components ?? [0, 0, 0, 1], rb = UIColor(b).cgColor.components ?? [0, 0, 0, 1]
    func c(_ i: Int) -> Double { Double(ra[min(i, ra.count - 1)]) * (1 - t) + Double(rb[min(i, rb.count - 1)]) * t }
    return Color(red: c(0), green: c(1), blue: c(2))
}

/// East is on the left and north is up.
private func skyPoint(_ centre: CGPoint, _ pixelsPerRadius: Double, _ east: Double, _ north: Double) -> CGPoint {
    CGPoint(x: centre.x - east * pixelsPerRadius, y: centre.y - north * pixelsPerRadius)
}

/// The planet: a flattened disk turned to its pole angle, with cloud bands and the Red Spot.
private func drawJupiter(_ context: GraphicsContext, _ state: JupiterUiState, _ view: AstroJupiterView,
                         _ centre: CGPoint, _ pixelsPerRadius: Double, dim: Double) {
    let wash = Double(state.daylight) * 0.75
    func tone(_ color: Color) -> Color { mix(color, Color(red: 0xF4 / 255, green: 0xF1 / 255, blue: 0xEA / 255), wash).opacity(dim) }
    let radius = pixelsPerRadius
    let polar = radius * polarRatio
    var disk = context
    // East is on the left, so the pole's position angle turns the picture anticlockwise.
    disk.translateBy(x: centre.x, y: centre.y)
    disk.rotate(by: .degrees(-view.northPoleAngleDegrees))
    let outline = Path(ellipseIn: CGRect(x: -radius, y: -polar, width: 2 * radius, height: 2 * polar))
    disk.clip(to: outline)
    disk.fill(Path(CGRect(x: -radius, y: -polar, width: 2 * radius, height: 2 * polar)), with: .color(tone(Color(red: 0xE8 / 255, green: 0xD9 / 255, blue: 0xBC / 255))))
    for (from, to, color) in bands {
        disk.fill(Path(CGRect(x: -radius, y: -polar * to, width: 2 * radius, height: polar * (to - from))), with: .color(tone(color)))
    }
    if let offset = state.redSpotFromCentralMeridianDegrees?.doubleValue {
        let display = JupiterDisplay.shared
        let spot = display.surfacePoint(longitudeFromCentralMeridianDegrees: offset, latitudeDegrees: display.RED_SPOT_LATITUDE_DEGREES,
                                        earthLatitudeDegrees: view.earthLatitudeDegrees)
        if spot.isVisible {
            // Foreshortened towards the limb.
            let width = 0.38 * radius * sqrt(max(0.05, 1 - spot.x * spot.x))
            let height = 0.2 * radius
            let x = spot.x * radius, y = -spot.y * polar
            disk.fill(Path(ellipseIn: CGRect(x: x - width / 2, y: y - height / 2, width: width, height: height)), with: .color(tone(redSpotColor)))
        }
    }
    // Shadows are drawn in the sky frame: the engine gives them as sky-plane offsets.
    for moon in view.moons {
        guard let shadow = moon.shadow else { continue }
        let at = skyPoint(centre, pixelsPerRadius, shadow.eastRadii, shadow.northRadii)
        let r = max(0.05 * radius, 4)
        context.fill(Path(ellipseIn: CGRect(x: at.x - r, y: at.y - r, width: 2 * r, height: 2 * r)), with: .color(.black.opacity(dim)))
    }
}

/// The moons' dots and labels; the labels are placed by the shared MoonLabelLayout so they don't
/// overlap each other, the dots or the shadows.
private func drawMoons(_ context: GraphicsContext, _ size: CGSize, _ view: AstroJupiterView, _ centre: CGPoint, _ pixelsPerRadius: Double) {
    let display = JupiterDisplay.shared
    let dot = max(4, 0.04 * pixelsPerRadius)
    let ring = 1.5
    let gap = 4.0
    let shadowDots = view.moons.compactMap { $0.shadow }.map { offset -> Dot in
        let at = skyPoint(centre, pixelsPerRadius, offset.eastRadii, offset.northRadii)
        return Dot(x: Float(at.x), y: Float(at.y), radius: Float(max(0.05 * pixelsPerRadius, 4)))
    }
    struct Measured {
        let moon: AstroJupiterMoon
        let at: CGPoint
        let visible: Bool
        let color: Color
        let name: String
        let label: GraphicsContext.ResolvedText
        let labelSize: CGSize
        let markers: [Shared.Edge: (GraphicsContext.ResolvedText, CGSize)]
    }
    let measured: [Measured] = view.moons.map { moon in
        let name = display.moonName(moon: moon.moon)
        let status = display.moonStatus(moon: moon)
        let label = switch status {
        case .visible: name
        case .behindJupiter: "\(name): behind Jupiter"
        case .eclipsed: "\(name): eclipsed"
        }
        let color: Color = status == .visible ? .white : Color(red: 1, green: 0xB0 / 255, blue: 0x66 / 255)
        let text = context.resolve(Text(label).font(.subheadline).foregroundColor(color))
        var markers: [Shared.Edge: (GraphicsContext.ResolvedText, CGSize)] = [:]
        for edge in [Shared.Edge.left, .right, .top, .bottom] {
            let marker = context.resolve(Text("\(edge.arrow) \(label)").font(.subheadline).foregroundColor(color))
            markers[edge] = (marker, marker.measure(in: size))
        }
        return Measured(moon: moon.moon, at: skyPoint(centre, pixelsPerRadius, moon.eastRadii, moon.northRadii),
                        visible: status == .visible, color: color, name: label, label: text, labelSize: text.measure(in: size), markers: markers)
    }
    let inputs = measured.map { m in
        MoonLabelInput(moon: m.moon, x: Float(m.at.x), y: Float(m.at.y), hasDot: m.visible, dotRadius: Float(dot + ring),
                       labelWidth: Float(m.labelSize.width), labelHeight: Float(m.labelSize.height),
                       markerSizes: m.markers.mapValues { MarkerSize(width: Float($0.1.width), height: Float($0.1.height)) })
    }
    let layout = MoonLabelLayout.shared.place(moons: inputs, shadows: shadowDots, viewWidth: Float(size.width), viewHeight: Float(size.height),
                                              centreX: Float(centre.x), centreY: Float(centre.y), gap: Float(gap))
    for m in measured where m.visible {
        // A dark ring keeps a moon visible against the pale disk.
        context.fill(Path(ellipseIn: CGRect(x: m.at.x - dot - ring, y: m.at.y - dot - ring, width: 2 * (dot + ring), height: 2 * (dot + ring))), with: .color(.black))
        context.fill(Path(ellipseIn: CGRect(x: m.at.x - dot, y: m.at.y - dot, width: 2 * dot, height: 2 * dot)), with: .color(.white))
    }
    let plate = Color.black.opacity(0.55)
    for placed in layout.labels {
        guard let m = measured.first(where: { $0.moon == placed.moon }) else { continue }
        if let leader = placed.leader {
            var path = Path()
            path.move(to: CGPoint(x: Double(leader.fromX), y: Double(leader.fromY)))
            path.addLine(to: CGPoint(x: Double(leader.toX), y: Double(leader.toY)))
            context.stroke(path, with: .color(.white.opacity(0.8)), lineWidth: 1)
        }
        let box = CGRect(x: Double(placed.box.left), y: Double(placed.box.top), width: Double(placed.box.width), height: Double(placed.box.height))
        context.fill(Path(box), with: .color(plate))
        context.draw(m.label, in: box)
    }
    for marker in layout.markers {
        guard let m = measured.first(where: { $0.moon == marker.moon }), let (text, _) = m.markers[marker.edge] else { continue }
        let box = CGRect(x: Double(marker.box.left), y: Double(marker.box.top), width: Double(marker.box.width), height: Double(marker.box.height))
        context.fill(Path(box), with: .color(plate))
        context.draw(text, in: box)
    }
}

private struct Conditions: View {
    let state: JupiterUiState

    var body: some View {
        VStack(alignment: .leading, spacing: 2) {
            if let altitude = state.jupiterAltitudeDegrees?.doubleValue {
                Text("Jupiter altitude \(Int(altitude.rounded()))°").font(.headline)
            }
            if state.isJupiterBelowHorizon { Text("Jupiter is below the horizon") }
            if state.isDaytime { Text("It is daytime: the Sun is up.") }
        }
    }
}

private func eventText(_ event: AstroJupiterEvent) -> String {
    let name = event.moon.map { JupiterDisplay.shared.moonName(moon: $0) } ?? ""
    switch event.kind {
    case .redSpotTransit: return "Great Red Spot crosses the central meridian"
    case .moonTransitStart: return "\(name) begins crossing Jupiter"
    case .moonTransitEnd: return "\(name) finishes crossing Jupiter"
    case .shadowTransitStart: return "\(name)'s shadow begins crossing Jupiter"
    case .shadowTransitEnd: return "\(name)'s shadow leaves Jupiter"
    case .occultationStart: return "\(name) goes behind Jupiter"
    case .occultationEnd: return "\(name) reappears from behind Jupiter"
    case .eclipseStart: return "\(name) enters Jupiter's shadow"
    case .eclipseEnd: return "\(name) leaves Jupiter's shadow"
    }
}
