# R8 rules for release builds. The libraries in use (Ktor, kotlinx.serialization, Room, Koin,
# OkHttp, Compose) ship their own consumer rules; add app-specific rules here only when a
# release build proves they are needed, with a comment saying why.

# Keep file names and line numbers so crash reports, after deobfuscation with the uploaded
# mapping file, point at real source lines.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
