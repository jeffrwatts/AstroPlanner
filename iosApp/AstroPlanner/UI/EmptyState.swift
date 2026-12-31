import SwiftUI

/// A screen with nothing in it yet: an optional symbol, a heading, a line on what the screen is
/// for, then the content (an example picture, the buttons that fill it). Scrolls, so large text
/// never pushes the buttons off the screen. Matches Android's EmptyState.
struct EmptyState<Content: View>: View {
    let title: String
    let message: String
    var systemImage: String?
    @ViewBuilder let content: Content

    var body: some View {
        GeometryReader { proxy in
            ScrollView {
                VStack(spacing: 14) {
                    if let systemImage {
                        Image(systemName: systemImage)
                            .font(.system(size: 48))
                            .foregroundStyle(SkyColors.accent)
                            .accessibilityHidden(true)
                    }
                    Text(title).font(.title2.weight(.semibold)).multilineTextAlignment(.center)
                    Text(message).font(.body).foregroundStyle(.secondary).multilineTextAlignment(.center)
                    content
                }
                .frame(maxWidth: 480)
                .padding(24)
                .frame(maxWidth: .infinity, minHeight: proxy.size.height)
            }
        }
    }
}

/// A full-width button for an empty screen: the main one filled, the others outlined.
struct EmptyStateButton: View {
    let title: String
    var prominent = false
    let action: () -> Void

    var body: some View {
        if prominent {
            Button(action: action) { label.foregroundStyle(SkyColors.onAccent) }.buttonStyle(.borderedProminent)
        } else {
            Button(action: action) { label }.buttonStyle(.bordered)
        }
    }

    private var label: some View {
        Text(title).font(.headline).frame(maxWidth: .infinity, minHeight: 44)
    }
}

/// A choice with a line under it saying what it opens, as Photometry's Add menu words it. VoiceOver
/// reads the title as the button's name and the line as its hint.
struct EmptyStateChoice: View {
    let title: String
    let detail: String
    var prominent = false
    let action: () -> Void

    var body: some View {
        Group {
            if prominent {
                Button(action: action) { label.foregroundStyle(SkyColors.onAccent) }.buttonStyle(.borderedProminent)
            } else {
                Button(action: action) { label }.buttonStyle(.bordered)
            }
        }
        // A rounded rectangle, not iOS 26's capsule: two-line labels would run into a capsule's ends.
        .buttonBorderShape(.roundedRectangle(radius: 16))
        .accessibilityLabel(title)
        .accessibilityHint(detail)
    }

    private var label: some View {
        VStack(alignment: .leading, spacing: 2) {
            Text(title).font(.headline)
            Text(detail).font(.subheadline)
        }
        .frame(maxWidth: .infinity, minHeight: 52, alignment: .leading)
        .multilineTextAlignment(.leading)
        .padding(.horizontal, 4)
    }
}

/// A framed example picture with a caption under it, read by VoiceOver as one description.
private struct ExampleFrame<Picture: View>: View {
    let caption: String
    let description: String
    @ViewBuilder let picture: Picture

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            picture
            Text(caption)
                .font(.subheadline)
                .fixedSize(horizontal: false, vertical: true)
                .frame(maxWidth: .infinity, alignment: .leading)
                .padding(.horizontal, 14)
                .padding(.vertical, 10)
                .background(SkyColors.accent.opacity(0.08))
        }
        .clipShape(RoundedRectangle(cornerRadius: 16))
        .overlay(RoundedRectangle(cornerRadius: 16).stroke(Color.white.opacity(0.2)))
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(description)
    }
}

/// A drawn example of the night chart a variable star's details show: its altitude through the
/// night with predicted maxima as blue dots, timed. A fixed picture, the same for everyone.
struct ExampleNightChart: View {
    let caption: String
    let description: String

