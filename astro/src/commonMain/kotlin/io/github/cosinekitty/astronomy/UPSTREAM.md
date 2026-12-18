# Astronomy Engine (vendored)

`astronomy.kt` in this folder is **Astronomy Engine** for Kotlin, by Don Cross, used under the
MIT License (see [`LICENSE`](LICENSE), unchanged from upstream).

- Project: https://github.com/cosinekitty/astronomy
- File: `source/kotlin/src/main/kotlin/io/github/cosinekitty/astronomy/astronomy.kt`
- Commit: `826e26ff3a6dc03ee46658b1138fef582d96c5d9` (2025-01-27; includes fixes made after the
  v2.1.19 release)
- SHA-256 of the unmodified file: `d4213f7e2afc4553dfdf1d78a9c453a5c420cb77b280a2a092bb607618acd97b`

The upstream library is published for the JVM only. AstroPlanner vendors the source so the same
code also compiles for iOS (Kotlin/Native). The package name is kept, so every import shows where
the code comes from. This copy is not published as a library.

## Changes from upstream

The unmodified file was committed first; `git log -p` on this folder shows each change. All
changes are for Kotlin Multiplatform compatibility; no calculation is changed.

| Change | Why |
|---|---|
| A comment below the license header pointing here | So changes are never attributed to upstream |
| `@file:JvmName` written as `@file:kotlin.jvm.JvmName`; imports of `kotlin.jvm.JvmStatic` and `kotlin.jvm.JvmOverloads` | These annotations are not imported by default in common code |
| `Time.toString()` pads with `padStart` instead of `String.format` | `String.format` is JVM-only |
| The Pluto segment cache locks on an atomicfu `SynchronizedObject` instead of `synchronized(plutoCache)` | `synchronized` on an arbitrary object is JVM-only |

## Updating

1. Replace `astronomy.kt` with the new upstream file and commit it alone, unmodified.
2. Reapply the changes above in a second commit; update the commit, date and hash here.
3. Run `./gradlew :astro:allTests`: the reference tests compare against JPL Horizons.

Problems found in this copy are first checked against the unmodified upstream file. Only those
that reproduce there are reported upstream.
