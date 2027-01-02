import Charts
import Shared
import SwiftUI

/// One object for one night: its picture, what and where it is, and how it moves through the
/// night against the Moon (ADR 0016). Matches the Android screen over the same shared ViewModel.
struct ObjectDetailsView: View {
    let objectId: String
    let openedAtMillis: Int64
    let open: (Route) -> Void
    let onRemoved: () -> Void

    @Environment(\.scenePhase) private var scenePhase
    @State private var scope = ScreenScope()
    @State private var state: ObjectDetailsUiState?
    @State private var confirmingRemove = false
    @State private var chartFullScreen = false

    /// The same instance on every call: the scope creates it once.
    private func setInPhotometry(_ add: Bool) {
        if add { viewModel.addToPhotometry() } else { viewModel.removeFromPhotometry() }
    }

    private var viewModel: ObjectDetailsViewModel {
        scope.viewModels.objectDetails(objectId: objectId, openedAtEpochMillis: openedAtMillis)
    }

    var body: some View {
        Group {
            if let state {
                if state.notFound {
                    Text("This object is no longer in the catalog.").font(.body).padding(24)
                } else {
                    content(state)
                }
            } else {
                ProgressView()
            }
        }
        .navigationTitle(state?.name ?? "")
        .navigationBarTitleDisplayMode(.inline)
        .toolbar {
            if let state, !state.notFound, state.kind != nil, state.canSaveToMyList {
                // Saving is the main action; it is undone the same way, so it needs no confirmation.
                ToolbarItem(placement: .topBarTrailing) {
                    Button {
                        if state.isOnMyList { viewModel.removeFromMyList() } else { viewModel.saveToMyList() }
                    } label: {
                        Image(systemName: state.isOnMyList ? "bookmark.fill" : "bookmark")
                    }
                    .accessibilityLabel(state.isOnMyList ? "Remove from Plan" : "Add to Plan")
                }
                // The less used actions, kept out of the way: Remove from My list, which Undo
                // reverses, and deleting an object added by lookup, which asks first.
                if state.hasMoreActions {
                    ToolbarItem(placement: .topBarTrailing) {
                        Menu {
                            if state.isOnMyList {
                                Button { viewModel.removeFromMyList() } label: { Label("Remove from Plan", systemImage: "bookmark.slash") }
                            }
                            if state.isCustom {
                                Button(role: .destructive) { confirmingRemove = true } label: { Label("Delete object", systemImage: "trash") }
                            }
                        } label: {
                            Image(systemName: "ellipsis.circle")
                        }
                        .accessibilityLabel("More options")
                    }
                }
            }
        }
        .confirmationDialog("Delete \(state?.name ?? "")? It was added from an online lookup, and you can look it up again.", isPresented: $confirmingRemove, titleVisibility: .visible) {
            Button("Delete", role: .destructive) {
                viewModel.remove()
                onRemoved()
            }
        }
        .overlay(alignment: .bottom) {
            // Removing takes the framing and setup with it, so it offers Undo rather than asking first.
            if let state, state.removedFromMyList {
                UndoBanner(text: "\(state.name) removed from Plan") { viewModel.undoRemoveFromMyList() }
                    .padding(16)
                    .transition(.move(edge: .bottom).combined(with: .opacity))
                    .task {
                        try? await Task.sleep(for: .seconds(10))
                        if !Task.isCancelled { viewModel.removalShown() }
                    }
            }
        }
        .animation(.default, value: state?.removedFromMyList)
        .fullScreenCover(isPresented: $chartFullScreen) {
            if let state, let night = state.night, let zoneId = state.timeZoneId {
                FullScreenChart(name: state.name, night: night, clock: SkyClock(zoneId: zoneId), shownTime: state.time, photometry: state.photometry)
            }
        }
        .task {
            for await uiState in viewModel.uiState {
                state = uiState
            }
        }
        // ADR 0033: a pending target's file is tried for only while the screen is showing.
        .onAppear { viewModel.startFetchingPending() }
        .onDisappear { viewModel.stopFetchingPending() }
        .onChange(of: scenePhase) { _, phase in
            if phase == .active { viewModel.startFetchingPending() } else { viewModel.stopFetchingPending() }
        }
    }

