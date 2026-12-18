package com.arc_e_tect.book.sedr.mfeadapter.infrastructure.config;

import org.springframework.context.annotation.Bean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.client.reactive.ReactorClientHttpConnector;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.netty.http.client.HttpClient;


/**
 * {@link WebClient} beans for outbound HTTP calls from the MFA.
 *
 * <p>Three clients are configured; each steps aside for a {@code WebClient} bean
 * of the same name that the application defines itself:
 * <ol>
 *   <li><b>microserviceWebClient</b> – forwards requests to the associated microservice.</li>
 *   <li><b>authorizationServiceWebClient</b> – calls the Authorization Service for the
 *       token exchange; only when {@code mfe-adapter.security.token-exchange.enabled} is
 *       {@code true}.</li>
 *   <li><b>oidcProviderWebClient</b> – revokes a user token at the OIDC Provider; only when
 *       {@code mfe-adapter.security.login.enabled} is {@code true}.</li>
 * </ol>
 *
 * <p>Each client has the timeouts and the SSL bundle that {@link OutboundHttpClients} gives its
 * service: with a bundle that has a client certificate, the connection uses mutual TLS.
 * With {@code mfe-adapter.security.mtls.enabled=true} the application starts only when the
 * connection to the microservice does; see {@link MutualTls}.
 *
 * <p>Imported by {@link MfeAdapterAutoConfiguration}.
 */
public class WebClientConfiguration {

    private final MfeAdapterProperties mfeAdapterProperties;
    private final OutboundHttpClients httpClients;

    public WebClientConfiguration(MfeAdapterProperties mfeAdapterProperties, OutboundHttpClients httpClients) {
        this.httpClients = httpClients;
        this.mfeAdapterProperties = mfeAdapterProperties;
    }

    @Bean("microserviceWebClient")
    @ConditionalOnMissingBean(name = "microserviceWebClient")
    public WebClient microserviceWebClient() {
        HttpClient httpClient = buildHttpClient(OutboundHttpClients.MICROSERVICE);
        return WebClient.builder()
                .baseUrl(mfeAdapterProperties.getMicroservice().getBaseUrl())
                .clientConnector(new ReactorClientHttpConnector(httpClient))
                .build();
    }

    @Bean("authorizationServiceWebClient")
    @ConditionalOnMissingBean(name = "authorizationServiceWebClient")
    @ConditionalOnProperty(prefix = "mfe-adapter.security.token-exchange", name = "enabled",
            havingValue = "true")
    public WebClient authorizationServiceWebClient() {
        HttpClient httpClient = buildHttpClient(OutboundHttpClients.AUTHORIZATION_SERVICE);
        return WebClient.builder()
                .clientConnector(new ReactorClientHttpConnector(httpClient))
                .build();
    }

    @Bean("oidcProviderWebClient")
    @ConditionalOnMissingBean(name = "oidcProviderWebClient")
    @ConditionalOnProperty(prefix = "mfe-adapter.security.login", name = "enabled",
            havingValue = "true")
    public WebClient oidcProviderWebClient() {
        return WebClient.builder()
                .clientConnector(new ReactorClientHttpConnector(
                        httpClients.client(OutboundHttpClients.OIDC_PROVIDER)))
                .build();
    }

    // With mutual TLS on, the MFA starts only when the connection to the microservice uses it
    private HttpClient buildHttpClient(String service) {
        if (service.equals(OutboundHttpClients.MICROSERVICE)
                && mfeAdapterProperties.getSecurity().getMtls().isEnabled()) {
            MutualTls.require(service, "mfe-adapter.microservice.base-url",
                    mfeAdapterProperties.getMicroservice().getBaseUrl(), httpClients);
        }
        return httpClients.client(service);
    }
}
