import MapKit
import Shared
import SwiftUI
import UIKit

/// Adds an observing site by moving a map under a fixed pin (ADR 0035). Search, the pin's
/// coordinates and the looked-up name, elevation and time zone come from the shared
/// AddSiteViewModel; every field stays editable. Matches Android's add-site screen.
struct AddSiteView: View {
    let onDone: () -> Void

    @State private var scope = ScreenScope()
    @State private var state: AddSiteUiState?
    @State private var position: MapCameraPosition = .automatic
    @State private var span = MKCoordinateSpan(latitudeDelta: 0.2, longitudeDelta: 0.2)
    /// The camera is moving because the ViewModel asked, not because the user panned.
    @State private var movingForViewModel = false
    @State private var satellite = false
    @State private var query = ""
    @FocusState private var searchFocused: Bool

    var body: some View {
        let viewModel = scope.viewModels.addSite()
        NavigationStack {
            VStack(spacing: 0) {
                searchField(viewModel)
                ZStack(alignment: .top) {
                    map(viewModel)
                    if let suggestions = state?.suggestions, !suggestions.isEmpty {
                        suggestionList(suggestions, viewModel)
                    }
                }
                if let state, !searchFocused {
                    SiteFieldsView(state: state, viewModel: viewModel)
                }
            }
            .navigationTitle("Add site")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Cancel") { onDone() } }
                ToolbarItem(placement: .confirmationAction) { Button("Save") { viewModel.save() }.font(.headline) }
            }
        }
        .task {
            for await uiState in viewModel.uiState {
                if uiState.cameraTarget?.id != state?.cameraTarget?.id, let target = uiState.cameraTarget {
                    move(to: target.location)
                }
                state = uiState
                if uiState.saved { onDone() }
            }
        }
    }

    private func searchField(_ viewModel: AddSiteViewModel) -> some View {
        HStack {
            Image(systemName: "magnifyingglass").foregroundStyle(.secondary)
            TextField("Search for a place", text: $query)
                .focused($searchFocused)
                .autocorrectionDisabled()
                .submitLabel(.search)
                .onChange(of: query) { viewModel.updateQuery(query: query) }
            if !query.isEmpty {
                Button { query = "" } label: { Image(systemName: "xmark.circle.fill").foregroundStyle(.secondary) }
                    .accessibilityLabel("Clear search")
            }
        }
        .font(.body)
        .padding(12)
        .background(RoundedRectangle(cornerRadius: 10).fill(Color(.secondarySystemBackground)))
        .padding(.horizontal, 16)
        .padding(.vertical, 8)
    }

    private func suggestionList(_ suggestions: [PlaceSuggestion], _ viewModel: AddSiteViewModel) -> some View {
        VStack(alignment: .leading, spacing: 0) {
            ForEach(Array(suggestions.enumerated()), id: \.offset) { _, place in
                Button {
                    viewModel.chooseSuggestion(place: place)
                    query = ""
                    searchFocused = false
                } label: {
                    VStack(alignment: .leading, spacing: 2) {
                        Text(place.title).font(.headline).foregroundStyle(.primary)
                        if !place.subtitle.isEmpty {
                            Text(place.subtitle).font(.subheadline).foregroundStyle(.secondary)
                        }
                    }
                    .frame(maxWidth: .infinity, minHeight: 44, alignment: .leading)
                    .padding(.horizontal, 16)
                    .padding(.vertical, 6)
                }
                Divider()
            }
        }
        .background(.regularMaterial)
    }

    private func map(_ viewModel: AddSiteViewModel) -> some View {
        Map(position: $position) {
            ForEach(state?.savedSites ?? [], id: \.id) { site in
                Marker(site.name, coordinate: CLLocationCoordinate2D(latitude: site.location.latitudeDegrees, longitude: site.location.longitudeDegrees))
                    .tint(.gray)
            }
        }
        .mapStyle(satellite ? .hybrid(elevation: .realistic) : .standard(elevation: .realistic))
        .onMapCameraChange(frequency: .onEnd) { context in
            span = context.region.span
            let center = context.region.center
            viewModel.onMapSettled(location: AstroGeoLocation(latitudeDegrees: center.latitude, longitudeDegrees: center.longitude, elevationMeters: 0),
                                   byUser: !movingForViewModel)
            movingForViewModel = false
        }
        // The pin's tip marks the map's centre, so the symbol sits half its height above it.
        .overlay {
            Image(systemName: "mappin")
                .font(.system(size: 44, weight: .bold))
                .foregroundStyle(.red)
                .shadow(radius: 2)
                .offset(y: -22)
                .allowsHitTesting(false)
                .accessibilityLabel("Site position")
        }
        .overlay(alignment: .topTrailing) {
            Toggle("Satellite", isOn: $satellite)
                .toggleStyle(.button)
                .buttonStyle(.bordered)
                .background(.regularMaterial, in: Capsule())
                .padding(8)
        }
        .overlay(alignment: .bottomLeading) {
            Button { useDeviceLocation(viewModel) } label: {
                Label(locationLabel, systemImage: "location.fill").font(.headline).frame(minHeight: 44)
            }
            .buttonStyle(.borderedProminent)
            .padding(12)
        }
        .overlay(alignment: .bottom) {
            if state?.lookingUp == true { ProgressView().padding(8).background(.regularMaterial, in: Capsule()).padding(.bottom, 12) }
        }
    }

    private var locationLabel: String {
        switch state?.locationStatus {
        case .permissionNeeded: return "Allow location in Settings"
        case .locating: return "Finding you…"
        default: return "My location"
        }
    }

    private func useDeviceLocation(_ viewModel: AddSiteViewModel) {
        if state?.locationStatus == .permissionNeeded, let url = URL(string: UIApplication.openSettingsURLString) {
            UIApplication.shared.open(url)
        } else {
            viewModel.useDeviceLocation()
        }
    }

    private func move(to location: AstroGeoLocation) {
        movingForViewModel = true
        let wide = span.latitudeDelta > 2
        withAnimation {
            position = .region(MKCoordinateRegion(
                center: CLLocationCoordinate2D(latitude: location.latitudeDegrees, longitude: location.longitudeDegrees),
                span: wide ? MKCoordinateSpan(latitudeDelta: 0.2, longitudeDelta: 0.2) : span))
        }
    }
}

