# Gson reflects over the CCloud API models and persisted favorite data.
-keep class com.amir.movieapp.models.** { *; }
-keepattributes Signature,*Annotation*,InnerClasses,EnclosingMethod

# Keep Retrofit service method annotations and generic signatures.
-keepattributes RuntimeVisibleAnnotations,RuntimeVisibleParameterAnnotations,AnnotationDefault
