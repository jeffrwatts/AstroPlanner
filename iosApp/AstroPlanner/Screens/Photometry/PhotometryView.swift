import Shared
import SwiftUI

/// The Photometry tab (ADR 0031, ADR 0032): the variable stars and standard fields the user added,
/// with the same site, date, time and Moon header as Sky and Plan (site and time are shared), those
/// up first. Search finds more three ways: variable stars, standard fields, and AAVSO's campaigns
/// (ADR 0038). Matches Android over the same shared ViewModels.
struct PhotometryView: View {
    let open: (Route) -> Void

    @Environment(\.scenePhase) private var scenePhase
    @State private var scope = ScreenScope()
    @State private var state: PhotometryUiState?
    @State private var campaignsState: CampaignsUiState?
    @State private var pickingDate = false
    @State private var searchOpen = false

    var body: some View {
        let viewModel = scope.viewModels.photometry()
        let campaigns = scope.viewModels.campaigns()
        let showsCampaigns = state?.showsCampaigns == true
        VStack(spacing: 0) {
            if searchOpen {
                // Three ways to find a star: variable stars, standard fields, and AAVSO's campaigns (ADR 0038).
                if showsCampaigns {
                    TargetSearchField(query: campaignsState?.query ?? "", hint: "Campaign or star name", onChange: { campaigns.filter(text: $0) })
                } else {
                    TargetSearchField(
                        query: state?.query ?? "",
                        hint: state?.searchKind == .standardField ? "Field name, e.g. SA 98" : "Variable star name, e.g. DY Peg",
                        onChange: { viewModel.search(text: $0) }
                    )
                }
                Picker("Search", selection: Binding(
                    get: { showsCampaigns ? FindChoice.campaigns : (state?.searchKind == .standardField ? .fields : .variables) },
                    set: { choice in
                        switch choice {
                        case .variables: viewModel.searchKind(kind: .variable)
                        case .fields: viewModel.searchKind(kind: .standardField)
                        case .campaigns: viewModel.showCampaigns()
                        }
                    }
                )) {
                    Text("Variables").tag(FindChoice.variables)
                    Text("Fields").tag(FindChoice.fields)
                    Text("Campaigns").tag(FindChoice.campaigns)
                }
                .pickerStyle(.segmented)
                .padding(.horizontal, 16)
                .padding(.vertical, 4)
                if showsCampaigns {
                    CampaignList(state: campaignsState) { open(.campaign(campaignId: $0)) }
                } else {
                    TargetSearch(state: state, openTarget: openObject)
                }
            } else {
                targets(viewModel)
            }
        }
        .sheet(isPresented: $pickingDate) {
            if let view = state?.nightView, let zoneId = state?.timeZoneId {
                NightDatePicker(initial: view.eveningDate(zone: Kotlinx_datetimeTimeZone.companion.of(zoneId: zoneId)), zoneId: zoneId) { date in
                    viewModel.selectNight(date: date)
                }
                .presentationDetents([.medium, .large])
            }
        }
        .navigationTitle("Photometry")
        .navigationBarTitleDisplayMode(.inline)
        .toolbar {
            ToolbarItem(placement: .topBarTrailing) {
                Button {
                    if searchOpen {
                        viewModel.search(text: "")
                        campaigns.filter(text: "")
                    }
                    searchOpen.toggle()
                } label: {
                    Image(systemName: searchOpen ? "xmark" : "magnifyingglass")
                }
                .accessibilityLabel(searchOpen ? "Close search" : "Find a variable star")
            }
        }
        .task {
            for await uiState in viewModel.uiState {
                state = uiState
            }
        }
        .task {
            for await uiState in campaigns.uiState {
                campaignsState = uiState
            }
        }
        // ADR 0033: files of added targets that have none are tried for only while the tab is showing.
        .onAppear { viewModel.startFetchingPending() }
        .onDisappear { viewModel.stopFetchingPending() }
        .onChange(of: scenePhase) { _, phase in
            if phase == .active { viewModel.startFetchingPending() } else { viewModel.stopFetchingPending() }
        }
    }

    /// The targets with the night header, as before a search.
    @ViewBuilder
    private func targets(_ viewModel: PhotometryViewModel) -> some View {
        if let view = state?.nightView, let zoneId = state?.timeZoneId {
            NightHeader(
                view: view,
                zoneId: zoneId,
                actions: NightHeaderActions(
                    shiftNights: { viewModel.shiftNights(nights: $0) },
                    scrubNight: { viewModel.scrubNight(fraction: $0) },
                    showTonight: { viewModel.showTonight() },
                    returnToNow: { viewModel.returnToNow() }
                ),
                onPickDate: { pickingDate = true },
                openSites: { open(.sites) }
            )
            Divider()
        }
        list(viewModel)
    }

    private func openObject(_ id: String) {
        let millis = state?.nightView?.time.toEpochMilliseconds() ?? Int64(Date().timeIntervalSince1970 * 1000)
        open(.objectDetails(objectId: id, openedAtMillis: millis))
    }

