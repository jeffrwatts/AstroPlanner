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

    var body: some View {
        let viewModel = scope.viewModels.photometry()
        VStack(spacing: 0) {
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
                            let millis = state?.nightView?.time.toEpochMilliseconds() ?? Int64(Date().timeIntervalSince1970 * 1000)
                            open(.objectDetails(objectId: row.id, openedAtMillis: millis))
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
            Image(defaultPictureName(kind: .deepSky, deepSkyType: row.kind.objectType))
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
