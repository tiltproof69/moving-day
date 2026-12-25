package com.marvvinekk.movingday.core.i18n;

import com.marvvinekk.movingday.core.json.Json;
import com.marvvinekk.movingday.core.json.JsonException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.text.NumberFormat;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class Translations {
    public static final String FALLBACK = "en_us";
    public static final List<String> BUNDLED = List.of("en_us", "pl_pl");

    private static final Map<String, Translations> CACHE = new ConcurrentHashMap<>();

    private final String code;
    private final Map<String, String> map;
    private final Translations fallback;
    private final Locale locale;

    private Translations(String code, Map<String, String> map, Translations fallback) {
        this.code = code;
        this.map = map;
        this.fallback = fallback;
        this.locale = localeOf(code);
    }

    public static Translations forLanguage(String code) {
        String c = code == null ? FALLBACK : code.toLowerCase(Locale.ROOT);
        if (!BUNDLED.contains(c)) {
            c = FALLBACK;
        }
        return CACHE.computeIfAbsent(c, Translations::load);
    }

    private static Translations load(String code) {
        Translations fb = code.equals(FALLBACK) ? null : forLanguage(FALLBACK);
        return new Translations(code, readBundled(code), fb);
    }

    @SuppressWarnings("unchecked")
    static Map<String, String> readBundled(String code) {
        String path = "/assets/movingday/lang/" + code + ".json";
        try (InputStream in = Translations.class.getResourceAsStream(path)) {
            if (in == null) {
                return Collections.emptyMap();
            }
            Object root = Json.parse(new String(in.readAllBytes(), StandardCharsets.UTF_8));
            Map<String, String> out = new HashMap<>();
            if (root instanceof Map) {
                for (Map.Entry<String, Object> e : ((Map<String, Object>) root).entrySet()) {
                    if (e.getValue() instanceof String) {
                        out.put(e.getKey(), (String) e.getValue());
                    }
                }
            }
            return Collections.unmodifiableMap(out);
        } catch (IOException | JsonException e) {
            throw new IllegalStateException("broken bundled language file " + path, e);
        }
    }

    public String code() {
        return code;
    }

    public Locale locale() {
        return locale;
    }

    public boolean has(String key) {
        return map.containsKey(key) || (fallback != null && fallback.has(key));
    }

    public String template(String key) {
        String v = map.get(key);
        if (v == null && fallback != null) {
            v = fallback.template(key);
        }
        return v == null ? key : v;
    }

    public String get(String key, Object... args) {
        return format(template(key), args);
    }

    public String plural(String key, long n, Object... args) {
        String cat = category(n);
        String k = key + "." + cat;
        if (!has(k)) {
            k = has(key + ".other") ? key + ".other" : key;
        }
        return get(k, args);
    }

    public String category(long n) {
        long abs = Math.abs(n);
        if (code.startsWith("pl")) {
            if (abs == 1) {
                return "one";
            }
            long mod10 = abs % 10;
            long mod100 = abs % 100;
            if (mod10 >= 2 && mod10 <= 4 && (mod100 < 12 || mod100 > 14)) {
                return "few";
            }
            return "many";
        }
        return abs == 1 ? "one" : "other";
    }

    public String number(long n) {
        return NumberFormat.getIntegerInstance(locale).format(n);
    }

    static Locale localeOf(String code) {
        String[] parts = code.split("_");
        return parts.length == 2 ? Locale.forLanguageTag(parts[0] + "-" + parts[1].toUpperCase(Locale.ROOT))
                : Locale.ENGLISH;
    }

    public static String format(String template, Object... args) {
        StringBuilder sb = new StringBuilder();
        int seq = 0;
        for (int i = 0; i < template.length(); i++) {
            char c = template.charAt(i);
            if (c != '%' || i + 1 >= template.length()) {
                sb.append(c);
                continue;
            }
            char n = template.charAt(i + 1);
            if (n == '%') {
                sb.append('%');
                i++;
            } else if (n == 's') {
                sb.append(arg(args, seq++));
                i++;
            } else if (Character.isDigit(n)) {
                int j = i + 1;
                while (j < template.length() && Character.isDigit(template.charAt(j))) {
                    j++;
                }
                if (j + 1 < template.length() && template.charAt(j) == '$' && template.charAt(j + 1) == 's') {
                    int idx = Integer.parseInt(template.substring(i + 1, j)) - 1;
                    sb.append(arg(args, idx));
                    i = j + 1;
                } else {
                    sb.append(c);
                }
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    private static String arg(Object[] args, int i) {
        return i >= 0 && i < args.length && args[i] != null ? String.valueOf(args[i]) : "";
    }
}
