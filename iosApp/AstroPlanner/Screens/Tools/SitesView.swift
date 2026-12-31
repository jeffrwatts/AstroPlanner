import Shared
import SwiftUI
import UIKit

/// The device location and the saved sites, one of them selected, and the minimum altitude; the
/// same sections as Android's Sites screen over the shared SitesViewModel.
struct SitesView: View {
    @State private var scope = ScreenScope()
    @State private var state: SitesUiState?
    @State private var confirmDeleteSite: ObservingSite?
    @State private var addingSite = false

    var body: some View {
        let viewModel = scope.viewModels.sites()
        List {
            if let state {
                siteSection(state, viewModel)
                observingSection(state, viewModel)
            }
        }
        .navigationTitle("Sites")
        .navigationBarTitleDisplayMode(.inline)
        .task {
            for await uiState in viewModel.uiState {
                state = uiState
            }
        }
        // Full screen, so panning the map never drags a sheet closed.
        .fullScreenCover(isPresented: $addingSite) {
            AddSiteView(onDone: { addingSite = false })
        }
        .confirmationDialog("Delete \(confirmDeleteSite?.name ?? "")?", isPresented: Binding(get: { confirmDeleteSite != nil }, set: { if !$0 { confirmDeleteSite = nil } }), titleVisibility: .visible) {
            Button("Delete", role: .destructive) {
                if let site = confirmDeleteSite { viewModel.deleteSite(siteId: site.id) }
            }
        }
    }

    // MARK: Sections

    private func siteSection(_ state: SitesUiState, _ viewModel: SitesViewModel) -> some View {
        let deviceSelected = state.activeSite is ActiveSiteDeviceLocation
        let savedId = (state.activeSite as? ActiveSiteSaved)?.site.id
        return Section {
            SelectableRow(selected: deviceSelected, title: "Current location",
                          detail: state.lastDeviceFix.map(fixDetail) ?? "Location not found yet",
                          onSelect: { viewModel.selectDeviceLocation() }) {
                if deviceSelected { LocationStatusView(status: state.locationStatus, viewModel: viewModel) }
            }
            ForEach(state.savedSites, id: \.id) { site in
                SelectableRow(selected: site.id == savedId, title: site.name,
                              detail: "\(NumbersKt.formatCoordinates(location: site.location)) · \(site.timeZoneId)",
                              onSelect: { viewModel.selectSite(siteId: site.id) }) { EmptyView() }
                    .swipeActions { Button("Delete", role: .destructive) { confirmDeleteSite = site } }
                    .contextMenu { Button("Delete", role: .destructive) { confirmDeleteSite = site } }
            }
            Button("Add site") { addingSite = true }.font(.headline).frame(minHeight: 44)
        } header: {
            SectionHeader(title: "Observing site", hint: "Rise, set and twilight times are shown in the selected site's time zone.")
        }
    }

    /// − 30° +, in 5° steps: large targets rather than a fine slider.
    private func observingSection(_ state: SitesUiState, _ viewModel: SitesViewModel) -> some View {
        let range = ObservingPreferencesRepositoryCompanion.shared.MINIMUM_ALTITUDE_RANGE
        let lowest = (range.start as? NSNumber)?.doubleValue ?? 0
        let highest = (range.endInclusive as? NSNumber)?.doubleValue ?? 90
        let degrees = state.minimumAltitudeDegrees
        return Section {
            HStack {
                Text("Minimum altitude").font(.headline)
                Spacer()
                Button { viewModel.changeMinimumAltitude(deltaDegrees: -5) } label: { Text("−").font(.title2).frame(minWidth: 44, minHeight: 44) }
                    .buttonStyle(.bordered)
                    .disabled(degrees <= lowest)
                    .accessibilityLabel("Lower the minimum altitude")
                Text("\(Int(degrees.rounded()))°").font(.title2).monospacedDigit().frame(minWidth: 56)
                Button { viewModel.changeMinimumAltitude(deltaDegrees: 5) } label: { Text("+").font(.title2).frame(minWidth: 44, minHeight: 44) }
                    .buttonStyle(.bordered)
                    .disabled(degrees >= highest)
                    .accessibilityLabel("Raise the minimum altitude")
            }
        } header: {
            SectionHeader(title: "Observing", hint: "The altitude you don't image below. The full-screen night chart marks when objects cross it.")
        }
    }
}

/// What the phone's location is doing, with the action that helps.
private struct LocationStatusView: View {
    let status: LocationStatus
    let viewModel: SitesViewModel

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            if status is LocationStatusLocating {
                ProgressView().frame(maxWidth: .infinity, alignment: .leading)
                Text("Finding your position… (up to a minute and a half without cell service)")
            } else if status is LocationStatusPermissionNeeded {
                Text("AstroPlanner needs location access to use your current position.")
                Text("Turn on Precise Location to allow satellite positioning at remote sites without cell service.")
                // iOS asks only once; after that, access is changed in the Settings app.
                Button("Open iOS Settings") {
                    if let url = URL(string: UIApplication.openSettingsURLString) { UIApplication.shared.open(url) }
                }
                .buttonStyle(.borderedProminent)
            } else {
                if status is LocationStatusUnavailable {
                    Text("Location unavailable. Using the last known position.")
                }
                if let rough = status as? LocationStatusTooImprecise {
                    Text("The new position was too rough (±\(NumbersKt.formatDistance(meters: rough.accuracyMeters))), so the last precise one is kept.")
                }
                Button("Update position") { viewModel.refreshLocation() }.buttonStyle(.bordered)
            }
        }
        .font(.body)
    }
}

/// "19.8207°, -155.4681° · ±30 m · 5 min ago"
private func fixDetail(_ fix: LocationFix) -> String {
    var parts = [NumbersKt.formatCoordinates(location: fix.location)]
    if let accuracy = fix.accuracyMeters { parts.append("±\(NumbersKt.formatDistance(meters: accuracy.doubleValue))") }
    let minutes = Int(Date().timeIntervalSince(fix.recordedAt.date) / 60)
    parts.append(minutes < 1 ? "just now" : minutes < 60 ? "\(minutes) min ago" : minutes < 48 * 60 ? "\(minutes / 60) h ago" : "\(minutes / 1440) d ago")
    return parts.joined(separator: " · ")
}