    var body: some View {
        ExampleFrame(caption: caption, description: description) {
            Canvas { context, size in
                let left = 30.0, top = 4.0, bottom = size.height - 18
                func x(_ hour: Double) -> Double { left + (size.width - left) * (hour - 19) / 10 }
                func y(_ alt: Double) -> Double { top + (bottom - top) * (90 - min(90, max(-10, alt))) / 100 }
                func star(_ hour: Double) -> Double { abs(hour - 24.5) < 6.2 ? 72 * cos((hour - 24.5) / 6.2 * .pi / 2) : -8 }
                func moon(_ hour: Double) -> Double { abs(hour - 20.5) < 4.2 ? 40 * cos((hour - 20.5) / 4.2 * .pi / 2) : -8 }
                let label = Color.white.opacity(0.8)

                context.fill(Path(CGRect(x: left, y: y(0), width: size.width - left, height: bottom - y(0))), with: .color(.white.opacity(0.06)))
                for alt: Double in [0, 30, 60, 90] {
                    var line = Path()
                    line.move(to: CGPoint(x: left, y: y(alt)))
                    line.addLine(to: CGPoint(x: size.width, y: y(alt)))
                    context.stroke(line, with: .color(.white.opacity(alt == 0 ? 0.6 : 0.2)))
                    context.draw(Text("\(Int(alt))°").font(.system(size: 11)).foregroundColor(label), at: CGPoint(x: 0, y: y(alt)), anchor: .leading)
                }
                let hours: [(Double, String)] = [(19, "7 PM"), (21, "9 PM"), (23, "11 PM"), (25, "1 AM"), (27, "3 AM")]
                for (hour, text) in hours {
                    var line = Path()
                    line.move(to: CGPoint(x: x(hour), y: top))
                    line.addLine(to: CGPoint(x: x(hour), y: bottom))
                    context.stroke(line, with: .color(.white.opacity(0.12)))
                    context.draw(Text(text).font(.system(size: 11)).foregroundColor(label), at: CGPoint(x: max(left + 14, x(hour)), y: bottom + 10))
                }
                // Each track is drawn only while it is above the horizon.
                func track(_ alt: (Double) -> Double, _ color: Color, _ width: Double) {
                    var path = Path()
                    var drawing = false
                    for i in 0...100 {
                        let hour = 19 + Double(i) / 10
                        let up = alt(hour) >= 0
                        let point = CGPoint(x: x(hour), y: y(alt(hour)))
                        if up && drawing { path.addLine(to: point) } else if up { path.move(to: point) }
                        drawing = up
                    }
                    context.stroke(path, with: .color(color), lineWidth: width)
                }
                track(moon, SkyColors.moonTrack, 2)
                track(star, SkyColors.objectTrack, 3)
                let maxima: [(Double, String)] = [(21.7, "Max 9:42 PM"), (23.55, "Max 11:33 PM"), (25.4, "Max 1:24 AM")]
                for (i, (hour, text)) in maxima.enumerated() {
                    let dot = CGPoint(x: x(hour), y: y(star(hour)))
                    let labelY = bottom - (i == 1 ? 22 : 8)
                    var line = Path()
                    line.move(to: dot)
                    line.addLine(to: CGPoint(x: dot.x, y: labelY - 8))
                    context.stroke(line, with: .color(SkyColors.predictedEvent.opacity(0.6)), style: StrokeStyle(lineWidth: 1.5, dash: [2, 4]))
                    context.draw(Text(text).font(.system(size: 11)).foregroundColor(SkyColors.predictedEvent), at: CGPoint(x: dot.x, y: labelY))
                    context.fill(Path(ellipseIn: CGRect(x: dot.x - 5.5, y: dot.y - 5.5, width: 11, height: 11)), with: .color(.black))
                    context.fill(Path(ellipseIn: CGRect(x: dot.x - 4, y: dot.y - 4, width: 8, height: 8)), with: .color(SkyColors.predictedEvent))
                }
            }
            .aspectRatio(1.9, contentMode: .fit)
            .padding(EdgeInsets(top: 10, leading: 8, bottom: 4, trailing: 10))
        }
    }
}

/// A drawn example of the top of an object's page, with its bookmark button circled.
struct ExampleBookmark: View {
    let caption: String
    let description: String

    var body: some View {
        ExampleFrame(caption: caption, description: description) {
            // The top of an object's page as the app draws it, with the bookmark ringed and the rest dimmed.
            VStack(alignment: .leading, spacing: 0) {
                HStack(spacing: 8) {
                    Image(systemName: "chevron.left")
                        .font(.headline)
                        .frame(width: 40, height: 40)
                        .background(Circle().fill(Color.white.opacity(0.12)))
                    Text("Andromeda Galaxy").font(.headline).lineLimit(1).frame(maxWidth: .infinity)
                    Image(systemName: "bookmark")
                        .font(.title3)
                        .foregroundStyle(SkyColors.accent)
                        .frame(width: 40, height: 40)
                        .overlay(Circle().stroke(SkyColors.accent, lineWidth: 3))
                        .padding(5)
                        .overlay(Circle().stroke(SkyColors.accent.opacity(0.25), lineWidth: 6))
                }
                .padding(.horizontal, 10)
                .padding(.vertical, 6)
                VStack(alignment: .leading, spacing: 8) {
                    ExampleGalaxy().aspectRatio(2.4, contentMode: .fit)
                    Text("M 31 · Spiral Galaxy · Andromeda").font(.subheadline).lineLimit(1)
                    HStack(spacing: 8) {
                        ExampleChip(text: "Field of view")
                        ExampleChip(text: "AstroBin")
                    }
                }
                .padding(.horizontal, 14)
                .padding(.bottom, 12)
                .opacity(0.45)
            }
        }
    }
}

/// A dark picture of a tilted galaxy among a few stars, standing in for an object's photo.
private struct ExampleGalaxy: View {
    var body: some View {
        Canvas { context, size in
            context.fill(Path(CGRect(origin: .zero, size: size)), with: .color(Color(white: 0.07)))
            let stars: [(Double, Double)] = [(0.08, 0.2), (0.2, 0.75), (0.33, 0.35), (0.62, 0.15), (0.78, 0.8), (0.9, 0.3), (0.5, 0.9)]
            for (fx, fy) in stars {
                context.fill(Path(ellipseIn: CGRect(x: size.width * fx - 1.5, y: size.height * fy - 1.5, width: 3, height: 3)), with: .color(.white.opacity(0.7)))
            }
            var galaxy = context
            galaxy.translateBy(x: size.width / 2, y: size.height / 2)
            galaxy.rotate(by: .degrees(-35))
            let w = size.height * 1.1, h = size.height * 0.32
            galaxy.fill(Path(ellipseIn: CGRect(x: -w / 2, y: -h / 2, width: w, height: h)), with: .color(Color(red: 0.75, green: 0.71, blue: 0.65).opacity(0.35)))
            galaxy.fill(Path(ellipseIn: CGRect(x: -w / 5, y: -h / 4, width: w / 2.5, height: h / 2)), with: .color(Color(red: 0.91, green: 0.88, blue: 0.82).opacity(0.7)))
            galaxy.fill(Path(ellipseIn: CGRect(x: -h / 7, y: -h / 7, width: h / 3.5, height: h / 3.5)), with: .color(.white))
        }
    }
}

private struct ExampleChip: View {
    let text: String

    var body: some View {
        Text(text)
            .font(.subheadline)
            .foregroundStyle(SkyColors.accent)
            .padding(.horizontal, 12)
            .padding(.vertical, 6)
            .background(Capsule().fill(SkyColors.accent.opacity(0.18)))
    }
}
