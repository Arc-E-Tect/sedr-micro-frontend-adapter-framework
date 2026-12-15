package com.arc_e_tect.book.sedr.mfeadapter.infrastructure.config;

import com.arc_e_tect.book.sedr.mfeadapter.application.service.AuthenticationApplicationService;
import com.arc_e_tect.book.sedr.mfeadapter.application.service.MfeAdapterRequestApplicationService;
import com.arc_e_tect.book.sedr.mfeadapter.domain.port.inbound.AuthenticateUserUseCase;
import com.arc_e_tect.book.sedr.mfeadapter.domain.port.inbound.HandleRequestUseCase;
import com.arc_e_tect.book.sedr.mfeadapter.domain.port.outbound.IdentityProviderPort;
import com.arc_e_tect.book.sedr.mfeadapter.domain.port.outbound.InnerTokenServicePort;
import com.arc_e_tect.book.sedr.mfeadapter.domain.port.outbound.MicroserviceClientPort;
import com.arc_e_tect.book.sedr.mfeadapter.domain.port.outbound.SessionStorePort;
import com.arc_e_tect.book.sedr.mfeadapter.domain.spi.RequestTransformer;
import com.arc_e_tect.book.sedr.mfeadapter.domain.spi.RequestValidator;
import com.arc_e_tect.book.sedr.mfeadapter.domain.spi.ResponseTransformer;
import com.arc_e_tect.book.sedr.mfeadapter.domain.spi.RoutingStrategy;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web.AuthenticationController;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web.MfeAdapterExceptionHandler;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web.MfeAdapterProxyController;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web.filter.ApiKeyValidationFilter;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web.filter.ApiKeyValidator;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web.strategy.VersionExtractionStrategy;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.outbound.http.AuthorizationServiceAdapter;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.outbound.http.MicroserviceRestClientAdapter;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.outbound.http.OidcProviderAdapter;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.outbound.persistence.adapter.SessionStoreAdapter;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.outbound.persistence.entity.SessionEntity;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.outbound.persistence.repository.SpringDataSessionRepository;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.AutoConfigurationPackage;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.web.reactive.function.client.WebClient;

import java.util.Optional;

/**
 * Spring Boot auto-configuration of the MFE Adapter framework.
 *
 * <p>An application that has the framework on its classpath gets the request
 * pipeline, the catch-all proxy controller, the API-key filter, the outbound
 * {@link WebClient}s and the security filter chain, without scanning the
 * framework's packages.
 * Every default steps aside for a bean of the same type (or, for a
 * {@code WebClient}, the same name) that the application defines itself.
 *
 * <p>Two capabilities can be switched off by property:
 * <ul>
 *   <li>{@code mfe-adapter.session.required=false} — no session store, no login
 *       ({@code /auth/**}), no OIDC Provider client; requests are proxied without
 *       a session.</li>
 *   <li>{@code mfe-adapter.authorization-service.required=false} — no inner-token
 *       exchange with the Authorization Service.</li>
 * </ul>
 * Both default to {@code true}.
 *
 * <p>The SPI beans ({@link RequestValidator}, {@link RequestTransformer},
 * {@link ResponseTransformer}, {@link RoutingStrategy},
 * {@link VersionExtractionStrategy}, {@link ApiKeyValidator}) have no defaults:
 * the framework uses whichever the application declares.
 */
@AutoConfiguration(beforeName = {
        "org.springframework.boot.hibernate.autoconfigure.HibernateJpaAutoConfiguration",
        "org.springframework.boot.data.jpa.autoconfigure.DataJpaRepositoriesAutoConfiguration",
        "org.springframework.boot.security.autoconfigure.SecurityAutoConfiguration",
        "org.springframework.boot.security.autoconfigure.web.servlet.ServletWebSecurityAutoConfiguration"})
