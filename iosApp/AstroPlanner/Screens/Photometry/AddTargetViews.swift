import Shared
import SwiftUI

/// Adding to the Photometry tab, one screen per source, each shaped to its size: about 16,000 variable
/// stars are searched by name; the 24 standard fields are listed whole. A result is added with its Add
/// button, or opened in the details screen, which can add it too. Matches Android over the same shared
/// ViewModel.
struct AddPhotometryTargetsView: View {
    let kind: PhotometryKind
    let open: (Route) -> Void

    @State private var scope = ScreenScope()
    @State private var state: AddPhotometryTargetsUiState?

    var body: some View {
        let viewModel = scope.viewModels.addPhotometryTargets(kind: kind)
        let variables = kind == .variable
        VStack(spacing: 0) {
            if variables {
                TargetSearchField(query: state?.query ?? "", hint: "Variable star name, e.g. DY Peg") { viewModel.search(text: $0) }
            }
            if let message {
                Text(message)
                    .font(.body)
                    .multilineTextAlignment(.center)
                    .foregroundStyle(.secondary)
                    .padding(24)
                    .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .top)
            } else {
                List(state?.matches ?? [], id: \.id) { match in
                    HStack(spacing: 0) {
                        Button { openObject(match.id) } label: { MatchRow(match: match) }
                            .buttonStyle(.plain)
                        AddOrAdded(name: match.name, added: match.inPhotometry) { viewModel.add(id: match.id) }
                    }
                }
                .listStyle(.plain)
            }
        }
        .navigationTitle(variables ? "Variable stars" : "Standard fields")
        .navigationBarTitleDisplayMode(.inline)
        .task {
            for await uiState in viewModel.uiState {
                state = uiState
            }
        }
    }

    private var message: String? {
        guard let state else { return "Downloading the list of variable stars and fields…" }
        switch state.listStatus {
        case .loading: return "Downloading the list of variable stars and fields…"
        case .unavailable: return "The list of variable stars and fields downloads the next time you open this screen online. After that, it works offline."
        default: break
        }
        if kind == .variable && !state.isSearching {
            return "Type a name to search about 16,000 variable stars you can time: δ Scuti, RR Lyrae, Cepheids and eclipsing binaries."
        }
        return state.matches.isEmpty ? "No variable star in the list matches." : nil
    }

    private func openObject(_ id: String) {
        open(.objectDetails(objectId: id, openedAtMillis: Int64(Date().timeIntervalSince1970 * 1000)))
    }
}

/// AAVSO's current campaigns (ADR 0038), the third way to add: few enough to list whole.
struct CampaignsView: View {
    let open: (Route) -> Void

    @State private var scope = ScreenScope()
    @State private var state: CampaignsUiState?

    var body: some View {
        let viewModel = scope.viewModels.campaigns()
        CampaignList(state: state) { open(.campaign(campaignId: $0)) }
            .navigationTitle("AAVSO campaigns")
            .navigationBarTitleDisplayMode(.inline)
            .task {
                for await uiState in viewModel.uiState {
                    state = uiState
                }
            }
    }
}

/// A result's Add button, or a tick once it is in the Photometry tab. Removing stays on the details
/// screen, so a tap on the tick can't take a target away.
struct AddOrAdded: View {
    let name: String
    let added: Bool
    let add: () -> Void

    var body: some View {
        if added {
            Image(systemName: "checkmark.circle.fill")
                .font(.title2)
                .foregroundStyle(.tint)
                .frame(width: 44, height: 44)
                .accessibilityLabel("In Photometry")
        } else {
            Button(action: add) {
                Image(systemName: "plus.circle")
                    .font(.title2)
                    .frame(width: 44, height: 44)
            }
            .buttonStyle(.borderless)
            .accessibilityLabel("Add \(name)")
        }
    }
}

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
                if !match.summary.isEmpty {
                    Text(match.summary).font(.subheadline).foregroundStyle(.secondary)
                }
            }
            Spacer(minLength: 12)
        }
        .frame(minHeight: 64)
        .contentShape(Rectangle())
    }
}
