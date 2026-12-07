# Shrink and optimise, but keep class and method names: the size win comes from dropping unused
# AndroidX code, not from renaming, and readable stack traces matter more in a sideloaded app
# where crash reports arrive as screenshots.
-dontobfuscate

# XmbHome: the page calls these through window.XmbHost, so R8 must keep them though no Java code does.
-keepclassmembers class com.gathin.tvhome.XmbHome$Host {
    @android.webkit.JavascriptInterface <methods>;
}
