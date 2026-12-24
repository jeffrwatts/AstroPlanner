import Shared
import SwiftUI

@main
struct AstroPlannerApp: App {
    @UIApplicationDelegateAdaptor(AppDelegate.self) private var appDelegate

    init() {
        // Crash reporting, then dependency injection; see startAstroPlanner in :shared (iosMain).
        let info = Bundle.main.infoDictionary ?? [:]
        let version = info["CFBundleShortVersionString"] as? String ?? "0"
        let build = info["CFBundleVersion"] as? String ?? "0"
        IosAppKt.startAstroPlanner(
            sentryDsn: info["SentryDsn"] as? String ?? "",
            environment: info["AppEnvironment"] as? String ?? "debug",
            release: "\(Bundle.main.bundleIdentifier ?? "")@\(version)+\(build)"
        )
    }

    var body: some Scene {
        WindowGroup {
            RootView()
                // Dark, as on Android: the app is used outdoors at night.
                .preferredColorScheme(.dark)
                .tint(SkyColors.accent)
        }
    }
}

/// The screens reached from Sky Tonight (ADR 0020: navigation is SwiftUI's NavigationStack).
/// Only plain values, as on Android, so the path can be kept and restored.
enum Route: Hashable {
    /// [openedAtMillis]: the time Sky Tonight was showing, so a night being planned carries over.
    case objectDetails(objectId: String, openedAtMillis: Int64)
    case fieldOfView(objectId: String)
    case settings
    case polarAlignment
    /// [openedAtMillis]: Sky Tonight's time, carried to the saved object's details.
    case addObject(query: String, openedAtMillis: Int64)
    case jupiter(openedAtMillis: Int64)
}

struct RootView: View {
    @State private var path: [Route] = []

    var body: some View {
        NavigationStack(path: $path) {
            SkyTonightView(open: { path.append($0) })
                .navigationDestination(for: Route.self) { route in
                    switch route {
                    case let .objectDetails(objectId, openedAtMillis):
                        ObjectDetailsView(objectId: objectId, openedAtMillis: openedAtMillis, open: { path.append($0) }, onRemoved: { path.removeLast() })
                    case let .fieldOfView(objectId):
                        FieldOfViewView(objectId: objectId)
                    case .settings:
                        SettingsView()
                    case .polarAlignment:
                        PolarAlignmentView(openSettings: { path.append(.settings) })
                    case let .jupiter(openedAtMillis):
                        JupiterView(openedAtMillis: openedAtMillis)
                    case let .addObject(query, openedAtMillis):
                        AddObjectView(
                            query: query,
                            onSaved: { id in
                                // Replace the lookup with the details, so Back returns to Sky Tonight.
                                path.removeLast()
                                path.append(.objectDetails(objectId: id, openedAtMillis: openedAtMillis))
                            },
                            onOpenExisting: { id in path.append(.objectDetails(objectId: id, openedAtMillis: openedAtMillis)) }
                        )
                    }
                }
        }
        #if DEBUG
        // Debug builds only: `AP_OPEN_OBJECT=m63` in the launch environment opens that object's
        // details (and `AP_OPEN_FIELD_OF_VIEW=1` its field of view), so a screen can be checked
        // on the simulator without tapping.
        .onAppear {
            let environment = ProcessInfo.processInfo.environment
            if let id = environment["AP_OPEN_OBJECT"], path.isEmpty {
                path.append(.objectDetails(objectId: id, openedAtMillis: Int64(Date().timeIntervalSince1970 * 1000)))
                if environment["AP_OPEN_FIELD_OF_VIEW"] != nil { path.append(.fieldOfView(objectId: id)) }
                if environment["AP_OPEN_JUPITER"] != nil { path.append(.jupiter(openedAtMillis: Int64(Date().timeIntervalSince1970 * 1000))) }
            }
            if environment["AP_OPEN_SETTINGS"] != nil, path.isEmpty { path.append(.settings) }
            if environment["AP_OPEN_ALIGNMENT"] != nil, path.isEmpty { path.append(.polarAlignment) }
            if let query = environment["AP_OPEN_ADD_OBJECT"], path.isEmpty {
                path.append(.addObject(query: query, openedAtMillis: Int64(Date().timeIntervalSince1970 * 1000)))
            }
        }
        #endif
    }
}
