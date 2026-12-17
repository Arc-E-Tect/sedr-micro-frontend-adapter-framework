package com.arc_e_tect.book.sedr.mfeadapter.infrastructure.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Supplements existing coverage for MfeAdapterProperties inner-class
 * setters and getters that are not exercised by other tests.
 */
@DisplayName("MfeAdapterProperties – supplemental coverage")
class MfeAdapterPropertiesSupplementTest {

    // -----------------------------------------------------------------
    // ApiGateway
    // -----------------------------------------------------------------

    @Test
    @DisplayName("ApiGateway – no trusted gateway subject by default; the list can be set")
    void apiGateway_trustedSubjects() {
        MfeAdapterProperties.ApiGateway apiGateway = new MfeAdapterProperties.ApiGateway();
        assertThat(apiGateway.getTrustedSubjects()).isEmpty();

        apiGateway.setTrustedSubjects(java.util.List.of("api-gateway", "api-gateway-2"));

        assertThat(apiGateway.getTrustedSubjects()).containsExactly("api-gateway", "api-gateway-2");
    }

    // -----------------------------------------------------------------
    // Security capabilities
    // -----------------------------------------------------------------

    @Test
    @DisplayName("Security – every capability is off by default")
    void security_everyCapabilityOffByDefault() {
        MfeAdapterProperties.Security security = new MfeAdapterProperties().getSecurity();

        assertThat(security.getLogin().isEnabled()).isFalse();
        assertThat(security.getSession().isEnabled()).isFalse();
        assertThat(security.getTokenExchange().isEnabled()).isFalse();
        assertThat(security.getTokenRelay().isEnabled()).isFalse();
        assertThat(security.getGatewayTrust().isEnabled()).isFalse();
        assertThat(security.getMtls().isEnabled()).isFalse();
    }

    @Test
    @DisplayName("Security – every capability can be switched on")
    void security_everyCapabilityCanBeSwitchedOn() {
        MfeAdapterProperties.Security security = new MfeAdapterProperties.Security();
        security.setLogin(enabled());
        security.setSession(enabled());
        security.setTokenExchange(enabled());
        MfeAdapterProperties.TokenRelay tokenRelay = new MfeAdapterProperties.TokenRelay();
        tokenRelay.setEnabled(true);
        security.setTokenRelay(tokenRelay);
        security.setGatewayTrust(enabled());
        security.setMtls(enabled());

        assertThat(security.getLogin().isEnabled()).isTrue();
        assertThat(security.getSession().isEnabled()).isTrue();
        assertThat(security.getTokenExchange().isEnabled()).isTrue();
        assertThat(security.getTokenRelay().isEnabled()).isTrue();
        assertThat(security.getGatewayTrust().isEnabled()).isTrue();
        assertThat(security.getMtls().isEnabled()).isTrue();
    }

    @Test
    @DisplayName("Token relay – the inner token by default, and the user token when asked for")
    void tokenRelay_token() {
        MfeAdapterProperties.TokenRelay tokenRelay = new MfeAdapterProperties.TokenRelay();
        assertThat(tokenRelay.getToken()).isEqualTo(MfeAdapterProperties.TokenRelay.Token.INNER);

        tokenRelay.setToken(MfeAdapterProperties.TokenRelay.Token.USER);
        assertThat(tokenRelay.getToken()).isEqualTo(MfeAdapterProperties.TokenRelay.Token.USER);
    }

    private static MfeAdapterProperties.Capability enabled() {
        MfeAdapterProperties.Capability capability = new MfeAdapterProperties.Capability();
        capability.setEnabled(true);
        return capability;
    }

    @Test
    @DisplayName("Session – the maximum lifetime defaults to 8 hours and can be set")
    void session_maxLifetime() {
        MfeAdapterProperties.Session session = new MfeAdapterProperties.Session();
        assertThat(session.getMaxLifetime()).isEqualTo(Duration.ofHours(8));
        session.setMaxLifetime(Duration.ofHours(1));
        assertThat(session.getMaxLifetime()).isEqualTo(Duration.ofHours(1));
    }

    @Test
    @DisplayName("ApiGateway – scope header defaults to X-API-Key-Scope and can be set")
    void apiGateway_scopeHeader() {
        MfeAdapterProperties.ApiGateway apiGateway = new MfeAdapterProperties.ApiGateway();
        assertThat(apiGateway.getScopeHeader()).isEqualTo("X-API-Key-Scope");
        apiGateway.setScopeHeader("X-Scope");
        assertThat(apiGateway.getScopeHeader()).isEqualTo("X-Scope");
    }

    // -----------------------------------------------------------------
    // Login
    // -----------------------------------------------------------------

    @Test
    @DisplayName("Login – the user goes to / after the login by default, and no other page is allowed; both can be set")
    void login_redirectUris() {
        MfeAdapterProperties.Login login = new MfeAdapterProperties.Login();
        assertThat(login.getDefaultRedirectUri()).isEqualTo("/");
        assertThat(login.getAllowedRedirectUris()).isEmpty();

        login.setDefaultRedirectUri("/persons");
        login.setAllowedRedirectUris(java.util.List.of("/persons/**"));

        assertThat(login.getDefaultRedirectUri()).isEqualTo("/persons");
        assertThat(login.getAllowedRedirectUris()).containsExactly("/persons/**");
    }

