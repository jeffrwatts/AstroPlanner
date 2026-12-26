import Shared
import SwiftUI
import UIKit

/// A survey image under the active setup's camera frame (ADR 0018): drag to move, pinch to zoom,
/// twist to rotate, with flips, reset, contrast, and the frame's centre and camera angle.
/// Gestures go to the shared ViewModel, which owns the framing; nothing here fetches.
///
/// An object on My list with a framing opens on it; Save framing writes what is on screen to the
/// object's My list item, saving the object first if it is not on the list.
struct FieldOfViewView: View {
    let objectId: String

    @State private var scope = ScreenScope()
    @State private var state: FieldOfViewUiState?
    @State private var savedNotice = false

    var body: some View {
        let viewModel = scope.viewModels.fieldOfView(objectId: objectId)
        Group {
            if let state, let image = state.image, let framing = state.framing {
                ScrollView {
                    VStack(spacing: 0) {
                        SkyView(state: state, image: image, framing: framing, viewModel: viewModel)
                            .aspectRatio(1, contentMode: .fit)
                        Controls(state: state, framing: framing, viewModel: viewModel).padding(16)
                    }
                }
                .scrollDisabled(false)
            } else if state?.notFound == true {
                Text("This object is no longer in the catalog.").padding(16)
            } else {
                ProgressView()
            }
        }
        .navigationTitle(state?.name ?? "")
        .navigationBarTitleDisplayMode(.inline)
        .toolbar {
            if let state, state.framing != nil, state.image != nil {
                ToolbarItem(placement: .topBarTrailing) {
                    Button("Save framing") { viewModel.save() }
                }
            }
        }
        .overlay(alignment: .bottom) {
            if savedNotice {
                Text("Saved to My list")
                    .font(.body)
                    .padding(.horizontal, 16)
                    .padding(.vertical, 12)
                    .background(.regularMaterial, in: RoundedRectangle(cornerRadius: 12))
                    .padding(16)
                    .transition(.move(edge: .bottom).combined(with: .opacity))
                    .task {
                        try? await Task.sleep(for: .seconds(3))
                        savedNotice = false
                    }
            }
        }
        .animation(.default, value: savedNotice)
        .task {
            for await uiState in viewModel.uiState {
                state = uiState
                if uiState.justSaved {
                    viewModel.savedShown()
                    savedNotice = true
                }
            }
        }
    }
}

/// The image moved, turned, flipped and scaled by the framing, under the fixed frame, with the
/// N/E compass. The sky's grey level is measured once per image for the contrast slider.
private struct SkyView: View {
    let state: FieldOfViewUiState
    let image: SkyImage
    let framing: Framing
    let viewModel: FieldOfViewViewModel

    @State private var uiImage: UIImage?
    @State private var failed = false
    @State private var attempt = 0
    @State private var background: Double?
    @State private var lastDrag: CGSize = .zero
    @State private var lastZoom: CGFloat = 1
    @State private var lastTurn: Angle = .zero

    var body: some View {
        GeometryReader { geometry in
            let width = geometry.size.width
            let scale = framing.pixelsPerDegree(viewWidthPixels: Float(width))
            let side = image.sizeDegrees * scale
            let center = framing.imageCenterOnScreen(viewWidthPixels: Float(width))
            ZStack {
                Color.black
                if let uiImage {
                    let mapping = FieldContrast.shared.mapping(background: background.map { KotlinDouble(value: $0) }, contrast: Double(state.contrast))
                    Image(uiImage: uiImage)
                        .resizable()
                        .frame(width: side, height: side)
                        // out = in × gain + offset: contrast scales about 0.5, brightness then shifts.
                        .contrast(mapping.gain)
                        .brightness(mapping.offset + 0.5 * mapping.gain - 0.5)
                        .scaleEffect(x: framing.flipHorizontal ? -1 : 1, y: framing.flipVertical ? -1 : 1)
                        .rotationEffect(.degrees(framing.rotationDegrees))
                        .offset(x: (center.first as? Double) ?? 0, y: (center.second as? Double) ?? 0)
                } else if failed {
                    VStack(spacing: 12) {
                        Text("The survey image could not be fetched. SkyView is sometimes slow or unavailable.")
                            .multilineTextAlignment(.center).foregroundStyle(.white)
                        Button("Retry") { failed = false; attempt += 1 }.buttonStyle(.borderedProminent)
                    }
                    .padding(24)
                } else {
                    VStack(spacing: 12) {
                        ProgressView()
                        Text("Fetching the survey image…\nThis can take 10–20 seconds.").multilineTextAlignment(.center).foregroundStyle(.white)
                    }
                }
                if let setup = state.activeSetup {
                    Rectangle()
                        .stroke(SkyColors.accent, lineWidth: 2)
                        .frame(width: setup.fieldOfView.widthDegrees * scale, height: setup.fieldOfView.heightDegrees * scale)
                }
                if state.showMarkers && !state.markers.isEmpty {
                    Markers(markers: state.markers, framing: framing)
                }
                Compass(framing: framing)
            }
            .frame(width: width, height: geometry.size.height)
            .clipped()
            .contentShape(Rectangle())
            .gesture(gestures(width: width))
            .accessibilityElement()
            .accessibilityLabel("Survey image of \(state.name) under the \(state.activeSetup?.name ?? "") camera frame. Drag to move, pinch to zoom, twist to rotate.")
        }
        .task(id: "\(image.url)#\(attempt)") { await load() }
    }

