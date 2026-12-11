# Room, Hilt, WorkManager, Firebase and Lottie bring their own rules, and nothing in this app is
# looked up by name or turned into JSON by reflection, so there are no keep rules here on purpose.

# Readable Crashlytics reports: keep line numbers, hide the file names.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# An annotation the Play review library mentions but does not ship. Nothing uses it at run time.
-dontwarn com.google.android.gms.common.annotation.NoNullnessRewrite
