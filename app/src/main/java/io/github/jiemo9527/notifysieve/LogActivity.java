package io.github.jiemo9527.notifysieve;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.os.Bundle;
import android.text.format.DateFormat;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.Switch;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** 通知记录；点一条可看详情并据此新建规则。 */
public final class LogActivity extends Activity {
    private final List<LogStore.Entry> shown = new ArrayList<>();
    private final Map<String, String> labels = new HashMap<>();
    private Switch onlyBlocked;
    private TextView count;
    private final BaseAdapter adapter = new BaseAdapter() {
        @Override
        public int getCount() {
            return shown.size();
        }

        @Override
        public Object getItem(int i) {
            return shown.get(i);
        }

        @Override
        public long getItemId(int i) {
            return i;
        }

        @Override
        public View getView(int i, View old, ViewGroup parent) {
            LinearLayout box = (LinearLayout) old;
            if (box == null) {
                box = Ui.column(LogActivity.this);
                int p = Ui.dp(LogActivity.this, 10);
                box.setPadding(0, p, 0, p);
                box.addView(Ui.text(LogActivity.this, "", 13, true));
                box.addView(Ui.text(LogActivity.this, "", 16, false));
                TextView body = Ui.text(LogActivity.this, "", 14, true);
                body.setMaxLines(2);
                box.addView(body);
            }
            LogStore.Entry e = shown.get(i);
            ((TextView) box.getChildAt(0)).setText((e.blocked ? "已拦截 · " : "已放行 · ") + label(e.pkg)
                    + " · " + DateFormat.format("MM-dd HH:mm", e.time));
            ((TextView) box.getChildAt(1)).setText(e.title.isEmpty() ? "（无标题）" : e.title);
            ((TextView) box.getChildAt(2)).setText(e.text);
            return box;
        }
    };

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout root = Ui.column(this);
        root.setFitsSystemWindows(true);
        LinearLayout body = Ui.column(this);
        int p = Ui.dp(this, 20);
        body.setPadding(p, p, p, 0);
        body.addView(Ui.heading(this, "通知记录"));
        body.addView(onlyBlocked = Ui.toggle(this, "只看被拦截的", false, v -> reload()));
        body.addView(count = Ui.text(this, "", 13, true));
        ListView list = new ListView(this);
        list.setAdapter(adapter);
        list.setOnItemClickListener((a, v, i, x) -> detail(shown.get(i)));
        body.addView(list, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1));
        body.addView(Ui.row(this, Ui.button(this, "刷新", this::reload), Ui.button(this, "清空", this::clear)));
        root.addView(body, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1));
        setContentView(root);
    }

    @Override
    protected void onResume() {
        super.onResume();
        reload();
    }

    private String label(String pkg) {
        return labels.computeIfAbsent(pkg, p -> App.label(this, p));
    }

    private void reload() {
        shown.clear();
        for (LogStore.Entry e : LogStore.get(this).recent()) {
            if (e.blocked || !onlyBlocked.isChecked()) shown.add(e);
        }
        count.setText(shown.isEmpty() ? "暂无记录；新记录约 10 秒后出现" : shown.size() + " 条，仅存本机");
        adapter.notifyDataSetChanged();
    }

    private void clear() {
        new AlertDialog.Builder(this).setTitle("清空全部记录？")
                .setNegativeButton("取消", null)
                .setPositiveButton("清空", (d, w) -> {
                    LogStore.get(this).clear();
                    reload();
                }).show();
    }

    private static String why(LogStore.Entry e) {
        switch (e.reason) {
            case "RULE": return "命中规则“" + e.rule + "”";
            case "OTP": return "验证码保护";
            default: return "没有规则命中";
        }
    }

    private void detail(LogStore.Entry e) {
        new AlertDialog.Builder(this).setTitle(label(e.pkg))
                .setMessage((e.blocked ? "已拦截：" : "已放行：") + why(e) + "\n包名：" + e.pkg
                        + "\n渠道：" + e.channel + "\n\n" + e.title + "\n" + e.text)
                .setNegativeButton("关闭", null)
                .setPositiveButton("据此建规则", (d, w) -> startActivity(new Intent(this, RuleActivity.class)
                        .putExtra(RuleActivity.EXTRA_PKG, e.pkg)
                        .putExtra(RuleActivity.EXTRA_KEYWORD, e.title.split("\n")[0]))).show();
    }
}
