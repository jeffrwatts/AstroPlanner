import Shared
import SwiftUI

/// The Plan tab (ADR 0029): the objects saved from Objects and Photometry, with the same site, date,
/// time and Moon header as those tabs (site and time are shared), those up first. Swipe left to remove, with Undo. Matches Android over
/// the same shared ViewModel.
struct MyListView: View {
    let open: (Route) -> Void
    /// Shows another tab: the empty list's buttons go to Objects and Photometry.
    var selectTab: (AppTab) -> Void = { _ in }

    @State private var scope = ScreenScope()
    @State private var state: MyListUiState?
    @State private var pickingDate = false

    var body: some View {
        let viewModel = scope.viewModels.myList()
        VStack(spacing: 0) {
            // An empty list hides the night controls, so the welcome and its buttons fit on screen.
            if let view = state?.nightView, let zoneId = state?.timeZoneId, state?.rows?.isEmpty == false {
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
        .sheet(isPresented: $pickingDate) {
            if let view = state?.nightView, let zoneId = state?.timeZoneId {
                NightDatePicker(initial: view.eveningDate(zone: Kotlinx_datetimeTimeZone.companion.of(zoneId: zoneId)), zoneId: zoneId) { date in
                    viewModel.selectNight(date: date)
                }
                .presentationDetents([.medium, .large])
            }
        }
        .overlay(alignment: .bottom) {
            if let name = state?.removedName {
                UndoBanner(text: "\(name) removed from Plan") { viewModel.undoRemove() }
                    .padding(16)
                    .transition(.move(edge: .bottom).combined(with: .opacity))
                    // A new removal restarts the wait; the banner goes after ten seconds.
                    .task(id: name) {
                        try? await Task.sleep(for: .seconds(10))
                        if !Task.isCancelled { viewModel.removalShown() }
                    }
            }
        }
        .animation(.default, value: state?.removedName)
        .navigationTitle("Plan")
        .navigationBarTitleDisplayMode(.inline)
        .task {
            for await uiState in viewModel.uiState {
                state = uiState
            }
        }
    }

    @ViewBuilder
    private func list(_ viewModel: MyListViewModel) -> some View {
        Group {
            if let rows = state?.rows {
                if rows.isEmpty {
                    EmptyState(
                        title: "Your targets",
                        message: "Your curated list of objects and stars to image or measure, with what’s up listed first and when the rest rise."
                    ) {
                        ExampleBookmark(
                            caption: "Open any object or star, then tap the bookmark at the top.",
                            description: "The top of an object’s page: its name, with the bookmark button at the top right circled, above its picture."
                        )
                        EmptyStateButton(title: "Browse objects", prominent: true) { selectTab(.sky) }
                            .padding(.top, 8)
                        EmptyStateButton(title: "Go to Photometry") { selectTab(.photometry) }
                    }
                } else {
                    List {
                        ForEach(rows, id: \.objectId) { row in
                            Button {
                                // Every entry opens its details at the time shown, as from Tonight, framed
                                // or not; Field of view is one tap from there.
                                let millis = state?.nightView?.time.toEpochMilliseconds() ?? Int64(Date().timeIntervalSince1970 * 1000)
                                open(.objectDetails(objectId: row.objectId, openedAtMillis: millis))
                            } label: {
                                MyListRowView(row: row, zoneId: state?.timeZoneId)
                            }
                            .buttonStyle(.plain)
                            // A full swipe removes at once; Undo puts it back. VoiceOver gets it as an action.
                            .swipeActions(edge: .trailing, allowsFullSwipe: true) {
                                Button("Remove") { viewModel.remove(objectId: row.objectId) }.tint(.indigo)
                            }
                        }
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

/// Thumbnail, name, what it is, transit and the chosen setup; then Alt/Az, or below the horizon,
/// dimmed, when it rises.
private struct MyListRowView: View {
    let row: MyListRow
    let zoneId: String?

    var body: some View {
        HStack(spacing: 12) {
            let fallback = Image(defaultPictureName(kind: row.kind, deepSkyType: row.deepSkyType)).resizable().scaledToFill()
            RemoteImage(url: row.thumbnailUrl) { fallback }
                .clipShape(RoundedRectangle(cornerRadius: 8))
                .frame(width: 56, height: 56)
            VStack(alignment: .leading, spacing: 2) {
                Text(row.name).font(.headline)
                if let detail = row.description_, !detail.isEmpty {
                    Text(detail).font(.subheadline).foregroundStyle(.secondary)
                }
                if let transit = row.transit, let zoneId {
                    Text("Transit \(SkyClock(zoneId: zoneId).time(transit))").font(.subheadline).foregroundStyle(.secondary)
                }
                if let setup = row.setupName {
                    Text("Setup: \(setup)").font(.subheadline).foregroundStyle(SkyColors.accent)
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
        // Below the horizon at the time shown: dimmed, but still readable and tappable.
        .opacity(row.position != nil && !row.isUp ? 0.6 : 1)
    }
}
