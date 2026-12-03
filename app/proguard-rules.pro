# Retrofit / OkHttp / Gson rules
-keepattributes Signature, InnerClasses, EnclosingMethod
-keepattributes RuntimeVisibleAnnotations, RuntimeVisibleParameterAnnotations
-keep class com.aura.assistant.ai.api.** { *; }
-keep class com.aura.assistant.domain.model.** { *; }
-dontwarn okhttp3.**
-dontwarn okio.**
