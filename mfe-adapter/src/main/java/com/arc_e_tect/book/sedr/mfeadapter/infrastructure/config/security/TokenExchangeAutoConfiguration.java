package com.arc_e_tect.book.sedr.mfeadapter.infrastructure.config.security;

import com.arc_e_tect.book.sedr.mfeadapter.domain.port.outbound.InnerTokenServicePort;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.config.MfeAdapterProperties;
import com.arc_e_tect.book.sedr.mfeadapter.domain.port.outbound.UserTokenRefreshPort;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web.ValidUserToken;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.outbound.http.AuthorizationServiceAdapter;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.session.SessionRepository;
import org.springframework.web.reactive.function.client.WebClient;

import java.util.Optional;

/**
 * The token-exchange capability, {@code mfe-adapter.security.token-exchange.enabled=true}:
 * swaps the session's user token for an inner token at the Authorization Service
 * before each proxied request, and refreshes the user token when it expires.
 *
 * <p>Requires the session capability; without it the application does not start.
 * An {@link InnerTokenServicePort} bean of the application replaces the default.
 */
@AutoConfiguration
@ConditionalOnProperty(prefix = "mfe-adapter.security.token-exchange", name = "enabled", havingValue = "true")
@EnableConfigurationProperties(MfeAdapterProperties.class)
public class TokenExchangeAutoConfiguration {

    public TokenExchangeAutoConfiguration(MfeAdapterProperties mfeAdapterProperties) {
        Prerequisites.require(mfeAdapterProperties.getSecurity().getSession().isEnabled(),
                "mfe-adapter.security.token-exchange.enabled", "mfe-adapter.security.session.enabled");
    }

    @Bean
    @ConditionalOnMissingBean
    public InnerTokenServicePort innerTokenServicePort(
            @Qualifier("authorizationServiceWebClient") WebClient authorizationServiceWebClient,
            MfeAdapterProperties mfeAdapterProperties) {
        return new AuthorizationServiceAdapter(authorizationServiceWebClient, mfeAdapterProperties);
    }

    /** Keeps an expired user token from reaching the Authorization Service. */
    @Bean
    @ConditionalOnMissingBean
    public ValidUserToken validUserToken(SessionRepository<?> sessions, ObjectProvider<UserTokenRefreshPort> refresh) {
        return new ValidUserToken(sessions, Optional.ofNullable(refresh.getIfAvailable()));
    }
}
