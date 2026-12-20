import Shared

/// The shared ViewModels of one screen (ADR 0020). A screen keeps one in `@State`, so it lives as
/// long as the screen does; when SwiftUI releases it, the ViewModels are cleared and their
/// coroutines cancelled, as on Android when a screen leaves the back stack.
///
/// ViewModels are created on first use, so the extra copies SwiftUI makes while setting up
/// `@State` cost nothing. Not tied to the main actor (the app's default), so `deinit` can clear.
nonisolated final class ScreenScope {
    let viewModels = ScreenViewModels()

    deinit {
        viewModels.clear()
    }
}
