package com.arc_e_tect.book.sedr.mfeadapter.infrastructure.config;

import com.arc_e_tect.book.sedr.mfeadapter.application.service.MfeAdapterRequestApplicationService;
import com.arc_e_tect.book.sedr.mfeadapter.domain.model.InnerToken;
import com.arc_e_tect.book.sedr.mfeadapter.domain.model.UserToken;
import com.arc_e_tect.book.sedr.mfeadapter.domain.port.inbound.HandleRequestUseCase;
import com.arc_e_tect.book.sedr.mfeadapter.domain.port.outbound.InnerTokenServicePort;
import com.arc_e_tect.book.sedr.mfeadapter.domain.port.outbound.MicroserviceClientPort;
import com.arc_e_tect.book.sedr.mfeadapter.domain.spi.RequestTransformer;
import com.arc_e_tect.book.sedr.mfeadapter.domain.spi.RequestValidator;
import com.arc_e_tect.book.sedr.mfeadapter.domain.spi.ResponseTransformer;
import com.arc_e_tect.book.sedr.mfeadapter.domain.spi.RoutingStrategy;
import com.arc_e_tect.book.sedr.mfeadapter.domain.spi.TokenRelay;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web.ExposedOperations;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web.MfeAdapterExceptionHandler;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.headers.HeaderPolicy;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web.MfeAdapterProxy;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web.MfeAdapterProxyController;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web.SessionInnerToken;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web.UserSession;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web.ValidUserToken;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web.strategy.VersionExtractionStrategy;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.outbound.http.MicroserviceRestClientAdapter;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.outbound.resilience.MicroserviceCircuitBreaker;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.http.client.HttpClientSettings;
import org.springframework.boot.http.client.autoconfigure.service.HttpServiceClientProperties;
import org.springframework.boot.ssl.SslBundles;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.web.reactive.function.client.WebClient;

import java.util.Optional;
import java.util.function.Function;

/**
 * Spring Boot auto-configuration of the MFE Adapter framework.
 *
 * <p>An application that has the framework on its classpath gets the request
 * pipeline, the catch-all proxy controller, the outbound {@link WebClient}s and
 * the security filter chain, without scanning the framework's packages.
 * Every default steps aside for a bean of the same type (or, for a
 * {@code WebClient}, the same name) that the application defines itself.
 *
 * <p>The security capabilities are opt-in, each with its own switch under
 * {@code mfe-adapter.security} and, except mTLS, its own auto-configuration in
 * {@code infrastructure.config.security}: login, session, token exchange,
 * token relay and gateway trust.
 * The pipeline uses the ports of the capabilities that are on, and skips the
 * steps of those that are off.
 *
 * <p>The SPI beans ({@link RequestValidator}, {@link RequestTransformer},
 * {@link ResponseTransformer}, {@link RoutingStrategy},
 * {@link VersionExtractionStrategy}) have no defaults:
 * the framework uses whichever the application declares.
 */
@AutoConfiguration(beforeName = {
        "org.springframework.boot.security.autoconfigure.SecurityAutoConfiguration",
        "org.springframework.boot.security.autoconfigure.web.servlet.ServletWebSecurityAutoConfiguration",
        "org.springframework.boot.security.oauth2.client.autoconfigure.servlet.OAuth2ClientWebSecurityAutoConfiguration"})
