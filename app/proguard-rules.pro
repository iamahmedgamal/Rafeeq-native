# Rafeeq release keep rules (Muse, 16 Dec). Conservative: reflection-heavy
# surfaces keep their names; everything else is fair game for R8.
-keep class eg.rafeeq.app.widget.** { *; }
-keep class eg.rafeeq.app.notif.** { *; }
-keep class eg.rafeeq.trains.** { *; }
-keepattributes Signature, InnerClasses, EnclosingMethod
-keepattributes *Annotation*
-dontwarn org.json.**
