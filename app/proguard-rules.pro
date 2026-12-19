# Preserve stack trace line numbers while stripping local source paths
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Keep entry points referenced in AndroidManifest.xml (AAPT2 also emits rules)
-keep class com.example.yourhour.MainActivity
-keep class com.example.yourhour.VacationNoticeService
-keep class com.example.yourhour.BootReceiver
-keep class com.example.yourhour.ReminderReceiver
