import Shared
import SwiftUI

/// The My list tab (ADR 0029): saved objects and framings, newest first. Swipe left to remove,
/// with Undo. Matches Android over the same shared ViewModel.
struct MyListView: View {
    let open: (Route) -> Void
    let openSettings: () -> Void

    @State private var scope = ScreenScope()
    @State private var state: MyListUiState?

    var body: some View {
        let viewModel = scope.viewModels.myList()
        Group {
            if let rows = state?.rows {
                if rows.isEmpty {
                    Text("Nothing saved yet. Open an object and tap the bookmark to save it here.")
                        .font(.body)
                        .multilineTextAlignment(.center)
                        .foregroundStyle(.secondary)
                        .padding(24)
                        .frame(maxWidth: .infinity, maxHeight: .infinity)
                } else {
                    List {
                        ForEach(rows, id: \.id) { row in
                            Button {
                                // A framing opens straight into the field of view, restored; an object
                                // opens its details, for now (the list has no night or time of its own yet).
                                if row.isFraming {
                                    open(.fieldOfView(objectId: row.objectId, framingItemId: row.id))
                                } else {
                                    open(.objectDetails(objectId: row.objectId, openedAtMillis: Int64(Date().timeIntervalSince1970 * 1000)))
                                }
                            } label: {
                                MyListRowView(row: row)
                            }
                            .buttonStyle(.plain)
                            // A full swipe removes at once; Undo puts it back. VoiceOver gets it as an action.
                            .swipeActions(edge: .trailing, allowsFullSwipe: true) {
                                Button("Remove") { viewModel.remove(id: row.id) }.tint(.indigo)
                            }
                        }
                    }
                    .listStyle(.plain)
                }
            } else {
                ProgressView()
            }
        }
        .overlay(alignment: .bottom) {
            if let name = state?.removedName {
                UndoBanner(text: "\(name) removed from My list") { viewModel.undoRemove() }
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
        .navigationTitle("My list")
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
}

/// Thumbnail, name, what it is, and the chosen setup.
private struct MyListRowView: View {
    let row: MyListRow

    var body: some View {
        HStack(spacing: 12) {
            let fallback = Image(defaultPictureName(kind: row.kind, deepSkyType: row.deepSkyType)).resizable().scaledToFill()
            RemoteImage(url: row.thumbnailUrl) { fallback }
                .clipShape(RoundedRectangle(cornerRadius: 8))
                .frame(width: 56, height: 56)
            VStack(alignment: .leading, spacing: 2) {
                Text(row.name).font(.headline)
                let detail = [row.description_, row.isFraming ? "Framing" : nil].compactMap { $0 }.joined(separator: " · ")
                if !detail.isEmpty {
                    Text(detail).font(.subheadline).foregroundStyle(.secondary)
                }
                if let setup = row.setupName {
                    Text("Setup: \(setup)").font(.subheadline).foregroundStyle(SkyColors.accent)
                }
            }
            Spacer(minLength: 0)
        }
        .frame(minHeight: 64)
        .contentShape(Rectangle())
    }
}
