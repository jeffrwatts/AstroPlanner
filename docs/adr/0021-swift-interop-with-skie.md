# 0021. Swift interop with SKIE

- **Status:** Proposed
- **Date:** 2026-12-20

## Context

Kotlin/Native exposes Kotlin to Swift through Objective-C headers. That loses much of what the
shared ViewModels use: a `StateFlow` arrives as an opaque object Swift can't iterate, sealed
classes as unrelated subclasses with no exhaustive `switch`, enums as classes, and suspend
functions as completion handlers. ADR 0008 left the choice of bridge until the iOS app was
built.

The options:

- **SKIE** (Touchlab): a compiler plugin that adds a Swift layer to the framework: flows become
  `AsyncSequence`s with a current `value`, sealed classes and enums get exhaustive `switch`, and
  suspend functions become `async`.
- **KMP-NativeCoroutines:** flows and suspend functions only, through annotations on every
  exposed member and a Swift support library.
- **Hand-written wrappers** in iosMain: no dependency, but a wrapper per ViewModel, kept in
  step by hand.
- **Kotlin's Swift export:** experimental, and does not yet cover flows.

## Decision

Use **SKIE** (`co.touchlab.skie`, 0.10.16) on `:shared`. No annotations in shared code; Swift
reads `viewModel.uiState` with `for await` and `switch`es over sealed and enum types.

## Consequences

- SwiftUI code reads like ordinary Swift, and shared code needs nothing iOS-specific.
- SKIE is a compiler plugin, so it must support each Kotlin release before the project can
  upgrade Kotlin. Releases have usually followed Kotlin's within weeks (0.10.15 added Kotlin
  2.4.20). A Kotlin upgrade PR checks SKIE's compatibility first.
- SKIE lengthens the iOS framework link.
- If Kotlin's Swift export matures to cover flows, it can replace SKIE; the Swift call sites
  would change little.
