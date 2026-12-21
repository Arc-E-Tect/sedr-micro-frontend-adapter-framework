package com.arc_e_tect.book.sedr.mfeadapter.domain.spi;

import com.arc_e_tect.book.sedr.mfeadapter.domain.model.ProxiedRequest;

import java.util.Comparator;
import java.util.Map;

/**
 * {@link RoutingStrategy} that translates inbound path prefixes to
 * downstream path prefixes using a static mapping table.
 *
 * <p>The longest matching entry in the mapping table wins.  If no entry
 * matches, the original path is forwarded unchanged.
 *
 * <p>Enable via a bean declaration, for example with the mappings from
 * {@code mfe-adapter.routing.path-mappings}:
 * <pre>{@code
 * @Bean
 * public RoutingStrategy routingStrategy(MfeAdapterProperties props) {
 *     return new PathMappingRoutingStrategy(props.getRouting().getPathMappings());
 * }
 * }</pre>
 *
 * <p>Configure path mappings with:
 * <pre>{@code
 * mfe-adapter:
 *   routing:
 *     path-mappings:
 *       "/api/v1": "/api"
 *       "/api/v2": "/v2/api"
 * }</pre>
 */
public class PathMappingRoutingStrategy implements RoutingStrategy {

    private final Map<String, String> mappings;

    /**
     * @param mappings incoming path prefixes, each with the prefix that replaces it; {@code null} maps nothing.
     *                 The strategy keeps a copy.
     */
    public PathMappingRoutingStrategy(Map<String, String> mappings) {
        this.mappings = mappings == null ? Map.of() : Map.copyOf(mappings);
    }

    @Override
    public String resolvePath(ProxiedRequest request) {
        String path = request.getPath();
        return mappings.keySet().stream()
                .filter(path::startsWith)
                .max(Comparator.comparingInt(String::length))
                .map(prefix -> mappings.get(prefix) + path.substring(prefix.length()))
                .orElse(path);
    }
}
