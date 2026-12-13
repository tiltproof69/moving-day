package com.marvvinekk.movingday.core.remote;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class RemotePlanFetcherTest {
    static final String URL = "https://example.com/movingday.json";
    static final String GOOD = "{\"leaving\":[{\"match\":\"mod:hyperbox\",\"removedIn\":\"7.0\"}]}";

    @TempDir
    Path dir;

    static final class FakeTransport implements RemotePlanFetcher.Transport {
        final List<String> calls = new ArrayList<>();
        int status = 200;
        byte[] body = GOOD.getBytes(StandardCharsets.UTF_8);
        IOException fail;

        @Override
        public RemotePlanFetcher.Response get(URI uri, String userAgent, Duration timeout, int maxBytes)
                throws IOException {
            calls.add(uri + " " + userAgent + " " + timeout.getSeconds() + " " + maxBytes);
            if (fail != null) {
                throw fail;
            }
            return new RemotePlanFetcher.Response(status, body);
        }
    }

    @Test
    void freshFetchIsCachedAndSendsNoIdentifiers() throws Exception {
        FakeTransport t = new FakeTransport();
        RemotePlanFetcher f = new RemotePlanFetcher(dir.resolve("remote-cache.json"), "1.0.0", t);
        RemotePlanFetcher.Outcome o = f.fetch(URL);
        assertEquals(RemotePlanFetcher.Source.FRESH, o.source());
        assertEquals("mod:hyperbox", o.plan().leaving().get(0).match().toString());
        assertEquals("remote", o.plan().leaving().get(0).source());
        assertNull(o.failure());
        assertEquals(List.of(URL + " MovingDay/1.0.0 10 262144"), t.calls, "only URL, UA, timeout and limit");
        assertTrue(Files.exists(dir.resolve("remote-cache.json")));
    }

    @Test
    void failuresFallBackToCacheForTheSameUrlOnly() {
        FakeTransport t = new FakeTransport();
        RemotePlanFetcher f = new RemotePlanFetcher(dir.resolve("remote-cache.json"), "1.0.0", t);
        f.fetch(URL);

        t.status = 404;
        RemotePlanFetcher.Outcome o = f.fetch(URL);
        assertEquals(RemotePlanFetcher.Source.CACHE, o.source());
        assertEquals("HTTP status 404", o.failure());
        assertNotNull(o.plan());

        t.status = 200;
        t.fail = new IOException("timeout");
        assertEquals(RemotePlanFetcher.Source.CACHE, f.fetch(URL).source());
        assertEquals(RemotePlanFetcher.Source.NONE, f.fetch("https://other.example/x.json").source());
    }

    @Test
    void oversizeInvalidAndNonUtf8AreRejected() {
        FakeTransport t = new FakeTransport();
        RemotePlanFetcher f = new RemotePlanFetcher(dir.resolve("c.json"), "1", t);

        t.body = new byte[RemotePlanFetcher.MAX_BYTES + 1];
        RemotePlanFetcher.Outcome big = f.fetch(URL);
        assertEquals(RemotePlanFetcher.Source.NONE, big.source());
        assertTrue(big.failure().contains("larger"));

        t.body = "{\"leaving\": 5}".getBytes(StandardCharsets.UTF_8);
        RemotePlanFetcher.Outcome invalid = f.fetch(URL);
        assertEquals(RemotePlanFetcher.Source.NONE, invalid.source());
        assertTrue(!invalid.problems().isEmpty());

        t.body = new byte[] {'{', (byte) 0xC3, '}'};
        assertTrue(f.fetch(URL).failure().contains("UTF-8"));
        assertTrue(!Files.exists(dir.resolve("c.json")), "nothing invalid is ever cached");
    }

    @Test
    void nonHttpsIsNeverRequested() {
        FakeTransport t = new FakeTransport();
        RemotePlanFetcher f = new RemotePlanFetcher(dir.resolve("c.json"), "1", t);
        assertEquals(RemotePlanFetcher.Source.NONE, f.fetch("http://example.com/p.json").source());
        assertTrue(t.calls.isEmpty());
    }

    @Test
    void corruptCacheIsIgnored() throws Exception {
        Files.writeString(dir.resolve("c.json"), "{\"url\":\"" + URL + "\",\"body\":");
        FakeTransport t = new FakeTransport();
        t.status = 500;
        assertEquals(RemotePlanFetcher.Source.NONE,
                new RemotePlanFetcher(dir.resolve("c.json"), "1", t).fetch(URL).source());
    }
}
