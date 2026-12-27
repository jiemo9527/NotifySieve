package io.github.jiemo9527.notifysieve;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.os.Binder;
import android.os.Process;

/** 只写入口，仅接受 system_server。界面直接读 LogStore。 */
public final class LogProvider extends ContentProvider {
    private static final String AUTHORITY = BuildConfig.APPLICATION_ID + ".logs";
    public static final Uri LOGS = Uri.parse("content://" + AUTHORITY + "/logs");
    public static final Uri STATUS = Uri.parse("content://" + AUTHORITY + "/status");

    @Override
    public boolean onCreate() {
        return true;
    }

    private static void enforceSystem() {
        if (Binder.getCallingUid() != Process.SYSTEM_UID) throw new SecurityException("仅限系统调用");
    }

    @Override
    public Uri insert(Uri uri, ContentValues v) {
        enforceSystem();
        if (!STATUS.equals(uri) || v == null) return null;
        Integer boot = v.getAsInteger("boot");
        Integer version = v.getAsInteger("version");
        if (boot == null || version == null) return null;
        getContext().getSharedPreferences(App.STATUS_PREFS, Context.MODE_PRIVATE).edit()
                .putInt("boot", boot).putInt("version", version).commit();
        // provider 可能先于 Application.onCreate 可用
        App app = App.get();
        if (app != null) app.changed();
        return uri;
    }

    @Override
    public int bulkInsert(Uri uri, ContentValues[] values) {
        enforceSystem();
        if (!LOGS.equals(uri)) return 0;
        LogStore.get(getContext()).add(values);
        return values.length;
    }

    @Override
    public Cursor query(Uri uri, String[] p, String s, String[] a, String o) {
        return null;
    }

    @Override
    public int update(Uri uri, ContentValues v, String s, String[] a) {
        return 0;
    }

    @Override
    public int delete(Uri uri, String s, String[] a) {
        return 0;
    }

    @Override
    public String getType(Uri uri) {
        return null;
    }
}
