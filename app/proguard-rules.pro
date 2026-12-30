# Xposed entry point must keep its name and no-arg constructor.
-keep class com.opencards.app.XposedHook { *; }
-keep class de.robv.android.xposed.** { *; }

# Android components are referenced from the manifest.
-keep class com.opencards.app.MainActivity { *; }
-keep class com.opencards.app.ShortcutHandlerActivity { *; }
-keep class com.opencards.app.TilePreferencesActivity { *; }
-keep class com.opencards.app.ShortcutService { *; }
-keep class com.opencards.app.CardTileService { *; }
-keep class com.opencards.app.WalletService { *; }
-keep class com.opencards.app.AutoDisableReceiver { *; }
-keep class com.opencards.app.NotificationActionReceiver { *; }