@EnableConfigurationProperties(MfeAdapterProperties.class)
@Import({WebClientConfiguration.class, SecurityConfiguration.class})
public class MfeAdapterAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public HandleRequestUseCase handleRequestUseCase(
            ObjectProvider<SessionStorePort> sessionStore,
            ObjectProvider<InnerTokenServicePort> innerTokenService,
            MicroserviceClientPort microserviceClient,
            MfeAdapterProperties mfeAdapterProperties,
            ObjectProvider<RequestValidator> requestValidators,
            ObjectProvider<RequestTransformer> requestTransformers,
            ObjectProvider<ResponseTransformer> responseTransformers) {
        return new MfeAdapterRequestApplicationService(
                sessionStore.getIfAvailable(),
                innerTokenService.getIfAvailable(),
                microserviceClient,
                mfeAdapterProperties,
                requestValidators.orderedStream().toList(),
                requestTransformers.orderedStream().toList(),
                responseTransformers.orderedStream().toList());
    }

    @Bean
    @ConditionalOnMissingBean
    public MicroserviceClientPort microserviceClientPort(
            @Qualifier("microserviceWebClient") WebClient microserviceWebClient,
            MfeAdapterProperties mfeAdapterProperties,
            ObjectProvider<RoutingStrategy> routingStrategy) {
        return new MicroserviceRestClientAdapter(microserviceWebClient, mfeAdapterProperties,
                Optional.ofNullable(routingStrategy.getIfAvailable()));
    }

    @Bean
    @ConditionalOnMissingBean
    public MfeAdapterProxyController mfeAdapterProxyController(
            HandleRequestUseCase handleRequestUseCase,
            MfeAdapterProperties mfeAdapterProperties,
            ObjectProvider<VersionExtractionStrategy> versionExtractionStrategy) {
        return new MfeAdapterProxyController(handleRequestUseCase, mfeAdapterProperties,
                Optional.ofNullable(versionExtractionStrategy.getIfAvailable()));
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

    @Bean
    @ConditionalOnMissingBean
    public ApiKeyValidationFilter apiKeyValidationFilter(ObjectProvider<ApiKeyValidator> apiKeyValidator) {
        return new ApiKeyValidationFilter(Optional.ofNullable(apiKeyValidator.getIfAvailable()));
    }

    /**
     * Sessions and login: the session store, the OIDC Provider client and the
     * {@code /auth/**} endpoints.
     * Registers the framework's JPA package, so the session entity and its
     * repository are found next to the application's own.
     */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnProperty(prefix = "mfe-adapter.session", name = "required",
            havingValue = "true", matchIfMissing = true)
    @AutoConfigurationPackage(basePackageClasses = {SessionEntity.class, SpringDataSessionRepository.class})
    @EnableScheduling
    static class SessionConfiguration {

        @Bean
        @ConditionalOnMissingBean
        public SessionStorePort sessionStorePort(SpringDataSessionRepository repository) {
            return new SessionStoreAdapter(repository);
        }

        @Bean
        @ConditionalOnMissingBean
        public IdentityProviderPort identityProviderPort(
                @Qualifier("oidcProviderWebClient") WebClient oidcProviderWebClient,
                MfeAdapterProperties mfeAdapterProperties) {
            return new OidcProviderAdapter(oidcProviderWebClient, mfeAdapterProperties);
        }

        @Bean
        @ConditionalOnMissingBean
        public AuthenticateUserUseCase authenticateUserUseCase(
                IdentityProviderPort identityProvider,
                SessionStorePort sessionStore,
                MfeAdapterProperties mfeAdapterProperties) {
            return new AuthenticationApplicationService(identityProvider, sessionStore, mfeAdapterProperties);
        }

        @Bean
        @ConditionalOnMissingBean
        public AuthenticationController authenticationController(
                AuthenticateUserUseCase authenticateUserUseCase,
                IdentityProviderPort identityProvider,
                MfeAdapterProperties mfeAdapterProperties) {
            return new AuthenticationController(authenticateUserUseCase, identityProvider, mfeAdapterProperties);
        }
    }

    /**
     * Inner-token exchange: swaps the user token for an inner token at the
     * Authorization Service before each proxied request.
     */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnProperty(prefix = "mfe-adapter.authorization-service", name = "required",
            havingValue = "true", matchIfMissing = true)
    static class InnerTokenExchangeConfiguration {

        @Bean
        @ConditionalOnMissingBean
        public InnerTokenServicePort innerTokenServicePort(
                @Qualifier("authorizationServiceWebClient") WebClient authorizationServiceWebClient,
                MfeAdapterProperties mfeAdapterProperties) {
            return new AuthorizationServiceAdapter(authorizationServiceWebClient, mfeAdapterProperties);
        }
    }
}
