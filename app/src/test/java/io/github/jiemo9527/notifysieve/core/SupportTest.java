package io.github.jiemo9527.notifysieve.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.util.Arrays;
import java.util.Collections;

public class SupportTest {
    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    private static io.github.jiemo9527.notifysieve.core.Rule sample(String id) {
        return new io.github.jiemo9527.notifysieve.core.Rule(id, "名字", false,
                io.github.jiemo9527.notifysieve.core.Rule.Action.ALLOW,
                io.github.jiemo9527.notifysieve.core.Rule.Field.TITLE,
                io.github.jiemo9527.notifysieve.core.Rule.Mode.REGEX,
                Arrays.asList("a+", " ", "a+"), Arrays.asList("b"), Arrays.asList("com.x"));
    }

    @Test
    public void configRoundTrip() throws Exception {
        Config c = Config.parse(new Config(false, false, true, Arrays.asList(sample("1"))).toJson());
        assertFalse(c.enabled);
        assertFalse(c.otpGuard);
        assertTrue(c.logPassed);
        io.github.jiemo9527.notifysieve.core.Rule r = c.rules.get(0);
        assertEquals("1", r.id);
        assertEquals("名字", r.name);
        assertFalse(r.enabled);
        assertEquals(io.github.jiemo9527.notifysieve.core.Rule.Action.ALLOW, r.action);
        assertEquals(io.github.jiemo9527.notifysieve.core.Rule.Field.TITLE, r.field);
        assertEquals(io.github.jiemo9527.notifysieve.core.Rule.Mode.REGEX, r.mode);
        assertEquals(Collections.singletonList("a+"), r.keywords);
        assertEquals(Collections.singletonList("b"), r.excludes);
        assertEquals(Collections.singleton("com.x"), r.packages);
    }

    @Test
    public void configRejectsBadInput() {
        assertThrows(Exception.class, () -> Config.parse("nope"));
        assertThrows(Exception.class, () -> Config.parse("{\"version\":2,\"rules\":[]}"));
        assertThrows(Exception.class, () -> Config.parse(
                "{\"version\":1,\"rules\":[{\"id\":\"1\",\"action\":\"unknown\"}]}"));
        assertThrows(Exception.class, () -> Config.parse(
                "{\"version\":1,\"rules\":[{\"id\":\"1\",\"action\":\"block\"},{\"id\":\"1\",\"action\":\"block\"}]}"));
    }

    @Test
    public void ruleReplaceAppendRemove() {
        Config c = Config.DEFAULT.withRule(sample("1")).withRule(sample("2"));
        c = c.withRule(sample("1").withEnabled(true));
        assertEquals(2, c.rules.size());
        assertTrue(c.rules.get(0).enabled);
        assertEquals("2", c.withoutRule("1").rules.get(0).id);
    }

    @Test
    public void bootGuardTripsAfterThreeFailedStartsThenRecovers() {
        BootGuard g = new BootGuard(new File(tmp.getRoot(), "sub/starts"));
        assertTrue(g.begin());
        assertTrue(g.begin());
        assertTrue(g.begin());
        assertFalse(g.begin());
        assertFalse(g.begin());
        g.survived();
        assertTrue(g.begin());
    }

    @Test
    public void bootGuardRefusesWhenCounterCannotBeWritten() throws Exception {
        File notDir = tmp.newFile("plain");
        assertFalse(new BootGuard(new File(notDir, "starts")).begin());
    }

    @Test
    public void logGateMergesRepeats() {
        LogGate g = new LogGate();
        assertTrue(g.shouldLog("k", "a", false, 0));
        assertFalse(g.shouldLog("k", "a", false, 999_999));
        assertTrue(g.shouldLog("k", "b", false, 1));
        assertTrue(g.shouldLog("p", "1%", true, 0));
        assertFalse(g.shouldLog("p", "2%", true, LogGate.PROGRESS_INTERVAL_MS - 1));
        assertTrue(g.shouldLog("p", "3%", true, LogGate.PROGRESS_INTERVAL_MS));
    }
}
