# The JNI layer (scid_jni.cpp) finds these by name.
-keep class io.github.patrickric.scidpocket.scidcore.ScidException { <init>(int, java.lang.String); }
-keepclasseswithmembers class io.github.patrickric.scidpocket.scidcore.ScidNative { native <methods>; }
