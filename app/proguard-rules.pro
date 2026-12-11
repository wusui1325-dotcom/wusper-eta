-keepattributes SourceFile,LineNumberTable,Signature,*Annotation*

-keepclassmembers class * implements android.os.Parcelable {
    public static final ** CREATOR;
}

-keep class com.wusper.eta.widget.EtaWidgetTiny { *; }
-keep class com.wusper.eta.widget.EtaWidgetWide { *; }
-keep class com.wusper.eta.widget.EtaWidgetSquare { *; }

-keep class com.google.android.gms.maps.MapView { *; }
-keep class com.google.android.gms.maps.GoogleMap { *; }
-keep class com.google.android.gms.maps.MapFragment { *; }
-keep class com.google.android.gms.maps.SupportMapFragment { *; }
-dontwarn com.google.android.gms.**

-keep class com.onemorethink.liquidglass.** { *; }
-keep class androidx.compose.ui.graphics.layer.** { *; }
-dontwarn android.graphics.RenderEffect
-dontwarn android.graphics.RuntimeShader
