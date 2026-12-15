package com.arc_e_tect.book.sedr.mfeadapter.infrastructure.config.security;

import com.arc_e_tect.book.sedr.mfeadapter.domain.spi.BearerTokenRelay;
import com.arc_e_tect.book.sedr.mfeadapter.domain.spi.TokenRelay;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.config.MfeAdapterProperties;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;

/**
 * The token-relay capability, {@code mfe-adapter.security.token-relay.enabled=true}:
 * the inner token reaches the microservice, by default as a Bearer token.
 * Without it the microservice receives no token.
 *
 * <p>Requires the token-exchange capability; without it the application does not start.
 * A {@link TokenRelay} bean of the application replaces the {@link BearerTokenRelay}.
 */
@AutoConfiguration
@ConditionalOnProperty(prefix = "mfe-adapter.security.token-relay", name = "enabled", havingValue = "true")
@EnableConfigurationProperties(MfeAdapterProperties.class)
public class TokenRelayAutoConfiguration {

    public TokenRelayAutoConfiguration(MfeAdapterProperties mfeAdapterProperties) {
        Prerequisites.require(mfeAdapterProperties.getSecurity().getTokenExchange().isEnabled(),
                "mfe-adapter.security.token-relay.enabled", "mfe-adapter.security.token-exchange.enabled");
    }

    @Bean
    @ConditionalOnMissingBean
    public TokenRelay tokenRelay() {
        return new BearerTokenRelay();
    }
}
