package io.github.jiemo9527.notifysieve.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

public class RuleEngineTest {
    private static final List<String> NONE = Collections.emptyList();

    private static Rule rule(String id, Rule.Action a, Rule.Field f, Rule.Mode m,
                             List<String> keys, List<String> excludes, List<String> pkgs) {
        return new Rule(id, id, true, a, f, m, keys, excludes, pkgs);
    }

    private static Rule block(Rule.Field f, Rule.Mode m, String... keys) {
        return rule("b", Rule.Action.BLOCK, f, m, Arrays.asList(keys), NONE, NONE);
    }

    private static RuleEngine engine(Rule... rules) {
        return new RuleEngine(new Config(true, true, false, Arrays.asList(rules)));
    }

    private static NotifInfo n(String title, String text) {
        return new NotifInfo("com.shop", "promo_channel", title, text, false);
    }

    @Test
    public void containsAnyIgnoresCase() {
        RuleEngine e = engine(block(Rule.Field.ANY, Rule.Mode.ANY, "SALE", "优惠券"));
        assertTrue(e.decide(n("Big sale", "")).block);
        assertTrue(e.decide(n("", "送你优惠券")).block);
        assertFalse(e.decide(n("订单", "已发货")).block);
    }

    @Test
    public void allKeywordsMaySpanTitleAndText() {
        RuleEngine e = engine(block(Rule.Field.ANY, Rule.Mode.ALL, "限时", "红包"));
        assertTrue(e.decide(n("限时活动", "领红包")).block);
        assertFalse(e.decide(n("限时活动", "看看")).block);
    }

    @Test
    public void exactNeedsWholeField() {
        RuleEngine e = engine(block(Rule.Field.TITLE, Rule.Mode.EXACT, "推荐"));
        assertTrue(e.decide(n(" 推荐 ", "x")).block);
        assertFalse(e.decide(n("推荐给你", "x")).block);
        assertFalse(e.decide(n("x", "推荐")).block);
    }

    @Test
    public void regexAndChannel() {
        assertTrue(engine(block(Rule.Field.ANY, Rule.Mode.REGEX, "满\\d+减\\d+"))
                .decide(n("", "满100减20")).block);
        RuleEngine channel = engine(block(Rule.Field.CHANNEL, Rule.Mode.ANY, "promo"));
        assertTrue(channel.decide(n("a", "b")).block);
        assertFalse(channel.decide(new NotifInfo("com.shop", "order", "promo", "promo", false)).block);
    }

    @Test
    public void excludeCancelsMatch() {
        Rule r = rule("b", Rule.Action.BLOCK, Rule.Field.ANY, Rule.Mode.ANY,
                Arrays.asList("活动"), Arrays.asList("订单"), NONE);
        assertTrue(engine(r).decide(n("活动", "")).block);
        assertFalse(engine(r).decide(n("活动", "你的订单")).block);
    }

    @Test
    public void packageScope() {
        Rule r = rule("b", Rule.Action.BLOCK, Rule.Field.ANY, Rule.Mode.ANY,
                NONE, NONE, Arrays.asList("com.shop"));
        assertTrue(engine(r).decide(n("任意", "")).block);
        assertFalse(engine(r).decide(new NotifInfo("com.other", "", "任意", "", false)).block);
    }

    @Test
    public void allowWinsRegardlessOfOrder() {
        Rule allow = rule("a", Rule.Action.ALLOW, Rule.Field.ANY, Rule.Mode.ANY,
                Arrays.asList("快递"), NONE, NONE);
        RuleEngine.Decision d = engine(block(Rule.Field.ANY, Rule.Mode.ANY, "优惠"), allow)
                .decide(n("快递到了", "附优惠"));
        assertFalse(d.block);
        assertEquals("a", d.rule.id);
    }

