# android.car.* is provided by the head unit at run time (not in the APK).
-dontwarn android.car.**
# The car service calls these callbacks by name through the platform interface R8 cannot see.
-keep class * implements android.car.hardware.property.CarPropertyManager$CarPropertyEventCallback { *; }