    /// One column in the order the page is read: what it is, its night, then the rest. A landscape
    /// window 600 points or wider puts the night beside the object, like Android; a wide portrait
    /// one (iPad) keeps the column at a readable width.
    private func content(_ state: ObjectDetailsUiState) -> some View {
        GeometryReader { geometry in
            let size = geometry.size
            if size.width > size.height && size.width >= 600 {
                HStack(spacing: 0) {
                    ScrollView {
                        VStack(alignment: .leading, spacing: 0) {
                            picture(state)
                            Header(state: state, open: open, onChooseSetup: { viewModel.setEquipment(setupId: $0) }, onPhotometry: setInPhotometry).padding(.horizontal, 16).padding(.vertical, 10)
                            AboutSection(state: state, open: open, reportProblem: { open(.starFeedback(objectId: objectId, openedAtMillis: openedAtMillis)) }).padding(.horizontal, 16).padding(.bottom, 16)
                        }
                    }
                    .frame(width: size.width / 2)
                    Divider()
                    // The night scrolls on its own, so a short landscape screen can't squeeze the chart flat.
                    ScrollView {
                        night(state, chartHeight: max(180, size.height * 0.6))
                            .padding(16)
                            .frame(maxWidth: .infinity, alignment: .leading)
                    }
                }
            } else {
                ScrollView {
                    VStack(alignment: .leading, spacing: 0) {
                        picture(state)
                        Header(state: state, open: open, onChooseSetup: { viewModel.setEquipment(setupId: $0) }, onPhotometry: setInPhotometry).padding(.horizontal, 16).padding(.top, 10)
                        if state.night != nil {
                            Divider().padding(.horizontal, 16).padding(.vertical, 8)
                        }
                        night(state, chartHeight: 280).padding(.horizontal, 16)
                        Divider().padding(.horizontal, 16).padding(.vertical, 8)
                        AboutSection(state: state, open: open, reportProblem: { open(.starFeedback(objectId: objectId, openedAtMillis: openedAtMillis)) }).padding(.horizontal, 16).padding(.bottom, 16)
                    }
                    .frame(maxWidth: 640)
                    .frame(maxWidth: .infinity)
                }
            }
        }
    }

    private func picture(_ state: ObjectDetailsUiState) -> some View {
        DetailsPicture(state: state)
            .frame(maxWidth: .infinity)
            .aspectRatio(16 / 9, contentMode: .fit)
    }

    @ViewBuilder
    private func night(_ state: ObjectDetailsUiState, chartHeight: CGFloat) -> some View {
        if let night = state.night, let zoneId = state.timeZoneId {
            NightSection(name: state.name, night: night, clock: SkyClock(zoneId: zoneId), shownTime: state.time, photometry: state.photometry, chartHeight: chartHeight, onExpand: { chartFullScreen = true })
        } else if state.needsLocation {
            Text("AstroPlanner doesn’t know where you are yet. Allow location access, or choose a place, in Tools › Sites.").font(.body)
        }
    }
}

/// The owner's photo, else the survey picture (on black, credited once it shows), else the drawn
/// picture for the type; the Moon shows its phase for the night.
private struct DetailsPicture: View {
    let state: ObjectDetailsUiState
    @State private var surveyLoaded = false

