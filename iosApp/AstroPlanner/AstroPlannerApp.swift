import Shared
import SwiftUI

@main
struct AstroPlannerApp: App {
    @UIApplicationDelegateAdaptor(AppDelegate.self) private var appDelegate

    init() {
        // Crash reporting, then dependency injection; see startAstroPlanner in :shared (iosMain).
        // App Check is configured first, so lookups carry a token from the first request.
        let info = Bundle.main.infoDictionary ?? [:]
        let version = info["CFBundleShortVersionString"] as? String ?? "0"
        let build = info["CFBundleVersion"] as? String ?? "0"
        IosAppKt.startAstroPlanner(
            sentryDsn: info["SentryDsn"] as? String ?? "",
            environment: info["AppEnvironment"] as? String ?? "debug",
            release: "\(Bundle.main.bundleIdentifier ?? "")@\(version)+\(build)",
            appCheckTokens: FirebaseAppCheckTokens.configure()
        )
    }

    var body: some Scene {
        WindowGroup {
            RootView()
                // Dark, as on Android: the app is used outdoors at night.
                .preferredColorScheme(.dark)
                .tint(SkyColors.accent)
                .task { await prepareForUITests() }
        }
    }
}

/// Launch arguments from the UI tests (iosApp/AstroPlannerUITests): `-uiTestSite` selects the
/// fixed test site, `-uiTestRestore` puts back the site selected before. Debug builds only.
private func prepareForUITests() async {
    #if DEBUG
    let arguments = ProcessInfo.processInfo.arguments
    if arguments.contains("-uiTestSite") {
        try? await UiTestSite.shared.select()
    } else if arguments.contains("-uiTestRestore") {
        try? await UiTestSite.shared.restore()
    }
    #endif
}

/// The tabs, in bar order (ADR 0028): the two places to find targets, Sky and Photometry, then the
/// Plan they go into, then Tools. Each has its own navigation stack. Sites also opens on another
/// tab's stack when a screen there needs it (the date header's site sheet, for one).
enum AppTab: Hashable {
    case sky, photometry, plan, tools
}

/// The screens pushed within a tab (ADR 0020: navigation is SwiftUI's NavigationStack).
/// Only plain values, as on Android, so a path can be kept and restored.
enum Route: Hashable {
    /// [openedAtMillis]: the time Sky Tonight was showing, so a night being planned carries over.
    case objectDetails(objectId: String, openedAtMillis: Int64)
    /// `framingItemId`: a My list framing to restore, or 0 for a fresh look at the object.
    case fieldOfView(objectId: String)
    /// Tools: polar alignment, sites, equipment, back up and restore, and credits.
    case polarAlignment
    case sites
    /// [addNew]: opens the add form straight away and goes back when it closes (Field of view's Add equipment).
    case equipment(addNew: Bool = false)
    case backup
    case credits
    /// [openedAtMillis]: Sky Tonight's time, carried to the saved object's details.
    case addObject(query: String, openedAtMillis: Int64)
    case jupiter(openedAtMillis: Int64)
    /// Adding to Photometry: the variable-star search, the standard fields, and AAVSO's campaigns.
    case variableSearch
    case standardFields
    case campaigns
    /// One AAVSO campaign by its number (ADR 0038).
    case campaign(campaignId: Int32)
    /// Tools › Send feedback.
    case feedback
    /// Report a problem from a photometry target's details, at the time they showed.
    case starFeedback(objectId: String, openedAtMillis: Int64)
}

extension Route {
    /// A stable name for reports, matching Android's. Catalog ids are kept (they name no one);
    /// times and search text are not.
    var screenName: String {
        switch self {
        case let .objectDetails(objectId, _): "ObjectDetails \(objectId)"
        case let .fieldOfView(objectId): "FieldOfView \(objectId)"
        case .polarAlignment: "Tools/PolarAlignment"
        case .sites: "Tools/Sites"
        case .equipment: "Tools/Equipment"
        case .backup: "Tools/Backup"
        case .credits: "Tools/Credits"
        case .addObject: "AddObject"
        case .jupiter: "Jupiter"
        case .variableSearch: "Photometry/AddVariable"
        case .standardFields: "Photometry/AddField"
        case .campaigns: "Photometry/Campaigns"
        case let .campaign(campaignId): "Photometry/Campaign \(campaignId)"
        case .feedback: "Tools/Feedback"
        case let .starFeedback(objectId, _): "Feedback \(objectId)"
        }
    }
}

/// The tab bar and a navigation stack per tab. A tab keeps its place while another is shown;
/// selecting the tab already shown returns it to its first screen.
struct RootView: View {
    @State private var selected: AppTab = .sky
    @State private var skyPath: [Route] = []
    @State private var photometryPath: [Route] = []
    @State private var planPath: [Route] = []
    @State private var toolsPath: [Route] = []

