package io.github.jiemo9527.notifysieve.core;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** 一条不可变规则。 */
public final class Rule {
    public enum Action { BLOCK, ALLOW }

    /** ANY = 标题或正文。 */
    public enum Field { ANY, TITLE, TEXT, CHANNEL }

    /** ANY = 含任一关键词；ALL = 含全部；EXACT = 整段相等；REGEX = 任一正则命中。 */
    public enum Mode { ANY, ALL, EXACT, REGEX }

    public final String id;
    public final String name;
    public final boolean enabled;
    public final Action action;
    public final Field field;
    public final Mode mode;
    public final List<String> keywords;
    public final List<String> excludes;
    /** 为空表示所有应用。 */
    public final Set<String> packages;

    public Rule(String id, String name, boolean enabled, Action action, Field field, Mode mode,
                Collection<String> keywords, Collection<String> excludes,
                Collection<String> packages) {
        this.id = id;
        this.name = name == null ? "" : name.trim();
        this.enabled = enabled;
        this.action = action;
        this.field = field;
        this.mode = mode;
        this.keywords = Collections.unmodifiableList(new ArrayList<>(clean(keywords)));
        this.excludes = Collections.unmodifiableList(new ArrayList<>(clean(excludes)));
        this.packages = Collections.unmodifiableSet(clean(packages));
    }

    private static LinkedHashSet<String> clean(Collection<String> in) {
        LinkedHashSet<String> out = new LinkedHashSet<>();
        for (String s : in) {
            String t = s == null ? "" : s.trim();
            if (!t.isEmpty()) out.add(t);
        }
        return out;
    }

    /** 既没限定应用又没有关键词的规则会命中一切，视为无效。 */
    public boolean isTooBroad() {
        return keywords.isEmpty() && packages.isEmpty();
    }

    public Rule withEnabled(boolean value) {
        return new Rule(id, name, value, action, field, mode, keywords, excludes, packages);
    }

    public String displayName() {
        if (!name.isEmpty()) return name;
        if (!keywords.isEmpty()) return String.join("、", keywords);
        return packages.isEmpty() ? "未命名规则" : String.join("、", packages);
    }

    JSONObject toJson() throws JSONException {
        JSONObject o = new JSONObject();
        o.put("id", id);
        o.put("name", name);
        o.put("enabled", enabled);
        o.put("action", lower(action));
        o.put("field", lower(field));
        o.put("mode", lower(mode));
        o.put("keywords", new JSONArray(keywords));
        o.put("excludes", new JSONArray(excludes));
        o.put("packages", new JSONArray(new ArrayList<>(packages)));
        return o;
    }

    /** 枚举值不认识时抛异常，避免把“放行”误读成“拦截”。 */
    static Rule fromJson(JSONObject o) throws JSONException {
        String id = o.optString("id", "");
        if (id.isEmpty()) throw new IllegalArgumentException("规则缺少 id");
        return new Rule(id, o.optString("name", ""), o.optBoolean("enabled", true),
                Action.valueOf(upper(o.getString("action"))),
                Field.valueOf(upper(o.optString("field", "any"))),
                Mode.valueOf(upper(o.optString("mode", "any"))),
                strings(o.optJSONArray("keywords")),
                strings(o.optJSONArray("excludes")),
                strings(o.optJSONArray("packages")));
    }

    private static List<String> strings(JSONArray a) throws JSONException {
        List<String> out = new ArrayList<>();
        if (a != null) for (int i = 0; i < a.length(); i++) out.add(a.getString(i));
        return out;
    }

    private static String lower(Enum<?> e) {
        return e.name().toLowerCase(Locale.ROOT);
    }

    private static String upper(String s) {
        return s.toUpperCase(Locale.ROOT);
    }
}
