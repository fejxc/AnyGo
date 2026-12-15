package com.sunyun.anygo;

import android.app.Application;
import android.content.pm.ApplicationInfo;

import androidx.preference.PreferenceManager;

import com.amap.api.location.AMapLocationClient;
import com.amap.api.maps.MapsInitializer;
import com.amap.api.services.core.ServiceSettings;

import com.elvishew.xlog.LogConfiguration;
import com.elvishew.xlog.LogLevel;
import com.elvishew.xlog.XLog;
import com.elvishew.xlog.printer.ConsolePrinter;
import com.elvishew.xlog.printer.Printer;
import com.elvishew.xlog.printer.file.FilePrinter;
import com.elvishew.xlog.printer.file.backup.NeverBackupStrategy;
import com.elvishew.xlog.printer.file.clean.FileLastModifiedCleanStrategy;
import com.elvishew.xlog.printer.file.naming.ChangelessFileNameGenerator;

import java.io.File;

public class GoApplication extends Application {
    public static final String APP_NAME = "AnyGo";
    public static final String LOG_FILE_NAME = APP_NAME + ".log";
    private static final long MAX_TIME = 1000 * 60 * 60 * 24 * 3; // 3 days
    private static volatile boolean sLogEnabled = true;

    public static void setLogEnabled(boolean enabled) {
        sLogEnabled = enabled;
    }

    @Override
    public void onCreate() {
        super.onCreate();

        initXlog();

        // 崩溃黑匣子：未捕获异常写入 XLog（问题反馈分享的日志）与独立 crash 文件，随后按系统默认流程退出
        final Thread.UncaughtExceptionHandler systemHandler = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread, throwable) -> {
            try {
                XLog.e("UNCAUGHT CRASH on " + thread.getName(), throwable);
                File dir = getExternalFilesDir("Logs");
                if (dir != null) {
                    File crashFile = new File(dir, "crash-" + System.currentTimeMillis() + ".txt");
                    try (java.io.FileOutputStream fos = new java.io.FileOutputStream(crashFile)) {
                        fos.write(("Thread: " + thread.getName() + "\n\n").getBytes(java.nio.charset.StandardCharsets.UTF_8));
                        fos.write(android.util.Log.getStackTraceString(throwable).getBytes(java.nio.charset.StandardCharsets.UTF_8));
                    }
                }
            } catch (Throwable ignored) {
            }
            if (systemHandler != null) {
                systemHandler.uncaughtException(thread, throwable);
            } else {
                android.os.Process.killProcess(android.os.Process.myPid());
                System.exit(10);
            }
        });

        applyAmapApiKey(this);

        // 高德 SDK 8.1.0 起要求先调用隐私合规接口，否则 SDK 无法工作
        MapsInitializer.updatePrivacyShow(this, true, true);
        MapsInitializer.updatePrivacyAgree(this, true);
        AMapLocationClient.updatePrivacyShow(this, true, true);
        AMapLocationClient.updatePrivacyAgree(this, true);
        ServiceSettings.getInstance().updatePrivacyShow(this, true, true);
        ServiceSettings.getInstance().updatePrivacyAgree(this, true);
    }

    /** 应用用户自定义的高德 API Key（留空时沿用 Manifest 编译期默认占位 Key） */
    public static void applyAmapApiKey(android.content.Context context) {
        String customKey = PreferenceManager.getDefaultSharedPreferences(context)
                .getString("setting_amap_key", "");
        if (customKey == null) {
            return;
        }
        String trimmed = customKey.trim();
        if (!trimmed.isEmpty()) {
            MapsInitializer.setApiKey(trimmed);
            AMapLocationClient.setApiKey(trimmed);
            ServiceSettings.getInstance().setApiKey(trimmed);
        }
    }

    /**
     * Initialize XLog.
     */
    private void initXlog() {
        sLogEnabled = !PreferenceManager.getDefaultSharedPreferences(this)
                .getBoolean("setting_log_off", false);
        boolean isDebug = (getApplicationInfo().flags & ApplicationInfo.FLAG_DEBUGGABLE) != 0;

        File logPath = getExternalFilesDir("Logs");
        if (logPath != null) {
            LogConfiguration.Builder configBuilder = new LogConfiguration.Builder()
                    .logLevel(isDebug ? LogLevel.ALL : LogLevel.WARN)
                    .tag(APP_NAME)
                    .addInterceptor(log -> sLogEnabled ? log : null);
            if (isDebug) {
                configBuilder.enableThreadInfo()
                        .enableStackTrace(2)
                        .enableBorder();
            }

            Printer filePrinter = new FilePrinter
                    .Builder(logPath.getPath())
                    .fileNameGenerator(new ChangelessFileNameGenerator(LOG_FILE_NAME))
                    .backupStrategy(new NeverBackupStrategy())
                    .cleanStrategy(new FileLastModifiedCleanStrategy(MAX_TIME))
                    .build();

            if (isDebug) {
                XLog.init(configBuilder.build(), new ConsolePrinter(), filePrinter);
            } else {
                XLog.init(configBuilder.build(), filePrinter);
            }
        }
    }
}