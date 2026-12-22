package com.arc_e_tect.mfa.examples.payloadshaping.infrastructure.config;

import tools.jackson.databind.ObjectMapper;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("PayloadShapingConfiguration")
class PayloadShapingConfigurationTest {

    private final PayloadShapingConfiguration config = new PayloadShapingConfiguration();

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
