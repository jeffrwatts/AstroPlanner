# 0014. Navigation with Navigation 3

- **Status:** Proposed
- **Date:** 2026-12-18

## Context

The app now has more than one screen: the catalog (soon Sky Tonight) and Settings. More
follow (object details, Jupiter). Navigation needs a back stack that survives rotation and
process death, system back handling, and a ViewModel per screen that is cleared when the
screen is left. The iOS app (Stage 3) will have its own UI, so navigation is platform UI code;
the shared ViewModels must not depend on it.

## Decision

- **Jetpack Navigation 3** (`androidx.navigation3`, stable) in `:androidApp`.
  - **The back stack is app-owned state:** a list of keys from `rememberNavBackStack`.
    Navigating is `backStack.add(key)` and `removeLastOrNull()`; `NavDisplay` shows the last
    entry and handles system back.
  - **Destinations are `@Serializable` keys** (`CatalogKey`, `SettingsKey`), so the stack
    is saved across process death. Arguments, when a screen needs them, are fields of its
    key, checked by the compiler.
  - **Entry decorators** give each entry its own saved UI state and its own
    `ViewModelStore` (`lifecycle-viewmodel-navigation3`), so `koinViewModel()` inside an
    entry is scoped to that screen.
  - All destinations are in one place, `AstroPlannerNavigation.kt`. Screens take navigation
    callbacks (`onOpenSettings`, `onBack`) rather than the back stack, so they stay
    previewable and unaware of navigation.
- **Not chosen:**
  - **Navigation Compose 2** (`NavHost`, route strings or typed routes): mature, but the
    library owns the back stack, and Google now builds new navigation features on
    Navigation 3.
  - **A multiplatform navigation library** (Voyager, Decompose): would put navigation in
    shared code, but the iOS UI is expected to be SwiftUI with its own navigation.
  - **Koin's Navigation 3 integration** (`koin-compose-navigation3`): beta only.

## Consequences

- Adding a screen is a key, an `entry<Key> { … }` line and a callback on the screen that
  opens it.
- Navigation is Android code; the iOS app will need its own when it is built.
- Navigation itself is checked on a device, not by unit tests: the decisions it depends on
  (state, events) live in the ViewModels, which are tested.
