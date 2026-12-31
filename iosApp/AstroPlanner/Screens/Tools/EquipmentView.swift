import Shared
import SwiftUI
import UIKit

/// The equipment setups, one of them selected, and the form to add one; the same as Android's
/// Equipment screen over the shared EquipmentViewModel.
struct EquipmentView: View {
    /// Field of view's Add equipment: the form opens straight away, and [close] runs once it closes.
    var addNew = false
    var close: () -> Void = {}

    @State private var scope = ScreenScope()
    @State private var state: EquipmentUiState?
    @State private var confirmDeleteSetup: EquipmentSetup?
    @State private var formShown = false

    var body: some View {
        let viewModel = scope.viewModels.equipment()
        List {
            if let state { equipmentSection(state, viewModel) }
        }
        .navigationTitle("Equipment")
        .navigationBarTitleDisplayMode(.inline)
        .task {
            if addNew && !formShown { viewModel.openEquipmentForm() }
            for await uiState in viewModel.uiState {
                state = uiState
                // Adding from Field of view: back there once the form has opened and closed, saved or not.
                if addNew {
                    if uiState.form != nil { formShown = true } else if formShown { close() }
                }
            }
        }
        // The form is open while the shared state holds one; closing the sheet dismisses it there.
        .sheet(isPresented: Binding(get: { state?.form != nil }, set: { if !$0 { viewModel.dismissEquipmentForm() } })) {
            if let form = state?.form {
                EquipmentFormView(form: form, picker: state?.picker, suggestions: state?.suggestions, viewModel: viewModel)
            }
        }
        .confirmationDialog("Delete \(confirmDeleteSetup?.name ?? "")?", isPresented: Binding(get: { confirmDeleteSetup != nil }, set: { if !$0 { confirmDeleteSetup = nil } }), titleVisibility: .visible) {
            Button("Delete", role: .destructive) {
                if let setup = confirmDeleteSetup { viewModel.deleteSetup(setupId: setup.id) }
            }
        }
    }

    private func equipmentSection(_ state: EquipmentUiState, _ viewModel: EquipmentViewModel) -> some View {
        Section {
            ForEach(state.setups, id: \.id) { setup in
                SelectableRow(selected: setup.id == state.activeSetupId, title: setup.name,
                              detail: "\(setupParts(setup))\n\(fieldText(setup.fieldOfView))",
                              onSelect: { viewModel.selectSetup(setupId: setup.id) }) { EmptyView() }
                    .swipeActions { Button("Delete", role: .destructive) { confirmDeleteSetup = setup } }
                    .contextMenu { Button("Delete", role: .destructive) { confirmDeleteSetup = setup } }
            }
            Button("Add equipment") { viewModel.openEquipmentForm() }.font(.headline).frame(minHeight: 44)
        } header: {
            SectionHeader(title: "Equipment", hint: "The selected setup sets the camera frame on field-of-view images.")
        }
    }
}

// MARK: Forms

/// Add a setup. The text lives here so typing never waits on the shared state; each change is sent
/// up for validation, and a pick from the equipment list fills the fields once.
private struct EquipmentFormView: View {
    let viewModel: EquipmentViewModel
    let form: EquipmentForm
    let picker: EquipmentPicker?
    let suggestions: EquipmentSuggestions?
    @State private var fields: [String]
    @FocusState private var focused: Int?

    private static let labels = ["Name", "Telescope", "Focal length (mm)", "Factor (1 = none)",
                                 "Camera", "Pixel size (µm)", "Width (pixels)", "Height (pixels)", "Reducer or Barlow"]

    init(form: EquipmentForm, picker: EquipmentPicker?, suggestions: EquipmentSuggestions?, viewModel: EquipmentViewModel) {
        self.form = form
        self.picker = picker
        self.suggestions = suggestions
        self.viewModel = viewModel
        _fields = State(initialValue: Self.fields(of: form))
    }

    private static func fields(of form: EquipmentForm) -> [String] {
        [form.name, form.telescope, form.focalLength, form.reducerFactor,
         form.camera, form.pixelSize, form.widthPixels, form.heightPixels, form.reducer]
    }

