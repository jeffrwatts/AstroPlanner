import Shared
import SwiftUI
import UIKit

/// Observing site, equipment, minimum altitude, and About; the same sections as Android's
/// Settings over the shared SettingsViewModel.
struct SettingsView: View {
    @State private var scope = ScreenScope()
    @State private var state: SettingsUiState?
    @State private var confirmDeleteSite: ObservingSite?
    @State private var confirmDeleteSetup: EquipmentSetup?

    var body: some View {
        let viewModel = scope.viewModels.settings()
        List {
            if let state {
                siteSection(state, viewModel)
                equipmentSection(state, viewModel)
                observingSection(state, viewModel)
                aboutSection
            }
        }
        .navigationTitle("Settings")
        .navigationBarTitleDisplayMode(.inline)
        .task {
            for await uiState in viewModel.uiState {
                state = uiState
            }
        }
        // The forms are open while the shared state holds one; closing the sheet dismisses it there.
        .sheet(isPresented: Binding(get: { state?.siteForm != nil }, set: { if !$0 { viewModel.dismissSiteForm() } })) {
            if let form = state?.siteForm {
                SiteFormView(form: form, canUseDevicePosition: state?.lastDeviceFix != nil, viewModel: viewModel)
            }
        }
        .sheet(isPresented: Binding(get: { state?.equipmentForm != nil }, set: { if !$0 { viewModel.dismissEquipmentForm() } })) {
            if let form = state?.equipmentForm {
                EquipmentFormView(form: form, picker: state?.equipmentPicker, suggestions: state?.equipmentSuggestions, viewModel: viewModel)
            }
        }
        .confirmationDialog("Delete \(confirmDeleteSite?.name ?? "")?", isPresented: Binding(get: { confirmDeleteSite != nil }, set: { if !$0 { confirmDeleteSite = nil } }), titleVisibility: .visible) {
            Button("Delete", role: .destructive) {
                if let site = confirmDeleteSite { viewModel.deleteSite(siteId: site.id) }
            }
        }
        .confirmationDialog("Delete \(confirmDeleteSetup?.name ?? "")?", isPresented: Binding(get: { confirmDeleteSetup != nil }, set: { if !$0 { confirmDeleteSetup = nil } }), titleVisibility: .visible) {
            Button("Delete", role: .destructive) {
                if let setup = confirmDeleteSetup { viewModel.deleteSetup(setupId: setup.id) }
            }
        }
    }

    // MARK: Sections

    private func siteSection(_ state: SettingsUiState, _ viewModel: SettingsViewModel) -> some View {
        let deviceSelected = state.activeSite is ActiveSiteDeviceLocation
        let savedId = (state.activeSite as? ActiveSiteSaved)?.site.id
        return Section {
            SelectableRow(selected: deviceSelected, title: "Current location",
                          detail: state.lastDeviceFix.map(fixDetail) ?? "No position yet",
                          onSelect: { viewModel.selectDeviceLocation() }) {
                if deviceSelected { LocationStatusView(status: state.locationStatus, viewModel: viewModel) }
            }
            ForEach(state.savedSites, id: \.id) { site in
                SelectableRow(selected: site.id == savedId, title: site.name,
                              detail: "\(NumbersKt.formatCoordinates(location: site.location)) · \(site.timeZoneId)",
                              onSelect: { viewModel.selectSite(siteId: site.id) }) { EmptyView() }
                    .swipeActions { Button("Delete", role: .destructive) { confirmDeleteSite = site } }
                    .contextMenu { Button("Delete", role: .destructive) { confirmDeleteSite = site } }
            }
            Button("Add site") { viewModel.openSiteForm() }.font(.headline).frame(minHeight: 44)
        } header: {
            SectionHeader(title: "Observing site", hint: "Rise, set and twilight times are shown in the selected site's time zone.")
        }
    }

