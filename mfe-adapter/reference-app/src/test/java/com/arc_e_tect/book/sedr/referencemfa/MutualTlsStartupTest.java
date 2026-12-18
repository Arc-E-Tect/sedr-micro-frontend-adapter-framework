package com.arc_e_tect.book.sedr.referencemfa;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The checks at startup: with {@code mfe-adapter.security.mtls.enabled=true} the MFA starts only
 * when its connections to the microservice, and with token exchange to the Authorization
 * Service, are sure to use mutual TLS; and a bundle that can't be read stops it, whatever the
 * switch.
 */
@DisplayName("The MFA at startup")
class MutualTlsStartupTest {

    private static final String MTLS_ON = "mfe-adapter.security.mtls.enabled=true";
    private static final String MICROSERVICE_BUNDLE = "spring.http.serviceclient.microservice.ssl.bundle";
    private static final String AUTHORIZATION_SERVICE_BUNDLE = "spring.http.serviceclient.authorization-service.ssl.bundle";
    private static final String HTTPS_MICROSERVICE = "mfe-adapter.microservice.base-url=https://ms.example.com";
    private static final String PROVIDER = "spring.security.oauth2.client.provider.authorization-service.";
    private static final String[] HTTPS_AUTHORIZATION_SERVICE = {
            PROVIDER + "token-uri=https://authz.example.com/oauth2/token",
            PROVIDER + "jwk-set-uri=https://authz.example.com/oauth2/keys"};
    // The reference MFA's test profile has login, sessions and token exchange on; these switch them off
    private static final String[] ONLY_FORWARDING = {
            "mfe-adapter.security.login.enabled=false",
            "mfe-adapter.security.session.enabled=false",
            "mfe-adapter.security.token-exchange.enabled=false",
            "mfe-adapter.security.token-relay.enabled=false"};

    private static final TestCertificates certificates = TestCertificates.create();

    @Nested
    @DisplayName("with mtls.enabled=true, starts")
    class Starts {

        @Test
        @DisplayName("when the microservice's address is https and its bundle has a client certificate")
        void microservice() {
            assertStarts(only(MTLS_ON, HTTPS_MICROSERVICE, MICROSERVICE_BUNDLE + "=mfa"), bundle("mfa", "client"));
        }

        @Test
        @DisplayName("when the client certificate is in the bundle for every service, under spring.http.clients")
        void bundleForEveryService() {
            // The reference MFA names a bundle of the microservice's own, which would win
            assertStarts(only(MTLS_ON, HTTPS_MICROSERVICE, MICROSERVICE_BUNDLE + "=",
                    "spring.http.clients.ssl.bundle=mfa"), bundle("mfa", "client"));
        }

        @Test
        @DisplayName("with token exchange, when the Authorization Service's addresses are https and its bundle has a client certificate too")
        void authorizationService() {
            assertStarts(props(MTLS_ON, HTTPS_MICROSERVICE, MICROSERVICE_BUNDLE + "=mfa",
                    AUTHORIZATION_SERVICE_BUNDLE + "=mfa"), HTTPS_AUTHORIZATION_SERVICE, bundle("mfa", "client"));
        }
    }

    @Nested
    @DisplayName("with mtls.enabled=true, refuses to start")
    class Refuses {

        @Test
        @DisplayName("when the microservice has no bundle")
        void noBundle() {
            // The reference MFA names a bundle of the microservice's own; this takes it away
            assertFails(only(MTLS_ON, HTTPS_MICROSERVICE, MICROSERVICE_BUNDLE + "="), MICROSERVICE_BUNDLE);
        }

        @Test
        @DisplayName("when the microservice's bundle has no client certificate")
        void noClientCertificate() {
            assertFails(props(only(MTLS_ON, HTTPS_MICROSERVICE, MICROSERVICE_BUNDLE + "=mfa"),
                    bundle("mfa", null)), "client certificate");
        }

