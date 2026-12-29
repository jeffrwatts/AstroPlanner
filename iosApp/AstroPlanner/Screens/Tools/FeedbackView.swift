import Shared
import SwiftUI

/// Tools › Send feedback, or Report a problem from a photometry target's details ([objectId] names
/// it), over the shared FeedbackViewModel; the same screen as Android's. The list under the text says
/// what is sent with it.
struct FeedbackView: View {
    let objectId: String?
    let openedAtMillis: Int64?
    let close: () -> Void

    @State private var scope = ScreenScope()
    @State private var state: FeedbackUiState?
    @State private var text = ""

    var body: some View {
        let viewModel = makeViewModel()
        ScrollView {
            VStack(alignment: .leading, spacing: 16) {
                switch state?.status {
                case .sent:
                    done("Thanks. Your feedback was sent, or will be once you're online.")
                case .notSentInDevelopment:
                    done("Development builds don't send feedback.")
                default:
                    if let name = state?.subjectName {
                        Text("About \(name)").font(.title2.bold())
                    }
                    ZStack(alignment: .topLeading) {
                        TextEditor(text: $text)
                            .frame(minHeight: 160)
                            .scrollContentBackground(.hidden)
                            .padding(8)
                            .background(Color(.secondarySystemBackground), in: RoundedRectangle(cornerRadius: 12))
                            .accessibilityLabel("What happened, or what looks wrong?")
                            .onChange(of: text) { _, new in viewModel.edit(text: new) }
                        if text.isEmpty {
                            Text("What happened, or what looks wrong?")
                                .foregroundStyle(.secondary)
                                .padding(16)
                                .allowsHitTesting(false)
                        }
                    }
                    Text("Sent with it").font(.headline)
                    VStack(alignment: .leading, spacing: 6) {
                        ForEach(state?.attached ?? [], id: \.self) { info in
                            Text("• " + Self.label(info))
                        }
                    }
                    Text("Please leave out your name, email and location.").font(.subheadline)
                    Button { viewModel.send() } label: {
                        Text("Send").font(.headline).frame(maxWidth: .infinity, minHeight: 44)
                    }
                    .buttonStyle(.borderedProminent)
                    .disabled(!(state?.canSend ?? false))
                }
            }
            .padding(16)
        }
        .navigationTitle(objectId == nil ? "Send feedback" : "Report a problem")
        .navigationBarTitleDisplayMode(.inline)
        .task {
            for await uiState in viewModel.uiState {
                state = uiState
            }
        }
    }

    private func makeViewModel() -> FeedbackViewModel {
        if let objectId, let openedAtMillis {
            return scope.viewModels.starFeedback(objectId: objectId, openedAtEpochMillis: openedAtMillis)
        }
        return scope.viewModels.feedback()
    }

    private func done(_ message: String) -> some View {
        VStack(alignment: .leading, spacing: 16) {
            Text(message).font(.title3)
            Button(action: close) {
                Text("Done").font(.headline).frame(maxWidth: .infinity, minHeight: 44)
            }
            .buttonStyle(.borderedProminent)
        }
    }

    private static func label(_ info: AttachedInfo) -> String {
        switch info {
        case .appAndScreens: "The app version, your phone model and the screens you opened"
        case .siteTime: "Your site's time zone and the time shown, not where it is"
        case .starDetails: "Its AAVSO chart, its stars and any predicted times"
        case .fieldOfView: "The field of view of the setup chosen for it"
        }
    }
}
