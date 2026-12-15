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
 *       {@code mfe-adapter.authorization-service.required} is {@code true}.</li>
 *   <li><b>oidcProviderWebClient</b> – plain TLS client used to talk to the OIDC Provider
 *       (the OIDC Provider typically terminates at the load balancer); only when
 *       {@code mfe-adapter.session.required} is {@code true}.</li>
 * </ol>
 *
 * <p>Imported by {@link MfeAdapterAutoConfiguration}.
 */
public class WebClientConfiguration {

    private static final Logger log = LoggerFactory.getLogger(WebClientConfiguration.class);
    private static final String MTLS_JUSTIFICATION =
            "mTLS keystore loading needs keystores; it is tested with issue #22 (F-15, mTLS)";

    private final MfeAdapterProperties mfeAdapterProperties;

    public WebClientConfiguration(MfeAdapterProperties mfeAdapterProperties) {
        this.mfeAdapterProperties = mfeAdapterProperties;
    }

    @Bean("microserviceWebClient")
    @ConditionalOnMissingBean(name = "microserviceWebClient")
    public WebClient microserviceWebClient() {
        HttpClient httpClient = buildHttpClient();
        return WebClient.builder()
                .baseUrl(mfeAdapterProperties.getMicroservice().getBaseUrl())
                .clientConnector(new ReactorClientHttpConnector(httpClient))
                .build();
    }

    @Bean("authorizationServiceWebClient")
    @ConditionalOnMissingBean(name = "authorizationServiceWebClient")
    @ConditionalOnProperty(prefix = "mfe-adapter.authorization-service", name = "required",
            havingValue = "true", matchIfMissing = true)
    public WebClient authorizationServiceWebClient() {
        HttpClient httpClient = buildHttpClient();
        return WebClient.builder()
                .baseUrl(mfeAdapterProperties.getAuthorizationService().getBaseUrl())
                .clientConnector(new ReactorClientHttpConnector(httpClient))
                .build();
    }

    @Bean("oidcProviderWebClient")
    @ConditionalOnMissingBean(name = "oidcProviderWebClient")
    @ConditionalOnProperty(prefix = "mfe-adapter.session", name = "required",
            havingValue = "true", matchIfMissing = true)
    public WebClient oidcProviderWebClient() {
        return WebClient.builder()
                .baseUrl(mfeAdapterProperties.getOidcProvider().getIssuerUri())
                .build();
    }

    // -----------------------------------------------------------------
    // Helpers
    // -----------------------------------------------------------------

    private HttpClient buildHttpClient() {
        MfeAdapterProperties.Mtls mtls = mfeAdapterProperties.getMtls();
        if (!mtls.isEnabled()) {
            log.warn("mTLS is DISABLED – outbound connections will use plain TLS");
        }
        return mtls.isEnabled() ? buildMtlsHttpClient(mtls) : HttpClient.create();
    }

    @ExcludeFromJacocoGeneratedCodeCoverage(justification = MTLS_JUSTIFICATION)
    private HttpClient buildMtlsHttpClient(MfeAdapterProperties.Mtls mtls) {
        try {
            KeyManagerFactory kmf = loadKeyManagerFactory(mtls);
            TrustManagerFactory tmf = loadTrustManagerFactory(mtls);
            SslContext sslContext = SslContextBuilder.forClient()
                    .keyManager(kmf)
                    .trustManager(tmf)
                    .build();
            return HttpClient.create()
                    .secure(SslProvider.builder().sslContext(sslContext).build());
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
