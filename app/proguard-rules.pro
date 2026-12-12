# DocuView release rules.
# Room generates DAO implementations and keeps its own consumer rules, but retain
# the entities and database class explicitly for reflective/ARouter-style access.
-keep class kr.docuview.app.data.** { *; }
-keep class kr.docuview.app.reader.HwpJavascriptBridge { *; }
-keepattributes Signature,InnerClasses,EnclosingMethod
-dontwarn org.jetbrains.annotations.**
