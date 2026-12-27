package io.github.jiemo9527.notifysieve.xposed;

import android.content.ContentValues;
import android.content.Context;
import android.provider.Settings;

import java.util.ArrayDeque;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

import io.github.jiemo9527.notifysieve.BuildConfig;
import io.github.jiemo9527.notifysieve.LogProvider;
import io.github.jiemo9527.notifysieve.core.LogGate;
import io.github.jiemo9527.notifysieve.core.RuleEngine;

/** 在独立线程上把记录攒批写进应用，通知入队线程不等待跨进程调用。 */
final class Reporter {
    private static final int MAX_PENDING = 500;
    private static final int MAX_TEXT = 500;
    private static final long BATCH_SECONDS = 10;
    private static final long RETRY_SECONDS = 60;

    private final ScheduledExecutorService worker = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "notifysieve-log");
        t.setDaemon(true);
        return t;
    });
    private final LogGate gate = new LogGate();
    private final ArrayDeque<ContentValues> pending = new ArrayDeque<>();
    private final Consumer<Throwable> onError;
    private volatile Context context;
    private boolean scheduled;
    private boolean statusSent;

    Reporter(Consumer<Throwable> onError) {
        this.onError = onError;
    }

    boolean attached() {
        return context != null;
    }

    synchronized void attach(Context value) {
        if (context != null || value == null) return;
        context = value;
        schedule(BATCH_SECONDS);
    }

    void report(Posted p, RuleEngine.Decision d) {
        long now = System.currentTimeMillis();
        String content = d.block + "\n" + p.info.title + "\n" + p.info.text;
        if (!gate.shouldLog(p.key, content, p.progress, now)) return;
        ContentValues v = new ContentValues();
        v.put("time", now);
        v.put("pkg", p.info.pkg);
        v.put("channel", p.info.channel);
        v.put("title", clip(p.info.title));
        v.put("text", clip(p.info.text));
        v.put("blocked", d.block ? 1 : 0);
        v.put("reason", d.reason.name());
        v.put("rule", d.rule == null ? "" : d.rule.displayName());
        synchronized (this) {
            pending.addLast(v);
            if (pending.size() > MAX_PENDING) pending.removeFirst();
            schedule(BATCH_SECONDS);
        }
    }

    private synchronized void schedule(long seconds) {
        if (scheduled || context == null) return;
        scheduled = true;
        worker.schedule(this::flush, seconds, TimeUnit.SECONDS);
    }

    private void flush() {
        ContentValues[] batch;
        synchronized (this) {
            scheduled = false;
            batch = pending.toArray(new ContentValues[0]);
            pending.clear();
        }
        try {
            if (!statusSent) {
                ContentValues s = new ContentValues();
                s.put("boot", Settings.Global.getInt(context.getContentResolver(),
                        Settings.Global.BOOT_COUNT, -1));
                s.put("version", BuildConfig.VERSION_CODE);
                if (context.getContentResolver().insert(LogProvider.STATUS, s) == null) {
                    throw new IllegalStateException("应用未接收状态");
                }
                statusSent = true;
            }
            if (batch.length > 0) context.getContentResolver().bulkInsert(LogProvider.LOGS, batch);
        } catch (Throwable t) {
            // 开机后首次解锁前应用不可用，属正常情况
            onError.accept(t);
            synchronized (this) {
                for (int i = batch.length - 1; i >= 0 && pending.size() < MAX_PENDING; i--) {
                    pending.addFirst(batch[i]);
                }
                schedule(RETRY_SECONDS);
            }
        }
    }

    private static String clip(String s) {
        return s.length() <= MAX_TEXT ? s : s.substring(0, MAX_TEXT);
    }
}
