# Keyfree release R8 rules — conservative keeps for reflection-based libraries.
-keepattributes Signature,InnerClasses,EnclosingMethod,RuntimeVisibleAnnotations,RuntimeVisibleParameterAnnotations
-keepattributes *Annotation*

# Our app entry points and model serialization roots
-keep class com.arch.keyfree.MainActivity { *; }
-keep class com.arch.keyfree.ProjectStore { *; }

# Media3 / ExoPlayer (consumer rules cover most; keep player APIs safe)
-dontwarn org.mozilla.javascript.**
-keep class org.tensorflow.lite.** { *; }
-dontwarn org.tensorflow.lite.**
-dontwarn com.google.mediapipe.**
