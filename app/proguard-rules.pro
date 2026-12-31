# The source is public anyway, and crash reports stay readable
-dontobfuscate
-keepattributes SourceFile,LineNumberTable,Signature,*Annotation*

# Gson reads and writes these by the names of their fields
-keep class yetzio.yetcalc.models.HistoryItem { *; }
-keep enum yetzio.yetcalc.enums.NumberSystem { *; }

# EvalEx finds the parameters of its functions and operators with annotations
-keep class com.ezylang.evalex.** { *; }
-keep class * extends com.ezylang.evalex.operators.AbstractOperator { *; }
-keep class * extends com.ezylang.evalex.functions.AbstractFunction { *; }
-dontwarn lombok.**
