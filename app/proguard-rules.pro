# Add project specific ProGuard rules here.
# By default, the flags in this file are appended to flags specified
# in android-sdk/tools/proguard/proguard-android.txt
# You can edit the include path and order by changing the proguardFiles
# directive in build.gradle.
#
# For more details, see
#   http://developer.android.com/guide/developing/tools/proguard.html

-dontobfuscate
#-renamesourcefileattribute SourceFile
#-keepattributes SourceFile,LineNumberTable

-keep class com.hzy.lib7z.**{*;}
-keepclasseswithmembernames class * {
    @Download.* <methods>;
    @Upload.* <methods>;
    @DownloadGroup.* <methods>;
}

# LocalePlugin 混淆规则
-keep class com.mallotec.reb.localeplugin.** { *; }
-dontwarn com.mallotec.reb.localeplugin.**

-keep class com.termux.zerocore.ftp.new_ftp.** { *; }
-dontwarn com.termux.zerocore.ftp.new_ftp.**

-keep class org.apache.mina.** { *; }
-dontwarn org.apache.mina.**

-keep class org.apache.ftpserver.** { *; }
-dontwarn org.apache.ftpserver.**

# 保留 CmdEntryPoint 及其依赖（manifest、JNI、Binder、反射入口）
-keep class com.termux.x11.** { *; }
-keep class com.termux.shared.termux.x11.** { *; }
-dontwarn com.termux.x11.**
-dontwarn com.termux.shared.termux.x11.**

# 保留所有native方法
-keepclasseswithmembernames class * {
    native <methods>;
}

# 保留自定义异常类
-keep public class * extends java.lang.Exception

# 保留ActivityThread相关反射类
-keep class android.app.ActivityThread { *; }
-keepclassmembers class android.app.ActivityThread {
    public static *** currentActivityThread();
    public *** getSystemContext();
}

# 忽略无害警告 (减少构建噪音)
-dontwarn com.alipay.sdk.**
-dontwarn com.alipay.api.**
-dontwarn java.beans.**
-dontwarn com.google.zxing.**
-dontwarn com.lzy.okgo.**
-dontwarn cn.bingoogolapple.photopicker.**
-dontwarn com.draggable.library.extension.**

# 保护签名/注解信息（对 Gson/反射/注解框架关键）
-keepattributes Signature
-keepattributes *Annotation*

# 保护数据模型
-keep class com.termux.zerocore.bean.** { *; }

# 保护 TypeToken 的匿名子类，防止 R8 移除泛型信息导致运行时崩溃
-keep class com.google.gson.reflect.TypeToken { *; }
-keep class * extends com.google.gson.reflect.TypeToken

# EmmyLua Language Server
-dontwarn java.beans.Introspector

-dontobfuscate
-keepattributes SourceFile,LineNumberTable

# These are mainly needed in full R8 mode, but Connectbot uses these by default
# so we keep these to avoid any breakage.
-keepattributes InnerClasses


# Needed to keep R8 happy about Tink library (used by sshlib)
-dontwarn com.google.errorprone.annotations.Immutable
-dontwarn com.google.errorprone.annotations.CanIgnoreReturnValue
-dontwarn javax.annotation.Nullable

# Keep Kotlin Serialization
-dontwarn kotlinx.serialization.**

# Keep SSH classes
-dontwarn com.trilead.ssh2.**

# Keep Tink crypto
-dontwarn com.google.crypto.tink.**

-keep class com.gaurav.avnc.model.** { *; }
-dontwarn com.gaurav.avnc.model.**

-keep class com.gaurav.avnc.ui.vnc.** { *; }
-dontwarn com.gaurav.avnc.ui.vnc.**

# Keep BouncyCastle
-dontwarn org.bouncycastle.**

# Keep Conscrypt
-dontwarn org.conscrypt.**

# Keep OpenJSSE
-dontwarn org.openjsse.**

# Keep OkHttp platform implementations
-keep class okhttp3.internal.platform.** { *; }
-dontwarn okhttp3.internal.platform.**

# Keep serializers
-keepclassmembers class * implements kotlinx.serialization.KSerializer {
    public <methods>;
}

# Keep Parcelable classes
-keep class * implements android.os.Parcelable {
    public static final ** CREATOR;
}
# Jsoup

# Menu configs are instantiated reflectively from assets/mainmenu XML class
# names; R8 class merging must not rename/remove them.
-keep class com.termux.zerocore.config.mainmenu.config.** { *; }
-keep class com.termux.zerocore.config.ztcommand.navigation.** { *; }
# WebView JS bridge methods have no Java call sites.
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
# Gson models outside zerocore.bean
-keep class com.termux.zerocore.settings.timer.** { *; }
-keep class com.termux.zerocore.crashhistory.** { *; }

# Reflective calls with no direct reference (R8 would strip them)
-keepclassmembers class com.zp.z_file.ui.ZFileListFragment {
    public void observer(boolean);
}
-keepclassmembers class io.github.rosemoe.sora.widget.CodeEditor {
    public void setTypefaceText(android.graphics.Typeface);
    public void setTabWidth(int);
    public *** getProps();
}
# fileupload Servlet classes reference javax.servlet (not shipped, never loaded)
-dontwarn org.apache.commons.fileupload.servlet.**
-dontwarn javax.servlet.**
# SmartSwipe loads WrapperFactory by name; without this it silently degrades
-keep class com.billy.android.swipe.SmartSwipeWrapper$WrapperFactory { *; }
-keep class com.billy.android.swipe.**WrapperFactory { *; }
# JNI constructs JniResult reflectively (local-socket.cpp FindClass/GetMethodID)
-keep class com.termux.shared.jni.models.JniResult { <init>(...); }
# Editor settings reflect into CodeEditor members with no direct call sites
-keepclassmembers class io.github.rosemoe.sora.widget.CodeEditor {
    public void setTypefaceLineNumber(android.graphics.Typeface);
    public void setTypefaceBold(android.graphics.Typeface);
    public void setTypeface(android.graphics.Typeface);
    public void setTabSize(int);
    public void setTabLength(int);
    *** typefaceText;
    *** typefaceLineNumber;
    *** typefaceBold;
}
