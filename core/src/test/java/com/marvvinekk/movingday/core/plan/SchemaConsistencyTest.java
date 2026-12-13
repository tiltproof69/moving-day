package com.marvvinekk.movingday.core.plan;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.marvvinekk.movingday.core.json.Json;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

/** schema/plan.schema.json (for editors) and PlanReader (what the mod enforces) must agree. */
class SchemaConsistencyTest {
    @SuppressWarnings("unchecked")
    static Map<String, Object> schema() throws Exception {
        Path p = Path.of("..", "schema", "plan.schema.json");
        return (Map<String, Object>) Json.parse(Files.readString(p));
    }

    @SuppressWarnings("unchecked")
    static Map<String, Object> at(Map<String, Object> o, String... path) {
        Map<String, Object> cur = o;
        for (String k : path) {
            cur = (Map<String, Object>) cur.get(k);
        }
        return cur;
    }

    @Test
    void keysMatch() throws Exception {
        Map<String, Object> s = schema();
        assertEquals(PlanReader.TOP_KEYS, at(s, "properties").keySet());
        assertEquals(PlanReader.ENTRY_KEYS, at(s, "$defs", "entry", "properties").keySet());
        assertEquals(PlanReader.PACK_KEYS, at(s, "properties", "pack", "properties").keySet());
        assertEquals(PlanReader.REMOTE_KEYS, at(s, "properties", "remote", "properties").keySet());
        assertEquals(PlanReader.AUTO_KEYS, at(s, "properties", "auto", "properties").keySet());
        assertEquals(PlanReader.REMINDER_KEYS, at(s, "properties", "reminders", "properties").keySet());
    }

    @Test
    void enumsMatch() throws Exception {
        Map<String, Object> props = at(schema(), "$defs", "entry", "properties");
        assertEquals(Arrays.stream(BlockAction.values()).map(BlockAction::id).collect(Collectors.toSet()),
                Set.copyOf((List<?>) at(props, "blocks").get("enum")));
        assertEquals(Arrays.stream(ItemAction.values()).map(ItemAction::id).collect(Collectors.toSet()),
                Set.copyOf((List<?>) at(props, "items").get("enum")));
    }

    @Test
    void patternsAgreeWithReader() throws Exception {
        Map<String, Object> s = schema();
        Pattern match = Pattern.compile((String) at(s, "$defs", "entry", "properties", "match").get("pattern"));
        Pattern version = Pattern.compile((String) at(s, "$defs", "version").get("pattern"));
        for (String m : new String[] {"mod:es", "item:a:b/c", "block:a.b:c-d", "tag:c:ingots/tin", "tag:#c:x",
                "mod:", "mod:A", "item:a", "entity:a:b", "tag:x", "item:a:B"}) {
            assertEquals(Match.parse(m) != null, match.matcher(m).matches(), m);
        }
        for (String v : new String[] {"6.0", "1.2.3-rc1", "a", "-1", "", "1 2", "x".repeat(33)}) {
            assertEquals(Versions.isValid(v), version.matcher(v).matches(), v);
        }
    }

    @Test
    void specExampleHasNoUnknownKeysAccordingToSchema() throws Exception {
        assertTrue(PlanReader.read(PlanReaderTest.SPEC_EXAMPLE, LeavingEntry.LOCAL).problems().isEmpty());
        assertEquals(Plan.SCHEMA_URL, schema().get("$id"));
        assertEquals("https://json-schema.org/draft/2020-12/schema", schema().get("$schema").toString().toLowerCase(Locale.ROOT));
    }
}
