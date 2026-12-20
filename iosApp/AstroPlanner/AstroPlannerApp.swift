import Shared
import SwiftUI

@main
struct AstroPlannerApp: App {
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
            NavigationStack {
                SkyTonightView()
            }
        }
    }
}
