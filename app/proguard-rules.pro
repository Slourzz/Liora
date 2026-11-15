# Reglas de ProGuard/R8 para el módulo :app

# Mozilla Rhino JS (Requiere reflexión para evaluar el código de YouTube Music)
-keep class org.mozilla.javascript.** { *; }
-keep class org.mozilla.classfile.** { *; }
-dontwarn org.mozilla.javascript.**

# Ktor y Kotlinx Serialization (Para decodificar los JSON de InnerTubeX)
-keepattributes *Annotation*, InnerClasses
-keep class kotlinx.serialization.** { *; }
-keep @kotlinx.serialization.Serializable class * { *; }

# InnerTubeX (Asegura que las clases del resolutor no desaparezcan)
-keep class com.github.innertubex.** { *; }