    private func equipmentSection(_ state: SettingsUiState, _ viewModel: SettingsViewModel) -> some View {
        Section {
            ForEach(state.equipmentSetups, id: \.id) { setup in
                SelectableRow(selected: setup.id == state.activeSetupId?.int64Value, title: setup.name,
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

    /// − 30° +, in 5° steps: large targets rather than a fine slider.
    private func observingSection(_ state: SettingsUiState, _ viewModel: SettingsViewModel) -> some View {
        let range = ObservingPreferencesRepositoryCompanion.shared.MINIMUM_ALTITUDE_RANGE
        let lowest = (range.start as? NSNumber)?.doubleValue ?? 0
        let highest = (range.endInclusive as? NSNumber)?.doubleValue ?? 90
        let degrees = state.minimumAltitudeDegrees
        return Section {
            HStack {
                Text("Minimum altitude").font(.headline)
                Spacer()
                Button { viewModel.changeMinimumAltitude(deltaDegrees: -5) } label: { Text("−").font(.title2).frame(minWidth: 44, minHeight: 44) }
                    .buttonStyle(.bordered)
                    .disabled(degrees <= lowest)
                    .accessibilityLabel("Lower the minimum altitude")
                Text("\(Int(degrees.rounded()))°").font(.title2).monospacedDigit().frame(minWidth: 56)
                Button { viewModel.changeMinimumAltitude(deltaDegrees: 5) } label: { Text("+").font(.title2).frame(minWidth: 44, minHeight: 44) }
                    .buttonStyle(.bordered)
                    .disabled(degrees >= highest)
                    .accessibilityLabel("Raise the minimum altitude")
            }
        } header: {
            SectionHeader(title: "Observing", hint: "The altitude you don't image below. The full-screen night chart marks when objects cross it.")
        }
    }

    private var aboutSection: some View {
        let info = Bundle.main.infoDictionary ?? [:]
        let version = AppVersionKt.versionLabel(
            versionName: info["CFBundleShortVersionString"] as? String ?? "",
            buildNumber: Int32(info["CFBundleVersion"] as? String ?? "") ?? 0
        )
        return Section {
            HStack {
                Text("Version").font(.headline)
                Spacer()
                Text(version)
            }
            VStack(alignment: .leading, spacing: 6) {
                Text("Sky images").font(.headline)
                Text(skyImagesCredit).font(.subheadline).foregroundStyle(.secondary)
            }
            .padding(.vertical, 4)
        } header: {
            Text("About").font(.title3.bold()).foregroundStyle(.primary).textCase(nil)
        }
    }
}

private let skyImagesCredit = "Sky images (the field-of-view preview, and the pictures of objects without a photo) are from the Digitized Sky Survey. The Digitized Sky Surveys were produced at the Space Telescope Science Institute under U.S. Government grant NAG W-2166. The images of these surveys are based on photographic data obtained using the Oschin Schmidt Telescope on Palomar Mountain and the UK Schmidt Telescope. The plates were processed into the present compressed digital form with the permission of these institutions. Plate copyrights: POSS-I © AURA; POSS-II © California Institute of Technology; southern second-epoch survey © Anglo-Australian Observatory Board; UK Schmidt © STFC/ROE. DSS data and derived products are licensed CC BY-NC-SA 4.0; the images shown here are offered under the same licence, for non-commercial use. Cut-outs made with hips2fits, a service provided by CDS, Strasbourg."

// MARK: Rows

private struct SectionHeader: View {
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
private struct SelectableRow<Below: View>: View {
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

/// What the phone's location is doing, with the action that helps.
private struct LocationStatusView: View {
    let status: LocationStatus
    let viewModel: SettingsViewModel

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            if status is LocationStatusLocating {
                ProgressView().frame(maxWidth: .infinity, alignment: .leading)
                Text("Finding your position… (up to a minute and a half without cell service)")
            } else if status is LocationStatusPermissionNeeded {
                Text("AstroPlanner needs location access to use your current position.")
                Text("Turn on Precise Location to allow satellite positioning at remote sites without cell service.")
                // iOS asks only once; after that, access is changed in the Settings app.
                Button("Open iOS Settings") {
                    if let url = URL(string: UIApplication.openSettingsURLString) { UIApplication.shared.open(url) }
                }
                .buttonStyle(.borderedProminent)
            } else {
                if status is LocationStatusUnavailable {
                    Text("Location unavailable. Using the last known position.")
                }
                if let rough = status as? LocationStatusTooImprecise {
                    Text("The new position was too rough (±\(NumbersKt.formatDistance(meters: rough.accuracyMeters))), so the last precise one is kept.")
                }
                Button("Update position") { viewModel.refreshLocation() }.buttonStyle(.bordered)
            }
        }
        .font(.body)
    }
}

// MARK: Forms

/// Add a site. The text lives here so typing never waits on the shared state; each change is sent
/// up for validation, and "Use current position" takes the ViewModel's filled-in values once.
private struct SiteFormView: View {
    let canUseDevicePosition: Bool
    let viewModel: SettingsViewModel
    let form: SiteForm
    @State private var name: String
    @State private var latitude: String
    @State private var longitude: String
    @State private var elevation: String
    @State private var timeZoneId: String

    init(form: SiteForm, canUseDevicePosition: Bool, viewModel: SettingsViewModel) {
        self.form = form
        self.canUseDevicePosition = canUseDevicePosition
        self.viewModel = viewModel
        _name = State(initialValue: form.name)
        _latitude = State(initialValue: form.latitude)
        _longitude = State(initialValue: form.longitude)
        _elevation = State(initialValue: form.elevation)
        _timeZoneId = State(initialValue: form.timeZoneId)
    }

    var body: some View {
        NavigationStack {
            Form {
                FormField(label: "Name", text: $name, isError: form.error == .nameBlank)
                FormField(label: "Latitude (°, north positive)", text: $latitude, isError: form.error == .latitudeInvalid, keyboard: .numbersAndPunctuation)
                FormField(label: "Longitude (°, east positive)", text: $longitude, isError: form.error == .longitudeInvalid, keyboard: .numbersAndPunctuation)
                FormField(label: "Elevation (m)", text: $elevation, isError: form.error == .elevationInvalid, keyboard: .numbersAndPunctuation)
                FormField(label: "Time zone (e.g. Pacific/Honolulu)", text: $timeZoneId, isError: form.error == .timeZoneUnknown)
                if let error = form.error {
                    Text(siteErrorText(error)).foregroundStyle(.red)
                }
                if canUseDevicePosition {
                    Button("Use current position") { viewModel.fillSiteFormFromDevice() }
                }
            }
            .navigationTitle("Add site")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Cancel") { viewModel.dismissSiteForm() } }
                ToolbarItem(placement: .confirmationAction) { Button("Save") { send(); viewModel.saveSiteForm() } }
            }
            .onChange(of: [name, latitude, longitude, elevation, timeZoneId]) { send() }
            // The device fill arrives as new shared values.
            .onChange(of: [form.latitude, form.longitude, form.elevation, form.timeZoneId]) {
                latitude = form.latitude
                longitude = form.longitude
                elevation = form.elevation
                timeZoneId = form.timeZoneId
            }
        }
    }

    private func send() {
        viewModel.updateSiteForm(form: SiteForm(name: name, latitude: latitude, longitude: longitude, elevation: elevation, timeZoneId: timeZoneId, error: form.error))
    }
}

private struct EquipmentFormView: View {
    let viewModel: SettingsViewModel
    let form: EquipmentForm
    let picker: EquipmentPicker?
    let suggestions: EquipmentSuggestions?
    @State private var fields: [String]
    @FocusState private var focused: Int?

    private static let labels = ["Name", "Telescope", "Focal length (mm)", "Reducer or Barlow (1 = none)",
                                 "Camera", "Pixel size (µm)", "Width (pixels)", "Height (pixels)"]

    init(form: EquipmentForm, picker: EquipmentPicker?, suggestions: EquipmentSuggestions?, viewModel: SettingsViewModel) {
        self.form = form
        self.picker = picker
        self.suggestions = suggestions
        self.viewModel = viewModel
        _fields = State(initialValue: Self.fields(of: form))
    }

    private static func fields(of form: EquipmentForm) -> [String] {
        [form.name, form.telescope, form.focalLength, form.reducerFactor,
         form.camera, form.pixelSize, form.widthPixels, form.heightPixels]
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
                    ForEach(2..<4, id: \.self) { field($0) }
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
            .accessibilityLabel(kind == .camera ? "Choose camera" : "Choose telescope")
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
            name: fields[0], telescope: fields[1], focalLength: fields[2], reducerFactor: fields[3],
            camera: fields[4], pixelSize: fields[5], widthPixels: fields[6], heightPixels: fields[7], error: form.error,
            fillCount: form.fillCount))
    }
}

/** The equipment list over the form: search, then tap an entry to fill the form. */
private struct EquipmentPickerView: View {
    let picker: EquipmentPicker
    let viewModel: SettingsViewModel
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