    var body: some View {
        let fallback = Image(defaultPictureName(kind: state.kind, deepSkyType: state.deepSkyType)).resizable().scaledToFit().padding(.vertical, 12)
        if state.kind == .moon, let phase = state.night?.moon.phase {
            MoonPhaseView(phase: phase).padding(.vertical, 24).frame(maxWidth: .infinity, maxHeight: .infinity)
        } else if let url = state.imageUrl, state.imageIsSurvey {
            ZStack(alignment: .bottomTrailing) {
                Color.black
                RemoteImage(url: url, retry: state.retryPicture, contentMode: .fit, onLoaded: { _ in surveyLoaded = true }) { fallback }
                    .frame(maxWidth: .infinity, maxHeight: .infinity)
                if surveyLoaded, let height = state.heroHeightDegrees?.doubleValue, !state.heroMarkers.isEmpty {
                    // The picture fits 16:9 in the box, north up and east left, `height` degrees tall.
                    StarMarkers(markers: state.heroMarkers) { marker, size in
                        let width = Double(size.width), boxHeight = Double(size.height)
                        let pointsPerDegree = min(boxHeight, width * 9 / 16) / height
                        return CGPoint(x: width / 2 - marker.offset.eastDegrees * pointsPerDegree,
                                       y: boxHeight / 2 - marker.offset.northDegrees * pointsPerDegree)
                    }
                }
                if surveyLoaded {
                    Text("Digitized Sky Survey (STScI)").font(.caption2).foregroundStyle(.white.opacity(0.75)).padding(8)
                }
            }
        } else if let url = state.imageUrl {
            RemoteImage(url: url, contentMode: .fit) { fallback }
                .accessibilityLabel("Photo of \(state.name)")
        } else {
            fallback
        }
    }
}

/// What the object is, and the buttons that open its other views.
private struct Header: View {
    let state: ObjectDetailsUiState
    let open: (Route) -> Void
    let onChooseSetup: (String?) -> Void
    let onPhotometry: (Bool) -> Void

    var body: some View {
        VStack(alignment: .leading, spacing: 4) {
            // A deep-sky object's setup is chosen here, bookmarked or not.
            let choosesSetup = state.kind == .deepSky && !state.equipmentSetups.isEmpty
            if state.isOnMyList || choosesSetup {
                // The setup moves under the label when large text leaves no room beside it.
                FlowLayout(spacing: 8, lineSpacing: 4) {
                    if state.isOnMyList {
                        Text("In your Plan").font(.subheadline.weight(.semibold)).foregroundStyle(SkyColors.accent)
                    }
                    if choosesSetup {
                        SetupChooser(state: state, onChoose: onChooseSetup)
                    }
                }
            }
            if state.isCustom {
                Text("My object").font(.subheadline.weight(.semibold)).foregroundStyle(SkyColors.accent)
            }
            let identity = [state.designation, state.description_].compactMap { $0 }.joined(separator: " · ")
            if !identity.isEmpty {
                Text(identity).font(.headline).foregroundStyle(.secondary)
            }
            // Side by side, wrapping only when they do not fit: at large text sizes each takes its own line.
            FlowLayout(spacing: 8, lineSpacing: 8) {
                // A variable star or standard field of the photometry index (ADR 0032) joins the Photometry tab here.
                if state.isPhotometryTarget {
                    if state.isInPhotometry {
                        Button("Remove from Photometry") { onPhotometry(false) }
                    } else {
                        Button("Add to Photometry") { onPhotometry(true) }.buttonStyle(.borderedProminent)
                    }
                }
                // Survey images exist for catalog objects; the Moon and planets move against them.
                if let catalogId = state.catalogId {
                    Button("Field of view") { open(.fieldOfView(objectId: catalogId)) }
                }
                // Only Jupiter has a moons and Red Spot planner.
                if state.isJupiter, let time = state.time {
                    Button("Moons & Red Spot") { open(.jupiter(openedAtMillis: time.toEpochMilliseconds())) }
                }
                // Opens in the browser: how others have photographed it.
                if let link = state.astroBinUrl.flatMap(URL.init(string:)) {
                    Link(destination: link) { Label("AstroBin", systemImage: "arrow.up.right.square").labelStyle(TrailingIconLabelStyle()) }
                        .accessibilityLabel("See on AstroBin, opens in the browser")
                }
            }
            .buttonStyle(.bordered)
            .padding(.top, 8)
        }
    }
}

/// The saved object's equipment setup, chosen from the user's setups; shown once there are any.
private struct SetupChooser: View {
    let state: ObjectDetailsUiState
    let onChoose: (String?) -> Void