    var body: some View {
        NavigationStack {
            Form {
                Section {
                    VStack(alignment: .leading, spacing: 4) {
                        Text("Field of view").font(.subheadline).foregroundStyle(.secondary)
                        if let fov = form.fieldOfView {
                            Text(fieldText(fov)).font(.title3.weight(.semibold))
                        } else {
                            Text("Choose or type a telescope and camera to see the field.")
                        }
                    }
                    .padding(.vertical, 4)
                    if let error = form.error {
                        Text(equipmentErrorText(error)).foregroundStyle(.red)
                    }
                    field(0)
                }
                Section {
                    autocompleteField(1, kind: .telescope)
                    field(2)
                    autocompleteField(8, kind: .reducer)
                    field(3)
                } header: {
                    Text("Telescope")
                } footer: {
                    Text("Type to see matches, or tap the list icon.")
                }
                Section {
                    autocompleteField(4, kind: .camera)
                    field(5)
                    HStack(spacing: 16) { field(6); field(7) }
                } header: {
                    Text("Camera")
                } footer: {
                    Text("Type to see matches, or tap the list icon.")
                }
            }
            .navigationTitle("Add equipment")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Cancel") { viewModel.dismissEquipmentForm() } }
                ToolbarItem(placement: .confirmationAction) { Button("Save") { send(); viewModel.saveEquipmentForm() } }
            }
            .onChange(of: fields) { send() }
            // A pick from the equipment list fills the form in the ViewModel; take its fields.
            .onChange(of: form.fillCount) { fields = Self.fields(of: form) }
            .sheet(isPresented: Binding(get: { picker != nil }, set: { if !$0 { viewModel.dismissEquipmentPicker() } })) {
                if let picker {
                    EquipmentPickerView(picker: picker, viewModel: viewModel)
                }
            }
        }
    }

    private func field(_ i: Int) -> some View {
        FormField(label: Self.labels[i], text: $fields[i], isError: isError(i),
                  keyboard: [2, 3, 5].contains(i) ? .decimalPad : [6, 7].contains(i) ? .numberPad : .default)
            .focused($focused, equals: i)
    }

    /**
     * The telescope or camera field: typing lists matching equipment under it, a tap fills the
     * section, and text that matches nothing stays as typed. The list icon opens the whole list.
     */
    @ViewBuilder
    private func autocompleteField(_ i: Int, kind: EquipmentKind) -> some View {
        // Only typing asks for suggestions; a pick replacing the text does not.
        let typed = Binding(get: { fields[i] }, set: { fields[i] = $0; viewModel.suggestEquipment(kind: kind, query: $0) })
        HStack(alignment: .bottom) {
            FormField(label: Self.labels[i], text: typed, isError: false)
                .focused($focused, equals: i)
            Button {
                viewModel.dismissEquipmentSuggestions()
                viewModel.openEquipmentPicker(kind: kind)
            } label: {
                Image(systemName: "list.bullet").frame(minWidth: 44, minHeight: 44)
            }
            .buttonStyle(.borderless)
            .accessibilityLabel(chooseTitle(kind))
        }
        if focused == i, let suggestions, suggestions.kind == kind {
            ForEach(suggestions.results, id: \.id) { entry in
                Button {
                    viewModel.chooseEquipment(entry: entry)
                    focused = nil
                } label: {
                    VStack(alignment: .leading, spacing: 2) {
                        Text(entry.name).font(.headline).foregroundStyle(.primary)
                        Text(pickerDetail(entry)).font(.subheadline).foregroundStyle(.secondary)
                    }
                    .frame(maxWidth: .infinity, minHeight: 44, alignment: .leading)
                    .padding(.leading, 12)
                }
                .listRowBackground(Color(.tertiarySystemGroupedBackground))
            }
        }
    }

    private func isError(_ i: Int) -> Bool {
        switch form.error {
        case .nameBlank: return i == 0
        case .focalLengthInvalid: return i == 2
        case .reducerInvalid: return i == 3
        case .pixelSizeInvalid: return i == 5
        case .resolutionInvalid: return i == 6 || i == 7
        default: return false
        }
    }

    private func send() {
        viewModel.updateEquipmentForm(form: EquipmentForm(
            name: fields[0], telescope: fields[1], focalLength: fields[2], reducer: fields[8], reducerFactor: fields[3],
            camera: fields[4], pixelSize: fields[5], widthPixels: fields[6], heightPixels: fields[7], error: form.error,
            fillCount: form.fillCount))
    }
}

/** The equipment list over the form: search, then tap an entry to fill the form. */
private struct EquipmentPickerView: View {
    let picker: EquipmentPicker
    let viewModel: EquipmentViewModel
    @State private var query = ""

