package com.sunyun.anygo;

import android.app.Application;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;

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
    private static final long MAX_TIME_RELEASE = 1000 * 60 * 60 * 24; // release 仅保留 1 天（日志含精确位置，缩短留存）

    /** release 构建判定：按 ApplicationInfo 标志，与 BuildConfig 解耦（CI 变体无需改代码） */
    private static boolean isReleaseBuild(Application app) {
        return (app.getApplicationInfo().flags & ApplicationInfo.FLAG_DEBUGGABLE) == 0;
    }

    @Override
    public void onCreate() {
        super.onCreate();

        initXlog();

        // 崩溃黑匣子：未捕获异常写入 XLog（问题反馈分享的日志）与独立 crash 文件，随后按系统默认流程退出
        final Thread.UncaughtExceptionHandler systemHandler = Thread.getDefaultUncaughtExceptionHandler();        Thread.setDefaultUncaughtExceptionHandler((thread, throwable) -> {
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

        // 高德 SDK 8.1.0 起要求先调用隐私合规接口，否则 SDK 无法工作
        MapsInitializer.updatePrivacyShow(this, true, true);
        MapsInitializer.updatePrivacyAgree(this, true);
        AMapLocationClient.updatePrivacyShow(this, true, true);
        AMapLocationClient.updatePrivacyAgree(this, true);
        ServiceSettings.getInstance().updatePrivacyShow(this, true, true);
        ServiceSettings.getInstance().updatePrivacyAgree(this, true);
    }

    /**
     * Initialize XLog.
     * release：仅 WARN 以上、不落盘、不抓栈（性能开销 + 日志含精确位置，隐私最小化）；
     * debug：全量日志 + 文件落盘，供开发调试与问题复现。
     */
    private void initXlog() {
        boolean release = isReleaseBuild(this);
        LogConfiguration.Builder builder = new LogConfiguration.Builder()
                .logLevel(release ? LogLevel.WARN : LogLevel.ALL)
                .tag(APP_NAME);                                        // 指定 TAG，默认为 "X-LOG"
        if (!release) {
            builder.enableThreadInfo()                                 // 允许打印线程信息，默认禁止
                    .enableStackTrace(2)                              // 允许打印深度为 2 的调用栈信息，默认禁止
                    .enableBorder();                                  // 允许打印日志边框，默认禁止
        }
        LogConfiguration config = builder.build();

        Printer consolePrinter = new ConsolePrinter();                  // 通过 System.out 打印日志到控制台的打印器
        if (release) {
            XLog.init(config, consolePrinter);
            return;
        }

        File logPath = getExternalFilesDir("Logs");
        if (logPath != null) {
            Printer filePrinter = new FilePrinter                           // 打印日志到文件的打印器
                    .Builder(logPath.getPath())                             // 指定保存日志文件的路径
                    .fileNameGenerator(new ChangelessFileNameGenerator(LOG_FILE_NAME))         // 指定日志文件名生成器，默认为 ChangelessFileNameGenerator("log")
                    .backupStrategy(new NeverBackupStrategy())              // 指定日志文件备份策略，默认为 FileSizeBackupStrategy(1024 * 1024)
                    .cleanStrategy(new FileLastModifiedCleanStrategy(MAX_TIME))     // 指定日志文件清除策略，默认为 NeverCleanStrategy()
                    .build();
            XLog.init(config, consolePrinter, filePrinter);
        } else {
            XLog.init(config, consolePrinter);
        }
    }
}