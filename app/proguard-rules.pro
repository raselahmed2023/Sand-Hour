# Preserve stack trace line numbers while stripping local source paths
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Keep entry points referenced in AndroidManifest.xml (AAPT2 also emits rules)
-keep class com.example.yourhour.MainActivity
-keep class com.example.yourhour.VacationNoticeService
-keep class com.example.yourhour.BootReceiver
-keep class com.example.yourhour.ReminderReceiver
-keep class com.example.yourhour.PrayerReminderReceiver
-keep class com.example.yourhour.widgets.ScreenTimeWidgetReceiver
-keep class com.example.yourhour.widgets.HabitsPrayerWidgetReceiver
-keep class com.example.yourhour.widgets.FocusWidgetReceiver
-keep class com.example.yourhour.widgets.TogglePrayerWidgetAction
-keep class com.example.yourhour.widgets.WidgetRefreshWorker
