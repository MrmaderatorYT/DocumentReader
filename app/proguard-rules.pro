# Room's consumer rules keep generated persistence code.
# YAML uses SafeConstructor only; no Java object tags or application reflection.
-keepattributes Signature,InnerClasses,EnclosingMethod

# LibreOffice JNI binds these exact Java names and callbacks.
-keep class org.libreoffice.kit.** { *; }

-keep class com.ccs.documentreader.reader.NativeOfficeOptions { *; }
