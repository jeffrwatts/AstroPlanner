import Shared
import SwiftUI
import UIKit

/// Rough polar alignment with the phone's sensors (ADR 0017): Point north aims the phone along
/// the mount's axis at the celestial pole, over the camera picture; Polaris clock shows where
/// Polaris sits around the pole for a polar scope. Matches Android over the shared ViewModel.
struct PolarAlignmentView: View {
    let openSettings: () -> Void

    @State private var scope = ScreenScope()
    @State private var state: PolarAlignmentUiState?
    @State private var cameraGranted = CameraPreview.authorized

    var body: some View {
        let viewModel = scope.viewModels.polarAlignment()
        VStack(spacing: 0) {
            Picker("Mode", selection: Binding(get: { state?.tab ?? .point }, set: { viewModel.selectTab(newTab: $0) })) {
                Text("Point north").tag(AlignmentTab.point)
                Text("Polaris clock").tag(AlignmentTab.polarisClock)
            }
            .pickerStyle(.segmented)
            .padding(.horizontal, 16)
            .padding(.vertical, 8)
            if let state {
                switch state.tab {
                case .point: PointTab(state: state, cameraGranted: cameraGranted, openSettings: openSettings)
                case .polarisClock: PolarisClockTab(state: state, viewModel: viewModel, openSettings: openSettings)
                }
            }
            Spacer(minLength: 0)
        }
        .navigationTitle("Polar alignment")
        .navigationBarTitleDisplayMode(.inline)
        .toolbar {
            ToolbarItem(placement: .topBarTrailing) {
                Button(action: openSettings) { Image(systemName: "gearshape") }
                    .accessibilityLabel("Settings")
            }
        }
        .sensoryFeedback(.success, trigger: state?.onTarget == true) { _, onTarget in onTarget }
        // Alignment takes minutes with hands on the mount; the screen should not lock.
        .onAppear { UIApplication.shared.isIdleTimerDisabled = true }
        .onDisappear { UIApplication.shared.isIdleTimerDisabled = false }
        .task {
            for await uiState in viewModel.uiState {
                state = uiState
            }
        }
        // Ask once, when the camera is first wanted; the guide works without it.
        .task(id: state?.tab == .point) {
            if state?.tab == .point, !cameraGranted { cameraGranted = await CameraPreview.requestAccess() }
        }
    }
}

private let guideRed = Color(red: 1, green: 0x52 / 255, blue: 0x52 / 255)
private let onTargetGreen = Color(red: 0x69 / 255, green: 0xF0 / 255, blue: 0xAE / 255)
private let polarisYellow = Color(red: 1, green: 0xE0 / 255, blue: 0x82 / 255)

/// Degrees across the viewfinder without the camera: enough to see the pole from a rough start.
private let viewDegrees = 40.0
/// Heading error beyond which the compass is worth recalibrating.
private let poorHeadingDegrees = 10.0

private struct PointTab: View {
    let state: PolarAlignmentUiState
    let cameraGranted: Bool
    let openSettings: () -> Void

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 6) {
                Viewfinder(state: state, showCamera: cameraGranted)
                    .aspectRatio(1, contentMode: .fit)
                VStack(alignment: .leading, spacing: 6) {
                    Guidance(state: state, openSettings: openSettings)
                    Readouts(state: state)
                    Group {
                        if !cameraGranted { Text("The camera is off (no permission); the guide still works.") }
                        Text("Hold the phone so the camera looks along the mount's polar axis, then adjust the mount until the pole is centred.")
                        Text("Steel mounts and tripods disturb the compass, so expect a few degrees of error. Finish with your mount's or capture software's polar alignment.")
                    }
                    .font(.subheadline)
                    .foregroundStyle(.secondary)
                }
                .padding(.horizontal, 16)
                .padding(.vertical, 10)
            }
        }
    }
}

/// The crosshair where the phone points and the pole, on altitude and azimuth rulers; a pole
/// outside the view is an arrow at the edge.
private struct Viewfinder: View {
    let state: PolarAlignmentUiState
    let showCamera: Bool

