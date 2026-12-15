package com.arc_e_tect.book.sedr.mfeadapter.infrastructure.config.security;

import com.arc_e_tect.book.sedr.mfeadapter.application.service.AuthenticationApplicationService;
import com.arc_e_tect.book.sedr.mfeadapter.domain.port.inbound.AuthenticateUserUseCase;
import com.arc_e_tect.book.sedr.mfeadapter.domain.port.outbound.IdentityProviderPort;
import com.arc_e_tect.book.sedr.mfeadapter.domain.port.outbound.SessionStorePort;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.config.MfeAdapterProperties;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web.AuthenticationController;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.outbound.http.OidcProviderAdapter;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.web.reactive.function.client.WebClient;

/**
 * The login capability, {@code mfe-adapter.security.login.enabled=true}: the
 * OIDC Provider client and the {@code /auth/**} endpoints (login, callback,
 * logout), which create and end sessions.
 *
 * <p>Requires the session capability; without it the application does not start.
 * An {@link IdentityProviderPort} or {@link AuthenticateUserUseCase} bean of the
 * application replaces the default; #16 (F-10) moves the plug points to Spring
 * Security's OAuth 2.0 client.
 */
@AutoConfiguration
@ConditionalOnProperty(prefix = "mfe-adapter.security.login", name = "enabled", havingValue = "true")
@EnableConfigurationProperties(MfeAdapterProperties.class)
public class LoginAutoConfiguration {

    public LoginAutoConfiguration(MfeAdapterProperties mfeAdapterProperties) {
        Prerequisites.require(mfeAdapterProperties.getSecurity().getSession().isEnabled(),
                "mfe-adapter.security.login.enabled", "mfe-adapter.security.session.enabled");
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
