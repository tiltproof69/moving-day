package com.marvvinekk.movingday.core.json;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class JsonTest {
    @Test
    void parsesAllValueTypes() throws Exception {
        Object v = Json.parse("{\"a\":1,\"b\":-2.5,\"c\":\"x\\n\\u00e9\",\"d\":[true,false,null],\"e\":{}}");
        Map<?, ?> m = (Map<?, ?>) v;
        assertEquals(1L, m.get("a"));
        assertEquals(-2.5, m.get("b"));
        assertEquals("x\né", m.get("c"));
        assertEquals(List.of(true, false), ((List<?>) m.get("d")).subList(0, 2));
        assertNull(((List<?>) m.get("d")).get(2));
        assertTrue(((Map<?, ?>) m.get("e")).isEmpty());
    }

    @Test
    void roundTripKeepsOrderAndValues() throws Exception {
        String text = "{\"z\":1,\"a\":[1,2,{\"q\":\"\\\"quoted\\\"\"}],\"m\":\"tab\\there\"}";
        Object v = Json.parse(text);
        assertEquals(text, Json.write(v));
        assertEquals(v, Json.parse(Json.writePretty(v)));
    }

    @Test
    void lenientAcceptsCommentsAndTrailingCommas() throws Exception {
        String text = "// header\n{ /* block\n comment */ \"a\": 1, // tail\n \"b\": [1,2,], }\n";
        Map<?, ?> m = (Map<?, ?>) Json.parseLenient(text);
        assertEquals(1L, m.get("a"));
        assertEquals(List.of(1L, 2L), m.get("b"));
        assertThrows(JsonException.class, () -> Json.parse(text));
    }

    @Test
    void rejectsDuplicateKeys() {
        JsonException e = assertThrows(JsonException.class, () -> Json.parse("{\"a\":1,\"a\":2}"));
        assertTrue(e.getMessage().contains("duplicate"));
    }

    @Test
    void reportsLineAndColumn() {
        JsonException e = assertThrows(JsonException.class, () -> Json.parse("{\n  \"a\": tru\n}"));
        assertEquals(2, e.line());
    }

    @Test
    void rejectsDeepNesting() {
        String deep = "[".repeat(Json.MAX_DEPTH + 2) + "]".repeat(Json.MAX_DEPTH + 2);
        assertThrows(JsonException.class, () -> Json.parse(deep));
    }

    @Test
    void rejectsGarbage() {
        for (String bad : new String[] {"", "{", "[1,]", "{\"a\"}", "\"unterminated", "{} x", "nul", "1e", "\"\u0001\""}) {
            assertThrows(JsonException.class, () -> Json.parse(bad), bad);
        }
    }

    @Test
    void acceptsBomAndBigNumbers() throws Exception {
        assertEquals(5L, Json.parse("﻿5"));
        assertTrue(Json.parse("123456789012345678901234567890") instanceof Double);
    }

    @Test
    void writerEscapesControlCharacters() throws Exception {
        String s = "a\u0001b c";
        assertEquals(s, Json.parse(Json.write(s)));
        assertTrue(Json.write(s).indexOf(' ') < 0);
    }
}
