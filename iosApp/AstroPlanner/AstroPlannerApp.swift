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

/// The tabs, in bar order (ADR 0028). Each has its own navigation stack; Settings is not a tab,
/// each tab's toolbar opens it on that tab's stack.
enum AppTab: Hashable {
    case tonight, myList, photometry, alignment
}

/// The screens pushed within a tab (ADR 0020: navigation is SwiftUI's NavigationStack).
/// Only plain values, as on Android, so a path can be kept and restored.
enum Route: Hashable {
    /// [openedAtMillis]: the time Sky Tonight was showing, so a night being planned carries over.
    case objectDetails(objectId: String, openedAtMillis: Int64)
    /// `framingItemId`: a My list framing to restore, or 0 for a fresh look at the object.
    case fieldOfView(objectId: String)
    case settings
    /// [openedAtMillis]: Sky Tonight's time, carried to the saved object's details.
    case addObject(query: String, openedAtMillis: Int64)
    case jupiter(openedAtMillis: Int64)
    /// AAVSO's current photometry campaigns (ADR 0038), and one by its number.
    case campaigns
    case campaign(campaignId: Int32)
}

/// The tab bar and a navigation stack per tab. A tab keeps its place while another is shown;
/// selecting the tab already shown returns it to its first screen.
struct RootView: View {
    @State private var selected: AppTab = .tonight
    @State private var tonightPath: [Route] = []
    @State private var myListPath: [Route] = []
    @State private var photometryPath: [Route] = []
    @State private var alignmentPath: [Route] = []

    var body: some View {
        TabView(selection: Binding(
            get: { selected },
            set: { tab in
                if tab == selected { path(tab).wrappedValue.removeAll() }
                selected = tab
            }
        )) {
            NavigationStack(path: $tonightPath) {
                SkyTonightView(open: { tonightPath.append($0) })
                    .navigationDestination(for: Route.self) { destination($0, path: $tonightPath) }
            }
            .tabItem { Label("Tonight", systemImage: "moon.fill") }
            .tag(AppTab.tonight)

            NavigationStack(path: $myListPath) {
                MyListView(open: { myListPath.append($0) }, openSettings: { myListPath.append(.settings) })
                    .navigationDestination(for: Route.self) { destination($0, path: $myListPath) }
            }
            .tabItem { Label("My list", systemImage: "list.bullet") }
            .tag(AppTab.myList)

            NavigationStack(path: $photometryPath) {
                PhotometryView(open: { photometryPath.append($0) }, openSettings: { photometryPath.append(.settings) })
                    .navigationDestination(for: Route.self) { destination($0, path: $photometryPath) }
            }
            .tabItem { Label("Photometry", systemImage: "chart.xyaxis.line") }
            .tag(AppTab.photometry)

            NavigationStack(path: $alignmentPath) {
                PolarAlignmentView(openSettings: { alignmentPath.append(.settings) })
                    .navigationDestination(for: Route.self) { destination($0, path: $alignmentPath) }
            }
            .tabItem { Label("Alignment", systemImage: "safari") }
            .tag(AppTab.alignment)
        }
        #if DEBUG
        // Debug builds only: `AP_OPEN_OBJECT=m63` in the launch environment opens that object's
        // details (and `AP_OPEN_FIELD_OF_VIEW=1` its field of view), so a screen can be checked
        // on the simulator without tapping.
        .onAppear {
            let environment = ProcessInfo.processInfo.environment
            let now = Int64(Date().timeIntervalSince1970 * 1000)
            if let id = environment["AP_OPEN_OBJECT"], tonightPath.isEmpty {
                tonightPath.append(.objectDetails(objectId: id, openedAtMillis: now))
                if environment["AP_OPEN_FIELD_OF_VIEW"] != nil { tonightPath.append(.fieldOfView(objectId: id)) }
                if environment["AP_OPEN_JUPITER"] != nil { tonightPath.append(.jupiter(openedAtMillis: now)) }
            }
            if environment["AP_OPEN_SETTINGS"] != nil, tonightPath.isEmpty { tonightPath.append(.settings) }
            if environment["AP_OPEN_ALIGNMENT"] != nil { selected = .alignment }
            if environment["AP_OPEN_MY_LIST"] != nil { selected = .myList }
            if environment["AP_OPEN_PHOTOMETRY"] != nil { selected = .photometry }
            // `AP_OPEN_CAMPAIGN=926` opens the campaign list, then that campaign; `0` the list alone.
            if let campaign = environment["AP_OPEN_CAMPAIGN"].flatMap(Int32.init), photometryPath.isEmpty {
                selected = .photometry
                photometryPath.append(.campaigns)
                if campaign > 0 { photometryPath.append(.campaign(campaignId: campaign)) }
            }
            if let query = environment["AP_OPEN_ADD_OBJECT"], tonightPath.isEmpty {
                tonightPath.append(.addObject(query: query, openedAtMillis: now))
            }
        }
        #endif
    }

    private func path(_ tab: AppTab) -> Binding<[Route]> {
        switch tab {
        case .tonight: $tonightPath
        case .myList: $myListPath
        case .photometry: $photometryPath
        case .alignment: $alignmentPath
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
            FieldOfViewView(objectId: objectId)
        case .settings:
            SettingsView()
        case let .jupiter(openedAtMillis):
            JupiterView(openedAtMillis: openedAtMillis)
        case .campaigns:
            CampaignsView(open: { path.wrappedValue.append($0) })
        case let .campaign(campaignId):
            CampaignView(campaignId: campaignId, open: { path.wrappedValue.append($0) })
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
