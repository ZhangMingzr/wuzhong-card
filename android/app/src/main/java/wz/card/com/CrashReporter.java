package wz.card.com;

import android.content.Context;
import android.os.Build;

import java.io.File;
import java.io.FileWriter;
import java.io.PrintWriter;
import java.io.StringWriter;

/**
 * 全局崩溃兜住：在 Application 入口就装上（早于任何 Activity），
 * 把未捕获异常的堆栈存进偏好设置，并另写一份到应用外部目录 crash.txt，
 * 方便在拿不到 logcat 的老电视/平板上取回堆栈定位闪退。
 */
public final class CrashReporter {

    private static final String PREFS = "wz_crash";
    private static final String KEY = "last";
    private static boolean installed = false;

    private CrashReporter() {}

    public static synchronized void install(final Context ctx) {
        if (installed) return;
        installed = true;
        final Context app = ctx.getApplicationContext();
        final Thread.UncaughtExceptionHandler def = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler() {
            public void uncaughtException(Thread t, Throwable e) {
                String stack = dump(e);
                try {
                    app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                            .edit().putString(KEY, stack).commit();
                } catch (Throwable ignored) {}
                try {
                    File dir = app.getExternalFilesDir(null);
                    if (dir != null) {
                        File f = new File(dir, "crash.txt");
                        FileWriter fw = new FileWriter(f);
                        fw.write("Android SDK=" + Build.VERSION.SDK_INT
                                + "  型号=" + Build.MODEL + "  机型=" + Build.PRODUCT
                                + "\n\n" + stack);
                        fw.flush();
                        fw.close();
                    }
                } catch (Throwable ignored) {}
                if (def != null) def.uncaughtException(t, e);
            }
        });
    }

    public static String last(Context ctx) {
        try {
            return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, "");
        } catch (Throwable e) {
            return "";
        }
    }

    public static void clear(Context ctx) {
        try {
            ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(KEY).commit();
        } catch (Throwable ignored) {}
    }

    private static String dump(Throwable e) {
        StringWriter sw = new StringWriter();
        PrintWriter pw = new PrintWriter(sw);
        e.printStackTrace(pw);
        pw.flush();
        return sw.toString();
    }
}
