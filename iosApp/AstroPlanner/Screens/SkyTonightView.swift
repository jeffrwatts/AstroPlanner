import Shared
import SwiftUI

/// Sky Tonight: the objects above the horizon at the chosen site and time, with the night's
/// navigation (previous and next night, a date picker, Tonight / Live / Now) and the dusk-to-dawn
/// slider. Matches the Android screen over the same shared ViewModel (ADR 0015).
struct SkyTonightView: View {
    let open: (Route) -> Void

    @State private var scope = ScreenScope()
    @State private var state: SkyTonightUiState?
    @State private var searchOpen = false
    @State private var pickingDate = false
    @State private var choosingSite = false

    var body: some View {
        let viewModel = scope.viewModels.skyTonight()
        content(viewModel)
            .navigationTitle(state?.siteName ?? "Current location")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                // The site name, as a button that switches the site (Tools › Sites adds and edits them).
                ToolbarItem(placement: .principal) {
                    Button { choosingSite = true } label: {
                        HStack(spacing: 4) {
                            Text(state?.siteName ?? "Current location").font(.headline).lineLimit(1)
                            Image(systemName: "chevron.down").font(.footnote.bold())
                        }
                        .padding(.horizontal, 14)
                        .frame(minHeight: 36)
                        .background(Color(.secondarySystemBackground), in: Capsule())
                    }
                    .buttonStyle(.plain)
                    .accessibilityLabel("Change observing site: \(state?.siteName ?? "Current location")")
                }
                ToolbarItem(placement: .topBarTrailing) {
                    Button {
                        if searchOpen { viewModel.setSearchQuery(query: "") }
                        searchOpen.toggle()
                    } label: {
                        Image(systemName: searchOpen ? "xmark" : "magnifyingglass")
                    }
                    .accessibilityLabel(searchOpen ? "Close search" : "Search")
                }
            }
            // Follows the ViewModel's state while the screen is shown; SwiftUI cancels the task,
            // and with it the Kotlin collection, when the screen goes away.
            .task {
                for await uiState in viewModel.uiState {
                    state = uiState
                }
            }
            .sheet(isPresented: $choosingSite) {
                if let state {
                    SiteSheet(
                        state: state,
                        selectSite: { choosingSite = false; viewModel.selectSite(siteId: $0) },
                        selectDeviceLocation: { choosingSite = false; viewModel.selectDeviceLocation() },
                        openSites: { choosingSite = false; open(.sites) }
                    )
                    .presentationDetents([.medium, .large])
                }
            }
            .sheet(isPresented: $pickingDate) {
                if let state, let zoneId = state.timeZoneId {
                    NightDatePicker(initial: eveningDate(state, zoneId: zoneId), zoneId: zoneId) { date in
                        viewModel.selectNight(date: date)
                    }
                    .presentationDetents([.medium, .large])
                }
            }
    }

    @ViewBuilder
    private func content(_ viewModel: SkyTonightViewModel) -> some View {
        if state?.needsLocation == true {
            SitePicker(state: state, viewModel: viewModel)
        } else if let state, let objects = state.objects, let zoneId = state.timeZoneId {
            let clock = SkyClock(zoneId: zoneId)
            VStack(spacing: 0) {
                // Fixed above the list: only the list scrolls.
                if let view = state.nightView {
                    NightHeader(
                        view: view,
                        zoneId: zoneId,
                        actions: NightHeaderActions(
                            shiftNights: { viewModel.shiftNights(nights: $0) },
                            scrubNight: { viewModel.scrubNight(fraction: $0) },
                            showTonight: { viewModel.showTonight() },
                            returnToNow: { viewModel.returnToNow() }
                        ),
                        onPickDate: { pickingDate = true }
                    )
                }
                if searchOpen { SearchField(query: state.searchQuery, onChange: { viewModel.setSearchQuery(query: $0) }) }
                Divider()
                List {
                    ForEach(objects, id: \.id) { item in
                        Button {
                            if let time = state.time { open(.objectDetails(objectId: item.id, openedAtMillis: time.toEpochMilliseconds())) }
                        } label: {
                            ObjectRow(item: item, clock: clock, thumbnailUrl: state.thumbnails[item.id], moonPhase: state.sky?.moon.phase)
                        }
                        .buttonStyle(.plain)
                    }
                    if objects.isEmpty { EmptyListText(state: state) }
                    // Searching: offer a lookup outside the catalog, below any matches.
                    let query = state.searchQuery.trimmingCharacters(in: .whitespaces)
                    if !query.isEmpty, let time = state.time {
                        Button("Look up “\(query)” online") {
                            open(.addObject(query: query, openedAtMillis: time.toEpochMilliseconds()))
                        }
                        .font(.headline)
                        .frame(minHeight: 44)
                    }
                }
                .listStyle(.plain)
                .refreshable { viewModel.refresh() }
            }
        } else {
            ProgressView()
        }
    }
}

