import Shared
import SwiftUI

/// The observing site, the first line of the date header on Sky, Photometry and Plan (ADR 0028):
/// a pin, the name and a chevron, opening the site sheet. The site is app-wide, like the time
/// shown, so switching it on one tab switches it on all. Holds its own ViewModel, so a screen only
/// passes where Tools › Sites opens.
struct SiteLine: View {
    let openSites: () -> Void

    @State private var scope = ScreenScope()
    @State private var state: SiteChoiceUiState?
    @State private var choosing = false

    var body: some View {
        let viewModel = scope.viewModels.siteChoice()
        let name = state?.siteName ?? "Current location"
        Button { choosing = true } label: {
            HStack(spacing: 6) {
                Image(systemName: "mappin").font(.body)
                Text(name).font(.headline).lineLimit(1)
                Image(systemName: "chevron.down").font(.footnote.bold())
            }
            .foregroundStyle(SkyColors.accent)
            .frame(minHeight: 44)
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .accessibilityLabel("Change observing site: \(name)")
        .task {
            for await uiState in viewModel.uiState {
                state = uiState
            }
        }
        .sheet(isPresented: $choosing) {
            if let state {
                SiteSheet(
                    state: state,
                    selectSite: { choosing = false; viewModel.selectSite(siteId: $0) },
                    selectDeviceLocation: { choosing = false; viewModel.selectDeviceLocation() },
                    openSites: { choosing = false; openSites() }
                )
                .presentationDetents([.medium, .large])
            }
        }
    }
}

/// Switches the observing site from any tab's date header: the device location, then the saved
/// sites, the one in use checked. Adding and editing sites stay in Tools › Sites.
private struct SiteSheet: View {
    let state: SiteChoiceUiState
    let selectSite: (Int64) -> Void
    let selectDeviceLocation: () -> Void
    let openSites: () -> Void

    var body: some View {
        NavigationStack {
            List {
                Section {
                    choice(icon: "location.fill", title: "Current location", detail: "From the phone's location",
                           selected: state.activeSiteId == nil, action: selectDeviceLocation)
                    ForEach(state.savedSites, id: \.id) { site in
                        choice(icon: "mappin", title: site.name, detail: site.timeZoneId,
                               selected: site.id == state.activeSiteId?.int64Value) { selectSite(site.id) }
                    }
                }
                Section {
                    Button(action: openSites) {
                        Label("Add or edit sites", systemImage: "plus").font(.headline).frame(minHeight: 44)
                    }
                }
            }
            .navigationTitle("Observing site")
            .navigationBarTitleDisplayMode(.inline)
        }
    }

    private func choice(icon: String, title: String, detail: String, selected: Bool, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            HStack(spacing: 14) {
                Image(systemName: icon).foregroundStyle(selected ? SkyColors.accent : .secondary).frame(width: 24)
                VStack(alignment: .leading, spacing: 2) {
                    Text(title).font(.headline)
                    Text(detail).font(.subheadline).foregroundStyle(.secondary)
                }
                Spacer(minLength: 0)
                if selected { Image(systemName: "checkmark").foregroundStyle(SkyColors.accent).font(.headline) }
            }
            .frame(minHeight: 52)
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .accessibilityAddTraits(selected ? [.isSelected] : [])
    }
}
