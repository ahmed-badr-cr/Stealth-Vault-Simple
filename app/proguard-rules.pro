# Preserve Gson generic signatures and runtime annotations.
-keepattributes Signature
-keepattributes InnerClasses,EnclosingMethod
-keepattributes *Annotation*

-keep class com.google.gson.reflect.TypeToken { *; }
-keep class * extends com.google.gson.reflect.TypeToken

# Preserve every model serialized by StorageRepository and VaultTransferManager.
# Keeping all members also preserves JSON field names and constructor metadata.
-keep class com.stealth.vaultnotes.NoteItem { *; }
-keep class com.stealth.vaultnotes.VaultFileItem { *; }
-keep enum com.stealth.vaultnotes.VaultMediaType { *; }
-keep class com.stealth.vaultnotes.VaultTransferEntry { *; }
-keep class com.stealth.vaultnotes.VaultTransferJournal { *; }

# Preserve WebView JavaScript bridge entry points and their method names.
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
-keepattributes JavascriptInterface

# Retain useful crash line numbers while replacing source filenames.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
