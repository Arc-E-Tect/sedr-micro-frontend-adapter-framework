package com.arc_e_tect.book.sedr.mfeadapter.infrastructure.config;

import io.netty.handler.ssl.SslContext;
import io.netty.handler.ssl.SslContextBuilder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import com.arc_e_tect.sedr.utils.jacoco.marker.ExcludeFromJacocoGeneratedCodeCoverage;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.client.reactive.ReactorClientHttpConnector;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.netty.http.client.HttpClient;
import reactor.netty.tcp.SslProvider;

import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.TrustManagerFactory;
import java.io.InputStream;
import java.security.KeyStore;

/**
 * {@link WebClient} beans for outbound HTTP calls from the MFA.
 *
 * <p>Three clients are configured; each steps aside for a {@code WebClient} bean
 * of the same name that the application defines itself:
 * <ol>
 *   <li><b>microserviceWebClient</b> – mTLS-enabled client used to forward
 *       requests to the associated microservice.</li>
 *   <li><b>authorizationServiceWebClient</b> – mTLS-enabled client used to call
 *       the Authorization Service for inner-token exchange; only when
 *       {@code mfe-adapter.security.token-exchange.enabled} is {@code true}.</li>
 *   <li><b>oidcProviderWebClient</b> – plain TLS client used to revoke a user token
 *       at the OIDC Provider; only when
 *       {@code mfe-adapter.security.login.enabled} is {@code true}.</li>
 * </ol>
 *
 * <p>Each client has the timeouts that {@link OutboundHttpClients} gives its service.
 *
 * <p>Imported by {@link MfeAdapterAutoConfiguration}.
 */
public class WebClientConfiguration {

    private static final Logger log = LoggerFactory.getLogger(WebClientConfiguration.class);
    private static final String MTLS_JUSTIFICATION =
            "mTLS keystore loading needs keystores; it is tested with issue #22 (F-15, mTLS)";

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

    // -----------------------------------------------------------------
    // Helpers
    // -----------------------------------------------------------------

    private HttpClient buildHttpClient(String service) {
        HttpClient client = httpClients.client(service);
        boolean mtlsEnabled = mfeAdapterProperties.getSecurity().getMtls().isEnabled();
        if (!mtlsEnabled) {
            log.warn("mTLS is DISABLED – outbound connections will use plain TLS");
        }
        return mtlsEnabled ? withMtls(client, mfeAdapterProperties.getMtls()) : client;
    }

    @ExcludeFromJacocoGeneratedCodeCoverage(justification = MTLS_JUSTIFICATION)
    private HttpClient withMtls(HttpClient client, MfeAdapterProperties.Mtls mtls) {
        try {
            KeyManagerFactory kmf = loadKeyManagerFactory(mtls);
            TrustManagerFactory tmf = loadTrustManagerFactory(mtls);
            SslContext sslContext = SslContextBuilder.forClient()
                    .keyManager(kmf)
                    .trustManager(tmf)
                    .build();
            return client.secure(SslProvider.builder().sslContext(sslContext).build());
        } catch (Exception e) {
            throw new IllegalStateException("Failed to configure mTLS for outbound WebClient", e);
        }
    }

    @ExcludeFromJacocoGeneratedCodeCoverage(justification = MTLS_JUSTIFICATION)
    private KeyManagerFactory loadKeyManagerFactory(MfeAdapterProperties.Mtls mtls) throws Exception {
        KeyStore ks = KeyStore.getInstance(mtls.getKeyStoreType());
        try (InputStream is = getClass().getClassLoader()
                .getResourceAsStream(stripClasspath(mtls.getKeyStore()))) {
            ks.load(is, mtls.getKeyStorePassword().toCharArray());
        }
        KeyManagerFactory kmf = KeyManagerFactory.getInstance(
                KeyManagerFactory.getDefaultAlgorithm());
        kmf.init(ks, mtls.getKeyStorePassword().toCharArray());
        return kmf;
    }

    @ExcludeFromJacocoGeneratedCodeCoverage(justification = MTLS_JUSTIFICATION)
    private TrustManagerFactory loadTrustManagerFactory(MfeAdapterProperties.Mtls mtls) throws Exception {
        KeyStore ts = KeyStore.getInstance(mtls.getTrustStoreType());
        try (InputStream is = getClass().getClassLoader()
                .getResourceAsStream(stripClasspath(mtls.getTrustStore()))) {
            ts.load(is, mtls.getTrustStorePassword().toCharArray());
        }
        TrustManagerFactory tmf = TrustManagerFactory.getInstance(
                TrustManagerFactory.getDefaultAlgorithm());
        tmf.init(ts);
        return tmf;
    }

    @ExcludeFromJacocoGeneratedCodeCoverage(justification = MTLS_JUSTIFICATION)
    private String stripClasspath(String location) {
        return location != null && location.startsWith("classpath:")
                ? location.substring("classpath:".length())
                : location;
    }
}