    var body: some View {
        let span = showCamera ? (CameraPreview.widthDegrees() ?? viewDegrees) : viewDegrees
        let color = state.onTarget ? onTargetGreen : guideRed
        ZStack {
            Color.black
            if showCamera { CameraPreview() }
            Canvas { context, size in
                guard let pointing = state.pointing else { return }
                let here = Shared.HorizontalDirection(altitudeDegrees: pointing.altitudeDegrees, azimuthDegrees: pointing.azimuthDegrees)
                let projection = Projection(width: size.width, spanDegrees: span)
                drawRulers(context, size, here, projection, color)
                if let polaris = state.polaris { drawMarker(context, size, here, polaris, projection, polarisYellow, "Polaris", ring: false) }
                if let pole = state.pole { drawMarker(context, size, here, pole, projection, color, "Pole", ring: true) }
            }
        }
        .clipped()
        .accessibilityElement()
        .accessibilityLabel("Alignment guide: crosshair where the phone points, the celestial pole and Polaris marked on altitude and azimuth rulers.")
    }
}

/// Angles from the crosshair to points, as a lens maps them (gnomonic).
private struct Projection {
    let focal: Double
    let halfSpan: Double

    init(width: Double, spanDegrees: Double) {
        focal = width / 2 / tan(spanDegrees / 2 * .pi / 180)
        halfSpan = spanDegrees / 2
    }

    func points(_ degrees: Double) -> Double { focal * tan(min(max(degrees, -80), 80) * .pi / 180) }
}

private func drawRulers(_ context: GraphicsContext, _ size: CGSize, _ here: Shared.HorizontalDirection, _ projection: Projection, _ color: Color) {
    let cx = size.width / 2, cy = size.height / 2
    func line(_ a: CGPoint, _ b: CGPoint) {
        var path = Path(); path.move(to: a); path.addLine(to: b)
        context.stroke(path, with: .color(color), lineWidth: 2)
    }
    line(CGPoint(x: 0, y: cy), CGPoint(x: size.width, y: cy))
    line(CGPoint(x: cx, y: 0), CGPoint(x: cx, y: size.height))
    var az = (ceil((here.azimuthDegrees - projection.halfSpan) / 5) * 5)
    while az <= here.azimuthDegrees + projection.halfSpan {
        let x = cx + projection.points(az - here.azimuthDegrees)
        let major = Int(az.rounded()) % 10 == 0
        let tick: Double = major ? 14 : 7
        line(CGPoint(x: x, y: cy - tick), CGPoint(x: x, y: cy + tick))
        if major {
            let label = ((Int(az.rounded()) % 360) + 360) % 360
            context.draw(Text("\(label)°").font(.footnote).foregroundColor(.white), at: CGPoint(x: x, y: cy + tick + 10))
        }
        az += 5
    }
    var alt = ceil((here.altitudeDegrees - projection.halfSpan) / 5) * 5
    while alt <= here.altitudeDegrees + projection.halfSpan {
        if (-90...90).contains(alt) {
            let y = cy - projection.points(alt - here.altitudeDegrees)
            let major = Int(alt.rounded()) % 10 == 0
            let tick: Double = major ? 14 : 7
            line(CGPoint(x: cx - tick, y: y), CGPoint(x: cx + tick, y: y))
            if major && abs(alt - here.altitudeDegrees) > 1.5 {
                context.draw(Text("\(Int(alt.rounded()))°").font(.footnote).foregroundColor(.white), at: CGPoint(x: cx + tick + 6, y: y), anchor: .leading)
            }
        }
        alt += 5
    }
}