    // -----------------------------------------------------------------
    // AuthorizationService
    // -----------------------------------------------------------------

    @Test
    @DisplayName("AuthorizationService – all fields can be set and retrieved")
    void authorizationService_settersGetters() {
        MfeAdapterProperties.AuthorizationService auth = new MfeAdapterProperties.AuthorizationService();
        assertThat(auth.getAudience()).as("optional").isNull();
        auth.setAudience("family-ties");

        assertThat(auth.getAudience()).isEqualTo("family-ties");
    }

    // -----------------------------------------------------------------
    // Microservice
    // -----------------------------------------------------------------

    @Test
    @DisplayName("Microservice – setters and getters round-trip")
    void microservice_settersGetters() {
        MfeAdapterProperties.Microservice ms = new MfeAdapterProperties.Microservice();
        ms.setBaseUrl("http://localhost:8081");
        ms.setContextPath("/v1");

        assertThat(ms.getBaseUrl()).isEqualTo("http://localhost:8081");
        assertThat(ms.getContextPath()).isEqualTo("/v1");
    }

    // -----------------------------------------------------------------
    // Versioning
    // -----------------------------------------------------------------

    @Test
    @DisplayName("Versioning – versionHeader can be overridden")
    void versioning_versionHeader() {
        MfeAdapterProperties.Versioning v = new MfeAdapterProperties.Versioning();
        assertThat(v.getVersionHeader()).isEqualTo("X-API-Version");
        v.setVersionHeader("X-Version");
        assertThat(v.getVersionHeader()).isEqualTo("X-Version");
    }

    @Test
    @DisplayName("Versioning – there are no channels until they are configured")
    void versioning_channels() {
        MfeAdapterProperties.Versioning v = new MfeAdapterProperties.Versioning();
        assertThat(v.getChannels()).isEmpty();
        v.setChannels(List.of("web", "mobile"));
        assertThat(v.getChannels()).containsExactly("web", "mobile");
    }

    // -----------------------------------------------------------------
    // Routing
    // -----------------------------------------------------------------

    @Test
    @DisplayName("Routing – stripPrefix and pathMappings can be set")
    void routing_settersGetters() {
        MfeAdapterProperties.Routing r = new MfeAdapterProperties.Routing();
        assertThat(r.isStripPrefix()).isFalse();
        r.setStripPrefix(true);
        r.setPathMappings(Map.of("/api/v1", "/v1"));

        assertThat(r.isStripPrefix()).isTrue();
        assertThat(r.getPathMappings()).containsKey("/api/v1");
    }

    // -----------------------------------------------------------------
    // Mtls
    // -----------------------------------------------------------------

    @Test
    @DisplayName("Mtls – all fields can be set and retrieved")
    void mtls_settersGetters() {
        MfeAdapterProperties.Mtls mtls = new MfeAdapterProperties.Mtls();
        mtls.setKeyStore("classpath:ssl/ks.p12");
        mtls.setKeyStorePassword("ks-pass");
        mtls.setKeyStoreType("JKS");
        mtls.setTrustStore("classpath:ssl/ts.p12");
        mtls.setTrustStorePassword("ts-pass");
        mtls.setTrustStoreType("JKS");

        assertThat(mtls.getKeyStore()).isEqualTo("classpath:ssl/ks.p12");
        assertThat(mtls.getKeyStorePassword()).isEqualTo("ks-pass");
        assertThat(mtls.getKeyStoreType()).isEqualTo("JKS");
        assertThat(mtls.getTrustStore()).isEqualTo("classpath:ssl/ts.p12");
        assertThat(mtls.getTrustStorePassword()).isEqualTo("ts-pass");
        assertThat(mtls.getTrustStoreType()).isEqualTo("JKS");
    }

    // -----------------------------------------------------------------
    // Root MfeAdapterProperties wiring
    // -----------------------------------------------------------------

    @Test
    @DisplayName("Root properties – all nested objects can be replaced via setters")
    void root_allSettersGetters() {
        MfeAdapterProperties p = new MfeAdapterProperties();
        p.setSession(new MfeAdapterProperties.Session());
        p.setApiGateway(new MfeAdapterProperties.ApiGateway());
        p.setLogin(new MfeAdapterProperties.Login());
        p.setAuthorizationService(new MfeAdapterProperties.AuthorizationService());
        p.setMicroservice(new MfeAdapterProperties.Microservice());
        p.setVersioning(new MfeAdapterProperties.Versioning());
        p.setRouting(new MfeAdapterProperties.Routing());
        p.setMtls(new MfeAdapterProperties.Mtls());
        p.setSecurity(new MfeAdapterProperties.Security());

        assertThat(p.getSession()).isNotNull();
        assertThat(p.getApiGateway()).isNotNull();
        assertThat(p.getLogin()).isNotNull();
        assertThat(p.getAuthorizationService()).isNotNull();
        assertThat(p.getMicroservice()).isNotNull();
        assertThat(p.getVersioning()).isNotNull();
        assertThat(p.getRouting()).isNotNull();
        assertThat(p.getMtls()).isNotNull();
        assertThat(p.getSecurity()).isNotNull();
    }
}
