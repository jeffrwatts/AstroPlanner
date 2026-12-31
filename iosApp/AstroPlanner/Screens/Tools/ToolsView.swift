import Shared
import SwiftUI

/// The Tools tab: polar alignment as the large first tile, sites and equipment side by side, then
/// Your data (back up and restore) and the About rows; the same as Android's Tools screen. Nothing
/// here holds state.
struct ToolsView: View {
    let open: (Route) -> Void

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 12) {
                ToolTile(systemImage: "safari", title: "Polar alignment",
                         hint: "Find the pole with the phone's camera and compass", prominent: true) {
                    open(.polarAlignment)
                }
                // Side by side; at large text sizes each tile grows taller rather than cutting its text.
                HStack(alignment: .top, spacing: 12) {
                    ToolTile(systemImage: "mappin.and.ellipse", title: "Sites", hint: "Where you observe") { open(.sites) }
                    ToolTile(systemImage: "camera.aperture", title: "Equipment", hint: "Telescopes and cameras") { open(.equipment()) }
                }
                .fixedSize(horizontal: false, vertical: true)

                Text("Your data").font(.title3.bold()).padding(.top, 12)
                NavigationRow(title: "Back up and restore") { open(.backup) }
                Divider()
                Text("About").font(.title3.bold()).padding(.top, 12)
                NavigationRow(title: "Send feedback") { open(.feedback) }
                Divider()
                NavigationRow(title: "Credits") { open(.credits) }
                Divider()
                NavigationRow(title: "Privacy policy") {
                    if let url = URL(string: CreditsKt.PRIVACY_POLICY_URL) { openURL(url) }
                }
                Divider()
                HStack {
                    Text("Version").font(.headline)
                    Spacer()
                    Text(appVersion)
                }
                .frame(minHeight: 44)
            }
            .padding(16)
        }
        .navigationTitle("Tools")
    }

    @Environment(\.openURL) private var openURL

    private var appVersion: String {
        let info = Bundle.main.infoDictionary ?? [:]
        return AppVersionKt.versionLabel(
            versionName: info["CFBundleShortVersionString"] as? String ?? "",
            buildNumber: Int32(info["CFBundleVersion"] as? String ?? "") ?? 0
        )
    }
}

/// A full-width row that opens a screen: its title and a chevron.
private struct NavigationRow: View {
    let title: String
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            HStack {
                Text(title).font(.headline)
                Spacer()
                Image(systemName: "chevron.right").foregroundStyle(.secondary)
            }
            .frame(minHeight: 44)
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
    }
}

private struct ToolTile: View {
    let systemImage: String
    let title: String
    let hint: String
    var prominent = false
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            VStack(alignment: .leading, spacing: 6) {
                Image(systemName: systemImage)
                    .font(prominent ? .largeTitle : .title)
                    // One height for every symbol, so the titles line up across tiles.
                    .frame(height: prominent ? 40 : 32, alignment: .leading)
                Text(title).font(prominent ? .title2.bold() : .title3.bold()).padding(.top, 6)
                Text(hint).font(.subheadline)
                Spacer(minLength: 0)
            }
            .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
            .frame(minHeight: prominent ? 140 : 124)
            .padding(16)
            .foregroundStyle(prominent ? SkyColors.accent : .primary)
            .background(prominent ? SkyColors.accent.opacity(0.18) : Color(.secondarySystemBackground),
                        in: RoundedRectangle(cornerRadius: 16))
            .contentShape(RoundedRectangle(cornerRadius: 16))
        }
        .buttonStyle(.plain)
        .accessibilityLabel(title)
        .accessibilityHint(hint)
    }
}