/// A target at its offset from the crosshair: right for east, up for higher, azimuth scaled by
/// cos(altitude) so distances on screen are true angles on the sky.
private func drawMarker(_ context: GraphicsContext, _ size: CGSize, _ here: Shared.HorizontalDirection, _ target: Shared.HorizontalDirection,
                        _ projection: Projection, _ color: Color, _ label: String, ring: Bool) {
    let correction = PointingMath.shared.correction(from: here, to: target)
    let dx = projection.points(correction.turnDegrees * cos(here.altitudeDegrees * .pi / 180))
    let dy = -projection.points(correction.raiseDegrees)
    let center = CGPoint(x: size.width / 2, y: size.height / 2)
    let margin = 28.0
    let text = Text(label).font(.subheadline.bold()).foregroundColor(color)
    if abs(dx) < size.width / 2 - margin && abs(dy) < size.height / 2 - margin {
        let at = CGPoint(x: center.x + dx, y: center.y + dy)
        if ring {
            context.stroke(Path(ellipseIn: CGRect(x: at.x - 16, y: at.y - 16, width: 32, height: 32)), with: .color(color), lineWidth: 3)
            // The pole's label to the lower left, Polaris's to the upper right, so they never overlap.
            context.draw(text, at: CGPoint(x: at.x - 20, y: at.y + 20), anchor: .topTrailing)
        } else {
            context.fill(Path(ellipseIn: CGRect(x: at.x - 5, y: at.y - 5, width: 10, height: 10)), with: .color(color))
            context.draw(text, at: CGPoint(x: at.x + 20, y: at.y - 20), anchor: .bottomLeading)
        }
    } else if ring {
        let angle = atan2(dy, dx)
        let reach = min((size.width / 2 - margin) / abs(cos(angle)), (size.height / 2 - margin) / abs(sin(angle)))
        let tip = CGPoint(x: center.x + cos(angle) * reach, y: center.y + sin(angle) * reach)
        let back = 22.0, wing = 12.0
        let base = CGPoint(x: tip.x - cos(angle) * back, y: tip.y - sin(angle) * back)
        let normal = CGPoint(x: -sin(angle) * wing, y: cos(angle) * wing)
        var path = Path()
        path.move(to: CGPoint(x: base.x + normal.x, y: base.y + normal.y)); path.addLine(to: tip)
        path.addLine(to: CGPoint(x: base.x - normal.x, y: base.y - normal.y))
        path.move(to: tip); path.addLine(to: CGPoint(x: tip.x - cos(angle) * back * 2, y: tip.y - sin(angle) * back * 2))
        context.stroke(path, with: .color(color), lineWidth: 4)
        let distance = Int(hypot(correction.turnDegrees, correction.raiseDegrees).rounded())
        context.draw(Text("\(label) \(distance)°").font(.subheadline.bold()).foregroundColor(color),
                     at: CGPoint(x: tip.x - cos(angle) * (back * 2 + 24), y: tip.y - sin(angle) * (back * 2 + 24)))
    }
}

private struct Guidance: View {
    let state: PolarAlignmentUiState
    let openSettings: () -> Void

    var body: some View {
        if state.sensorUnavailable {
            Text("This phone has no orientation sensor.").font(.title3)
        } else if state.needsLocation {
            NeedsLocation(openSettings: openSettings)
        } else if state.onTarget {
            Text("On the pole ✓").font(.title.bold()).foregroundStyle(onTargetGreen)
        } else if let c = state.correction {
            let turn = whole(abs(c.turnDegrees))
            let raise = whole(abs(c.raiseDegrees))
            VStack(alignment: .leading) {
                Text(turn == 0 ? "Azimuth on the pole" : c.turnDegrees > 0 ? "Turn right \(turn)°" : "Turn left \(turn)°")
                Text(raise == 0 ? "Altitude on the pole" : c.raiseDegrees > 0 ? "Raise \(raise)°" : "Lower \(raise)°")
            }
            .font(.title.weight(.semibold))
        }
    }
}

private struct NeedsLocation: View {
    let openSettings: () -> Void

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            Text("Choose a site or use the device location to find the pole.").font(.title3)
            Button("Open settings", action: openSettings).buttonStyle(.bordered)
        }
    }
}

private struct Readouts: View {
    let state: PolarAlignmentUiState

    var body: some View {
        VStack(alignment: .leading, spacing: 4) {
            if let p = state.pointing {
                Text("Pointing: alt \(decimal(p.altitudeDegrees, 1))° · az \(decimal(p.azimuthDegrees, 1))°")
            }
            if let pole = state.pole {
                Text("Celestial pole: alt \(decimal(pole.altitudeDegrees, 1))° · az \(decimal(pole.azimuthDegrees, 0))°")
            }
            if let polaris = state.polaris {
                Text("Polaris: alt \(decimal(polaris.altitudeDegrees, 1))° · az \(decimal(polaris.azimuthDegrees, 1))°")
            }
            if let p = state.pointing {
                let accuracy = p.headingAccuracyDegrees.flatMap { $0.doubleValue >= 0.5 ? "Compass ±\(Int($0.doubleValue.rounded()))°" : nil }
                let declination = "magnetic declination \(NumbersKt.formatDecimal(value: p.magneticDeclinationDegrees, places: 1, showPlus: true))° applied"
                Text([accuracy, declination].compactMap { $0 }.joined(separator: " · "))
                let poor = p.reliability.ordinal <= SensorReliability.low.ordinal || (p.headingAccuracyDegrees?.doubleValue ?? 0) > poorHeadingDegrees
                if poor {
                    Text("The compass needs calibrating: move the phone in a figure-8 a few times.")
                        .font(.headline).foregroundStyle(.red)
                }
            }
        }
        .font(.body)
    }
}

