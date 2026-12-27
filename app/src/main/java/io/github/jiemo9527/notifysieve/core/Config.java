package io.github.jiemo9527.notifysieve.core;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** 完整配置，同时也是导入导出格式。 */
public final class Config {
    public static final int VERSION = 1;
    public static final Config DEFAULT = new Config(true, true, false, Collections.emptyList());

    public final boolean enabled;
    /** 验证码始终放行。 */
    public final boolean otpGuard;
    /** 除被拦截的以外，也记录放行的通知。 */
    public final boolean logPassed;
    public final List<Rule> rules;

    public Config(boolean enabled, boolean otpGuard, boolean logPassed, List<Rule> rules) {
        this.enabled = enabled;
        this.otpGuard = otpGuard;
        this.logPassed = logPassed;
        this.rules = Collections.unmodifiableList(new ArrayList<>(rules));
    }

    public Config withRules(List<Rule> value) {
        return new Config(enabled, otpGuard, logPassed, value);
    }

    /** 同 id 则替换，否则追加。 */
    public Config withRule(Rule rule) {
        List<Rule> next = new ArrayList<>(rules);
        for (int i = 0; i < next.size(); i++) {
            if (next.get(i).id.equals(rule.id)) {
                next.set(i, rule);
                return withRules(next);
            }
        }
        next.add(rule);
        return withRules(next);
    }

    public Config withoutRule(String id) {
        List<Rule> next = new ArrayList<>(rules);
        next.removeIf(r -> r.id.equals(id));
        return withRules(next);
    }

    public String toJson() throws JSONException {
        JSONArray a = new JSONArray();
        for (Rule r : rules) a.put(r.toJson());
        JSONObject o = new JSONObject();
        o.put("version", VERSION);
        o.put("enabled", enabled);
        o.put("otpGuard", otpGuard);
        o.put("logPassed", logPassed);
        o.put("rules", a);
        return o.toString();
    }

    /** 任何一处不合法都整体拒绝，调用方保留原配置。 */
    public static Config parse(String json) throws JSONException {
        JSONObject o = new JSONObject(json);
        int version = o.getInt("version");
        if (version != VERSION) throw new IllegalArgumentException("不支持的配置版本 " + version);
        JSONArray a = o.getJSONArray("rules");
        List<Rule> rules = new ArrayList<>();
        Set<String> ids = new HashSet<>();
        for (int i = 0; i < a.length(); i++) {
            Rule r = Rule.fromJson(a.getJSONObject(i));
            if (!ids.add(r.id)) throw new IllegalArgumentException("规则 id 重复：" + r.id);
            rules.add(r);
        }
        return new Config(o.optBoolean("enabled", true), o.optBoolean("otpGuard", true),
                o.optBoolean("logPassed", false), rules);
    }
}
