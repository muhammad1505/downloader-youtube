-keep class com.yausername.** { *; }
-keep class com.fasterxml.jackson.** { *; }
-dontwarn org.slf4j.**
# Jackson's optional desktop-JVM annotations and DOM bootstrap are absent on Android.
-dontwarn java.beans.ConstructorProperties
-dontwarn java.beans.Transient
-dontwarn org.w3c.dom.bootstrap.DOMImplementationRegistry

# Commons Compress discovers ZIP extra fields reflectively during runtime extraction.
# Preserve concrete classes and public no-argument constructors in optimized APKs.
-keep class * implements org.apache.commons.compress.archivers.zip.ZipExtraField {
    public <init>();
}

# AndroidViewModel's factory invokes this Application constructor reflectively.
-keepclassmembers class id.local.tubeflow.core.PlayerViewModel {
    public <init>(android.app.Application);
}

# ONNX Runtime discovers JNI entry points reflectively. Model remains an optional download.
-keep class ai.onnxruntime.** { *; }
-keepclassmembers class id.local.tubeflow.core.KaraokeViewModel {
    public <init>(android.app.Application);
}

# NewPipeExtractor untuk jalur putar cepat. Rhino membongkar tanda tangan JavaScript
# YouTube secara reflektif; pola timeago dan field protobuf juga dibaca lewat nama.
# Jangan biarkan R8 mengganti nama atau membuang kelas NewPipe. Di rilis 1.1.107 jalur cepat
# selalu gagal dengan nama galat teracak (qa0).
-keep class org.schabi.newpipe.extractor.** { *; }
-keep class com.grack.nanojson.** { *; }
-keep class org.mozilla.javascript.** { *; }
-keep class org.mozilla.javascript.engine.** { *; }
-keep class org.mozilla.classfile.ClassFileWriter
-keep class javax.script.** { *; }
-dontwarn javax.script.**
-keep class jdk.dynalink.** { *; }
-dontwarn jdk.dynalink.**
-dontwarn org.mozilla.javascript.JavaToJSONConverters
-dontwarn org.mozilla.javascript.tools.**
-keepclassmembers class * extends com.google.protobuf.GeneratedMessageLite {
    <fields>;
}
