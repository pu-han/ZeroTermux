package com.termux.app;

import android.content.Context;
import android.os.StrictMode;
import android.content.Intent;
import android.content.IntentFilter;
import android.widget.Toast;

import com.example.xh_lib.application.XHApplication;
import com.hzy.lib7z.Z7Extractor;
import com.lzy.okgo.OkGo;
import com.mallotec.reb.localeplugin.LocaleConstant;
import com.mallotec.reb.localeplugin.LocalePlugin;

import com.termux.BuildConfig;
import com.termux.shared.errors.Error;
import com.termux.shared.logger.Logger;
import com.termux.shared.termux.TermuxBootstrap;
import com.termux.shared.termux.TermuxConstants;
import com.termux.shared.termux.crash.TermuxCrashUtils;
import com.termux.shared.termux.file.TermuxFileUtils;
import com.termux.shared.termux.settings.preferences.TermuxAppSharedPreferences;
import com.termux.shared.termux.settings.properties.TermuxAppSharedProperties;
import com.termux.shared.termux.shell.TermuxShellManager;
import com.termux.shared.termux.shell.am.TermuxAmSocketServer;
import com.termux.shared.termux.shell.command.environment.TermuxShellEnvironment;
import com.termux.shared.termux.theme.TermuxThemeUtils;
import com.termux.zerocore.activity.UncaughtExceptionHandlerActivity;
import com.termux.zerocore.crashhistory.ZtCrashHistoryRecorder;
import com.termux.zerocore.config.mainmenu.MainMenuConfig;
import com.termux.zerocore.filetype.MyFileImageListener;
import com.termux.zerocore.filetype.MyZFileOpenListener;
import com.termux.zerocore.filetype.MyZFileOperateListener;
import com.termux.zerocore.ftp.utils.UserSetManage;
import com.termux.zerocore.utils.AppExecutors;
import com.termux.zerocore.libsu.LibSuManage;
import com.termux.zerocore.utils.ClipBoardUtil;
import com.termux.zerocore.clipboard.LegacyClipboardStartup;
import com.zp.z_file.common.ZFileManageHelp;
import com.zp.z_file.content.ZFileConfiguration;
import com.zp.z_file.util.LogUtils;
import com.zp.z_file.util.ZFileUUtils;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.io.UnsupportedEncodingException;
import java.util.concurrent.TimeUnit;

import okhttp3.OkHttpClient;

// ZeroTermux add {@
//public class TermuxApplication extends Application {
public class TermuxApplication extends XHApplication {
// @}
    private static final String LOG_TAG = "TermuxApplication";

    @Override
    protected void attachBaseContext(Context base) {
        super.attachBaseContext(base);
        installEarlyCrashLogger(base);
        // 先搬走超大的旧历史，别让启动流程读爆内存
        LegacyClipboardStartup.prepare(base);
    }

