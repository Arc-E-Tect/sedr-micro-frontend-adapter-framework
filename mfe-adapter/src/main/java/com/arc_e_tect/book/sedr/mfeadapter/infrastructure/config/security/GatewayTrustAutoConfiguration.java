package com.arc_e_tect.book.sedr.mfeadapter.infrastructure.config.security;

import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.config.MfeAdapterProperties;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web.filter.GatewayTrustFilter;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web.filter.GatewayTrustVerifier;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web.filter.HeaderGatewayTrustVerifier;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;

/**
 * The gateway-trust capability, {@code mfe-adapter.security.gateway-trust.enabled=true}:
 * every request must prove that it comes through the API Gateway, or it gets
 * {@code 403 Forbidden}.
 *
 * <p>A {@link GatewayTrustVerifier} bean of the application replaces the
 * {@link HeaderGatewayTrustVerifier}.
 */
@AutoConfiguration
@ConditionalOnProperty(prefix = "mfe-adapter.security.gateway-trust", name = "enabled", havingValue = "true")
@EnableConfigurationProperties(MfeAdapterProperties.class)
public class GatewayTrustAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public GatewayTrustVerifier gatewayTrustVerifier(MfeAdapterProperties mfeAdapterProperties) {
        return new HeaderGatewayTrustVerifier(mfeAdapterProperties);
    }

    @Bean
    @ConditionalOnMissingBean
    public GatewayTrustFilter gatewayTrustFilter(GatewayTrustVerifier gatewayTrustVerifier,
                                                 MfeAdapterProperties mfeAdapterProperties) {
        return new GatewayTrustFilter(gatewayTrustVerifier,
                mfeAdapterProperties.getSecurity().getLogin().isEnabled());
    }
}
