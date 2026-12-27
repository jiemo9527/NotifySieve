package io.github.jiemo9527.notifysieve.core;

import java.util.LinkedHashMap;
import java.util.Map;

/** 合并同一条通知的重复更新，避免下载进度之类刷满记录。 */
public final class LogGate {
    static final long PROGRESS_INTERVAL_MS = 60_000L;
    private static final int MAX_KEYS = 256;

    private static final class Last {
        final String content;
        final long at;

        Last(String content, long at) {
            this.content = content;
            this.at = at;
        }
    }

    private final LinkedHashMap<String, Last> seen = new LinkedHashMap<String, Last>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Last> eldest) {
            return size() > MAX_KEYS;
        }
    };

    public synchronized boolean shouldLog(String key, String content, boolean progress, long nowMs) {
        Last last = seen.get(key);
        if (last != null) {
            if (last.content.equals(content)) return false;
            if (progress && nowMs - last.at < PROGRESS_INTERVAL_MS) return false;
        }
        seen.put(key, new Last(content, nowMs));
        return true;
    }
}
