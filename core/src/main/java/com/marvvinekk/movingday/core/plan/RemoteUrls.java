package com.marvvinekk.movingday.core.plan;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;

/** Remote plan URLs are HTTPS only, with a host, no credentials. */
public final class RemoteUrls {
    private RemoteUrls() {
    }

    public static boolean isHttps(String url) {
        try {
            URI uri = new URI(url);
            return uri.getScheme() != null
                    && uri.getScheme().toLowerCase(Locale.ROOT).equals("https")
                    && uri.getHost() != null
                    && !uri.getHost().isEmpty()
                    && uri.getUserInfo() == null;
        } catch (URISyntaxException e) {
            return false;
        }
    }
}
