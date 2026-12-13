package com.marvvinekk.movingday.core.json;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Small, dependency-free JSON reader and writer.
 *
 * <p>Values map to Java as: object → {@code LinkedHashMap<String, Object>} (key order kept), array →
 * {@code ArrayList<Object>}, string → {@link String}, integral number → {@link Long}, other number →
 * {@link Double}, {@code true/false} → {@link Boolean}, {@code null} → {@code null}.
 *
 * <p>{@link #parseLenient} also accepts {@code //} and {@code /* *}{@code /} comments and trailing commas
 * (hand-edited config files, SPEC 4.1). {@link #parse} is strict (ledger, journal, remote plans are parsed
 * leniently too, but machine files use strict). Duplicate keys and nesting deeper than {@value #MAX_DEPTH}
 * are rejected in both modes.
 */
public final class Json {
    public static final int MAX_DEPTH = 64;

    private Json() {
    }

    public static Object parse(String text) throws JsonException {
        return new Parser(text, false).parseDocument();
    }

    public static Object parseLenient(String text) throws JsonException {
        return new Parser(text, true).parseDocument();
    }

    /** Compact single-line output (used for .jsonl records). */
    public static String write(Object value) {
        StringBuilder sb = new StringBuilder();
        new Writer(sb, null).value(value, 0);
        return sb.toString();
    }

    /** Pretty output with 2-space indentation and a trailing newline. */
    public static String writePretty(Object value) {
        StringBuilder sb = new StringBuilder();
        new Writer(sb, "  ").value(value, 0);
        sb.append('\n');
        return sb.toString();
    }

    /** Ordered object builder: {@code Json.obj("a", 1, "b", "x")}. Null values are skipped. */
    public static Map<String, Object> obj(Object... keyValues) {
        if (keyValues.length % 2 != 0) {
            throw new IllegalArgumentException("odd number of arguments");
        }
        Map<String, Object> map = new LinkedHashMap<>();
        for (int i = 0; i < keyValues.length; i += 2) {
            if (keyValues[i + 1] != null) {
                map.put((String) keyValues[i], keyValues[i + 1]);
            }
        }
        return map;
    }

    // ------------------------------------------------------------------------------------------------ parser

    private static final class Parser {
        private final String s;
        private final boolean lenient;
        private int pos;
        private int line = 1;
        private int lineStart;

        Parser(String s, boolean lenient) {
            this.s = s;
            this.lenient = lenient;
        }

        Object parseDocument() throws JsonException {
            // Tolerate a UTF-8 BOM.
            if (s.startsWith("﻿")) {
                pos = 1;
            }
            skipWs();
            Object v = value(0);
            skipWs();
            if (pos < s.length()) {
                throw error("unexpected text after the JSON value");
            }
            return v;
        }

        private JsonException error(String msg) {
            return new JsonException(msg, line, pos - lineStart + 1);
        }

        private void skipWs() throws JsonException {
            while (pos < s.length()) {
                char c = s.charAt(pos);
                if (c == '\n') {
                    pos++;
                    line++;
                    lineStart = pos;
                } else if (c == ' ' || c == '\t' || c == '\r') {
                    pos++;
                } else if (c == '/' && lenient && pos + 1 < s.length() && s.charAt(pos + 1) == '/') {
                    while (pos < s.length() && s.charAt(pos) != '\n') {
                        pos++;
                    }
                } else if (c == '/' && lenient && pos + 1 < s.length() && s.charAt(pos + 1) == '*') {
                    int end = s.indexOf("*/", pos + 2);
                    if (end < 0) {
                        throw error("unterminated comment");
                    }
                    for (int i = pos; i < end; i++) {
                        if (s.charAt(i) == '\n') {
                            line++;
                            lineStart = i + 1;
                        }
                    }
                    pos = end + 2;
                } else {
                    return;
                }
            }
        }

        private Object value(int depth) throws JsonException {
            if (depth > MAX_DEPTH) {
                throw error("nesting too deep");
            }
            if (pos >= s.length()) {
                throw error("unexpected end of input");
            }
            char c = s.charAt(pos);
            switch (c) {
                case '{':
                    return object(depth);
                case '[':
                    return array(depth);
                case '"':
                    return string();
                case 't':
                    return literal("true", Boolean.TRUE);
                case 'f':
                    return literal("false", Boolean.FALSE);
                case 'n':
                    return literal("null", null);
                default:
                    if (c == '-' || (c >= '0' && c <= '9')) {
                        return number();
                    }
                    throw error("unexpected character '" + c + "'");
            }
        }

        private Object literal(String word, Object result) throws JsonException {
            if (!s.startsWith(word, pos)) {
                throw error("expected '" + word + "'");
            }
            pos += word.length();
            return result;
        }

        private Map<String, Object> object(int depth) throws JsonException {
            pos++; // {
            Map<String, Object> map = new LinkedHashMap<>();
            skipWs();
            if (peek() == '}') {
                pos++;
                return map;
            }
            while (true) {
                skipWs();
                if (lenient && peek() == '}' && !map.isEmpty()) {
                    pos++;
                    return map;
                }
                if (peek() != '"') {
                    throw error("expected a quoted key");
                }
                String key = string();
                skipWs();
                if (peek() != ':') {
                    throw error("expected ':'");
                }
                pos++;
                skipWs();
                if (map.containsKey(key)) {
                    throw error("duplicate key \"" + key + "\"");
                }
                map.put(key, value(depth + 1));
                skipWs();
                char c = peek();
                if (c == ',') {
                    pos++;
                } else if (c == '}') {
                    pos++;
                    return map;
                } else {
                    throw error("expected ',' or '}'");
                }
            }
        }

        private List<Object> array(int depth) throws JsonException {
            pos++; // [
            List<Object> list = new ArrayList<>();
            skipWs();
            if (peek() == ']') {
                pos++;
                return list;
            }
            while (true) {
                skipWs();
                if (lenient && peek() == ']' && !list.isEmpty()) {
                    pos++;
                    return list;
                }
                list.add(value(depth + 1));
                skipWs();
                char c = peek();
                if (c == ',') {
                    pos++;
                } else if (c == ']') {
                    pos++;
                    return list;
                } else {
                    throw error("expected ',' or ']'");
                }
            }
        }

        private char peek() throws JsonException {
            if (pos >= s.length()) {
                throw error("unexpected end of input");
            }
            return s.charAt(pos);
        }

        private String string() throws JsonException {
            pos++; // opening quote
            StringBuilder sb = new StringBuilder();
            while (true) {
                if (pos >= s.length()) {
                    throw error("unterminated string");
                }
                char c = s.charAt(pos++);
                if (c == '"') {
                    return sb.toString();
                }
                if (c == '\\') {
                    if (pos >= s.length()) {
                        throw error("unterminated escape");
                    }
                    char e = s.charAt(pos++);
                    switch (e) {
                        case '"':
                        case '\\':
                        case '/':
                            sb.append(e);
                            break;
                        case 'b':
                            sb.append('\b');
                            break;
                        case 'f':
                            sb.append('\f');
                            break;
                        case 'n':
                            sb.append('\n');
                            break;
                        case 'r':
                            sb.append('\r');
                            break;
                        case 't':
                            sb.append('\t');
                            break;
                        case 'u':
                            if (pos + 4 > s.length()) {
                                throw error("bad \\u escape");
                            }
                            try {
                                sb.append((char) Integer.parseInt(s.substring(pos, pos + 4), 16));
                            } catch (NumberFormatException ex) {
                                throw error("bad \\u escape");
                            }
                            pos += 4;
                            break;
                        default:
                            throw error("bad escape '\\" + e + "'");
                    }
                } else if (c < 0x20) {
                    throw error("control character in string");
                } else {
                    sb.append(c);
                }
            }
        }

        private Object number() throws JsonException {
            int start = pos;
            if (s.charAt(pos) == '-') {
                pos++;
            }
            boolean fraction = false;
            while (pos < s.length()) {
                char c = s.charAt(pos);
                if (c >= '0' && c <= '9') {
                    pos++;
                } else if (c == '.' || c == 'e' || c == 'E' || c == '+' || c == '-') {
                    fraction = true;
                    pos++;
                } else {
                    break;
                }
            }
            String text = s.substring(start, pos);
            try {
                if (!fraction) {
                    try {
                        return Long.parseLong(text);
                    } catch (NumberFormatException overflow) {
                        return new BigDecimal(text).doubleValue();
                    }
                }
                double d = Double.parseDouble(text);
                if (Double.isNaN(d) || Double.isInfinite(d)) {
                    throw error("number out of range");
                }
                return d;
            } catch (NumberFormatException ex) {
                throw error("bad number '" + text + "'");
            }
        }
    }

    // ------------------------------------------------------------------------------------------------ writer

    private static final class Writer {
        private final StringBuilder sb;
        private final String indent;

        Writer(StringBuilder sb, String indent) {
            this.sb = sb;
            this.indent = indent;
        }

        void value(Object v, int depth) {
            if (v == null) {
                sb.append("null");
            } else if (v instanceof String) {
                string((String) v);
            } else if (v instanceof Boolean) {
                sb.append(v);
            } else if (v instanceof Double || v instanceof Float) {
                double d = ((Number) v).doubleValue();
                if (Double.isNaN(d) || Double.isInfinite(d)) {
                    throw new IllegalArgumentException("non-finite number");
                }
                if (d == Math.rint(d) && Math.abs(d) < 1e15) {
                    sb.append((long) d);
                } else {
                    sb.append(d);
                }
            } else if (v instanceof Number) {
                sb.append(((Number) v).longValue());
            } else if (v instanceof Map) {
                object((Map<?, ?>) v, depth);
            } else if (v instanceof Iterable) {
                array((Iterable<?>) v, depth);
            } else if (v instanceof Enum) {
                string(((Enum<?>) v).name().toLowerCase(java.util.Locale.ROOT));
            } else {
                string(v.toString());
            }
        }

        private void newline(int depth) {
            if (indent != null) {
                sb.append('\n');
                sb.append(String.join("", Collections.nCopies(depth, indent)));
            }
        }

        private void object(Map<?, ?> map, int depth) {
            sb.append('{');
            boolean first = true;
            for (Map.Entry<?, ?> e : map.entrySet()) {
                if (!first) {
                    sb.append(',');
                }
                first = false;
                newline(depth + 1);
                string(String.valueOf(e.getKey()));
                sb.append(indent != null ? ": " : ":");
                value(e.getValue(), depth + 1);
            }
            if (!first) {
                newline(depth);
            }
            sb.append('}');
        }

        private void array(Iterable<?> items, int depth) {
            sb.append('[');
            boolean first = true;
            for (Object item : items) {
                if (!first) {
                    sb.append(',');
                }
                first = false;
                newline(depth + 1);
                value(item, depth + 1);
            }
            if (!first) {
                newline(depth);
            }
            sb.append(']');
        }

        private void string(String str) {
            sb.append('"');
            for (int i = 0; i < str.length(); i++) {
                char c = str.charAt(i);
                switch (c) {
                    case '"':
                        sb.append("\\\"");
                        break;
                    case '\\':
                        sb.append("\\\\");
                        break;
                    case '\n':
                        sb.append("\\n");
                        break;
                    case '\r':
                        sb.append("\\r");
                        break;
                    case '\t':
                        sb.append("\\t");
                        break;
                    default:
                        if (c < 0x20 || c == ' ' || c == ' ') {
                            sb.append(String.format(java.util.Locale.ROOT, "\\u%04x", (int) c));
                        } else {
                            sb.append(c);
                        }
                }
            }
            sb.append('"');
        }
    }
}
