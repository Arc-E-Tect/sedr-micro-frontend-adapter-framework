package com.arc_e_tect.mfa.examples.resilience.infrastructure.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("ResilienceConfiguration")
class ResilienceConfigurationTest {

    private final ResilienceConfiguration config = new ResilienceConfiguration();

    @Test
    @DisplayName("cachedReads – creates the cache of read answers")
    void cachedReads_createsBean() {
        assertThat(config.cachedReads()).isNotNull();
    }
}
