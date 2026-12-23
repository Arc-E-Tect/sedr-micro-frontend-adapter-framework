package com.arc_e_tect.mfa.framework.infrastructure.config.security;

import com.arc_e_tect.mfa.framework.domain.model.UserToken;
import com.arc_e_tect.mfa.framework.domain.port.outbound.InnerTokenServicePort;
import com.arc_e_tect.mfa.framework.infrastructure.config.MfeAdapterProperties;
import com.arc_e_tect.mfa.framework.infrastructure.config.OutboundHttpClients;
import com.arc_e_tect.mfa.framework.infrastructure.outbound.http.AuthorizationServiceAdapter;
import com.github.tomakehurst.wiremock.WireMockServer;
import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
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
import java.time.Instant;
import java.util.Date;
import java.util.List;

import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The client of the token exchange, and with mutual TLS on, the check that both of the Authorization
 * Service's addresses are reached with it; and the settings that the check of the inner token needs (#174).
 */
@DisplayName("TokenExchangeAutoConfiguration, the Authorization Service's client")
class TokenExchangeAutoConfigurationTest {

    private static final String PROVIDER = "spring.security.oauth2.client.provider.authz-service.";
    private static final String AUTHORIZATION_SERVICE = "mfe-adapter.authorization-service.";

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

    @Test
    @DisplayName("without the issuer that the inner token must name → refused at startup, naming its property")
    void withoutIssuer() {
        MfeAdapterProperties mfeAdapter = tokenExchange(false);
        mfeAdapter.getAuthorizationService().setIssuer(null);

        assertThatThrownBy(() -> innerTokenServicePort(mfeAdapter, "http://authz.example.com/token",
                "http://authz.example.com/keys", withoutSslBundle()))
                .isInstanceOf(InvalidConfigurationPropertyValueException.class)
                .hasMessageContaining(AUTHORIZATION_SERVICE + "issuer");
    }

    @Test
    @DisplayName("with a blank issuer → refused at startup, naming its property")
    void blankIssuer() {
        MfeAdapterProperties mfeAdapter = tokenExchange(false);
        mfeAdapter.getAuthorizationService().setIssuer(" ");

        assertThatThrownBy(() -> innerTokenServicePort(mfeAdapter, "http://authz.example.com/token",
                "http://authz.example.com/keys", withoutSslBundle()))
                .isInstanceOf(InvalidConfigurationPropertyValueException.class)
                .hasMessageContaining(AUTHORIZATION_SERVICE + "issuer");
    }

    @Test
    @DisplayName("without the audience that the inner token must be for → refused at startup, naming its property")
    void withoutAudience() {
        MfeAdapterProperties mfeAdapter = tokenExchange(false);
        mfeAdapter.getAuthorizationService().setAudience(null);

        assertThatThrownBy(() -> innerTokenServicePort(mfeAdapter, "http://authz.example.com/token",
                "http://authz.example.com/keys", withoutSslBundle()))
                .isInstanceOf(InvalidConfigurationPropertyValueException.class)
                .hasMessageContaining(AUTHORIZATION_SERVICE + "audience");
    }

    @Test
    @DisplayName("with a blank audience → refused at startup, naming its property")
    void blankAudience() {
        MfeAdapterProperties mfeAdapter = tokenExchange(false);
        mfeAdapter.getAuthorizationService().setAudience(" ");

        assertThatThrownBy(() -> innerTokenServicePort(mfeAdapter, "http://authz.example.com/token",
                "http://authz.example.com/keys", withoutSslBundle()))
                .isInstanceOf(InvalidConfigurationPropertyValueException.class)
                .hasMessageContaining(AUTHORIZATION_SERVICE + "audience");
    }

    @Test
    @DisplayName("without a token type that may pass → refused at startup, naming its property")
    void withoutTokenTypes() {
        MfeAdapterProperties mfeAdapter = tokenExchange(false);
        mfeAdapter.getAuthorizationService().setTokenTypes(List.of());

        assertThatThrownBy(() -> innerTokenServicePort(mfeAdapter, "http://authz.example.com/token",
                "http://authz.example.com/keys", withoutSslBundle()))
                .isInstanceOf(InvalidConfigurationPropertyValueException.class)
                .hasMessageContaining(AUTHORIZATION_SERVICE + "token-types");
    }

