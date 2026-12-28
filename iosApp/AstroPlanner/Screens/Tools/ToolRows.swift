import SwiftUI

/// A section title with a line of explanation under it.
struct SectionHeader: View {
    let title: String
    let hint: String

    var body: some View {
        VStack(alignment: .leading, spacing: 4) {
            Text(title).font(.title3.bold()).foregroundStyle(.primary)
            Text(hint).font(.subheadline).foregroundStyle(.secondary)
        }
        .textCase(nil)
        .padding(.bottom, 4)
    }
}

/// A radio-style row: a check circle, title and detail, with optional content below.
struct SelectableRow<Below: View>: View {
    let selected: Bool
    let title: String
    let detail: String
    let onSelect: () -> Void
    @ViewBuilder let below: () -> Below

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            Button(action: onSelect) {
                HStack(spacing: 12) {
                    Image(systemName: selected ? "largecircle.fill.circle" : "circle")
                        .font(.title2)
                        .foregroundStyle(selected ? SkyColors.accent : .secondary)
                    VStack(alignment: .leading, spacing: 2) {
                        Text(title).font(.headline)
                        Text(detail).font(.subheadline).foregroundStyle(.secondary)
                    }
                    Spacer(minLength: 0)
                }
                .frame(minHeight: 56)
                .contentShape(Rectangle())
            }
            .buttonStyle(.plain)
            .accessibilityAddTraits(selected ? [.isSelected] : [])
            below().padding(.leading, 40)
        }
    }
}
