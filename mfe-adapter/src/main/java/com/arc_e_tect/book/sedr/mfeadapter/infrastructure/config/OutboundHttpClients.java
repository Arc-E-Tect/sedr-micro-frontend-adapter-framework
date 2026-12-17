package com.arc_e_tect.book.sedr.mfeadapter.infrastructure.config;

import io.netty.channel.ChannelOption;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.http.client.HttpClientSettings;
import org.springframework.boot.http.client.autoconfigure.HttpClientProperties;
import org.springframework.boot.http.client.autoconfigure.service.HttpServiceClientProperties;
import reactor.netty.http.client.HttpClient;

import java.time.Duration;
import java.util.Objects;
import java.util.stream.Stream;

/**
 * Makes the HTTP clients for the services that the MFA calls, each with its timeouts.
 *
 * <p>A client's timeouts are those under {@code spring.http.serviceclient.<service>}, else
 * those for all clients under {@code spring.http.clients}, else 2 seconds to connect and
 * 10 seconds to wait for data.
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

    public OutboundHttpClients(ObjectProvider<HttpClientSettings> allClients,
                               ObjectProvider<HttpServiceClientProperties> serviceClients) {
        this.allClients = allClients.getIfAvailable(HttpClientSettings::defaults);
        this.serviceClients = serviceClients;
    }

    /**
     * @param service the service's name under {@code spring.http.serviceclient}
     * @return a client with the timeouts for this service, which doesn't follow redirects
     */
    public HttpClient client(String service) {
        HttpClientProperties own = serviceClients.stream()
                .map(clients -> clients.get(service)).filter(Objects::nonNull)
                .findFirst().orElseGet(HttpClientProperties::new);
        Duration connect = first(own.getConnectTimeout(), allClients.connectTimeout(), CONNECT_TIMEOUT);
        Duration read = first(own.getReadTimeout(), allClients.readTimeout(), READ_TIMEOUT);
        return HttpClient.create()
                .option(ChannelOption.CONNECT_TIMEOUT_MILLIS, Math.toIntExact(connect.toMillis()))
                .responseTimeout(read);
    }

    private static Duration first(Duration... timeouts) {
        return Stream.of(timeouts).filter(Objects::nonNull).findFirst().orElseThrow();
    }
}