/// "Removed M 40 · Undo" at the bottom of the screen, like Android's snackbar. Used by My list and details.
struct UndoBanner: View {
    let text: String
    let onUndo: () -> Void

    var body: some View {
        HStack(spacing: 12) {
            Text(text).font(.body).frame(maxWidth: .infinity, alignment: .leading)
            Button("Undo", action: onUndo).font(.headline).frame(minHeight: 44)
        }
        .padding(.horizontal, 16)
        .padding(.vertical, 8)
        .background(.regularMaterial, in: RoundedRectangle(cornerRadius: 12))
        .accessibilityElement(children: .combine)
        .accessibilityAction(named: "Undo", onUndo)
    }
}

/// The date of the evening the screen shows (the shared rule), so 2 AM still reads as the evening before.
private func eveningDate(_ state: SkyTonightUiState, zoneId: String) -> Kotlinx_datetimeLocalDate {
    let now = KotlinInstant.companion.fromEpochMilliseconds(epochMilliseconds: Int64(Date().timeIntervalSince1970 * 1000))
    return state.eveningDate(zone: Kotlinx_datetimeTimeZone.companion.of(zoneId: zoneId), now: now)
}

private struct SearchField: View {
    let query: String
    let onChange: (String) -> Void
    @FocusState private var focused: Bool

    var body: some View {
        HStack {
            Image(systemName: "magnifyingglass").foregroundStyle(.secondary)
            TextField("Name or catalog id", text: Binding(get: { query }, set: onChange))
                .textInputAutocapitalization(.never)
                .autocorrectionDisabled()
                .submitLabel(.search)
                .focused($focused)
        }
        .padding(10)
        .background(RoundedRectangle(cornerRadius: 10).stroke(.secondary.opacity(0.5)))
        .padding(.horizontal, 16)
        .padding(.vertical, 8)
        .onAppear { focused = true }
    }
}

/// Thumbnail, name, catalog id or kind, transit, and Alt/Az; at large text sizes Alt/Az moves
/// under the text so the name keeps its width.
private struct ObjectRow: View {
    let item: SkyObject
    let clock: SkyClock
    let thumbnailUrl: String?
    let moonPhase: AstroMoonPhase?
    @Environment(\.dynamicTypeSize) private var typeSize

    var body: some View {
        HStack(alignment: typeSize.isAccessibilitySize ? .top : .center, spacing: 12) {
            ObjectThumbnail(item: item, thumbnailUrl: thumbnailUrl, moonPhase: moonPhase)
                .frame(width: 56, height: 56)
            if typeSize.isAccessibilitySize {
                VStack(alignment: .leading, spacing: 2) {
                    text
                    HStack { altitude; Text("·"); azimuth }
                }
            } else {
                VStack(alignment: .leading, spacing: 2) { text }
                Spacer(minLength: 12)
                VStack(alignment: .trailing, spacing: 2) { altitude; azimuth }
            }
        }
        .frame(minHeight: 64)
        .contentShape(Rectangle())
    }

    @ViewBuilder private var text: some View {
        Text(item.name).font(.headline)
        if let description = description {
            Text(description).font(.subheadline).foregroundStyle(.secondary)
        }
        Text("Transit \(clock.time(item.transit))").font(.subheadline).foregroundStyle(.secondary)
    }

    private var description: String? {
        switch item.kind {
        case .deepSky: return item.description_
        case .planet: return "Planet"
        case .moon: return nil // the name says it; the phase is in the header
        }
    }

    private var altitude: some View { AltitudeLabel(position: item.position) }

    private var azimuth: some View { AzimuthLabel(position: item.position) }
}

private struct EmptyListText: View {
    let state: SkyTonightUiState

    var body: some View {
        let hasCatalog = !(state.sky?.objects.isEmpty ?? true)
        Group {
            if !state.searchQuery.trimmingCharacters(in: .whitespaces).isEmpty {
                Text("No objects match.")
            } else if hasCatalog {
                Text("Nothing is above the horizon right now.")
            } else if state.isRefreshing {
                ProgressView()
            } else {
                Text("No objects yet. Pull down to download the catalog.")
            }
        }
        .font(.body)
        .padding(.vertical, 24)
    }
}

/// With no location fix yet: use the phone's location, or pick a saved site.
private struct SitePicker: View {
    let state: SkyTonightUiState?
    let viewModel: SkyTonightViewModel

    var body: some View {
        List {
            Section {
                Text("No position yet. Allow location access, or choose a saved site.")
                Button("Use current location") { viewModel.selectDeviceLocation() }
            }
            Section("Or choose an observing site") {
                ForEach(state?.savedSites ?? [], id: \.id) { site in
                    Button(site.name) { viewModel.selectSite(siteId: site.id) }
                }
            }
        }
    }
}

/// Switches the observing site without leaving Tonight: the device location, then the saved sites,
/// the one in use checked. Adding and editing sites stay in Tools › Sites.
private struct SiteSheet: View {
    let state: SkyTonightUiState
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