    var body: some View {
        if !state.equipmentSetups.isEmpty {
            let chosen = state.equipmentSetups.first { $0.id == state.equipmentSetupId }
            Menu {
                ForEach(state.equipmentSetups, id: \.id) { setup in
                    Button(setup.name) { onChoose(setup.id) }
                }
                if chosen != nil {
                    Button("No setup") { onChoose(nil) }
                }
            } label: {
                Label(chosen.map { "Setup: \($0.name)" } ?? "Choose a setup", systemImage: "chevron.down")
                    .labelStyle(TrailingIconLabelStyle())
                    .font(.subheadline.weight(.semibold))
            }
            .accessibilityLabel(chosen.map { "Setup: \($0.name). Choose a setup" } ?? "Choose a setup")
        }
    }
}

/// The rest of what is known about the object: its other names, size, campaigns and position.
private struct AboutSection: View {
    let state: ObjectDetailsUiState
    let open: (Route) -> Void
    let reportProblem: () -> Void

    private func comparisonNote(_ p: PhotometryDetails) -> String? {
        switch p.pending {
        case .notAdded: return "Add it to Photometry to get its images and comparison stars."
        case .downloading: return "Downloading its AAVSO chart and stars…"
        case .waitingForConnection: return "Waiting for a connection to download its AAVSO chart and stars."
        case .preparing: return "Being prepared. Comparison stars usually arrive within a minute, pictures within a few minutes."
        case .takingLonger: return "Taking longer than usual. It will appear when ready."
        case .preparedTomorrow: return "Too many new stars were asked for today. This one will be prepared tomorrow."
        default: return p.noComparisons ? "AAVSO has no comparison stars for this star yet." : nil
        }
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            Text("About").font(.headline)
            if !state.otherNames.isEmpty {
                fact("Other names", state.otherNames.joined(separator: " · "))
            }
            if let size = state.sizeText {
                fact("Size", size)
            }
            if let p = state.photometry {
                if let period = p.periodText { fact("Period", period) }
                if let range = p.rangeText { fact("Range", range) }
                if p.starCount > 0 {
                    fact(p.kind == .standardField ? "Standard stars" : "Comparison stars", "\(p.starCount) · \(p.bands.joined(separator: " "))")
                }
                if let chart = p.chartId { fact("AAVSO chart", chart) }
                if let note = comparisonNote(p) {
                    Text(note)
                        .font(.subheadline)
                        .foregroundStyle(.secondary)
                }
            }
            if !state.campaigns.isEmpty {
                VStack(alignment: .leading, spacing: 2) {
                    Text(state.campaigns.count == 1 ? "AAVSO campaign" : "AAVSO campaigns").font(.subheadline).foregroundStyle(.secondary)
                    ForEach(state.campaigns, id: \.id) { campaign in
                        Button(campaign.title) { open(.campaign(campaignId: campaign.id)) }
                            .font(.body)
                            .multilineTextAlignment(.leading)
                            .frame(minHeight: 44)
                    }
                }
            }
            if let c = state.coordinates {
                let ra = CoordinatesKt.formatRightAscension(hours: c.rightAscensionHours)
                let dec = CoordinatesKt.formatDeclination(degrees: c.declinationDegrees)
                fact("Position", "RA \(ra) · Dec \(dec)\(c.isJ2000 ? "" : " (now)")")
            }
            // For a photometry target, a problem an expert spots (a comparison star, a predicted time)
            // goes to triage with what this screen shows.
            if let p = state.photometry {
                Button(p.kind == .standardField ? "Report a problem with this field" : "Report a problem with this star", action: reportProblem)
                    .font(.body)
                    .frame(minHeight: 44)
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
    }

    private func fact(_ label: String, _ value: String) -> some View {
        VStack(alignment: .leading, spacing: 2) {
            Text(label).font(.subheadline).foregroundStyle(.secondary)
            Text(value).font(.body)
        }
    }
}

/// The title, then the icon: "AstroBin ↗", "Campaign forum ↗".
struct TrailingIconLabelStyle: LabelStyle {
    func makeBody(configuration: Configuration) -> some View {
        HStack(spacing: 6) {
            configuration.title
            configuration.icon
        }
    }
}

/// Lays its views out in rows, left to right, starting a new row when the next does not fit.
struct FlowLayout: Layout {
    var spacing: CGFloat = 8
    var lineSpacing: CGFloat = 8

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) -> CGSize {
        let rows = arrange(width: proposal.width ?? .infinity, subviews: subviews)
        let width = rows.map(\.width).max() ?? 0
        let height = rows.map(\.height).reduce(0, +) + lineSpacing * CGFloat(max(rows.count - 1, 0))
        return CGSize(width: proposal.width ?? width, height: height)
    }

