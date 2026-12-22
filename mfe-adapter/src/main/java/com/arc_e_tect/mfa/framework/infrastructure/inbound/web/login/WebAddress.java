package com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web.login;

import org.springframework.http.server.PathContainer;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * A page a browser can be sent to: a path on the current site, or an absolute
 * {@code http} or {@code https} address.
 *
 * <p>Parsing is strict on purpose, because browsers are lenient: an address that a
 * browser could read as another one ({@code //host}, a backslash, a line break, user
 * information, dot segments, or a doubly encoded path) isn't one.
 *
 * @param origin scheme, host and port, the port always present; empty for a path on the current site
 * @param path   the path as written, {@code /} when the address has none
 */
public record WebAddress(String origin, String path) {

    private static final Pattern AMBIGUOUS_PATH =
            Pattern.compile("^//|(^|/)\\.{1,2}(/|$)|%(2e|2f|5c|25)", Pattern.CASE_INSENSITIVE);

    /**
     * @param address the address as written
     * @return its parts; empty when it isn't a path or an http(s) address, or when it is ambiguous
     */
    public static Optional<WebAddress> parse(String address) {
        try {
            URI uri = new URI(address);
            Optional<String> origin = address.startsWith("/") ? Optional.of("") : origin(uri);
            return origin
                    .map(value -> new WebAddress(value, pathOf(uri)))
                    .filter(parsed -> !address.startsWith("//") && !AMBIGUOUS_PATH.matcher(parsed.path()).find());
        } catch (URISyntaxException e) {
            return Optional.empty();
        }
    }

    public boolean isAbsolute() {
        return !origin.isEmpty();
    }

    PathContainer pathContainer() {
        return PathContainer.parsePath(path);
    }

    private static Optional<String> origin(URI uri) {
        String scheme = String.valueOf(uri.getScheme()).toLowerCase(Locale.ROOT);
        boolean secure = "https".equals(scheme);
        if (!(secure || "http".equals(scheme)) || uri.getHost() == null || uri.getRawUserInfo() != null) {
            return Optional.empty();
        }
        int defaultPort = secure ? 443 : 80;
        int port = uri.getPort() == -1 ? defaultPort : uri.getPort();
        return Optional.of(scheme + "://" + uri.getHost().toLowerCase(Locale.ROOT) + ":" + port);
    }

    private static String pathOf(URI uri) {
        return uri.getRawPath().isEmpty() ? "/" : uri.getRawPath();
    }
}
