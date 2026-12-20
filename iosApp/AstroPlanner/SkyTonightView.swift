import Shared
import SwiftUI

/// A first, plain Sky Tonight: the objects above the horizon at the chosen site. It proves the
/// path from SwiftUI through the shared ViewModels; the full screen replaces it.
struct SkyTonightView: View {
    @State private var scope = ScreenScope()
    @State private var state: SkyTonightUiState?

    var body: some View {
        let viewModel = scope.viewModels.skyTonight()
        content
            .navigationTitle(state?.siteName ?? "Sky Tonight")
            // Follows the ViewModel's state while the screen is shown; SwiftUI cancels the task,
            // and with it the Kotlin collection, when the screen goes away.
            .task {
                for await uiState in viewModel.uiState {
                    state = uiState
                }
            }
    }

    @ViewBuilder
    private var content: some View {
        if state?.needsLocation == true {
            SitePicker(scope: scope)
        } else if let objects = state?.objects {
            List(objects, id: \.id) { item in
                SkyObjectRow(item: item)
            }
        } else {
            ProgressView()
        }
    }
}

private struct SkyObjectRow: View {
    let item: SkyObject

    var body: some View {
        let azimuth = item.position.azimuthDegrees
        HStack {
            VStack(alignment: .leading) {
                Text(item.name).font(.headline)
                if let description = item.description_ {
                    Text(description).font(.subheadline).foregroundStyle(.secondary)
                }
            }
            Spacer()
            VStack(alignment: .trailing) {
                Text("Alt \(NumbersKt.formatDecimal(value: item.position.altitudeDegrees, places: 0, showPlus: false))°")
                    .font(.headline)
                Text("Az \(DirectionsKt.wholeAzimuth(azimuthDegrees: azimuth))° \(DirectionsKt.compassPoint(azimuthDegrees: azimuth))")
                    .font(.subheadline)
            }
        }
    }
}

/// With no location fix yet: use the phone's location, or pick a saved site.
private struct SitePicker: View {
    let scope: ScreenScope
    @State private var sites: [ObservingSite] = []

    var body: some View {
        let viewModel = scope.viewModels.settings()
        List {
            Section {
                Button("Use current location") { viewModel.refreshLocation() }
            }
            Section("Or choose an observing site") {
                ForEach(sites, id: \.id) { site in
                    Button(site.name) { viewModel.selectSite(siteId: site.id) }
                }
            }
        }
        .task {
            for await uiState in viewModel.uiState {
                sites = uiState.savedSites
            }
        }
    }
}
