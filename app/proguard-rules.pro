-keep class libXray.** { *; }
-keep interface libXray.** { *; }
-keep class app.nora.client.NoraVpnService { *; }
-keep class app.nora.client.NoraVpnService$* { *; }
-keepattributes RuntimeVisibleAnnotations,RuntimeVisibleParameterAnnotations,AnnotationDefault

# The Hiddify JNI bridge uses generated classes and method names.
-keep class com.hiddify.core.** { *; }