    func placeSubviews(in bounds: CGRect, proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) {
        var y = bounds.minY
        for row in arrange(width: bounds.width, subviews: subviews) {
            var x = bounds.minX
            for index in row.indices {
                let size = subviews[index].sizeThatFits(ProposedViewSize(width: bounds.width, height: nil))
                subviews[index].place(at: CGPoint(x: x, y: y), proposal: ProposedViewSize(width: min(size.width, bounds.width), height: size.height))
                x += size.width + spacing
            }
            y += row.height + lineSpacing
        }
    }

    private struct Row {
        var indices: [Int] = []
        var width: CGFloat = 0
        var height: CGFloat = 0
    }

    private func arrange(width: CGFloat, subviews: Subviews) -> [Row] {
        var rows: [Row] = []
        var row = Row()
        for index in subviews.indices {
            let size = subviews[index].sizeThatFits(ProposedViewSize(width: width, height: nil))
            let needed = row.indices.isEmpty ? size.width : row.width + spacing + size.width
            if !row.indices.isEmpty && needed > width {
                rows.append(row)
                row = Row()
            }
            row.width = row.indices.isEmpty ? size.width : row.width + spacing + size.width
            row.height = max(row.height, size.height)
            row.indices.append(index)
        }
        if !row.indices.isEmpty { rows.append(row) }
        return rows
    }
}

/// The night: dark hours, Moon, transit, and the altitude chart of the object and the Moon.
private struct NightSection: View {
    let name: String
    let night: ObjectNight
    let clock: SkyClock
    let shownTime: KotlinInstant?
    let photometry: PhotometryDetails?
    /// Taller in landscape, where the night has a pane of its own.
    var chartHeight: CGFloat = 280
    let onExpand: () -> Void

    var body: some View {
        VStack(alignment: .leading, spacing: 4) {
            if let dark = night.night {
                Text("Night of \(clock.day(dark.darkStart))").font(.headline)
                Text("Dark \(clock.time(dark.darkStart)) – \(clock.time(dark.darkEnd))").font(.body)
            } else {
                Text("No astronomical darkness").font(.headline)
            }
            HStack(spacing: 8) {
                MoonPhaseView(phase: night.moon.phase).frame(width: 20, height: 20)
                Text(moonText(night.moon, clock)).font(.body)
            }
            Text("Transit \(clock.time(night.transit)) (alt \(Int(night.transitAltitudeDegrees.rounded()))°)").font(.body)
            ZStack(alignment: .topTrailing) {
                NightAltitudeChart(night: night, clock: clock, shownTime: shownTime, showEvents: false, photometry: photometry)
                    .frame(height: chartHeight)
                    .accessibilityLabel("Altitude of \(name) and the Moon through the night")
                Button(action: onExpand) { Image(systemName: "arrow.up.left.and.arrow.down.right").frame(minWidth: 44, minHeight: 44) }
                    .accessibilityLabel("Show the chart full screen")
            }
            .padding(.top, 6)
            Legend(name: name, photometry: photometry)
        }
    }
}

private struct Legend: View {
    let name: String
    var photometry: PhotometryDetails? = nil

    var body: some View {
        VStack(alignment: .leading, spacing: 4) {
            item(SkyColors.objectTrack, name)
            item(SkyColors.moonTrack, "Moon")
            if let photometry, let kind = photometry.eventKind {
                HStack(spacing: 8) {
                    Circle().fill(SkyColors.predictedEvent).frame(width: 10, height: 10).frame(width: 20)
                    Text(predictedText(photometry, kind)).font(.subheadline)
                }
            }
        }
    }

