package com.arc_e_tect.mfa.framework.infrastructure.inbound.web.strategy;

import com.arc_e_tect.mfa.framework.infrastructure.config.MfeAdapterProperties;
import com.arc_e_tect.mfa.framework.infrastructure.inbound.web.RequestPaths;
import jakarta.servlet.http.HttpServletRequest;

import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * {@link VersionExtractionStrategy} that reads the API version, and the frontend channel
 * if there is one, from the start of the request path.
 *
 * <p>Recognised formats:
 * <ul>
 *   <li>{@code /v{n}/...} – version only; {@code /v1/customers} yields version {@code "1"}
 *       and path {@code /customers}</li>
 *   <li>{@code /v{n}/{channel}/...} – version and channel; {@code /v2/web/customers} yields
 *       version {@code "2"}, channel {@code "web"} and path {@code /customers}</li>
 * </ul>
 *
 * <p>Only a configured name is a channel, and only directly after the version.
 * Every other segment belongs to the resource and stays in the path.
 * The names are compared exactly, upper and lower case included:
 * <pre>{@code
 * mfe-adapter:
 *   versioning:
 *     channels: [web, mobile, agentic]   # none by default
 * }</pre>
 *
 * <p>Enable via a bean declaration:
 * <pre>{@code
 * @Bean
 * public VersionExtractionStrategy versionExtractionStrategy(MfeAdapterProperties props) {
 *     return new PathVersionExtractionStrategy(props);
 * }
 * }</pre>
 */
public class PathVersionExtractionStrategy implements VersionExtractionStrategy {

    // The version, the segment after it, and the rest of the path
    private static final Pattern VERSIONED_PATH = Pattern.compile("^/v(\\d+)(?:/([^/]*)(/.*)?)?$");

    private final MfeAdapterProperties mfeAdapterProperties;

    public PathVersionExtractionStrategy(MfeAdapterProperties mfeAdapterProperties) {
        this.mfeAdapterProperties = mfeAdapterProperties;
    }

    @Override
    public VersionedPath extract(HttpServletRequest request) {
        Matcher path = VERSIONED_PATH.matcher(RequestPaths.pathWithinApplication(request));
        if (!path.matches()) {
            return null;
        }
        String version = path.group(1);
        String segment = Objects.requireNonNullElse(path.group(2), "");
        String rest = path.group(3);
        if (mfeAdapterProperties.getVersioning().getChannels().contains(segment)) {
            return new VersionedPath(version, Objects.requireNonNullElse(rest, "/"), segment);
        }
        return new VersionedPath(version, "/" + segment + Objects.requireNonNullElse(rest, ""));
    }
}