        @Test
        @DisplayName("when the microservice's address isn't https")
        void http() {
            assertFails(props(only(MTLS_ON, "mfe-adapter.microservice.base-url=http://ms.example.com",
                    MICROSERVICE_BUNDLE + "=mfa"), bundle("mfa", "client")), "mfe-adapter.microservice.base-url");
        }

        @Test
        @DisplayName("with token exchange, when the Authorization Service has no bundle")
        void authorizationServiceWithoutBundle() {
            assertFails(props(props(MTLS_ON, HTTPS_MICROSERVICE, MICROSERVICE_BUNDLE + "=mfa"),
                    HTTPS_AUTHORIZATION_SERVICE, bundle("mfa", "client")), AUTHORIZATION_SERVICE_BUNDLE);
        }

        @Test
        @DisplayName("with token exchange, when the Authorization Service's token-uri isn't https")
        void tokenUri() {
            assertFails(props(props(MTLS_ON, HTTPS_MICROSERVICE, MICROSERVICE_BUNDLE + "=mfa",
                            AUTHORIZATION_SERVICE_BUNDLE + "=mfa",
                            PROVIDER + "token-uri=http://authz.example.com/oauth2/token",
                            PROVIDER + "jwk-set-uri=https://authz.example.com/oauth2/keys"),
                    bundle("mfa", "client")), "token-uri");
        }

        @Test
        @DisplayName("with token exchange, when the Authorization Service's jwk-set-uri isn't https")
        void jwkSetUri() {
            assertFails(props(props(MTLS_ON, HTTPS_MICROSERVICE, MICROSERVICE_BUNDLE + "=mfa",
                            AUTHORIZATION_SERVICE_BUNDLE + "=mfa",
                            PROVIDER + "token-uri=https://authz.example.com/oauth2/token",
                            PROVIDER + "jwk-set-uri=http://authz.example.com/oauth2/keys"),
                    bundle("mfa", "client")), "jwk-set-uri");
        }
    }

    @Nested
    @DisplayName("whatever mtls.enabled says, refuses to start")
    class Bundles {

        @Test
        @DisplayName("when a store of a bundle doesn't exist")
        void missingStore() {
            assertFails(only(MICROSERVICE_BUNDLE + "=missing",
                    "spring.ssl.bundle.jks.missing.keystore.location=file:/does/not/exist.p12",
                    "spring.ssl.bundle.jks.missing.keystore.type=PKCS12"), "exist.p12");
        }

        @Test
        @DisplayName("when a service names a bundle that isn't configured")
        void unknownBundle() {
            assertFails(only(MICROSERVICE_BUNDLE + "=nowhere"), "nowhere");
        }
    }

    private static String[] bundle(String name, String keyStore) {
        return certificates.bundle(name, keyStore, "trusts-server").toArray(String[]::new);
    }

    // Only forwarding, with these properties
    private static String[] only(String... properties) {
        return props(ONLY_FORWARDING, properties);
    }

    private static String[] props(String[]... groups) {
        List<String> all = new ArrayList<>();
        for (String[] group : groups) {
            all.addAll(Arrays.asList(group));
        }
        return all.toArray(String[]::new);
    }

    private static String[] props(String first, String... more) {
        List<String> all = new ArrayList<>(List.of(first));
        all.addAll(Arrays.asList(more));
        return all.toArray(String[]::new);
    }

    private static void assertStarts(String[]... properties) {
        try (ConfigurableApplicationContext context = start(props(properties))) {
            assertThat(context.isActive()).isTrue();
        }
    }

    private static void assertFails(String[] properties, String message) {
        assertThatThrownBy(() -> start(properties).close())
                .rootCause()
                .hasMessageContaining(message);
    }

    // As command-line arguments, so that they win over the application's own configuration files
    private static ConfigurableApplicationContext start(String[] properties) {
        return new SpringApplicationBuilder(ReferenceMfaApplication.class)
                .profiles("test")
                .run(Arrays.stream(properties).map(property -> "--" + property).toArray(String[]::new));
    }
}