    var body: some View {
        TabView(selection: Binding(
            get: { selected },
            set: { tab in
                if tab == selected { path(tab).wrappedValue.removeAll() }
                selected = tab
            }
        )) {
            NavigationStack(path: $skyPath) {
                SkyTonightView(open: { skyPath.append($0) })
                    .navigationDestination(for: Route.self) { destination($0, path: $skyPath) }
            }
            .tabItem { Label("Objects", systemImage: "moon.fill") }
            .tag(AppTab.sky)

            NavigationStack(path: $photometryPath) {
                PhotometryView(open: { photometryPath.append($0) })
                    .navigationDestination(for: Route.self) { destination($0, path: $photometryPath) }
            }
            .tabItem { Label("Photometry", systemImage: "chart.xyaxis.line") }
            .tag(AppTab.photometry)

            NavigationStack(path: $planPath) {
                MyListView(open: { planPath.append($0) }, selectTab: { selected = $0 })
                    .navigationDestination(for: Route.self) { destination($0, path: $planPath) }
            }
            .tabItem { Label("Plan", systemImage: "list.bullet") }
            .tag(AppTab.plan)

            NavigationStack(path: $toolsPath) {
                ToolsView(open: { toolsPath.append($0) })
                    .navigationDestination(for: Route.self) { destination($0, path: $toolsPath) }
            }
            .tabItem { Label("Tools", systemImage: "square.grid.2x2.fill") }
            .tag(AppTab.tools)
        }
        // The screen on top, for the trail of screens that crash and failure reports carry.
        .onChange(of: topScreen, initial: true) { _, name in CrashReportingKt.recordScreen(name: name) }
        #if DEBUG
        // Debug builds only: `AP_OPEN_OBJECT=m63` in the launch environment opens that object's
        // details (and `AP_OPEN_FIELD_OF_VIEW=1` its field of view), so a screen can be checked
        // on the simulator without tapping.
        .onAppear {
            let environment = ProcessInfo.processInfo.environment
            let now = Int64(Date().timeIntervalSince1970 * 1000)
            if let id = environment["AP_OPEN_OBJECT"], skyPath.isEmpty {
                skyPath.append(.objectDetails(objectId: id, openedAtMillis: now))
                if environment["AP_OPEN_FIELD_OF_VIEW"] != nil { skyPath.append(.fieldOfView(objectId: id)) }
                if environment["AP_OPEN_JUPITER"] != nil { skyPath.append(.jupiter(openedAtMillis: now)) }
            }
            if environment["AP_OPEN_TOOLS"] != nil { selected = .tools }
            if environment["AP_OPEN_SITES"] != nil, toolsPath.isEmpty { selected = .tools; toolsPath.append(.sites) }
            if environment["AP_OPEN_EQUIPMENT"] != nil, toolsPath.isEmpty { selected = .tools; toolsPath.append(.equipment()) }
            if environment["AP_OPEN_ALIGNMENT"] != nil, toolsPath.isEmpty { selected = .tools; toolsPath.append(.polarAlignment) }
            if environment["AP_OPEN_MY_LIST"] != nil { selected = .plan }
            if environment["AP_OPEN_PHOTOMETRY"] != nil { selected = .photometry }
            // `AP_OPEN_CAMPAIGN=926` opens that campaign on the Photometry tab.
            if let campaign = environment["AP_OPEN_CAMPAIGN"].flatMap(Int32.init), campaign > 0, photometryPath.isEmpty {
                selected = .photometry
                photometryPath.append(.campaign(campaignId: campaign))
            }
            if let query = environment["AP_OPEN_ADD_OBJECT"], skyPath.isEmpty {
                skyPath.append(.addObject(query: query, openedAtMillis: now))
            }
        }
        #endif
    }

    /// The shown screen's name in reports, as on Android: the tab's own screen, or the last pushed on it.
    private var topScreen: String {
        if let route = path(selected).wrappedValue.last { return route.screenName }
        switch selected {
        case .sky: return "Sky"
        case .photometry: return "Photometry"
        case .plan: return "Plan"
        case .tools: return "Tools"
        }
    }

    private func path(_ tab: AppTab) -> Binding<[Route]> {
        switch tab {
        case .sky: $skyPath
        case .photometry: $photometryPath
        case .plan: $planPath
        case .tools: $toolsPath
        }
    }

    /// Every pushed screen, as it opens on [path]: the stack of the tab it was reached from.
    @ViewBuilder
    private func destination(_ route: Route, path: Binding<[Route]>) -> some View {
        switch route {
        case let .objectDetails(objectId, openedAtMillis):
            ObjectDetailsView(
                objectId: objectId,
                openedAtMillis: openedAtMillis,
                open: { path.wrappedValue.append($0) },
                onRemoved: { path.wrappedValue.removeLast() }
            )
        case let .fieldOfView(objectId):
            FieldOfViewView(objectId: objectId, addEquipment: { path.wrappedValue.append(.equipment(addNew: true)) })
        case .polarAlignment:
            PolarAlignmentView(openSites: { path.wrappedValue.append(.sites) })
        case .sites:
            SitesView()
        case let .equipment(addNew):
            EquipmentView(addNew: addNew, close: { path.wrappedValue.removeLast() })
        case .backup:
            BackupView()
        case .credits:
            CreditsView()
        case let .jupiter(openedAtMillis):
            JupiterView(openedAtMillis: openedAtMillis)
        case .variableSearch:
            AddPhotometryTargetsView(kind: .variable, open: { path.wrappedValue.append($0) })
        case .standardFields:
            AddPhotometryTargetsView(kind: .standardField, open: { path.wrappedValue.append($0) })
        case .campaigns:
            CampaignsView(open: { path.wrappedValue.append($0) })
        case let .campaign(campaignId):
            CampaignView(campaignId: campaignId, open: { path.wrappedValue.append($0) })
        case .feedback:
            FeedbackView(objectId: nil, openedAtMillis: nil, close: { path.wrappedValue.removeLast() })
        case let .starFeedback(objectId, openedAtMillis):
            FeedbackView(objectId: objectId, openedAtMillis: openedAtMillis, close: { path.wrappedValue.removeLast() })
        case let .addObject(query, openedAtMillis):
            AddObjectView(
                query: query,
                onSaved: { id in
                    // Replace the lookup with the details, so Back returns to where it started.
                    path.wrappedValue.removeLast()
                    path.wrappedValue.append(.objectDetails(objectId: id, openedAtMillis: openedAtMillis))
                },
                onOpenExisting: { id in path.wrappedValue.append(.objectDetails(objectId: id, openedAtMillis: openedAtMillis)) }
            )
        }
    }
}
