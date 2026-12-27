# WebRTC invokes Java callbacks from its native library.
-keep class org.webrtc.** { *; }
-keepclasseswithmembernames,includedescriptorclasses class * {
    native <methods>;
}
