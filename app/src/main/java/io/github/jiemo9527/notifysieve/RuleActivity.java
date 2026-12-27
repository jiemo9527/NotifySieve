package io.github.jiemo9527.notifysieve;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.os.Bundle;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import io.github.jiemo9527.notifysieve.core.Config;
import io.github.jiemo9527.notifysieve.core.NotifInfo;
import io.github.jiemo9527.notifysieve.core.Rule;
import io.github.jiemo9527.notifysieve.core.RuleEngine;

/** 新建或编辑一条规则。 */
public final class RuleActivity extends Activity {
    static final String EXTRA_ID = "id";
    static final String EXTRA_PKG = "pkg";
    static final String EXTRA_KEYWORD = "keyword";

    private static final String[] ACTIONS = {"拦截", "放行"};
    private static final String[] FIELDS = {"标题或正文", "只看标题", "只看正文", "通知渠道 ID"};
    private static final String[] MODES = {"含任一关键词", "含全部关键词", "完全相同", "正则表达式"};

    private final Set<String> packages = new LinkedHashSet<>();
    private String id;
    private boolean enabled = true;
    private EditText name;
    private EditText keywords;
    private EditText excludes;
    private Spinner action;
    private Spinner field;
    private Spinner mode;
    private Button apps;

    static String describe(Context c, Rule r) {
        List<String> names = new ArrayList<>();
        for (String p : r.packages) names.add(App.label(c, p));
        return ACTIONS[r.action.ordinal()] + " · " + (names.isEmpty() ? "所有应用" : String.join("、", names))
                + (r.keywords.isEmpty() ? " · 全部通知"
                : " · " + FIELDS[r.field.ordinal()] + MODES[r.mode.ordinal()]);
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        id = getIntent().getStringExtra(EXTRA_ID);
        Rule old = null;
        for (Rule r : App.get().config().rules) if (r.id.equals(id)) old = r;
        boolean editing = old != null;
        if (!editing) {
            id = UUID.randomUUID().toString();
            String pkg = getIntent().getStringExtra(EXTRA_PKG);
            String keyword = getIntent().getStringExtra(EXTRA_KEYWORD);
            old = new Rule(id, "", true, Rule.Action.BLOCK, Rule.Field.ANY, Rule.Mode.ANY,
                    Collections.singletonList(keyword), Collections.emptyList(),
                    Collections.singletonList(pkg));
        }
        enabled = old.enabled;
        packages.addAll(old.packages);

        LinearLayout page = Ui.page(this, editing ? "编辑规则" : "新建规则");
        page.addView(name = Ui.input(this, "名称（可不填）", old.name));
        page.addView(Ui.section(this, "动作"));
        page.addView(action = spinner(ACTIONS, old.action.ordinal()));
        page.addView(Ui.section(this, "应用"));
        page.addView(apps = Ui.button(this, "", this::pickApps));
        showApps();
        page.addView(Ui.section(this, "匹配"));
        page.addView(field = spinner(FIELDS, old.field.ordinal()));
        page.addView(mode = spinner(MODES, old.mode.ordinal()));
        page.addView(keywords = Ui.input(this, "关键词，每行一个；留空则匹配所选应用的全部通知",
                String.join("\n", old.keywords)));
        page.addView(Ui.section(this, "排除"));
        page.addView(excludes = Ui.input(this, "标题或正文含这些词时不匹配，每行一个",
                String.join("\n", old.excludes)));
        page.addView(Ui.button(this, "用通知记录试一下", this::preview));
        page.addView(Ui.button(this, "保存", this::save));
        if (editing) page.addView(Ui.button(this, "删除", this::delete));
    }

    private Spinner spinner(String[] items, int selected) {
        Spinner s = new Spinner(this);
        s.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, items));
        s.setSelection(selected);
        s.setMinimumHeight(Ui.dp(this, 48));
        return s;
    }

    private void showApps() {
        List<String> names = new ArrayList<>();
        for (String p : packages) names.add(App.label(this, p));
        apps.setText(names.isEmpty() ? "所有应用" : String.join("、", names));
    }

    private void pickApps() {
        AppPicker.show(this, packages, this::showApps);
    }

    private static List<String> lines(EditText e) {
        return Arrays.asList(e.getText().toString().split("\n"));
    }

    /** 不合法时提示并返回 null。 */
    private Rule read() {
        Rule r = new Rule(id, name.getText().toString(), enabled,
                Rule.Action.values()[action.getSelectedItemPosition()],
                Rule.Field.values()[field.getSelectedItemPosition()],
                Rule.Mode.values()[mode.getSelectedItemPosition()],
                lines(keywords), lines(excludes), packages);
        String error = RuleEngine.validate(r);
        if (error == null) return r;
        Toast.makeText(this, error, Toast.LENGTH_LONG).show();
        return null;
    }

    private void preview() {
        Rule r = read();
        if (r == null) return;
        RuleEngine engine = new RuleEngine(new Config(true, App.get().config().otpGuard, false,
                Collections.singletonList(r.withEnabled(true))));
        List<LogStore.Entry> logs = LogStore.get(this).recent();
        StringBuilder sample = new StringBuilder();
        int hits = 0;
        for (LogStore.Entry e : logs) {
            if (engine.decide(new NotifInfo(e.pkg, e.channel, e.title, e.text, false)).rule == null) continue;
            if (hits++ < 10) {
                sample.append("· ").append(App.label(this, e.pkg)).append("：")
                        .append(e.title.isEmpty() ? e.text : e.title).append('\n');
            }
        }
        new AlertDialog.Builder(this).setTitle(logs.size() + " 条记录中命中 " + hits + " 条")
                .setMessage(logs.isEmpty() ? "先打开“也记录放行的通知”，攒一些记录再试。" : sample.toString())
                .setPositiveButton("好", null).show();
    }

    private void save() {
        Rule r = read();
        if (r == null) return;
        finishWith(App.get().config().withRule(r));
    }

    private void delete() {
        new AlertDialog.Builder(this).setTitle("删除这条规则？")
                .setNegativeButton("取消", null)
                .setPositiveButton("删除", (d, w) -> finishWith(App.get().config().withoutRule(id))).show();
    }

    private void finishWith(Config c) {
        if (!App.get().save(c)) {
            Toast.makeText(this, "已保存在本机，模块连接后生效", Toast.LENGTH_SHORT).show();
        }
        finish();
    }
}
