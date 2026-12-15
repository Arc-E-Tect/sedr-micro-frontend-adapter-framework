package com.arc_e_tect.book.sedr.mfeadapter.infrastructure.config.security;

import com.arc_e_tect.book.sedr.mfeadapter.domain.port.outbound.InnerTokenServicePort;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.config.MfeAdapterProperties;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.outbound.http.AuthorizationServiceAdapter;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.web.reactive.function.client.WebClient;

/**
 * The token-exchange capability, {@code mfe-adapter.security.token-exchange.enabled=true}:
 * swaps the session's user token for an inner token at the Authorization Service
 * before each proxied request.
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
}
