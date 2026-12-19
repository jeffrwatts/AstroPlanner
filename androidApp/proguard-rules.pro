# R8 rules for release builds. The libraries in use (Ktor, kotlinx.serialization, Room, Koin,
# OkHttp, Compose) ship their own consumer rules; add app-specific rules here only when a
# release build proves they are needed, with a comment saying why.

# Keep file names and line numbers so crash reports, after deobfuscation with the uploaded
# mapping file, point at real source lines.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# kotlinx-datetime's JVM time zone code references java.time.zone.ZoneRulesProvider, which is
# not part of the Android SDK. Android uses its own time zone path, so the reference is never
# resolved at runtime; without this rule R8 stops the release build on the missing class.
-dontwarn java.time.zone.ZoneRulesProvider
