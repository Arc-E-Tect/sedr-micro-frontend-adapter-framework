package com.arc_e_tect.mfa.framework.infrastructure.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.boot.http.client.HttpClientSettings;
import org.springframework.boot.http.client.HttpRedirects;
import org.springframework.boot.http.client.autoconfigure.service.HttpServiceClientProperties;
import org.springframework.boot.http.client.autoconfigure.service.HttpServiceClientPropertiesAutoConfiguration;
import org.springframework.boot.ssl.DefaultSslBundleRegistry;
import org.springframework.boot.ssl.SslBundle;
import org.springframework.boot.ssl.SslBundles;
import org.springframework.boot.ssl.SslStoreBundle;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.mock.env.MockEnvironment;

import java.security.KeyStore;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The SSL bundle of each service that the MFA calls: its own under {@code spring.http.serviceclient},
 * else the one for all clients under {@code spring.http.clients}.
 */
@DisplayName("OutboundHttpClients")
class OutboundHttpClientsTest {

    private final SslBundle ofTheAuthorizationService = bundle();
    private final SslBundle ofAllClients = bundle();

    @Test
    @DisplayName("a service with a bundle of its own → that bundle")
    void ownBundle() {
        assertThat(httpClients().sslBundle(OutboundHttpClients.AUTHORIZATION_SERVICE)).isSameAs(ofTheAuthorizationService);
    }

    @Test
    @DisplayName("a service without → the bundle for all clients")
    void bundleOfAllClients() {
        assertThat(httpClients().sslBundle(OutboundHttpClients.MICROSERVICE)).isSameAs(ofAllClients);
    }

    private OutboundHttpClients httpClients() {
        DefaultSslBundleRegistry registry = new DefaultSslBundleRegistry();
        registry.registerBundle("authz", ofTheAuthorizationService);
        // Bound by Spring Boot, as at startup
        AnnotationConfigApplicationContext boot = new AnnotationConfigApplicationContext();
        boot.setEnvironment(new MockEnvironment().withProperty(
                "spring.http.serviceclient." + OutboundHttpClients.AUTHORIZATION_SERVICE + ".ssl.bundle", "authz"));
        boot.register(HttpServiceClientPropertiesAutoConfiguration.class);
        boot.refresh();
        HttpServiceClientProperties serviceClients = boot.getBean(HttpServiceClientProperties.class);
        boot.close();

        StaticListableBeanFactory beans = new StaticListableBeanFactory();
        beans.addBean("settings", HttpClientSettings.defaults().withRedirects(HttpRedirects.DONT_FOLLOW).withSslBundle(ofAllClients));
        beans.addBean("serviceClients", serviceClients);
        beans.addBean("sslBundles", registry);
        return new OutboundHttpClients(beans.getBeanProvider(HttpClientSettings.class),
                beans.getBeanProvider(HttpServiceClientProperties.class), beans.getBeanProvider(SslBundles.class));
    }

    private static SslBundle bundle() {
        try {
            KeyStore keyStore = KeyStore.getInstance("PKCS12");
            keyStore.load(null, null);
            return SslBundle.of(SslStoreBundle.of(keyStore, null, null));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
