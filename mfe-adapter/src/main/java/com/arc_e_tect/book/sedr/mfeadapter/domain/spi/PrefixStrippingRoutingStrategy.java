package com.arc_e_tect.book.sedr.mfeadapter.domain.spi;

import com.arc_e_tect.book.sedr.mfeadapter.domain.model.ProxiedRequest;

/**
 * {@link RoutingStrategy} that strips a context-path prefix from the forwarded path.
 *
 * <p>For example, if the MFA is mounted at {@code /api} and the microservice
 * root is {@code /}, a request for {@code /api/customers} will be forwarded
 * as {@code /customers}.
 *
 * <p>Enable via a bean declaration, for example with the prefix from
 * {@code mfe-adapter.microservice.context-path}:
 * <pre>{@code
 * @Bean
 * public RoutingStrategy routingStrategy(MfeAdapterProperties props) {
 *     return new PrefixStrippingRoutingStrategy(props.getMicroservice().getContextPath());
 * }
 * }</pre>
 */
public class PrefixStrippingRoutingStrategy implements RoutingStrategy {

    private final String contextPath;

    /**
     * @param contextPath the prefix to strip; {@code null} or blank strips nothing
     */
    public PrefixStrippingRoutingStrategy(String contextPath) {
        this.contextPath = contextPath;
    }

    @Override
    public String resolvePath(ProxiedRequest request) {
        String path = request.getPath();
        if (contextPath != null && !contextPath.isBlank() && path.startsWith(contextPath)) {
            String stripped = path.substring(contextPath.length());
            return stripped.isEmpty() ? "/" : stripped;
        }
        return path;
    }
}