    /// The prediction's uncertainty; the times themselves are on the chart, labelled in full screen.
    private func predictedText(_ photometry: PhotometryDetails, _ kind: EventKind) -> String {
        let maximum = kind == .maximum
        guard let uncertainty = photometry.uncertaintyText else {
            return maximum ? "No predicted maxima tonight" : "No predicted minima tonight"
        }
        return "\(maximum ? "Predicted maximum" : "Predicted minimum") \(uncertainty)"
    }

    private func item(_ color: Color, _ label: String) -> some View {
        HStack(spacing: 8) {
            Rectangle().fill(color).frame(width: 20, height: 4)
            Text(label).font(.subheadline)
        }
    }
}

/// The chart filling the screen, turned sideways if the phone is, with the minimum altitude and
/// the night's crossings marked.
private struct FullScreenChart: View {
    let name: String
    let night: ObjectNight
    let clock: SkyClock
    let shownTime: KotlinInstant?
    let photometry: PhotometryDetails?
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        NavigationStack {
            VStack(alignment: .leading) {
                NightAltitudeChart(night: night, clock: clock, shownTime: shownTime, showEvents: true, photometry: photometry)
                Legend(name: name, photometry: photometry)
            }
            .padding()
            .navigationTitle(name)
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button { dismiss() } label: { Image(systemName: "xmark") }.accessibilityLabel("Close full-screen chart")
                }
            }
        }
        // Landscape, like Android: the night reads better wide.
        .landscapeWhileShown()
    }
}

/// Altitude across the night: the object in orange, the Moon in blue, time on the x axis in the
/// site's zone, −90° to 90° with the horizon drawn heavier and the area below it shaded, and a
/// line at the time shown. With [showEvents], the minimum imaging altitude and the meridian and
/// minimum-altitude crossings are marked with their times.
struct NightAltitudeChart: View {
    let night: ObjectNight
    let clock: SkyClock
    let shownTime: KotlinInstant?
    let showEvents: Bool
    /// A variable's predicted maxima or minima, dotted on the track; labeled with [showEvents].
    var photometry: PhotometryDetails? = nil

    private struct Point: Identifiable {
        let id: Int
        let date: Date
        let altitude: Double
        let series: String
    }

    /// The stretches of the chart outside astronomical night, from the shared `darkSpan`.
    private func twilightRanges(start: Date, end: Date) -> [(Date, Date)] {
        guard let dark = night.darkSpan else { return [(start, end)] }
        var ranges: [(Date, Date)] = []
        if dark.start.date > start { ranges.append((start, dark.start.date)) }
        if dark.end.date < end { ranges.append((dark.end.date, end)) }
        return ranges
    }