    @Test
    public void criticalAndOtpPassButAdMentioningOtpDoesNot() {
        Rule all = rule("b", Rule.Action.BLOCK, Rule.Field.ANY, Rule.Mode.ANY,
                NONE, NONE, Arrays.asList("com.shop"));
        RuleEngine e = engine(all);
        assertEquals(RuleEngine.Reason.CRITICAL,
                e.decide(new NotifInfo("com.shop", "", "来电", "", true)).reason);
        assertEquals(RuleEngine.Reason.OTP, e.decide(n("验证码 123456", "")).reason);
        assertEquals(RuleEngine.Reason.OTP,
                e.decide(n("Login", "Your verification code is 9921")).reason);
        assertTrue(e.decide(n("免验证码登录", "快来")).block);
        assertTrue(new RuleEngine(new Config(true, false, false, Arrays.asList(all)))
                .decide(n("验证码 123456", "")).block);
    }

    @Test
    public void masterSwitchAndDisabledRule() {
        Rule r = block(Rule.Field.ANY, Rule.Mode.ANY, "广告");
        assertFalse(new RuleEngine(new Config(false, true, false, Arrays.asList(r)))
                .decide(n("广告", "")).block);
        assertFalse(engine(r.withEnabled(false)).decide(n("广告", "")).block);
    }

    @Test
    public void invalidRulesAreSkippedNotFatal() {
        Rule broad = rule("broad", Rule.Action.BLOCK, Rule.Field.ANY, Rule.Mode.ANY, NONE, NONE, NONE);
        Rule bad = rule("bad", Rule.Action.BLOCK, Rule.Field.ANY, Rule.Mode.REGEX,
                Arrays.asList("("), NONE, NONE);
        RuleEngine e = engine(broad, bad, block(Rule.Field.ANY, Rule.Mode.ANY, "广告"));
        assertEquals(2, e.errors().size());
        assertFalse(e.decide(n("普通", "")).block);
        assertTrue(e.decide(n("广告", "")).block);
        assertNotNull(RuleEngine.validate(bad));
        assertNull(RuleEngine.validate(block(Rule.Field.ANY, Rule.Mode.REGEX, "a+")));
    }

    @Test
    public void exactMatchesSingleLine() {
        assertTrue(engine(block(Rule.Field.TEXT, Rule.Mode.EXACT, "点击查看"))
                .decide(n("x", "点击查看\n展开后的长正文")).block);
    }

    @Test
    public void nestedRepeatIsRejected() {
        for (String s : new String[]{"(a+)+", "(\\d*x)*", "(a{1,}){5}"}) {
            assertNotNull(s, RuleEngine.validate(block(Rule.Field.ANY, Rule.Mode.REGEX, s)));
        }
        for (String s : new String[]{"满\\d+减\\d+", "(红包|优惠券)+", "(\\d+)元"}) {
            assertNull(s, RuleEngine.validate(block(Rule.Field.ANY, Rule.Mode.REGEX, s)));
        }
    }

    @Test
    public void systemPackagesNeedExplicitScope() {
        NotifInfo sys = new NotifInfo("android", "", "优惠", "", false);
        assertFalse(engine(block(Rule.Field.ANY, Rule.Mode.ANY, "优惠")).decide(sys).block);
        assertTrue(engine(rule("b", Rule.Action.BLOCK, Rule.Field.ANY, Rule.Mode.ANY,
                Arrays.asList("优惠"), NONE, Arrays.asList("android"))).decide(sys).block);
    }

    @Test
    public void slowRuleIsSuspended() {
        AtomicLong clock = new AtomicLong();
        RuleEngine e = new RuleEngine(
                new Config(true, true, false, Arrays.asList(block(Rule.Field.ANY, Rule.Mode.ANY, "广告"))),
                () -> clock.getAndAdd(RuleEngine.SLOW_NANOS + 1));
        assertTrue(e.decide(n("广告", "")).block);
        assertFalse(e.decide(n("广告", "")).block);
    }
}
