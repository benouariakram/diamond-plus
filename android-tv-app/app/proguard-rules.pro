# Diamond+ ProGuard / R8 Rules
-keepattributes *Annotation*
-keep class com.diamondplus.player.data.remote.** { *; }
-keep class com.diamondplus.player.data.local.** { *; }
-keep class com.diamondplus.player.core.identity.** { *; }
-keep class com.diamondplus.player.ui.splash.RemotePlaylistDto { *; }
-keep class androidx.media3.** { *; }
-keep class androidx.car.app.** { *; }
-keep class com.diamondplus.player.auto.** { *; }
