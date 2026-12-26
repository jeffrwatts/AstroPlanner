import Shared
import SwiftUI

/// The variable (blue, named) and its chart's comparison or standard stars (yellow, with the
/// chart's labels) circled where `place` puts them in the view (off-screen ones are skipped), upright.
/// Where stars crowd together (a field zoomed out) each circle shrinks to half the distance to its
/// nearest neighbour, and a label that finds no corner clear of the circles and other labels is
/// left out; zooming in brings them back. Labels have a dark shadow. Used by field of view and
/// the details picture; matches Android.
struct StarMarkers: View {
    let markers: [FieldMarker]
    /// Where a marker's star is in a view of the given size.
    let place: (FieldMarker, CGSize) -> CGPoint

    private static let comparison = Color(red: 1, green: 0xD7 / 255, blue: 0)
    private static let target = SkyColors.predictedEvent

    var body: some View {
        Canvas { context, size in
            let full: CGFloat = 12
            let margin = full * 4
            let shown: [(FieldMarker, CGPoint)] = markers.compactMap { marker in
                let c = place(marker, size)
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
