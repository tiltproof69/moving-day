package com.marvvinekk.movingday.core.report;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.marvvinekk.movingday.core.i18n.Translations;
import com.marvvinekk.movingday.core.json.Json;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

class ReportAndTranslationsTest {
    static BatchSummary clean() {
        return new BatchSummary("20261213-020000-abcd", "here", "Steve", Instant.parse("2026-12-13T02:00:00Z"),
                Instant.parse("2026-12-13T02:00:05Z"), 1284, 27, 14, 0, 0, 0, 0, 0, 0, true,
                List.of(new BatchSummary.TopItem("Cobblestone", 900), new BatchSummary.TopItem("Iron | Ingot", 12)),
                List.of(new BatchSummary.Place("crate", "minecraft:overworld", 10, 64, -3, "minecraft:barrel", null)));
    }

    @Test
    void englishCardMatchesSpecWording() {
        Translations en = Translations.forLanguage("en_us");
        assertEquals("Moving Day packed 1,284 items from 27 containers into 14 crates. 0 items lost.",
                ReportText.cardLine(clean(), en));
    }

    @Test
    void polishCardUsesPluralsAndSpaces() {
        Translations pl = Translations.forLanguage("pl_PL");
        String line = ReportText.cardLine(clean(), pl);
        assertTrue(line.startsWith("Moving Day spakował 1 284 przedmioty z 27 pojemników do 14 skrzyń.")
                || line.startsWith("Moving Day spakował 1 284 przedmioty z 27 pojemników do 14 skrzyń."), line);
        assertTrue(line.endsWith("Utracono 0 przedmiotów."), line);
        assertEquals("one", pl.category(1));
        assertEquals("few", pl.category(22));
        assertEquals("many", pl.category(12));
        assertEquals("many", pl.category(25));
        assertEquals("many", pl.category(0));
    }

    @Test
    void zeroLostOnlyWhenEverythingWasPacked() {
        BatchSummary s = new BatchSummary("b", "here", "op", null, null, 10, 1, 1, 2, 1, 0, 0, 0, 0, true, List.of(), List.of());
        Translations en = Translations.forLanguage("en_us");
        String line = ReportText.cardLine(s, en);
        assertFalse(line.contains("0 items lost"), line);
        assertTrue(line.contains("2 blocks kept sealed, 1 left in place — nothing deleted."), line);
        BatchSummary failedCheck = new BatchSummary("b", "here", "op", null, null, 10, 1, 1, 0, 0, 0, 0, 0, 0, false,
                List.of(), List.of());
        assertFalse(failedCheck.clean());
    }

    @Test
    void itemsKeptInsideBlocksAreNamed() throws Exception {
        BatchSummary s = new BatchSummary("b", "loaded", "op", null, null, 15, 1, 1, 0, 0, 0, 0, 0, 0, true,
                List.of(), List.of(), 1);
        String en = ReportText.cardLine(s, Translations.forLanguage("en_us"));
        assertTrue(en.endsWith("0 items lost. Kept inside the packed blocks: 1 item (they come back only if the mod is "
                + "installed again)."), en);
        String pl = ReportText.cardLine(s, Translations.forLanguage("pl_pl"));
        assertTrue(pl.endsWith("Bloki zatrzymały w sobie 1 przedmiot – wrócą tylko po ponownym zainstalowaniu moda."), pl);
        assertFalse(ReportText.cardLine(clean(), Translations.forLanguage("en_us")).contains("Kept inside"));
        assertTrue(ReportText.markdown(s, Translations.forLanguage("en_us"), ZoneOffset.UTC)
                .contains("| Items kept inside packed blocks | 1 |"));
        @SuppressWarnings("unchecked")
        Map<String, Object> json = (Map<String, Object>) Json.parse(Json.write(s.toJson()));
        assertEquals(s, BatchSummary.fromJson(json));
    }

    @Test
    void markdownEscapesAndRoundTrips() throws Exception {
        String md = ReportText.markdown(clean(), Translations.forLanguage("en_us"), ZoneOffset.UTC);
        assertTrue(md.startsWith("# Moving Day report — batch 20261213-020000-abcd\n"));
        assertTrue(md.contains("| When | 2026-12-13 02:00 |"));
        assertTrue(md.contains("- Iron \\| Ingot × 12"));
        assertTrue(md.contains("- `10 64 -3` minecraft:overworld — minecraft:barrel"));
        @SuppressWarnings("unchecked")
        Map<String, Object> json = (Map<String, Object>) Json.parse(Json.write(clean().toJson()));
        assertEquals(clean(), BatchSummary.fromJson(json));
    }

    @Test
    void formatterHandlesPositionalAndPercent() {
        assertEquals("b a 100%", Translations.format("%2$s %1$s 100%%", "a", "b"));
        assertEquals("x  y", Translations.format("x %s y", (Object) null));
        assertEquals("x  y", Translations.format("x %s y"));
        assertEquals("50%d", Translations.format("50%d"));
    }

    @Test
    void fallbacks() {
        Translations xx = Translations.forLanguage("xx_yy");
        assertEquals("en_us", xx.code());
        assertEquals("no.such.key", xx.get("no.such.key"));
        assertEquals("en_us", Translations.forLanguage(null).code());
    }

    @SuppressWarnings("unchecked")
    static Map<String, Object> lang(String code) throws Exception {
        try (InputStream in = Translations.class.getResourceAsStream("/assets/movingday/lang/" + code + ".json")) {
            return (Map<String, Object>) Json.parse(new String(in.readAllBytes(), StandardCharsets.UTF_8));
        }
    }

    static String withoutPlural(String key) {
        return key.replaceFirst("\\.(one|few|many|other)$", "");
    }

    static long args(String s) {
        return Pattern.compile("%(\\d+\\$)?s").matcher(s).results().count();
    }

    @Test
    void languagesHaveTheSameKeysAndPlaceholders() throws Exception {
        Map<String, Object> en = lang("en_us");
        Map<String, Object> pl = lang("pl_pl");
        Set<String> enBase = new TreeSet<>();
        en.keySet().forEach(k -> enBase.add(withoutPlural(k)));
        Set<String> plBase = new TreeSet<>();
        pl.keySet().forEach(k -> plBase.add(withoutPlural(k)));
        assertEquals(enBase, plBase);
        for (String k : en.keySet()) {
            String base = withoutPlural(k);
            String plValue = (String) (pl.containsKey(k) ? pl.get(k) : pl.get(base + ".many"));
            assertEquals(args((String) en.get(k)), args(plValue), k);
        }
        for (String k : pl.keySet()) {
            if (k.endsWith(".one")) {
                String base = withoutPlural(k);
                assertTrue(pl.containsKey(base + ".few") && pl.containsKey(base + ".many"), "Polish plural forms of " + base);
            }
        }
    }

    /** Every translation key used in core code exists in en_us. */
    @Test
    void allKeysUsedInCoreExist() throws Exception {
        Map<String, Object> en = lang("en_us");
        Pattern p = Pattern.compile("\"(movingday\\.[a-z_.]+)\"");
        try (Stream<Path> files = Files.walk(Path.of("src/main/java"))) {
            for (Path f : files.filter(x -> x.toString().endsWith(".java")).toList()) {
                Matcher m = p.matcher(Files.readString(f));
                while (m.find()) {
                    String key = m.group(1);
                    boolean ok = en.containsKey(key) || en.containsKey(key + ".one") || en.containsKey(key + ".other");
                    assertTrue(ok, key + " used in " + f.getFileName());
                }
            }
        }
    }
}
