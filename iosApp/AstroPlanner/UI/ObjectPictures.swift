import SwiftUI
import Shared

/// The drawn picture for an object without a photo, by kind and, for deep-sky objects, type.
func defaultPictureName(kind: SkyObjectKind?, deepSkyType: ObjectType?) -> String {
    switch kind {
    case .planet, .moon: return "TypePlanet"
    case .deepSky, .none:
        switch deepSkyType {
        case .galaxy: return "TypeGalaxy"
        case .nebula: return "TypeNebula"
        case .cluster: return "TypeCluster"
        case .variableStar: return "TypeVariableStar"
        case .standardField: return "TypeStarField"
        default: return "TypeStar"
        }
    }
}

/// A list thumbnail: the object's photo or survey picture when there is one, otherwise the drawn
/// picture for its type (also while it loads, or if it fails), and the current phase for the Moon.
/// Decorative: the row's text names the object.
struct ObjectThumbnail: View {
    let item: SkyObject
    let thumbnailUrl: String?
    let moonPhase: AstroMoonPhase?

    private static let moonScale: CGFloat = 0.85

    var body: some View {
        if item.kind == .moon, let moonPhase {
            // A filled disc looks bigger than a rounded square photo of the same size, so it is
            // drawn smaller inside the same slot; the row's layout is unchanged.
            MoonPhaseView(phase: moonPhase).scaleEffect(Self.moonScale)
        } else {
            let fallback = Image(defaultPictureName(kind: item.kind, deepSkyType: item.deepSkyType)).resizable().scaledToFill()
            RemoteImage(url: thumbnailUrl) { fallback }
                .clipShape(RoundedRectangle(cornerRadius: 8))
        }
    }
}

/// The Moon's phase as seen from the northern hemisphere: lit on the right while waxing, on the
/// left while waning. Decorative; the phase is also given in text beside it.
struct MoonPhaseView: View {
    let phase: AstroMoonPhase

    private static let lit = Color(red: 0xF0 / 255, green: 0xDF / 255, blue: 0xA0 / 255)
    private static let dark = Color(red: 0x1C / 255, green: 0x28 / 255, blue: 0x40 / 255)
    private static let rim = Color(red: 0x4A / 255, green: 0x58 / 255, blue: 0x70 / 255)

    var body: some View {
        Canvas { context, size in
            let r = min(size.width, size.height) / 2
            let center = CGPoint(x: size.width / 2, y: size.height / 2)
            let disc = Path(ellipseIn: CGRect(x: center.x - r, y: center.y - r, width: 2 * r, height: 2 * r))
            context.fill(disc, with: .color(Self.dark))
            context.stroke(disc, with: .color(Self.rim), lineWidth: 1)
            let f = min(max(phase.illuminatedFraction, 0), 1)
            guard f >= 0.02 else { return }
            // Half the disc on the lit side, closed by the terminator: an ellipse whose half-width
            // shrinks to zero at quarter phase. A crescent's terminator bulges toward the lit side.
            let halfWidth = r * abs(2 * f - 1)
            let litOnRight = phase.isWaxing
            var lit = Path()
            lit.move(to: CGPoint(x: center.x, y: center.y - r))
            lit.addArc(center: center, radius: r, startAngle: .degrees(-90), endAngle: .degrees(90), clockwise: !litOnRight)
            // A crescent's terminator bulges toward the lit side, a gibbous moon's away from it.
            let side: CGFloat = ((f < 0.5) == litOnRight) ? 1 : -1
            let steps = 32
            for i in 0...steps {
                let a = Double.pi / 2 - Double.pi * Double(i) / Double(steps) // bottom to top
                lit.addLine(to: CGPoint(x: center.x + side * halfWidth * cos(a), y: center.y + r * sin(a)))
            }
            lit.closeSubpath()
            context.fill(lit, with: .color(Self.lit))
        }
        .accessibilityHidden(true)
    }
}
