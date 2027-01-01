# 0041. Threading: a main-safe data layer

- **Status:** Proposed
- **Date:** 2027-01-01

## Context

TestFlight build 83 reported a 3-second hang on the main thread at launch (#213). A profile of a
fresh launch found the 5 MB photometry index, about 16,000 entries, being decoded and mapped on the
main thread. That happened on both platforms, because the code is shared. PR #214 moved that work
off the main thread.

The cause was structural, not one bad line. No layer owns threading today:

- **ViewModel coroutines run on the main thread.** `viewModelScope` uses `Dispatchers.Main` on
  Android and on iOS, where Kotlin's main dispatcher is the main queue. Swift calls into shared
  ViewModels from the main actor too.
- **Ktor decodes on the caller's thread.** Its engines do the network I/O on their own threads,
  but the ContentNegotiation plugin turns the bytes into objects in the calling coroutine. Google's
  data layer guide lists Ktor's suspend calls as main-safe. That is true of the I/O, not of the
  decoding. Retrofit's converters do decode on OkHttp's threads, but Retrofit doesn't run in shared
  Kotlin code.
- **A repository Flow's `map` and sorting run where the Flow is collected.** They are off the main
  thread only if the ViewModel happens to add `flowOn`. `SkyTonightViewModel` collects the catalog
  twice: once under `flowOn` and once without, for thumbnails. So the catalog's mapping and
  sorting run on the main thread after every database change.
- **Each of eight ViewModels takes a `computeDispatcher`** and remembers its own `flowOn`. The
  fixes so far (`decodeOffMain`, one `withContext` in the photometry repository) are patches at the
  call sites that happened to hurt.
- **The Objects screen's ViewModel refreshes the photos and the photometry index** when it opens,
  so they are cached for offline use. That is work for the whole app, started from one screen's
  scope.

Google's guidance (the [data layer](https://developer.android.com/topic/architecture/data-layer)
guide, [coroutines best practices](https://developer.android.com/kotlin/coroutines/coroutines-best-practices),
[Kotlin flows on Android](https://developer.android.com/kotlin/flow)):
- data sources and repositories are main-safe, and each moves its own long-running work off the
  main thread;
- dispatchers are injected;
- a repository applies `flowOn` after its mapping;
- work that outlives a screen runs in an injected application scope.

## Decision

1. **Everything below the ViewModel is main-safe.** Any data source, repository or use case may be
   called from the main thread. Each one moves its own heavy work (decoding, mapping, sorting,
   parsing, astronomy loops) off it. Callers never need to know.
2. **Dispatchers are injected.** A small `AppDispatchers(io, default)` is bound once in DI. Classes
   take it in their constructor, and tests pass a test dispatcher. No class below the ViewModel
   names `Dispatchers.Default` or `Dispatchers.IO` directly, except the DI binding and Room's
   builder.
3. **Ktor data sources decode on `default`.** A request and its `.body()` run inside
   `withContext(dispatchers.default)`. `decodeOffMain` becomes that, using the injected
   dispatcher. Small replies (lookup, place details) follow the same rule, so it has no exceptions.
4. **Repository Flows end with `flowOn(dispatchers.default)`,** after their mapping and sorting,
   as in Google's sample. Room already runs its queries on its own threads. The `flowOn` is for
   the work the repository adds on top.
5. **Screen calculations run on the injected `default` dispatcher.** Much of the astronomy for a
   screen (photometry rows, campaign counts, the sky list) is worked out inside the ViewModel's
   combined Flow. That may stay there: the Flow ends with `flowOn(dispatchers.default)`, and the
   ViewModel takes `AppDispatchers` instead of a `computeDispatcher` defaulting to
   `Dispatchers.Default`. It keeps `conflate` (or an equivalent) where only the latest result
   matters, so a slider drag doesn't queue up stale calculations. A calculation moves into a use
   case when it is shared across screens or complex enough to test alone, and then the use case is
   main-safe like the rest of the domain layer. Threading is no reason to extract one by itself.
6. **Everything else in a ViewModel is light:** combining finished values into UI state, on the
   main thread. A Flow that several parts of one ViewModel need is collected once and shared. It
   isn't collected twice.
7. **Startup sync runs in the application scope, not a screen's.** A `StartupSync`, started once
   by each platform's entry point in an injected application `CoroutineScope`
   (`SupervisorJob() + default`), refreshes the photo list and the photometry index (with the added
   targets' files) once per launch. The catalog stays with the Objects screen, because that screen
   shows its download and its errors; it refreshes it when it opens and on pull to refresh.
   Screens only trigger refreshes of their own data.
8. **Main-safe is not thread-safe.** Shared mutable state in a repository (such as the photometry
   repository's pending map) is guarded by a `Mutex` or held in a `MutableStateFlow` changed with
   `update`, because main-safe code runs on several threads at once.

## Guards

- **Tests:** a test pattern for repositories and use cases. They run on a test dispatcher that
  stands in for the main thread, with fakes that record which dispatcher they ran on. The test
  asserts that decoding, mapping and computation didn't run on the main stand-in.
- **Review:** the Reviewer agent's main-safety check (PR #218) is rewritten against these rules.
- **Documentation:** the "Threading" section of `docs/architecture.md` states the rules. The
  agents read it, and so does anyone new to the code.

## Consequences

- A ViewModel author can call anything in the data or domain layer without thinking about threads.
  That removes the class of bug behind #213, on both platforms.
- More constructor parameters: each data source, repository and computing ViewModel takes
  `AppDispatchers`. This is bound once in DI.
- Where a calculation lives stays a layering choice. Point 5 first said every heavy calculation
  would sit in a main-safe use case. Looking at the ViewModels showed the work spread through
  eight of them, already off the main thread under their own `flowOn`. Extracting it all would
  move code without making anything safer, so point 5 was narrowed before acceptance.
- `flowOn` adds a buffer between upstream and collector. For UI state that is the usual choice.
  Where a Flow must not lose values, it is collected without conflation.
- The photo and photometry refreshes at launch no longer depend on the Objects screen being
  shown, and they outlive it. A refresh's failure is still reported as a `HandledFailure`, but no
  screen shows it unless that screen asked.
- Point 7 first put the catalog in the startup sync too. Its download drives the Objects screen's
  spinner and error message, so moving it would have needed a shared refresh status for one
  screen. It stays with that screen.
- The migration is several small PRs:
  1. `AppDispatchers` and the data sources;
  2. the repositories' Flows;
  3. the ViewModels take the injected dispatcher;
  4. `StartupSync`.

  Each lands with its tests. Until all have landed, the rules describe the target, and the
  architecture doc says which parts are done.
