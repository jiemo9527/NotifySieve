package io.github.jiemo9527.notifysieve;

import android.app.Activity;
import android.content.Context;
import android.graphics.Typeface;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

import java.util.function.Consumer;

/** 代码构建界面用的小工具。 */
final class Ui {
    private Ui() {
    }

    static int dp(Context c, int v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }

    static LinearLayout column(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    /** 可滚动页面，避开状态栏、导航栏和输入法。 */
    static LinearLayout page(Activity a, String title) {
        LinearLayout body = column(a);
        int p = dp(a, 20);
        body.setPadding(p, p, p, p);
        ScrollView scroll = new ScrollView(a);
        scroll.setFitsSystemWindows(true);
        scroll.addView(body);
        a.setContentView(scroll);
        body.addView(heading(a, title));
        return body;
    }

    static TextView heading(Context c, String s) {
        TextView t = text(c, s, 24, false);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setPadding(0, 0, 0, dp(c, 12));
        return t;
    }

    static TextView section(Context c, String s) {
        TextView t = text(c, s, 14, true);
        t.setPadding(0, dp(c, 20), 0, dp(c, 4));
        return t;
    }

    static TextView text(Context c, String s, int sp, boolean secondary) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(sp);
        TypedValue v = new TypedValue();
        c.getTheme().resolveAttribute(secondary ? android.R.attr.textColorSecondary
                : android.R.attr.textColorPrimary, v, true);
        t.setTextColor(c.getColorStateList(v.resourceId));
        return t;
    }

    static Button button(Context c, String s, Runnable r) {
        Button b = new Button(c);
        b.setText(s);
        b.setAllCaps(false);
        b.setOnClickListener(v -> r.run());
        return b;
    }

    static LinearLayout row(Context c, View... views) {
        LinearLayout l = new LinearLayout(c);
        for (View v : views) {
            l.addView(v, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        }
        return l;
    }

    static Switch toggle(Context c, String s, boolean on, Consumer<Boolean> r) {
        Switch w = new Switch(c);
        w.setText(s);
        w.setTextSize(16);
        w.setChecked(on);
        w.setMinHeight(dp(c, 48));
        w.setOnCheckedChangeListener((b, v) -> r.accept(v));
        return w;
    }

    static EditText input(Context c, String hint, String value) {
        EditText e = new EditText(c);
        e.setHint(hint);
        e.setText(value);
        return e;
    }
}
