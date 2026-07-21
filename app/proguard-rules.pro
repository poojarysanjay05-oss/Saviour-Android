# Kotlinx Serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keep,includedescriptorclasses class com.expensetracker.saviour.**$$serializer { *; }
-keepclassmembers class com.expensetracker.saviour.** {
    *** Companion;
}
-keepclasseswithmembers class com.expensetracker.saviour.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Firebase
-keep class com.google.firebase.** { *; }
-keep class com.google.android.gms.** { *; }

# ML Kit
-keep class com.google.mlkit.** { *; }
