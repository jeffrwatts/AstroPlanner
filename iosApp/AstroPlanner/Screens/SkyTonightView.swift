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
    /// The object just hidden, while its Undo banner shows.
    @State private var justHidden: HiddenNotice?

    var body: some View {
        let viewModel = scope.viewModels.skyTonight()
        content(viewModel)
            .navigationTitle(state?.siteName ?? "Current location")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .topBarTrailing) {
                    Button { open(.polarAlignment) } label: { Image(systemName: "safari") }
                        .accessibilityLabel("Polar alignment")
                }
                ToolbarItem(placement: .topBarTrailing) {
                    Button { open(.settings) } label: { Image(systemName: "gearshape") }
                        .accessibilityLabel("Settings")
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
            SitePicker(scope: scope)
        } else if let state, let objects = state.objects, let zoneId = state.timeZoneId {
            let clock = SkyClock(zoneId: zoneId)
            VStack(spacing: 0) {
                // Fixed above the list: only the list scrolls.
                NightHeader(state: state, clock: clock, viewModel: viewModel, onPickDate: { pickingDate = true })
                if searchOpen { SearchField(query: state.searchQuery, onChange: { viewModel.setSearchQuery(query: $0) }) }
                Divider()
                List {
                    ForEach(objects, id: \.id) { item in
                        let hidden = state.hiddenIds.contains(item.id)
                        Button {
                            if let time = state.time { open(.objectDetails(objectId: item.id, openedAtMillis: time.toEpochMilliseconds())) }
                        } label: {
                            ObjectRow(item: item, clock: clock, thumbnailUrl: state.thumbnails[item.id], moonPhase: state.sky?.moon.phase, hidden: hidden)
                        }
                        .buttonStyle(.plain)
                        // Swipe left to hide (a full swipe hides at once), or long press for the same
                        // and for Unhide on a hidden object found by search. Both reach VoiceOver as actions.
                        .swipeActions(edge: .trailing, allowsFullSwipe: true) {
                            if hidden {
                                Button("Unhide") { viewModel.unhide(objectId: item.id) }.tint(.indigo)
                            } else {
                                Button("Hide") { hide(item, viewModel) }.tint(.indigo)
                            }
                        }
                        .contextMenu {
                            if hidden {
                                Button { viewModel.unhide(objectId: item.id) } label: { Label("Unhide", systemImage: "eye") }
                            } else {
                                Button { hide(item, viewModel) } label: { Label("Hide", systemImage: "eye.slash") }
                            }
                        }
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
            .overlay(alignment: .bottom) {
                if let notice = justHidden {
                    UndoBanner(text: "Hid \(notice.name)") {
                        viewModel.unhide(objectId: notice.objectId)
                        justHidden = nil
                    }
                    .padding(16)
                    .transition(.move(edge: .bottom).combined(with: .opacity))
                    // A new notice restarts the wait; the banner goes after ten seconds.
                    .task(id: notice) {
                        try? await Task.sleep(for: .seconds(10))
                        if justHidden == notice { justHidden = nil }
                    }
                }
            }
            .animation(.default, value: justHidden)
        } else {
            ProgressView()
        }
    }
}

extension SkyTonightView {
    /// Hides at once and offers Undo: a swipe is easy to make by accident while scrolling.
    fileprivate func hide(_ item: SkyObject, _ viewModel: SkyTonightViewModel) {
        viewModel.hide(objectId: item.id)
        justHidden = HiddenNotice(objectId: item.id, name: item.name)
    }
}

private struct HiddenNotice: Equatable {
    let objectId: String
    let name: String
    let id = UUID()
}

/// "Hid M 40 · Undo" at the bottom of the screen, like Android's snackbar.
private struct UndoBanner: View {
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

/// ◀ date ▶ with a Tonight / Live / Now button, the Moon for the night, and at night or while
/// planning, the dusk-to-dawn slider with the time shown.
private struct NightHeader: View {
    let state: SkyTonightUiState
    let clock: SkyClock
    let viewModel: SkyTonightViewModel
    let onPickDate: () -> Void

    var body: some View {
        if let sky = state.sky, let time = state.time, let zoneId = state.timeZoneId {
            VStack(alignment: .leading, spacing: 6) {
                HStack {
                    Button { viewModel.shiftNights(nights: -1) } label: { Image(systemName: "chevron.left").frame(minWidth: 44, minHeight: 44) }
                        .accessibilityLabel("Previous night")
                    Button(action: onPickDate) {
                        Text(dayText(eveningDate(state, zoneId: zoneId))).font(.headline).frame(maxWidth: .infinity, minHeight: 44)
                    }
                    .foregroundStyle(.primary)
                    .accessibilityHint("Pick a date")
                    Button { viewModel.shiftNights(nights: 1) } label: { Image(systemName: "chevron.right").frame(minWidth: 44, minHeight: 44) }
                        .accessibilityLabel("Next night")
                    modeButton(sky: sky)
                }
                HStack(spacing: 8) {
                    MoonPhaseView(phase: sky.moon.phase).frame(width: 22, height: 22)
                    Text(moonText(sky.moon, clock)).font(.body)
                }
                if let night = sky.night {
                    if state.nightProgress != nil || !state.isLive {
                        HStack(spacing: 8) {
                            Text(clock.time(night.darkStart)).font(.caption).foregroundStyle(.secondary)
                            Slider(
                                value: Binding(
                                    get: { Double(state.nightProgress?.floatValue ?? 0) },
                                    set: { viewModel.scrubNight(fraction: Float($0)) }
                                )
                            )
                            .accessibilityValue(clock.shownTime(time))
                            Text(clock.time(night.darkEnd)).font(.caption).foregroundStyle(.secondary)
                            Text(clock.shownTime(time)).font(.headline).monospacedDigit().lineLimit(1)
                        }
                    }
                } else {
                    Text("No astronomical darkness").font(.body)
                }
            }
            .padding(.horizontal, 16)
            .padding(.bottom, 8)
        }
    }

    @ViewBuilder
    private func modeButton(sky: SkyTonight) -> some View {
        if !state.isLive {
            Button("Now") { viewModel.returnToNow() }.buttonStyle(.bordered)
        } else if state.nightProgress != nil {
            Button("Live") {}.buttonStyle(.borderedProminent).allowsHitTesting(false)
        } else if sky.night != nil {
            Button("Tonight") { viewModel.showTonight() }.buttonStyle(.bordered)
        }
    }

    private func dayText(_ date: Kotlinx_datetimeLocalDate) -> String {
        var components = DateComponents()
        components.year = Int(date.year)
        components.month = Int(date.month.ordinal) + 1
        components.day = Int(date.day)
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = clock.zone
        guard let day = calendar.date(from: components) else { return "" }
        return clock.format(day, "EEE, MMM d")
    }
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
    /// A hidden object found by search, marked "Hidden".
    var hidden = false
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
        if hidden {
            Text("Hidden").font(.subheadline.weight(.semibold)).foregroundStyle(SkyColors.accent)
        }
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

    /// "Alt 34° ▲", the marker green when rising and orange when setting.
    private var altitude: some View {
        let rising = item.position.isRising
        let degrees = Int(item.position.altitudeDegrees.rounded())
        return (Text("Alt \(degrees)°").font(.headline) + Text(rising ? " ▲" : " ▼").font(.headline).foregroundColor(rising ? SkyColors.rising : SkyColors.setting))
            .accessibilityLabel("Altitude \(degrees)°, \(rising ? "rising" : "setting")")
    }

    private var azimuth: some View {
        let azimuth = item.position.azimuthDegrees
        return Text("Az \(DirectionsKt.wholeAzimuth(azimuthDegrees: azimuth))° \(DirectionsKt.compassPoint(azimuthDegrees: azimuth))").font(.subheadline)
    }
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

/// Picks the evening of a night to plan.
private struct NightDatePicker: View {
    let zoneId: String
    let onSelect: (Kotlinx_datetimeLocalDate) -> Void
    @State private var date: Date
    @Environment(\.dismiss) private var dismiss

    init(initial: Kotlinx_datetimeLocalDate, zoneId: String, onSelect: @escaping (Kotlinx_datetimeLocalDate) -> Void) {
        self.zoneId = zoneId
        self.onSelect = onSelect
        var components = DateComponents()
        components.year = Int(initial.year)
        components.month = Int(initial.month.ordinal) + 1
        components.day = Int(initial.day)
        _date = State(initialValue: Calendar.current.date(from: components) ?? Date())
    }

    var body: some View {
        NavigationStack {
            DatePicker("Night of", selection: $date, displayedComponents: .date)
                .datePickerStyle(.graphical)
                .padding()
                .toolbar {
                    ToolbarItem(placement: .cancellationAction) { Button("Cancel") { dismiss() } }
                    ToolbarItem(placement: .confirmationAction) {
                        Button("Save") {
                            let c = Calendar.current.dateComponents([.year, .month, .day], from: date)
                            onSelect(Kotlinx_datetimeLocalDate(year: Int32(c.year ?? 2000), month: Int32(c.month ?? 1), day: Int32(c.day ?? 1)))
                            dismiss()
                        }
                    }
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
                Text("No position yet. Allow location access, or choose a saved site.")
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