    @ViewBuilder
    private func list(_ viewModel: PhotometryViewModel) -> some View {
        Group {
            if let rows = state?.rows {
                if rows.isEmpty {
                    // Nothing added yet: the ways to start.
                    VStack(spacing: 16) {
                        Text("Nothing here yet. Add variable stars to time, and standard fields if you calibrate.")
                            .font(.body)
                            .multilineTextAlignment(.center)
                            .foregroundStyle(.secondary)
                        Button("Find a variable star") {
                            viewModel.searchKind(kind: .variable)
                            searchOpen = true
                        }
                        .buttonStyle(.borderedProminent)
                        Button("Browse standard fields") {
                            viewModel.searchKind(kind: .standardField)
                            searchOpen = true
                        }
                        .buttonStyle(.bordered)
                        Button("AAVSO campaigns") {
                            viewModel.showCampaigns()
                            searchOpen = true
                        }
                            .buttonStyle(.bordered)
                    }
                    .padding(24)
                    .frame(maxWidth: .infinity, maxHeight: .infinity)
                } else {
                    List(rows, id: \.id) { row in
                        Button {
                            openObject(row.id)
                        } label: {
                            PhotometryRowView(row: row, zoneId: state?.timeZoneId)
                        }
                        .buttonStyle(.plain)
                    }
                    .listStyle(.plain)
                }
            } else {
                ProgressView()
            }
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity)
    }
}

/// A target as My list shows an object: thumbnail, name, type, transit; then Alt/Az, or below the
/// horizon, dimmed, when it rises.
private struct PhotometryRowView: View {
    let row: PhotometryRow
    let zoneId: String?

    var body: some View {
        HStack(spacing: 12) {
            // Drawn pictures rather than survey thumbnails, which are nearly black at this size.
            Image(defaultPictureName(kind: .deepSky, deepSkyType: row.objectType))
                .resizable()
                .scaledToFill()
                .frame(width: 56, height: 56)
                .clipShape(RoundedRectangle(cornerRadius: 8))
                .accessibilityHidden(true)
            VStack(alignment: .leading, spacing: 2) {
                Text(row.name).font(.headline)
                Text(row.description_).font(.subheadline).foregroundStyle(.secondary)
                if row.inCampaign {
                    Text("In an AAVSO campaign").font(.subheadline).foregroundStyle(SkyColors.accent)
                }
                if let transit = row.transit, let zoneId {
                    Text("Transit \(SkyClock(zoneId: zoneId).time(transit))").font(.subheadline).foregroundStyle(.secondary)
                }
            }
            Spacer(minLength: 12)
            if let position = row.position {
                VStack(alignment: .trailing, spacing: 2) {
                    if row.isUp {
                        AltitudeLabel(position: position)
                        AzimuthLabel(position: position)
                    } else if let rises = row.rises, let zoneId {
                        Text("Rises \(SkyClock(zoneId: zoneId).time(rises))").font(.headline).multilineTextAlignment(.trailing)
                    } else {
                        Text("Doesn't rise").font(.headline)
                    }
                }
            }
        }
        .frame(minHeight: 64)
        .contentShape(Rectangle())
        .opacity(row.position != nil && !row.isUp ? 0.6 : 1)
    }
}

/// What Photometry's search looks for.
private enum FindChoice: Hashable { case variables, fields, campaigns }

private struct TargetSearchField: View {
    let query: String
    let hint: String
    let onChange: (String) -> Void
    @FocusState private var focused: Bool

    var body: some View {
        HStack {
            Image(systemName: "magnifyingglass").foregroundStyle(.secondary)
            TextField(hint, text: Binding(get: { query }, set: onChange))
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

/// Entries of the index matching the query, every standard field when browsing them, or why there
/// are none yet.
private struct TargetSearch: View {
    let state: PhotometryUiState?
    let openTarget: (String) -> Void

    var body: some View {
        Group {
            if let message {
                Text(message)
                    .font(.body)
                    .multilineTextAlignment(.center)
                    .foregroundStyle(.secondary)
                    .padding(24)
                    .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .top)
            } else {
                List(state?.matches ?? [], id: \.id) { match in
                    Button { openTarget(match.id) } label: { MatchRow(match: match) }
                        .buttonStyle(.plain)
                }
                .listStyle(.plain)
            }
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity)
    }

    private var message: String? {
        guard let state else { return "Downloading the list of variable stars and fields…" }
        switch state.listStatus {
        case .loading: return "Downloading the list of variable stars and fields…"
        case .unavailable: return "The list of variable stars and fields downloads the next time you open this tab online. After that, search works offline."
        default: break
        }
        let fields = state.searchKind == .standardField
        if !state.isSearching && !fields {
            return "Type a name to search about 16,000 variable stars you can time: δ Scuti, RR Lyrae, Cepheids and eclipsing binaries."
        }
        if state.matches.isEmpty {
            return fields ? "No standard field matches." : "No variable star in the list matches."
        }
        return nil
    }
}

private struct MatchRow: View {
    let match: TargetMatch

    var body: some View {
        HStack(spacing: 12) {
            Image(defaultPictureName(kind: .deepSky, deepSkyType: match.kind == .standardField ? .standardField : .variableStar))
                .resizable()
                .scaledToFill()
                .frame(width: 56, height: 56)
                .clipShape(RoundedRectangle(cornerRadius: 8))
                .accessibilityHidden(true)
            VStack(alignment: .leading, spacing: 2) {
                Text(match.name).font(.headline)
                Text(match.typeLabel).font(.subheadline).foregroundStyle(.secondary)
                Text(match.summary).font(.subheadline).foregroundStyle(.secondary)
            }
            Spacer(minLength: 12)
            if match.inPhotometry {
                Image(systemName: "checkmark")
                    .foregroundStyle(.tint)
                    .accessibilityLabel("In Photometry")
            }
        }
        .frame(minHeight: 64)
        .contentShape(Rectangle())
    }
}
