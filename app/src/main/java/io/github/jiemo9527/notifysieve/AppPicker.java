package io.github.jiemo9527.notifysieve;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.text.Editable;
import android.text.TextWatcher;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;

import java.text.Collator;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** 可搜索的应用多选框。 */
final class AppPicker {
    private static final class Item {
        final String pkg;
        final String label;

        Item(String pkg, String label) {
            this.pkg = pkg;
            this.label = label;
        }

        @Override
        public String toString() {
            return label + "\n" + pkg;
        }
    }

    private AppPicker() {
    }

    static void show(Activity a, Set<String> selected, Runnable done) {
        // 读取全部应用名较慢，放到后台
        new Thread(() -> {
            List<Item> all = load(a, selected);
            a.runOnUiThread(() -> {
                if (!a.isFinishing() && !a.isDestroyed()) dialog(a, all, selected, done);
            });
        }, "apps").start();
    }

    private static List<Item> load(Activity a, Set<String> selected) {
        PackageManager pm = a.getPackageManager();
        List<Item> all = new ArrayList<>();
        Set<String> missing = new LinkedHashSet<>(selected);
        for (ApplicationInfo i : pm.getInstalledApplications(0)) {
            all.add(new Item(i.packageName, i.loadLabel(pm).toString()));
            missing.remove(i.packageName);
        }
        for (String p : missing) all.add(new Item(p, p));
        Collator order = Collator.getInstance(Locale.CHINA);
        all.sort((x, y) -> {
            boolean sx = selected.contains(x.pkg);
            if (sx != selected.contains(y.pkg)) return sx ? -1 : 1;
            return order.compare(x.label, y.label);
        });
        return all;
    }

    private static void dialog(Activity a, List<Item> all, Set<String> selected, Runnable done) {
        Set<String> chosen = new LinkedHashSet<>(selected);
        List<Item> shown = new ArrayList<>(all);
        ArrayAdapter<Item> adapter = new ArrayAdapter<>(a,
                android.R.layout.simple_list_item_multiple_choice, shown);
        ListView list = new ListView(a);
        list.setChoiceMode(ListView.CHOICE_MODE_MULTIPLE);
        list.setAdapter(adapter);
        Runnable sync = () -> {
            for (int i = 0; i < shown.size(); i++) list.setItemChecked(i, chosen.contains(shown.get(i).pkg));
        };
        sync.run();
        list.setOnItemClickListener((p, v, i, x) -> {
            String pkg = shown.get(i).pkg;
            if (!chosen.remove(pkg)) chosen.add(pkg);
        });
        EditText search = Ui.input(a, "搜索应用名或包名", "");
        search.setSingleLine();
        search.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int x, int y, int z) {
            }

            @Override
            public void onTextChanged(CharSequence s, int x, int y, int z) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                String q = s.toString().trim().toLowerCase(Locale.ROOT);
                shown.clear();
                for (Item i : all) if (i.toString().toLowerCase(Locale.ROOT).contains(q)) shown.add(i);
                adapter.notifyDataSetChanged();
                sync.run();
            }
        });
        LinearLayout box = Ui.column(a);
        int p = Ui.dp(a, 16);
        box.setPadding(p, p, p, 0);
        box.addView(search);
        box.addView(list, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1));
        new AlertDialog.Builder(a).setTitle("选择应用").setView(box)
                .setNegativeButton("取消", null)
                .setNeutralButton("所有应用", (d, w) -> {
                    selected.clear();
                    done.run();
                })
                .setPositiveButton("确定", (d, w) -> {
                    selected.clear();
                    selected.addAll(chosen);
                    done.run();
                }).show();
    }
}
