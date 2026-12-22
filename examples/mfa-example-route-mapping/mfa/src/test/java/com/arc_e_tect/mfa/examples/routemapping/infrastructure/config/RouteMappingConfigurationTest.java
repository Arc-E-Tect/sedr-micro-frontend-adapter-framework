package com.arc_e_tect.mfa.examples.routemapping.infrastructure.config;

import tools.jackson.databind.ObjectMapper;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("RouteMappingConfiguration")
class RouteMappingConfigurationTest {

    private final RouteMappingConfiguration config = new RouteMappingConfiguration();

    @Test
    @DisplayName("routingStrategy – creates a RoutingStrategy from RouteMappingProperties")
    void routingStrategy_createsBean() {
        RouteMappingProperties properties = new RouteMappingProperties();
        properties.getRouting().setPathPattern("^(/v\\d+)/dutch(/.+)$");
        properties.getRouting().setPathReplacement("$1$2");

        assertThat(config.routingStrategy(properties)).isNotNull();
    }

    @Test
    @DisplayName("dutchToEnglishRequestTransformer – creates transformer bean")
    void dutchToEnglishRequestTransformer_createsBean() {
        assertThat(config.dutchToEnglishRequestTransformer(new ObjectMapper())).isNotNull();
    }

    @Test
    @DisplayName("englishToDutchResponseTransformer – creates transformer bean")
    void englishToDutchResponseTransformer_createsBean() {
        assertThat(config.englishToDutchResponseTransformer(new ObjectMapper())).isNotNull();
    }
}
