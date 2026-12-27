package io.github.jiemo9527.notifysieve.core;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.LongSupplier;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/**
 * 由一份配置编译出的判定器，可多线程调用。
 * 优先级：总开关 → 关键通知 → 验证码 → 放行规则 → 拦截规则 → 默认放行。
 */
public final class RuleEngine {
    public enum Reason { DISABLED, CRITICAL, OTP, RULE, DEFAULT }

    public static final class Decision {
        public final boolean block;
        public final Reason reason;
        /** 仅 reason 为 RULE 时非空。 */
        public final Rule rule;

        private Decision(boolean block, Reason reason, Rule rule) {
            this.block = block;
            this.reason = reason;
            this.rule = rule;
        }
    }

    private static final class Compiled {
        final Rule rule;
        final List<String> keywords = new ArrayList<>();
        final List<String> excludes = new ArrayList<>();
        final List<Pattern> patterns = new ArrayList<>();
        volatile boolean suspended;

        Compiled(Rule rule) {
            this.rule = rule;
            for (String s : rule.excludes) excludes.add(fold(s));
            for (String s : rule.keywords) {
                if (rule.mode == Rule.Mode.REGEX) patterns.add(compileRegex(s));
                else keywords.add(fold(s));
            }
        }
    }

    /** 单条规则一次匹配超过这个时间就停用，直到配置更新。 */
    static final long SLOW_NANOS = 100_000_000L;

    private static final Pattern OTP_WORD = Pattern.compile(
            "验证码|校验码|动态码|动态密码|短信口令|verification code|security code|one[- ]time|\\botp\\b",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern OTP_CODE = Pattern.compile("(?<![0-9])[0-9]{4,8}(?![0-9])");

    /** 形如 (a+)+ 的写法会指数级回溯，而匹配跑在 system_server 里且无法中断。 */
    private static final Pattern NESTED_REPEAT = Pattern.compile(
            "\\((?:[^()\\\\]|\\\\.)*(?:[+*]|\\{\\d+,\\d*\\})(?:[^()\\\\]|\\\\.)*\\)(?:[+*]|\\{\\d+,?\\d*\\})");

    /** 只有明确选中这些应用的规则才对它们生效，全局关键词不会误伤系统通知。 */
    private static final Set<String> SYSTEM_PACKAGES = new HashSet<>(Arrays.asList(
            "android", "com.android.systemui", "com.android.phone",
            "com.android.server.telecom", "com.android.incallui"));

    private final Config config;
    private final LongSupplier nanoTime;
    private final List<Compiled> allow = new ArrayList<>();
    private final List<Compiled> block = new ArrayList<>();
    private final Map<String, String> errors = new LinkedHashMap<>();

    public RuleEngine(Config config) {
        this(config, System::nanoTime);
    }

    RuleEngine(Config config, LongSupplier nanoTime) {
        this.config = config;
        this.nanoTime = nanoTime;
        for (Rule r : config.rules) {
            if (!r.enabled) continue;
            String error = validate(r);
            if (error != null) {
                errors.put(r.id, error);
                continue;
            }
            (r.action == Rule.Action.ALLOW ? allow : block).add(new Compiled(r));
        }
    }

    public Config config() {
        return config;
    }

    /** 被跳过的规则：id → 原因。 */
    public Map<String, String> errors() {
        return Collections.unmodifiableMap(errors);
    }

    /** 规则可用时返回 null，否则返回给用户看的原因。 */
    public static String validate(Rule r) {
        if (r.isTooBroad()) return "没选应用时必须填关键词，否则会命中所有通知";
        if (r.mode == Rule.Mode.REGEX) {
            for (String s : r.keywords) {
                if (NESTED_REPEAT.matcher(s).find()) return "正则有嵌套重复，可能卡住系统：" + s;
                try {
                    compileRegex(s);
                } catch (PatternSyntaxException e) {
                    return "正则写错了：" + s;
                }
            }
        }
        return null;
    }

    public Decision decide(NotifInfo n) {
        if (!config.enabled) return new Decision(false, Reason.DISABLED, null);
        if (n.critical) return new Decision(false, Reason.CRITICAL, null);
        if (config.otpGuard && isOtp(n)) return new Decision(false, Reason.OTP, null);
        Rule hit = first(allow, n);
        if (hit != null) return new Decision(false, Reason.RULE, hit);
        hit = first(block, n);
        if (hit != null) return new Decision(true, Reason.RULE, hit);
        return new Decision(false, Reason.DEFAULT, null);
    }

    public static boolean isOtp(NotifInfo n) {
        String all = n.title + "\n" + n.text;
        return OTP_WORD.matcher(all).find() && OTP_CODE.matcher(all).find();
    }

    private Rule first(List<Compiled> rules, NotifInfo n) {
        for (Compiled c : rules) {
            if (c.suspended) continue;
            if (c.rule.packages.isEmpty() ? SYSTEM_PACKAGES.contains(n.pkg)
                    : !c.rule.packages.contains(n.pkg)) continue;
            long start = nanoTime.getAsLong();
            boolean matched = matches(c, n);
            if (nanoTime.getAsLong() - start > SLOW_NANOS) c.suspended = true;
            if (matched) return c.rule;
        }
        return null;
    }

    private static boolean matches(Compiled c, NotifInfo n) {
        if (!c.excludes.isEmpty()) {
            String all = fold(n.title + "\n" + n.text);
            for (String s : c.excludes) if (all.contains(s)) return false;
        }
        if (c.rule.keywords.isEmpty()) return true;
        String[] fields = fields(c.rule.field, n);
        switch (c.rule.mode) {
            case REGEX:
                for (Pattern p : c.patterns) {
                    for (String f : fields) if (p.matcher(f).find()) return true;
                }
                return false;
            case EXACT:
                for (String k : c.keywords) {
                    for (String f : fields) {
                        String folded = fold(f);
                        if (folded.trim().equals(k)) return true;
                        for (String line : folded.split("\n")) if (line.trim().equals(k)) return true;
                    }
                }
                return false;
            case ALL: {
                String all = fold(String.join("\n", fields));
                for (String k : c.keywords) if (!all.contains(k)) return false;
                return true;
            }
            default: {
                String all = fold(String.join("\n", fields));
                for (String k : c.keywords) if (all.contains(k)) return true;
                return false;
            }
        }
    }

    private static String[] fields(Rule.Field field, NotifInfo n) {
        switch (field) {
            case TITLE: return new String[]{n.title};
            case TEXT: return new String[]{n.text};
            case CHANNEL: return new String[]{n.channel};
            default: return new String[]{n.title, n.text};
        }
    }

    private static Pattern compileRegex(String s) {
        return Pattern.compile(s, Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    }

    private static String fold(String s) {
        return s.toLowerCase(Locale.ROOT);
    }
}
