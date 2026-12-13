package com.marvvinekk.movingday.core.remote;

import com.marvvinekk.movingday.core.io.AtomicFiles;
import com.marvvinekk.movingday.core.json.Json;
import com.marvvinekk.movingday.core.json.JsonException;
import com.marvvinekk.movingday.core.plan.LeavingEntry;
import com.marvvinekk.movingday.core.plan.Plan;
import com.marvvinekk.movingday.core.plan.PlanReader;
import com.marvvinekk.movingday.core.plan.Problem;
import com.marvvinekk.movingday.core.plan.RemoteUrls;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * Fetches the opt-in remote plan (SPEC 4.2): plain HTTPS GET, {@code User-Agent: MovingDay/<version>}, no cookies,
 * no identifiers, at most {@value #MAX_BYTES} bytes, {@link #TIMEOUT} per request. A valid response replaces
 * {@code remote-cache.json}; on any failure the cached copy (same URL only) is returned instead.
 * Thread-safe; meant to run on a background thread ({@link RemotePlanService}).
 */
public final class RemotePlanFetcher {
    public static final int MAX_BYTES = 256 * 1024;
    public static final Duration TIMEOUT = Duration.ofSeconds(10);

    /** Abstraction over the HTTP client so tests need no network. */
    public interface Transport {
        /**
         * Performs a GET. Must read at most {@code maxBytes + 1} bytes of the body so oversize responses can be
         * detected without reading them fully.
         */
        Response get(URI uri, String userAgent, Duration timeout, int maxBytes) throws IOException,
                InterruptedException;
    }

    public record Response(int status, byte[] body) {
    }

    public enum Source {
        /** Freshly downloaded and valid. */
        FRESH,
        /** Download failed; the cached copy is used. */
        CACHE,
        /** Nothing usable. */
        NONE
    }

    /** {@code failure} is a short English reason for the op-only log line, null on success. */
    public record Outcome(Source source, Plan plan, List<Problem> problems, String failure, Instant fetchedAt) {
    }

    private final Path cacheFile;
    private final String userAgent;
    private final Transport transport;

    public RemotePlanFetcher(Path cacheFile, String modVersion, Transport transport) {
        this.cacheFile = cacheFile;
        this.userAgent = "MovingDay/" + modVersion;
        this.transport = transport;
    }

    public static Transport httpTransport() {
        return new HttpTransport();
    }

    public Outcome fetch(String url) {
        if (!RemoteUrls.isHttps(url)) {
            return fallback(url, "remote URL is not HTTPS");
        }
        Response response;
        try {
            response = transport.get(URI.create(url), userAgent, TIMEOUT, MAX_BYTES);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return fallback(url, "interrupted");
        } catch (IOException | RuntimeException e) {
            return fallback(url, "request failed: " + e.getClass().getSimpleName() + ": " + e.getMessage());
        }
        if (response.status() != 200) {
            return fallback(url, "HTTP status " + response.status());
        }
        if (response.body().length > MAX_BYTES) {
            return fallback(url, "response larger than " + MAX_BYTES + " bytes");
        }
        String text;
        try {
            text = StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(response.body())).toString();
        } catch (CharacterCodingException e) {
            return fallback(url, "response is not UTF-8");
        }
        PlanReader.Result parsed = PlanReader.read(text, LeavingEntry.REMOTE);
        if (parsed.hasErrors()) {
            Outcome cached = fallback(url, "remote plan is invalid");
            return new Outcome(cached.source(), cached.plan(), parsed.problems(), cached.failure(), cached.fetchedAt());
        }
        Instant now = Instant.now();
        try {
            AtomicFiles.writeString(cacheFile, Json.writePretty(Json.obj(
                    "url", url, "fetchedAt", now.toString(), "body", text)), false);
        } catch (IOException e) {
            // The fresh plan is still used; only the cache could not be refreshed.
            return new Outcome(Source.FRESH, parsed.plan(), parsed.problems(), "cache write failed: " + e.getMessage(), now);
        }
        return new Outcome(Source.FRESH, parsed.plan(), parsed.problems(), null, now);
    }

    /** Reads the cache for this URL (used at startup before the first fetch completes, and on failure). */
    @SuppressWarnings("unchecked")
    public Outcome readCache(String url, String failure) {
        if (!Files.isRegularFile(cacheFile)) {
            return new Outcome(Source.NONE, null, List.of(), failure, null);
        }
        try {
            Object root = Json.parse(Files.readString(cacheFile, StandardCharsets.UTF_8));
            if (!(root instanceof Map)) {
                return new Outcome(Source.NONE, null, List.of(), failure, null);
            }
            Map<String, Object> o = (Map<String, Object>) root;
            if (!url.equals(o.get("url")) || !(o.get("body") instanceof String)) {
                return new Outcome(Source.NONE, null, List.of(), failure, null);
            }
            PlanReader.Result parsed = PlanReader.read((String) o.get("body"), LeavingEntry.REMOTE);
            if (parsed.hasErrors()) {
                return new Outcome(Source.NONE, null, parsed.problems(), failure, null);
            }
            Instant at = null;
            if (o.get("fetchedAt") instanceof String) {
                try {
                    at = Instant.parse((String) o.get("fetchedAt"));
                } catch (RuntimeException ignored) {
                    at = null;
                }
            }
            return new Outcome(Source.CACHE, parsed.plan(), parsed.problems(), failure, at);
        } catch (IOException | JsonException e) {
            return new Outcome(Source.NONE, null, List.of(), failure, null);
        }
    }

    private Outcome fallback(String url, String failure) {
        return readCache(url, failure);
    }

    /** java.net.http client: HTTPS, no cookies, redirects only to HTTPS. */
    static final class HttpTransport implements Transport {
        private final HttpClient client = HttpClient.newBuilder()
                .connectTimeout(TIMEOUT)
                .followRedirects(HttpClient.Redirect.NORMAL)
                .version(HttpClient.Version.HTTP_1_1)
                .build();

        @Override
        public Response get(URI uri, String userAgent, Duration timeout, int maxBytes)
                throws IOException, InterruptedException {
            HttpRequest request = HttpRequest.newBuilder(uri)
                    .timeout(timeout)
                    .header("User-Agent", userAgent)
                    .header("Accept", "application/json")
                    .GET()
                    .build();
            HttpResponse<InputStream> response = client.send(request, HttpResponse.BodyHandlers.ofInputStream());
            if (!"https".equalsIgnoreCase(response.uri().getScheme())) {
                response.body().close();
                throw new IOException("redirected to a non-HTTPS URL");
            }
            try (InputStream in = response.body()) {
                byte[] body = in.readNBytes(maxBytes + 1);
                return new Response(response.statusCode(), body);
            }
        }
    }
}
