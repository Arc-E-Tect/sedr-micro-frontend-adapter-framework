package com.arc_e_tect.mfa.framework.infrastructure.headers;

import com.arc_e_tect.mfa.framework.infrastructure.config.MfeAdapterProperties;
import jakarta.servlet.http.HttpServletRequest;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Predicate;

/**
 * Decides which headers cross the MFA: the MFE's request headers on their way to the
 * microservice, and the microservice's response headers on their way to the MFE.
 *
 * <p>Only the headers on an allow-list cross.
 * The default lists hold what an HTTP API needs: content negotiation, conditional requests,
 * ranges and trace context (W3C Trace Context) towards the microservice; the representation's
 * metadata, caching, {@code Location} and {@code Retry-After} back to the MFE.
 * The header named in {@code mfe-adapter.versioning.version-header} is allowed on requests.
 * {@code mfe-adapter.headers.request.allowed} and {@code mfe-adapter.headers.response.allowed}
 * add to the lists.
 *
 * <p>Some headers never cross, whatever the configuration: the MFA's own credentials, such as
 * {@code Cookie}, {@code Authorization} and {@code X-XSRF-TOKEN}; the API Gateway's headers;
 * the client's forwarding headers; {@code Set-Cookie}, which would set a cookie on the MFA's
 * origin; and the hop-by-hop and framing headers (RFC 9110, section 7.6.1).
 * Configuring one of them as allowed stops the MFA from starting.
 * Neither does a header that the message's {@code Connection} names, which its sender meant for
 * one hop only (RFC 9110, section 7.6.1), even when the allow-list holds it.
 *
 * <p>The MFA sets {@code Forwarded} (RFC 7239) itself, from the client's address and the host
 * and scheme of the request.
 * Behind a reverse proxy, Spring's {@code server.forward-headers-strategy} decides which of the
 * proxy's forwarding headers to trust for those values.
 *
 * <p>Header names are case-insensitive (RFC 9110, section 5.1): the maps this policy returns
 * find a header whatever the spelling of its name, and can't be changed.
 */
public class HeaderPolicy {

    static final String REQUEST_PROPERTY = "mfe-adapter.headers.request.allowed";
    static final String RESPONSE_PROPERTY = "mfe-adapter.headers.response.allowed";
    private static final String FORWARDED = "Forwarded";
    private static final String CONNECTION = "Connection";

    private static final List<String> DEFAULT_REQUEST = List.of(
            "Accept", "Accept-Language", "Content-Type", "Content-Language",
            "If-Match", "If-None-Match", "If-Modified-Since", "If-Unmodified-Since", "If-Range", "Range",
            "traceparent", "tracestate");

    private static final List<String> DEFAULT_RESPONSE = List.of(
            "Content-Type", "Content-Language", "Content-Disposition", "Content-Range", "Accept-Ranges",
            "Cache-Control", "ETag", "Last-Modified", "Expires", "Location", "Retry-After", "Vary");

    // Hop-by-hop headers, and the framing headers the outbound message sets itself
    private static final List<String> WIRE = List.of(
            CONNECTION, "Keep-Alive", "Proxy-Connection", "TE", "Trailer", "Transfer-Encoding", "Upgrade",
            "Content-Length");

    // The headers of one connection or one message, which the outbound request sets itself
    private static final List<String> OUTBOUND_WIRE = List.of(
            "Connection", "Keep-Alive", "Proxy-Connection", "TE", "Trailer", "Transfer-Encoding", "Upgrade",
            "Content-Length", "Host");

    private static final List<String> NEVER_REQUEST = List.of(
            "Cookie", "Authorization", "Proxy-Authorization", "X-XSRF-TOKEN", "Host", "X-API-Key",
            "X-API-Key-Validated", "X-API-Key-Scope",
            FORWARDED, "X-Forwarded-For", "X-Forwarded-Host", "X-Forwarded-Proto", "X-Forwarded-Port",
            "X-Forwarded-Prefix", "X-Real-IP");

    private static final List<String> NEVER_RESPONSE = List.of(
            "Set-Cookie", "Set-Cookie2", "Proxy-Authenticate");

    private final Set<String> requestAllowed;
    private final Set<String> responseAllowed;

    /**
     * @param properties the MFA's configuration
     * @throws IllegalStateException when the configuration allows a header that must never cross
     */
    public HeaderPolicy(MfeAdapterProperties properties) {
        Set<String> neverRequest = names(WIRE, NEVER_REQUEST);
        MfeAdapterProperties.ApiGateway gateway = properties.getApiGateway();
        addIfNamed(neverRequest, gateway.getValidatedHeader());
        addIfNamed(neverRequest, gateway.getScopeHeader());
        Set<String> neverResponse = names(WIRE, NEVER_RESPONSE);

        List<String> configuredRequest = Objects.requireNonNullElse(properties.getHeaders().getRequest().getAllowed(), List.of());
        List<String> configuredResponse = Objects.requireNonNullElse(properties.getHeaders().getResponse().getAllowed(), List.of());
        refuseNeverCrossing(REQUEST_PROPERTY, configuredRequest, neverRequest);
        refuseNeverCrossing(RESPONSE_PROPERTY, configuredResponse, neverResponse);

        Set<String> request = names(DEFAULT_REQUEST, configuredRequest);
        addIfNamed(request, properties.getVersioning().getVersionHeader());
        request.removeAll(neverRequest);
        this.requestAllowed = Collections.unmodifiableSet(request);
        this.responseAllowed = Collections.unmodifiableSet(names(DEFAULT_RESPONSE, configuredResponse));
    }

