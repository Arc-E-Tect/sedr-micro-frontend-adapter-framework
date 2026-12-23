package com.arc_e_tect.mfa.framework.infrastructure.config;

import java.util.Map;
import com.arc_e_tect.mfa.framework.domain.exception.ValidationException;
import com.arc_e_tect.mfa.framework.domain.model.ProxiedResponse;
import com.arc_e_tect.mfa.framework.domain.model.ValidationResult;
import com.arc_e_tect.mfa.framework.domain.spi.FallbackStrategy;
import com.arc_e_tect.mfa.framework.domain.spi.RequestTransformer;
import com.arc_e_tect.mfa.framework.domain.spi.RequestValidator;
import com.arc_e_tect.mfa.framework.domain.spi.ResponseTransformer;
import com.arc_e_tect.mfa.framework.domain.spi.RoutingStrategy;
import com.arc_e_tect.mfa.framework.infrastructure.inbound.web.strategy.VersionExtractionStrategy;
import com.arc_e_tect.mfa.framework.infrastructure.inbound.web.strategy.VersionedPath;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.reactive.function.client.ClientResponse;
import reactor.core.publisher.Mono;
import java.net.URI;
import java.util.concurrent.atomic.AtomicReference;
import com.arc_e_tect.mfa.framework.domain.model.InnerToken;
import com.arc_e_tect.mfa.framework.infrastructure.inbound.web.login.OidcLogin;
import com.arc_e_tect.mfa.framework.infrastructure.inbound.web.MfeAdapterExceptionHandler;
import com.arc_e_tect.mfa.framework.domain.exception.UpstreamUnavailableException;
import com.arc_e_tect.mfa.framework.application.service.LogoutApplicationService;
import com.arc_e_tect.mfa.framework.application.service.MfeAdapterRequestApplicationService;
import com.arc_e_tect.mfa.framework.domain.model.ProxiedRequest;
import com.arc_e_tect.mfa.framework.domain.model.UserToken;
import com.arc_e_tect.mfa.framework.domain.port.inbound.HandleRequestUseCase;
import com.arc_e_tect.mfa.framework.domain.port.inbound.LogoutUserUseCase;
import com.arc_e_tect.mfa.framework.domain.port.outbound.InnerTokenServicePort;
import com.arc_e_tect.mfa.framework.domain.port.outbound.MicroserviceClientPort;
import com.arc_e_tect.mfa.framework.domain.port.outbound.TokenRevocationPort;
import com.arc_e_tect.mfa.framework.domain.port.outbound.UserTokenRefreshPort;
import com.arc_e_tect.mfa.framework.domain.spi.BearerTokenRelay;
import com.arc_e_tect.mfa.framework.domain.spi.TokenRelay;
import com.arc_e_tect.mfa.framework.infrastructure.inbound.web.CsrfTokenController;
import com.arc_e_tect.mfa.framework.infrastructure.inbound.web.logout.OidcLogout;
import com.arc_e_tect.mfa.framework.infrastructure.inbound.web.ExposedOperations;
import com.arc_e_tect.mfa.framework.infrastructure.inbound.web.MfeAdapterProxy;
import com.arc_e_tect.mfa.framework.infrastructure.inbound.web.MfeAdapterProxyController;
import com.arc_e_tect.mfa.framework.infrastructure.inbound.web.SessionController;
import com.arc_e_tect.mfa.framework.infrastructure.inbound.web.ValidUserToken;
import com.arc_e_tect.mfa.framework.infrastructure.inbound.web.SessionInnerToken;
import com.arc_e_tect.mfa.framework.infrastructure.headers.HeaderPolicy;
import com.arc_e_tect.mfa.framework.infrastructure.config.security.GatewayTrustAutoConfiguration;
import com.arc_e_tect.mfa.framework.infrastructure.config.security.LoginAutoConfiguration;
import com.arc_e_tect.mfa.framework.infrastructure.config.security.SessionAutoConfiguration;
import com.arc_e_tect.mfa.framework.infrastructure.config.security.TokenExchangeAutoConfiguration;
import com.arc_e_tect.mfa.framework.infrastructure.config.security.TokenRelayAutoConfiguration;
import com.arc_e_tect.mfa.framework.infrastructure.inbound.web.filter.GatewayTrustFilter;
import com.arc_e_tect.mfa.framework.infrastructure.inbound.web.filter.GatewayTrustVerifier;
import com.arc_e_tect.mfa.framework.infrastructure.inbound.web.filter.X509GatewayTrustVerifier;
import com.arc_e_tect.mfa.framework.infrastructure.outbound.http.AuthorizationServiceAdapter;
import com.arc_e_tect.mfa.framework.infrastructure.outbound.http.MicroserviceRestClientAdapter;
import com.arc_e_tect.mfa.framework.infrastructure.outbound.http.OidcTokenRevocationAdapter;
import com.arc_e_tect.mfa.framework.infrastructure.outbound.resilience.MicroserviceCircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.github.resilience4j.timelimiter.TimeLimiterRegistry;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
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
import org.springframework.boot.security.oauth2.client.autoconfigure.OAuth2ClientAutoConfiguration;
import org.springframework.boot.security.oauth2.client.autoconfigure.servlet.OAuth2ClientWebSecurityAutoConfiguration;
import org.springframework.boot.session.jdbc.autoconfigure.JdbcSessionAutoConfiguration;
import org.springframework.boot.test.context.assertj.AssertableWebApplicationContext;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.boot.transaction.autoconfigure.TransactionAutoConfiguration;
import org.springframework.boot.test.context.FilteredClassLoader;
import org.springframework.boot.webmvc.autoconfigure.WebMvcAutoConfiguration;
import org.springframework.cloud.client.circuitbreaker.CircuitBreakerFactory;
import org.springframework.cloud.circuitbreaker.resilience4j.Resilience4JCircuitBreakerFactory;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.registration.InMemoryClientRegistrationRepository;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.session.MapSessionRepository;
import org.springframework.session.SessionRepository;
import org.springframework.session.config.annotation.web.http.EnableSpringHttpSession;
import org.springframework.session.jdbc.JdbcIndexedSessionRepository;
import org.springframework.web.reactive.function.client.WebClient;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verify;