/// The site's fields, filled from the pin and its lookups. The name is always shown; coordinates,
/// elevation and time zone are a summary until the user opens them to edit.
private struct SiteFieldsView: View {
    let state: AddSiteUiState
    let viewModel: AddSiteViewModel
    @State private var fields: [String]
    @State private var editing = false

    init(state: AddSiteUiState, viewModel: AddSiteViewModel) {
        self.state = state
        self.viewModel = viewModel
        _fields = State(initialValue: Self.fields(of: state.form))
    }

    private static func fields(of form: SiteForm) -> [String] {
        [form.name, form.latitude, form.longitude, form.elevation, form.timeZoneId]
    }

    var body: some View {
        let error = state.form.error
        let showDetails = editing || (error != nil && error != .nameBlank)
        VStack(alignment: .leading, spacing: 10) {
            if let error { Text(siteErrorText(error)).foregroundStyle(.red) }
            field("Name", 0, isError: error == .nameBlank)
            if showDetails {
                HStack(spacing: 12) {
                    field("Latitude (°)", 1, isError: error == .latitudeInvalid, keyboard: .numbersAndPunctuation)
                    field("Longitude (°)", 2, isError: error == .longitudeInvalid, keyboard: .numbersAndPunctuation)
                }
                HStack(spacing: 12) {
                    field("Elevation (m)", 3, isError: error == .elevationInvalid, keyboard: .numbersAndPunctuation)
                    field("Time zone", 4, isError: error == .timeZoneUnknown)
                }
            } else {
                HStack {
                    Text(state.pin == nil
                         ? "Move the map to put the pin on your site, or search for a place."
                         : "\(fields[1])°, \(fields[2])° · \(fields[3]) m · \(fields[4])")
                    Spacer()
                    Button("Edit details") { editing = true }.frame(minHeight: 44)
                }
            }
        }
        .font(.body)
        .padding(16)
        .background(Color(.secondarySystemBackground))
        .onChange(of: fields) { send() }
        // A fill from the map replaces the fields.
        .onChange(of: state.fillCount) { fields = Self.fields(of: state.form) }
    }

    private func field(_ label: String, _ i: Int, isError: Bool, keyboard: UIKeyboardType = .default) -> some View {
        VStack(alignment: .leading, spacing: 2) {
            Text(label).font(.subheadline).foregroundStyle(isError ? .red : .secondary)
            TextField(label, text: $fields[i])
                .keyboardType(keyboard)
                .autocorrectionDisabled()
                .textInputAutocapitalization(i == 0 ? .words : .never)
                .padding(10)
                .background(RoundedRectangle(cornerRadius: 8).stroke(isError ? Color.red : Color.secondary.opacity(0.5)))
        }
    }

    private func send() {
        viewModel.updateForm(form: SiteForm(name: fields[0], latitude: fields[1], longitude: fields[2],
                                            elevation: fields[3], timeZoneId: fields[4], error: state.form.error))
    }
}

private func siteErrorText(_ error: SiteFormError) -> String {
    switch error {
    case .nameBlank: return "Enter a name."
    case .latitudeInvalid: return "Latitude must be a number from -90 to 90."
    case .longitudeInvalid: return "Longitude must be a number from -180 to 180."
    case .elevationInvalid: return "Elevation must be a number of meters."
    case .timeZoneUnknown: return "Unknown time zone. Use a name like America/Los_Angeles."
    }
}
