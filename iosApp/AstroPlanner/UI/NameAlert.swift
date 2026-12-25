import Shared
import SwiftUI

/// What a name alert is asking for: its title and the name it starts with.
struct NameRequest: Equatable {
    let title: String
    var name: String
}

extension View {
    /// Asks for a My list name in an alert. The alert closes on Save; if the shared ViewModel
    /// refuses the name, [problem] arrives and the alert opens again with the reason and the name
    /// as typed.
    func nameAlert(_ request: Binding<NameRequest?>, problem: NameProblem?, onSave: @escaping (String) -> Void, onProblemShown: @escaping () -> Void) -> some View {
        modifier(NameAlertModifier(request: request, problem: problem, onSave: onSave, onProblemShown: onProblemShown))
    }
}

private struct NameAlertModifier: ViewModifier {
    @Binding var request: NameRequest?
    let problem: NameProblem?
    let onSave: (String) -> Void
    let onProblemShown: () -> Void

    @State private var text = ""
    /// The request last saved, to reopen if the name is refused.
    @State private var lastSaved: NameRequest?

    func body(content: Content) -> some View {
        content
            .alert(request?.title ?? "", isPresented: Binding(get: { request != nil }, set: { if !$0 { request = nil } })) {
                TextField("Name", text: $text).textInputAutocapitalization(.words)
                Button("Save") {
                    lastSaved = request.map { NameRequest(title: $0.title, name: text) }
                    onProblemShown()
                    onSave(text)
                }
                Button("Cancel", role: .cancel) { onProblemShown() }
            } message: {
                if let problem { Text(problem.message) }
            }
            .onChange(of: request) { _, new in if let new { text = new.name } }
            .onChange(of: problem) { _, new in
                if new != nil, let lastSaved { request = lastSaved }
            }
    }
}

extension NameProblem {
    var message: String {
        switch self {
        case .taken: return "Another item on My list has this name."
        case .empty: return "Enter a name."
        }
    }
}
