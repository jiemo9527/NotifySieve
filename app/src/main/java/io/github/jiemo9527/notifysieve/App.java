package io.github.jiemo9527.notifysieve;

import android.app.Application;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import io.github.jiemo9527.notifysieve.core.Config;
import io.github.libxposed.service.XposedService;
import io.github.libxposed.service.XposedServiceHelper;

/** 本地保存的配置为准，框架服务连上或配置变化时推送给 system_server。 */
public final class App extends Application implements XposedServiceHelper.OnServiceListener {
    public static final String REMOTE_PREFS = "config";
    public static final String KEY_CONFIG = "json";
    /** 每次推送都变化，让 system_server 知道应用已打开。 */
    public static final String KEY_SYNC = "sync";
    static final String STATUS_PREFS = "status";
    private static final String LOCAL_PREFS = "local";

    private static App self;

    private final Handler main = new Handler(Looper.getMainLooper());
    private volatile XposedService service;
    private Config config = Config.DEFAULT;
    private Runnable observer;

    @Override
    public void onCreate() {
        super.onCreate();
        self = this;
        String json = getSharedPreferences(LOCAL_PREFS, MODE_PRIVATE).getString(KEY_CONFIG, null);
        if (json != null) {
            try {
                config = Config.parse(json);
            } catch (Exception e) {
                Log.e("NotifySieve", "本地配置损坏", e);
            }
        }
        XposedServiceHelper.registerListener(this);
    }

    static App get() {
        return self;
    }

    synchronized Config config() {
        return config;
    }

    boolean connected() {
        return service != null;
    }

    /** 界面可见时用来接收框架连接变化。 */
    void observe(Runnable r) {
        observer = r;
    }

    /** @return 是否已推送到系统；未连接时只存在本地，连上后会补推。 */
    synchronized boolean save(Config value) {
        config = value;
        try {
            getSharedPreferences(LOCAL_PREFS, MODE_PRIVATE).edit()
                    .putString(KEY_CONFIG, value.toJson()).commit();
        } catch (Exception e) {
            Log.e("NotifySieve", "保存配置失败", e);
            return false;
        }
        return push();
    }

    private synchronized boolean push() {
        XposedService s = service;
        if (s == null) return false;
        try {
            return s.getRemotePreferences(REMOTE_PREFS).edit()
                    .putString(KEY_CONFIG, config.toJson())
                    .putLong(KEY_SYNC, System.currentTimeMillis()).commit();
        } catch (Exception e) {
            Log.e("NotifySieve", "推送配置失败", e);
            return false;
        }
    }

    @Override
    public void onServiceBind(XposedService s) {
        service = s;
        push();
        changed();
    }

    @Override
    public void onServiceDied(XposedService s) {
        service = null;
        changed();
    }

    void changed() {
        main.post(() -> {
            if (observer != null) observer.run();
        });
    }

    static String label(Context c, String pkg) {
        PackageManager pm = c.getPackageManager();
        try {
            return pm.getApplicationInfo(pkg, 0).loadLabel(pm).toString();
        } catch (PackageManager.NameNotFoundException e) {
            return pkg;
        }
    }
}
