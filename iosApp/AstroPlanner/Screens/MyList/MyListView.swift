import SwiftUI

/// The My list tab. Until saved objects and framings can be stored, it explains what will appear
/// here; the list itself follows with its own shared ViewModel. Matches Android.
struct MyListView: View {
    let openSettings: () -> Void

    var body: some View {
        Text("Objects and framings you save will appear here.")
            .font(.body)
            .multilineTextAlignment(.center)
            .foregroundStyle(.secondary)
            .padding(24)
            .frame(maxWidth: .infinity, maxHeight: .infinity)
            .navigationTitle("My list")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .topBarTrailing) {
                    Button(action: openSettings) { Image(systemName: "gearshape") }
                        .accessibilityLabel("Settings")
                }
            }
    }
}
