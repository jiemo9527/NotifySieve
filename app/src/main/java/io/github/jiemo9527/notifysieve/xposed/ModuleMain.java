package io.github.jiemo9527.notifysieve.xposed;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import java.io.File;
import java.lang.reflect.Method;

import io.github.jiemo9527.notifysieve.App;
import io.github.jiemo9527.notifysieve.core.BootGuard;
import io.github.jiemo9527.notifysieve.core.Config;
import io.github.jiemo9527.notifysieve.core.NotifInfo;
import io.github.jiemo9527.notifysieve.core.RuleEngine;
import io.github.libxposed.api.XposedModule;

/** 作用域：系统框架。只 Hook 通知入队的最内层方法，判定出错一律放行。 */
public final class ModuleMain extends XposedModule {
    private static final String TAG = "NotifySieve";
    private static final String NMS = "com.android.server.notification.NotificationManagerService";
    private static final long STABLE_MS = 120_000L;

    private volatile RuleEngine engine = new RuleEngine(Config.DEFAULT);
    /** 框架可能只弱引用监听器，这里保持强引用。 */
    private SharedPreferences prefs;
    private SharedPreferences.OnSharedPreferenceChangeListener listener;
    private Reporter reporter;

    @Override
    public void onSystemServerStarting(SystemServerStartingParam param) {
        try {
            BootGuard guard = new BootGuard(new File("/data/system/notifysieve/starts"));
            if (!guard.begin()) {
                log(Log.WARN, TAG, "连续多次启动未稳定，本次不安装 Hook");
                markStableLater(guard);
                return;
            }
            markStableLater(guard);
            Method target = findTarget(Class.forName(NMS, false, param.getClassLoader()));
            reporter = new Reporter(t -> log(Log.WARN, TAG, "记录上报失败，稍后重试", t));
            loadConfig();
            hook(target).intercept(chain -> {
                boolean block = false;
                try {
                    block = shouldBlock(chain.getThisObject(), chain.getArgs().toArray());
                } catch (Throwable t) {
                    log(Log.ERROR, TAG, "判定失败，放行", t);
                }
                return block ? (Object) Boolean.FALSE : chain.proceed();
            });
            log(Log.INFO, TAG, "已安装 Hook：" + target);
        } catch (Throwable t) {
            log(Log.ERROR, TAG, "安装 Hook 失败", t);
        }
    }

    private static void markStableLater(BootGuard guard) {
        Thread t = new Thread(() -> {
            try {
                Thread.sleep(STABLE_MS);
                guard.survived();
            } catch (InterruptedException ignored) {
                // 没撑到就不清零
            }
        }, "notifysieve-guard");
        t.setDaemon(true);
        t.start();
    }

    /**
     * Android 15/16 有多个重载，外层都会调到参数最多且返回 boolean 的那个；
     * 返回 false 表示没有入队，外层会自行收尾。旧版本只有返回 void 的重载，返回值会被忽略。
     */
    private static Method findTarget(Class<?> nms) throws NoSuchMethodException {
        Method best = null;
        for (Method m : nms.getDeclaredMethods()) {
            if (!m.getName().equals("enqueueNotificationInternal")) continue;
            if (best == null || rank(m) > rank(best)) best = m;
        }
        if (best == null) throw new NoSuchMethodException("enqueueNotificationInternal");
        return best;
    }

    private static int rank(Method m) {
        return m.getParameterCount() + (m.getReturnType() == boolean.class ? 100 : 0);
    }

    private void loadConfig() {
        try {
            prefs = getRemotePreferences(App.REMOTE_PREFS);
            listener = (p, key) -> {
                if (!App.KEY_SYNC.equals(key)) applyConfig(p);
                reporter.kick();
            };
            prefs.registerOnSharedPreferenceChangeListener(listener);
            applyConfig(prefs);
        } catch (Throwable t) {
            log(Log.ERROR, TAG, "读取配置失败，暂不拦截", t);
        }
    }

    private void applyConfig(SharedPreferences p) {
        try {
            String json = p.getString(App.KEY_CONFIG, null);
            if (json == null) return;
            RuleEngine next = new RuleEngine(Config.parse(json));
            engine = next;
            log(Log.INFO, TAG, "配置已更新：" + next.config().rules.size() + " 条规则，跳过 "
                    + next.errors().size() + " 条");
        } catch (Throwable t) {
            log(Log.ERROR, TAG, "配置无效，沿用旧配置", t);
        }
    }

    private boolean shouldBlock(Object service, Object[] args) throws Exception {
        Posted posted = Posted.from(args);
        if (posted == null) return false;
        if (!reporter.attached()) {
            reporter.attach((Context) service.getClass().getMethod("getContext").invoke(service));
        }
        RuleEngine current = engine;
        NotifInfo info = posted.info;
        RuleEngine.Decision d = current.decide(info);
        if (d.block || (current.config().logPassed && d.reason != RuleEngine.Reason.CRITICAL
                && d.reason != RuleEngine.Reason.DISABLED)) {
            try {
                reporter.report(posted, d);
            } catch (Throwable t) {
                log(Log.WARN, TAG, "记录失败", t);
            }
        }
        return d.block;
    }
}