    /**
     * The MFE's request headers that reach the microservice, and the MFA's {@code Forwarded}:
     * those the allow-list holds, but not those that the request's {@code Connection} names.
     *
     * @param request the MFE's request
     * @return the headers by name, case-insensitive and unmodifiable
     */
    public Map<String, List<String>> fromMfe(HttpServletRequest request) {
        Map<String, List<String>> headers = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        Enumeration<String> names = request.getHeaderNames();
        if (names != null) {
            List<String> present = Collections.list(names);
            Set<String> nominated = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
            for (String name : present) {
                if (CONNECTION.equalsIgnoreCase(name)) {
                    addNominated(nominated, Collections.list(request.getHeaders(name)));
                }
            }
            for (String name : present) {
                if (name != null && requestAllowed.contains(name) && !nominated.contains(name)) {
                    headers.computeIfAbsent(name, n -> new ArrayList<>()).addAll(Collections.list(request.getHeaders(name)));
                }
            }
        }
        headers.put(FORWARDED, List.of(forwarded(request)));
        return unmodifiable(headers);
    }

    /**
     * The microservice's response headers that reach the MFE: those the allow-list holds, but
     * not those that the response's {@code Connection} names, under any spelling of its name.
     *
     * @param headers the microservice's response headers
     * @return the headers by name, case-insensitive and unmodifiable
     */
    public Map<String, List<String>> fromMicroservice(Map<String, List<String>> headers) {
        Set<String> nominated = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        if (headers != null) {
            headers.forEach((name, values) -> {
                if (CONNECTION.equalsIgnoreCase(name) && values != null) {
                    addNominated(nominated, values);
                }
            });
        }
        return select(headers, name -> responseAllowed.contains(name) && !nominated.contains(name));
    }

    /**
     * Leaves out the hop-by-hop and framing headers and {@code Host}, which belong to one
     * connection or one message; every other header is passed on.
     * For the request the MFA sends, which the header policy checked when the MFA received it,
     * and which the MFA's own code may have added to.
     *
     * @param headers the headers of the message
     * @return the headers without those of the wire, case-insensitive and unmodifiable
     */
    public static Map<String, List<String>> withoutWireHeaders(Map<String, List<String>> headers) {
        Set<String> wire = names(OUTBOUND_WIRE, List.of());
        return select(headers, name -> !wire.contains(name));
    }

    // -----------------------------------------------------------------
    // Helpers
    // -----------------------------------------------------------------

    private static Map<String, List<String>> select(Map<String, List<String>> headers, Predicate<String> crosses) {
        Map<String, List<String>> selected = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        if (headers != null) {
            headers.forEach((name, values) -> {
                if (name != null && values != null && crosses.test(name)) {
                    selected.computeIfAbsent(name, n -> new ArrayList<>()).addAll(values);
                }
            });
        }
        return unmodifiable(selected);
    }

    // Connection is a comma-separated list of header names; empty elements count for nothing (RFC 9110, section 5.6.1)
    private static void addNominated(Set<String> nominated, List<String> connection) {
        for (String value : connection) {
            for (String name : value.split(",")) {
                addIfNamed(nominated, name);
            }
        }
    }

    private static Map<String, List<String>> unmodifiable(Map<String, List<String>> headers) {
        headers.replaceAll((name, values) -> Collections.unmodifiableList(values));
        return Collections.unmodifiableMap(headers);
    }

    private static Set<String> names(List<String> first, List<String> second) {
        Set<String> names = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        names.addAll(first);
        second.forEach(name -> addIfNamed(names, name));
        return names;
    }

    private static void addIfNamed(Set<String> names, String name) {
        if (name != null && !name.isBlank()) {
            names.add(name.strip());
        }
    }

    private static void refuseNeverCrossing(String property, List<String> configured, Set<String> never) {
        List<String> refused = configured.stream().filter(name -> name != null && never.contains(name.strip())).toList();
        if (!refused.isEmpty()) {
            throw new IllegalStateException(property + " allows " + String.join(", ", refused)
                    + ", which must never cross the MFA: remove it from the list");
        }
    }

    // RFC 7239: for, host and proto of the request the MFA received
    private static String forwarded(HttpServletRequest request) {
        String scheme = request.getScheme();
        int port = request.getServerPort();
        boolean defaultPort = port <= 0
                || ("http".equalsIgnoreCase(scheme) && port == 80)
                || ("https".equalsIgnoreCase(scheme) && port == 443);
        String host = bracketed(request.getServerName()) + (defaultPort ? "" : ":" + port);
        return "for=" + value(bracketed(request.getRemoteAddr()))
                + ";host=" + value(host)
                + ";proto=" + value(scheme);
    }

    // An IPv6 address is written in brackets (RFC 7239, section 6)
    private static String bracketed(String address) {
        if (address != null && address.indexOf(':') >= 0 && !address.startsWith("[")) {
            return "[" + address + "]";
        }
        return address;
    }

    // A token as it is; anything else as a quoted string (RFC 7239, section 4)
    private static String value(String value) {
        if (value == null || value.isEmpty()) {
            return "unknown";
        }
        if (value.chars().allMatch(HeaderPolicy::isTokenCharacter)) {
            return value;
        }
        return "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }

    private static boolean isTokenCharacter(int c) {
        return (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9')
                || "!#$%&'*+-.^_`|~".indexOf(c) != -1;
    }
}
