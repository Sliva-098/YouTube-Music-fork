# Keep NewPipeExtractor / Rhino JS engine
-keep class org.mozilla.javascript.** { *; }
-keep class org.mozilla.classfile.ClassFileWriter
-dontwarn org.mozilla.javascript.**
-dontwarn java.beans.**
-dontwarn javax.script.**
-dontwarn jdk.dynalink.**
-dontwarn org.schabi.newpipe.**
-keep class org.schabi.newpipe.extractor.** { *; }