    private var title: String {
        picker.kind == .camera ? "Choose camera" : "Choose telescope"
    }
}

/** "2032 mm · Schmidt-Cassegrain · 203.2 mm aperture", "3.76 µm · 6248 × 4176 · IMX571 color". */
private func pickerDetail(_ entry: CatalogEntry) -> String {
    let n = { (v: Double) in NumbersKt.formatFactor(value: v) }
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

private func siteErrorText(_ error: SiteFormError) -> String {
    switch error {
    case .nameBlank: return "Enter a name."
    case .latitudeInvalid: return "Latitude must be a number from -90 to 90."
    case .longitudeInvalid: return "Longitude must be a number from -180 to 180."
    case .elevationInvalid: return "Elevation must be a number of meters."
    case .timeZoneUnknown: return "Unknown time zone. Use a name like America/Los_Angeles."
    }
}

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

/// "19.8207°, -155.4681° · ±30 m · 5 min ago"
private func fixDetail(_ fix: LocationFix) -> String {
    var parts = [NumbersKt.formatCoordinates(location: fix.location)]
    if let accuracy = fix.accuracyMeters { parts.append("±\(NumbersKt.formatDistance(meters: accuracy.doubleValue))") }
    let minutes = Int(Date().timeIntervalSince(fix.recordedAt.date) / 60)
    parts.append(minutes < 1 ? "just now" : minutes < 60 ? "\(minutes) min ago" : minutes < 48 * 60 ? "\(minutes / 60) h ago" : "\(minutes / 1440) d ago")
    return parts.joined(separator: " · ")
}
