package io.github.lumpq.darkforest.core.common;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class UpdateCheckerTest {
    private static String release(String tag, boolean prerelease, boolean draft) {
        return "{\"tag_name\":\"" + tag + "\",\"prerelease\":" + prerelease + ",\"draft\":" + draft + ",\"html_url\":\"https://github.com/snow1026/Darkforest/releases/tag/" + tag + "\"}";
    }

    @Test
    void comparesNumbersAndIgnoresTestVersions() {
        assertTrue(UpdateChecker.isNewer("1.0.10", "1.0.9"));
        assertTrue(UpdateChecker.isNewer("2.0", "1.9.9"));
        assertFalse(UpdateChecker.isNewer("1.0.0", "1.0.0"));
        assertFalse(UpdateChecker.isNewer("1.0.0", "1.1.0"));
        assertFalse(UpdateChecker.isNewer("1.1.0-beta.1", "1.0.0"));
        assertTrue(UpdateChecker.isNewer("1.0.0", "1.0.0-beta.1"), "시험판을 쓰면 정식 버전은 알림");
        assertTrue(UpdateChecker.isNewer("1.0.0", "1.0.0-SNAPSHOT"));
        assertFalse(UpdateChecker.isNewer("1.0.0", "1.1.0-beta.1"));
        assertFalse(UpdateChecker.isNewer("latest", "1.0.0"));
    }

    @Test
    void picksHighestStableRelease() {
        String json = "[" + String.join(",", release("v2.0.0-beta.1", true, false), release("v1.3.0-rc.1", false, false), release("v1.4.0", false, true), release("v1.1.1", false, false), release("v1.2.0", false, false), release("v1.0.0", false, false)) + "]";
        assertEquals(new UpdateChecker.Release("1.2.0", "https://github.com/snow1026/Darkforest/releases/tag/v1.2.0"), UpdateChecker.newest(json, "1.0.0"));
        assertNull(UpdateChecker.newest(json, "1.2.0"), "시험판과 초안만 더 높으면 알리지 않음");
        assertNull(UpdateChecker.newest("[]", "1.0.0"));
        assertNull(UpdateChecker.newest("[" + release("v9.0.0", false, false).replace("github.com/snow1026", "example.com/x") + "]", "1.0.0"));
    }
}
