# 0008. Shared ViewModels and UI state

- **Status:** Accepted
- **Date:** 2026-12-17

## Context

Project goal: shared Kotlin ViewModels, with only the UI differing per platform. Screens follow
unidirectional data flow: state flows down, events flow up.

## Decision

- ViewModels live in `:shared` and extend **AndroidX `ViewModel`** (`lifecycle-viewmodel`, KMP),
  using `viewModelScope` for work tied to the screen. The library is exposed as an `api`
  dependency so both apps see the base class.
- **One immutable UI state per screen**, e.g. `CatalogUiState`, exposed as
  `StateFlow<…UiState>`, built with `combine(...).stateIn(viewModelScope,
  WhileSubscribed(5_000), initial)`. The five-second window keeps work alive across
  configuration changes without running in the background indefinitely.
- **Events are plain functions** on the ViewModel (`refresh()`, `refreshErrorShown()`).
  One-off messages, such as a failed refresh, are part of the state and cleared by the UI once
  shown. There are no separate event channels, so nothing is lost if the UI isn't collecting.
- UI state may contain domain models directly (`DeepSkyObject`). Formatting and string
  resources belong to the platform UI.
- **Android UI:** a stateful `…Route` composable gets the ViewModel (`koinViewModel()`) and
  collects state with `collectAsStateWithLifecycle()`. It passes state and callbacks to a
  stateless `…Screen` composable, which is what previews and UI tests use.
- **Tests** run in common code with fake repositories and a test main dispatcher.
- **iOS:** how SwiftUI observes `StateFlow` is decided when the iOS app is built (Stage 3),
  in its own ADR.

## Consequences

- Screen logic is written and tested once for both platforms.
- The state-only approach means every message needs an explicit "shown" event. That is
  slightly more code, in exchange for not losing messages.
