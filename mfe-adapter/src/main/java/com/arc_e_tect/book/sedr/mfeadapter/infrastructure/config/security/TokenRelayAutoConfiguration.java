package com.arc_e_tect.book.sedr.mfeadapter.infrastructure.config.security;

import com.arc_e_tect.book.sedr.mfeadapter.domain.port.outbound.UserTokenRefreshPort;
import com.arc_e_tect.book.sedr.mfeadapter.domain.spi.BearerTokenRelay;
import com.arc_e_tect.book.sedr.mfeadapter.domain.spi.TokenRelay;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.config.MfeAdapterProperties;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web.ValidUserToken;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.context.properties.source.InvalidConfigurationPropertyValueException;
import org.springframework.context.annotation.Bean;
import org.springframework.session.SessionRepository;

import java.util.Optional;

/**
 * The token-relay capability, {@code mfe-adapter.security.token-relay.enabled=true}:
 * the user's token reaches the microservice, by default as a Bearer token.
 * Without it the microservice receives no token.
 *
 * <p>{@code mfe-adapter.security.token-relay.token} says which token that is:
 * <ul>
 *   <li>{@code inner}, the default: the inner token; requires the token-exchange capability.</li>
 *   <li>{@code user}: the user token itself, for an MFA without an Authorization Service;
 *       requires the session capability, and excludes token exchange.</li>
 * </ul>
 * The application does not start when that isn't so.
 *
 * <p>A {@link TokenRelay} bean of the application replaces the {@link BearerTokenRelay}; it too is used
 * only while token relay is on.
 */
@AutoConfiguration
@ConditionalOnProperty(prefix = "mfe-adapter.security.token-relay", name = "enabled", havingValue = "true")
@EnableConfigurationProperties(MfeAdapterProperties.class)
public class TokenRelayAutoConfiguration {

    public TokenRelayAutoConfiguration(MfeAdapterProperties mfeAdapterProperties) {
        MfeAdapterProperties.Security security = mfeAdapterProperties.getSecurity();
        if (security.getTokenRelay().getToken() == MfeAdapterProperties.TokenRelay.Token.USER) {
            Prerequisites.require(security.getSession().isEnabled(),
                    "mfe-adapter.security.token-relay.enabled", "mfe-adapter.security.session.enabled");
            if (security.getTokenExchange().isEnabled()) {
                throw new InvalidConfigurationPropertyValueException("mfe-adapter.security.token-relay.token", "user",
                        "the microservice would never get the inner token of mfe-adapter.security.token-exchange.enabled=true");
            }
        } else {
            Prerequisites.require(security.getTokenExchange().isEnabled(),
                    "mfe-adapter.security.token-relay.enabled", "mfe-adapter.security.token-exchange.enabled");
        }
    }

    @Bean
    @ConditionalOnMissingBean
    public TokenRelay tokenRelay() {
        return new BearerTokenRelay();
    }

    /** Keeps an expired user token from reaching the microservice. */
    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnProperty(prefix = "mfe-adapter.security.token-relay", name = "token", havingValue = "user")
    public ValidUserToken validUserToken(SessionRepository<?> sessions, ObjectProvider<UserTokenRefreshPort> refresh) {
        return new ValidUserToken(sessions, Optional.ofNullable(refresh.getIfAvailable()));
    }
}