    @Test
    @DisplayName("with a blank token type among them → refused at startup, naming their property")
    void blankTokenType() {
        MfeAdapterProperties mfeAdapter = tokenExchange(false);
        mfeAdapter.getAuthorizationService().setTokenTypes(List.of("at+jwt", " "));

        assertThatThrownBy(() -> innerTokenServicePort(mfeAdapter, "http://authz.example.com/token",
                "http://authz.example.com/keys", withoutSslBundle()))
                .isInstanceOf(InvalidConfigurationPropertyValueException.class)
                .hasMessageContaining(AUTHORIZATION_SERVICE + "token-types");
    }

    @Test
    @DisplayName("the configured token types reach the check of the inner token: a JWT passes when JWT is configured")
    void configuredTokenTypesReachTheCheck() throws Exception {
        WireMockServer authorizationService = new WireMockServer(wireMockConfig().dynamicPort());
        authorizationService.start();
        try {
            RSAKey key = new RSAKeyGenerator(2048).keyID("key-1").generate();
            authorizationService.stubFor(get("/keys").willReturn(okJson(new JWKSet(key.toPublicJWK()).toString())));
            authorizationService.stubFor(post("/token").willReturn(okJson("""
                    {"access_token":"%s","token_type":"Bearer","expires_in":300,
                     "issued_token_type":"urn:ietf:params:oauth:token-type:access_token"}"""
                    .formatted(jwtTyped(key)))));
            MfeAdapterProperties mfeAdapter = tokenExchange(false);
            mfeAdapter.getAuthorizationService().setTokenTypes(List.of("JWT"));

            InnerTokenServicePort port = (InnerTokenServicePort) innerTokenServicePort(mfeAdapter,
                    authorizationService.baseUrl() + "/token", authorizationService.baseUrl() + "/keys", withoutSslBundle());

            assertThat(port.swapForInnerToken(new UserToken("user-1", Instant.now().plusSeconds(600), "jdoe")).claims())
                    .containsEntry("sub", "jdoe");
        } finally {
            authorizationService.stop();
        }
    }

    // An inner token of the type JWT, from the configured issuer and for the configured audience
    private static String jwtTyped(RSAKey key) throws Exception {
        SignedJWT jwt = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(key.getKeyID())
                .type(JOSEObjectType.JWT).build(), new JWTClaimsSet.Builder()
                .issuer("https://authz.example.com")
                .audience("microservice")
                .subject("jdoe")
                .expirationTime(Date.from(Instant.now().plusSeconds(300)))
                .build());
        jwt.sign(new RSASSASigner(key));
        return jwt.serialize();
    }

    @Test
    @DisplayName("only the type of an access token (RFC 9068) passes by default")
    void accessTokensOnlyByDefault() {
        assertThat(new MfeAdapterProperties().getAuthorizationService().getTokenTypes()).containsExactly("at+jwt");
    }

    private static Object innerTokenServicePort(boolean mtls, String tokenUri, String jwkSetUri,
                                                OutboundHttpClients httpClients) {
        return innerTokenServicePort(tokenExchange(mtls), tokenUri, jwkSetUri, httpClients);
    }

    private static MfeAdapterProperties tokenExchange(boolean mtls) {
        MfeAdapterProperties mfeAdapter = new MfeAdapterProperties();
        mfeAdapter.getSecurity().getSession().setEnabled(true);
        mfeAdapter.getSecurity().getTokenExchange().setEnabled(true);
        mfeAdapter.getSecurity().getMtls().setEnabled(mtls);
        mfeAdapter.getAuthorizationService().setIssuer("https://authz.example.com");
        mfeAdapter.getAuthorizationService().setAudience("microservice");
        return mfeAdapter;
    }

    private static Object innerTokenServicePort(MfeAdapterProperties mfeAdapter, String tokenUri, String jwkSetUri,
                                                OutboundHttpClients httpClients) {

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