@EnableConfigurationProperties(MfeAdapterProperties.class)
@Import({WebClientConfiguration.class, SecurityConfiguration.class})
public class MfeAdapterAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public OutboundHttpClients outboundHttpClients(ObjectProvider<HttpClientSettings> allClients,
                                                   ObjectProvider<HttpServiceClientProperties> serviceClients,
                                                   ObjectProvider<SslBundles> sslBundles) {
        return new OutboundHttpClients(allClients, serviceClients, sslBundles);
    }

    @Bean
    @ConditionalOnMissingBean
    public HandleRequestUseCase handleRequestUseCase(
            ObjectProvider<InnerTokenServicePort> innerTokenService,
            ObjectProvider<SessionInnerToken> sessionInnerToken,
            MfeAdapterProperties mfeAdapterProperties,
            MicroserviceClientPort microserviceClient,
            ObjectProvider<RequestValidator> requestValidators,
            ObjectProvider<RequestTransformer> requestTransformers,
            ObjectProvider<ResponseTransformer> responseTransformers,
            ObjectProvider<MicroserviceCircuitBreaker> circuitBreaker) {
        MicroserviceCircuitBreaker breaker = circuitBreaker.getIfAvailable();
        return new MfeAdapterRequestApplicationService(
                relaysUserToken(mfeAdapterProperties.getSecurity().getTokenRelay())
                        ? userToken -> userToken
                        : innerToken(innerTokenService.getIfAvailable(), sessionInnerToken.getIfAvailable()),
                breaker == null ? microserviceClient : breaker.around(microserviceClient),
                requestValidators.orderedStream().toList(),
                requestTransformers.orderedStream().toList(),
                responseTransformers.orderedStream().toList());
    }

    private static boolean relaysUserToken(MfeAdapterProperties.TokenRelay tokenRelay) {
        return tokenRelay.isEnabled() && tokenRelay.getToken() == MfeAdapterProperties.TokenRelay.Token.USER;
    }

    // Without an exchange there is no inner token; with a session it is reused
    private static Function<UserToken, InnerToken> innerToken(InnerTokenServicePort exchange, SessionInnerToken session) {
        if (exchange == null) {
            return null;
        }
        return session == null ? exchange::swapForInnerToken : userToken -> session.of(userToken, exchange);
    }

    /**
     * The client of the microservice; it gives the token to a {@link TokenRelay} only with
     * {@code mfe-adapter.security.token-relay.enabled=true}, also when the application has a relay of its own.
     */
    @Bean
    @ConditionalOnMissingBean
    public MicroserviceClientPort microserviceClientPort(
            @Qualifier("microserviceWebClient") WebClient microserviceWebClient,
            MfeAdapterProperties mfeAdapterProperties,
            ObjectProvider<RoutingStrategy> routingStrategy,
            ObjectProvider<TokenRelay> tokenRelay,
            HeaderPolicy headerPolicy) {
        return new MicroserviceRestClientAdapter(microserviceWebClient, mfeAdapterProperties,
                Optional.ofNullable(routingStrategy.getIfAvailable()),
                mfeAdapterProperties.getSecurity().getTokenRelay().isEnabled()
                        ? Optional.ofNullable(tokenRelay.getIfAvailable())
                        : Optional.empty(),
                headerPolicy);
    }

    /**
     * Decides which headers cross the MFA, from {@code mfe-adapter.headers.*}; a header that must
     * never cross stops the MFA from starting.
     */
    @Bean
    @ConditionalOnMissingBean
    public HeaderPolicy headerPolicy(MfeAdapterProperties mfeAdapterProperties) {
        return new HeaderPolicy(mfeAdapterProperties);
    }

    /** Forwards a request to the microservice: for the catch-all controller, and for an MFA's own. */
    @Bean
    @ConditionalOnMissingBean
    public MfeAdapterProxy mfeAdapterProxy(
            HandleRequestUseCase handleRequestUseCase,
            ObjectProvider<VersionExtractionStrategy> versionExtractionStrategy,
            ObjectProvider<ValidUserToken> validUserToken,
            HeaderPolicy headerPolicy) {
        ValidUserToken token = validUserToken.getIfAvailable();
        return new MfeAdapterProxy(handleRequestUseCase,
                Optional.ofNullable(versionExtractionStrategy.getIfAvailable()),
                token != null ? token::of : UserSession::userToken,
                headerPolicy);
    }

    /**
     * The catch-all {@code /**} controller and the operations it exposes, unless
     * {@code mfe-adapter.catch-all-proxy.enabled=false}: then the MFA's own controllers map its
     * operations, and forward with the {@link MfeAdapterProxy}.
     */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnBooleanProperty(name = CatchAllProxyDefaults.SWITCH, matchIfMissing = true)
    static class CatchAllProxyConfiguration {

        /**
         * The operations the MFA forwards, from {@code mfe-adapter.exposed-operations}; checked at
         * startup.
         */
        @Bean
        @ConditionalOnMissingBean
        public ExposedOperations exposedOperations(MfeAdapterProperties mfeAdapterProperties) {
            return ExposedOperations.of(mfeAdapterProperties.getExposedOperations(),
                    mfeAdapterProperties.getSecurity().getGatewayTrust().isEnabled());
        }

        @Bean
        @ConditionalOnMissingBean
        public MfeAdapterProxyController mfeAdapterProxyController(MfeAdapterProxy mfeAdapterProxy,
                                                                   ExposedOperations exposedOperations) {
            return new MfeAdapterProxyController(mfeAdapterProxy, exposedOperations);
        }
    }

    /**
     * The framework's error handling for its own controllers; a bean of the same
     * type replaces it.
     */
    @Bean
    @ConditionalOnMissingBean
    public MfeAdapterExceptionHandler mfeAdapterExceptionHandler() {
        return new MfeAdapterExceptionHandler();
    }

}
