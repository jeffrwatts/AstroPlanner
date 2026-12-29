import Shared
import SwiftUI
import UniformTypeIdentifiers

/// Back up and restore (#163), over the shared BackupViewModel; the same screen as Android's. The
/// files go through the system's own export and import sheets, so the user picks the place: Files,
/// iCloud Drive, another app's folder.
struct BackupView: View {
    @State private var scope = ScreenScope()
    @State private var state: BackupUiState?
    @State private var importing = false
    @State private var exportReported = false

    var body: some View {
        let viewModel = scope.viewModels.backup()
        ScrollView {
            VStack(alignment: .leading, spacing: 16) {
                Text("Your sites, equipment, Plan, looked-up objects, photometry targets and preferences are kept only on this phone. Save them to a file somewhere safe, such as iCloud Drive, to restore them after deleting the app or on a new phone. Catalogs and pictures aren't included: the app downloads them again.")
                    .font(.body)
                Button { viewModel.export() } label: {
                    Text("Save a backup").font(.headline).frame(maxWidth: .infinity, minHeight: 44)
                }
                .buttonStyle(.borderedProminent)
                .disabled(state?.working ?? false)
                Button { importing = true } label: {
                    Text("Restore from a backup").font(.headline).frame(maxWidth: .infinity, minHeight: 44)
                }
                .buttonStyle(.bordered)
                .disabled(state?.working ?? false)
                if state?.working == true { ProgressView() }
                if let message = state?.message {
                    Text(Self.text(for: message))
                        .font(.body)
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .padding(16)
                        .background(Color(.secondarySystemBackground), in: RoundedRectangle(cornerRadius: 12))
                }
            }
            .padding(16)
        }
        .navigationTitle("Back up and restore")
        .navigationBarTitleDisplayMode(.inline)
        .task {
            for await uiState in viewModel.uiState {
                state = uiState
            }
        }
        .fileExporter(
            isPresented: Binding(
                get: { state?.export != nil },
                set: { presented in
                    // A cancelled export only dismisses the sheet; the completion below runs otherwise.
                    if !presented {
                        DispatchQueue.main.async {
                            if !exportReported { viewModel.exportFinished(outcome: .cancelled) }
                            exportReported = false
                        }
                    }
                }
            ),
            document: BackupDocument(text: state?.export?.text ?? ""),
            contentType: .json,
            defaultFilename: state?.export?.fileName
        ) { result in
            exportReported = true
            switch result {
            case .success: viewModel.exportFinished(outcome: .saved)
            case .failure: viewModel.exportFinished(outcome: .failed)
            }
        }
        .fileImporter(isPresented: $importing, allowedContentTypes: [.json, .plainText, .data]) { result in
            if case let .success(url) = result {
                viewModel.openBackup(text: Self.readText(url))
            }
        }
        .confirmationDialog(
            "Restore this backup?",
            isPresented: Binding(get: { state?.restore != nil }, set: { if !$0 { viewModel.cancelRestore() } }),
            titleVisibility: .visible
        ) {
            Button("Merge") { viewModel.restore(mode: .merge) }
            Button("Replace", role: .destructive) { viewModel.restore(mode: .replace) }
            Button("Cancel", role: .cancel) { viewModel.cancelRestore() }
        } message: {
            if let backup = state?.restore {
                Text("Saved \(backup.exportedAt.date.formatted(date: .abbreviated, time: .shortened)), with \(Self.text(for: backup.counts)).\n\nMerge keeps what's on this phone and adds what's new in the backup. Where both have the same item, the one changed last is kept.\n\nReplace makes this phone's data exactly the backup's. Anything not in the backup is removed.")
            }
        }
    }

    /// The file's text, or nil when it can't be read or is far larger than any backup.
    private static func readText(_ url: URL) -> String? {
        let scoped = url.startAccessingSecurityScopedResource()
        defer { if scoped { url.stopAccessingSecurityScopedResource() } }
        guard let data = try? Data(contentsOf: url), data.count <= 10 * 1024 * 1024 else { return nil }
        return String(data: data, encoding: .utf8)
    }

    private static func text(for message: BackupMessage) -> String {
        switch message {
        case let exported as BackupMessageExported:
            return "Backup saved, with \(text(for: exported.counts))."
        case is BackupMessageExportFailed:
            return "The backup couldn't be saved. Try again, or choose another place."
        case let restored as BackupMessageRestored:
            if restored.mode == .replace { return "Restored \(text(for: restored.counts))." }
            if restored.counts.total == 0 { return "Merged: this phone already had everything in the backup." }
            return "Merged: \(text(for: restored.counts)) added or updated."
        case is BackupMessageTooNew:
            return "That backup was made by a newer version of AstroPlanner. Update the app, then try again."
        case is BackupMessageRestoreFailed:
            return "The backup couldn't be restored. Nothing was changed."
        default:
            return "That file isn't an AstroPlanner backup."
        }
    }

    /// "2 sites, 3 equipment setups and your settings": the kinds present, in a sentence.
    private static func text(for counts: BackupCounts) -> String {
        func count(_ n: Int32, _ one: String, _ many: String) -> String? { n > 0 ? "\(n) \(n == 1 ? one : many)" : nil }
        let parts = [
            count(counts.sites, "site", "sites"),
            count(counts.equipmentSetups, "equipment setup", "equipment setups"),
            count(counts.plans, "object in your Plan", "objects in your Plan"),
            count(counts.savedObjects, "looked-up object", "looked-up objects"),
            count(counts.photometryTargets, "photometry target", "photometry targets"),
            counts.settings > 0 ? "your settings" : nil,
        ].compactMap { $0 }
        switch parts.count {
        case 0: return "nothing yet"
        case 1: return parts[0]
        default: return parts.dropLast().joined(separator: ", ") + " and " + parts.last!
        }
    }
}

/// The backup's text as a document for the export sheet.
private struct BackupDocument: FileDocument {
    static var readableContentTypes: [UTType] { [.json] }
    let text: String

    init(text: String) { self.text = text }

    init(configuration: ReadConfiguration) throws {
        text = configuration.file.regularFileContents.flatMap { String(data: $0, encoding: .utf8) } ?? ""
    }

    func fileWrapper(configuration: WriteConfiguration) throws -> FileWrapper {
        FileWrapper(regularFileWithContents: Data(text.utf8))
    }
}
