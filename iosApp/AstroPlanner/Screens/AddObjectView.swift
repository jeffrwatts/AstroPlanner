import Shared
import SwiftUI

/// Looks up an object outside the catalog by name and saves it to my objects (ADR 0021). The
/// lookup is explicit (the button or the keyboard's search key), since each one reaches outside
/// services. Matches Android over the shared AddObjectViewModel.
struct AddObjectView: View {
    let query: String
    /// Opens a saved object's details in place of this screen, so Back returns to Sky Tonight.
    let onSaved: (String) -> Void
    let onOpenExisting: (String) -> Void

    @State private var scope = ScreenScope()
    @State private var state: AddObjectUiState?
    @FocusState private var queryFocused: Bool

    var body: some View {
        let viewModel = scope.viewModels.addObject(query: query)
        ScrollView {
            if let state {
                VStack(alignment: .leading, spacing: 12) {
                    Text("Find an object that isn't in the catalog by its catalog ID or common name, such as Arp 273, Sh2-155 or Cave Nebula.")
                    VStack(alignment: .leading, spacing: 4) {
                        Text("Catalog ID or name").font(.subheadline).foregroundStyle(.secondary)
                        TextField("Catalog ID or name", text: Binding(get: { state.query }, set: { viewModel.setQuery(query: $0) }))
                            .textInputAutocapitalization(.never)
                            .autocorrectionDisabled()
                            .submitLabel(.search)
                            .focused($queryFocused)
                            .onSubmit { viewModel.lookUp() }
                            .padding(12)
                            .background(RoundedRectangle(cornerRadius: 10).stroke(.secondary.opacity(0.5)))
                    }
                    Button {
                        queryFocused = false
                        viewModel.lookUp()
                    } label: {
                        Group {
                            if state.isLooking { ProgressView() } else { Text("Look up").font(.headline) }
                        }
                        .frame(maxWidth: .infinity, minHeight: 44)
                    }
                    .buttonStyle(.borderedProminent)
                    .disabled(state.query.trimmingCharacters(in: .whitespaces).isEmpty || state.isLooking)
                    if let found = state.result as? LookupResultFound {
                        FoundCard(obj: found.obj, state: state, viewModel: viewModel, onOpenExisting: onOpenExisting)
                    } else if let result = state.result {
                        Text(failureText(result))
                    }
                }
                .font(.body)
                .padding(16)
            }
        }
        .navigationTitle("Add an object")
        .navigationBarTitleDisplayMode(.inline)
        .task {
            for await uiState in viewModel.uiState {
                state = uiState
                if let id = uiState.savedId {
                    viewModel.savedHandled()
                    onSaved(id)
                }
            }
        }
    }
}

private struct FoundCard: View {
    let obj: FoundObject
    let state: AddObjectUiState
    let viewModel: AddObjectViewModel
    let onOpenExisting: (String) -> Void

    var body: some View {
        VStack(alignment: .leading, spacing: 6) {
            Text(obj.designation).font(.title2.bold())
            Text([obj.subType.isEmpty ? nil : obj.subType, obj.constellation].compactMap { $0 }.joined(separator: " · "))
                .font(.headline).foregroundStyle(.secondary)
            Text("RA \(CoordinatesKt.formatRightAscension(hours: obj.rightAscensionHours)) · Dec \(CoordinatesKt.formatDeclination(degrees: obj.declinationDegrees))")
            if !obj.otherNames.isEmpty {
                Text("Also: \(obj.otherNames.prefix(6).joined(separator: ", "))").font(.subheadline).foregroundStyle(.secondary)
            }
            Text("Found by \(sourceName(obj.source))").font(.subheadline).foregroundStyle(.secondary)
            if let existing = state.existingId {
                Text(state.existingIsCatalog ? "This object is already in the catalog." : "You've already saved this object.")
                    .padding(.top, 8)
                Button { onOpenExisting(existing) } label: { Text("Open it").font(.headline).frame(maxWidth: .infinity, minHeight: 44) }
                    .buttonStyle(.borderedProminent)
            } else {
                VStack(alignment: .leading, spacing: 4) {
                    Text("Save as").font(.subheadline).foregroundStyle(.secondary)
                    TextField(obj.designation, text: Binding(get: { state.name }, set: { viewModel.setName(name: $0) }))
                        .padding(12)
                        .background(RoundedRectangle(cornerRadius: 10).stroke(.secondary.opacity(0.5)))
                }
                .padding(.top, 8)
                Button { viewModel.save() } label: { Text("Save to my objects").font(.headline).frame(maxWidth: .infinity, minHeight: 44) }
                    .buttonStyle(.borderedProminent)
                    .disabled(state.isSaving)
            }
        }
        .padding(16)
        .background(RoundedRectangle(cornerRadius: 14).fill(Color(white: 0.12)))
    }
}

private func failureText(_ result: LookupResult) -> String {
    switch result {
    case is LookupResultNotFound: return "No object by that name was found. Check the spelling, or try its catalog ID."
    case is LookupResultInvalidName: return "Names can use letters, digits, spaces and + - . ' ( ) [ ] _ / * :, up to 64 characters."
    case is LookupResultTooManyLookups: return "Too many lookups for now. Try again in a little while."
    case is LookupResultOffline: return "Couldn't reach the lookup service. Check your connection."
    default: return "The lookup service isn't answering right now. Try again later."
    }
}

private func sourceName(_ source: String) -> String {
    switch source {
    case "catalog": return "AstroPlanner's catalog"
    case "openngc": return "OpenNGC"
    case "simbad": return "SIMBAD (CDS)"
    case "sesame": return "SIMBAD / Sesame (CDS)"
    case "ned": return "NED (IPAC)"
    default: return source
    }
}
