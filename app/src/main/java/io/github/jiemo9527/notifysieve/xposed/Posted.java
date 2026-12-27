package io.github.jiemo9527.notifysieve.xposed;

import android.app.Notification;
import android.os.Bundle;
import android.os.Parcelable;

import java.util.LinkedHashSet;
import java.util.Set;

import io.github.jiemo9527.notifysieve.core.NotifInfo;

/** 从 enqueueNotificationInternal 的参数里取出判定所需内容。 */
final class Posted {
    /** Notification.FLAG_USER_INITIATED_JOB，隐藏常量。 */
    private static final int FLAG_USER_INITIATED_JOB = 0x00008000;

    final NotifInfo info;
    /** 同一条通知的标识，用于合并重复更新。 */
    final String key;
    final boolean progress;

    private Posted(NotifInfo info, String key, boolean progress) {
        this.info = info;
        this.key = key;
        this.progress = progress;
    }

    /** 参数顺序：pkg, opPkg, uid, pid, tag, id, notification, userId, … */
    static Posted from(Object[] args) {
        int at = -1;
        for (int i = 0; i < args.length; i++) if (args[i] instanceof Notification) at = i;
        if (at < 2 || !(args[0] instanceof String)) return null;
        String pkg = (String) args[0];
        Notification n = (Notification) args[at];
        Bundle x = n.extras == null ? Bundle.EMPTY : n.extras;

        String title = join(x.getCharSequence(Notification.EXTRA_TITLE),
                x.getCharSequence(Notification.EXTRA_TITLE_BIG));
        Set<String> text = new LinkedHashSet<>();
        add(text, x.getCharSequence(Notification.EXTRA_TEXT));
        add(text, x.getCharSequence(Notification.EXTRA_BIG_TEXT));
        CharSequence[] lines = x.getCharSequenceArray(Notification.EXTRA_TEXT_LINES);
        if (lines != null) for (CharSequence s : lines) add(text, s);
        Parcelable[] messages = x.getParcelableArray(Notification.EXTRA_MESSAGES);
        if (messages != null) {
            for (Parcelable m : messages) {
                if (m instanceof Bundle) add(text, ((Bundle) m).getCharSequence("text"));
            }
        }
        add(text, x.getCharSequence(Notification.EXTRA_SUB_TEXT));
        add(text, x.getCharSequence(Notification.EXTRA_SUMMARY_TEXT));
        if (title.isEmpty() && text.isEmpty()) add(text, n.tickerText);

        String user = at + 1 < args.length ? String.valueOf(args[at + 1]) : "";
        String key = user + "|" + pkg + "|" + args[at - 1] + "|" + args[at - 2];
        boolean progress = x.getInt(Notification.EXTRA_PROGRESS_MAX, 0) > 0
                || x.getBoolean(Notification.EXTRA_PROGRESS_INDETERMINATE, false);
        return new Posted(new NotifInfo(pkg, n.getChannelId(), title,
                String.join("\n", text), critical(n, x)), key, progress);
    }

    private static boolean critical(Notification n, Bundle x) {
        if ((n.flags & (Notification.FLAG_FOREGROUND_SERVICE | FLAG_USER_INITIATED_JOB)) != 0) return true;
        if (Notification.CATEGORY_CALL.equals(n.category)
                || Notification.CATEGORY_ALARM.equals(n.category)
                || Notification.CATEGORY_NAVIGATION.equals(n.category)) return true;
        String template = x.getString(Notification.EXTRA_TEMPLATE, "");
        return template.contains("CallStyle") || template.contains("MediaStyle");
    }

    private static String join(CharSequence... parts) {
        Set<String> out = new LinkedHashSet<>();
        for (CharSequence s : parts) add(out, s);
        return String.join("\n", out);
    }

    private static void add(Set<String> out, CharSequence s) {
        if (s == null) return;
        String t = s.toString().trim();
        if (!t.isEmpty()) out.add(t);
    }
}