    var body: some View {
        let samples = night.samples
        let points = samples.enumerated().flatMap { i, s in
            [Point(id: 2 * i, date: s.time.date, altitude: s.objectAltitudeDegrees, series: "Object"),
             Point(id: 2 * i + 1, date: s.time.date, altitude: s.moonAltitudeDegrees, series: "Moon")]
        }
        let start = night.chartStart.date
        let end = night.chartEnd.date
        Chart {
            // Outside astronomical night (all of it if there is none), lightly shaded.
            ForEach(Array(twilightRanges(start: start, end: end).enumerated()), id: \.offset) { _, range in
                RectangleMark(xStart: .value("Start", range.0), xEnd: .value("End", range.1), yStart: .value("Top", 90), yEnd: .value("Bottom", -90))
                    .foregroundStyle(SkyColors.twilight)
            }
            RectangleMark(xStart: .value("Start", start), xEnd: .value("End", end), yStart: .value("Horizon", 0), yEnd: .value("Bottom", -90))
                .foregroundStyle(.white.opacity(0.06))
            RuleMark(y: .value("Horizon", 0)).foregroundStyle(.white.opacity(0.6)).lineStyle(StrokeStyle(lineWidth: 1.5))
            ForEach(points) { p in
                LineMark(x: .value("Time", p.date), y: .value("Altitude", p.altitude), series: .value("Series", p.series))
                    .foregroundStyle(p.series == "Object" ? SkyColors.objectTrack : SkyColors.moonTrack)
                    .lineStyle(StrokeStyle(lineWidth: p.series == "Object" ? 3 : 2))
            }
            if showEvents {
                RuleMark(y: .value("Minimum", night.minimumAltitudeDegrees))
                    .foregroundStyle(.white.opacity(0.45))
                    .lineStyle(StrokeStyle(lineWidth: 1, dash: [8, 5]))
                    .annotation(position: .top, alignment: .trailing) {
                        Text("Min \(Int(night.minimumAltitudeDegrees))°").font(.caption2).foregroundStyle(.secondary)
                    }
                if let transit = night.transitInChart {
                    RuleMark(x: .value("Transit", transit.date))
                        .foregroundStyle(.white.opacity(0.4))
                        .lineStyle(StrokeStyle(lineWidth: 1, dash: [2, 4]))
                        .annotation(position: .top) { Text("Meridian \(clock.time(transit))").font(.caption2) }
                }
                ForEach(Array(night.minimumAltitudeCrossings.enumerated()), id: \.offset) { _, crossing in
                    RuleMark(x: .value("Crossing", crossing.time.date))
                        .foregroundStyle(.white.opacity(0.4))
                        .lineStyle(StrokeStyle(lineWidth: 1, dash: [2, 4]))
                        .annotation(position: .bottom) { Text(clock.time(crossing.time)).font(.caption2) }
                }
            }
            if let photometry {
                let label = photometry.eventKind == .minimum ? "Min" : "Max"
                ForEach(Array(photometry.events.enumerated()), id: \.offset) { i, event in
                    if showEvents {
                        // Labels sit just above the time axis, alternating height so neighbours don't overlap.
                        let labelAltitude = i % 2 == 0 ? -80.0 : -68.0
                        RuleMark(x: .value("Predicted", event.time.date), yStart: .value("Label", labelAltitude + 6), yEnd: .value("Altitude", event.altitudeDegrees))
                            .foregroundStyle(SkyColors.predictedEvent.opacity(0.6))
                            .lineStyle(StrokeStyle(lineWidth: 1, dash: [2, 4]))
                        PointMark(x: .value("Predicted", event.time.date), y: .value("Label", labelAltitude))
                            .opacity(0)
                            .annotation(position: .overlay) {
                                Text("\(label) \(clock.time(event.time))").font(.caption2).foregroundStyle(SkyColors.predictedEvent).fixedSize()
                            }
                    }
                    PointMark(x: .value("Predicted", event.time.date), y: .value("Altitude", event.altitudeDegrees))
                        .symbol {
                            Circle().fill(SkyColors.predictedEvent).frame(width: 9, height: 9).overlay(Circle().stroke(.black, lineWidth: 1.5))
                        }
                }
            }
            if let shownTime, shownTime.date >= start, shownTime.date <= end {
                RuleMark(x: .value("Shown", shownTime.date))
                    .foregroundStyle(.white.opacity(0.7))
                    .lineStyle(StrokeStyle(lineWidth: 1.5, dash: [6, 4]))
            }
        }
        .chartXScale(domain: start...end)
        .chartYScale(domain: -90...90)
        .chartYAxis {
            AxisMarks(position: .leading, values: [-90, -60, -30, 0, 30, 60, 90]) { value in
                AxisGridLine().foregroundStyle(.white.opacity(0.2))
                AxisValueLabel { Text("\(value.as(Int.self) ?? 0)°") }
            }
        }
        .chartXAxis {
            AxisMarks(values: .stride(by: .hour, count: hourStep(start, end))) { value in
                AxisGridLine().foregroundStyle(.white.opacity(0.12))
                AxisValueLabel { if let date = value.as(Date.self) { Text(clock.hour(date)) } }
            }
        }
        .chartLegend(.hidden)
    }

    /// Every hour if there is room for the labels, else every 2 or 3 hours.
    private func hourStep(_ start: Date, _ end: Date) -> Int {
        let hours = end.timeIntervalSince(start) / 3600
        return hours > 10 ? 2 : 1
    }
}