    private func load() async {
        guard let url = URL(string: image.url) else { return }
        let loaded = await ImageLoader.shared.image(url, fallback: image.fallbackUrl.flatMap(URL.init(string:)))
        uiImage = loaded
        failed = loaded == nil
        if let loaded {
            background = await Task.detached(priority: .utility) { skyBackground(loaded) }.value
        }
    }

    /// Pan, pinch and twist at once, each reported as the change since the last update.
    private func gestures(width: CGFloat) -> some Gesture {
        let drag = DragGesture(minimumDistance: 0)
            .onChanged { value in
                let dx = value.translation.width - lastDrag.width
                let dy = value.translation.height - lastDrag.height
                lastDrag = value.translation
                viewModel.onGesture(panX: Float(dx), panY: Float(dy), zoom: 1, rotationDegrees: 0, viewWidthPixels: Float(width))
            }
            .onEnded { _ in lastDrag = .zero }
        let pinch = MagnifyGesture()
            .onChanged { value in
                let factor = value.magnification / lastZoom
                lastZoom = value.magnification
                viewModel.onGesture(panX: 0, panY: 0, zoom: Float(factor), rotationDegrees: 0, viewWidthPixels: Float(width))
            }
            .onEnded { _ in lastZoom = 1 }
        let twist = RotateGesture()
            .onChanged { value in
                let delta = value.rotation - lastTurn
                lastTurn = value.rotation
                viewModel.onGesture(panX: 0, panY: 0, zoom: 1, rotationDegrees: Float(delta.degrees), viewWidthPixels: Float(width))
            }
            .onEnded { _ in lastTurn = .zero }
        return drag.simultaneously(with: pinch.simultaneously(with: twist))
    }
}

/// The sky's grey level (0–255): the commonest mean grey in a 256-pixel copy (the shared rule).
nonisolated private func skyBackground(_ image: UIImage) -> Double? {
    let side = 256
    guard let cgImage = image.cgImage,
          let context = CGContext(data: nil, width: side, height: side, bitsPerComponent: 8, bytesPerRow: side * 4,
                                  space: CGColorSpaceCreateDeviceRGB(), bitmapInfo: CGImageAlphaInfo.noneSkipLast.rawValue) else { return nil }
    context.draw(cgImage, in: CGRect(x: 0, y: 0, width: side, height: side))
    guard let data = context.data else { return nil }
    let pixels = data.bindMemory(to: UInt8.self, capacity: side * side * 4)
    var histogram = [Int](repeating: 0, count: 256)
    for i in 0..<(side * side) {
        let grey = (Int(pixels[4 * i]) + Int(pixels[4 * i + 1]) + Int(pixels[4 * i + 2])) / 3
        histogram[grey] += 1
    }
    return FieldContrast.shared.backgroundLevel(histogram: histogram.map { KotlinInt(value: Int32($0)) })?.doubleValue
}

/// N and E arms at right angles in the top-left corner, turning and mirroring with the image.
/// The variable (blue, named) and its chart's comparison or standard stars (yellow, with the
/// chart's labels) circled where they are on the image, upright however it is turned or flipped.
/// Where stars crowd together (a field zoomed out) each circle shrinks to half the distance to its
/// nearest neighbour, and a label that finds no corner clear of the circles and other labels is
/// left out; zooming in brings them back. Labels have a dark shadow. Matches Android.
private struct Markers: View {
    let markers: [FieldMarker]
    let framing: Framing

    private static let comparison = Color(red: 1, green: 0xD7 / 255, blue: 0)
    private static let target = Color(red: 0x7F / 255, green: 0xD4 / 255, blue: 1)

