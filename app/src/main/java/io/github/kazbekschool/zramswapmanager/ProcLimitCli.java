package io.github.kazbekschool.zramswapmanager;

import java.lang.reflect.Method;

/**
 * Command-line helper, started as root by the module's engine through app_process:
 *
 *   CLASSPATH=ZramSwapManager.apk app_process /system/bin io.github.kazbekschool.zramswapmanager.ProcLimitCli 48
 *
 * It calls IActivityManager.setProcessLimit(limit). That sets ActivityManagerConstants' override of the
 * maximum number of cached processes, which takes precedence over device_config / settings flags
 * (the same call the "Background process limit" developer option makes). -1 restores the default.
 * uid 0 passes the SET_PROCESS_LIMIT permission check, so no privileged-permission allowlist is needed.
 * The override lives in system_server memory only; the module re-applies it after every boot.
 */
public final class ProcLimitCli {
    private ProcLimitCli() {}

    public static void main(String[] args) {
        if (args.length != 1) {
            System.err.println("usage: ProcLimitCli <limit | -1>");
            System.exit(2);
        }
        try {
            int limit = Integer.parseInt(args[0]);
            Object am = Class.forName("android.app.ActivityManager").getMethod("getService").invoke(null);
            Method set = Class.forName("android.app.IActivityManager").getMethod("setProcessLimit", int.class);
            set.invoke(am, limit);
            System.out.println("{\"ok\":true,\"limit\":" + limit + "}");
            System.exit(0);
        } catch (Throwable t) {
            Throwable c = t.getCause() != null ? t.getCause() : t;
            System.err.println("setProcessLimit failed: " + c);
            System.exit(3);
        }
    }
}
