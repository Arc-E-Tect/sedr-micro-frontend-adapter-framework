package com.arc_e_tect.book.sedr.mfeadapter.infrastructure.config;

import com.arc_e_tect.book.sedr.mfeadapter.application.service.AuthenticationApplicationService;
import com.arc_e_tect.book.sedr.mfeadapter.application.service.MfeAdapterRequestApplicationService;
import com.arc_e_tect.book.sedr.mfeadapter.domain.port.inbound.AuthenticateUserUseCase;
import com.arc_e_tect.book.sedr.mfeadapter.domain.port.inbound.HandleRequestUseCase;
import com.arc_e_tect.book.sedr.mfeadapter.domain.port.outbound.IdentityProviderPort;
import com.arc_e_tect.book.sedr.mfeadapter.domain.port.outbound.InnerTokenServicePort;
import com.arc_e_tect.book.sedr.mfeadapter.domain.port.outbound.MicroserviceClientPort;
import com.arc_e_tect.book.sedr.mfeadapter.domain.spi.BearerTokenRelay;
import com.arc_e_tect.book.sedr.mfeadapter.domain.spi.TokenRelay;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web.AuthenticationController;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web.MfeAdapterProxyController;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web.SessionController;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.config.security.GatewayTrustAutoConfiguration;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.config.security.LoginAutoConfiguration;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.config.security.SessionAutoConfiguration;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.config.security.TokenExchangeAutoConfiguration;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.config.security.TokenRelayAutoConfiguration;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web.filter.GatewayTrustFilter;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web.filter.GatewayTrustVerifier;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web.filter.X509GatewayTrustVerifier;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.outbound.http.AuthorizationServiceAdapter;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.outbound.http.MicroserviceRestClientAdapter;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.outbound.http.OidcProviderAdapter;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.AutoConfigurationPackage;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.context.PropertyPlaceholderAutoConfiguration;
import org.springframework.boot.autoconfigure.task.TaskSchedulingAutoConfiguration;
import org.springframework.boot.context.annotation.ImportCandidates;
import org.springframework.boot.jackson.autoconfigure.JacksonAutoConfiguration;
import org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration;
import org.springframework.boot.jdbc.autoconfigure.DataSourceTransactionManagerAutoConfiguration;
import org.springframework.boot.jdbc.autoconfigure.JdbcTemplateAutoConfiguration;
import org.springframework.boot.security.autoconfigure.SecurityAutoConfiguration;
import org.springframework.boot.security.autoconfigure.web.servlet.ServletWebSecurityAutoConfiguration;
import org.springframework.boot.session.jdbc.autoconfigure.JdbcSessionAutoConfiguration;
import org.springframework.boot.test.context.assertj.AssertableWebApplicationContext;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.boot.transaction.autoconfigure.TransactionAutoConfiguration;
import org.springframework.boot.webmvc.autoconfigure.WebMvcAutoConfiguration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.session.MapSessionRepository;
import org.springframework.session.SessionRepository;
import org.springframework.session.config.annotation.web.http.EnableSpringHttpSession;
import org.springframework.session.jdbc.JdbcIndexedSessionRepository;
import org.springframework.web.reactive.function.client.WebClient;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

/**
 * The framework's auto-configuration, as a consuming application gets it:
 * found through Spring Boot's auto-configuration registration, without
 * component scanning of the framework's packages.
 */
@DisplayName("MfeAdapter auto-configuration")
class MfeAdapterAutoConfigurationTest {

    private static final String FRAMEWORK_PACKAGE = "com.arc_e_tect.book.sedr.mfeadapter";

    private static final String SESSION = "mfe-adapter.security.session.enabled=true";
    private static final String LOGIN = "mfe-adapter.security.login.enabled=true";
    private static final String TOKEN_EXCHANGE = "mfe-adapter.security.token-exchange.enabled=true";
    private static final String TOKEN_RELAY = "mfe-adapter.security.token-relay.enabled=true";
    private static final String GATEWAY_TRUST = "mfe-adapter.security.gateway-trust.enabled=true";
    private static final String TRUSTED_GATEWAY = "mfe-adapter.api-gateway.trusted-subjects=api-gateway";

