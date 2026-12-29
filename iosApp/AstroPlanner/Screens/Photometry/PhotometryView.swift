import Shared
import SwiftUI

/// The Photometry tab (ADR 0031, ADR 0032): the variable stars and standard fields the user added,
/// with the same site, date, time and Moon header as Sky and Plan (site and time are shared), those
/// up first. Add (+) finds more three ways, each on its own screen: variable stars by name, the
/// standard fields, and AAVSO's campaigns (ADR 0038). Matches Android over the same shared ViewModels.
struct PhotometryView: View {
    let open: (Route) -> Void

    @Environment(\.scenePhase) private var scenePhase
    @State private var scope = ScreenScope()
    @State private var state: PhotometryUiState?
    @State private var pickingDate = false

    var body: some View {
        let viewModel = scope.viewModels.photometry()
        VStack(spacing: 0) {
            targets(viewModel)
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
            // The empty tab shows the three ways itself.
            if state?.rows?.isEmpty == false {
                ToolbarItem(placement: .topBarTrailing) {
                    Menu {
                        Button { open(.variableSearch) } label: {
                            Text("Variable star")
                            Text("Search about 16,000 stars you can time, by name")
                        }
                        Button { open(.standardFields) } label: {
                            Text("Standard field")
                            Text("Landolt fields, for calibrating")
                        }
                        Button { open(.campaigns) } label: {
                            Text("AAVSO campaign")
                            Text("Stars researchers are asking for now")
                        }
                    } label: {
                        Label("Add target", systemImage: "plus")
                    }
                }
            }
        }
        .task {
            for await uiState in viewModel.uiState {
                state = uiState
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
                        Button("Find a variable star") { open(.variableSearch) }
                            .buttonStyle(.borderedProminent)
                        Button("Browse standard fields") { open(.standardFields) }
                            .buttonStyle(.bordered)
                        Button("AAVSO campaigns") { open(.campaigns) }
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