    /**
     * ContentProviders are installed before Application.onCreate(), so a
     * provider crash (e.g. the libaums UsbDocumentProvider receiver-flag
     * SecurityException fixed in 0.119.1) bypasses the normal crash handler.
     * Install a minimal logger as early as possible: append the stack trace
     * to crash.log in the app-specific external files dir (visible over USB /
     * file manager without root), then delegate to the previous handler.
     * onCreateInit() later replaces this with the full in-app handler.
     */
    private static void installEarlyCrashLogger(Context base) {
        final Thread.UncaughtExceptionHandler previous =
            Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread, e) -> {
            try {
                java.io.File dir = base.getExternalFilesDir(null);
                if (dir == null) dir = base.getFilesDir();
                if (dir != null) {
                    java.io.File log = new java.io.File(dir, "crash.log");
                    try (java.io.FileWriter w = new java.io.FileWriter(log, true);
                         java.io.PrintWriter pw = new java.io.PrintWriter(w)) {
                        pw.println("=== " + new java.util.Date() + " thread=" + thread.getName());
                        e.printStackTrace(pw);
                    }
                }
            } catch (Throwable ignored) {
            }
            if (previous != null) {
                previous.uncaughtException(thread, e);
            } else {
                android.os.Process.killProcess(android.os.Process.myPid());
                System.exit(10);
            }
        });
    }

    public void onCreate() {
        super.onCreate();

        if (BuildConfig.DEBUG) {
            StrictMode.setThreadPolicy(new StrictMode.ThreadPolicy.Builder()
                .detectDiskReads()
                .detectDiskWrites()
                .detectNetwork()
                .penaltyLog()
                .build());
        }

        Context context = getApplicationContext();

        // Set crash handler for the app
        TermuxCrashUtils.setDefaultCrashHandler(this);

        // Set log config for the app
        setLogConfig(context);

        Logger.logDebug("Starting Application");

        // Set TermuxBootstrap.TERMUX_APP_PACKAGE_MANAGER and TermuxBootstrap.TERMUX_APP_PACKAGE_VARIANT
        // ZeroTermux add {@
		//TermuxBootstrap.setTermuxPackageManagerAndVariant(BuildConfig.TERMUX_PACKAGE_VARIANT);
		TermuxBootstrap.setTermuxPackageManagerAndVariant("apt-android-7");
		// @}

        // Init app wide SharedProperties loaded from termux.properties
        TermuxAppSharedProperties properties = TermuxAppSharedProperties.init(context);

        // Init app wide shell manager
        TermuxShellManager shellManager = TermuxShellManager.init(context);

        // Set NightMode.APP_NIGHT_MODE
        TermuxThemeUtils.setAppNightMode(properties.getNightMode());

        // Check and create termux files directory. If failed to access it like in case of secondary
        // user or external sd card installation, then don't run files directory related code
        Error error = TermuxFileUtils.isTermuxFilesDirectoryAccessible(this, true, true);
        boolean isTermuxFilesDirectoryAccessible = error == null;
        if (isTermuxFilesDirectoryAccessible) {
            Logger.logInfo(LOG_TAG, "Termux files directory is accessible");

            error = TermuxFileUtils.isAppsTermuxAppDirectoryAccessible(true, true);
            if (error != null) {
                Logger.logErrorExtended(LOG_TAG, "Create apps/termux-app directory failed\n" + error);
                return;
            }

            // Setup termux-am-socket server
            TermuxAmSocketServer.setupTermuxAmSocketServer(context);
        } else {
            Logger.logErrorExtended(LOG_TAG, "Termux files directory is not accessible\n" + error);
        }

        // Init TermuxShellEnvironment constants and caches after everything has been setup including termux-am-socket server
        TermuxShellEnvironment.init(this);

        if (isTermuxFilesDirectoryAccessible) {
            TermuxShellEnvironment.writeEnvironmentToFile(this);
        }

        // ZeroTermux add {@
        onCreateInit();
        // @}
    }

    public static void setLogConfig(Context context) {
        Logger.setDefaultLogTag(TermuxConstants.TERMUX_APP_NAME);

        // Load the log level from shared preferences and set it to the {@link Logger.CURRENT_LOG_LEVEL}
        TermuxAppSharedPreferences preferences = TermuxAppSharedPreferences.build(context);
        if (preferences == null) return;
        preferences.setLogLevel(null, preferences.getLogLevel());
    }

    /***************************************** ZERO TERMUX START ******************************************/
    private String collectExceptionInfo(Exception extra) {
        ByteArrayOutputStream byteArrayOutput = new ByteArrayOutputStream();
        PrintStream printStream = new PrintStream(byteArrayOutput);
        extra.printStackTrace(printStream);
        try {
            // No Toast here: the crashing thread may have no Looper, and a
            // secondary exception would abort the crash handler itself.
            return byteArrayOutput.toString("utf-8");
        } catch (UnsupportedEncodingException e) {
            e.printStackTrace();
        }
        return "are.you.kidding.me.NoExceptionFoundException: This is a bug, please contact developers!";
    }

    private void onCreateInit() {

        ZFileUUtils.initUUtils(mContext, mHandler);

        LogUtils.isShow = UserSetManage.Companion.get().getZTUserBean().isOutputLOG();

        LocalePlugin.INSTANCE.init(this, LocaleConstant.CUSTOM_WAY_TO_UPDATE_INTERFACE); // RECREATE mode two-arg registerReceiver crashes target34+
        OkGo.getInstance().init(this);
        ZFileManageHelp.getInstance().init(new MyFileImageListener());
        ZFileManageHelp.getInstance().setFileOperateListener(new MyZFileOperateListener());
        ZFileManageHelp.getInstance().setFileOpenListener(new MyZFileOpenListener());
        ZFileConfiguration.Companion.setMApplicationContext(this);
        OkHttpClient okHttpClient = OkGo.getInstance().getOkHttpClient();

        okHttpClient.newBuilder().connectTimeout(10, TimeUnit.SECONDS).readTimeout(20, TimeUnit.SECONDS)
            .build();
        OkGo.getInstance().setOkHttpClient(okHttpClient);

        Thread.setDefaultUncaughtExceptionHandler((thread, e) -> {
            ZtCrashHistoryRecorder.record(TermuxApplication.this, thread, e);
            Intent intent = new Intent(TermuxApplication.this, UncaughtExceptionHandlerActivity.class);
            intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            intent.putExtra("error", collectExceptionInfo(e instanceof Exception ? (Exception) e : new Exception(e)));
            TermuxApplication.this.startActivity(intent);
            System.exit(1);//关闭已奔溃的app进程
        });
        MainMenuConfig.init(this);
        com.termux.zerocore.workstation.ZtWorkstationLifecycleHelper.register(this);
        AppExecutors.INSTANCE.io(() -> {
            LibSuManage.getInstall().initTimer();
            com.termux.zerocore.settings.timer.TimerResumeHelper.tryResumeTimer(this);
            new ClipBoardUtil().registerClipEvents();
        });
/*        new Thread(new Runnable() {
            @Override
            public void run() {
                BusyBoxManager.INSTANCE.init();
            }
        }).start();*/
		// @}
    }
    /***************************************** ZERO TERMUX END ******************************************/

}

