import Shared
import SwiftUI
import UIKit

/// A survey image under the active setup's camera frame (ADR 0018): drag to move, pinch to zoom,
/// twist to rotate, with save, reset, and the frame's centre and camera angle. Before any
/// equipment exists, a card offers to add it.
/// Gestures go to the shared ViewModel, which owns the framing; nothing here fetches.
///
/// An object with a saved framing opens on it; Save stores where the frame points and the
/// setup, without bookmarking the object, and Reset goes back to the default framing (ADR 0029).
struct FieldOfViewView: View {
    let objectId: String
    /// Opens the Equipment form; once saved, the new setup's frame shows here.
    var addEquipment: () -> Void = {}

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
                        Controls(state: state, framing: framing, viewModel: viewModel, addEquipment: addEquipment).padding(16)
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
        .overlay(alignment: .bottom) {
            if savedNotice {
                Text("Framing saved")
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

/// The image moved, turned and scaled by the framing, under the fixed frame, with the
/// N/E compass. The sky's grey level is measured once per image for the contrast slider.
private struct SkyView: View {
    let state: FieldOfViewUiState
    let image: SkyImage
    let framing: Framing
    let viewModel: FieldOfViewViewModel

    @State private var uiImage: UIImage?
    @State private var failed = false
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
                        .rotationEffect(.degrees(framing.rotationDegrees))
                        .offset(x: (center.first as? Double) ?? 0, y: (center.second as? Double) ?? 0)
                } else if failed {
                    Text(state.addToGetPicture
                         ? "Add it to Photometry to get its images and comparison stars."
                         : state.lookUpAgainForPicture
                         ? "No survey picture for this object yet. Look it up again in Add object to ask for one."
                         : "No picture for this field yet. Pictures usually arrive within a few minutes; it will appear here when ready.")
                        .multilineTextAlignment(.center).foregroundStyle(.white)
                        .padding(24)
                } else {
                    VStack(spacing: 12) {
                        ProgressView()
                        Text("Fetching the survey image…").multilineTextAlignment(.center).foregroundStyle(.white)
                    }
                }
                // The frame and star labels only make sense over the picture; without it they would
                // cover the loading or "no picture yet" text.
                if uiImage != nil, let setup = state.activeSetup {
                    Rectangle()
                        .stroke(SkyColors.accent, lineWidth: 2)
                        .frame(width: setup.fieldOfView.widthDegrees * scale, height: setup.fieldOfView.heightDegrees * scale)
                }
                if uiImage != nil && state.showMarkers && !state.markers.isEmpty {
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
        .task(id: "\(image.url)#\(noPictureComing)") { await load() }
    }

    /// ADR 0033: a picture not made yet is tried again with backoff while the view shows, unless
    /// it is made only once the target is added to Photometry.
    private var noPictureComing: Bool { state.addToGetPicture || state.lookUpAgainForPicture }

    private func load() async {
        guard let url = URL(string: image.url) else { return }
        var loaded = await ImageLoader.shared.image(url)
        if loaded == nil {
            failed = true
            if !noPictureComing { loaded = await ImageLoader.shared.imageWhenReady(url) }
        }
        guard !Task.isCancelled else { return }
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

/// The markers where the framing puts their sky, upright however the image is turned.
private struct Markers: View {
    let markers: [FieldMarker]
    let framing: Framing

    var body: some View {
        StarMarkers(markers: markers) { marker, size in
            let p = framing.screenPositionOf(offset: marker.offset, viewWidthPixels: Float(size.width))
            return CGPoint(x: size.width / 2 + ((p.first as? Double) ?? 0), y: size.height / 2 + ((p.second as? Double) ?? 0))
        }
    }
}

/// N and E arms at right angles in the top-left corner, turning and mirroring with the image.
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
    let addEquipment: () -> Void

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            if state.setups.isEmpty {
                // No frame to place yet: equipment first. Angle, Save and Reset wait for a frame.
                AddEquipmentCard(objectName: state.name, addEquipment: addEquipment)
                starLabels
            } else {
                Menu {
                    ForEach(state.setups, id: \.id) { setup in
                        Button(setup.name) { viewModel.selectSetup(setupId: setup.id) }
                    }
                } label: {
                    Text(state.activeSetup?.name ?? "").font(.headline)
                    Image(systemName: "chevron.up.chevron.down")
                }
                .buttonStyle(.bordered)
                if let fov = state.activeSetup?.fieldOfView {
                    Text("Frame \(NumbersKt.formatFieldSize(fov: fov)) · \(NumbersKt.formatPixelScale(fov: fov))″/px")
                }
                if let c = state.frameCenter {
                    Text("Centre RA \(CoordinatesKt.formatRightAscension(hours: c.rightAscensionHours)) · Dec \(CoordinatesKt.formatDeclination(degrees: c.declinationDegrees))")
                }
                Text("Camera angle \(Int(framing.cameraAngleDegrees.rounded()) % 360)° (from north through east)")
                // Save keeps where the frame points and its angle for this object; Reset goes back to the default.
                HStack {
                    Button("Save") { viewModel.save() }.buttonStyle(.borderedProminent)
                    Button("Reset") { viewModel.resetView() }.buttonStyle(.bordered)
                }
                starLabels
            }
            Text("Digitized Sky Survey image (STScI), CC BY-NC-SA 4.0. Full credits in Tools › Credits.")
                .font(.caption).foregroundStyle(.secondary)
        }
        .font(.body)
    }

    @ViewBuilder
    private var starLabels: some View {
        if !state.markers.isEmpty {
            Toggle("Star labels", isOn: Binding(get: { state.showMarkers }, set: { viewModel.showMarkers(show: $0) }))
                .toggleStyle(.button)
        }
    }
}

/// Before any equipment exists: what adding it gives, and the button that does.
private struct AddEquipmentCard: View {
    let objectName: String
    let addEquipment: () -> Void

    var body: some View {
        VStack(alignment: .leading, spacing: 10) {
            Text("See how it fits your camera").font(.title3.weight(.semibold))
            Text("Add your telescope and camera, and their frame appears on this picture, so you can see what fits in one shot.")
                .foregroundStyle(.secondary)
            EmptyStateButton(title: "Add equipment", prominent: true, action: addEquipment)
        }
        .padding(18)
        .background(SkyColors.accent.opacity(0.06), in: RoundedRectangle(cornerRadius: 16))
        .overlay(RoundedRectangle(cornerRadius: 16).stroke(Color.white.opacity(0.2)))
        .padding(.vertical, 8)
    }
}
