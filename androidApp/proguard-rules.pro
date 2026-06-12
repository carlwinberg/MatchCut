# R8 keep-rules for the Match Cut release build (MCG-69 Phase A).
#
# Most libraries (Ktor, SQLDelight, kotlinx.serialization) ship their own consumer
# rules, but kotlinx.serialization is the one the design page explicitly flags: an
# R8-mangled serializer breaks submit/leaderboard (and pack sync) while offline play
# still works, so it slips through a smoke test. These rules keep the generated
# serializers + the wire models explicitly.

# --- kotlinx.serialization (canonical rules) ---
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**

# Keep the Companion of every @Serializable class and its serializer() accessor.
-if @kotlinx.serialization.Serializable class **
-keepclassmembers class <1> {
    static <1>$Companion Companion;
}
-if @kotlinx.serialization.Serializable class ** {
    static **$* *;
}
-keepclassmembers class <2>$<3> {
    kotlinx.serialization.KSerializer serializer(...);
}

# Keep every generated *$$serializer (its descriptor bakes in the JSON field names).
-keep,includedescriptorclasses class **$$serializer { *; }
-keepclassmembers class ** {
    *** Companion;
}

# Belt-and-suspenders: keep the wire/data models (protocol + shared) and their members
# so field names and serializers survive shrinking.
-keep class com.swordstream.matchcut.protocol.** { *; }
-keep class com.swordstream.matchcut.data.*Models* { *; }
-keepclassmembers @kotlinx.serialization.Serializable class com.swordstream.matchcut.** {
    *** *;
}

# --- Ktor / OkHttp ---
-dontwarn org.slf4j.**
-dontwarn io.ktor.**
-keepclassmembers class io.ktor.** { volatile <fields>; }
# OkHttp pulls in optional platform integrations that aren't on Android.
-dontwarn okhttp3.internal.platform.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# --- okio ---
-dontwarn okio.**

# --- SQLDelight (android-driver uses framework SQLite; keep the runtime) ---
-keep class app.cash.sqldelight.** { *; }
-dontwarn app.cash.sqldelight.**

# --- Coroutines (debug-only internals R8 warns about) ---
-dontwarn kotlinx.coroutines.**
