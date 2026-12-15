package com.arc_e_tect.book.sedr.mfeadapter.domain.spi;

import com.arc_e_tect.book.sedr.mfeadapter.domain.model.ProxiedRequest;

/**
 * SPI for resolving the forwarding URI path for a proxied request.
 *
 * <p>Declare an implementation as a Spring {@code @Bean} to customise how
 * inbound paths are translated before being forwarded to the microservice.
 * If no bean is present, the {@link PassThroughRoutingStrategy} is used as the
 * default (path forwarded unchanged).
 *
 * <p>Three ready-made implementations are provided:
 * <ul>
 *   <li>{@link PassThroughRoutingStrategy} – no path transformation (default)</li>
 *   <li>{@link PrefixStrippingRoutingStrategy} – strips the microservice
 *       context-path prefix before forwarding</li>
 *   <li>{@link PathMappingRoutingStrategy} – replaces path prefixes according
 *       to a static mapping table</li>
 * </ul>
 *
 * @see PassThroughRoutingStrategy
 * @see PrefixStrippingRoutingStrategy
 * @see PathMappingRoutingStrategy
 */
public interface RoutingStrategy {

    /**
     * Resolves the forwarding path (without base URL) for the given request.
     *
     * <p>The path is appended to {@code mfe-adapter.microservice.base-url}, as it is:
     * it must start with a single {@code /}, and keep the percent-encoding of
     * {@link ProxiedRequest#getPath()}. Anything else, such as an absolute URL,
     * a network-path reference ({@code //host/...}) or a relative path, is
     * rejected and the request fails with {@code 500}, so a strategy can never
     * send a request to another host.
     *
     * @param request the proxied request domain object
     * @return the path to use when forwarding to the microservice, starting with
     *         a single {@code /}, never {@code null}
     */
    String resolvePath(ProxiedRequest request);
}
