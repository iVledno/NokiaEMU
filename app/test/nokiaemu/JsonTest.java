package nokiaemu;

import static nokiaemu.TestMain.eq;
import static nokiaemu.TestMain.throwsMsg;

import java.util.List;
import java.util.Map;

import nokiaemu.util.Json;

final class JsonTest {
    static void testParsesNestedValues() {
        Object o = Json.parse(" {\"a\": [1, 2.5, -3e2], \"b\": {\"c\": true, \"d\": null}, \"e\": \"x\\ny\\u0041\\\"\"} ");
        Map<?, ?> m = (Map<?, ?>) o;
        eq(List.of(1.0, 2.5, -300.0), m.get("a"));
        eq(Boolean.TRUE, ((Map<?, ?>) m.get("b")).get("c"));
        eq(true, ((Map<?, ?>) m.get("b")).containsKey("d"));
        eq(null, ((Map<?, ?>) m.get("b")).get("d"));
        eq("x\nyA\"", m.get("e"));
    }

    static void testEmptyContainers() {
        eq(Map.of(), Json.parse("{}"));
        eq(List.of(), Json.parse("[ ]"));
    }

    static void testRejectsBadInput() {
        for (String bad : new String[] {"", "{", "{\"a\":}", "[1,]", "{\"a\" 1}", "\"abc", "tru", "{} x", "[1 2]", "\"\\q\"", "\"\\u12\"", "--1"}) {
            throwsMsg(IllegalArgumentException.class, () -> Json.parse(bad));
        }
        throwsMsg(IllegalArgumentException.class, () -> Json.parse(null));
    }

    static void testQuoteRoundTrips() {
        String s = "a\"b\\c\nd\te\u0001";
        eq(s, Json.parse(Json.quote(s)));
    }
}
