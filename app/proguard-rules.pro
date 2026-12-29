# Room's consumer rules keep generated persistence code.
# YAML uses SafeConstructor only; no Java object tags or application reflection.
# These two classes ask for the name of their package, which R8 would otherwise remove.
-keepnames class org.yaml.snakeyaml.TypeDescription
-keepnames class org.yaml.snakeyaml.introspector.PropertySubstitute
-keepattributes Signature,InnerClasses,EnclosingMethod

# LibreOffice JNI binds these exact Java names and callbacks.
-keep class org.libreoffice.kit.** { *; }

-keep class com.ccs.documentreader.reader.NativeOfficeOptions { *; }
