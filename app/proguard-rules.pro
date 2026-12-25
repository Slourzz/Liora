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

# LiteRT-LM y MediaPipe Tasks GenAI (Edge AI)
-keep class com.google.ai.edge.litertlm.** { *; }
-dontwarn com.google.ai.edge.litertlm.**
-keep class com.google.mediapipe.tasks.genai.** { *; }
-dontwarn com.google.mediapipe.tasks.genai.**

# ML Kit Language ID
-keep class com.google.mlkit.** { *; }
-dontwarn com.google.mlkit.**

# Liora AI y Anotaciones de Traducción
-keep class com.liora.android.ai.** { *; }

# ONNX Runtime (JNI busca estas clases y métodos por nombre exacto en C++)
-keep class ai.onnxruntime.** { *; }
-dontwarn ai.onnxruntime.**

# AutoMix (Modelos de análisis, serialización y puente nativo)
-keep class com.liora.android.automix.** { *; }