    var body: some View {
        Canvas { context, size in
            let full: CGFloat = 12
            let margin = full * 4
            let shown: [(FieldMarker, CGPoint)] = markers.compactMap { marker in
                let p = framing.screenPositionOf(offset: marker.offset, viewWidthPixels: Float(size.width))
                let c = CGPoint(x: size.width / 2 + ((p.first as? Double) ?? 0), y: size.height / 2 + ((p.second as? Double) ?? 0))
                guard c.x > -margin, c.x < size.width + margin, c.y > -margin, c.y < size.height + margin else { return nil }
                return (marker, c)
            }
            let radii: [CGFloat] = shown.map { marker, c in
                let nearest = shown.map { _, o in o == c ? CGFloat.greatestFiniteMagnitude : hypot(o.x - c.x, o.y - c.y) }.min() ?? .greatestFiniteMagnitude
                let base = marker.kind == .target ? full * 1.3 : full
                return min(max(nearest / 2, 4), base)
            }
            for (i, (marker, c)) in shown.enumerated() {
                let r = radii[i]
                let circle = Path(ellipseIn: CGRect(x: c.x - r, y: c.y - r, width: 2 * r, height: 2 * r))
                context.stroke(circle, with: .color(.black.opacity(0.6)), lineWidth: 5)
                context.stroke(circle, with: .color(marker.kind == .target ? Self.target : Self.comparison), lineWidth: 2)
            }
            var taken: [CGRect] = shown.enumerated().map { i, item in
                CGRect(x: item.1.x - radii[i], y: item.1.y - radii[i], width: 2 * radii[i], height: 2 * radii[i])
            }
            // The variable's label is placed first, so it gets the best spot.
            let order = shown.indices.sorted { a, b in shown[a].0.kind == .target && shown[b].0.kind != .target }
            var shadowed = context
            shadowed.addFilter(.shadow(color: .black, radius: 3))
            for i in order {
                let (marker, c) = shown[i]
                let text = context.resolve(Text(marker.label).font(.system(size: 16, weight: .bold))
                    .foregroundColor(marker.kind == .target ? Self.target : Self.comparison))
                let textSize = text.measure(in: size)
                let near = radii[i] * 0.75
                // Upper right, upper left, lower right, lower left: the first clear of every circle and label.
                let spots = [
                    CGPoint(x: c.x + near, y: c.y - near - textSize.height),
                    CGPoint(x: c.x - near - textSize.width, y: c.y - near - textSize.height),
                    CGPoint(x: c.x + near, y: c.y + near),
                    CGPoint(x: c.x - near - textSize.width, y: c.y + near),
                ].map { CGRect(origin: $0, size: textSize) }
                guard let spot = spots.first(where: { candidate in
                    !taken.enumerated().contains { j, r in j != i && r.intersects(candidate) }
                }) else { continue }
                taken.append(spot)
                shadowed.draw(text, in: spot)
            }
        }
        .allowsHitTesting(false)
        .accessibilityHidden(true)
    }
}

private struct Compass: View {
    let framing: Framing

    var body: some View {
        Canvas { context, _ in
            let arm: CGFloat = 36
            let origin = CGPoint(x: 24 + arm, y: 24 + arm)
            for (label, direction) in [("N", framing.northOnScreen), ("E", framing.eastOnScreen)] {
                let dx = (direction.first as? Double) ?? 0
                let dy = (direction.second as? Double) ?? 0
                var line = Path()
                line.move(to: origin)
                line.addLine(to: CGPoint(x: origin.x + dx * arm, y: origin.y + dy * arm))
                context.stroke(line, with: .color(SkyColors.setting), lineWidth: 2)
                context.draw(Text(label).font(.headline.bold()).foregroundColor(SkyColors.setting),
                             at: CGPoint(x: origin.x + dx * (arm + 12), y: origin.y + dy * (arm + 12)))
            }
        }
        .allowsHitTesting(false)
        .accessibilityHidden(true)
    }
}

private struct Controls: View {
    let state: FieldOfViewUiState
    let framing: Framing
    let viewModel: FieldOfViewViewModel

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            Menu {
                ForEach(state.setups, id: \.id) { setup in
                    Button(setup.name) { viewModel.selectSetup(setupId: setup.id) }
                }
            } label: {
                Text(state.activeSetup?.name ?? "No equipment setup").font(.headline)
                Image(systemName: "chevron.up.chevron.down")
            }
            .buttonStyle(.bordered)
            .disabled(state.setups.isEmpty)
            if let fov = state.activeSetup?.fieldOfView {
                Text("Frame \(NumbersKt.formatFieldSize(fov: fov)) · \(NumbersKt.formatPixelScale(fov: fov))″/px")
            }
            if let c = state.frameCenter {
                Text("Centre RA \(CoordinatesKt.formatRightAscension(hours: c.rightAscensionHours)) · Dec \(CoordinatesKt.formatDeclination(degrees: c.declinationDegrees))")
            }
            Text("Camera angle \(Int(framing.cameraAngleDegrees.rounded()) % 360)° (from north through east)")
            HStack {
                Toggle("Flip left–right", isOn: Binding(get: { framing.flipHorizontal }, set: { _ in viewModel.flipHorizontal() }))
                    .toggleStyle(.button)
                Toggle("Flip top–bottom", isOn: Binding(get: { framing.flipVertical }, set: { _ in viewModel.flipVertical() }))
                    .toggleStyle(.button)
                Button("Reset") { viewModel.resetView() }.buttonStyle(.bordered)
            }
            if !state.markers.isEmpty {
                Toggle("Star labels", isOn: Binding(get: { state.showMarkers }, set: { viewModel.showMarkers(show: $0) }))
                    .toggleStyle(.button)
            }
            Text("Contrast").font(.subheadline.weight(.semibold))
            Slider(value: Binding(get: { Double(state.contrast) }, set: { viewModel.setContrast(contrast: Float($0)) }), in: 0...1)
            Text("Digitized Sky Survey image (STScI), CC BY-NC-SA 4.0. Full credits in Settings.")
                .font(.caption).foregroundStyle(.secondary)
        }
        .font(.body)
    }
}
