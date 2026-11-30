# app_process invokes main from a separate shell process.
-keep class com.andplay.app.shizuku.EmbeddedHelperMain {
    public static void main(java.lang.String[]);
}

# The standalone Shizuku host instantiates this Binder service by reflection.
-keep class com.andplay.app.shizuku.CarInputServiceImpl {
    public <init>(android.content.Context);
}

# JNI_OnLoad looks up this class and registers the native methods by name.
-keep class com.andplay.app.shizuku.adb.PairingContext {
    native <methods>;
}

# Conscrypt's KitKat and pre-KitKat socket adapters are outside minSdk 31.
-dontwarn com.android.org.conscrypt.SSLParametersImpl
-dontwarn org.apache.harmony.xnet.provider.jsse.SSLParametersImpl
