import Shared
import SwiftUI

/// The Photometry tab (ADR 0031): variable stars to time, and standard fields when asked for, with
/// the same date, time and Moon header as Tonight (the time is shared), those up first. Matches
/// Android over the same shared ViewModel.
struct PhotometryView: View {
    let open: (Route) -> Void
    let openSettings: () -> Void

    @State private var scope = ScreenScope()
    @State private var state: PhotometryUiState?
    @State private var pickingDate = false
    @State private var searchOpen = false

    var body: some View {
        let viewModel = scope.viewModels.photometry()
        VStack(spacing: 0) {
            if searchOpen {
                VariableSearchField(query: state?.query ?? "", onChange: { viewModel.search(text: $0) })
                VariableSearch(state: state, openStar: openObject)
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
                    if searchOpen { viewModel.search(text: "") }
                    searchOpen.toggle()
                } label: {
                    Image(systemName: searchOpen ? "xmark" : "magnifyingglass")
                }
                .accessibilityLabel(searchOpen ? "Close search" : "Find a variable star")
            }
            ToolbarItem(placement: .topBarTrailing) {
                Button(action: openSettings) { Image(systemName: "gearshape") }
                    .accessibilityLabel("Settings")
            }
        }
        .task {
            for await uiState in viewModel.uiState {
                state = uiState
            }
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
                onPickDate: { pickingDate = true }
            )
            Divider()
        }
        Picker("Show", selection: Binding(
            get: { state?.showFields ?? false },
            set: { viewModel.showFields(show: $0) }
        )) {
            Text("Targets").tag(false)
            Text("Targets + fields").tag(true)
        }
        .pickerStyle(.segmented)
        .padding(.horizontal, 16)
        .padding(.vertical, 8)
        list
    }

    private func openObject(_ id: String) {
        let millis = state?.nightView?.time.toEpochMilliseconds() ?? Int64(Date().timeIntervalSince1970 * 1000)
        open(.objectDetails(objectId: id, openedAtMillis: millis))
    }

    @ViewBuilder
    private var list: some View {
        Group {
            if let rows = state?.rows {
                if rows.isEmpty {
                    Text("No targets yet. They download with the catalog; pull to refresh on Tonight when online.")
                        .font(.body)
                        .multilineTextAlignment(.center)
                        .foregroundStyle(.secondary)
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

private struct VariableSearchField: View {
    let query: String
    let onChange: (String) -> Void
    @FocusState private var focused: Bool

    var body: some View {
        HStack {
            Image(systemName: "magnifyingglass").foregroundStyle(.secondary)
            TextField("Variable star name, e.g. DY Peg", text: Binding(get: { query }, set: onChange))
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

/// Stars of the variable list matching the query (backend ADR 0008), or why there are none yet.
private struct VariableSearch: View {
    let state: PhotometryUiState?
    let openStar: (String) -> Void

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
                    Button { openStar(match.id) } label: { MatchRow(match: match) }
                        .buttonStyle(.plain)
                }
                .listStyle(.plain)
            }
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity)
    }

    private var message: String? {
        guard let state else { return "Downloading the variable star list…" }
        switch state.listStatus {
        case .loading: return "Downloading the variable star list…"
        case .unavailable: return "The variable star list downloads the next time you open this tab online. After that, search works offline."
        default: break
        }
        if !state.isSearching {
            return "Type a name to search about 16,000 variable stars you can time: δ Scuti, RR Lyrae, Cepheids and eclipsing binaries."
        }
        return state.matches.isEmpty ? "No variable star in the list matches." : nil
    }
}

private struct MatchRow: View {
    let match: VariableMatch

    var body: some View {
        HStack(spacing: 12) {
            Image(defaultPictureName(kind: .deepSky, deepSkyType: .variableStar))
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
