package com.arc_e_tect.mfa.framework.infrastructure.config;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.http.client.HttpClientSettings;
import org.springframework.boot.http.client.HttpRedirects;
import org.springframework.boot.http.client.ReactorHttpClientBuilder;
import org.springframework.boot.http.client.autoconfigure.HttpClientProperties;
import org.springframework.boot.http.client.autoconfigure.service.HttpServiceClientProperties;
import org.springframework.boot.ssl.SslBundle;
import org.springframework.boot.ssl.SslBundles;
import org.springframework.util.StringUtils;
import reactor.netty.http.client.HttpClient;

import java.time.Duration;
import java.util.Objects;
import java.util.stream.Stream;

/**
 * Makes the HTTP clients for the services that the MFA calls, each with its timeouts and its
 * SSL bundle.
 *
 * <p>A client's settings are those under {@code spring.http.serviceclient.<service>}, else
 * those for all clients under {@code spring.http.clients}.
 * Without them, a client has 2 seconds to connect and 10 seconds to wait for data, and the
 * JVM's trust store.
 */
public class OutboundHttpClients {

    /** The service names under {@code spring.http.serviceclient}. */
    public static final String MICROSERVICE = "microservice";
    public static final String AUTHORIZATION_SERVICE = "authorization-service";
    public static final String OIDC_PROVIDER = "oidc-provider";

    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(2);
    private static final Duration READ_TIMEOUT = Duration.ofSeconds(10);

    private final HttpClientSettings allClients;
    private final ObjectProvider<HttpServiceClientProperties> serviceClients;
    private final ObjectProvider<SslBundles> sslBundles;

    public OutboundHttpClients(ObjectProvider<HttpClientSettings> allClients,
                               ObjectProvider<HttpServiceClientProperties> serviceClients,
                               ObjectProvider<SslBundles> sslBundles) {
        this.allClients = allClients.getIfAvailable(HttpClientSettings::defaults);
        this.serviceClients = serviceClients;
        this.sslBundles = sslBundles;
    }

    /**
     * @param service the service's name under {@code spring.http.serviceclient}
     * @return a client with the timeouts and the SSL bundle for this service, which doesn't follow redirects
     * @throws org.springframework.boot.ssl.NoSuchSslBundleException when the service names a bundle that isn't configured
     */
    public HttpClient client(String service) {
        HttpClientProperties own = own(service);
        Duration connect = first(own.getConnectTimeout(), allClients.connectTimeout(), CONNECT_TIMEOUT);
        Duration read = first(own.getReadTimeout(), allClients.readTimeout(), READ_TIMEOUT);
        return new ReactorHttpClientBuilder()
                .build(HttpClientSettings.defaults()
                        .withRedirects(HttpRedirects.DONT_FOLLOW)
                        .withTimeouts(connect, read)
                        .withSslBundle(sslBundle(service)));
    }

    /**
     * @param service the service's name under {@code spring.http.serviceclient}
     * @return the service's SSL bundle, else the one for all clients; {@code null} when there is none
     * @throws org.springframework.boot.ssl.NoSuchSslBundleException when the service names a bundle that isn't configured
     */
    public SslBundle sslBundle(String service) {
        String name = own(service).getSsl().getBundle();
        return StringUtils.hasText(name) ? sslBundles.getObject().getBundle(name) : allClients.sslBundle();
    }

    private HttpClientProperties own(String service) {
        return serviceClients.stream()
                .map(clients -> clients.get(service)).filter(Objects::nonNull)
                .findFirst().orElseGet(HttpClientProperties::new);
    }

    private static Duration first(Duration... timeouts) {
        return Stream.of(timeouts).filter(Objects::nonNull).findFirst().orElseThrow();
    }
}
