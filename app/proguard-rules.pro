# Keep rules for Living Seasons release builds (when R8 minification is enabled)

# Preserve Moshi generated adapters and weather DTOs
-keep class com.squareup.moshi.** { *; }
-keep @com.squareup.moshi.JsonClass class * { *; }
-keep class com.example.data.OpenMeteoResponse { *; }
-keep class com.example.data.CurrentWeatherDto { *; }
-keep class com.example.data.DailyWeatherDto { *; }
-keep class com.example.data.GeocodingResponse { *; }
-keep class com.example.data.GeocodingResultDto { *; }

# Keep Retrofit interfaces and generic signatures
-keepattributes Signature, InnerClasses, EnclosingMethod
-keepattributes RuntimeVisibleAnnotations, RuntimeVisibleParameterAnnotations
-keepclassmembers,allowshrinking,allowobfuscation interface * {
    @retrofit2.http.* <methods>;
}

# Suppress harmless optional warnings from OkHttp
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn retrofit2.**

# Preserve WallpaperService and JobService entry points
-keep class com.example.wallpaper.LivingSeasonsWallpaperService { *; }
-keep class com.example.data.WeatherSyncJobService { *; }