    private final WebApplicationContextRunner contextRunner = new WebApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(
                    PropertyPlaceholderAutoConfiguration.class,
                    JacksonAutoConfiguration.class,
                    DataSourceAutoConfiguration.class,
                    DataSourceTransactionManagerAutoConfiguration.class,
                    JdbcTemplateAutoConfiguration.class,
                    JdbcSessionAutoConfiguration.class,
                    org.springframework.boot.session.autoconfigure.SessionAutoConfiguration.class,
                    TransactionAutoConfiguration.class,
                    TaskSchedulingAutoConfiguration.class,
                    WebMvcAutoConfiguration.class,
                    SecurityAutoConfiguration.class,
                    ServletWebSecurityAutoConfiguration.class))
            .withConfiguration(AutoConfigurations.of(frameworkAutoConfigurations()))
            .withUserConfiguration(ConsumerApplication.class)
            .withPropertyValues(
                    "spring.datasource.url=jdbc:h2:mem:autoconfig-test;DB_CLOSE_DELAY=-1",
                    "mfe-adapter.microservice.base-url=http://localhost:8082",
                    "mfe-adapter.authorization-service.base-url=http://localhost:8181",
                    "mfe-adapter.oidc-provider.issuer-uri=http://localhost:8090");

    @Test
    @DisplayName("is registered as a Spring Boot auto-configuration")
    void isRegistered() {
        assertThat(frameworkAutoConfigurations()).isNotEmpty();
    }

    @Test
    @DisplayName("registers each security capability as an auto-configuration of its own")
    void registersEachCapability() {
        assertThat(frameworkAutoConfigurations()).contains(
                LoginAutoConfiguration.class,
                SessionAutoConfiguration.class,
                TokenExchangeAutoConfiguration.class,
                TokenRelayAutoConfiguration.class,
                GatewayTrustAutoConfiguration.class);
    }

    @Nested
    @DisplayName("by default")
    class Defaults {

        @Test
        @DisplayName("provides the request pipeline, the proxy controller and the microservice client")
        void providesPipeline() {
            contextRunner.run(context -> {
                assertThat(context).hasNotFailed();
                assertThat(context).hasSingleBean(MfeAdapterProperties.class);
                assertThat(context).getBean(HandleRequestUseCase.class)
                        .isInstanceOf(MfeAdapterRequestApplicationService.class);
                assertThat(context).getBean(MicroserviceClientPort.class)
                        .isInstanceOf(MicroserviceRestClientAdapter.class);
                assertThat(context).hasSingleBean(MfeAdapterProxyController.class);
                assertThat(context).hasBean("microserviceWebClient");
            });
        }

        @Test
        @DisplayName("provides the framework's security filter chain")
        void providesSecurityFilterChain() {
            contextRunner.run(context -> {
                assertThat(context).hasNotFailed();
                assertThat(context).hasSingleBean(SecurityFilterChain.class);
            });
        }

        @Test
        @DisplayName("provides no security capability: each one is opt-in")
        void providesNoSecurityCapability() {
            contextRunner.run(context -> {
                assertThat(context).hasNotFailed();
                // session
                assertThat(context).doesNotHaveBean(SessionController.class);
                // login
                assertThat(context).doesNotHaveBean(AuthenticateUserUseCase.class);
                assertThat(context).doesNotHaveBean(IdentityProviderPort.class);
                assertThat(context).doesNotHaveBean(AuthenticationController.class);
                assertThat(context).doesNotHaveBean("oidcProviderWebClient");
                // token exchange
                assertThat(context).doesNotHaveBean(InnerTokenServicePort.class);
                assertThat(context).doesNotHaveBean("authorizationServiceWebClient");
                // token relay
                assertThat(context).doesNotHaveBean(TokenRelay.class);
                // gateway trust
                assertThat(context).doesNotHaveBean(GatewayTrustVerifier.class);
                assertThat(context).doesNotHaveBean(GatewayTrustFilter.class);
            });
        }
    }

    @Nested
    @DisplayName("switched on by property")
    class SwitchedOn {

        @Test
        @DisplayName("mfe-adapter.security.session.enabled=true: Spring Session with its JDBC store and /auth/session, without login")
        void session() {
            contextRunner.withPropertyValues(SESSION).run(context -> {
                assertThat(context).hasNotFailed();
                assertThat(context).getBean(SessionRepository.class)
                        .isInstanceOf(JdbcIndexedSessionRepository.class);
                assertThat(context).hasSingleBean(SessionController.class);
                assertThat(context).doesNotHaveBean(AuthenticationController.class);
                assertThat(context).doesNotHaveBean(IdentityProviderPort.class);
            });
        }

        @Test
        @DisplayName("mfe-adapter.security.login.enabled=true: the OIDC Provider client and the /auth endpoints")
        void login() {
            contextRunner.withPropertyValues(SESSION, LOGIN).run(context -> {
                assertThat(context).hasNotFailed();
                assertThat(context).getBean(IdentityProviderPort.class)
                        .isInstanceOf(OidcProviderAdapter.class);
                assertThat(context).getBean(AuthenticateUserUseCase.class)
                        .isInstanceOf(AuthenticationApplicationService.class);
                assertThat(context).hasSingleBean(AuthenticationController.class);
                assertThat(context).hasBean("oidcProviderWebClient");
            });
        }

        @Test
        @DisplayName("mfe-adapter.security.token-exchange.enabled=true: the inner-token exchange")
        void tokenExchange() {
            contextRunner.withPropertyValues(SESSION, TOKEN_EXCHANGE).run(context -> {
                assertThat(context).hasNotFailed();
                assertThat(context).getBean(InnerTokenServicePort.class)
                        .isInstanceOf(AuthorizationServiceAdapter.class);
                assertThat(context).hasBean("authorizationServiceWebClient");
                assertThat(context).doesNotHaveBean(TokenRelay.class);
            });
        }

        @Test
        @DisplayName("mfe-adapter.security.token-relay.enabled=true: the inner token relayed as a Bearer token")
        void tokenRelay() {
            contextRunner.withPropertyValues(SESSION, TOKEN_EXCHANGE, TOKEN_RELAY).run(context -> {
                assertThat(context).hasNotFailed();
                assertThat(context).getBean(TokenRelay.class).isInstanceOf(BearerTokenRelay.class);
            });
        }

        @Test
        @DisplayName("mfe-adapter.security.gateway-trust.enabled=true: the gateway-trust filter with the client-certificate check")
        void gatewayTrust() {
            contextRunner.withPropertyValues(GATEWAY_TRUST, TRUSTED_GATEWAY).run(context -> {
                assertThat(context).hasNotFailed();
                assertThat(context).getBean(GatewayTrustVerifier.class)
                        .isInstanceOf(X509GatewayTrustVerifier.class);
                assertThat(context).hasSingleBean(GatewayTrustFilter.class);
            });
        }
    }

    @Nested
    @DisplayName("refuses to start when a capability's prerequisite is off")
    class Prerequisites {

        @Test
        @DisplayName("login without session")
        void loginWithoutSession() {
            contextRunner.withPropertyValues(LOGIN).run(context ->
                    assertFailedNaming(context, "mfe-adapter.security.login.enabled",
                            "mfe-adapter.security.session.enabled=true"));
        }

        @Test
        @DisplayName("token exchange without session")
        void tokenExchangeWithoutSession() {
            contextRunner.withPropertyValues(TOKEN_EXCHANGE).run(context ->
                    assertFailedNaming(context, "mfe-adapter.security.token-exchange.enabled",
                            "mfe-adapter.security.session.enabled=true"));
        }

        @Test
        @DisplayName("token relay without token exchange")
        void tokenRelayWithoutTokenExchange() {
            contextRunner.withPropertyValues(SESSION, TOKEN_RELAY).run(context ->
                    assertFailedNaming(context, "mfe-adapter.security.token-relay.enabled",
                            "mfe-adapter.security.token-exchange.enabled=true"));
        }

        @Test
        @DisplayName("gateway trust with the default verifier and no trusted gateway subject")
        void gatewayTrustWithoutTrustedSubject() {
            contextRunner.withPropertyValues(GATEWAY_TRUST).run(context -> {
                assertThat(context).hasFailed();
                assertThat(context.getStartupFailure()).rootCause()
                        .hasMessageContaining("mfe-adapter.api-gateway.trusted-subjects");
            });
        }

        private void assertFailedNaming(AssertableWebApplicationContext context,
                                        String capability, String prerequisite) {
            assertThat(context).hasFailed();
            assertThat(context.getStartupFailure()).rootCause()
                    .hasMessageContaining(capability)
                    .hasMessageContaining(prerequisite);
        }
    }

    @Nested
    @DisplayName("steps aside for a user-defined bean")
    class UserDefinedBeans {

        @Test
        @DisplayName("Spring Session's SessionRepository, the plug point of the session store")
        void sessionRepository() {
            contextRunner.withPropertyValues(SESSION)
                    .withUserConfiguration(OwnSessionStore.class).run(context -> {
                        assertThat(context).hasNotFailed();
                        assertThat(context).getBean(SessionRepository.class)
                                .isInstanceOf(MapSessionRepository.class);
                        assertThat(context).hasSingleBean(SessionController.class);
                    });
        }

        @Test
        @DisplayName("IdentityProviderPort")
        void identityProvider() {
            IdentityProviderPort own = mock(IdentityProviderPort.class);
            contextRunner.withPropertyValues(SESSION, LOGIN)
                    .withBean(IdentityProviderPort.class, () -> own).run(context ->
                            assertThat(context).getBean(IdentityProviderPort.class).isSameAs(own));
        }

        @Test
        @DisplayName("AuthenticateUserUseCase")
        void authenticateUserUseCase() {
            AuthenticateUserUseCase own = mock(AuthenticateUserUseCase.class);
            contextRunner.withPropertyValues(SESSION, LOGIN)
                    .withBean(AuthenticateUserUseCase.class, () -> own).run(context ->
                            assertThat(context).getBean(AuthenticateUserUseCase.class).isSameAs(own));
        }

        @Test
        @DisplayName("InnerTokenServicePort")
        void innerTokenService() {
            InnerTokenServicePort own = mock(InnerTokenServicePort.class);
            contextRunner.withPropertyValues(SESSION, TOKEN_EXCHANGE)
                    .withBean(InnerTokenServicePort.class, () -> own).run(context ->
                            assertThat(context).getBean(InnerTokenServicePort.class).isSameAs(own));
        }

        @Test
        @DisplayName("TokenRelay")
        void tokenRelay() {
            TokenRelay own = mock(TokenRelay.class);
            contextRunner.withPropertyValues(SESSION, TOKEN_EXCHANGE, TOKEN_RELAY)
                    .withBean(TokenRelay.class, () -> own).run(context ->
                            assertThat(context).getBean(TokenRelay.class).isSameAs(own));
        }

        @Test
        @DisplayName("GatewayTrustVerifier")
        void gatewayTrustVerifier() {
            GatewayTrustVerifier own = mock(GatewayTrustVerifier.class);
            // An own verifier needs no trusted gateway subject: that setting belongs to the default
            contextRunner.withPropertyValues(GATEWAY_TRUST)
                    .withBean(GatewayTrustVerifier.class, () -> own).run(context -> {
                        assertThat(context).getBean(GatewayTrustVerifier.class).isSameAs(own);
                        assertThat(context).hasSingleBean(GatewayTrustFilter.class);
                    });
        }

        @Test
        @DisplayName("MicroserviceClientPort")
        void microserviceClient() {
            MicroserviceClientPort own = mock(MicroserviceClientPort.class);
            contextRunner.withBean(MicroserviceClientPort.class, () -> own).run(context ->
                    assertThat(context).getBean(MicroserviceClientPort.class).isSameAs(own));
        }

        @Test
        @DisplayName("HandleRequestUseCase")
        void handleRequestUseCase() {
            HandleRequestUseCase own = mock(HandleRequestUseCase.class);
            contextRunner.withBean(HandleRequestUseCase.class, () -> own).run(context ->
                    assertThat(context).getBean(HandleRequestUseCase.class).isSameAs(own));
        }

        @Test
        @DisplayName("the microservice WebClient")
        void microserviceWebClient() {
            WebClient own = WebClient.create("http://own.example");
            contextRunner.withBean("microserviceWebClient", WebClient.class, () -> own).run(context ->
                    assertThat(context.getBean("microserviceWebClient")).isSameAs(own));
        }

        @Test
        @DisplayName("SecurityFilterChain")
        void securityFilterChain() {
            contextRunner.withUserConfiguration(OwnSecurityConfiguration.class).run(context -> {
                assertThat(context).hasNotFailed();
                assertThat(context).hasSingleBean(SecurityFilterChain.class);
                assertThat(context).hasBean("ownSecurityFilterChain");
            });
        }
    }

    /**
     * Stands in for the consuming application's {@code @SpringBootApplication},
     * which registers the application's own package.
     */
    @org.springframework.context.annotation.Configuration(proxyBeanMethods = false)
    @AutoConfigurationPackage
    static class ConsumerApplication {
    }

    @org.springframework.context.annotation.Configuration(proxyBeanMethods = false)
    @EnableSpringHttpSession
    static class OwnSessionStore {

        @org.springframework.context.annotation.Bean
        MapSessionRepository sessionRepository() {
            return new MapSessionRepository(new ConcurrentHashMap<>());
        }
    }

    @org.springframework.context.annotation.Configuration(proxyBeanMethods = false)
    static class OwnSecurityConfiguration {

        @org.springframework.context.annotation.Bean
        SecurityFilterChain ownSecurityFilterChain(HttpSecurity http) throws Exception {
            return http.authorizeHttpRequests(auth -> auth.anyRequest().permitAll()).build();
        }
    }

    private static Class<?>[] frameworkAutoConfigurations() {
        List<Class<?>> classes = new ArrayList<>();
        for (String name : ImportCandidates.load(AutoConfiguration.class,
                MfeAdapterAutoConfigurationTest.class.getClassLoader())) {
            if (name.startsWith(FRAMEWORK_PACKAGE)) {
                try {
                    classes.add(Class.forName(name));
                } catch (ClassNotFoundException e) {
                    throw new IllegalStateException("Registered auto-configuration not found: " + name, e);
                }
            }
        }
        return classes.toArray(Class<?>[]::new);
    }
}
