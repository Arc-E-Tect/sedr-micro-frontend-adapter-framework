package com.arc_e_tect.examples.mfeadapter.infrastructure.config;

import com.arc_e_tect.book.sedr.mfeadapter.domain.spi.RoutingStrategy;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("SecurityMfaConfiguration")
class SecurityMfaConfigurationTest {

    private SecurityMfaConfiguration config;
    private SecurityMfaProperties securityMfaProperties;

    @BeforeEach
    void setUp() {
        securityMfaProperties = new SecurityMfaProperties();
        securityMfaProperties.getRouting().setPathPattern("^(/v\\d+)/dutch(/.+)$");
        securityMfaProperties.getRouting().setPathReplacement("$1$2");

        config = new SecurityMfaConfiguration();
    }

    @Test
    @DisplayName("routingStrategy – creates a RoutingStrategy from SecurityMfaProperties")
    void routingStrategy_createsBean() {
        RoutingStrategy strategy = config.routingStrategy(securityMfaProperties);
        assertThat(strategy).isNotNull();
    }

    @Test
    @DisplayName("dutchToEnglishRequestTransformer – creates transformer bean")
    void dutchToEnglishRequestTransformer_createsBean() {
        ObjectMapper mapper = new ObjectMapper();
        assertThat(config.dutchToEnglishRequestTransformer(mapper)).isNotNull();
    }

    @Test
    @DisplayName("englishToDutchResponseTransformer – creates transformer bean")
    void englishToDutchResponseTransformer_createsBean() {
        ObjectMapper mapper = new ObjectMapper();
        assertThat(config.englishToDutchResponseTransformer(mapper)).isNotNull();
    }
}
