package io.github.jiemo9527.notifysieve.core;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

/**
 * 防止模块导致系统反复重启：system_server 每次启动计数加一，稳定运行一段时间后清零。
 * 连续多次没撑到清零，本次就不装 Hook；撑过后计数清零，下次启动自动重试。
 */
public final class BootGuard {
    static final int MAX_FAILED_STARTS = 3;

    private final File file;

    public BootGuard(File file) {
        this.file = file;
    }

    /** @return 本次启动是否允许安装 Hook。计数写不进去时没有保护，因此不允许。 */
    public synchronized boolean begin() {
        int failed = read();
        try {
            File dir = file.getParentFile();
            if (dir != null) Files.createDirectories(dir.toPath());
            write(Math.min(failed + 1, MAX_FAILED_STARTS + 1));
        } catch (IOException | RuntimeException e) {
            return false;
        }
        return failed < MAX_FAILED_STARTS;
    }

    public synchronized void survived() {
        try {
            write(0);
        } catch (IOException | RuntimeException ignored) {
            // 清零失败只会让保护更早触发
        }
    }

    private int read() {
        try {
            String s = new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
            return Math.max(0, Integer.parseInt(s.trim()));
        } catch (IOException | RuntimeException e) {
            return 0;
        }
    }

    private void write(int value) throws IOException {
        Files.write(file.toPath(), Integer.toString(value).getBytes(StandardCharsets.UTF_8));
    }
}