/// Polaris's place around the pole as a clock face, for a polar scope or finder reticle.
private struct PolarisClockTab: View {
    let state: PolarAlignmentUiState
    let viewModel: PolarAlignmentViewModel
    let openSettings: () -> Void

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 8) {
                if state.needsLocation {
                    NeedsLocation(openSettings: openSettings)
                } else if state.isSouthern || state.clock == nil || state.polarisPosition == nil {
                    Text("Polaris is not visible from the southern hemisphere.").font(.title3)
                } else if let clock = state.clock, let position = state.polarisPosition {
                    Text("Polaris at \(clock.label)").font(.largeTitle.bold())
                    ClockFace(clock: clock)
                        .frame(maxWidth: 420)
                        .aspectRatio(1, contentMode: .fit)
                        .frame(maxWidth: .infinity)
                    let hours = Int(position.hourAngleHours)
                    let minutes = Int((position.hourAngleHours - Double(hours)) * 60)
                    Text("Hour angle \(hours)h \(String(format: "%02d", minutes))m")
                    Text("\(decimal(position.distanceFromPoleDegrees, 2))° from the pole")
                    if let time = state.time {
                        Text("For \(SkyClock(zoneId: state.timeZoneId ?? TimeZone.current.identifier).format(time.date, "h:mm:ss a")) at the site")
                    }
                    HStack {
                        Toggle("Flip left–right", isOn: Binding(get: { state.flipHorizontal }, set: { _ in viewModel.flipHorizontal() }))
                            .toggleStyle(.button)
                        Toggle("Flip top–bottom", isOn: Binding(get: { state.flipVertical }, set: { _ in viewModel.flipVertical() }))
                            .toggleStyle(.button)
                    }
                    Text("Straight-through finders and polar scopes show the sky upside down: choose both flips. A star diagonal mirrors it: choose one.")
                        .font(.subheadline).foregroundStyle(.secondary)
                }
            }
            .font(.body)
            .padding(16)
        }
    }
}

/// A 12-hour dial with the pole at its centre and Polaris on the ring.
private struct ClockFace: View {
    let clock: ClockPosition

    var body: some View {
        Canvas { context, size in
            let center = CGPoint(x: size.width / 2, y: size.height / 2)
            let radius = min(size.width, size.height) / 2 * 0.72
            func onDial(_ hours: Double, _ r: Double) -> CGPoint {
                let angle = hours / 12 * 2 * .pi
                return CGPoint(x: center.x + sin(angle) * r, y: center.y - cos(angle) * r)
            }
            func line(_ a: CGPoint, _ b: CGPoint, _ color: Color, _ width: Double) {
                var p = Path(); p.move(to: a); p.addLine(to: b)
                context.stroke(p, with: .color(color), lineWidth: width)
            }
            context.stroke(Path(ellipseIn: CGRect(x: center.x - radius, y: center.y - radius, width: radius * 2, height: radius * 2)),
                           with: .color(.white.opacity(0.5)), lineWidth: 2)
            for i in 0..<48 {
                let hourMark = i % 4 == 0
                line(onDial(Double(i) / 4, radius * (hourMark ? 0.86 : 0.93)), onDial(Double(i) / 4, radius),
                     .white.opacity(hourMark ? 0.9 : 0.4), hourMark ? 3 : 1.5)
            }
            for hour in [12, 3, 6, 9] {
                context.draw(Text("\(hour)").font(.title2.bold()).foregroundColor(.white), at: onDial(Double(hour), radius * 1.18))
            }
            line(CGPoint(x: center.x - 8, y: center.y), CGPoint(x: center.x + 8, y: center.y), .white, 2)
            line(CGPoint(x: center.x, y: center.y - 8), CGPoint(x: center.x, y: center.y + 8), .white, 2)
            let star = onDial(clock.hours, radius)
            let dot = Color(red: 1, green: 0xB7 / 255, blue: 0x4D / 255)
            line(center, star, dot.opacity(0.6), 2)
            context.fill(Path(ellipseIn: CGRect(x: star.x - 11, y: star.y - 11, width: 22, height: 22)), with: .color(dot))
        }
        .accessibilityLabel("Clock face with the celestial pole at the centre and Polaris at \(clock.label)")
    }
}

private func decimal(_ value: Double, _ places: Int32) -> String {
    NumbersKt.formatDecimal(value: value, places: places, showPlus: false)
}

/// Rounds for display; a non-finite value shows as 0 instead of trapping.
private func whole(_ value: Double) -> Int { value.isFinite ? Int(value.rounded()) : 0 }
