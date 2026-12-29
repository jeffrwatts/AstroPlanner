# 0028. Tabs, each with its own back stack

- **Status:** Proposed
- **Date:** 2026-12-24 (amended 2026-12-28: Tools tab, no Settings; then Sky, Photometry, Plan, Tools with the site in the date header)

## Amendment 2026-12-28 (second): Sky, Photometry, Plan, Tools; the site in the date header

The app is a planner: two tabs find targets, and a third gathers the ones chosen. The tabs say so.

- **Names and order:** Sky (was Tonight), Photometry, Plan (was My list), Tools. The two places to
  find targets sit side by side, then the plan they feed, then Tools. Sky opens at launch and Back
  from another tab's first screen returns to it, as Tonight did. "Tonight" was misleading for a
  screen mostly used to plan other nights; the header's Tonight button keeps the word where it is
  true. Code names (`SkyTonightViewModel`, `MyListViewModel`, `MyListKey`) are unchanged.
- **The site is the first line of the date header,** on Sky, Photometry and Plan alike: a pin, the
  site name in body type and a chevron, opening the same sheet as before. The site and the time
  shown are app-wide, so one header on every planning tab states where and when without being a
  copy that could disagree. The site name no longer fills the top bar, which shows the tab name.
- **`SiteChoiceViewModel`** holds the site line and its sheet: the site in use, the saved sites,
  switching. Each tab's header uses it, in place of `SkyTonightViewModel` exposing the sites.
- **AAVSO campaigns are found from Photometry's search,** as its third choice beside variable stars
  and standard fields (ADR 0038, amended), not from a top-bar button and a screen of their own.

## Amendment 2026-12-28: a Tools tab, and no Settings

The fourth tab is now **Tools**, as foreseen below. Its first screen is a grid: Polar alignment as a
large first tile, then Sites and Equipment side by side, then About (Credits, Version). Each tile
pushes its screen on the Tools stack.

- **Settings is gone.** Its sections became the Sites screen (device location, saved sites, the
  minimum altitude) and the Equipment screen, each with its own shared ViewModel
  (`SitesViewModel`, `EquipmentViewModel`) in place of `SettingsViewModel`. No top bar has a gear.
- **The site is switched from Tonight.** Tonight's title is the site name as a button; it opens a
  bottom sheet with the device location and the saved sites, the one in use checked, and an "Add or
  edit sites" link that pushes Sites on Tonight's stack. `SkyTonightViewModel` exposes the saved
  sites and the selection for it. (Replaced by the second amendment above: the site is in the date
  header of every planning tab.)
- **Sites still opens on other tabs' stacks** when a screen there needs a position (Tonight's
  message without one, Polar alignment's), as Settings did.

The rules about Settings below are kept as the record of the earlier choice.

## Context

Until now the app had one back stack with Sky Tonight at its root. Settings and Polar alignment
were icons in Sky Tonight's top bar; every other screen was pushed from there (ADRs 0014, 0020).

My list (bookmarked objects, ADR 0029) is a second main screen, not a step down from
Sky Tonight, and photometry is planned as another. A single stack would make them detours from
Sky Tonight and lose their place each time the user went back.

## Decision

- **Top-level tabs:** Tonight · My list · Alignment, in a bottom bar with labels. Photometry is
  expected to become the fourth tab. Four labelled tabs stay readable at 200 % text; five is the
  most either platform supports and is tight at large text.
- **Settings is not a tab.** It is opened from a gear in each tab's top bar and pushed on that
  tab's stack. It is used rarely and that is where people look for it.
- **Alignment is a tab** because it is used at the mount every session. If more field tools
  arrive, it can become a Tools tab without changing this structure.
- **Each tab has its own back stack.** Opening details from My list, switching to Tonight and
  back returns to those details. Selecting the tab already shown returns it to its first screen.
- **Pushed screens** (details, field of view, Jupiter, add object, settings) open on the stack of
  the tab they were reached from. The bar stays visible on them, as on iOS.
- **Android** (Navigation 3, ADR 0014):
  - One `NavBackStack` per tab from `rememberNavBackStack`, all saved across configuration
    changes and process death; the selected tab is saved too.
  - Each stack is turned into entries with `rememberDecoratedNavEntries`, with its own saveable
    state and `ViewModelStore` decorators, so a hidden tab keeps its screens' state and
    ViewModels. `NavDisplay` is given Tonight's entries followed by the selected tab's.
  - Back pops within the tab; from another tab's first screen it returns to Tonight; from
    Tonight's first screen it leaves the app (Material's guidance for bottom navigation).
  - `NavigationSuiteScaffold` (`material3-adaptive-navigation-suite`, in the Compose BOM) draws
    the bar, and a side rail when the window is at least 600 dp wide (phone landscape, tablets),
    where a bottom bar would take a quarter of the height.
- **iOS** (SwiftUI, ADR 0020): a `TabView` with a `NavigationStack` and its own path per tab.
  Selecting the shown tab clears its path.
- **Shared code is unchanged.** Navigation stays platform UI; ViewModels do not know about tabs.
- **Not chosen:**
  - **A single stack with My list pushed from Sky Tonight:** My list would lose its place on
    every Back, and photometry would make the top bar crowded.
  - **Five tabs including Settings:** the bar's limit, with photometry still to come.
  - **One shared back stack across tabs** (the bar only replaces the root): simpler, but
    switching tabs would throw away the screen the user was on.

## Consequences

- Adding a top-level screen is a `TopLevel` entry on Android and an `AppTab` case on iOS, plus
  its root screen.
- A screen pushed from two tabs can be open in both at once with separate state; each tab's
  decorators keep them apart.
- Polar alignment's one-time camera prompt is remembered across tab switches, since its screen
  now leaves and re-enters composition without being popped.
- Navigation is checked on a device or simulator, as before: back behaviour, tab re-selection and
  state kept across tab switches.
