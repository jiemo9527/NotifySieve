package io.github.jiemo9527.notifysieve.core;

/** 判定所需的通知内容，不依赖 Android 类型。 */
public final class NotifInfo {
    /** 单个字段参与匹配的最大长度，限制 system_server 里的匹配开销。 */
    public static final int MAX_CHARS = 2000;

    public final String pkg;
    public final String channel;
    public final String title;
    public final String text;
    /** 通话、闹钟、前台服务等，任何规则都不能拦。 */
    public final boolean critical;

    public NotifInfo(String pkg, String channel, String title, String text, boolean critical) {
        this.pkg = clip(pkg);
        this.channel = clip(channel);
        this.title = clip(title);
        this.text = clip(text);
        this.critical = critical;
    }

    private static String clip(String s) {
        if (s == null) return "";
        return s.length() <= MAX_CHARS ? s : s.substring(0, MAX_CHARS);
    }
}