    var body: some View {
        NavigationStack {
            List {
                if picker.results.isEmpty {
                    Text("No match. Close the list and type the numbers in instead.")
                }
                ForEach(picker.results, id: \.id) { entry in
                    Button { viewModel.chooseEquipment(entry: entry) } label: {
                        VStack(alignment: .leading, spacing: 2) {
                            Text(entry.name).font(.headline).foregroundStyle(.primary)
                            Text(pickerDetail(entry)).font(.subheadline).foregroundStyle(.secondary)
                        }
                        .frame(minHeight: 44)
                    }
                }
            }
            .searchable(text: $query, placement: .navigationBarDrawer(displayMode: .always), prompt: "Search by brand or model")
            .autocorrectionDisabled()
            .textInputAutocapitalization(.never)
            .onChange(of: query) { viewModel.updateEquipmentPickerQuery(query: query) }
            .navigationTitle(title)
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Close") { viewModel.dismissEquipmentPicker() } }
            }
        }
    }

    private var title: String { chooseTitle(picker.kind) }
}

private func chooseTitle(_ kind: EquipmentKind) -> String {
    switch kind {
    case .camera: return "Choose camera"
    case .reducer: return "Choose reducer or Barlow"
    default: return "Choose telescope"
    }
}

/**
 * "2032 mm · Schmidt-Cassegrain · 203.2 mm aperture", "3.76 µm · 6248 × 4176 · IMX571 color",
 * "0.63× reducer · for Celestron C8, Celestron C11".
 */
private func pickerDetail(_ entry: CatalogEntry) -> String {
    let n = { (v: Double) in NumbersKt.formatFactor(value: v) }
    if let r = entry as? CatalogReducer {
        let kind = "\(n(r.factor))× \(r.isBarlow ? "Barlow" : "reducer")"
        return r.fits.isEmpty ? kind : "\(kind) · for \(r.fits.joined(separator: ", "))"
    }
    if let t = entry as? CatalogTelescope {
        let focal = "\(n(t.focalLengthMillimeters)) mm · \(t.designName)"
        guard let aperture = t.apertureMillimeters?.doubleValue else { return focal }
        return "\(focal) · \(n(aperture)) mm aperture"
    }
    if let c = entry as? CatalogCamera {
        return "\(n(c.pixelSizeMicrometers)) µm · \(c.widthPixels) × \(c.heightPixels) · \(c.sensor) \(c.isColor ? "color" : "mono")"
    }
    if let s = entry as? CatalogSmartTelescope {
        return "\(n(s.focalLengthMillimeters)) mm · Smart telescope · \(s.sensor) \(n(s.pixelSizeMicrometers)) µm · \(s.widthPixels) × \(s.heightPixels)"
    }
    return ""
}

private struct FormField: View {
    let label: String
    @Binding var text: String
    let isError: Bool
    var keyboard: UIKeyboardType = .default

    var body: some View {
        VStack(alignment: .leading, spacing: 2) {
            Text(label).font(.subheadline).foregroundStyle(isError ? .red : .secondary)
            TextField(label, text: $text)
                .keyboardType(keyboard)
                .autocorrectionDisabled()
                .textInputAutocapitalization(keyboard == .default && label != "Name" ? .never : .words)
                .font(.body)
        }
    }
}

// MARK: Text

private func equipmentErrorText(_ error: EquipmentFormError) -> String {
    switch error {
    case .nameBlank: return "Enter a name."
    case .focalLengthInvalid: return "Enter the telescope's focal length in millimeters."
    case .reducerInvalid: return "Enter the reducer or Barlow factor, or 1 for none."
    case .pixelSizeInvalid: return "Enter the camera's pixel size in micrometers."
    case .resolutionInvalid: return "Enter the sensor's width and height in pixels."
    }
}

/// "Celestron C8 · 0.63× · ZWO ASI 294MC Pro"; the reducer only when there is one.
private func setupParts(_ setup: EquipmentSetup) -> String {
    [setup.telescope.isEmpty ? nil : setup.telescope,
     setup.reducerFactor == 1 ? nil : "\(NumbersKt.formatFactor(value: setup.reducerFactor))×",
     setup.camera.isEmpty ? nil : setup.camera].compactMap { $0 }.joined(separator: " · ")
}

/// "0.86° × 0.58° · 0.75″/px"
private func fieldText(_ fov: AstroFieldOfView) -> String {
    "\(NumbersKt.formatFieldSize(fov: fov)) · \(NumbersKt.formatPixelScale(fov: fov))″/px"
}
