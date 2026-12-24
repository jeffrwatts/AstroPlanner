import SwiftUI
import UIKit

/// The app is portrait; a screen that needs landscape (the full-screen chart) asks for it while
/// shown, as Android's full-screen chart sets the activity to sensor landscape. The Xcode target
/// allows landscape so iOS can rotate at all; this delegate narrows it to what the screen allows.
final class AppDelegate: NSObject, UIApplicationDelegate {
    static var allowedOrientations: UIInterfaceOrientationMask = .portrait

    func application(_ application: UIApplication, supportedInterfaceOrientationsFor window: UIWindow?) -> UIInterfaceOrientationMask {
        AppDelegate.allowedOrientations
    }
}

enum Orientation {
    /// Allows only [mask] and turns the screen to it now.
    static func lock(_ mask: UIInterfaceOrientationMask) {
        AppDelegate.allowedOrientations = mask
        for scene in UIApplication.shared.connectedScenes {
            guard let windowScene = scene as? UIWindowScene else { continue }
            windowScene.requestGeometryUpdate(.iOS(interfaceOrientations: mask)) { _ in }
            for window in windowScene.windows {
                window.rootViewController?.setNeedsUpdateOfSupportedInterfaceOrientations()
            }
        }
    }
}

extension View {
    /// Shows this view in landscape, returning to portrait when it goes away.
    func landscapeWhileShown() -> some View {
        onAppear { Orientation.lock(.landscape) }
            .onDisappear { Orientation.lock(.portrait) }
    }
}
