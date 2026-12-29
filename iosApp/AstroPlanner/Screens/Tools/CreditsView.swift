import Shared
import SwiftUI

/// Where the app's data, pictures and code come from, with the credit each source asks for (#156).
/// The list itself is shared with Android (`CREDITS` in the shared module).
struct CreditsView: View {
    private let sections: [CreditSection] = CreditsKt.CREDITS

    var body: some View {
        List {
            ForEach(sections, id: \.title) { section in
                Section(section.title) {
                    ForEach(section.credits, id: \.name) { credit in
                        CreditRow(credit: credit)
                    }
                }
            }
        }
        .navigationTitle("Credits")
        .navigationBarTitleDisplayMode(.inline)
    }
}

/// A source; with a link, the whole row opens it in the browser.
private struct CreditRow: View {
    let credit: Credit
    @Environment(\.openURL) private var openURL

    var body: some View {
        if let link = credit.url, let url = URL(string: link) {
            Button { openURL(url) } label: {
                HStack {
                    details
                    Spacer(minLength: 12)
                    Image(systemName: "arrow.up.right.square").foregroundStyle(.tint)
                        .accessibilityHidden(true)
                }
            }
            .buttonStyle(.plain)
            .accessibilityHint("Opens the source's page")
        } else {
            details
        }
    }

    private var details: some View {
        VStack(alignment: .leading, spacing: 4) {
            Text(credit.name).font(.headline)
            Text(credit.provides).font(.body).foregroundStyle(.secondary)
            if let licence = credit.licence {
                Text("Licence: \(licence)").font(.body)
            }
        }
        .padding(.vertical, 4)
    }
}
