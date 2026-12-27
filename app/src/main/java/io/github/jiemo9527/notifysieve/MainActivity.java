package io.github.jiemo9527.notifysieve;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ComponentName;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;

import io.github.jiemo9527.notifysieve.core.Config;
import io.github.jiemo9527.notifysieve.core.Rule;
import io.github.jiemo9527.notifysieve.core.RuleEngine;

public final class MainActivity extends Activity {
    private static final int REQ_EXPORT = 1;
    private static final int REQ_IMPORT = 2;
    private static final int MAX_IMPORT = 1 << 20;

    @Override
    protected void onResume() {
        super.onResume();
        App.get().observe(this::render);
        render();
    }

    @Override
    protected void onPause() {
        App.get().observe(null);
        super.onPause();
    }

    private void save(Config c) {
        if (!App.get().save(c)) toast("已保存在本机，模块连接后生效");
    }

    private void render() {
        Config c = App.get().config();
        LinearLayout page = Ui.page(this, getString(R.string.app_name));
        page.addView(Ui.text(this, status(), 15, false));

        page.addView(Ui.section(this, "开关"));
        page.addView(Ui.toggle(this, "启用拦截", c.enabled, v -> {
            Config n = App.get().config();
            save(new Config(v, n.otpGuard, n.logPassed, n.rules));
        }));
        page.addView(Ui.toggle(this, "验证码始终放行", c.otpGuard, v -> {
            Config n = App.get().config();
            save(new Config(n.enabled, v, n.logPassed, n.rules));
        }));
        page.addView(Ui.toggle(this, "也记录放行的通知", c.logPassed, v -> {
            Config n = App.get().config();
            save(new Config(n.enabled, n.otpGuard, v, n.rules));
        }));

        page.addView(Ui.toggle(this, "隐藏桌面图标", iconHidden(), this::setIconHidden));

        page.addView(Ui.section(this, "规则（放行优先于拦截）"));
        if (c.rules.isEmpty()) page.addView(Ui.text(this, "还没有规则", 15, true));
        for (Rule r : c.rules) page.addView(ruleRow(r));
        page.addView(Ui.button(this, "新建规则", () -> startActivity(new Intent(this, RuleActivity.class))));

        page.addView(Ui.section(this, "其他"));
        page.addView(Ui.button(this, "通知记录", () -> startActivity(new Intent(this, LogActivity.class))));
        page.addView(Ui.row(this, Ui.button(this, "导入", this::pickImport),
                Ui.button(this, "导出", this::pickExport)));
    }

    private ComponentName launcher() {
        return new ComponentName(this, BuildConfig.APPLICATION_ID + ".Launcher");
    }

    private boolean iconHidden() {
        return getPackageManager().getComponentEnabledSetting(launcher())
                == PackageManager.COMPONENT_ENABLED_STATE_DISABLED;
    }

    private void setIconHidden(boolean hidden) {
        getPackageManager().setComponentEnabledSetting(launcher(),
                hidden ? PackageManager.COMPONENT_ENABLED_STATE_DISABLED
                        : PackageManager.COMPONENT_ENABLED_STATE_DEFAULT,
                PackageManager.DONT_KILL_APP);
        toast(hidden ? "已隐藏，可在 LSPosed 的模块列表中打开" : "已恢复桌面图标");
    }

    private String status() {
        SharedPreferences s = getSharedPreferences(App.STATUS_PREFS, MODE_PRIVATE);
        int boot = Settings.Global.getInt(getContentResolver(), Settings.Global.BOOT_COUNT, -2);
        if (s.getInt("boot", -1) == boot) {
            if (s.getInt("version", 0) != BuildConfig.VERSION_CODE) return "● 运行的是旧版本，重启手机后更新";
            return App.get().connected() ? "● 运行中，改动立即生效" : "● 运行中，正在连接 LSPosed…";
        }
        if (App.get().connected()) return "○ 已在 LSPosed 启用，尚未收到系统侧状态；刚启用请重启手机";
        return "○ 未启用：在 LSPosed 勾选本模块后重启手机";
    }

    private LinearLayout ruleRow(Rule r) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout info = Ui.column(this);
        info.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 10));
        info.addView(Ui.text(this, r.displayName(), 16, false));
        String error = RuleEngine.validate(r);
        TextView sub = Ui.text(this, error != null ? "未生效：" + error : RuleActivity.describe(this, r), 13, true);
        info.addView(sub);
        info.setOnClickListener(v -> startActivity(
                new Intent(this, RuleActivity.class).putExtra(RuleActivity.EXTRA_ID, r.id)));
        row.addView(info, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        Switch w = Ui.toggle(this, "", r.enabled, v -> save(App.get().config().withRule(r.withEnabled(v))));
        w.setContentDescription("启用 " + r.displayName());
        row.addView(w);
        return row;
    }

    private void pickExport() {
        startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE).setType("application/json")
                .putExtra(Intent.EXTRA_TITLE, "notifysieve.json"), REQ_EXPORT);
    }

    private void pickImport() {
        startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), REQ_IMPORT);
    }

    @Override
    protected void onActivityResult(int req, int result, Intent data) {
        super.onActivityResult(req, result, data);
        if (result != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        try {
            if (req == REQ_EXPORT) {
                try (OutputStream o = getContentResolver().openOutputStream(uri, "wt")) {
                    o.write(App.get().config().toJson().getBytes(StandardCharsets.UTF_8));
                }
                toast("已导出");
            } else if (req == REQ_IMPORT) {
                Config c = Config.parse(read(uri));
                new AlertDialog.Builder(this).setTitle("导入 " + c.rules.size() + " 条规则？")
                        .setMessage("会替换现有的 " + App.get().config().rules.size() + " 条规则和开关。")
                        .setNegativeButton("取消", null)
                        .setPositiveButton("替换", (d, w) -> {
                            save(c);
                            render();
                        }).show();
            }
        } catch (Exception e) {
            toast((req == REQ_EXPORT ? "导出失败：" : "导入失败：") + e.getMessage());
        }
    }

    private String read(Uri uri) throws Exception {
        try (InputStream in = getContentResolver().openInputStream(uri)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            for (int n; (n = in.read(buf)) > 0; ) {
                out.write(buf, 0, n);
                if (out.size() > MAX_IMPORT) throw new IllegalArgumentException("文件过大");
            }
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        }
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }
}
