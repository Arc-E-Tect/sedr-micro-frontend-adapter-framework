package com.arc_e_tect.mfa.examples.routemapping.infrastructure.config;

import com.arc_e_tect.mfa.examples.routemapping.domain.spi.DutchToEnglishRequestTransformer;
import com.arc_e_tect.mfa.examples.routemapping.domain.spi.EnglishToDutchResponseTransformer;
import com.arc_e_tect.mfa.examples.routemapping.domain.spi.RegexRoutingStrategy;
import com.arc_e_tect.mfa.framework.domain.spi.RoutingStrategy;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import tools.jackson.databind.ObjectMapper;

/**
 * Spring configuration that registers the route-mapping beans.
 *
 * <p>Active only when the {@code route-mapping} Spring profile is set.
 * Registers the {@link com.arc_e_tect.mfa.examples.routemapping.domain.spi.RegexRoutingStrategy}
 * which rewrites the inbound path using a configurable regex pattern and replacement,
 * as well as the payload-shaping transformer beans for Dutch ⇔ English field-name translation.
 */
@Configuration
@Profile("route-mapping")
@EnableConfigurationProperties(RouteMappingProperties.class)
public class RouteMappingConfiguration {

    @Bean
    public RoutingStrategy routingStrategy(RouteMappingProperties routeMappingProperties) {
        return new RegexRoutingStrategy(routeMappingProperties);
    }

    @Bean
    public DutchToEnglishRequestTransformer dutchToEnglishRequestTransformer(ObjectMapper objectMapper) {
        return new DutchToEnglishRequestTransformer(objectMapper);
    }

    @Bean
    public EnglishToDutchResponseTransformer englishToDutchResponseTransformer(ObjectMapper objectMapper) {
        return new EnglishToDutchResponseTransformer(objectMapper);
    }
}
