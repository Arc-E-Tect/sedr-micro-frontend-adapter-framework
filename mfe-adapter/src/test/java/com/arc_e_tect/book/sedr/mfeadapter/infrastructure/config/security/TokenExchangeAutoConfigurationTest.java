package com.arc_e_tect.book.sedr.mfeadapter.infrastructure.config.security;

import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.config.MfeAdapterProperties;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.config.OutboundHttpClients;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.outbound.http.AuthorizationServiceAdapter;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.boot.context.properties.source.InvalidConfigurationPropertyValueException;
import org.springframework.boot.http.client.HttpClientSettings;
import org.springframework.boot.http.client.autoconfigure.service.HttpServiceClientProperties;
import org.springframework.boot.security.oauth2.client.autoconfigure.OAuth2ClientProperties;
import org.springframework.boot.ssl.SslBundle;
import org.springframework.boot.ssl.SslBundles;
import org.springframework.boot.ssl.SslStoreBundle;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.web.reactive.function.client.WebClient;

import java.security.KeyStore;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The client of the token exchange, and with mutual TLS on, the check that both of the Authorization
 * Service's addresses are reached with it.
 */
@DisplayName("TokenExchangeAutoConfiguration, the Authorization Service's client")
class TokenExchangeAutoConfigurationTest {

    private static final String PROVIDER = "spring.security.oauth2.client.provider.authz-service.";

    @Test
    @DisplayName("mutual TLS on, both addresses https and a client certificate → the client")
    void mutualTls() throws Exception {
        assertThat(innerTokenServicePort(true, "https://authz.example.com/token", "https://authz.example.com/keys",
                withClientCertificate())).isInstanceOf(AuthorizationServiceAdapter.class);
    }

    @Test
    @DisplayName("mutual TLS on, a token endpoint without https → refused at startup, naming its property")
    void tokenEndpointWithoutTls() {
        assertThatThrownBy(() -> innerTokenServicePort(true, "http://authz.example.com/token",
                "https://authz.example.com/keys", withClientCertificate()))
                .isInstanceOf(InvalidConfigurationPropertyValueException.class)
                .hasMessageContaining(PROVIDER + "token-uri");
    }

    @Test
    @DisplayName("mutual TLS on, keys without https → refused at startup, naming their property")
    void keysWithoutTls() {
        assertThatThrownBy(() -> innerTokenServicePort(true, "https://authz.example.com/token",
                "http://authz.example.com/keys", withClientCertificate()))
                .isInstanceOf(InvalidConfigurationPropertyValueException.class)
                .hasMessageContaining(PROVIDER + "jwk-set-uri");
    }

    @Test
    @DisplayName("mutual TLS off → no check of the addresses")
    void withoutMutualTls() {
        assertThat(innerTokenServicePort(false, "http://authz.example.com/token", "http://authz.example.com/keys",
                withoutSslBundle())).isInstanceOf(AuthorizationServiceAdapter.class);
    }

    private static Object innerTokenServicePort(boolean mtls, String tokenUri, String jwkSetUri,
                                                OutboundHttpClients httpClients) {
        MfeAdapterProperties mfeAdapter = new MfeAdapterProperties();
        mfeAdapter.getSecurity().getSession().setEnabled(true);
        mfeAdapter.getSecurity().getTokenExchange().setEnabled(true);
        mfeAdapter.getSecurity().getMtls().setEnabled(mtls);

        OAuth2ClientProperties client = new OAuth2ClientProperties();
        OAuth2ClientProperties.Registration exchange = new OAuth2ClientProperties.Registration();
        exchange.setAuthorizationGrantType(AuthorizationGrantType.TOKEN_EXCHANGE.getValue());
        exchange.setClientId("an-mfa");
        // A provider whose name isn't the registration's, as the property names have to show
        exchange.setProvider("authz-service");
        client.getRegistration().put("authz", exchange);
        OAuth2ClientProperties.Provider provider = new OAuth2ClientProperties.Provider();
        provider.setTokenUri(tokenUri);
        provider.setJwkSetUri(jwkSetUri);
        client.getProvider().put("authz-service", provider);

        return new TokenExchangeAutoConfiguration(mfeAdapter)
                .innerTokenServicePort(WebClient.create(), client, mfeAdapter, httpClients);
    }

    private static OutboundHttpClients withoutSslBundle() {
        StaticListableBeanFactory beans = new StaticListableBeanFactory();
        return new OutboundHttpClients(beans.getBeanProvider(HttpClientSettings.class),
                beans.getBeanProvider(HttpServiceClientProperties.class), beans.getBeanProvider(SslBundles.class));
    }

    // The client of the Authorization Service has an SSL bundle with a key store, for its certificate
    private static OutboundHttpClients withClientCertificate() {
        StaticListableBeanFactory beans = new StaticListableBeanFactory();
        return new OutboundHttpClients(beans.getBeanProvider(HttpClientSettings.class),
                beans.getBeanProvider(HttpServiceClientProperties.class), beans.getBeanProvider(SslBundles.class)) {
            @Override
            public SslBundle sslBundle(String service) {
                try {
                    KeyStore keyStore = KeyStore.getInstance("PKCS12");
                    keyStore.load(null, null);
                    return SslBundle.of(SslStoreBundle.of(keyStore, null, null));
                } catch (Exception e) {
                    throw new IllegalStateException(e);
                }
            }
        };
    }
}