/**
 * The framework's auto-configuration, as a consuming application gets it:
 * found through Spring Boot's auto-configuration registration, without
 * component scanning of the framework's packages.
 */
@DisplayName("MfeAdapter auto-configuration")
class MfeAdapterAutoConfigurationTest {

    private static final String FRAMEWORK_PACKAGE = "com.arc_e_tect.mfa.framework";

    private static final String SESSION = "mfe-adapter.security.session.enabled=true";
    private static final String LOGIN = "mfe-adapter.security.login.enabled=true";
    private static final String REGISTRATION = "spring.security.oauth2.client.registration.oidc.";
    // Nothing listens here: an MFA starts without its identity provider
    private static final String ISSUER = "spring.security.oauth2.client.provider.oidc.issuer-uri=http://localhost:1";
    private static final String[] CLIENT = {
            ISSUER,
            REGISTRATION + "client-id=an-mfa",
            REGISTRATION + "scope=openid",
            REGISTRATION + "redirect-uri=https://mfe.example.com/auth/callback"};
    private static final String EXCHANGE_REGISTRATION = "spring.security.oauth2.client.registration.authz.";
    private static final String EXCHANGE_PROVIDER = "spring.security.oauth2.client.provider.authz.";
    private static final String[] EXCHANGE_CLIENT = {
            EXCHANGE_REGISTRATION + "authorization-grant-type=urn:ietf:params:oauth:grant-type:token-exchange",
            EXCHANGE_REGISTRATION + "client-id=an-mfa",
            EXCHANGE_PROVIDER + "token-uri=https://authz.example.com/token",
            EXCHANGE_PROVIDER + "jwk-set-uri=https://authz.example.com/keys",
            "mfe-adapter.authorization-service.issuer=https://authz.example.com",
            "mfe-adapter.authorization-service.audience=microservice"};
    private static final String TOKEN_EXCHANGE = "mfe-adapter.security.token-exchange.enabled=true";
    private static final String TOKEN_RELAY = "mfe-adapter.security.token-relay.enabled=true";
    private static final String USER_TOKEN_RELAYED = "mfe-adapter.security.token-relay.token=user";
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
                    ServletWebSecurityAutoConfiguration.class,
                    OAuth2ClientAutoConfiguration.class,
                    OAuth2ClientWebSecurityAutoConfiguration.class))
            .withConfiguration(AutoConfigurations.of(frameworkAutoConfigurations()))
            .withUserConfiguration(ConsumerApplication.class)
            .withPropertyValues(
                    "spring.datasource.url=jdbc:h2:mem:autoconfig-test;DB_CLOSE_DELAY=-1",
                    "mfe-adapter.microservice.base-url=http://localhost:8082");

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
                assertThat(context.getBean(MfeAdapterProxyController.class)).isNotNull();
                assertThat(context.getBean(MfeAdapterExceptionHandler.class)).isNotNull();
                assertThat(context).hasSingleBean(MfeAdapterProxy.class);
                assertThat(context).hasSingleBean(ExposedOperations.class);
                assertThat(context).hasBean("microserviceWebClient");
                assertThat(context).hasSingleBean(HeaderPolicy.class);
            });
        }

        @Test
        @DisplayName("refuses to start when the configuration allows a header that must never cross")
        void forbiddenHeaderAllowed() {
            contextRunner.withPropertyValues("mfe-adapter.headers.response.allowed=Set-Cookie").run(context -> {
                assertThat(context).hasFailed();
                assertThat(context.getStartupFailure()).rootCause()
                        .hasMessageContaining("mfe-adapter.headers.response.allowed")
                        .hasMessageContaining("Set-Cookie");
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
                assertThat(context).doesNotHaveBean(ClientRegistrationRepository.class);
                assertThat(context).doesNotHaveBean(LogoutUserUseCase.class);
                assertThat(context).doesNotHaveBean(TokenRevocationPort.class);
                assertThat(context).doesNotHaveBean(OidcLogout.class);
                assertThat(context).doesNotHaveBean(CsrfTokenController.class);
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
                assertThat(context).doesNotHaveBean(OidcLogout.class);
                assertThat(context).doesNotHaveBean(ClientRegistrationRepository.class);
            });
        }

        @Test
        @DisplayName("mfe-adapter.security.login.enabled=true: Spring Security's OAuth 2.0 client, without asking the provider for anything yet, and the logout")
        void login() {
            contextRunner.withPropertyValues(SESSION, LOGIN).withPropertyValues(CLIENT).run(context -> {
                assertThat(context).hasNotFailed();
                assertThat(context).hasSingleBean(ClientRegistrationRepository.class);
                assertThat(context).hasSingleBean(SecurityFilterChain.class);
                assertThat(context).getBean(LogoutUserUseCase.class).isInstanceOf(LogoutApplicationService.class);
                assertThat(context).getBean(TokenRevocationPort.class).isInstanceOf(OidcTokenRevocationAdapter.class);
                assertThat(context.getBean(OidcLogout.class)).isNotNull();
                assertThat(context.getBean(CsrfTokenController.class)).isNotNull();
                assertThat(context.getBean(OidcLogin.class)).isNotNull();
                assertThat(context.getBean(UserTokenRefreshPort.class)).isNotNull();
                assertThat(context).hasBean("oidcProviderWebClient");
            });
        }

        @Test
        @DisplayName("mfe-adapter.login.provider-logout.enabled=true, with an absolute page after the logout: the logout at the provider")
        void loginWithProviderLogout() {
            contextRunner.withPropertyValues(SESSION, LOGIN).withPropertyValues(CLIENT)
                    .withPropertyValues("mfe-adapter.login.provider-logout.enabled=true",
                            "mfe-adapter.login.provider-logout.post-logout-redirect-uri=https://mfe.example.com/goodbye")
                    .run(context -> {
                        assertThat(context).hasNotFailed();
                        assertThat(context.getBean(OidcLogout.class)).isNotNull();
                    });
        }

        @Test
        @DisplayName("mfe-adapter.security.token-exchange.enabled=true: the inner-token exchange, with the session's tokens")
        void tokenExchange() {
            contextRunner.withPropertyValues(SESSION, TOKEN_EXCHANGE).withPropertyValues(EXCHANGE_CLIENT).run(context -> {
                assertThat(context).hasNotFailed();
                assertThat(context).getBean(InnerTokenServicePort.class)
                        .isInstanceOf(AuthorizationServiceAdapter.class);
                assertThat(context.getBean(SessionInnerToken.class)).isNotNull();
                assertThat(context.getBean(ValidUserToken.class)).isNotNull();
                assertThat(context).hasBean("authorizationServiceWebClient");
                assertThat(context).doesNotHaveBean(TokenRelay.class);
            });
        }

        @Test
        @DisplayName("login and token exchange together: each has a client registration of its own")
        void loginAndTokenExchange() {
            contextRunner.withPropertyValues(SESSION, LOGIN, TOKEN_EXCHANGE)
                    .withPropertyValues(CLIENT).withPropertyValues(EXCHANGE_CLIENT).run(context -> {
                        assertThat(context).hasNotFailed();
                        assertThat(context).hasSingleBean(ClientRegistrationRepository.class);
                        assertThat(context).hasSingleBean(InnerTokenServicePort.class);
                    });
        }

        @Test
        @DisplayName("mfe-adapter.security.token-relay.enabled=true: the inner token relayed as a Bearer token")
        void tokenRelay() {
            contextRunner.withPropertyValues(SESSION, TOKEN_EXCHANGE, TOKEN_RELAY).withPropertyValues(EXCHANGE_CLIENT).run(context -> {
                assertThat(context).hasNotFailed();
                assertThat(context).getBean(TokenRelay.class).isInstanceOf(BearerTokenRelay.class);
            });
        }

        @Test
        @DisplayName("mfe-adapter.security.token-relay.token=user: the user token relayed, valid, with no Authorization Service")
        void userTokenRelay() {
            contextRunner.withPropertyValues(SESSION, TOKEN_RELAY, USER_TOKEN_RELAYED).run(context -> {
                assertThat(context).hasNotFailed();
                assertThat(context).getBean(TokenRelay.class).isInstanceOf(BearerTokenRelay.class);
                assertThat(context.getBean(ValidUserToken.class)).isNotNull();
                assertThat(context).doesNotHaveBean(InnerTokenServicePort.class);
            });
        }

        @Test
        @DisplayName("mfe-adapter.security.token-relay.token=user: the session's user token goes to the microservice")
        void userTokenRelayed() {
            MicroserviceClientPort microservice = mock(MicroserviceClientPort.class);
            ProxiedRequest request = ProxiedRequest.builder().method("GET").path("/v1/familyties").build();
            UserToken userToken = new UserToken("user-token", Instant.now().plusSeconds(300), "jdoe");
            contextRunner.withPropertyValues(SESSION, TOKEN_RELAY, USER_TOKEN_RELAYED)
                    .withBean(MicroserviceClientPort.class, () -> microservice).run(context -> {
                        context.getBean(HandleRequestUseCase.class).handle(request, userToken);
                        verify(microservice).forward(request, userToken);
                    });
        }

        @Test
        @DisplayName("token exchange with sessions: the session's inner token goes to the microservice")
        void sessionInnerTokenRelayed() {
            MicroserviceClientPort microservice = mock(MicroserviceClientPort.class);
            InnerTokenServicePort exchange = mock(InnerTokenServicePort.class);
            SessionInnerToken session = mock(SessionInnerToken.class);
            ProxiedRequest request = ProxiedRequest.builder().method("GET").path("/v1/familyties").build();
            UserToken userToken = new UserToken("user-token", Instant.now().plusSeconds(300), "jdoe");
            InnerToken ofTheSession = new InnerToken("inner-of-the-session", Map.of(), Instant.now().plusSeconds(300));
            given(session.of(userToken, exchange)).willReturn(ofTheSession);
            given(exchange.swapForInnerToken(userToken))
                    .willReturn(new InnerToken("newly-exchanged", Map.of(), Instant.now().plusSeconds(300)));
            contextRunner.withPropertyValues(SESSION, TOKEN_EXCHANGE, TOKEN_RELAY).withPropertyValues(EXCHANGE_CLIENT)
                    .withBean(MicroserviceClientPort.class, () -> microservice)
                    .withBean(InnerTokenServicePort.class, () -> exchange)
                    .withBean(SessionInnerToken.class, () -> session).run(context -> {
                        context.getBean(HandleRequestUseCase.class).handle(request, userToken);
                        verify(microservice).forward(request, ofTheSession);
                    });
        }

        @Test
        @DisplayName("mfe-adapter.security.token-relay.token=user while token relay is off: the user token stays in the MFA")
        void userTokenWithTokenRelayOff() {
            MicroserviceClientPort microservice = mock(MicroserviceClientPort.class);
            ProxiedRequest request = ProxiedRequest.builder().method("GET").path("/v1/familyties").build();
            contextRunner.withPropertyValues(SESSION, USER_TOKEN_RELAYED)
                    .withBean(MicroserviceClientPort.class, () -> microservice).run(context -> {
                        context.getBean(HandleRequestUseCase.class).handle(request,
                                new UserToken("user-token", Instant.now().plusSeconds(300), "jdoe"));
                        verify(microservice).forward(request, null);
                    });
        }

        @Test
        @DisplayName("mfe-adapter.security.mtls.enabled=true with a microservice without https: refused at startup")
        void mutualTlsWithoutHttps() {
            contextRunner.withPropertyValues("mfe-adapter.security.mtls.enabled=true").run(context -> {
                assertThat(context).hasFailed();
                assertThat(context.getStartupFailure()).rootCause()
                        .hasMessageContaining("mfe-adapter.microservice.base-url")
                        .hasMessageContaining("https");
            });
        }

        @Test
        @DisplayName("mfe-adapter.security.gateway-trust.enabled=true: the gateway-trust filter with the client-certificate check")
        void gatewayTrust() {
            contextRunner.withPropertyValues(GATEWAY_TRUST, TRUSTED_GATEWAY).run(context -> {
                assertThat(context).hasNotFailed();
                assertThat(context).getBean(GatewayTrustVerifier.class)
                        .isInstanceOf(X509GatewayTrustVerifier.class);
                assertThat(context.getBean(GatewayTrustFilter.class)).isNotNull();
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
        @DisplayName("relay of the user token without session")
        void userTokenRelayWithoutSession() {
            contextRunner.withPropertyValues(TOKEN_RELAY, USER_TOKEN_RELAYED).run(context ->
                    assertFailedNaming(context, "mfe-adapter.security.token-relay.enabled",
                            "mfe-adapter.security.session.enabled=true"));
        }

        @Test
        @DisplayName("relay of the user token together with token exchange, whose inner token nobody would get")
        void userTokenRelayWithTokenExchange() {
            contextRunner.withPropertyValues(SESSION, TOKEN_EXCHANGE, TOKEN_RELAY, USER_TOKEN_RELAYED)
                    .withPropertyValues(EXCHANGE_CLIENT).run(context ->
                            assertFailedNaming(context, "mfe-adapter.security.token-relay.token",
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

        @Test
        @DisplayName("login without a client registration")
        void loginWithoutRegistration() {
            contextRunner.withPropertyValues(SESSION, LOGIN).run(context ->
                    assertFailedNaming(context, "spring.security.oauth2.client.registration",
                            "exactly one"));
        }

        @Test
        @DisplayName("login with only the token exchange's client registration")
        void loginWithoutRegistrationOfItsOwn() {
            contextRunner.withPropertyValues(SESSION, LOGIN, TOKEN_EXCHANGE).withPropertyValues(EXCHANGE_CLIENT)
                    .run(context -> assertFailedNaming(context, "spring.security.oauth2.client.registration",
                            "the login needs exactly one"));
        }

        @Test
        @DisplayName("token exchange without a client registration for it")
        void tokenExchangeWithoutRegistration() {
            contextRunner.withPropertyValues(SESSION, LOGIN, TOKEN_EXCHANGE).withPropertyValues(CLIENT)
                    .run(context -> assertFailedNaming(context, "spring.security.oauth2.client.registration",
                            "the token exchange needs exactly one"));
        }

        @Test
        @DisplayName("token exchange with more than one client registration for it")
        void tokenExchangeWithTwoRegistrations() {
            contextRunner.withPropertyValues(SESSION, TOKEN_EXCHANGE).withPropertyValues(EXCHANGE_CLIENT)
                    .withPropertyValues(
                            "spring.security.oauth2.client.registration.second.client-id=a-second",
                            "spring.security.oauth2.client.registration.second.provider=authz",
                            "spring.security.oauth2.client.registration.second.authorization-grant-type="
                                    + "urn:ietf:params:oauth:grant-type:token-exchange")
                    .run(context -> assertFailedNaming(context, "spring.security.oauth2.client.registration",
                            "the token exchange needs exactly one"));
        }

        @ParameterizedTest
        @DisplayName("token exchange without the absolute address of the token endpoint or of the keys to check the inner token")
        @ValueSource(strings = {"token-uri", "jwk-set-uri"})
        void tokenExchangeWithoutAddress(String property) {
            contextRunner.withPropertyValues(SESSION, TOKEN_EXCHANGE).withPropertyValues(EXCHANGE_CLIENT)
                    .withPropertyValues(EXCHANGE_PROVIDER + property + "=/relative")
                    .run(context -> assertFailedNaming(context, EXCHANGE_PROVIDER + property, "absolute"));
            contextRunner.withPropertyValues(SESSION, TOKEN_EXCHANGE)
                    .withPropertyValues(Arrays.stream(EXCHANGE_CLIENT)
                            .filter(value -> !value.contains(property)).toArray(String[]::new))
                    .run(context -> assertFailedNaming(context, EXCHANGE_PROVIDER + property, "absolute"));
        }

        @Test
        @DisplayName("login with more than one client registration")
        void loginWithTwoRegistrations() {
            contextRunner.withPropertyValues(SESSION, LOGIN).withPropertyValues(CLIENT)
                    .withPropertyValues(
                            "spring.security.oauth2.client.registration.second.client-id=a-second",
                            "spring.security.oauth2.client.registration.second.provider=oidc")
                    .run(context -> assertFailedNaming(context, "spring.security.oauth2.client.registration",
                            "exactly one"));
        }

        @ParameterizedTest
        @DisplayName("login with a callback address that isn't absolute, or that follows the request")
        @ValueSource(strings = {"", "/auth/callback", "{baseUrl}/auth/callback"})
        void loginWithoutAbsoluteCallback(String redirectUri) {
            contextRunner.withPropertyValues(SESSION, LOGIN).withPropertyValues(CLIENT)
                    .withPropertyValues(REGISTRATION + "redirect-uri=" + redirectUri)
                    .run(context -> assertFailedNaming(context, REGISTRATION + "redirect-uri", "absolute"));
        }

        @Test
        @DisplayName("login without the openid scope, so without an ID token to validate")
        void loginWithoutOpenidScope() {
            contextRunner.withPropertyValues(SESSION, LOGIN).withPropertyValues(CLIENT)
                    .withPropertyValues(REGISTRATION + "scope=profile")
                    .run(context -> assertFailedNaming(context, REGISTRATION + "scope", "openid"));
        }

        @ParameterizedTest
        @DisplayName("login with an allow-list entry that isn't a path or an http(s) address with a path pattern")
        @ValueSource(strings = {"persons/**", "//mfe.example.com/**", "https://*.example.com/**", "**",
                "ftp://mfe.example.com/**", "/persons/{id"})
        void loginWithUnusableAllowListEntry(String entry) {
            contextRunner.withPropertyValues(SESSION, LOGIN).withPropertyValues(CLIENT)
                    .withPropertyValues("mfe-adapter.login.allowed-redirect-uris=" + entry)
                    .run(context -> assertFailedNaming(context,
                            "mfe-adapter.login.allowed-redirect-uris", entry));
        }

        @Test
        @DisplayName("login with a default page that isn't a path or an http(s) address")
        void loginWithUnusableDefaultPage() {
            contextRunner.withPropertyValues(SESSION, LOGIN).withPropertyValues(CLIENT)
                    .withPropertyValues("mfe-adapter.login.default-redirect-uri=//evil.example")
                    .run(context -> assertFailedNaming(context,
                            "mfe-adapter.login.default-redirect-uri", "//evil.example"));
        }

        @ParameterizedTest
        @DisplayName("RP-Initiated Logout without an absolute http(s) address of the page after the logout")
        @ValueSource(strings = {"", "/goodbye", "{baseUrl}/goodbye", "ftp://mfe.example.com/goodbye", "//mfe.example.com/goodbye"})
        void providerLogoutWithoutAbsolutePage(String page) {
            contextRunner.withPropertyValues(SESSION, LOGIN).withPropertyValues(CLIENT)
                    .withPropertyValues("mfe-adapter.login.provider-logout.enabled=true",
                            "mfe-adapter.login.provider-logout.post-logout-redirect-uri=" + page)
                    .run(context -> assertFailedNaming(context,
                            "mfe-adapter.login.provider-logout.post-logout-redirect-uri", "absolute"));
        }

        @Test
        @DisplayName("Back-Channel Logout with a session store that can't find sessions by their user")
        void backChannelLogoutWithoutIndexedStore() {
            contextRunner.withPropertyValues(SESSION, LOGIN).withPropertyValues(CLIENT)
                    .withPropertyValues("mfe-adapter.login.back-channel-logout.enabled=true")
                    .withUserConfiguration(OwnSessionStore.class)
                    .run(context -> assertFailedNaming(context,
                            "mfe-adapter.login.back-channel-logout.enabled", "FindByIndexNameSessionRepository"));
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
        @DisplayName("Spring Security's ClientRegistrationRepository, the plug point of the login's client")
        void clientRegistrationRepository() {
            ClientRegistrationRepository own = mock(InMemoryClientRegistrationRepository.class);
            // The application's own registrations need no properties
            contextRunner.withPropertyValues(SESSION, LOGIN)
                    .withBean(ClientRegistrationRepository.class, () -> own).run(context -> {
                        assertThat(context).hasNotFailed();
                        assertThat(context).getBean(ClientRegistrationRepository.class).isSameAs(own);
                    });
        }

        @Test
        @DisplayName("TokenRevocationPort")
        void tokenRevocation() {
            TokenRevocationPort own = mock(TokenRevocationPort.class);
            contextRunner.withPropertyValues(SESSION, LOGIN).withPropertyValues(CLIENT)
                    .withBean(TokenRevocationPort.class, () -> own).run(context ->
                            assertThat(context).getBean(TokenRevocationPort.class).isSameAs(own));
        }

        @Test
        @DisplayName("UserTokenRefreshPort")
        void userTokenRefresh() {
            UserTokenRefreshPort own = mock(UserTokenRefreshPort.class);
            contextRunner.withPropertyValues(SESSION, LOGIN).withPropertyValues(CLIENT)
                    .withBean(UserTokenRefreshPort.class, () -> own).run(context ->
                            assertThat(context).getBean(UserTokenRefreshPort.class).isSameAs(own));
        }

        @Test
        @DisplayName("LogoutUserUseCase")
        void logoutUserUseCase() {
            LogoutUserUseCase own = mock(LogoutUserUseCase.class);
            contextRunner.withPropertyValues(SESSION, LOGIN).withPropertyValues(CLIENT)
                    .withBean(LogoutUserUseCase.class, () -> own).run(context ->
                            assertThat(context).getBean(LogoutUserUseCase.class).isSameAs(own));
        }

        @Test
        @DisplayName("InnerTokenServicePort, which needs no client registration")
        void innerTokenService() {
            InnerTokenServicePort own = mock(InnerTokenServicePort.class);
            contextRunner.withPropertyValues(SESSION, TOKEN_EXCHANGE)
                    .withBean(InnerTokenServicePort.class, () -> own).run(context ->
                            assertThat(context).hasNotFailed().getBean(InnerTokenServicePort.class).isSameAs(own));
        }

        @Test
        @DisplayName("TokenRelay")
        void tokenRelay() {
            TokenRelay own = mock(TokenRelay.class);
            contextRunner.withPropertyValues(SESSION, TOKEN_EXCHANGE, TOKEN_RELAY).withPropertyValues(EXCHANGE_CLIENT)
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

    @Nested
    @DisplayName("uses the MFA's own implementation of a plug point")
    class PlugPoints {

        private final ProxiedRequest request = ProxiedRequest.builder().method("GET").path("/v1/familyties").build();

        @Test
        @DisplayName("RequestValidator: a request it rejects doesn't reach the microservice")
        void requestValidator() {
            MicroserviceClientPort microservice = mock(MicroserviceClientPort.class);
            RequestValidator rejectsAll = rejected -> ValidationResult.failure(List.of("rejected by the MFA"));
            contextRunner.withBean(MicroserviceClientPort.class, () -> microservice)
                    .withBean(RequestValidator.class, () -> rejectsAll).run(context -> {
                        assertThatThrownBy(() -> context.getBean(HandleRequestUseCase.class).handle(request, null))
                                .isInstanceOf(ValidationException.class)
                                .hasMessageContaining("rejected by the MFA");
                        verifyNoInteractions(microservice);
                    });
        }

        @Test
        @DisplayName("RequestTransformer: the microservice gets the request as the transformer changed it")
        void requestTransformer() {
            MicroserviceClientPort microservice = mock(MicroserviceClientPort.class);
            ProxiedRequest transformed = ProxiedRequest.builder().method("GET").path("/v1/transformed").build();
            RequestTransformer transformer = original -> transformed;
            contextRunner.withBean(MicroserviceClientPort.class, () -> microservice)
                    .withBean(RequestTransformer.class, () -> transformer).run(context -> {
                        context.getBean(HandleRequestUseCase.class).handle(request, null);
                        verify(microservice).forward(transformed, null);
                    });
        }

        @Test
        @DisplayName("ResponseTransformer: the MFE gets the response as the transformer changed it")
        void responseTransformer() {
            MicroserviceClientPort microservice = mock(MicroserviceClientPort.class);
            ProxiedResponse fromMicroservice = ProxiedResponse.builder().statusCode(200).build();
            ProxiedResponse transformed = ProxiedResponse.builder().statusCode(200).build();
            given(microservice.forward(request, null)).willReturn(fromMicroservice);
            ResponseTransformer transformer = (response, original) -> transformed;
            contextRunner.withBean(MicroserviceClientPort.class, () -> microservice)
                    .withBean(ResponseTransformer.class, () -> transformer).run(context ->
                            assertThat(context.getBean(HandleRequestUseCase.class).handle(request, null))
                                    .isSameAs(transformed));
        }

        @Test
        @DisplayName("RoutingStrategy: the microservice client calls the path that the strategy resolves")
        void routingStrategy() {
            AtomicReference<URI> called = new AtomicReference<>();
            WebClient microserviceWebClient = WebClient.builder()
                    .baseUrl("http://localhost:8082")
                    .exchangeFunction(outbound -> {
                        called.set(outbound.url());
                        return Mono.just(ClientResponse.create(HttpStatus.OK).build());
                    })
                    .build();
            RoutingStrategy routing = routed -> "/v2/routed";
            contextRunner.withBean("microserviceWebClient", WebClient.class, () -> microserviceWebClient)
                    .withBean(RoutingStrategy.class, () -> routing).run(context -> {
                        context.getBean(MicroserviceClientPort.class).forward(request, null);
                        assertThat(called.get()).hasPath("/v2/routed");
                    });
        }

        @Test
        @DisplayName("VersionExtractionStrategy: the pipeline gets the version and the path that the strategy extracts")
        void versionExtractionStrategy() throws Exception {
            HandleRequestUseCase pipeline = mock(HandleRequestUseCase.class);
            given(pipeline.handle(any(), any())).willReturn(ProxiedResponse.builder().statusCode(200).build());
            VersionExtractionStrategy versions = incoming -> new VersionedPath("v3", "/familyties");
            contextRunner.withBean(HandleRequestUseCase.class, () -> pipeline)
                    .withBean(VersionExtractionStrategy.class, () -> versions).run(context -> {
                        context.getBean(MfeAdapterProxy.class)
                                .forward(new MockHttpServletRequest("GET", "/v3/familyties"));
                        ArgumentCaptor<ProxiedRequest> forwarded = ArgumentCaptor.forClass(ProxiedRequest.class);
                        verify(pipeline).handle(forwarded.capture(), any());
                        assertThat(forwarded.getValue().getVersion()).isEqualTo("v3");
                        assertThat(forwarded.getValue().getPath()).isEqualTo("/familyties");
                    });
        }
    }

    @Nested
    @DisplayName("with the catch-all proxy switched off")
    class CatchAllProxyOff {

        @Test
        @DisplayName("provides the proxy for the MFA's own controllers, and no /** controller")
        void providesOnlyTheProxy() {
            contextRunner.withPropertyValues("mfe-adapter.catch-all-proxy.enabled=false").run(context -> {
                assertThat(context).hasNotFailed();
                assertThat(context).hasSingleBean(MfeAdapterProxy.class);
                assertThat(context).doesNotHaveBean(MfeAdapterProxyController.class);
                assertThat(context).doesNotHaveBean(ExposedOperations.class);
            });
        }

        @Test
        @DisplayName("doesn't check the exposed operations, which only the /** controller uses")
        void ignoresExposedOperations() {
            contextRunner.withPropertyValues("mfe-adapter.catch-all-proxy.enabled=false",
                            "mfe-adapter.exposed-operations.operations[0].methods=GET",
                            "mfe-adapter.exposed-operations.operations[0].path=not-a-path")
                    .run(context -> assertThat(context).hasNotFailed());
        }
    }

    @Nested
    @DisplayName("with the catch-all proxy, reserves /auth for the MFA's own endpoints")
    class AuthNamespace {

        private static final String[] AUTH_OPERATION = {
                "mfe-adapter.exposed-operations.operations[0].methods=GET",
                "mfe-adapter.exposed-operations.operations[0].path=/auth/**"};

        @Test
        @DisplayName("refuses to start, with the login on, with an exposed operation in /auth")
        void loginOn() {
            contextRunner.withPropertyValues(SESSION, LOGIN).withPropertyValues(CLIENT)
                    .withPropertyValues(AUTH_OPERATION)
                    .run(context -> {
                        assertThat(context).hasFailed();
                        assertThat(context.getStartupFailure()).rootCause()
                                .hasMessageContaining("mfe-adapter.exposed-operations.operations[0].path");
                    });
        }

        @Test
        @DisplayName("starts, with the login off, with an exposed operation in /auth")
        void loginOff() {
            contextRunner.withPropertyValues(AUTH_OPERATION)
                    .run(context -> assertThat(context).hasNotFailed());
        }
    }

    @Nested
    @DisplayName("the circuit breaker around the microservice")
    class CircuitBreaker {

        private static final String CIRCUIT_BREAKER = "mfe-adapter.microservice.circuit-breaker.enabled";

        @Test
        @DisplayName("is registered as an auto-configuration of its own")
        void isRegistered() {
            assertThat(frameworkAutoConfigurations()).contains(CircuitBreakerAutoConfiguration.class);
        }

        @Test
        @DisplayName("is off by default, also when the MFA has a circuit-breaker implementation")
        void offByDefault() {
            contextRunner.withBean(CircuitBreakerFactory.class, CircuitBreaker::implementation).run(context -> {
                assertThat(context).hasNotFailed();
                assertThat(context).doesNotHaveBean(MicroserviceCircuitBreaker.class);
            });
        }

        @Test
        @DisplayName(CIRCUIT_BREAKER + "=true: requests go through the breaker named microservice")
        void switchedOn() {
            CircuitBreakerRegistry breakers = CircuitBreakerRegistry.ofDefaults();
            breakers.circuitBreaker("microservice").transitionToForcedOpenState();
            MicroserviceClientPort microservice = mock(MicroserviceClientPort.class);
            ProxiedRequest request = ProxiedRequest.builder().method("GET").path("/v1/familyties").build();
            contextRunner.withPropertyValues(CIRCUIT_BREAKER + "=true")
                    .withBean(CircuitBreakerFactory.class, () -> implementation(breakers))
                    .withBean(MicroserviceClientPort.class, () -> microservice).run(context -> {
                        assertThat(context).hasNotFailed();
                        assertThat(context.getBean(MfeAdapterProperties.class).getMicroservice().getCircuitBreaker()
                                .isEnabled()).isTrue();
                        assertThatThrownBy(() -> context.getBean(HandleRequestUseCase.class).handle(request, null))
                                .isInstanceOf(UpstreamUnavailableException.class)
                                .hasMessage("The microservice is unavailable");
                        verifyNoInteractions(microservice);
                    });
        }

        @Test
        @DisplayName("uses the MFA's own FallbackStrategy when the circuit is open")
        void fallbackStrategy() {
            CircuitBreakerRegistry breakers = CircuitBreakerRegistry.ofDefaults();
            breakers.circuitBreaker("microservice").transitionToForcedOpenState();
            ProxiedRequest request = ProxiedRequest.builder().method("GET").path("/v1/familyties").build();
            ProxiedResponse fallback = ProxiedResponse.builder().statusCode(200).build();
            FallbackStrategy own = (failed, failure) -> fallback;
            contextRunner.withPropertyValues(CIRCUIT_BREAKER + "=true")
                    .withBean(CircuitBreakerFactory.class, () -> implementation(breakers))
                    .withBean(MicroserviceClientPort.class, () -> mock(MicroserviceClientPort.class))
                    .withBean(FallbackStrategy.class, () -> own).run(context ->
                            assertThat(context.getBean(HandleRequestUseCase.class).handle(request, null))
                                    .isSameAs(fallback));
        }

        @Test
        @DisplayName("stops the MFA when it is on and the MFA has no circuit-breaker implementation")
        void withoutImplementation() {
            contextRunner.withPropertyValues(CIRCUIT_BREAKER + "=true").run(context ->
                    assertFailedNaming(context));
        }

        @Test
        @DisplayName("stops the MFA when it is on and Spring Cloud Circuit Breaker isn't on the classpath")
        void withoutSpringCloudCircuitBreaker() {
            contextRunner.withPropertyValues(CIRCUIT_BREAKER + "=true")
                    .withClassLoader(new FilteredClassLoader(CircuitBreakerFactory.class)).run(context ->
                            assertFailedNaming(context));
        }

        private static CircuitBreakerFactory<?, ?> implementation() {
            return implementation(CircuitBreakerRegistry.ofDefaults());
        }

        private static CircuitBreakerFactory<?, ?> implementation(CircuitBreakerRegistry breakers) {
            return new Resilience4JCircuitBreakerFactory(breakers, TimeLimiterRegistry.ofDefaults(), null);
        }

        private static void assertFailedNaming(AssertableWebApplicationContext context) {
            assertThat(context).hasFailed();
            assertThat(context.getStartupFailure()).rootCause()
                    .hasMessageContaining(CIRCUIT_BREAKER)
                    .hasMessageContaining("a Spring Cloud Circuit Breaker implementation");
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
